package io.github.nanodaovo.shioridcim.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopAppPaths
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopLaunchArgs
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopLaunchIntent
import io.github.nanodaovo.shioridcim.desktop.engine.SettingsManager
import io.github.nanodaovo.shioridcim.desktop.engine.SingleInstanceBridge
import io.github.nanodaovo.shioridcim.desktop.ui.DesktopWorkbenchScreen
import io.github.nanodaovo.shioridcim.desktop.ui.WindowsNativeWindow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * ============================================================================
 * Windows 桌面端程序主入口
 *
 * - M2.3.2：默认 OpenGL 渲染解决 Windows 缩放下小窗口模糊毛糙；
 * - M4.3：启动时清理便携目录 `<dataRoot>/tmp` 过期残片（零写入 C 盘）；
 * - M4.3.2：支持资源管理器右键菜单启动入参（`--tab ios|repair|exif <path>`）与单实例本机唤醒！
 * ============================================================================
 */
fun main(args: Array<String>) {
    // 1. 解析来自资源管理器右键菜单的启动入参，并优先尝试移交已运行的单实例窗口
    val initialIntent = DesktopLaunchArgs.parse(args)
    if (initialIntent != null && SingleInstanceBridge.tryForwardToRunningInstance(initialIntent)) {
        return
    }

    // 2. 清理上次异常退出可能残留于便携 tmp/ 的临时碎片（零写入 C 盘系统 Temp）
    DesktopAppPaths.cleanupStaleTempFiles()

    // 3. 必须在启动 Compose application 之前读取用户渲染后端设置并注入 skiko.renderApi，
    //    并尽早声明 Win10/11 进程级深浅色模式（确保系统原生文件/文件夹选择框与深色主题浑然一体）！
    val bootSettings = SettingsManager().load()
    if (System.getProperty("skiko.renderApi").isNullOrBlank()) {
        System.setProperty("skiko.renderApi", bootSettings.renderBackend.skikoPropValue)
    }
    WindowsNativeWindow.applyProcessDarkMode(bootSettings.themeMode)

    // 4. 启动单实例回环监听器，后续右键菜单点击可直接唤醒当前窗口并自动切页载入
    val pendingIntentFlow = MutableStateFlow<DesktopLaunchIntent?>(initialIntent)
    val singleInstanceListener = SingleInstanceBridge.Listener { incoming ->
        pendingIntentFlow.value = incoming
    }
    singleInstanceListener.start()

    try {
        application {
            var windowTitle by remember { mutableStateOf("Shiori DCIM") }
            val appIcon = remember { WindowsNativeWindow.createAppIconPainter() }
            val activeLaunchIntent by pendingIntentFlow.collectAsState()

            Window(
                onCloseRequest = {
                    singleInstanceListener.stop()
                    exitApplication()
                },
                title = windowTitle,
                icon = appIcon,
                state = rememberWindowState(width = 1280.dp, height = 840.dp),
            ) {
                DesktopWorkbenchScreen(
                    window = this.window,
                    onTitleChanged = { windowTitle = it },
                    incomingLaunchIntent = activeLaunchIntent,
                    onLaunchIntentConsumed = { pendingIntentFlow.value = null },
                )
            }
        }
    } finally {
        singleInstanceListener.stop()
    }
}
