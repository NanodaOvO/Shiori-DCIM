package io.github.nanodaovo.shioridcim.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ============================================================================
 * 可视化取色器色彩数学引擎（HSL 色相 / 色度 / 色调 <-> RGB <-> Hex 互转）
 *
 * 为图 1 同款的「色相 / 色度 / 色调」三条渐变滑块提供跨平台纯 Kotlin 色彩换算。
 * ============================================================================
 */
data class HslColor(
    /** 色相（0f ~ 360f，对应彩虹色环） */
    val hue: Float,
    /** 色度/饱和度（0f ~ 100f，0 为纯灰，100 为最鲜艳） */
    val saturation: Float,
    /** 色调/明度（0f ~ 100f，0 为纯黑，100 为纯白） */
    val lightness: Float,
)

object ColorMath {

    /** 图 1 Clash Nyanpasu 风格 15 个精选高频预设色圆点（两行多一格，色彩层次丰富） */
    val CURATED_SWATCHES: List<String> = listOf(
        "#F48FB1", "#FF8A80", "#EA80FC", "#CE93D8", "#B39DDB", "#4A148C", "#0D47A1",
        "#1867C0", "#3F51B5", "#29B6F6", "#26A69A", "#66BB6A", "#F59E0B", "#FF8A65",
        "#546E7A",
    )

    /** HSL -> Compose Color */
    fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
        val h = ((hue % 360f) + 360f) % 360f
        val s = (saturation / 100f).coerceIn(0f, 1f)
        val l = (lightness / 100f).coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    /** Compose Color -> HSL */
    fun colorToHsl(color: Color): HslColor {
        val r = color.red
        val g = color.green
        val b = color.blue
        val maxC = maxOf(r, g, b)
        val minC = minOf(r, g, b)
        val delta = maxC - minC

        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return HslColor(
            hue = ((h % 360f) + 360f) % 360f,
            saturation = (s * 100f).coerceIn(0f, 100f),
            lightness = (l * 100f).coerceIn(0f, 100f),
        )
    }

    /** Compose Color -> "#RRGGBB" 大写标准十六进制色号 */
    fun colorToHex(color: Color): String {
        val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        return "#" +
            r.toString(16).padStart(2, '0') +
            g.toString(16).padStart(2, '0') +
            b.toString(16).padStart(2, '0')
    }
}
