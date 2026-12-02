package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.time.Instant

/**
 * ============================================================================
 * Windows 外部工具链发现与安全执行器（FFmpeg / ExifTool / ImageMagick / ADB）
 *
 * 【为什么封装这一层？】
 * 1. 自动扫描本机多处可能路径（项目 tools/bin、系统 PATH、WinGet 软链、本机 Android SDK、AppData），
 *    用户装完工具无需手动配环境变量也能直接找到！
 * 2. 严格遵守工程避坑规范 #1：调用 ExifTool 一律写入无 BOM UTF-8 参数文件通过 `-@` 传入，
 *    配合 `-charset filename=utf8`，彻底杜绝 Windows 中文路径乱码或命令行超长报错！
 * ============================================================================
 */

/** 检测到的外部工具路径汇总 */
data class ToolChainStatus(
    val ffmpegPath: String? = null,
    val exifToolPath: String? = null,
    val magickPath: String? = null,
    val adbPath: String? = null,
) {
    val hasFfmpeg: Boolean get() = !ffmpegPath.isNullOrBlank()
    val hasExifTool: Boolean get() = !exifToolPath.isNullOrBlank()
    val hasMagick: Boolean get() = !magickPath.isNullOrBlank()
    val hasAdb: Boolean get() = !adbPath.isNullOrBlank()
}

/** 单次外部命令执行结果 */
data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
) {
    val isSuccess: Boolean get() = exitCode == 0
    val combinedOutput: String get() = listOf(stdout, stderr).filter { it.isNotBlank() }.joinToString("\n")
}

object ExternalTools {

    /**
     * 自动探测 Windows 本机已安装的 4 个核心外部工具
     * 查找优先级：单引擎指认 -> 便携托管目录 (<dataRoot>/tools) -> 旧版自定义目录 -> 内置目录 -> 系统 PATH
     */
    fun detectToolChain(
        projectRoot: File = guessProjectRoot(),
        customToolsDir: String = "",
        engineOverrides: Map<String, String> = emptyMap(),
    ): ToolChainStatus {
        return EngineProbe.resolveQuickToolChain(
            settings = io.github.nanodaovo.shioridcim.core.domain.AppSettings(
                customToolsDir = customToolsDir,
                engineOverrides = engineOverrides,
            ),
            projectRoot = projectRoot,
        )
    }

    /**
     * 安全调用 ExifTool：自动通过 UTF-8 无 BOM 临时参数文件（-@ args.txt）传参，
     * 完美支持任意中文目录、空格文件名以及超长批量参数！
     */
    suspend fun runExifTool(
        exifToolPath: String,
        args: List<String>,
    ): CommandResult = withContext(Dispatchers.IO) {
        val tempArgFile = DesktopAppPaths.createPortableTempFile("mtf_exif_args_", ".txt")
        try {
            // 强制告诉 ExifTool 后续文件名一律按 UTF-8 解码
            val fullArgs = listOf("-charset", "filename=utf8") + args
            // 必须写无 BOM UTF-8（Java StandardCharsets.UTF_8 默认就是无 BOM！）
            tempArgFile.writeText(fullArgs.joinToString("\n"), StandardCharsets.UTF_8)
            runProcessInternal(listOf(exifToolPath, "-@", tempArgFile.absolutePath))
        } finally {
            tempArgFile.delete()
        }
    }

    /**
     * 执行任意外部命令行进程（如 FFmpeg / ImageMagick / ADB），异步读取输出避免死锁
     */
    suspend fun runProcess(command: List<String>): CommandResult = withContext(Dispatchers.IO) {
        runProcessInternal(command)
    }

    /**
     * 同步修改文件系统的【修改时间 (LastWriteTime)】与【创建时间 (CreationTime)】
     * 彻底杜绝 Windows 资源管理器把新建文件创建时间显示成“今天”的问题！
     */
    fun setFileTimestamps(
        file: File,
        localTime: LocalDateTimeParts,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    ) {
        val epochMillis = localTime.toUtcEpochMillis(tzOffsetMinutes)
        val fileTime = FileTime.from(Instant.ofEpochMilli(epochMillis))
        val path = file.toPath()
        // 1. 先改修改时间（mtime）
        Files.setLastModifiedTime(path, fileTime)
        // 2. 再改 Windows 创建时间（CreationTime，失败时静默降级不影响主流程）
        runCatching {
            Files.setAttribute(path, "basic:creationTime", fileTime)
        }
    }

