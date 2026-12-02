package io.github.nanodaovo.shioridcim.android.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.nanodaovo.shioridcim.android.MainActivity
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionHelper
import io.github.nanodaovo.shioridcim.android.data.AndroidPrefsStore
import io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository
import io.github.nanodaovo.shioridcim.core.domain.BridgeAlbumDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeConstants
import io.github.nanodaovo.shioridcim.core.domain.BridgeDeviceInfo
import io.github.nanodaovo.shioridcim.core.domain.BridgeJobStatusResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaItemDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaPageResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgePushResultResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeRemoteRepairRequest
import io.github.nanodaovo.shioridcim.core.domain.BridgeRepairAcceptedResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeWsEvent
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.domain.TimeSource
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.origin
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.jvm.javaio.copyTo
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLDecoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/**
 * ============================================================================
 * M4.2 PC <-> Android Ktor 联机服务运行状态中心（供前台服务与设置页 UI 实时联动）
 * ============================================================================
 */
data class PhoneBridgeRuntimeState(
    val isRunning: Boolean = false,
    val port: Int = BridgeConstants.DEFAULT_PORT,
    val pairingCode: String = "",
    val lanIps: List<String> = emptyList(),
    val activeWsClients: Int = 0,
    val jobStatus: BridgeJobStatusResponse = BridgeJobStatusResponse(),
    val recentLogs: List<String> = emptyList(),
    val errorMessage: String? = null,
    /** 每当远程修复或流式直推落盘完成时递增，触发主界面自动刷新图库与时光机 */
    val dataChangedToken: Long = 0L,
)

object PhoneBridgeHub {

    private val _state = MutableStateFlow(PhoneBridgeRuntimeState(pairingCode = generateSixDigitPin()))
    val state: StateFlow<PhoneBridgeRuntimeState> = _state.asStateFlow()

    internal val wsEvents = MutableSharedFlow<BridgeWsEvent>(extraBufferCapacity = 64)
    private val wsClientCounter = AtomicInteger(0)

    fun currentPairingCode(): String = _state.value.pairingCode

    fun generateSixDigitPin(): String = Random.nextInt(100_000, 1_000_000).toString()

    fun regeneratePairingCode() {
        val nextPin = generateSixDigitPin()
        _state.value = _state.value.copy(pairingCode = nextPin)
        appendLog("已刷新 6 位 Wi-Fi 配对码：$nextPin")
    }

