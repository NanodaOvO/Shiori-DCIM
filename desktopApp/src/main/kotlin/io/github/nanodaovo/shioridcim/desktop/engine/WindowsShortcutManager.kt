package io.github.nanodaovo.shioridcim.desktop.engine

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.Shell32Util
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.platform.win32.WinError
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * ============================================================================
 * M4.3.3 Windows 桌面与开始菜单快捷方式管理器（纯 Win32 COM `IShellLinkW` · 免管理员 · 零残留）
 *
 * 【设计要点】
 * 1. 动态解析 Windows KnownFolders（`FOLDERID_Desktop` 与 `FOLDERID_Programs`），绝不硬编码 `C:\Users\...`，
 *    即使用户把桌面重定向到 D 盘或启用了云同步桌面也能准确落位；
 * 2. 直接通过 JNA 调用 Win32 COM `IShellLinkW` + `IPersistFile` 生成标准 `.lnk` 文件：
 *    - 零外部进程拉起（不调用 PowerShell / wscript，秒级完成且无杀软误报）；
 *    - 原生 UTF-16 Unicode，完美支持中文/日文/空格路径；
 * 3. 双运行态无缝适配：
 *    - 打包便携态：直接指向 `Shiori DCIM.exe`（使用自带 Q 版诗织图标）；
 *    - 开发调试态：复用 `<dataRoot>\dev_launch.argfile` + 无黑框 `javaw.exe` + `<dataRoot>\icons\shiori_icon.ico`；
 * 4. 开关状态始终以磁盘真实 `.lnk` 存在为准；关闭开关立即删除 `.lnk`，若右键菜单也已关闭则联动清理共享辅助文件，真正零残留！
 * ============================================================================
 */
enum class ShortcutLocation {
    DESKTOP,
    START_MENU,
}

data class ShortcutOpResult(
    val success: Boolean,
    val message: String,
    val shortcutPath: String = "",
)

data class ShortcutTargetSpec(
    val targetPath: String,
    val arguments: String,
    val workingDir: String,
    val iconPath: String,
    val iconIndex: Int = 0,
    val description: String = "Shiori DCIM — Media Migration & Timestamp Workbench",
    val summary: String = targetPath,
)

data class ShortcutInspection(
    val targetPath: String,
    val arguments: String,
    val workingDir: String,
    val iconPath: String,
    val iconIndex: Int,
)

object WindowsShortcutManager {

    const val SHORTCUT_FILE_NAME = "Shiori DCIM.lnk"

    private val CLSID_SHELL_LINK = Guid.CLSID("{00021401-0000-0000-C000-000000000046}")
    private val IID_ISHELL_LINK_W = Guid.IID("{000214F9-0000-0000-C000-000000000046}")
    private val IID_IPERSIST_FILE = Guid.IID("{0000010b-0000-0000-C000-000000000046}")

    private const val SW_SHOWNORMAL = 1
    private const val STGM_READ = 0
    private const val SHCNE_UPDATEDIR = 0x00001000
    private const val SHCNF_PATHW = 0x0005

    private interface Shell32NotifyApi : StdCallLibrary {
        fun SHChangeNotify(wEventId: Int, uFlags: Int, dwItem1: WString?, dwItem2: Pointer?)

        companion object {
            val INSTANCE: Shell32NotifyApi? = runCatching {
                Native.load("shell32", Shell32NotifyApi::class.java)
            }.getOrNull()
        }
    }

    private class ShellLinkWCom(pointer: Pointer) : Unknown(pointer) {
        fun getPath(buf: Memory, cch: Int): Int = _invokeNativeInt(3, arrayOf(pointer, buf, cch, null, 0))
        fun setDescription(desc: WString): Int = _invokeNativeInt(7, arrayOf(pointer, desc))
        fun getWorkingDirectory(buf: Memory, cch: Int): Int = _invokeNativeInt(8, arrayOf(pointer, buf, cch))
        fun setWorkingDirectory(dir: WString): Int = _invokeNativeInt(9, arrayOf(pointer, dir))
        fun getArguments(buf: Memory, cch: Int): Int = _invokeNativeInt(10, arrayOf(pointer, buf, cch))
        fun setArguments(args: WString): Int = _invokeNativeInt(11, arrayOf(pointer, args))
        fun setShowCmd(showCmd: Int): Int = _invokeNativeInt(15, arrayOf(pointer, showCmd))
        fun getIconLocation(buf: Memory, cch: Int, iconIndex: IntByReference): Int =
            _invokeNativeInt(16, arrayOf(pointer, buf, cch, iconIndex))
        fun setIconLocation(iconPath: WString, iconIndex: Int): Int =
            _invokeNativeInt(17, arrayOf(pointer, iconPath, iconIndex))
        fun setPath(path: WString): Int = _invokeNativeInt(20, arrayOf(pointer, path))
    }

