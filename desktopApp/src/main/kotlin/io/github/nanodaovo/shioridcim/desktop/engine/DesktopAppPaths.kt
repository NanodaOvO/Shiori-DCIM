package io.github.nanodaovo.shioridcim.desktop.engine

import java.io.File
import java.nio.file.Files

/**
 * ============================================================================
 * Shiori DCIM 桌面端纯便携路径中心（M4.3：零 C 盘黑箱污染单一真相源）
 *
 * 【核心原则】
 * 所有配置、时光机快照、缩略图缓存、按需下载的引擎以及临时文件，全部透明落盘在统一便携数据目录内，
 * 绝不向 `C:\Users\<User>\.mediatimefixer` 或 `C:\Users\<User>\AppData\Local\Temp` 静默写文件！
 *
 * 【目录解析顺序】
 * 1. 显式覆盖：JVM `-Dshiori.dataDir=...` 或环境变量 `SHIORI_DCIM_DATA_DIR`（便于单测隔离或高级自定义）；
 * 2. 打包便携态：`jpackage.app-path` 存在（或运行于含 `Shiori DCIM.exe` 的打包目录）→ `<Shiori DCIM.exe 同级目录>\data\`；
 * 3. 开发调试态（Gradle `:desktopApp:run` / IDE）→ `<工程父目录>\Shiori DCIM FILE`（即 `D:\workplace\Shiori DCIM FILE`），
 *    既不污染 C 盘，也不把大体积引擎和缓存塞进 Git 代码仓。
 * ============================================================================
 */
object DesktopAppPaths {

    enum class DataRootMode {
        PORTABLE_PACKAGED,
        DEV_WORKSPACE,
        CUSTOM_OVERRIDE,
    }

    data class ResolvedDataRoot(
        val rootDir: File,
        val mode: DataRootMode,
        val appExecutableDir: File? = null,
    )

    private const val PROP_DATA_DIR = "shiori.dataDir"
    private const val ENV_DATA_DIR = "SHIORI_DCIM_DATA_DIR"
    private const val DEV_DATA_FOLDER_NAME = "Shiori DCIM FILE"

    /**
     * 解析当前生效的便携数据根目录（可测试、无副作用）
     */
    fun resolveDataRoot(
        explicitDirOverride: String? = System.getProperty(PROP_DATA_DIR)?.takeIf { it.isNotBlank() }
            ?: System.getenv(ENV_DATA_DIR)?.takeIf { it.isNotBlank() },
        jpackageAppPath: String? = System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() },
        projectRoot: File = ExternalTools.guessProjectRoot(),
    ): ResolvedDataRoot {
        // 1. 显式指定（单测或命令行覆盖）
        if (!explicitDirOverride.isNullOrBlank()) {
            return ResolvedDataRoot(
                rootDir = File(explicitDirOverride.trim()).absoluteFile,
                mode = DataRootMode.CUSTOM_OVERRIDE,
            )
        }

        // 2. jpackage 正式打包运行态：<Shiori DCIM.exe 同级目录>\data
        if (!jpackageAppPath.isNullOrBlank()) {
            val exeFile = File(jpackageAppPath.trim()).absoluteFile
            val exeDir = exeFile.parentFile ?: exeFile
            return ResolvedDataRoot(
                rootDir = File(exeDir, "data"),
                mode = DataRootMode.PORTABLE_PACKAGED,
                appExecutableDir = exeDir,
            )
        }

        // 2b. 兼容直接从 app-image 目录启动但未传 jpackage.app-path 的场景
        val detectedExeDir = detectPackagedExecutableDir()
        if (detectedExeDir != null) {
            return ResolvedDataRoot(
                rootDir = File(detectedExeDir, "data"),
                mode = DataRootMode.PORTABLE_PACKAGED,
                appExecutableDir = detectedExeDir,
            )
        }

        // 3. 开发调试态：与源码仓库同级的 `<parent>\Shiori DCIM FILE`（如 D:\workplace\Shiori DCIM FILE）
        val devParent = projectRoot.canonicalFile.parentFile ?: projectRoot.canonicalFile
        return ResolvedDataRoot(
            rootDir = File(devParent, DEV_DATA_FOLDER_NAME),
            mode = DataRootMode.DEV_WORKSPACE,
            appExecutableDir = null,
        )
    }

    fun dataRootDir(): File = resolveDataRoot().rootDir

    fun settingsFile(): File = File(dataRootDir(), "settings.json")

    fun undoHistoryFile(): File = File(dataRootDir(), "undo_history.json")

    fun thumbCacheDir(): File = File(dataRootDir(), "thumb_cache")

    fun managedToolsDir(): File = File(dataRootDir(), "tools")

    fun managedEngineDir(engineId: String): File = File(managedToolsDir(), engineId)

    fun tempDir(): File = File(dataRootDir(), "tmp").apply { mkdirs() }

    /**
     * 在便携数据目录 `<dataRoot>/tmp` 下创建临时文件（绝不写入 C 盘系统 Temp！）
     */
    fun createPortableTempFile(prefix: String, suffix: String): File {
        val dir = tempDir()
        return Files.createTempFile(dir.toPath(), prefix, suffix).toFile()
    }

    /**
     * 在便携数据目录 `<dataRoot>/tmp` 下创建临时目录（用于下载解压暂存，同盘原子移动零拷贝）
     */
    fun createPortableTempDir(prefix: String): File {
        val dir = tempDir()
        return Files.createTempDirectory(dir.toPath(), prefix).toFile()
    }

    /**
     * 启动时清理上次异常退出遗留的临时残片（不影响正在进行中的任务）
     */
    fun cleanupStaleTempFiles(maxAgeMillis: Long = 12L * 60L * 60L * 1000L) {
        val dir = File(dataRootDir(), "tmp")
        if (!dir.exists() || !dir.isDirectory) return
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        dir.listFiles()?.forEach { entry ->
            if (entry.lastModified() < cutoff) {
                runCatching { entry.deleteRecursively() }
            }
        }
    }

    /**
     * 返回所有可能存放「随安装包内置引擎（Full 版 / 开发态）」的只读目录列表
     */
    fun bundledToolsCandidates(projectRoot: File = ExternalTools.guessProjectRoot()): List<File> {
        val resolved = resolveDataRoot(projectRoot = projectRoot)
        return buildList {
            resolved.appExecutableDir?.let { exeDir ->
                add(File(exeDir, "app/resources/bin"))
                add(File(exeDir, "bin"))
                add(File(exeDir, "tools"))
            }
            add(File(projectRoot, "desktopApp/src/main/resources/bin"))
            add(File(projectRoot, "tools/bin"))
            add(File(projectRoot, "tools"))
        }.distinctBy { runCatching { it.canonicalPath.lowercase() }.getOrDefault(it.absolutePath.lowercase()) }
    }

    private fun detectPackagedExecutableDir(): File? {
        return runCatching {
            val uri = DesktopAppPaths::class.java.protectionDomain?.codeSource?.location?.toURI() ?: return null
            val jarOrDir = File(uri).canonicalFile
            val appDir = if (jarOrDir.isFile) jarOrDir.parentFile else jarOrDir
            if (appDir != null && appDir.name.equals("app", ignoreCase = true)) {
                val parent = appDir.parentFile ?: return null
                val hasExe = parent.listFiles()?.any { it.isFile && it.extension.equals("exe", ignoreCase = true) } == true
                val hasGradle = File(parent, "settings.gradle.kts").exists()
                if (hasExe && !hasGradle) return parent
            }
            null
        }.getOrNull()
    }
}