    fun startService(context: Context, port: Int = BridgeConstants.DEFAULT_PORT) {
        val intent = Intent(context, PhoneBridgeService::class.java).apply {
            action = PhoneBridgeService.ACTION_START
            putExtra(PhoneBridgeService.EXTRA_PORT, port)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopService(context: Context) {
        val intent = Intent(context, PhoneBridgeService::class.java).apply {
            action = PhoneBridgeService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }

    internal fun markStarted(port: Int, lanIps: List<String>) {
        val pin = _state.value.pairingCode.ifBlank { generateSixDigitPin() }
        _state.value = _state.value.copy(
            isRunning = true,
            port = port,
            pairingCode = pin,
            lanIps = lanIps,
            errorMessage = null,
        )
        appendLog("联机服务已启动：端口 $port（USB adb forward 免密 / Wi-Fi 配对码 $pin）")
    }

    internal fun markStopped(error: String? = null) {
        wsClientCounter.set(0)
        _state.value = _state.value.copy(
            isRunning = false,
            activeWsClients = 0,
            errorMessage = error,
        )
        appendLog(error?.let { "联机服务异常停止：$it" } ?: "联机服务已停止")
    }

    internal fun onWsClientDelta(delta: Int) {
        val next = (wsClientCounter.addAndGet(delta)).coerceAtLeast(0)
        _state.value = _state.value.copy(activeWsClients = next)
    }

    internal fun updateJobStatus(status: BridgeJobStatusResponse) {
        _state.value = _state.value.copy(jobStatus = status)
    }

    internal fun notifyDataChanged() {
        _state.value = _state.value.copy(dataChangedToken = System.nanoTime())
    }

    internal fun appendLog(line: String) {
        val cur = _state.value
        val nextLogs = (listOf(line) + cur.recentLogs).take(60)
        _state.value = cur.copy(recentLogs = nextLogs)
    }

    internal fun emitWsEvent(event: BridgeWsEvent) {
        wsEvents.tryEmit(event)
    }
}

/**
 * ============================================================================
 * M4.2 Android 端 Ktor CIO 轻量联机前台服务（Foreground Service · dataSync）
 *
 * 1. USB 通道：PC 端执行 `adb forward tcp:18765 tcp:18765` 后经回环 `127.0.0.1` 免密秒连；
 * 2. Wi-Fi 通道：局域网设备凭 `X-MTF-Token` 6 位配对码鉴权，外人无法窥探相册；
 * 3. 三大核心能力：
 *    - 轻量分页相册/媒体浏览 + 直读 64 分片缩略图缓存流；
 *    - 远程原地修改元数据（复用 10ms `Mp4BoxPatcher` + `ExifInterface` + `AndroidUndoManager`）+ WebSocket 实时进度；
 *    - 保时间戳流式直推（零全量内存缓存支持 4GB 视频，原子写盘 + 精确 `mtime` + 即时刷新 MediaStore）。
 * ============================================================================
 */
class PhoneBridgeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var activePort: Int = BridgeConstants.DEFAULT_PORT

    private val bridgeJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServerAndSelf()
            return START_NOT_STICKY
        }

        val targetPort = intent?.getIntExtra(EXTRA_PORT, BridgeConstants.DEFAULT_PORT) ?: BridgeConstants.DEFAULT_PORT
        ensureNotificationChannel()
        val initialNote = buildNotification("正在启动电脑联机服务（端口 $targetPort）...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNote, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initialNote)
        }

        if (server != null && activePort == targetPort) {
            updateNotification("电脑联机运行中 · 端口 $activePort · 配对码 ${PhoneBridgeHub.currentPairingCode()}")
            return START_STICKY
        }

        serviceScope.launch {
            startKtorServer(targetPort)
        }
        return START_STICKY
    }

