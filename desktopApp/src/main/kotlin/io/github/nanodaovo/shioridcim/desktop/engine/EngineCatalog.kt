package io.github.nanodaovo.shioridcim.desktop.engine

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * ============================================================================
 * M4.3 桌面端四大引擎零服务端目录清单与官方直链解析器（借鉴 Filee 零后端方案）
 *
 * 【零服务端原则】
 * - 不托管任何第三方二进制包，所有下载链接直接指向上游官方发布渠道；
 * - 对永恒最新直链（Google ADB、Gyan/BtbN FFmpeg）直接请求；
 * - 对带版本号的官方源（ExifTool `ver.txt`、ImageMagick 官方归档 / GitHub Latest API）动态解析最新版；
 * - 可选支持用户填入下载镜像 / GitHub 加速前缀（留空即直连官方源）。
 * ============================================================================
 */
enum class EngineId(
    val id: String,
    val displayName: String,
    val primaryExeName: String,
    val exeAliases: List<String>,
    val estimatedSizeLabel: String,
    val recommended: Boolean,
    val homepageUrl: String,
    val versionArgs: List<String>,
) {
    EXIFTOOL(
        id = "exiftool",
        displayName = "ExifTool",
        primaryExeName = "exiftool.exe",
        exeAliases = listOf("exiftool.exe", "ExifTool.exe", "exiftool(-k).exe"),
        estimatedSizeLabel = "~10 MB",
        recommended = true,
        homepageUrl = "https://exiftool.org/",
        versionArgs = listOf("-ver"),
    ),
    FFMPEG(
        id = "ffmpeg",
        displayName = "FFmpeg",
        primaryExeName = "ffmpeg.exe",
        exeAliases = listOf("ffmpeg.exe"),
        estimatedSizeLabel = "~85 MB",
        recommended = true,
        homepageUrl = "https://www.gyan.dev/ffmpeg/builds/",
        versionArgs = listOf("-version"),
    ),
    IMAGEMAGICK(
        id = "imagemagick",
        displayName = "ImageMagick",
        primaryExeName = "magick.exe",
        exeAliases = listOf("magick.exe"),
        estimatedSizeLabel = "~40 MB",
        recommended = false,
        homepageUrl = "https://imagemagick.org/script/download.php#windows",
        versionArgs = listOf("-version"),
    ),
    ADB(
        id = "adb",
        displayName = "ADB",
        primaryExeName = "adb.exe",
        exeAliases = listOf("adb.exe"),
        estimatedSizeLabel = "~7 MB",
        recommended = false,
        homepageUrl = "https://developer.android.com/tools/releases/platform-tools",
        versionArgs = listOf("--version"),
    ),
    ;

    companion object {
        fun fromId(id: String): EngineId? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

object EngineCatalog {

    private val looseJson = Json { ignoreUnknownKeys = true }

    private const val ADB_OFFICIAL_WIN_ZIP =
        "https://dl.google.com/android/repository/platform-tools-latest-windows.zip"
    private const val FFMPEG_GYAN_ESSENTIALS_ZIP =
        "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip"
    private const val FFMPEG_BTBN_GITHUB_ZIP =
        "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip"
    private const val EXIFTOOL_VER_TXT = "https://exiftool.org/ver.txt"
    private const val IMAGEMAGICK_GITHUB_API =
        "https://api.github.com/repos/ImageMagick/ImageMagick/releases/latest"
    private const val IMAGEMAGICK_ARCHIVE_INDEX = "https://imagemagick.org/archive/binaries/"

    /**
     * 规范化可选下载镜像 / 加速前缀并作用于 GitHub 下载链接（留空则原样直连）
     */
    fun applyMirrorPrefix(url: String, mirrorPrefix: String): String {
        val raw = mirrorPrefix.trim()
        if (raw.isEmpty()) return url
        val normalizedPrefix = if (raw.endsWith("/")) raw else "$raw/"
        val isGitHubAsset = url.startsWith("https://github.com/", ignoreCase = true) ||
            url.startsWith("https://objects.githubusercontent.com/", ignoreCase = true)
        if (!isGitHubAsset) return url
        if (url.startsWith(normalizedPrefix, ignoreCase = true)) return url
        return normalizedPrefix + url
    }

    /**
     * 零服务端动态解析某引擎的候选官方下载直链列表（按优先级排序，前一个失败自动尝试下一个）
     */
    suspend fun resolveDownloadUrls(
        engine: EngineId,
        httpClient: HttpClient,
        mirrorPrefix: String = "",
    ): List<String> {
        val hasMirror = mirrorPrefix.isNotBlank()
        val rawUrls = when (engine) {
            EngineId.ADB -> listOf(ADB_OFFICIAL_WIN_ZIP)

            EngineId.FFMPEG -> if (hasMirror) {
                // 用户配置了 GitHub 镜像加速前缀时，优先走 GitHub 官方 BtbN 构建以享受加速
                listOf(FFMPEG_BTBN_GITHUB_ZIP, FFMPEG_GYAN_ESSENTIALS_ZIP)
            } else {
                listOf(FFMPEG_GYAN_ESSENTIALS_ZIP, FFMPEG_BTBN_GITHUB_ZIP)
            }

            EngineId.EXIFTOOL -> resolveExifToolUrls(httpClient)

            EngineId.IMAGEMAGICK -> resolveImageMagickUrls(httpClient, preferGitHub = hasMirror)
        }
        return rawUrls.map { applyMirrorPrefix(it, mirrorPrefix) }.distinct()
    }

    private suspend fun resolveExifToolUrls(httpClient: HttpClient): List<String> {
        val out = mutableListOf<String>()
        runCatching {
            val verText = httpClient.get(EXIFTOOL_VER_TXT).bodyAsText().trim()
            val cleanVer = Regex("""^\d+\.\d+(?:\.\d+)?""").find(verText)?.value
            if (!cleanVer.isNullOrBlank()) {
                out += "https://exiftool.org/exiftool-${cleanVer}_64.zip"
                out += "https://sourceforge.net/projects/exiftool/files/exiftool-${cleanVer}_64.zip/download"
            }
        }
        // 解析官网首页链接作二次兜底
        if (out.isEmpty()) {
            runCatching {
                val html = httpClient.get("https://exiftool.org/").bodyAsText()
                val match = Regex("""exiftool-\d+\.\d+(?:\.\d+)?_64\.zip""").find(html)?.value
                if (!match.isNullOrBlank()) {
                    out += "https://exiftool.org/$match"
                }
            }
        }
        return out
    }

    private suspend fun resolveImageMagickUrls(
        httpClient: HttpClient,
        preferGitHub: Boolean,
    ): List<String> {
        val githubUrls = mutableListOf<String>()
        val officialUrls = mutableListOf<String>()

        suspend fun fetchGitHub() {
            runCatching {
                val text = httpClient.get(IMAGEMAGICK_GITHUB_API) {
                    header("Accept", "application/vnd.github+json")
                    header("User-Agent", "Shiori-DCIM")
                }.bodyAsText()
                val assets = looseJson.parseToJsonElement(text).jsonObject["assets"]?.jsonArray.orEmpty()
                val candidates = assets.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                    val dlUrl = obj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                    if (dlUrl.isNotBlank() && name.contains("portable", ignoreCase = true) &&
                        name.contains("Q16", ignoreCase = true) &&
                        name.endsWith("x64.zip", ignoreCase = true)
                    ) {
                        name to dlUrl
                    } else {
                        null
                    }
                }
                // 优先 Q16-HDRI-x64.zip，其次普通 Q16-x64.zip
                candidates.sortedByDescending { it.first.contains("HDRI", ignoreCase = true) }
                    .forEach { githubUrls += it.second }
            }
        }

        suspend fun fetchArchiveIndex() {
            runCatching {
                val html = httpClient.get(IMAGEMAGICK_ARCHIVE_INDEX).bodyAsText()
                val regex = Regex("""ImageMagick-7\.[0-9.\-]+-portable-Q16(?:-HDRI)?-x64\.zip""")
                val matches = regex.findAll(html).map { it.value }.distinct().toList()
                val sorted = matches.sortedWith(
                    compareByDescending<String> { it.contains("HDRI", ignoreCase = true) }
                        .thenByDescending { it }
                )
                sorted.forEach { officialUrls += "$IMAGEMAGICK_ARCHIVE_INDEX$it" }
            }
        }

        if (preferGitHub) {
            fetchGitHub()
            fetchArchiveIndex()
            return githubUrls + officialUrls
        } else {
            fetchArchiveIndex()
            fetchGitHub()
            return officialUrls + githubUrls
        }
    }
}
