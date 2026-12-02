package io.github.nanodaovo.shioridcim.desktop.engine

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

/**
 * ============================================================================
 * M4.3 桌面端引擎零服务端在线下载、离线 .zip 导入、安全装配与校验安装器
 *
 * 【零 C 盘污染承诺】
 * - 所有下载暂存 `.zip.part` 与解压暂存目录一律落于 `DesktopAppPaths.tempDir()`（即 `<dataRoot>/tmp`）；
 * - 最终落盘目录为 `DesktopAppPaths.managedEngineDir(engine.id)`（即 `<dataRoot>/tools/<engine>`）；
 * - 替换前强制执行一次目标可执行文件版本冒烟验证，确保不缺 DLL / `exiftool_files` 且真实可运行！
 * ============================================================================
 */
sealed class EngineInstallProgress {
    abstract val engine: EngineId

    data class Resolving(override val engine: EngineId) : EngineInstallProgress()
    data class Downloading(
        override val engine: EngineId,
        val bytesRead: Long,
        val totalBytes: Long?,
        val url: String,
    ) : EngineInstallProgress() {
        val ratio: Float?
            get() = totalBytes?.takeIf { it > 0L }?.let { (bytesRead.toFloat() / it.toFloat()).coerceIn(0f, 1f) }
    }

    data class Extracting(override val engine: EngineId, val entriesDone: Int) : EngineInstallProgress()
    data class Verifying(override val engine: EngineId) : EngineInstallProgress()
    data class Completed(
        override val engine: EngineId,
        val installedExePath: String,
        val version: String?,
    ) : EngineInstallProgress()

    data class Failed(override val engine: EngineId, val reason: String) : EngineInstallProgress()
}

data class EngineInstallResult(
    val success: Boolean,
    val exePath: String? = null,
    val version: String? = null,
    val message: String = "",
)

object EngineInstaller {

