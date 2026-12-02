package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HMODULE
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ============================================================================
 * Windows 10/11 原生标题栏暗黑模式适配（基于 Win32 DWM API）与自定义应用图标
 *
 * 原理：
 * 保留最轻量、原生体验最好的 Windows 系统标题栏（完美支持系统吸附分屏、拖拽缩放），
 * 在软件切换为深色模式时，通过 JNA 调用系统 `dwmapi.dll` 的 `DwmSetWindowAttribute`
 * （属性号 20 = DWMWA_USE_IMMERSIVE_DARK_MODE，兼容旧版 Win10 属性号 19），
 * 让 Windows 原生标题栏瞬间同步变成深黑色！
 * ============================================================================
 */
object WindowsNativeWindow {

    private interface DwmApi : StdCallLibrary {
        fun DwmSetWindowAttribute(
            hwnd: HWND,
            dwAttribute: Int,
            pvAttribute: Pointer,
            cbAttribute: Int,
        ): Int

        companion object {
            val INSTANCE: DwmApi? = runCatching {
                Native.load("dwmapi", DwmApi::class.java)
            }.getOrNull()
        }
    }

    private interface Kernel32Ordinal : StdCallLibrary {
        fun LoadLibraryW(lpLibFileName: WString): HMODULE?
        fun GetProcAddress(hModule: HMODULE, lpProcName: Pointer): Pointer?

        companion object {
            val INSTANCE: Kernel32Ordinal? = runCatching {
                Native.load("kernel32", Kernel32Ordinal::class.java)
            }.getOrNull()
        }
    }

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_20 = 20
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_19 = 19

    // 强制窗口重绘非客户区（标题栏）的 Win32 标志位：不移动、不改大小、不改层级、刷新边框
    private const val SWP_FRAME_REFRESH = 0x0027

    // Win10 1903 (Build 18362)+ / Win11 uxtheme.dll 进程级深色模式枚举（Ordinal 135: SetPreferredAppMode）
    private const val UXTHEME_ORDINAL_SET_PREFERRED_APP_MODE = 135L
    private const val UXTHEME_ORDINAL_FLUSH_MENU_THEMES = 136L
    private const val PREFERRED_APP_MODE_ALLOW_DARK = 1
    private const val PREFERRED_APP_MODE_FORCE_DARK = 2
    private const val PREFERRED_APP_MODE_FORCE_LIGHT = 3
    private const val WIN10_1903_BUILD = 18362

    @Volatile
    private var mainWindowHwnd: HWND? = null

    private val cachedUxThemeFns: Pair<Function, Function?>? by lazy {
        if (!isWindows()) return@lazy null
        runCatching {
            val build = readWindowsBuildNumber()
            if (build < WIN10_1903_BUILD) return@runCatching null
            val k32 = Kernel32Ordinal.INSTANCE ?: return@runCatching null
            val hUx = k32.LoadLibraryW(WString("uxtheme.dll")) ?: return@runCatching null
            val pSetMode = k32.GetProcAddress(hUx, Pointer.createConstant(UXTHEME_ORDINAL_SET_PREFERRED_APP_MODE))
                ?: return@runCatching null
            val pFlush = k32.GetProcAddress(hUx, Pointer.createConstant(UXTHEME_ORDINAL_FLUSH_MENU_THEMES))
            val setModeFn = Function.getFunction(pSetMode, Function.ALT_CONVENTION)
            val flushFn = pFlush?.let { Function.getFunction(it, Function.ALT_CONVENTION) }
            setModeFn to flushFn
        }.getOrNull()
    }

    fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)

    private fun readWindowsBuildNumber(): Int {
        return runCatching {
            Advapi32Util.registryGetStringValue(
                WinReg.HKEY_LOCAL_MACHINE,
                "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                "CurrentBuildNumber",
            ).trim().toInt()
        }.getOrDefault(0)
    }

    /**
     * 向 Windows 10 1903+ / Windows 11 声明当前进程的深浅色偏好（`uxtheme.dll` SetPreferredAppMode + FlushMenuThemes），
     * 使系统原生文件/文件夹选择器（IFileOpenDialog）及右键菜单与 Shiori DCIM 当前深浅主题完全一致！
     */
    fun applyProcessDarkMode(themeMode: ThemeMode): Boolean {
        if (!isWindows()) return false
        val (setModeFn, flushFn) = cachedUxThemeFns ?: return false
        val modeValue = when (themeMode) {
            ThemeMode.DARK -> PREFERRED_APP_MODE_FORCE_DARK
            ThemeMode.LIGHT -> PREFERRED_APP_MODE_FORCE_LIGHT
            ThemeMode.SYSTEM -> PREFERRED_APP_MODE_ALLOW_DARK
        }
        return runCatching {
            setModeFn.invokeInt(arrayOf(modeValue))
            flushFn?.invokeVoid(emptyArray())
            true
        }.getOrDefault(false)
    }

    /** 获取当前主窗口有效 Win32 HWND（供原生文件/文件夹选择框挂载模态父窗口，防止弹窗落到主界面后方） */
    fun resolveOwnerHwnd(): HWND? {
        if (!isWindows()) return null
        return runCatching {
            val cached = mainWindowHwnd
            if (cached != null && User32.INSTANCE.IsWindow(cached)) {
                cached
            } else {
                User32.INSTANCE.GetActiveWindow()?.takeIf { User32.INSTANCE.IsWindow(it) }
            }
        }.getOrNull()
    }

    /**
     * 让 Windows 原生标题栏立即同步当前明暗主题（isDark = true 变深黑，false 恢复浅白）
     */
    fun applyDarkTitleBar(window: ComposeWindow, isDark: Boolean) {
        if (!isWindows()) return

        runCatching {
            val ptr = Native.getComponentPointer(window) ?: return
            val hwnd = HWND(ptr)
            mainWindowHwnd = hwnd
            val darkVal = IntByReference(if (isDark) 1 else 0)
            val dwm = DwmApi.INSTANCE ?: return

            // 先试 Windows 11 / Win10 20H1+ 标准属性 20，若不支持则退回属性 19
            val hr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_20, darkVal.pointer, 4)
            if (hr != 0) {
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_19, darkVal.pointer, 4)
            }

            // 通知 Windows 立刻重绘标题栏（不用等失焦或缩放窗口！）
            User32.INSTANCE.SetWindowPos(hwnd, null, 0, 0, 0, 0, SWP_FRAME_REFRESH)
        }
    }

    /** 读取 Windows 10/11 当前系统应用深浅色偏好（HKCU Personalize\AppsUseLightTheme：0=深色, 1=浅色） */
    fun isWindowsAppsDarkTheme(): Boolean? {
        if (!isWindows()) return null
        return runCatching {
            val valInt = Advapi32Util.registryGetIntValue(
                WinReg.HKEY_CURRENT_USER,
                "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                "AppsUseLightTheme",
            )
            valInt == 0
        }.getOrNull()
    }

    private const val WINDOW_ICON_RESOURCE = "/icons/shiori_window_icon.png"
    private const val NAV_LOGO_RESOURCE = "/icons/shiori_icon.png"

    private val cachedWindowBufferedImage: BufferedImage? by lazy { loadResourceBufferedImage(WINDOW_ICON_RESOURCE) }
    private val cachedNavBufferedImage: BufferedImage? by lazy { loadResourceBufferedImage(NAV_LOGO_RESOURCE) }
    private val cachedWindowIconBitmap: ImageBitmap? by lazy { cachedWindowBufferedImage?.toComposeImageBitmap() }
    private val cachedNavLogoBitmap: ImageBitmap? by lazy { cachedNavBufferedImage?.toComposeImageBitmap() }
    private val scaledNavLogoCache = ConcurrentHashMap<Int, ImageBitmap>()
    private val multiSizeWindowIcons: List<BufferedImage> by lazy {
        val src = cachedWindowBufferedImage ?: return@lazy emptyList()
        listOf(16, 20, 24, 32, 40, 48, 64, 128, 256).map { size ->
            if (src.width == size && src.height == size) src else resampleAreaAveraging(src, size, size)
        }
    }

    private fun loadResourceBufferedImage(resourcePath: String): BufferedImage? {
        return runCatching {
            val stream = WindowsNativeWindow::class.java.getResourceAsStream(resourcePath) ?: return null
            stream.use { input -> ImageIO.read(input) }
        }.getOrNull()
    }

    /**
     * 精确面积加权区域平均降采样（与 Windows 资源管理器 WIC Fant 同源数学原理）：
     * 对目标像素覆盖到的全部源像素按精确重叠面积积分，在预乘 Alpha 空间完成混合，
     * 彻底根治 256px 插画头像缩放到 44~66px 时因双线性跳采样产生的发丝锯齿与边缘毛刺！
     */
    internal fun resampleAreaAveraging(src: BufferedImage, targetWidth: Int, targetHeight: Int): BufferedImage {
        val dstW = targetWidth.coerceAtLeast(1)
        val dstH = targetHeight.coerceAtLeast(1)
        val srcW = src.width
        val srcH = src.height
        if (srcW == dstW && srcH == dstH) return src

        val srcPixels = IntArray(srcW * srcH)
        src.getRGB(0, 0, srcW, srcH, srcPixels, 0, srcW)
        val dstPixels = IntArray(dstW * dstH)

        val scaleX = srcW.toDouble() / dstW.toDouble()
        val scaleY = srcH.toDouble() / dstH.toDouble()

        for (dy in 0 until dstH) {
            val y0 = dy * scaleY
            val y1 = (dy + 1) * scaleY
            val syStart = floor(y0).toInt().coerceIn(0, srcH - 1)
            val syEnd = (ceil(y1).toInt() - 1).coerceIn(syStart, srcH - 1)

            for (dx in 0 until dstW) {
                val x0 = dx * scaleX
                val x1 = (dx + 1) * scaleX
                val sxStart = floor(x0).toInt().coerceIn(0, srcW - 1)
                val sxEnd = (ceil(x1).toInt() - 1).coerceIn(sxStart, srcW - 1)

                var weightSum = 0.0
                var alphaSum = 0.0
                var redPreSum = 0.0
                var greenPreSum = 0.0
                var bluePreSum = 0.0

                for (sy in syStart..syEnd) {
                    val wy = min(y1, sy + 1.0) - max(y0, sy.toDouble())
                    if (wy <= 0.0) continue
                    val rowOffset = sy * srcW
                    for (sx in sxStart..sxEnd) {
                        val wx = min(x1, sx + 1.0) - max(x0, sx.toDouble())
                        if (wx <= 0.0) continue
                        val w = wx * wy
                        val argb = srcPixels[rowOffset + sx]
                        val a = ((argb ushr 24) and 0xFF) / 255.0
                        val r = ((argb ushr 16) and 0xFF).toDouble()
                        val g = ((argb ushr 8) and 0xFF).toDouble()
                        val b = (argb and 0xFF).toDouble()

                        weightSum += w
                        val aw = a * w
                        alphaSum += aw
                        redPreSum += r * aw
                        greenPreSum += g * aw
                        bluePreSum += b * aw
                    }
                }

                val outArgb = if (weightSum <= 0.0 || alphaSum <= 1e-6) {
                    0
                } else {
                    val outA = ((alphaSum / weightSum) * 255.0).roundToInt().coerceIn(0, 255)
                    val outR = (redPreSum / alphaSum).roundToInt().coerceIn(0, 255)
                    val outG = (greenPreSum / alphaSum).roundToInt().coerceIn(0, 255)
                    val outB = (bluePreSum / alphaSum).roundToInt().coerceIn(0, 255)
                    (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
                dstPixels[dy * dstW + dx] = outArgb
            }
        }

        val out = BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_ARGB)
        out.setRGB(0, 0, dstW, dstH, dstPixels, 0, dstW)
        return out
    }

    /** 为 Windows 窗口注入多尺寸（16~256px）精准面积降采样图标集，避免标题栏 16px 小图标发锯齿 */
    fun applyMultiSizeWindowIcons(window: ComposeWindow) {
        if (multiSizeWindowIcons.isEmpty()) return
        runCatching {
            window.iconImages = multiSizeWindowIcons
        }
    }

    /**
     * 加载 Shiori 侧栏品牌头像：
     * 传入当前物理像素尺寸 `targetPx` 时自动采用面积平均降采样至 1:1 屏幕像素并缓存，呈现与 Windows 资源管理器一致的丝滑抗锯齿质感。
     */
    fun loadNavLogoBitmap(targetPx: Int = 0): ImageBitmap? {
        val src = cachedNavBufferedImage ?: cachedWindowBufferedImage ?: return null
        if (targetPx <= 0 || targetPx >= src.width) {
            return cachedNavLogoBitmap ?: cachedWindowIconBitmap
        }
        return scaledNavLogoCache.computeIfAbsent(targetPx) { px ->
            resampleAreaAveraging(src, px, px).toComposeImageBitmap()
        }
    }

    /**
     * 加载 Shiori 圆角高清窗口/任务栏图标；若资源缺失则回退至内置矢量图标
     */
    fun createAppIconPainter(accentRgb: Int = 0x1867C0): BitmapPainter {
        cachedWindowIconBitmap?.let { return BitmapPainter(it) }
        val size = 64
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.color = Color(accentRgb)
            g.fillRoundRect(4, 4, size - 8, size - 8, 18, 18)
            g.color = Color.WHITE
            g.font = Font("SansSerif", Font.BOLD, 26)
            val fm = g.fontMetrics
            val text = "SD"
            val x = (size - fm.stringWidth(text)) / 2
            val y = (size - fm.height) / 2 + fm.ascent
            g.drawString(text, x, y)
        } finally {
            g.dispose()
        }
        return BitmapPainter(img.toComposeImageBitmap())
    }
}
