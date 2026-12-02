package io.github.nanodaovo.shioridcim.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode

/**
 * ============================================================================
 * Shiori DCIM 主题与排版系统（系统默认字体 + 轻盈字重 + 舒展字间距）
 * ============================================================================
 */

/** 安全解析 "#RRGGBB" 为 Compose Color，格式非法时回退默认海蓝 #1867C0 */
fun parseHexColorOrDefault(hex: String, fallback: Color = Color(0xFF1867C0)): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return fallback
    val rgb = clean.toLongOrNull(16) ?: return fallback
    return Color((0xFF000000L or rgb).toInt())
}

/** 校验一个字符串是否为合法的 "#RRGGBB" 颜色值 */
fun isValidHexColor(hex: String): Boolean {
    val clean = hex.trim().removePrefix("#")
    return clean.length == 6 && clean.toLongOrNull(16) != null
}

/** 根据种子色动态生成 Material You 浅色柔白配色方案 */
fun buildLightColorScheme(seed: Color): ColorScheme {
    val primaryContainer = lerp(seed, Color.White, 0.85f)
    val onPrimaryContainer = lerp(seed, Color.Black, 0.45f)
    val secondary = lerp(seed, Color(0xFF475569), 0.35f)
    val secondaryContainer = lerp(seed, Color.White, 0.90f)
    return lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = lerp(seed, Color.Black, 0.40f),
        tertiary = Color(0xFF059669),
        background = Color(0xFFF5F7FA),
        onBackground = Color(0xFF1A1C1E),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1A1C1E),
        surfaceVariant = Color(0xFFEEF2F7),
        onSurfaceVariant = Color(0xFF5A6475),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF991B1B),
    )
}

/** 根据种子色动态生成深色配色方案 */
fun buildDarkColorScheme(seed: Color): ColorScheme {
    val lightPrimary = lerp(seed, Color.White, 0.38f)
    val primaryContainer = lerp(seed, Color.Black, 0.55f)
    return darkColorScheme(
        primary = lightPrimary,
        onPrimary = Color(0xFF0F172A),
        primaryContainer = primaryContainer,
        onPrimaryContainer = lerp(seed, Color.White, 0.82f),
        secondary = lerp(lightPrimary, Color(0xFF94A3B8), 0.3f),
        secondaryContainer = Color(0xFF252B36),
        onSecondaryContainer = Color(0xFFE2E8F0),
        tertiary = Color(0xFF34D399),
        background = Color(0xFF111318),
        onBackground = Color(0xFFE6EAF0),
        surface = Color(0xFF1A1D24),
        onSurface = Color(0xFFE6EAF0),
        surfaceVariant = Color(0xFF232833),
        onSurfaceVariant = Color(0xFF9AA4B5),
        outline = Color(0xFF475569),
        outlineVariant = Color(0xFF2D3340),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451A1A),
        onErrorContainer = Color(0xFFFECACA),
    )
}

private val CenteredTrimLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

private val CenteredParagraphLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/**
 * 按当前字体家族构建克制、舒展的排版阶梯（最高使用 Medium 字重，并启用垂直居中行高修剪以彻底修复 Windows 中文字体在按钮中偏高问题！）
 */
fun buildAppTypography(fontFamily: FontFamily): Typography = Typography(
    headlineMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.5.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.3.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.2.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.15.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        lineHeightStyle = CenteredParagraphLineHeight,
    ),
    labelLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.15.sp,
        lineHeightStyle = CenteredTrimLineHeight,
    ),
    labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.1.sp,
        lineHeightStyle = CenteredTrimLineHeight,
    ),
    labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 12.5.sp,
        letterSpacing = 0.1.sp,
        lineHeightStyle = CenteredTrimLineHeight,
    ),
)

/** 判断当前实际生效的是否为深色模式（方便桌面端同步驱动 Windows 原生暗黑标题栏；支持桌面端传入系统注册表兜底覆盖） */
@Composable
fun isEffectiveDarkTheme(
    themeMode: ThemeMode,
    systemDarkOverride: Boolean? = null,
): Boolean = when (themeMode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> systemDarkOverride ?: isSystemInDarkTheme()
}

/** 全局主题包装器：传入 ThemeMode 与 Hex 主题色（统一采用清晰稳健的系统默认字体 + 克制字重） */
@Composable
fun ShioriDcimTheme(
    themeMode: ThemeMode,
    seedColorHex: String,
    systemDarkOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val isDark = isEffectiveDarkTheme(themeMode, systemDarkOverride)
    val seedColor = parseHexColorOrDefault(seedColorHex)
    val scheme = if (isDark) buildDarkColorScheme(seedColor) else buildLightColorScheme(seedColor)
    val typography = remember { buildAppTypography(FontFamily.SansSerif) }

    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        content = content,
    )
}
