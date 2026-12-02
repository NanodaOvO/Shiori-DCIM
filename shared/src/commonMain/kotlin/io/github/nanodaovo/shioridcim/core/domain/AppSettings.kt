package io.github.nanodaovo.shioridcim.core.domain

import kotlinx.serialization.Serializable

/**
 * ============================================================================
 * 应用全局个性化配置模型（Windows 桌面端与 Android 手机端共用）
 *
 * 保存在本地 JSON 文件中（桌面端：便携 `<dataRoot>/settings.json`），
 * 支持重启后自动记住界面语言、浅色/深色模式、主题色、桌面渲染引擎与全球时区！
 * ============================================================================
 */

/** 支持的 4 种本地化界面语言 */
@Serializable
enum class AppLanguage(val nativeLabel: String) {
    ZH_CN("简体中文"),
    ZH_TW("繁體中文"),
    EN("English"),
    JA("日本語"),
}

/** 主题明暗模式 */
@Serializable
enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

/** Windows 桌面端 Skiko 渲染后端（默认 OPENGL 解决 Windows 缩放下小窗口化 Direct3D 模糊毛边问题） */
@Serializable
enum class RenderBackend(val skikoPropValue: String) {
    OPENGL("OPENGL"),
    DIRECT3D("DIRECT3D"),
    SOFTWARE("SOFTWARE_FAST"),
}

/** 全局配置对象 */
@Serializable
data class AppSettings(
    /** 当前界面语言（默认简体中文） */
    val language: AppLanguage = AppLanguage.ZH_CN,
    /** 明暗模式（默认跟随系统深浅色主题） */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 主题强调色 Hex（默认海蓝 #1867C0） */
    val seedColorHex: String = "#1867C0",
    /** 界面字体标识（默认 "system" 系统默认字体，采用字符串便于未来无缝扩展自定义字体且不破坏旧配置） */
    val fontFamilyId: String = FONT_SYSTEM_DEFAULT,
    /** 桌面端图形渲染后端（默认 OPENGL 修复缩放小窗口化模糊毛糙） */
    val renderBackend: RenderBackend = RenderBackend.OPENGL,
    /** 默认本地时区偏移（分钟，默认东八区 +480 = +08:00） */
    val defaultTzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    /** 可选：旧版公共自定义工具目录（向下兼容，单引擎指认优先） */
    val customToolsDir: String = "",
    /** M4.3 单引擎路径指认覆盖（key = "exiftool" / "ffmpeg" / "imagemagick" / "adb"，value = 可执行文件完整路径） */
    val engineOverrides: Map<String, String> = emptyMap(),
    /** M4.3 可选下载镜像 / 加速前缀（留空直连官方源；填入如代理前缀时自动作用于 GitHub 下载链接） */
    val engineMirrorPrefix: String = "",
    /** M4.3 便携/Lite 版首启引擎勾选引导完成标记 */
    val engineOnboardingDone: Boolean = false,
    /** M4.3.2 是否启用 Windows 资源管理器右键菜单集成（默认关闭，仅写 HKCU 免管理员） */
    val contextMenuEnabled: Boolean = false,
    /** M4.3.2 右键菜单展示位置（MORE_OPTIONS = 显示更多选项 / TOP_LEVEL = Win11 一级菜单预留） */
    val contextMenuPlacement: String = CONTEXT_MENU_MORE_OPTIONS,
    /** 桌面端「去iOS化」左栏占比（支持鼠标拖拽分隔条自由调整，默认 67%） */
    val iosSplitRatio: Float = DEFAULT_IOS_SPLIT_RATIO,
    /** 桌面端「批量修复」左栏占比（支持鼠标拖拽分隔条自由调整，默认 67%，确保 6 策略两行排布且左侧双保护开关均单行不换行） */
    val batchSplitRatio: Float = DEFAULT_BATCH_SPLIT_RATIO,
    /** 桌面端「EXIF 编辑」左栏占比（支持鼠标拖拽分隔条自由调整，默认 61%，确保右侧快捷键与时区偏移标签单行完整展示） */
    val exifSplitRatio: Float = DEFAULT_EXIF_SPLIT_RATIO,
    /** 桌面端「手机联机」左栏占比（支持鼠标拖拽分隔条自由调整，默认 67%） */
    val bridgeSplitRatio: Float = DEFAULT_BRIDGE_SPLIT_RATIO,
    /** PC <-> 手机联机默认端口（默认 18765） */
    val bridgePort: Int = BridgeConstants.DEFAULT_PORT,
    /** 桌面端底部日志终端高度（dp，全站同步且支持鼠标上下拖拽，默认 96dp） */
    val terminalHeightDp: Float = DEFAULT_TERMINAL_HEIGHT_DP,
    /** 布局默认值迁移版本号（用于一次性平滑修正历史版本落盘的旧默认比例，不覆盖用户后续手动拖拽） */
    val layoutPrefsVersion: Int = CURRENT_LAYOUT_PREFS_VERSION,
) {
    companion object {
        const val FONT_SYSTEM_DEFAULT = "system"
        const val DEFAULT_IOS_SPLIT_RATIO = 0.67f
        const val DEFAULT_BATCH_SPLIT_RATIO = 0.67f
        const val DEFAULT_EXIF_SPLIT_RATIO = 0.61f
        const val DEFAULT_BRIDGE_SPLIT_RATIO = 0.67f
        const val DEFAULT_TERMINAL_HEIGHT_DP = 96f
        const val CURRENT_LAYOUT_PREFS_VERSION = 3
        const val CONTEXT_MENU_MORE_OPTIONS = "MORE_OPTIONS"
        const val CONTEXT_MENU_TOP_LEVEL = "TOP_LEVEL"
    }
}
