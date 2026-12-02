package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.runtime.Composable
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode

/**
 * 桌面端调色盘委托入口：已统一下沉至 `:shared` 模块与 Android 手机端 100% 共享同款调色盘！
 */
@Composable
fun VisualColorPickerDialog(
    initialHex: String,
    initialThemeMode: ThemeMode,
    onDismiss: () -> Unit,
    onApply: (newHex: String, newThemeMode: ThemeMode) -> Unit,
) {
    io.github.nanodaovo.shioridcim.ui.theme.VisualColorPickerDialog(
        initialHex = initialHex,
        initialThemeMode = initialThemeMode,
        onDismiss = onDismiss,
        onApply = onApply,
    )
}