    /**
     * 绕开 Windows MTP，通过 ADB 直接将文件推送到 Android 手机指定相册目录，
     * 自动用 `touch -t` 还原精确修改时间，并用 Android 11+ `scan_file` 接口立刻刷新媒体库！
     */
    suspend fun pushFilesToAndroidViaAdb(
        adbPath: String,
        files: List<File>,
        remoteDir: String = "/sdcard/DCIM/Shiori_DCIM_Output",
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        onProgress: (index: Int, total: Int, logLine: String) -> Unit = { _, _, _ -> },
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val devRes = runProcessInternal(listOf(adbPath, "devices"))
        if (!devRes.stdout.contains("\tdevice")) {
            return@withContext 0 to "未检测到已授权的 Android 设备！请确认手机已开启【USB 调试】并在弹窗点允许。"
        }

        // 确保手机端目标相册文件夹存在
        runProcessInternal(listOf(adbPath, "shell", "mkdir", "-p", remoteDir))

        var okCount = 0
        files.forEachIndexed { idx, file ->
            val remotePath = "$remoteDir/${file.name}"
            onProgress(idx + 1, files.size, "正在推送 (${idx + 1}/${files.size}): ${file.name}")

            val pushRes = runProcessInternal(listOf(adbPath, "push", file.absolutePath, remotePath))
            if (!pushRes.isSuccess) {
                onProgress(idx + 1, files.size, "[失败] 推送 ${file.name} 失败: ${pushRes.combinedOutput}")
                return@forEachIndexed
            }

            // 按文件当前的本地修改时间格式化为 touch -t YYYYMMDDhhmm.ss，锁定精准 mtime
            val mtimeParts = LocalDateTimeParts.fromUtcEpochSeconds(file.lastModified() / 1_000L, tzOffsetMinutes)
            val touchStamp = "${mtimeParts.year.toString().padStart(4, '0')}" +
                "${mtimeParts.month.toString().padStart(2, '0')}" +
                "${mtimeParts.day.toString().padStart(2, '0')}" +
                "${mtimeParts.hour.toString().padStart(2, '0')}" +
                "${mtimeParts.minute.toString().padStart(2, '0')}." +
                mtimeParts.second.toString().padStart(2, '0')

            runProcessInternal(listOf(adbPath, "shell", "touch -t $touchStamp \"$remotePath\""))
            // 双保险触发系统媒体库扫描
            runProcessInternal(listOf(adbPath, "shell", "content call --uri content://media/ --method scan_file --arg \"$remotePath\""))
            runProcessInternal(listOf(adbPath, "shell", "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d \"file://$remotePath\""))

            okCount++
            onProgress(idx + 1, files.size, "[已入库] $remotePath (mtime=${mtimeParts.toDisplayString()})")
        }

        okCount to "推送完成：$okCount / ${files.size} 个文件已入库至 $remoteDir"
    }

    /** USB 已连接的 Android 设备简要信息（通过 `adb devices -l` 解析） */
    data class AdbDeviceInfo(
        val serial: String,
        val state: String,
        val model: String = "",
    ) {
        val isOnline: Boolean get() = state == "device"
        val displayName: String get() = if (model.isNotBlank()) "$model ($serial)" else serial
    }

    /** 枚举当前通过 USB 连接到电脑的 Android 设备 */
    suspend fun listConnectedAdbDevices(adbPath: String): List<AdbDeviceInfo> = withContext(Dispatchers.IO) {
        val res = runProcessInternal(listOf(adbPath, "devices", "-l"))
        if (!res.isSuccess) return@withContext emptyList()
        res.stdout.lineSequence()
            .drop(1)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("*") }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size < 2) return@mapNotNull null
                val serial = parts[0]
                val state = parts[1]
                val model = parts.firstOrNull { it.startsWith("model:") }
                    ?.substringAfter("model:")
                    ?.replace('_', ' ')
                    .orEmpty()
                AdbDeviceInfo(serial = serial, state = state, model = model)
            }
            .toList()
    }

    /**
     * 建立 USB `adb forward` 本地端口转发隧道（将电脑 `127.0.0.1:<localPort>` 映射到手机 `127.0.0.1:<remotePort>`），
     * 彻底绕开 Windows MTP 与局域网路由器隔离，享受 USB 3.0 级高速低延迟直连！
     */
    suspend fun setupAdbForward(
        adbPath: String,
        localPort: Int,
        remotePort: Int = localPort,
        serial: String? = null,
    ): CommandResult = withContext(Dispatchers.IO) {
        val cmd = mutableListOf(adbPath)
        if (!serial.isNullOrBlank()) {
            cmd += listOf("-s", serial)
        }
        cmd += listOf("forward", "tcp:$localPort", "tcp:$remotePort")
        runProcessInternal(cmd)
    }

    /** 断开并移除指定端口的 `adb forward` 映射 */
    suspend fun removeAdbForward(
        adbPath: String,
        localPort: Int,
        serial: String? = null,
    ): CommandResult = withContext(Dispatchers.IO) {
        val cmd = mutableListOf(adbPath)
        if (!serial.isNullOrBlank()) {
            cmd += listOf("-s", serial)
        }
        cmd += listOf("forward", "--remove", "tcp:$localPort")
        runProcessInternal(cmd)
    }

    /** 推断项目根目录（兼容从 MediaTimeFixer 或 MediaTimeFixer/desktopApp 启动） */
    fun guessProjectRoot(): File {
        val cwd = File(System.getProperty("user.dir")).canonicalFile
        return if (File(cwd, "settings.gradle.kts").exists()) {
            cwd
        } else if (cwd.parentFile != null && File(cwd.parentFile, "settings.gradle.kts").exists()) {
            cwd.parentFile
        } else {
            cwd
        }
    }

    // ==================== 内部进程执行 ====================

    private fun runProcessInternal(command: List<String>): CommandResult {
        return try {
            val proc = ProcessBuilder(command).start()
            // 分别消费 stdout 与 stderr，防止缓冲区满导致进程卡死
            var outText = ""
            var errText = ""
            val tOut = Thread {
                outText = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
            }
            val tErr = Thread {
                errText = proc.errorStream.bufferedReader(StandardCharsets.UTF_8).readText()
            }
            tOut.start()
            tErr.start()
            val code = proc.waitFor()
            tOut.join(5_000)
            tErr.join(5_000)
            CommandResult(code, outText.trim(), errText.trim())
        } catch (e: Exception) {
            CommandResult(-1, "", "启动进程异常: ${e.message}")
        }
    }
}