    private class PersistFileCom(pointer: Pointer) : Unknown(pointer) {
        fun load(filePath: WString, mode: Int): Int = _invokeNativeInt(5, arrayOf(pointer, filePath, mode))
        fun save(filePath: WString, remember: Int): Int = _invokeNativeInt(6, arrayOf(pointer, filePath, remember))
    }

    fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)

    /** 动态解析桌面或当前用户开始菜单 Programs 目录（免硬编码，支持重定向桌面） */
    fun resolveLocationDir(location: ShortcutLocation): File? {
        if (!isWindows()) return null
        val knownPath = runCatching {
            when (location) {
                ShortcutLocation.DESKTOP -> Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Desktop)
                ShortcutLocation.START_MENU -> Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Programs)
            }
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

        if (knownPath != null) {
            return File(knownPath)
        }

        // 极端回退（仍严格指向当前用户目录）
        return when (location) {
            ShortcutLocation.DESKTOP -> {
                val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: return null
                File(home, "Desktop")
            }
            ShortcutLocation.START_MENU -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    ?: System.getProperty("user.home")?.let { "$it\\AppData\\Roaming" }
                    ?: return null
                File(appData, "Microsoft\\Windows\\Start Menu\\Programs")
            }
        }
    }

    fun resolveShortcutFile(location: ShortcutLocation): File? =
        resolveLocationDir(location)?.let { File(it, SHORTCUT_FILE_NAME) }

    fun isShortcutPresent(location: ShortcutLocation): Boolean {
        if (!isWindows()) return false
        return resolveShortcutFile(location)?.isFile == true
    }

    fun hasAnyActiveShortcut(): Boolean =
        isShortcutPresent(ShortcutLocation.DESKTOP) || isShortcutPresent(ShortcutLocation.START_MENU)

    /** 创建或刷新指定位置的 Shiori DCIM 快捷方式 */
    fun createShortcut(
        location: ShortcutLocation,
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
    ): ShortcutOpResult {
        if (!isWindows()) {
            return ShortcutOpResult(false, "仅支持在 Windows 系统创建快捷方式")
        }
        val lnkFile = resolveShortcutFile(location)
            ?: return ShortcutOpResult(false, "未能定位目标系统目录")
        val targetSpec = resolveLaunchTargetSpec(dataRootDir)
            ?: return ShortcutOpResult(false, "未能定位 Shiori DCIM 启动程序路径")

        return createShortcutAtFile(lnkFile, targetSpec)
    }

    /** 彻底删除指定位置的 Shiori DCIM 快捷方式（若所有系统集成均已关闭，联动清理共享辅助文件） */
    fun removeShortcut(
        location: ShortcutLocation,
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
    ): ShortcutOpResult {
        if (!isWindows()) {
            return ShortcutOpResult(true, "非 Windows 平台无需移除")
        }
        val lnkFile = resolveShortcutFile(location)
            ?: return ShortcutOpResult(true, "未检测到快捷方式文件")

        return runCatching {
            val existed = lnkFile.exists()
            if (existed && !lnkFile.delete()) {
                return ShortcutOpResult(false, "未能删除快捷方式：${lnkFile.absolutePath}", lnkFile.absolutePath)
            }
            lnkFile.parentFile?.let { notifyShellDirChanged(it) }
            WindowsContextMenuManager.cleanupSharedIntegrationFilesIfUnused(dataRootDir)
            ShortcutOpResult(
                success = true,
                message = if (existed) "已移除快捷方式" else "快捷方式已处于移除状态",
                shortcutPath = lnkFile.absolutePath,
            )
        }.getOrElse { err ->
            ShortcutOpResult(false, "移除快捷方式失败：${err.message}", lnkFile.absolutePath)
        }
    }

    /** 解析当前运行环境对应的快捷方式目标（打包态 `Shiori DCIM.exe` / 开发态 `javaw.exe @dev_launch.argfile`） */
    internal fun resolveLaunchTargetSpec(dataRootDir: File = DesktopAppPaths.dataRootDir()): ShortcutTargetSpec? {
        val jpackageExe = System.getProperty("jpackage.app-path")?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it) }
        if (jpackageExe != null && jpackageExe.isFile) {
            val canonical = jpackageExe.canonicalPath
            val workDir = jpackageExe.parentFile?.canonicalPath ?: dataRootDir.canonicalPath
            return ShortcutTargetSpec(
                targetPath = canonical,
                arguments = "",
                workingDir = workDir,
                iconPath = canonical,
                iconIndex = 0,
                summary = canonical,
            )
        }

        val resolvedRoot = DesktopAppPaths.resolveDataRoot()
        resolvedRoot.appExecutableDir?.let { exeDir ->
            val candidate = File(exeDir, "Shiori DCIM.exe")
            if (candidate.isFile) {
                val canonical = candidate.canonicalPath
                return ShortcutTargetSpec(
                    targetPath = canonical,
                    arguments = "",
                    workingDir = exeDir.canonicalPath,
                    iconPath = canonical,
                    iconIndex = 0,
                    summary = canonical,
                )
            }
        }

        val (javaw, argFile) = WindowsContextMenuManager.ensureDevLaunchArgFile(dataRootDir) ?: return null
        val iconFile = WindowsContextMenuManager.ensurePortableIconFile(dataRootDir)
        val workDir = ExternalTools.guessProjectRoot().takeIf { it.isDirectory }?.canonicalPath
            ?: dataRootDir.canonicalPath
        return ShortcutTargetSpec(
            targetPath = javaw.canonicalPath,
            arguments = "\"@${argFile.canonicalPath}\" io.github.nanodaovo.shioridcim.desktop.MainKt",
            workingDir = workDir,
            iconPath = iconFile?.canonicalPath ?: javaw.canonicalPath,
            iconIndex = 0,
            summary = "Dev JVM (${javaw.name} → Shiori DCIM)",
        )
    }

    /** 底层纯 Win32 COM 写入指定 `.lnk` 文件（同时供正式逻辑与单元测试使用） */
    internal fun createShortcutAtFile(lnkFile: File, spec: ShortcutTargetSpec): ShortcutOpResult {
        if (!isWindows()) {
            return ShortcutOpResult(false, "仅支持在 Windows 系统创建快捷方式")
        }
        return runOnComSta {
            runCatching {
                lnkFile.parentFile?.mkdirs()
                val shellLink = createShellLink()
                    ?: error("CoCreateInstance(CLSID_ShellLink) failed")
                try {
                    checkHr(shellLink.setPath(WString(spec.targetPath)), "IShellLinkW::SetPath")
                    if (spec.arguments.isNotBlank()) {
                        checkHr(shellLink.setArguments(WString(spec.arguments)), "IShellLinkW::SetArguments")
                    }
                    if (spec.workingDir.isNotBlank()) {
                        checkHr(shellLink.setWorkingDirectory(WString(spec.workingDir)), "IShellLinkW::SetWorkingDirectory")
                    }
                    if (spec.description.isNotBlank()) {
                        checkHr(shellLink.setDescription(WString(spec.description)), "IShellLinkW::SetDescription")
                    }
                    if (spec.iconPath.isNotBlank()) {
                        checkHr(shellLink.setIconLocation(WString(spec.iconPath), spec.iconIndex), "IShellLinkW::SetIconLocation")
                    }
                    shellLink.setShowCmd(SW_SHOWNORMAL)

                    val ppPersist = PointerByReference()
                    val qiHr = shellLink.QueryInterface(Guid.REFIID(IID_IPERSIST_FILE), ppPersist)
                    val persistPtr = ppPersist.value
                    require(qiHr.toInt() >= 0 && persistPtr != null) {
                        "QueryInterface(IPersistFile) failed: 0x${Integer.toHexString(qiHr.toInt())}"
                    }
                    val persistFile = PersistFileCom(persistPtr)
                    try {
                        checkHr(persistFile.save(WString(lnkFile.absolutePath), 1), "IPersistFile::Save")
                    } finally {
                        persistFile.Release()
                    }
                } finally {
                    shellLink.Release()
                }

                lnkFile.parentFile?.let { notifyShellDirChanged(it) }
                ShortcutOpResult(
                    success = true,
                    message = "已创建快捷方式",
                    shortcutPath = lnkFile.absolutePath,
                )
            }.getOrElse { err ->
                ShortcutOpResult(false, "创建快捷方式失败：${err.message}", lnkFile.absolutePath)
            }
        }
    }

    /** 底层纯 Win32 COM 读取 `.lnk` 文件属性（供自动化单元测试做真实往返校验） */
    internal fun inspectShortcut(lnkFile: File): ShortcutInspection? {
        if (!isWindows() || !lnkFile.isFile) return null
        return runOnComSta {
            runCatching {
                val shellLink = createShellLink() ?: return@runCatching null
                try {
                    val ppPersist = PointerByReference()
                    val qiHr = shellLink.QueryInterface(Guid.REFIID(IID_IPERSIST_FILE), ppPersist)
                    val persistPtr = ppPersist.value
                    if (qiHr.toInt() < 0 || persistPtr == null) return@runCatching null
                    val persistFile = PersistFileCom(persistPtr)
                    try {
                        checkHr(persistFile.load(WString(lnkFile.absolutePath), STGM_READ), "IPersistFile::Load")
                    } finally {
                        persistFile.Release()
                    }

                    val cch = 1024
                    val bufBytes = (cch * 2).toLong()
                    val pathBuf = Memory(bufBytes).apply { clear() }
                    val argsBuf = Memory(bufBytes).apply { clear() }
                    val dirBuf = Memory(bufBytes).apply { clear() }
                    val iconBuf = Memory(bufBytes).apply { clear() }
                    val iconIdx = IntByReference(0)

                    shellLink.getPath(pathBuf, cch)
                    shellLink.getArguments(argsBuf, cch)
                    shellLink.getWorkingDirectory(dirBuf, cch)
                    shellLink.getIconLocation(iconBuf, cch, iconIdx)

                    ShortcutInspection(
                        targetPath = pathBuf.getWideString(0),
                        arguments = argsBuf.getWideString(0),
                        workingDir = dirBuf.getWideString(0),
                        iconPath = iconBuf.getWideString(0),
                        iconIndex = iconIdx.value,
                    )
                } finally {
                    shellLink.Release()
                }
            }.getOrNull()
        }
    }

    private fun createShellLink(): ShellLinkWCom? {
        val ppv = PointerByReference()
        val hr = Ole32.INSTANCE.CoCreateInstance(
            CLSID_SHELL_LINK,
            null,
            WTypes.CLSCTX_INPROC_SERVER,
            IID_ISHELL_LINK_W,
            ppv,
        )
        val ptr = ppv.value
        if (hr.toInt() < 0 || ptr == null) return null
        return ShellLinkWCom(ptr)
    }

    private fun <T> runOnComSta(block: () -> T): T {
        val ref = AtomicReference<Result<T>>()
        val worker = Thread(
            {
                ref.set(
                    runCatching {
                        val hr = Ole32.INSTANCE.CoInitializeEx(
                            Pointer.NULL,
                            Ole32.COINIT_APARTMENTTHREADED or Ole32.COINIT_DISABLE_OLE1DDE,
                        )
                        val hrVal = hr.toInt()
                        val shouldUninit = (hrVal == WinError.S_OK.toInt() || hrVal == WinError.S_FALSE.toInt())
                        if (hrVal < 0) {
                            error("CoInitializeEx(STA) failed: 0x${Integer.toHexString(hrVal)}")
                        }
                        try {
                            block()
                        } finally {
                            if (shouldUninit) {
                                runCatching { Ole32.INSTANCE.CoUninitialize() }
                            }
                        }
                    },
                )
            },
            "shiori-win32-shortcut-sta",
        )
        worker.isDaemon = true
        worker.start()
        worker.join()
        return (ref.get() ?: Result.failure(IllegalStateException("Shortcut STA thread failed"))).getOrThrow()
    }

    private fun notifyShellDirChanged(dir: File) {
        runCatching {
            Shell32NotifyApi.INSTANCE?.SHChangeNotify(
                SHCNE_UPDATEDIR,
                SHCNF_PATHW,
                WString(dir.absolutePath),
                null,
            )
        }
    }

    private fun checkHr(hr: Int, op: String) {
        require(hr >= 0) { "$op failed: 0x${Integer.toHexString(hr)}" }
    }
}
