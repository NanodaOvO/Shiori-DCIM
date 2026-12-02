package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionState
import io.github.nanodaovo.shioridcim.android.data.AndroidUserPrefs
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.ThumbCacheStats
import io.github.nanodaovo.shioridcim.android.data.ThumbPreWarmState
import io.github.nanodaovo.shioridcim.android.engine.PhoneBridgeRuntimeState
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.theme.ColorMath
import io.github.nanodaovo.shioridcim.ui.theme.VisualColorPickerDialog
import io.github.nanodaovo.shioridcim.ui.theme.parseHexColorOrDefault

/**
 * ============================================================================
 * Android 端设置页（M3.1.1：接入桌面端同款可视化调色盘 + 缩略图高速预热缓存面板）
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidSettingsScreen(
    prefs: AndroidUserPrefs,
    permissionState: AndroidPermissionState,
    totalMediaCount: Int,
    thumbCacheStats: ThumbCacheStats,
    preWarmState: ThumbPreWarmState,
    bridgeState: PhoneBridgeRuntimeState,
    onStartBridge: () -> Unit,
    onStopBridge: () -> Unit,
    onRegenerateBridgePin: () -> Unit,
    onUpdatePrefs: ((AndroidUserPrefs) -> AndroidUserPrefs) -> Unit,
    onStartPreWarmThumbs: () -> Unit,
    onStopPreWarmThumbs: () -> Unit,
    onClearThumbCache: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a = LocalAndroidStrings.current
    val s = LocalStrings.current
    var showColorPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 固定 48dp 标题行 + 8dp 左缩进，稳居圆角卡片左铅垂线内侧，与「EXIF 编辑」「时光机」页面标题像素级对齐！
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(a.tabSettings, style = MaterialTheme.typography.headlineMedium)
        }

        // ==================== 0. 语言设置（简中 / 繁中 / English / 日本語，实时热切换无需重启！） ====================
        AndroidSettingsCard(title = a.settingsLangCardTitle) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppLanguage.entries.forEach { lang ->
                    CleanPillButton(
                        text = lang.nativeLabel,
                        selected = prefs.language == lang,
                        onClick = { onUpdatePrefs { it.copy(language = lang) } },
                    )
                }
            }
        }

        // ==================== 1. M4.2 电脑联机协同（USB adb forward + Wi-Fi 局域网遥控与直推） ====================
        AndroidSettingsCard(title = a.settingsBridgeCardTitle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = if (bridgeState.isRunning) {
                            a.settingsBridgeRunning.format(bridgeState.port)
                        } else {
                            a.settingsBridgeStartTitle
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (bridgeState.isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = a.settingsBridgeDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = bridgeState.isRunning,
                    onCheckedChange = { enable ->
                        if (enable) onStartBridge() else onStopBridge()
                    },
                )
            }

            if (!bridgeState.errorMessage.isNullOrBlank()) {
                Text(
                    text = "${a.settingsBridgeErrorPrefix}${bridgeState.errorMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (bridgeState.isRunning) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = a.settingsBridgeUsbHint,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val lanSummary = if (bridgeState.lanIps.isEmpty()) {
                            a.settingsBridgeNoLanIp
                        } else {
                            bridgeState.lanIps.joinToString(" / ") { "$it:${bridgeState.port}" }
                        }
                        Text(
                            text = "${a.settingsBridgeWifiLabel}$lanSummary",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${a.settingsBridgePinLabel}${bridgeState.pairingCode}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedButton(onClick = onRegenerateBridgePin) {
                                Text(a.settingsBridgeRefreshPinBtn)
                            }
                        }
                        if (bridgeState.activeWsClients > 0) {
                            Text(
                                text = a.settingsBridgeClientsCount.format(bridgeState.activeWsClients),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        val job = bridgeState.jobStatus
                        if (job.isRunning && job.total > 0) {
                            LinearProgressIndicator(
                                progress = { job.done.toFloat() / job.total.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            )
                            Text(
                                text = a.settingsBridgeRemoteRunning.format(job.operationTitle, job.done, job.total),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            val summaryMsg = job.summaryText
                            if (!summaryMsg.isNullOrBlank()) {
                                Text(
                                    text = summaryMsg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ==================== 2. 缩略图高速缓存（像苹果相册一样提前预生成，3.5万图秒开！） ====================
        AndroidSettingsCard(title = a.settingsThumbCardTitle) {
            Text(
                text = a.settingsThumbStats.format(
                    thumbCacheStats.fileCount,
                    totalMediaCount,
                    GalleryOrganizer.formatFileSize(thumbCacheStats.totalBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = a.settingsThumbDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (preWarmState.isRunning) {
                val ratio = if (preWarmState.total > 0) preWarmState.done.toFloat() / preWarmState.total else 0f
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Text(
                    text = a.settingsThumbPreWarmRunning.format(preWarmState.done, preWarmState.total, preWarmState.newlyBaked),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (preWarmState.total > 0 && preWarmState.done == preWarmState.total) {
                Text(
                    text = a.settingsThumbPreWarmDone.format(preWarmState.total, preWarmState.newlyBaked),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (preWarmState.isRunning) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = onStopPreWarmThumbs,
                    ) { Text(a.settingsThumbStopBtn) }
                } else {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = totalMediaCount > 0,
                        onClick = onStartPreWarmThumbs,
                    ) { Text(a.settingsThumbStartBtn) }
                }
                OutlinedButton(
                    enabled = !preWarmState.isRunning && thumbCacheStats.fileCount > 0,
                    onClick = onClearThumbCache,
                ) { Text(a.settingsThumbClearBtn) }
            }
        }

        // ==================== 3. 相册与选图体验 ====================
        AndroidSettingsCard(title = a.settingsGalleryCardTitle) {
            Text(a.settingsGridColsTitle, style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GalleryOrganizer.GRID_COLUMN_STEPS.forEach { col ->
                    CleanPillButton(
                        text = "$col ${a.columnsUnit}",
                        selected = prefs.gridColumns == col,
                        onClick = { onUpdatePrefs { it.copy(gridColumns = col) } },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            AndroidSwitchRow(
                title = a.settingsMotionBadgeTitle,
                subtitle = a.settingsMotionBadgeSub,
                checked = prefs.showMotionPhotoBadge,
                onCheckedChange = { checked -> onUpdatePrefs { it.copy(showMotionPhotoBadge = checked) } },
            )
            AndroidSwitchRow(
                title = a.settingsRealPathTitle,
                subtitle = a.settingsRealPathSub,
                checked = prefs.showRealFolderPath,
                onCheckedChange = { checked -> onUpdatePrefs { it.copy(showRealFolderPath = checked) } },
            )
            AndroidSwitchRow(
                title = a.settingsShowHiddenTitle,
                subtitle = a.settingsShowHiddenSub,
                checked = prefs.showHiddenAlbums,
                onCheckedChange = { checked -> onUpdatePrefs { it.copy(showHiddenAlbums = checked) } },
            )
        }

        // ==================== 4. 主题外观（接入桌面端 100% 同款可视化调色盘！） ====================
        AndroidSettingsCard(title = a.settingsAppearanceCardTitle) {
            Text(a.settingsThemeModeTitle, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CleanPillButton(
                    text = s.themeLight,
                    selected = prefs.themeMode == ThemeMode.LIGHT,
                    onClick = { onUpdatePrefs { it.copy(themeMode = ThemeMode.LIGHT) } },
                )
                CleanPillButton(
                    text = s.themeDark,
                    selected = prefs.themeMode == ThemeMode.DARK,
                    onClick = { onUpdatePrefs { it.copy(themeMode = ThemeMode.DARK) } },
                )
                CleanPillButton(
                    text = s.themeSystem,
                    selected = prefs.themeMode == ThemeMode.SYSTEM,
                    onClick = { onUpdatePrefs { it.copy(themeMode = ThemeMode.SYSTEM) } },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 复刻桌面端「主题颜色 + 快捷色点 + 调色盘选色」入口，点击弹出同款 HSL 渐变取色器！
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showColorPicker = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(a.settingsSeedColorTitle, style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(parseHexColorOrDefault(prefs.seedColorHex)),
                        )
                        Text(
                            text = prefs.seedColorHex.lowercase(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(onClick = { showColorPicker = true }) {
                    Text(a.settingsColorPickerBtn)
                }
            }

            // 快捷高频色点行，随手一点也能立即换色
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ColorMath.CURATED_SWATCHES.take(8).forEach { hex ->
                    val color = parseHexColorOrDefault(hex)
                    val active = prefs.seedColorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (active) 2.5.dp else 0.dp,
                                color = if (active) MaterialTheme.colorScheme.onSurface else color,
                                shape = CircleShape,
                            )
                            .clickable { onUpdatePrefs { it.copy(seedColorHex = hex) } },
                    )
                }
            }
        }

        // ==================== 5. 系统权限状态看板 ====================
        AndroidSettingsCard(title = a.settingsPermCardTitle) {
            PermissionStatusRow(
                title = a.settingsPermAllFiles,
                granted = permissionState.hasAllFilesAccess,
                grantedText = a.granted,
                actionText = a.goToSettings,
                onAction = onRequestAllFilesAccess,
            )
            PermissionStatusRow(
                title = a.settingsPermMediaLoc,
                granted = permissionState.hasMediaLocationAccess,
                grantedText = a.granted,
                actionText = a.grantPermission,
                onAction = onRequestRuntimePermissions,
            )
            PermissionStatusRow(
                title = a.settingsPermNotify,
                granted = permissionState.hasNotificationPermission,
                grantedText = a.granted,
                actionText = a.grantPermission,
                onAction = onRequestRuntimePermissions,
            )
        }

        // ==================== 6. 外部选图器指南 ====================
        AndroidSettingsCard(title = a.settingsPickerGuideCardTitle) {
            Text(
                text = a.settingsPickerGuideBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ==================== 7. 关于 ====================
        AndroidSettingsCard(title = a.settingsAboutCardTitle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(a.settingsAboutEdition, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "v0.4.5",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = a.settingsAboutBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(72.dp))
    }

    // 桌面端 100% 同款可视化调色盘弹窗（15 色块 + Hex + 色相/色度/色调三条渐变条 + 明暗切换！）
    if (showColorPicker) {
        VisualColorPickerDialog(
            initialHex = prefs.seedColorHex,
            initialThemeMode = prefs.themeMode,
            onDismiss = { showColorPicker = false },
            onApply = { newHex, newMode ->
                onUpdatePrefs { it.copy(seedColorHex = newHex, themeMode = newMode) }
                showColorPicker = false
            },
        )
    }
}

@Composable
private fun AndroidSettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun AndroidSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    grantedText: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error),
            )
            Text(title, style = MaterialTheme.typography.bodySmall)
        }
        if (granted) {
            Text(
                text = grantedText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        } else {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onAction) { Text(actionText) }
        }
    }
}
