package io.github.nanodaovo.shioridcim.desktop.engine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.icons.AppIcons
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import org.jetbrains.skia.EncodedImageFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * ============================================================================
 * M4.3.2 Windows 资源管理器级联右键菜单管理器（纯 HKCU · 免管理员 UAC · 零残留）
 *
 * 【菜单层级与图标设计】
 * - 一级主项：`Shiori DCIM ▸`（Q 版诗织圆角 `.ico` 图标）
 * - 右键「文件夹」或「文件夹空白处」次级菜单：
 *     ├─ 去iOS化       （`AppIcons.ResetImage` 多分辨率矢量 `.ico`）
 *     └─ 时间戳修复    （`AppIcons.EditSquare` 多分辨率矢量 `.ico`）
 * - 右键「单个文件」次级菜单：
 *     ├─ 去iOS化       （`AppIcons.ResetImage`）
 *     ├─ 时间戳修复    （`AppIcons.EditSquare`）
 *     └─ EXIF 编辑     （`AppIcons.InstantMix`）
 *
 * 【技术要点】
 * - 全部经由 JNA `Advapi32Util` 原生 Unicode Win32 API 读写 `HKEY_CURRENT_USER\Software\Classes`，
 *   绝不调用易乱码的 `reg.exe`，四语菜单名（简中/繁中/英/日）100% 原生清晰无乱码；
 * - 3 枚次级菜单图标直接由共享矢量 `AppIcons` 实时光栅化为 16/32/64px 多尺寸 PNG-in-ICO，
 *   采用深/浅 Windows 菜单双高对比度海蓝色 `#4E90E6`，清晰锐利且无需额外二进制资产；
 * - 关闭开关时彻底递归删除所有 `ShioriDCIM` 注册表键、`<dataRoot>\icons\` 与开发态启动参数文件，零残留！
 * ============================================================================
 */
data class ContextMenuOpResult(
    val success: Boolean,
    val message: String,
    val launchTargetSummary: String = "",
)

object WindowsContextMenuManager {

    private const val DIR_ROOT = "Software\\Classes\\Directory\\shell\\ShioriDCIM"
    private const val BG_ROOT = "Software\\Classes\\Directory\\Background\\shell\\ShioriDCIM"
    private const val FILE_ROOT = "Software\\Classes\\*\\shell\\ShioriDCIM"

    private val ALL_ROOT_KEYS = listOf(DIR_ROOT, BG_ROOT, FILE_ROOT)

    /** 兼顾 Windows 深色（#2C2C2C）与浅色（#F9F9F9）右键菜单高对比度的清晰海蓝色 */
    private val SUBMENU_ICON_TINT = Color(0xFF4E90E6)

    private data class SubMenuItemSpec(
        val subKeyName: String,
        val label: String,
        val tabArg: String,
        val iconPath: String?,
    )

    fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)

    /** 检测当前用户注册表中是否已注册 Shiori DCIM 级联右键菜单 */
    fun isRegistered(): Boolean {
        if (!isWindows()) return false
        return runCatching {
            Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, DIR_ROOT) &&
                Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, FILE_ROOT)
        }.getOrDefault(false)
    }

    /**
     * 构造右键菜单注册命令（纯函数便于单元测试验证）
     */
    internal fun buildShellCommand(
        launchPrefix: String,
        tabArg: String,
        pathPlaceholder: String,
    ): String = "$launchPrefix --tab $tabArg \"$pathPlaceholder\""

    /**
     * 注册或刷新「显示更多选项」（Win10 直接一级）级联右键菜单（按当前界面语言本地化子菜单名）
     */
    fun registerMoreOptionsMenu(
        language: AppLanguage,
        dataRootDir: File = DesktopAppPaths.dataRootDir(),
    ): ContextMenuOpResult {
        if (!isWindows()) {
            return ContextMenuOpResult(false, "仅支持在 Windows 系统注册资源管理器右键菜单")
        }

        val s = stringsFor(language)
        val mainIconFile = ensurePortableIconFile(dataRootDir)
        val submenuIcons = ensureSubmenuVectorIcons(dataRootDir)
        val (launchPrefix, targetSummary) = resolveLaunchCommandPrefix(dataRootDir)
            ?: return ContextMenuOpResult(false, "未能定位 Shiori DCIM 启动程序路径")

        return runCatching {
            // 先清理旧键确保无陈旧残留子项
            ALL_ROOT_KEYS.forEach { deleteKeyTreeQuietly(it) }
            // 清理上一小版本遗留在根目录的旧 shiori_icon.ico（现已统一收口至 icons/）
            File(dataRootDir, "shiori_icon.ico").takeIf { it.isFile }?.let { runCatching { it.delete() } }

            val iosSpec = SubMenuItemSpec("01_ios", s.navIosMigration, "ios", submenuIcons["ios"]?.absolutePath)
            val repairSpec = SubMenuItemSpec("02_repair", s.navBatchRepair, "repair", submenuIcons["repair"]?.absolutePath)
            val exifSpec = SubMenuItemSpec("03_exif", s.navExifEditor, "exif", submenuIcons["exif"]?.absolutePath)

            val folderItems = listOf(iosSpec, repairSpec)
            val fileItems = listOf(iosSpec, repairSpec, exifSpec)

            // 1. 右键文件夹：仅「去iOS化 / 时间戳修复」
            writeCascadingMenu(
                rootKey = DIR_ROOT,
                parentIconPath = mainIconFile?.absolutePath,
                items = folderItems,
                launchPrefix = launchPrefix,
                pathPlaceholder = "%1",
            )
            // 2. 右键文件夹空白处：仅「去iOS化 / 时间戳修复」
            writeCascadingMenu(
                rootKey = BG_ROOT,
                parentIconPath = mainIconFile?.absolutePath,
                items = folderItems,
                launchPrefix = launchPrefix,
                pathPlaceholder = "%V",
            )
            // 3. 右键单个文件：「去iOS化 / 时间戳修复 / EXIF 编辑」
            writeCascadingMenu(
                rootKey = FILE_ROOT,
                parentIconPath = mainIconFile?.absolutePath,
                items = fileItems,
                launchPrefix = launchPrefix,
                pathPlaceholder = "%1",
            )

            ContextMenuOpResult(
                success = true,
                message = "已启用右键菜单（HKCU 免管理员）",
                launchTargetSummary = targetSummary,
            )
        }.getOrElse { err ->
            ContextMenuOpResult(false, "注册右键菜单失败：${err.message}")
        }
    }

    /** 彻底清理全部当前用户右键菜单项与次级图标；若无其他快捷方式依赖则一并清理共享图标与开发态参数文件（零残留） */
    fun unregisterAll(dataRootDir: File = DesktopAppPaths.dataRootDir()): ContextMenuOpResult {
        if (!isWindows()) return ContextMenuOpResult(true, "非 Windows 平台无需清理")
        return runCatching {
            ALL_ROOT_KEYS.forEach { deleteKeyTreeQuietly(it) }
            val iconsDir = File(dataRootDir, "icons")
            listOf("menu_ios.ico", "menu_repair.ico", "menu_exif.ico").forEach { name ->
                File(iconsDir, name).takeIf { it.exists() }?.let { runCatching { it.delete() } }
            }
            File(dataRootDir, "shiori_icon.ico").takeIf { it.exists() }?.let { runCatching { it.delete() } }
            cleanupSharedIntegrationFilesIfUnused(dataRootDir)
            ContextMenuOpResult(true, "已彻底移除右键菜单注册项")
        }.getOrElse { err ->
            ContextMenuOpResult(false, "移除右键菜单失败：${err.message}")
        }
    }

    /** 若右键菜单与桌面/开始菜单快捷方式均未启用，清理共享 `dev_launch.argfile` 与 `icons/shiori_icon.ico`（真正零残留） */
    internal fun cleanupSharedIntegrationFilesIfUnused(dataRootDir: File = DesktopAppPaths.dataRootDir()) {
        if (isRegistered() || WindowsShortcutManager.hasAnyActiveShortcut()) return
        File(dataRootDir, "dev_launch.argfile").takeIf { it.exists() }?.let { runCatching { it.delete() } }
        File(dataRootDir, "shiori_icon.ico").takeIf { it.exists() }?.let { runCatching { it.delete() } }
        val iconsDir = File(dataRootDir, "icons")
        File(iconsDir, "shiori_icon.ico").takeIf { it.exists() }?.let { runCatching { it.delete() } }
        if (iconsDir.isDirectory && iconsDir.listFiles().isNullOrEmpty()) {
            runCatching { iconsDir.delete() }
        }
    }

    private fun writeCascadingMenu(
        rootKey: String,
        parentIconPath: String?,
        items: List<SubMenuItemSpec>,
        launchPrefix: String,
        pathPlaceholder: String,
    ) {
        Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, rootKey)
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, rootKey, "MUIVerb", "Shiori DCIM")
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, rootKey, "SubCommands", "")
        if (!parentIconPath.isNullOrBlank()) {
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, rootKey, "Icon", parentIconPath)
        }

        val shellKey = "$rootKey\\shell"
        Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, shellKey)

        for (item in items) {
            val itemKey = "$shellKey\\${item.subKeyName}"
            val cmdKey = "$itemKey\\command"
            Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, itemKey)
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, itemKey, "MUIVerb", item.label)
            if (!item.iconPath.isNullOrBlank()) {
                Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, itemKey, "Icon", item.iconPath)
            }
            Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, cmdKey)
            val cmdStr = buildShellCommand(launchPrefix, item.tabArg, pathPlaceholder)
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, cmdKey, "", cmdStr)
        }
    }

    private fun deleteKeyTreeQuietly(keyPath: String) {
        if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, keyPath)) return
        val children = runCatching {
            Advapi32Util.registryGetKeys(WinReg.HKEY_CURRENT_USER, keyPath)
        }.getOrDefault(emptyArray())
        for (child in children) {
            deleteKeyTreeQuietly("$keyPath\\$child")
        }
        Advapi32Util.registryDeleteKey(WinReg.HKEY_CURRENT_USER, keyPath)
    }

    /** 将内嵌诗织 `.ico` 提取至 `<dataRoot>\icons\shiori_icon.ico`，保证 Explorer 主项清晰显示 */
    internal fun ensurePortableIconFile(dataRootDir: File): File? {
        return runCatching {
            val iconsDir = File(dataRootDir, "icons").apply { mkdirs() }
            val outIco = File(iconsDir, "shiori_icon.ico")
            val stream = WindowsContextMenuManager::class.java.getResourceAsStream("/icons/shiori_icon.ico")
            if (stream != null) {
                stream.use { input -> outIco.writeBytes(input.readBytes()) }
            }
            if (outIco.exists() && outIco.length() > 0L) outIco else null
        }.getOrNull()
    }

    /**
     * 将导航栏同款 3 枚矢量图标（`ResetImage` / `EditSquare` / `InstantMix`）直接渲染为
     * 多尺寸（16px / 32px / 64px）高清透明 `.ico`，供次级右键菜单项使用！
     */
    internal fun ensureSubmenuVectorIcons(dataRootDir: File): Map<String, File> {
        val iconsDir = File(dataRootDir, "icons").apply { mkdirs() }
        val specs = listOf(
            Triple("ios", "menu_ios.ico", AppIcons.ResetImage),
            Triple("repair", "menu_repair.ico", AppIcons.EditSquare),
            Triple("exif", "menu_exif.ico", AppIcons.InstantMix),
        )
        val out = LinkedHashMap<String, File>(3)
        for ((key, fileName, vector) in specs) {
            val file = File(iconsDir, fileName)
            val ok = runCatching {
                val icoBytes = renderVectorToMultiSizeIco(vector, SUBMENU_ICON_TINT)
                file.writeBytes(icoBytes)
                true
            }.getOrDefault(false)
            if (ok && file.exists() && file.length() > 0L) {
                out[key] = file
            }
        }
        return out
    }

    /** 使用 Skiko/Compose 离线渲染任意 `ImageVector` 为标准 Windows 多分辨率 PNG-in-ICO（16/32/64px） */
    internal fun renderVectorToMultiSizeIco(
        vector: ImageVector,
        tint: Color = SUBMENU_ICON_TINT,
        sizes: List<Int> = listOf(16, 32, 64),
    ): ByteArray {
        val frames = sizes.map { px ->
            val padDp = (px * 0.08f).dp
            val scene = ImageComposeScene(width = px, height = px, density = Density(1f)) {
                Box(modifier = Modifier.fillMaxSize().padding(padDp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = vector,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            val pngBytes = try {
                scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes
                    ?: error("Failed to encode PNG frame ${px}px")
            } finally {
                scene.close()
            }
            px to pngBytes
        }
        return packPngFramesIntoIco(frames)
    }

    private fun packPngFramesIntoIco(frames: List<Pair<Int, ByteArray>>): ByteArray {
        val headerSize = 6
        val dirEntrySize = 16
        val dataStartOffset = headerSize + dirEntrySize * frames.size

        val out = ByteArrayOutputStream()
        // ICONDIR header: reserved=0, type=1(ICO), count=N
        val header = ByteBuffer.allocate(headerSize).order(ByteOrder.LITTLE_ENDIAN)
        header.putShort(0)
        header.putShort(1)
        header.putShort(frames.size.toShort())
        out.write(header.array())

        var offset = dataStartOffset
        for ((size, png) in frames) {
            val entry = ByteBuffer.allocate(dirEntrySize).order(ByteOrder.LITTLE_ENDIAN)
            entry.put(if (size >= 256) 0 else size.toByte())
            entry.put(if (size >= 256) 0 else size.toByte())
            entry.put(0) // color count
            entry.put(0) // reserved
            entry.putShort(1) // planes
            entry.putShort(32) // bpp
            entry.putInt(png.size)
            entry.putInt(offset)
            out.write(entry.array())
            offset += png.size
        }
        for ((_, png) in frames) {
            out.write(png)
        }
        return out.toByteArray()
    }

    /** 开发调试态公共辅助：在便携数据目录写入无黑框 `javaw.exe` 启动用的 `@dev_launch.argfile`（右键菜单与快捷方式共用） */
    internal fun ensureDevLaunchArgFile(dataRootDir: File): Pair<File, File>? {
        val javaHome = System.getProperty("java.home").orEmpty()
        val javaw = File(javaHome, "bin/javaw.exe").takeIf { it.isFile }
            ?: File(javaHome, "bin/java.exe").takeIf { it.isFile }
            ?: return null
        val classpath = System.getProperty("java.class.path").orEmpty()
        if (classpath.isBlank()) return null

        dataRootDir.mkdirs()
        val argFile = File(dataRootDir, "dev_launch.argfile")
        val escapedCp = classpath.replace("\\", "\\\\").replace("\"", "\\\"")
        val content = buildString {
            appendLine("-cp")
            appendLine("\"$escapedCp\"")
            appendLine("-Dshiori.dataDir=\"${dataRootDir.absolutePath.replace("\\", "\\\\")}\"")
        }
        argFile.writeText(content, StandardCharsets.UTF_8)
        return javaw to argFile
    }

    /**
     * 解析右键菜单实际拉起的程序命令前缀：
     * 1. 正式打包便携态：直接绑定 `Shiori DCIM.exe`；
     * 2. 开发调试态：写入 `<dataRoot>/dev_launch.argfile` 并通过无黑框 `javaw.exe @argfile` 直拉主类（零 Gradle 延迟）！
     */
    internal fun resolveLaunchCommandPrefix(dataRootDir: File): Pair<String, String>? {
        val jpackageExe = System.getProperty("jpackage.app-path")?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it) }
        if (jpackageExe != null && jpackageExe.isFile) {
            val path = jpackageExe.canonicalPath
            return "\"$path\"" to path
        }

        val resolvedRoot = DesktopAppPaths.resolveDataRoot()
        resolvedRoot.appExecutableDir?.let { exeDir ->
            val candidate = File(exeDir, "Shiori DCIM.exe")
            if (candidate.isFile) {
                val path = candidate.canonicalPath
                return "\"$path\"" to path
            }
        }

        // 开发调试态：利用当前运行 JVM 的无黑框 javaw.exe + @argfile（避免超长 classpath 截断）
        val (javaw, argFile) = ensureDevLaunchArgFile(dataRootDir) ?: return null
        val prefix = "\"${javaw.canonicalPath}\" \"@${argFile.canonicalPath}\" io.github.nanodaovo.shioridcim.desktop.MainKt"
        return prefix to "Dev JVM (${javaw.name} → Shiori DCIM)"
    }
}