    private fun buildHttpClient(): HttpClient {
        // 自动探测 Windows 系统 / 环境变量代理（支持 http_proxy / https_proxy / 系统代理）
        val systemProxyUrl = detectSystemHttpProxyUrl()
        return HttpClient(CIO) {
            followRedirects = true
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 60_000
                requestTimeoutMillis = 15L * 60L * 1000L // 允许慢网速下大包下载最长 15 分钟
            }
            if (systemProxyUrl != null) {
                engine {
                    proxy = io.ktor.client.engine.ProxyBuilder.http(io.ktor.http.Url(systemProxyUrl))
                }
            }
        }
    }

    private fun detectSystemHttpProxyUrl(): String? {
        val envProxy = System.getenv("HTTPS_PROXY")
            ?: System.getenv("https_proxy")
            ?: System.getenv("HTTP_PROXY")
            ?: System.getenv("http_proxy")
        if (!envProxy.isNullOrBlank()) return envProxy.trim()

        return runCatching {
            System.setProperty("java.net.useSystemProxies", "true")
            val proxies = ProxySelector.getDefault()?.select(URI("https://github.com/")).orEmpty()
            val httpProxy = proxies.firstOrNull { it.type() == Proxy.Type.HTTP }
            val addr = httpProxy?.address() as? java.net.InetSocketAddress
            if (addr != null) "http://${addr.hostString}:${addr.port}" else null
        }.getOrNull()
    }

    /**
     * 在线零服务端下载并安装指定引擎（流式 64 KB 分块落盘 `<dataRoot>/tmp`，支持随时取消）
     */
    suspend fun installOnline(
        engine: EngineId,
        mirrorPrefix: String = "",
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
        onProgress: (EngineInstallProgress) -> Unit = {},
    ): EngineInstallResult = withContext(Dispatchers.IO) {
        val client = buildHttpClient()
        try {
            onProgress(EngineInstallProgress.Resolving(engine))
            val urls = EngineCatalog.resolveDownloadUrls(engine, client, mirrorPrefix)
            if (urls.isEmpty()) {
                val msg = "无法解析 ${engine.displayName} 官方下载链接，请检查网络或使用「导入压缩包」"
                onProgress(EngineInstallProgress.Failed(engine, msg))
                return@withContext EngineInstallResult(false, message = msg)
            }

            var lastError = ""
            for (url in urls) {
                coroutineContext.ensureActive()
                val tmpZip = createTempInRoot(dataRootDir, "dl_${engine.id}_", ".zip.part")
                try {
                    val dlOk = downloadToFile(client, engine, url, tmpZip, onProgress)
                    if (!dlOk.first) {
                        lastError = dlOk.second
                        tmpZip.delete()
                        continue
                    }
                    val res = installFromLocalZip(
                        engine = engine,
                        zipFile = tmpZip,
                        dataRootDir = dataRootDir,
                        onProgress = onProgress,
                    )
                    if (res.success) return@withContext res
                    lastError = res.message
                } catch (ce: CancellationException) {
                    tmpZip.delete()
                    throw ce
                } catch (e: Exception) {
                    lastError = e.message ?: e::class.simpleName.orEmpty()
                } finally {
                    tmpZip.delete()
                }
            }

            val finalMsg = "下载安装 ${engine.displayName} 失败：$lastError"
            onProgress(EngineInstallProgress.Failed(engine, finalMsg))
            EngineInstallResult(false, message = finalMsg)
        } finally {
            client.close()
        }
    }

    private suspend fun downloadToFile(
        client: HttpClient,
        engine: EngineId,
        url: String,
        targetFile: File,
        onProgress: (EngineInstallProgress) -> Unit,
    ): Pair<Boolean, String> {
        var result: Pair<Boolean, String> = false to "未知下载异常"
        client.prepareGet(url) {
            header("User-Agent", "Shiori-DCIM/0.4.3 (Windows)")
        }.execute { response ->
            if (!response.status.isSuccess()) {
                result = false to "HTTP ${response.status.value} ($url)"
                return@execute
            }
            val total = response.contentLength()
            val channel = response.bodyAsChannel()
            val buf = ByteArray(64 * 1024)
            var downloaded = 0L
            var lastNotifyMs = 0L
            FileOutputStream(targetFile).use { fos ->
                while (true) {
                    coroutineContext.ensureActive()
                    val n = channel.readAvailable(buf, 0, buf.size)
                    if (n < 0) break
                    if (n > 0) {
                        fos.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs >= 100L || (total != null && downloaded >= total)) {
                            lastNotifyMs = now
                            onProgress(EngineInstallProgress.Downloading(engine, downloaded, total, url))
                        }
                    }
                }
            }
            if (downloaded < 4096L) {
                result = false to "下载文件体积异常过小 ($downloaded B)"
            } else {
                result = true to "OK"
            }
        }
        return result
    }

    /**
     * 离线 `.zip` 一键导入安装（带 Zip-Slip 防护 + 引擎专属配套文件装配 + 冒烟可执行验证 + 原子替换）
     */
    suspend fun installFromLocalZip(
        engine: EngineId,
        zipFile: File,
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
        runSmokeTest: Boolean = true,
        onProgress: (EngineInstallProgress) -> Unit = {},
    ): EngineInstallResult = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.isFile) {
            val msg = "压缩包不存在：${zipFile.absolutePath}"
            onProgress(EngineInstallProgress.Failed(engine, msg))
            return@withContext EngineInstallResult(false, message = msg)
        }

        val stageRoot = createTempDirInRoot(dataRootDir, "stage_${engine.id}_")
        val unpackDir = File(stageRoot, "unpack").apply { mkdirs() }
        val assembledDir = File(stageRoot, "assembled").apply { mkdirs() }

        try {
            // 1. 安全解压（带 Zip-Slip 路径穿越防护）
            var count = 0
            ZipFile(zipFile).use { zf ->
                val canonicalUnpack = unpackDir.canonicalPath + File.separator
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    coroutineContext.ensureActive()
                    val entry = entries.nextElement()
                    val outFile = File(unpackDir, entry.name)
                    val outCanonical = outFile.canonicalPath
                    if (!outCanonical.startsWith(canonicalUnpack)) {
                        throw SecurityException("检测到非法压缩包路径（Zip-Slip）：${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        zf.getInputStream(entry).use { input ->
                            FileOutputStream(outFile).use { output -> input.copyTo(output, 64 * 1024) }
                        }
                    }
                    count++
                    if (count % 20 == 0) {
                        onProgress(EngineInstallProgress.Extracting(engine, count))
                    }
                }
            }
            onProgress(EngineInstallProgress.Extracting(engine, count))

            // 2. 按引擎规则提取可执行文件及全部必需配套运行时（DLL / exiftool_files / modules / xml）
            val assembledExe = assembleEngineDirectory(engine, unpackDir, assembledDir)
                ?: run {
                    val msg = "未在压缩包中找到 ${engine.displayName} 主程序（${engine.exeAliases.joinToString(" / ")}）"
                    onProgress(EngineInstallProgress.Failed(engine, msg))
                    return@withContext EngineInstallResult(false, message = msg)
                }

            // 3. 冒烟验证：运行一次版本命令确认无缺 DLL 且真实可用
            onProgress(EngineInstallProgress.Verifying(engine))
            var detectedVersion: String? = null
            if (runSmokeTest) {
                val smoke = ExternalTools.runProcess(listOf(assembledExe.absolutePath) + engine.versionArgs)
                if (!smoke.isSuccess) {
                    val msg = "${engine.displayName} 校验运行失败（可能缺少配套 DLL 或平台不匹配）：${smoke.combinedOutput.take(180)}"
                    onProgress(EngineInstallProgress.Failed(engine, msg))
                    return@withContext EngineInstallResult(false, message = msg)
                }
                detectedVersion = EngineProbe.parseVersionOutput(engine, smoke.combinedOutput)
            }

            // 4. 原子替换目标托管目录（<dataRoot>/tools/<engine>/）
            val toolsParent = File(dataRootDir, "tools").apply { mkdirs() }
            val targetDir = File(toolsParent, engine.id)
            val backupDir = File(toolsParent, ".${engine.id}_bak_${System.nanoTime()}")

            val hadOld = targetDir.exists()
            if (hadOld) {
                if (!targetDir.renameTo(backupDir)) {
                    // 若旧目录短暂被占用则复制覆盖后清理
                    targetDir.deleteRecursively()
                }
            }
            val moved = assembledDir.renameTo(targetDir)
            if (!moved) {
                assembledDir.copyRecursively(targetDir, overwrite = true)
            }
            if (backupDir.exists()) {
                runCatching { backupDir.deleteRecursively() }
            }

            EngineProbe.clearVersionCache()
            val finalExe = File(targetDir, engine.primaryExeName)
            val finalPath = runCatching { finalExe.canonicalPath }.getOrDefault(finalExe.absolutePath)
            onProgress(EngineInstallProgress.Completed(engine, finalPath, detectedVersion))
            EngineInstallResult(
                success = true,
                exePath = finalPath,
                version = detectedVersion,
                message = "已安装 ${engine.displayName}" + (detectedVersion?.let { " v$it" } ?: ""),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = "解压装配 ${engine.displayName} 失败：${e.message}"
            onProgress(EngineInstallProgress.Failed(engine, msg))
            EngineInstallResult(false, message = msg)
        } finally {
            runCatching { stageRoot.deleteRecursively() }
        }
    }

    /**
     * 针对 4 大引擎在 Windows 上的真实运行时依赖执行精准装配
     */
    internal fun assembleEngineDirectory(
        engine: EngineId,
        unpackDir: File,
        assembledDir: File,
    ): File? {
        val foundExe = unpackDir.walkTopDown()
            .filter { it.isFile && engine.exeAliases.any { alias -> it.name.equals(alias, ignoreCase = true) } }
            .sortedBy { it.absolutePath.length }
            .firstOrNull()
            ?: return null

        val srcDir = foundExe.parentFile ?: unpackDir
        val targetExe = File(assembledDir, engine.primaryExeName)

        when (engine) {
            EngineId.EXIFTOOL -> {
                // 复制 exiftool(-k).exe -> exiftool.exe，并完整保留同级 exiftool_files/ 与任意 DLL
                foundExe.copyTo(targetExe, overwrite = true)
                val libDir = File(srcDir, "exiftool_files")
                if (libDir.exists() && libDir.isDirectory) {
                    libDir.copyRecursively(File(assembledDir, "exiftool_files"), overwrite = true)
                }
                srcDir.listFiles()?.filter { it.isFile && it.extension.equals("dll", ignoreCase = true) }?.forEach {
                    it.copyTo(File(assembledDir, it.name), overwrite = true)
                }
            }

            EngineId.FFMPEG -> {
                // 提取 ffmpeg.exe（若为动态链接版则顺带保留同目录 DLL，以及相邻 ffprobe.exe）
                foundExe.copyTo(targetExe, overwrite = true)
                srcDir.listFiles()?.forEach { f ->
                    if (f.isFile && (f.extension.equals("dll", ignoreCase = true) || f.name.equals("ffprobe.exe", ignoreCase = true))) {
                        f.copyTo(File(assembledDir, f.name), overwrite = true)
                    }
                }
            }

            EngineId.IMAGEMAGICK -> {
                // Portable 版完整保留 magick.exe + 运行时 DLL / XML / ICC / CFG 与 modules/（跳过网页文档与卸载器）
                foundExe.copyTo(targetExe, overwrite = true)
                val keepExts = setOf("dll", "xml", "icc", "icm", "cfg")
                srcDir.listFiles()?.forEach { item ->
                    when {
                        item.isFile && item.extension.lowercase() in keepExts -> {
                            item.copyTo(File(assembledDir, item.name), overwrite = true)
                        }
                        item.isDirectory && item.name.equals("modules", ignoreCase = true) -> {
                            item.copyRecursively(File(assembledDir, "modules"), overwrite = true)
                        }
                    }
                }
            }

            EngineId.ADB -> {
                // ADB 强依赖同级 AdbWinApi.dll + AdbWinUsbApi.dll
                foundExe.copyTo(targetExe, overwrite = true)
                srcDir.listFiles()?.filter { it.isFile && it.extension.equals("dll", ignoreCase = true) }?.forEach {
                    it.copyTo(File(assembledDir, it.name), overwrite = true)
                }
            }
        }

        return if (targetExe.exists() && targetExe.isFile) targetExe else null
    }

    /**
     * 安全移除便携托管目录中的某引擎（严格限定仅可删除 `<dataRoot>/tools/<engine>`，绝不触碰用户系统目录！）
     */
    fun removeManagedEngine(
        engine: EngineId,
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
    ): Boolean {
        val toolsRoot = File(dataRootDir, "tools").canonicalFile
        val target = File(toolsRoot, engine.id).canonicalFile
        if (target.parentFile != toolsRoot) return false
        if (!target.exists()) return true
        val ok = target.deleteRecursively()
        EngineProbe.clearVersionCache()
        return ok
    }

    /**
     * 验证用户通过「使用我的程序…」手动选中的 `.exe` 文件是否真实可用，并返回探测版本号
     */
    suspend fun validateCustomExecutable(
        engine: EngineId,
        exeFile: File,
    ): EngineInstallResult = withContext(Dispatchers.IO) {
        if (!exeFile.exists() || !exeFile.isFile) {
            return@withContext EngineInstallResult(false, message = "所选文件不存在")
        }
        val canonical = runCatching { exeFile.canonicalPath }.getOrDefault(exeFile.absolutePath)
        val res = ExternalTools.runProcess(listOf(canonical) + engine.versionArgs)
        if (!res.isSuccess) {
            return@withContext EngineInstallResult(
                success = false,
                message = "无法执行所选程序（退出码 ${res.exitCode}）：${res.combinedOutput.take(140)}",
            )
        }
        val ver = EngineProbe.parseVersionOutput(engine, res.combinedOutput)
        EngineProbe.clearVersionCache()
        EngineInstallResult(
            success = true,
            exePath = canonical,
            version = ver,
            message = "已指认 ${engine.displayName}" + (ver?.let { " v$it" } ?: ""),
        )
    }

    private fun createTempInRoot(dataRootDir: File, prefix: String, suffix: String): File {
        val dir = File(dataRootDir, "tmp").apply { mkdirs() }
        return java.nio.file.Files.createTempFile(dir.toPath(), prefix, suffix).toFile()
    }

    private fun createTempDirInRoot(dataRootDir: File, prefix: String): File {
        val dir = File(dataRootDir, "tmp").apply { mkdirs() }
        return java.nio.file.Files.createTempDirectory(dir.toPath(), prefix).toFile()
    }
}
