package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * ============================================================================
 * M4.3 桌面端引擎全量探测、版本解析与「本机有新版 → 一键改用」引擎
 *
 * 【单引擎生效优先级】
 * 1. 用户单引擎指认（`AppSettings.engineOverrides`）
 * 2. 便携托管目录（`<dataRoot>/tools/<engine>/`：开发态 `D:\workplace\Shiori DCIM FILE\tools\`，打包态 `<exeDir>\data\tools\`）
 * 3. 旧版全局自定义目录（`AppSettings.customToolsDir`，向后兼容）
 * 4. 随包内置目录（`Full` 版 `app/resources/bin` 或开发 `tools/bin`）
 * 5. 系统环境探测（`PATH` / WinGet / Program Files / Android SDK）
 * ============================================================================
 */
enum class EngineSourceKind {
    CUSTOM_OVERRIDE,
    MANAGED_PORTABLE,
    CUSTOM_DIR,
    BUNDLED,
    SYSTEM,
    MISSING,
}

data class EngineCandidate(
    val path: String,
    val source: EngineSourceKind,
    val version: String? = null,
)

data class EngineInspection(
    val engine: EngineId,
    val active: EngineCandidate? = null,
    val allCandidates: List<EngineCandidate> = emptyList(),
    val newerSystemCandidate: EngineCandidate? = null,
    val managedDirBytes: Long = 0L,
) {
    val isReady: Boolean get() = active != null
    val sourceKind: EngineSourceKind get() = active?.source ?: EngineSourceKind.MISSING
    val hasManagedInstall: Boolean get() = managedDirBytes > 0L
}

data class EngineSuiteReport(
    val inspections: Map<EngineId, EngineInspection> = emptyMap(),
    val dataRoot: DesktopAppPaths.ResolvedDataRoot = DesktopAppPaths.resolveDataRoot(),
) {
    fun get(engine: EngineId): EngineInspection = inspections[engine] ?: EngineInspection(engine)

    fun toToolChainStatus(): ToolChainStatus = ToolChainStatus(
        ffmpegPath = inspections[EngineId.FFMPEG]?.active?.path,
        exifToolPath = inspections[EngineId.EXIFTOOL]?.active?.path,
        magickPath = inspections[EngineId.IMAGEMAGICK]?.active?.path,
        adbPath = inspections[EngineId.ADB]?.active?.path,
    )
}

object EngineProbe {

    // 基于 "规范路径|文件大小|mtime" 缓存已探明版本号，避免频繁拉起子进程
    private val versionCache = ConcurrentHashMap<String, String>()

    /**
     * 快速同步解析当前生效的四引擎路径（零子进程阻塞，供主线程即时初始化用）
     */
    fun resolveQuickToolChain(
        settings: AppSettings = AppSettings(),
        projectRoot: File = ExternalTools.guessProjectRoot(),
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
    ): ToolChainStatus {
        fun firstPath(engine: EngineId): String? =
            collectCandidates(engine, settings, projectRoot, dataRootDir).firstOrNull()?.path
        return ToolChainStatus(
            ffmpegPath = firstPath(EngineId.FFMPEG),
            exifToolPath = firstPath(EngineId.EXIFTOOL),
            magickPath = firstPath(EngineId.IMAGEMAGICK),
            adbPath = firstPath(EngineId.ADB),
        )
    }

    /**
     * 完整异步体检 4 大引擎：并发探明生效源版本号、统计便携托管目录体积、并对比是否存在更新的本机系统版
     */
    suspend fun inspectAll(
        settings: AppSettings = AppSettings(),
        projectRoot: File = ExternalTools.guessProjectRoot(),
        dataRoot: DesktopAppPaths.ResolvedDataRoot = DesktopAppPaths.resolveDataRoot(projectRoot = projectRoot),
        includeSystemScan: Boolean = true,
    ): EngineSuiteReport = withContext(Dispatchers.IO) {
        val entries = coroutineScope {
            EngineId.entries.map { engine ->
                async {
                    engine to inspectSingle(
                        engine = engine,
                        settings = settings,
                        projectRoot = projectRoot,
                        dataRootDir = dataRoot.rootDir,
                        includeSystemScan = includeSystemScan,
                    )
                }
            }.awaitAll()
        }
        EngineSuiteReport(
            inspections = entries.toMap(),
            dataRoot = dataRoot,
        )
    }

    suspend fun inspectSingle(
        engine: EngineId,
        settings: AppSettings = AppSettings(),
        projectRoot: File = ExternalTools.guessProjectRoot(),
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
        includeSystemScan: Boolean = true,
    ): EngineInspection = withContext(Dispatchers.IO) {
        val rawCandidates = collectCandidates(
            engine = engine,
            settings = settings,
            projectRoot = projectRoot,
            dataRootDir = dataRootDir,
            includeSystemScan = includeSystemScan,
        )

        val resolvedCandidates = rawCandidates.map { cand ->
            val ver = probeVersionCached(engine, File(cand.path))
            cand.copy(version = ver)
        }

        val active = resolvedCandidates.firstOrNull()
        val newerSystem = findNewerSystemCandidate(active, resolvedCandidates)
        val managedDir = File(File(dataRootDir, "tools"), engine.id)
        val managedBytes = computeDirBytes(managedDir)

        EngineInspection(
            engine = engine,
            active = active,
            allCandidates = resolvedCandidates,
            newerSystemCandidate = newerSystem,
            managedDirBytes = managedBytes,
        )
    }

    /**
     * 按严格优先级收集某个引擎的所有可用二进制路径（并按规范路径去重）
     */
    internal fun collectCandidates(
        engine: EngineId,
        settings: AppSettings,
        projectRoot: File,
        dataRootDir: File,
        includeSystemScan: Boolean = true,
    ): List<EngineCandidate> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<EngineCandidate>()

        fun addIfExists(file: File?, source: EngineSourceKind) {
            if (file == null || !file.exists() || !file.isFile) return
            val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            val key = canonical.lowercase()
            if (seen.add(key)) {
                result += EngineCandidate(path = canonical, source = source)
            }
        }

        fun scanDirForAliases(dir: File?, source: EngineSourceKind) {
            if (dir == null || !dir.exists() || !dir.isDirectory) return
            for (alias in engine.exeAliases) {
                addIfExists(File(dir, alias), source)
            }
        }

        // 1. 单引擎手动指认（最高优先）
        val overridePath = settings.engineOverrides[engine.id]?.trim().orEmpty()
        if (overridePath.isNotEmpty()) {
            val f = File(overridePath)
            if (f.isFile) {
                addIfExists(f, EngineSourceKind.CUSTOM_OVERRIDE)
            } else if (f.isDirectory) {
                scanDirForAliases(f, EngineSourceKind.CUSTOM_OVERRIDE)
            }
        }

        // 2. 便携托管目录（<dataRoot>/tools/<engine>/）
        val managedDir = File(File(dataRootDir, "tools"), engine.id)
        scanDirForAliases(managedDir, EngineSourceKind.MANAGED_PORTABLE)

        // 3. 旧版全局自定义目录（向下兼容）
        val customDir = settings.customToolsDir.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        if (customDir != null) {
            scanDirForAliases(customDir, EngineSourceKind.CUSTOM_DIR)
            scanDirForAliases(File(customDir, engine.id), EngineSourceKind.CUSTOM_DIR)
        }

        // 4. 安装包内置只读目录（Full 版）
        for (bundledRoot in DesktopAppPaths.bundledToolsCandidates(projectRoot)) {
            scanDirForAliases(File(bundledRoot, engine.id), EngineSourceKind.BUNDLED)
            scanDirForAliases(bundledRoot, EngineSourceKind.BUNDLED)
        }

        // 5. 系统环境探测（PATH / WinGet / Program Files / Android SDK）
        if (includeSystemScan) {
            for (sysFile in discoverSystemCandidates(engine)) {
                addIfExists(sysFile, EngineSourceKind.SYSTEM)
            }
        }

        return result
    }

    private fun discoverSystemCandidates(engine: EngineId): List<File> {
        val out = mutableListOf<File>()
        val localAppData = System.getenv("LOCALAPPDATA") ?: ""
        val userHome = System.getProperty("user.home") ?: ""
        val programFiles = System.getenv("ProgramFiles") ?: "C:\\Program Files"
        val wingetLinks = if (localAppData.isNotBlank()) File(localAppData, "Microsoft/WinGet/Links") else null

        // 常见固定安装路径
        when (engine) {
            EngineId.EXIFTOOL -> {
                if (localAppData.isNotBlank()) {
                    out += File(localAppData, "Programs/ExifTool/exiftool.exe")
                    out += File(localAppData, "Programs/ExifTool/ExifTool.exe")
                }
                wingetLinks?.let { out += File(it, "exiftool.exe") }
            }
            EngineId.FFMPEG -> {
                wingetLinks?.let { out += File(it, "ffmpeg.exe") }
            }
            EngineId.IMAGEMAGICK -> {
                wingetLinks?.let { out += File(it, "magick.exe") }
                File(programFiles).listFiles()
                    ?.filter { it.isDirectory && it.name.startsWith("ImageMagick", ignoreCase = true) }
                    ?.sortedByDescending { it.name }
                    ?.forEach { out += File(it, "magick.exe") }
            }
            EngineId.ADB -> {
                val androidHome = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: ""
                if (androidHome.isNotBlank()) out += File(androidHome, "platform-tools/adb.exe")
                if (localAppData.isNotBlank()) out += File(localAppData, "Android/Sdk/platform-tools/adb.exe")
                if (userHome.isNotBlank()) out += File(userHome, "AppData/Local/Android/Sdk/platform-tools/adb.exe")
            }
        }

        // 扫描系统 PATH
        val pathEnv = System.getenv("PATH") ?: System.getenv("Path") ?: ""
        for (dirStr in pathEnv.split(File.pathSeparatorChar)) {
            if (dirStr.isBlank()) continue
            val dir = File(dirStr.trim().trim('"'))
            if (!dir.isDirectory) continue
            for (alias in engine.exeAliases) {
                out += File(dir, alias)
            }
        }

        return out
    }

    /**
     * 查询某可执行文件的版本号（带文件指纹缓存）
     */
    suspend fun probeVersionCached(engine: EngineId, exeFile: File): String? {
        if (!exeFile.exists() || !exeFile.isFile) return null
        val canonical = runCatching { exeFile.canonicalPath }.getOrDefault(exeFile.absolutePath)
        val cacheKey = "${engine.id}|$canonical|${exeFile.length()}|${exeFile.lastModified()}"
        versionCache[cacheKey]?.let { return it.ifEmpty { null } }

        val res = ExternalTools.runProcess(listOf(canonical) + engine.versionArgs)
        val parsed = if (res.isSuccess) parseVersionOutput(engine, res.combinedOutput) else null
        versionCache[cacheKey] = parsed.orEmpty()
        return parsed
    }

    fun clearVersionCache() {
        versionCache.clear()
    }

    /**
     * 解析各引擎版本命令行输出，提取人类可读且可比对的标准版本串
     */
    fun parseVersionOutput(engine: EngineId, output: String): String? {
        val text = output.trim()
        if (text.isEmpty()) return null
        return when (engine) {
            EngineId.EXIFTOOL -> {
                Regex("""(\d+\.\d+(?:\.\d+)?)""").find(text)?.groupValues?.get(1)
            }
            EngineId.FFMPEG -> {
                // 示例：ffmpeg version 9.1-full_build... / ffmpeg version 7.1.1-essentials_build... / n7.1
                Regex("""ffmpeg\s+version\s+[nN]?(\d+\.\d+(?:\.\d+)?)""").find(text)?.groupValues?.get(1)
                    ?: Regex("""ffmpeg\s+version\s+([A-Za-z0-9._-]+)""").find(text)?.groupValues?.get(1)
            }
            EngineId.IMAGEMAGICK -> {
                // 示例：Version: ImageMagick 7.1.2-36 Q16-HDRI x64 ...
                Regex("""ImageMagick\s+(\d+\.\d+\.\d+(?:-\d+)?)""").find(text)?.groupValues?.get(1)
                    ?: Regex("""(\d+\.\d+\.\d+)""").find(text)?.groupValues?.get(1)
            }
            EngineId.ADB -> {
                // 优先取第二行真正随新版递增的 Platform-Tools 版本（如 Version 35.0.2-12147458），否则回退 1.0.41
                Regex("""(?m)^\s*Version\s+(\d+\.\d+\.\d+)""").find(text)?.groupValues?.get(1)
                    ?: Regex("""version\s+(\d+\.\d+\.\d+)""").find(text)?.groupValues?.get(1)
            }
        }
    }

    /**
     * 语义化版本比对（支持 `7.1.2-36`、`13.64`、`9.1`、`35.0.2`）：返回 >0 表示 a > b
     */
    fun compareVersions(a: String?, b: String?): Int {
        if (a.isNullOrBlank() && b.isNullOrBlank()) return 0
        if (a.isNullOrBlank()) return -1
        if (b.isNullOrBlank()) return 1
        val numsA = extractNumericTokens(a)
        val numsB = extractNumericTokens(b)
        if (numsA.isEmpty() || numsB.isEmpty()) return 0
        val maxLen = maxOf(numsA.size, numsB.size)
        for (i in 0 until maxLen) {
            val va = numsA.getOrElse(i) { 0 }
            val vb = numsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun extractNumericTokens(ver: String): List<Int> {
        return Regex("""\d+""").findAll(ver).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    internal fun findNewerSystemCandidate(
        active: EngineCandidate?,
        allCandidates: List<EngineCandidate>,
    ): EngineCandidate? {
        if (active == null) return null
        if (active.source == EngineSourceKind.SYSTEM || active.source == EngineSourceKind.CUSTOM_OVERRIDE) return null
        val activeVer = active.version ?: return null

        return allCandidates
            .asSequence()
            .filter { it.source == EngineSourceKind.SYSTEM && it.path != active.path && !it.version.isNullOrBlank() }
            .filter { compareVersions(it.version, activeVer) > 0 }
            .maxWithOrNull { x, y -> compareVersions(x.version, y.version) }
    }

    private fun computeDirBytes(dir: File): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        var sum = 0L
        dir.walkTopDown().filter { it.isFile }.forEach { sum += it.length() }
        return sum
    }
}
