package io.github.nanodaovo.shioridcim.desktop.engine

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.nanodaovo.shioridcim.core.domain.BridgeAlbumDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeConstants
import io.github.nanodaovo.shioridcim.core.domain.BridgeDeviceInfo
import io.github.nanodaovo.shioridcim.core.domain.BridgeJobStatusResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaPageResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgePushResultResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeRemoteRepairRequest
import io.github.nanodaovo.shioridcim.core.domain.BridgeRepairAcceptedResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeWsEvent
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image as SkiaImage
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder

/**
 * ============================================================================
 * M4.2 桌面端 Ktor CIO 联机协同客户端（对接手机端 PhoneBridgeService）
 *
 * - 支持 USB `adb forward`（`127.0.0.1:<port>` 免密直连）与 Wi-Fi 局域网（`X-MTF-Token` 6 位配对码鉴权）；
 * - 内置 300 张手机缩略图内存 LRU 缓存，大屏翻页零重复请求；
 * - 流式直推采用 `OutgoingContent.WriteChannelContent` 分块推流（64 KB 块），4GB 4K 视频零堆内存暴涨！
 * ============================================================================
 */
class PhoneBridgeClient(
    val host: String,
    val port: Int,
    val token: String = "",
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(json)
        }
        install(WebSockets)
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 600_000 // 允许大视频流式直推
            socketTimeoutMillis = 60_000
        }
    }

    private val thumbLock = Any()
    private val thumbCache = object : LinkedHashMap<String, ImageBitmap>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 320
    }

    private val baseUrl: String get() = "http://$host:$port"

    suspend fun fetchDeviceInfo(): BridgeDeviceInfo = withContext(Dispatchers.IO) {
        val resp = client.get("$baseUrl/api/v1/info") {
            if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
        }
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
        }
        resp.body()
    }

    suspend fun fetchAlbums(): List<BridgeAlbumDto> = withContext(Dispatchers.IO) {
        val resp = client.get("$baseUrl/api/v1/albums") {
            if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
        }
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
        }
        resp.body()
    }

    suspend fun fetchMediaPage(
        bucketId: Long? = null,
        query: String = "",
        filter: String = "ALL",
        sort: String = "CAPTURE_DESC",
        offset: Int = 0,
        limit: Int = 100,
    ): BridgeMediaPageResponse = withContext(Dispatchers.IO) {
        val resp = client.get("$baseUrl/api/v1/media") {
            if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
            if (bucketId != null) parameter("bucketId", bucketId)
            if (query.isNotBlank()) parameter("query", query)
            parameter("filter", filter)
            parameter("sort", sort)
            parameter("offset", offset)
            parameter("limit", limit)
        }
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
        }
        resp.body()
    }

    fun getCachedThumbnail(mediaId: Long, mtimeSec: Long): ImageBitmap? = synchronized(thumbLock) {
        thumbCache["${mediaId}_$mtimeSec"]
    }

    suspend fun fetchThumbnailBitmap(
        mediaId: Long,
        mtimeSec: Long,
        isVideo: Boolean,
        sizePx: Int = 200,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${mediaId}_$mtimeSec"
        synchronized(thumbLock) { thumbCache[key] }?.let { return@withContext it }

        runCatching {
            val resp = client.get("$baseUrl/api/v1/thumb/$mediaId") {
                if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
                parameter("mtime", mtimeSec)
                parameter("video", if (isVideo) "1" else "0")
                parameter("size", sizePx)
            }
            if (!resp.status.isSuccess()) return@runCatching null
            val bytes = resp.bodyAsBytes()
            if (bytes.isEmpty()) return@runCatching null
            val bmp = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
            synchronized(thumbLock) { thumbCache[key] = bmp }
            bmp
        }.getOrNull()
    }

    suspend fun submitRemoteRepair(request: BridgeRemoteRepairRequest): BridgeRepairAcceptedResponse =
        withContext(Dispatchers.IO) {
            val resp = client.post("$baseUrl/api/v1/repair/batch") {
                if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            if (!resp.status.isSuccess()) {
                throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
            }
            resp.body()
        }

    suspend fun fetchJobStatus(): BridgeJobStatusResponse = withContext(Dispatchers.IO) {
        val resp = client.get("$baseUrl/api/v1/jobs/status") {
            if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
        }
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
        }
        resp.body()
    }

    /**
     * 流式保时间戳直推单个文件到手机指定相册目录（64 KB 分块流式上传，零整文件堆内存占用！）
     */
    suspend fun pushFileStreaming(
        localFile: File,
        targetRemoteDir: String = "/sdcard/DCIM/Shiori_DCIM_Output",
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        captureTime: LocalDateTimeParts? = null,
        onBytesSent: (sent: Long, total: Long) -> Unit = { _, _ -> },
    ): BridgePushResultResponse = withContext(Dispatchers.IO) {
        val totalLen = localFile.length()
        val mtimeMs = localFile.lastModified()
        val isVideo = localFile.extension.lowercase() in setOf("mp4", "mov", "m4v", "3gp", "mkv", "webm")

        val streamingBody = object : OutgoingContent.WriteChannelContent() {
            override val contentType: ContentType = ContentType.Application.OctetStream
            override val contentLength: Long = totalLen

            override suspend fun writeTo(channel: ByteWriteChannel) {
                val buf = ByteArray(64 * 1024)
                var sent = 0L
                FileInputStream(localFile).use { fis ->
                    while (true) {
                        val read = fis.read(buf)
                        if (read <= 0) break
                        channel.writeFully(buf, 0, read)
                        sent += read
                        onBytesSent(sent, totalLen)
                    }
                }
            }
        }

        val resp = client.post("$baseUrl/api/v1/push/upload") {
            if (token.isNotBlank()) header(BridgeConstants.HEADER_TOKEN, token)
            header(BridgeConstants.HEADER_FILE_NAME, encodeHeaderUtf8(localFile.name))
            header(BridgeConstants.HEADER_TARGET_DIR, encodeHeaderUtf8(targetRemoteDir))
            header(BridgeConstants.HEADER_MTIME_MS, mtimeMs.toString())
            header(BridgeConstants.HEADER_TZ_OFFSET_MIN, tzOffsetMinutes.toString())
            header(BridgeConstants.HEADER_IS_VIDEO, isVideo.toString())
            captureTime?.let { header(BridgeConstants.HEADER_CAPTURE_TIME, encodeHeaderUtf8(it.toDisplayString())) }
            setBody(streamingBody)
        }
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("HTTP ${resp.status.value}: ${resp.bodyAsText()}")
        }
        resp.body()
    }

    /** 订阅手机端 WebSocket 实时事件流（接收远程修复进度与直推入库通知） */
    fun launchEventStream(
        scope: CoroutineScope,
        onEvent: (BridgeWsEvent) -> Unit,
        onClosed: (reason: String) -> Unit = {},
    ): Job = scope.launch(Dispatchers.IO) {
        try {
            val wsPath = if (token.isNotBlank()) {
                "/ws/events?token=${encodeHeaderUtf8(token)}"
            } else {
                "/ws/events"
            }
            client.webSocket(
                method = HttpMethod.Get,
                host = host,
                port = port,
                path = wsPath,
            ) {
                for (frame in incoming) {
                    if (frame is Frame.Text) {
                        val parsed = runCatching { json.decodeFromString<BridgeWsEvent>(frame.readText()) }.getOrNull()
                        if (parsed != null) onEvent(parsed)
                    }
                }
            }
            onClosed("WebSocket closed")
        } catch (_: CancellationException) {
            // 主动断开连接，静默退出
        } catch (e: Exception) {
            onClosed(e.message ?: "WebSocket disconnected")
        }
    }

    fun close() {
        runCatching { client.close() }
        synchronized(thumbLock) { thumbCache.clear() }
    }

    private fun encodeHeaderUtf8(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