    private fun startKtorServer(port: Int) {
        stopServerOnly()
        val lanIps = collectLocalIpv4Addresses()
        try {
            val engine = embeddedServer(CIO, host = "0.0.0.0", port = port) {
                install(ContentNegotiation) {
                    json(bridgeJson)
                }
                install(WebSockets) {
                    pingPeriod = 15.seconds
                    timeout = 30.seconds
                }

                routing {
                    // 1. 设备信息与权限体检
                    get("/api/v1/info") {
                        if (!call.requireBridgeAuth()) return@get
                        val ctx = applicationContext
                        val perm = AndroidPermissionHelper.checkState(ctx)
                        val prefs = loadPrefs(ctx)
                        val allMedia = if (perm.hasReadMediaAccess) MediaStoreGalleryRepository.loadAllMedia(ctx) else emptyList()
                        val albums = GalleryOrganizer.buildAlbums(allMedia, prefs, includeHidden = false)
                        val deviceName = listOf(Build.MANUFACTURER, Build.MODEL)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { "Android Device" }
                        call.respond(
                            BridgeDeviceInfo(
                                deviceName = deviceName,
                                androidRelease = Build.VERSION.RELEASE ?: "",
                                sdkInt = Build.VERSION.SDK_INT,
                                appVersion = "0.4.5",
                                hasAllFilesAccess = perm.hasAllFilesAccess,
                                totalMediaCount = allMedia.size,
                                albumCount = albums.size,
                                defaultTzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                                serverPort = port,
                            )
                        )
                    }

                    // 2. 相册列表（沿用手机端无损别名、置顶与隐藏设置）
                    get("/api/v1/albums") {
                        if (!call.requireBridgeAuth()) return@get
                        val ctx = applicationContext
                        val prefs = loadPrefs(ctx)
                        val allMedia = MediaStoreGalleryRepository.loadAllMedia(ctx)
                        val albums = GalleryOrganizer.buildAlbums(allMedia, prefs, includeHidden = false)
                        call.respond(
                            albums.map { a ->
                                BridgeAlbumDto(
                                    bucketId = a.bucketId,
                                    displayName = a.displayName,
                                    realName = a.realName,
                                    relativePath = a.relativePath,
                                    itemCount = a.itemCount,
                                    coverMediaId = a.coverMediaId,
                                    coverDateModifiedSec = a.coverDateModifiedSec,
                                    latestTimestampMs = a.latestTimestampMs,
                                    isPinned = a.isPinned,
                                )
                            }
                        )
                    }

                    // 3. 分页轻量媒体清单（零原视频拷贝，毫秒级支撑 3.5 万+ 图库大屏浏览）
                    get("/api/v1/media") {
                        if (!call.requireBridgeAuth()) return@get
                        val ctx = applicationContext
                        val bucketId = call.request.queryParameters["bucketId"]?.toLongOrNull()
                        val query = call.request.queryParameters["query"]?.trim()?.lowercase(Locale.ROOT).orEmpty()
                        val filter = call.request.queryParameters["filter"]?.uppercase(Locale.ROOT) ?: "ALL"
                        val sort = call.request.queryParameters["sort"]?.uppercase(Locale.ROOT) ?: "CAPTURE_DESC"
                        val offset = (call.request.queryParameters["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
                        val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 120).coerceIn(1, 500)

                        val allMedia = MediaStoreGalleryRepository.loadAllMedia(ctx)
                        val filtered = allMedia.asSequence()
                            .filter { item -> bucketId == null || item.bucketId == bucketId }
                            .filter { item ->
                                when (filter) {
                                    "VIDEO" -> item.isVideo
                                    "IMAGE" -> !item.isVideo
                                    else -> true
                                }
                            }
                            .filter { item ->
                                query.isEmpty() ||
                                    item.displayName.lowercase(Locale.ROOT).contains(query) ||
                                    item.bucketDisplayName.lowercase(Locale.ROOT).contains(query)
                            }
                            .toList()

                        val sorted = when (sort) {
                            "CAPTURE_ASC" -> filtered.sortedBy { it.effectiveTimestampMs }
                            "MODIFIED_DESC" -> filtered.sortedByDescending { it.dateModifiedSec }
                            "MODIFIED_ASC" -> filtered.sortedBy { it.dateModifiedSec }
                            "NAME_ASC" -> filtered.sortedBy { it.displayName.lowercase(Locale.ROOT) }
                            else -> filtered.sortedByDescending { it.effectiveTimestampMs }
                        }

                        val page = sorted.drop(offset).take(limit).map { item ->
                            BridgeMediaItemDto(
                                id = item.id,
                                filePath = item.filePath,
                                displayName = item.displayName,
                                relativePath = item.relativePath,
                                bucketId = item.bucketId,
                                bucketDisplayName = item.bucketDisplayName,
                                mimeType = item.mimeType,
                                isVideo = item.isVideo,
                                isMotionPhoto = item.isMotionPhoto,
                                sizeBytes = item.sizeBytes,
                                durationMs = item.durationMs,
                                width = item.width,
                                height = item.height,
                                dateTakenMs = item.dateTakenMs,
                                dateModifiedSec = item.dateModifiedSec,
                                dateAddedSec = item.dateAddedSec,
                                isFavorite = item.isFavorite,
                            )
                        }
                        call.respond(
                            BridgeMediaPageResponse(
                                totalCount = sorted.size,
                                offset = offset,
                                limit = limit,
                                items = page,
                            )
                        )
                    }

                    // 4. 极速缩略图流（优先命中手机 64 分片 4KB 缓存，未命中则调硬件缩略图现烤落盘）
                    get("/api/v1/thumb/{id}") {
                        if (!call.requireBridgeAuth()) return@get
                        val mediaId = call.parameters["id"]?.toLongOrNull()
                        if (mediaId == null) {
                            call.respond(HttpStatusCode.BadRequest, "Invalid media id")
                            return@get
                        }
                        val mtimeSec = call.request.queryParameters["mtime"]?.toLongOrNull() ?: 0L
                        val isVideo = call.request.queryParameters["video"] == "1"
                        val sizePx = (call.request.queryParameters["size"]?.toIntOrNull() ?: FastThumbDiskCache.BAKED_SIZE_PX)
                            .coerceIn(96, 512)

                        val bytes = loadOrBakeThumbnailBytes(applicationContext, mediaId, mtimeSec, isVideo, sizePx)
                        if (bytes != null && bytes.isNotEmpty()) {
                            call.respondBytes(bytes, ContentType.Image.JPEG)
                        } else {
                            call.respond(HttpStatusCode.NotFound, "Thumbnail unavailable")
                        }
                    }

                    // 5. 远程批量原地修复元数据（10ms MP4 原位 / ExifInterface + mtime + MediaStore + 手机时光机快照！）
                    post("/api/v1/repair/batch") {
                        if (!call.requireBridgeAuth()) return@post
                        val perm = AndroidPermissionHelper.checkState(applicationContext)
                        if (!perm.hasAllFilesAccess) {
                            call.respond(HttpStatusCode.Forbidden, "手机尚未授予「所有文件访问权限」，无法原地修改文件")
                            return@post
                        }
                        if (PhoneBridgeHub.state.value.jobStatus.isRunning) {
                            call.respond(HttpStatusCode.Conflict, "手机正在执行上一批远程修复任务，请稍候")
                            return@post
                        }
                        val req = call.receive<BridgeRemoteRepairRequest>()
                        if (req.targets.isEmpty()) {
                            call.respond(HttpStatusCode.BadRequest, "任务列表为空")
                            return@post
                        }

                        val jobId = "remote_${UUID.randomUUID().toString().take(8)}"
                        val initialStatus = BridgeJobStatusResponse(
                            jobId = jobId,
                            operationTitle = req.operationTitle,
                            isRunning = true,
                            done = 0,
                            total = req.targets.size,
                            lastLog = "收到 PC 远程修复指令：${req.operationTitle} (${req.targets.size} 项)",
                        )
                        PhoneBridgeHub.updateJobStatus(initialStatus)
                        PhoneBridgeHub.appendLog(initialStatus.lastLog)
                        PhoneBridgeHub.emitWsEvent(
                            BridgeWsEvent(
                                type = BridgeConstants.WS_EVENT_JOB_PROGRESS,
                                jobId = jobId,
                                done = 0,
                                total = req.targets.size,
                                message = initialStatus.lastLog,
                                timestampMs = System.currentTimeMillis(),
                            )
                        )

                        serviceScope.launch {
                            executeRemoteRepairJob(jobId, req)
                        }

                        call.respond(
                            HttpStatusCode.Accepted,
                            BridgeRepairAcceptedResponse(jobId = jobId, acceptedCount = req.targets.size),
                        )
                    }

                    // 6. 查询远程任务状态（WebSocket 之外的轮询兜底）
                    get("/api/v1/jobs/status") {
                        if (!call.requireBridgeAuth()) return@get
                        call.respond(PhoneBridgeHub.state.value.jobStatus)
                    }

                    // 7. 流式保时间戳直推导入（零大内存占用、原子写盘、精确 mtime + 即时 MediaStore 入库）
                    post("/api/v1/push/upload") {
                        if (!call.requireBridgeAuth()) return@post
                        val perm = AndroidPermissionHelper.checkState(applicationContext)
                        if (!perm.hasAllFilesAccess) {
                            call.respond(HttpStatusCode.Forbidden, "手机尚未授予「所有文件访问权限」，无法写入目标相册目录")
                            return@post
                        }
                        val rawFileName = call.request.headers[BridgeConstants.HEADER_FILE_NAME]
                            ?.let { decodeHeaderUtf8(it) }
                            ?.trim()
                            ?.substringAfterLast('/')
                            ?.substringAfterLast('\\')
                            .orEmpty()
                        if (rawFileName.isBlank()) {
                            call.respond(HttpStatusCode.BadRequest, "缺少文件名请求头 X-MTF-File-Name")
                            return@post
                        }

                        val rawTargetDir = call.request.headers[BridgeConstants.HEADER_TARGET_DIR]
                            ?.let { decodeHeaderUtf8(it) }
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?: "/sdcard/DCIM/Shiori_DCIM_Output"
                        val targetDir = resolveSafeExternalDir(rawTargetDir)
                        if (targetDir == null) {
                            call.respond(HttpStatusCode.BadRequest, "目标路径不在手机外部存储安全范围内：$rawTargetDir")
                            return@post
                        }
                        if (!targetDir.exists()) targetDir.mkdirs()

                        val mtimeMs = call.request.headers[BridgeConstants.HEADER_MTIME_MS]?.toLongOrNull() ?: System.currentTimeMillis()
                        val tzOffsetMin = call.request.headers[BridgeConstants.HEADER_TZ_OFFSET_MIN]?.toIntOrNull()
                            ?: LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES
                        val captureHeader = call.request.headers[BridgeConstants.HEADER_CAPTURE_TIME]?.let { decodeHeaderUtf8(it) }
                        val isVideoHeader = call.request.headers[BridgeConstants.HEADER_IS_VIDEO] == "true" ||
                            rawFileName.substringAfterLast('.', "").lowercase(Locale.ROOT) in setOf("mp4", "mov", "m4v", "3gp", "mkv", "webm")

                        val tmpFile = File(targetDir, ".mtf_push_${System.nanoTime()}.tmp")
                        val finalFile = resolveUniqueTargetFile(targetDir, rawFileName)
                        var bytesWritten = 0L

                        try {
                            val channel = call.receiveChannel()
                            FileOutputStream(tmpFile).use { fos ->
                                bytesWritten = channel.copyTo(fos)
                                fos.flush()
                            }
                            if (!tmpFile.renameTo(finalFile)) {
                                tmpFile.copyTo(finalFile, overwrite = true)
                                tmpFile.delete()
                            }
                            if (mtimeMs > 0L) {
                                finalFile.setLastModified(mtimeMs)
                            }
                            val targetTimeParts = captureHeader?.let { parseDisplayTime(it) }
                                ?: if (mtimeMs > 0L) LocalDateTimeParts.fromUtcEpochSeconds(mtimeMs / 1_000L, tzOffsetMin) else null

                            AndroidMediaStoreRefresher.refreshSingleFile(
                                context = applicationContext,
                                file = finalFile,
                                isVideo = isVideoHeader,
                                targetTime = targetTimeParts,
                                tzOffsetMinutes = tzOffsetMin,
                            )

                            val msg = "已保时间戳直推入库：${finalFile.name} (${bytesWritten / 1024} KB)"
                            PhoneBridgeHub.appendLog(msg)
                            PhoneBridgeHub.notifyDataChanged()
                            PhoneBridgeHub.emitWsEvent(
                                BridgeWsEvent(
                                    type = BridgeConstants.WS_EVENT_PUSH_RECEIVED,
                                    message = msg,
                                    timestampMs = System.currentTimeMillis(),
                                )
                            )
                            call.respond(
                                BridgePushResultResponse(
                                    success = true,
                                    savedPath = finalFile.absolutePath,
                                    fileName = finalFile.name,
                                    bytesWritten = bytesWritten,
                                    appliedMtimeMs = finalFile.lastModified(),
                                    message = msg,
                                )
                            )
                        } catch (e: Exception) {
                            if (tmpFile.exists()) tmpFile.delete()
                            val errMsg = "直推写入失败 (${rawFileName}): ${e.message}"
                            PhoneBridgeHub.appendLog("[!] $errMsg")
                            call.respond(
                                HttpStatusCode.InternalServerError,
                                BridgePushResultResponse(
                                    success = false,
                                    savedPath = "",
                                    fileName = rawFileName,
                                    bytesWritten = bytesWritten,
                                    appliedMtimeMs = 0L,
                                    message = errMsg,
                                ),
                            )
                        }
                    }

                    // 8. WebSocket 实时事件推送通道（远程修复进度 + 直推入库广播）
                    webSocket("/ws/events") {
                        if (!call.isBridgeAuthorized()) {
                            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
                            return@webSocket
                        }
                        PhoneBridgeHub.onWsClientDelta(1)
                        try {
                            send(
                                Frame.Text(
                                    bridgeJson.encodeToString(
                                        BridgeWsEvent(
                                            type = BridgeConstants.WS_EVENT_HELLO,
                                            message = "Connected to Shiori DCIM Android Bridge",
                                            timestampMs = System.currentTimeMillis(),
                                        )
                                    )
                                )
                            )
                            val collectJob = launch {
                                PhoneBridgeHub.wsEvents.collect { ev ->
                                    send(Frame.Text(bridgeJson.encodeToString(ev)))
                                }
                            }
                            for (frame in incoming) {
                                // 保持连接存活并消费客户端心跳帧
                            }
                            collectJob.cancel()
                        } finally {
                            PhoneBridgeHub.onWsClientDelta(-1)
                        }
                    }
                }
            }

            engine.start(wait = false)
            server = engine
            activePort = port
            PhoneBridgeHub.markStarted(port, lanIps)
            updateNotification("电脑联机运行中 · 端口 $port · 配对码 ${PhoneBridgeHub.currentPairingCode()}")
        } catch (e: Exception) {
            PhoneBridgeHub.markStopped(e.message ?: "启动 Ktor 端口 $port 失败")
            stopSelf()
        }
    }

    /** 在手机本地执行 PC 下发的批量原地修复任务（写盘 + 时光机留存 + MediaStore 刷新 + WebSocket 直播） */
    private suspend fun executeRemoteRepairJob(jobId: String, req: BridgeRemoteRepairRequest) {
        try {
            val stubItems = req.targets.map { t ->
                val f = File(t.filePath)
                AndroidMediaItem(
                    id = t.mediaId,
                    contentUriString = "",
                    filePath = t.filePath,
                    displayName = f.name,
                    mimeType = if (t.isVideo) "video/mp4" else "image/jpeg",
                    isVideo = t.isVideo,
                    isGif = false,
                    isMotionPhoto = GalleryOrganizer.looksLikeMotionPhoto(f.name, t.isVideo),
                    sizeBytes = if (f.exists()) f.length() else 0L,
                    durationMs = 0L,
                    width = 0,
                    height = 0,
                    dateTakenMs = 0L,
                    dateModifiedSec = if (f.exists()) f.lastModified() / 1_000L else 0L,
                    bucketId = 0L,
                    bucketDisplayName = f.parentFile?.name.orEmpty(),
                    relativePath = "",
                )
            }
            // 读取真实内嵌 EXIF / MP4 时间与 GPS，确保手机端「时光机」快照 100% 可无损回滚！
            val inspectedByPath = AndroidMetadataWriter
                .inspectForBatchRepair(stubItems, req.tzOffsetMinutes)
                .associateBy { it.path }

            val plans = req.targets.mapNotNull { t ->
                val fileItem = inspectedByPath[t.filePath] ?: return@mapNotNull null
                val willMod = t.newTime != null || (t.newLocation != null && t.newLocation != fileItem.location)
                RepairPlanItem(
                    file = fileItem,
                    newTime = t.newTime,
                    tzOffsetMinutes = req.tzOffsetMinutes,
                    newLocation = t.newLocation ?: fileItem.location,
                    source = TimeSource.MANUAL_FIXED,
                    willModify = willMod,
                    reason = "PC 远程原地修复",
                )
            }

            val summary = AndroidMetadataWriter.executeRepairPlan(
                context = applicationContext,
                plans = plans,
                operationTitle = "[PC 遥控] ${req.operationTitle}",
                onProgress = { done, total, line ->
                    val status = BridgeJobStatusResponse(
                        jobId = jobId,
                        operationTitle = req.operationTitle,
                        isRunning = true,
                        done = done,
                        total = total,
                        lastLog = line,
                    )
                    PhoneBridgeHub.updateJobStatus(status)
                    PhoneBridgeHub.appendLog(line)
                    PhoneBridgeHub.emitWsEvent(
                        BridgeWsEvent(
                            type = BridgeConstants.WS_EVENT_JOB_PROGRESS,
                            jobId = jobId,
                            done = done,
                            total = total,
                            message = line,
                            timestampMs = System.currentTimeMillis(),
                        )
                    )
                },
            )

            summary.undoRecord?.let { rec ->
                AndroidUndoManager.defaultFor(applicationContext).appendRecord(rec)
            }

            val summaryMsg = "远程修复完成：成功 ${summary.successCount} · 跳过 ${summary.skippedCount} · 失败 ${summary.failedCount}"
            PhoneBridgeHub.updateJobStatus(
                BridgeJobStatusResponse(
                    jobId = jobId,
                    operationTitle = req.operationTitle,
                    isRunning = false,
                    done = req.targets.size,
                    total = req.targets.size,
                    successCount = summary.successCount,
                    skippedCount = summary.skippedCount,
                    failedCount = summary.failedCount,
                    summaryText = summaryMsg,
                    lastLog = summaryMsg,
                )
            )
            PhoneBridgeHub.appendLog(summaryMsg)
            PhoneBridgeHub.notifyDataChanged()
            PhoneBridgeHub.emitWsEvent(
                BridgeWsEvent(
                    type = BridgeConstants.WS_EVENT_JOB_COMPLETED,
                    jobId = jobId,
                    done = req.targets.size,
                    total = req.targets.size,
                    successCount = summary.successCount,
                    skippedCount = summary.skippedCount,
                    failedCount = summary.failedCount,
                    message = summaryMsg,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        } catch (e: Exception) {
            val err = "远程修复异常：${e.message}"
            PhoneBridgeHub.updateJobStatus(
                BridgeJobStatusResponse(
                    jobId = jobId,
                    operationTitle = req.operationTitle,
                    isRunning = false,
                    done = 0,
                    total = req.targets.size,
                    failedCount = req.targets.size,
                    summaryText = err,
                    lastLog = err,
                )
            )
            PhoneBridgeHub.appendLog("[!] $err")
            PhoneBridgeHub.emitWsEvent(
                BridgeWsEvent(
                    type = BridgeConstants.WS_EVENT_JOB_COMPLETED,
                    jobId = jobId,
                    failedCount = req.targets.size,
                    message = err,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        }
    }

    private fun ApplicationCall.isBridgeAuthorized(): Boolean {
        val remote = request.origin.remoteAddress.trim()
        val isLoopback = remote == "127.0.0.1" || remote == "::1" || remote == "0:0:0:0:0:0:0:1" || remote.equals("localhost", true)
        if (isLoopback) return true
        val provided = request.headers[BridgeConstants.HEADER_TOKEN]?.trim()
            ?: request.queryParameters["token"]?.trim()
        return !provided.isNullOrBlank() && provided == PhoneBridgeHub.currentPairingCode()
    }

    private suspend fun ApplicationCall.requireBridgeAuth(): Boolean {
        if (isBridgeAuthorized()) return true
        respond(HttpStatusCode.Unauthorized, "Wi-Fi 联机需要正确的 6 位配对码 (X-MTF-Token)")
        return false
    }

    private fun loadPrefs(context: Context) =
        AndroidPrefsStore(File(context.filesDir, "android_prefs.json")).load()

    private fun loadOrBakeThumbnailBytes(
        context: Context,
        mediaId: Long,
        mtimeSec: Long,
        isVideo: Boolean,
        sizePx: Int,
    ): ByteArray? {
        val cacheRoot = FastThumbDiskCache.cacheRootDir(context)
        if (mtimeSec > 0L) {
            val cached = FastThumbDiskCache.resolveCacheFile(cacheRoot, mediaId, mtimeSec)
            if (cached.exists() && cached.length() > 0L) {
                return runCatching { cached.readBytes() }.getOrNull()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = ContentUris.withAppendedId(
                if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaId,
            )
            val bmp = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            }.getOrNull()
            if (bmp != null) {
                return try {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                    val out = baos.toByteArray()
                    if (mtimeSec > 0L && out.isNotEmpty()) {
                        runCatching {
                            val target = FastThumbDiskCache.resolveCacheFile(cacheRoot, mediaId, mtimeSec)
                            target.parentFile?.mkdirs()
                            target.writeBytes(out)
                        }
                    }
                    out
                } finally {
                    bmp.recycle()
                }
            }
        }
        return null
    }

    private fun resolveSafeExternalDir(rawPath: String): File? {
        val extRoot = Environment.getExternalStorageDirectory().canonicalFile
        val normalized = when {
            rawPath.startsWith("/sdcard/", ignoreCase = true) ->
                File(extRoot, rawPath.removePrefix("/sdcard/"))
            rawPath.equals("/sdcard", ignoreCase = true) -> extRoot
            rawPath.startsWith("/storage/emulated/0/", ignoreCase = true) ->
                File(extRoot, rawPath.removePrefix("/storage/emulated/0/"))
            rawPath.startsWith("/") -> File(rawPath)
            else -> File(extRoot, rawPath)
        }.canonicalFile
        return if (normalized.path == extRoot.path || normalized.path.startsWith(extRoot.path + File.separator)) {
            normalized
        } else {
            null
        }
    }

    private fun resolveUniqueTargetFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = candidate.nameWithoutExtension
        val ext = candidate.extension
        var idx = 1
        while (idx < 9999) {
            val next = File(dir, if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx")
            if (!next.exists()) return next
            idx++
        }
        return File(dir, "${base}_${System.currentTimeMillis()}.$ext")
    }

    private fun decodeHeaderUtf8(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun parseDisplayTime(raw: String): LocalDateTimeParts? {
        val clean = raw.trim()
        val m = Regex("""^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2}):(\d{2})$""").matchEntire(clean) ?: return null
        return runCatching {
            LocalDateTimeParts(
                year = m.groupValues[1].toInt(),
                month = m.groupValues[2].toInt(),
                day = m.groupValues[3].toInt(),
                hour = m.groupValues[4].toInt(),
                minute = m.groupValues[5].toInt(),
                second = m.groupValues[6].toInt(),
            )
        }.getOrNull()
    }

    private fun collectLocalIpv4Addresses(): List<String> = runCatching {
        val ips = mutableListOf<String>()
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val host = addr.hostAddress.orEmpty()
                    if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                        ips.add(host)
                    }
                }
            }
        }
        ips.distinct()
    }.getOrDefault(emptyList())

    private fun stopServerOnly() {
        runCatching { server?.stop(gracePeriodMillis = 250, timeoutMillis = 1_000) }
        server = null
    }

    private fun stopServerAndSelf() {
        stopServerOnly()
        PhoneBridgeHub.markStopped(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopServerOnly()
        PhoneBridgeHub.markStopped(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "电脑联机协同服务",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "保持 USB / Wi-Fi 联机通道活跃，用于电脑大屏遥控修图与保时间戳直推"
                }
                mgr.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, PhoneBridgeService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Shiori DCIM 电脑联机")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "停止联机", stopPending)
            .build()
    }

    private fun updateNotification(contentText: String) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    companion object {
        const val ACTION_START = "io.github.nanodaovo.shioridcim.android.action.START_BRIDGE"
        const val ACTION_STOP = "io.github.nanodaovo.shioridcim.android.action.STOP_BRIDGE"
        const val EXTRA_PORT = "bridge_port"
        private const val CHANNEL_ID = "mtf_phone_bridge_channel"
        private const val NOTIFICATION_ID = 4201
    }
}
