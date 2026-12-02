package io.github.nanodaovo.shioridcim.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlin.math.roundToInt

/**
 * ============================================================================
 * 跨平台可视化调色盘弹窗（Windows 桌面端与 Android 手机端 100% 共享同款体验！）
 *
 * 包含：
 *   1. 15 个精选高频圆形色块预设；
 *   2. Hex 源颜色实时展示/编辑区 + 大号预览圆点；
 *   3. 三条带彩色渐变底条的滑块：色相（Hue）、色度（Chroma/Saturation）、色调（Tone/Lightness）；
 *   4. 底部明暗模式快速切换 + 「取消 / 应用」按钮；
 *   5. 自适应宽度（`widthIn(max = 380.dp)` + 纵向可滚动），手机小屏与桌面大屏同样优雅。
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualColorPickerDialog(
    initialHex: String,
    initialThemeMode: ThemeMode,
    onDismiss: () -> Unit,
    onApply: (newHex: String, newThemeMode: ThemeMode) -> Unit,
) {
    val s = LocalStrings.current
    val startColor = remember(initialHex) { parseHexColorOrDefault(initialHex) }
    val startHsl = remember(startColor) { ColorMath.colorToHsl(startColor) }

    var hue by remember { mutableStateOf(startHsl.hue) }
    var chroma by remember { mutableStateOf(startHsl.saturation) }
    var tone by remember { mutableStateOf(startHsl.lightness.coerceIn(18f, 82f)) }
    var hexText by remember { mutableStateOf(ColorMath.colorToHex(startColor)) }
    var selectedMode by remember { mutableStateOf(initialThemeMode) }

    val previewColor = remember(hue, chroma, tone) {
        ColorMath.hslToColor(hue, chroma, tone)
    }

    fun applySwatchHex(hex: String) {
        val c = parseHexColorOrDefault(hex)
        val hsl = ColorMath.colorToHsl(c)
        hue = hsl.hue
        chroma = hsl.saturation
        tone = hsl.lightness.coerceIn(18f, 82f)
        hexText = ColorMath.colorToHex(c)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ---------- 1. 15 个圆形精选预设色块 ----------
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ColorMath.CURATED_SWATCHES.forEach { swatchHex ->
                        val swatchColor = parseHexColorOrDefault(swatchHex)
                        val isSame = hexText.equals(swatchHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSame) 2.5.dp else 1.dp,
                                    color = if (isSame) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { applySwatchHex(swatchHex) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSame) {
                                Text("✓", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // ---------- 2. Hex 源颜色卡片 + 大号实时预览圆 ----------
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = s.colorPickerHexTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = hexText,
                                onValueChange = { raw ->
                                    hexText = raw
                                    if (isValidHexColor(raw)) {
                                        val c = parseHexColorOrDefault(raw)
                                        val hsl = ColorMath.colorToHsl(c)
                                        hue = hsl.hue
                                        chroma = hsl.saturation
                                        tone = hsl.lightness.coerceIn(18f, 82f)
                                    }
                                },
                                modifier = Modifier.width(150.dp),
                                singleLine = true,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(previewColor)
                                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                }

                // ---------- 3. 色相 / 色度 / 色调 三条渐变滑块面板 ----------
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GradientColorSlider(
                            label = s.colorPickerHue,
                            valueText = "${hue.roundToInt()}°",
                            value = hue,
                            valueRange = 0f..360f,
                            activeColor = previewColor,
                            gradientColors = listOf(
                                Color(0xFFFF0000),
                                Color(0xFFFFFF00),
                                Color(0xFF00FF00),
                                Color(0xFF00FFFF),
                                Color(0xFF0000FF),
                                Color(0xFFFF00FF),
                                Color(0xFFFF0000),
                            ),
                            onValueChange = { newH ->
                                hue = newH
                                hexText = ColorMath.colorToHex(ColorMath.hslToColor(hue, chroma, tone))
                            },
                        )

                        GradientColorSlider(
                            label = s.colorPickerChroma,
                            valueText = "${chroma.roundToInt()}",
                            value = chroma,
                            valueRange = 0f..100f,
                            activeColor = previewColor,
                            gradientColors = listOf(
                                ColorMath.hslToColor(hue, 0f, tone),
                                ColorMath.hslToColor(hue, 100f, tone),
                            ),
                            onValueChange = { newC ->
                                chroma = newC
                                hexText = ColorMath.colorToHex(ColorMath.hslToColor(hue, chroma, tone))
                            },
                        )

                        GradientColorSlider(
                            label = s.colorPickerTone,
                            valueText = "${tone.roundToInt()}",
                            value = tone,
                            valueRange = 18f..82f,
                            activeColor = previewColor,
                            gradientColors = listOf(
                                Color(0xFF111111),
                                ColorMath.hslToColor(hue, chroma, 50f),
                                Color(0xFFF5F5F5),
                            ),
                            onValueChange = { newT ->
                                tone = newT
                                hexText = ColorMath.colorToHex(ColorMath.hslToColor(hue, chroma, tone))
                            },
                        )
                    }
                }

                // ---------- 4. 底部明暗模式快速切换 ----------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CleanPillButton(
                        text = s.themeDark,
                        selected = selectedMode == ThemeMode.DARK,
                        onClick = { selectedMode = ThemeMode.DARK },
                        modifier = Modifier.weight(1f),
                    )
                    CleanPillButton(
                        text = s.themeSystem,
                        selected = selectedMode == ThemeMode.SYSTEM,
                        onClick = { selectedMode = ThemeMode.SYSTEM },
                        modifier = Modifier.weight(1f),
                    )
                    CleanPillButton(
                        text = s.themeLight,
                        selected = selectedMode == ThemeMode.LIGHT,
                        onClick = { selectedMode = ThemeMode.LIGHT },
                        modifier = Modifier.weight(1f),
                    )
                }

                // ---------- 5. 取消 / 应用 按钮 ----------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onDismiss) { Text(s.cancelBtn) }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val finalHex = ColorMath.colorToHex(previewColor)
                            onApply(finalHex, selectedMode)
                        },
                    ) { Text(s.applyBtn) }
                }
            }
        }
    }
}

@Composable
private fun GradientColorSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    activeColor: Color,
    gradientColors: List<Color>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth().height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = activeColor,
                activeTrackColor = activeColor,
            ),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp)),
        ) {
            drawRoundRect(
                brush = Brush.horizontalGradient(gradientColors),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
        }
    }
}
