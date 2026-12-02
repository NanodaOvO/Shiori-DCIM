package io.github.nanodaovo.shioridcim.desktop.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.RenderBackend
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.core.domain.TimezoneCatalog
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopAppPaths
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInspection
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstallProgress
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSourceKind
import io.github.nanodaovo.shioridcim.desktop.engine.ShortcutLocation
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.WindowsShortcutManager
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.theme.ColorMath
import io.github.nanodaovo.shioridcim.ui.theme.parseHexColorOrDefault
import java.io.File
import java.util.TimeZone

/**
 * ============================================================================
 * Tab 4：设置页（M2.3 正式更名自「自定义」+ 接入可视化取色器 + 全球全部 38 个标准时区）
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    settings: AppSettings,
    toolChain: ToolChainStatus,
    engineState: EngineManagerState = remember { EngineManagerState() },
    contextMenuRegistered: Boolean = false,
    contextMenuNotice: Pair<Boolean, String>? = null,
    desktopShortcutExists: Boolean = false,
    startMenuShortcutExists: Boolean = false,
    shortcutNotice: Pair<Boolean, String>? = null,
    onUpdateSettings: (AppSettings) -> Unit,
    onToggleContextMenu: (Boolean) -> Unit = {},
    onToggleDesktopShortcut: (Boolean) -> Unit = {},
    onToggleStartMenuShortcut: (Boolean) -> Unit = {},
    onRedetectTools: () -> Unit,
    onOpenEngineOnboarding: () -> Unit = {},
    onDownloadEngine: (EngineId) -> Unit = {},
    onCancelEngineDownload: (EngineId) -> Unit = {},
    onImportEngineZip: (EngineId, File) -> Unit = { _, _ -> },
    onPickCustomEngineExe: (EngineId, File) -> Unit = { _, _ -> },
    onSwitchToNewerSystemEngine: (EngineId, String) -> Unit = { _, _ -> },
    onResetEngineOverride: (EngineId) -> Unit = {},
    onRemoveManagedEngine: (EngineId) -> Unit = {},
) {
    val s = LocalStrings.current
    val es = remember(settings.language) { engineStringsFor(settings.language) }
    val scrollState = rememberScrollState()
    var showColorPicker by remember { mutableStateOf(false) }
    var showTimezonePicker by remember { mutableStateOf(false) }
    var showLegacyCustomDir by remember { mutableStateOf(settings.customToolsDir.isNotBlank()) }
    var customToolsInput by remember(settings.customToolsDir) { mutableStateOf(settings.customToolsDir) }
    var mirrorInput by remember(settings.engineMirrorPrefix) { mutableStateOf(settings.engineMirrorPrefix) }
    var thumbStats by remember { mutableStateOf(DesktopThumbnailCache.computeDiskStats()) }

    val dataRoot = engineState.suiteReport?.dataRoot ?: remember { DesktopAppPaths.resolveDataRoot() }
    val currentTzOption = remember(settings.defaultTzOffsetMinutes) {
        TimezoneCatalog.findByOffset(settings.defaultTzOffsetMinutes)
    }

    LaunchedEffect(engineState.highlightedEngine) {
        if (engineState.highlightedEngine != null && scrollState.maxValue > 0) {
            scrollState.animateScrollTo((scrollState.maxValue * 0.58f).toInt())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = s.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = WorkbenchLayout.CONTENT_CARD_PADDING_DP.dp),
            )

            // ==================== 1. 语言设置 ====================
            SectionHeader(s.sectionLanguage)
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Text(s.languageLabel, style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        CleanPillButton(
                            text = lang.nativeLabel,
                            selected = settings.language == lang,
                            onClick = { onUpdateSettings(settings.copy(language = lang)) },
                        )
                    }
                }
            }

            // ==================== 2. 主题设置（明暗模式 + Clash Nyanpasu 可视化调色盘） ====================
            SectionHeader(s.sectionAppearance)
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Text(s.themeModeLabel, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CleanPillButton(
                        text = s.themeLight,
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onUpdateSettings(settings.copy(themeMode = ThemeMode.LIGHT)) },
                    )
                    CleanPillButton(
                        text = s.themeDark,
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onUpdateSettings(settings.copy(themeMode = ThemeMode.DARK)) },
                    )
                    CleanPillButton(
                        text = s.themeSystem,
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onUpdateSettings(settings.copy(themeMode = ThemeMode.SYSTEM)) },
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // 点击本行或按钮直接打开图 1 同款可视化取色弹窗（支持色相/色度/色调渐变条 + 15 个色块 + Hex）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { showColorPicker = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.themeColorLabel, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColorOrDefault(settings.seedColorHex)),
                            )
                            Text(
                                text = settings.seedColorHex.lowercase(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // 与移动端保持 1:1 对齐：快捷展示前 8 个高频预设色点（包含 #0D47A1 与 #1867C0），随手一点立即换色
                        ColorMath.CURATED_SWATCHES.take(8).forEach { hex ->
                            val c = parseHexColorOrDefault(hex)
                            val active = settings.seedColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (active) 2.dp else 0.dp,
                                        color = if (active) MaterialTheme.colorScheme.onSurface else c,
                                        shape = CircleShape,
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onUpdateSettings(settings.copy(seedColorHex = hex)) },
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        OutlinedButton(onClick = { showColorPicker = true }) {
                            Text(s.openColorPickerBtn)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // 界面字体选项（当前默认采用系统默认字体，保留入口便于后续扩展自定义字体）
                Text(s.fontChoiceLabel, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CleanPillButton(
                        text = s.fontSystemDefault,
                        selected = settings.fontFamilyId == AppSettings.FONT_SYSTEM_DEFAULT,
                        onClick = { onUpdateSettings(settings.copy(fontFamilyId = AppSettings.FONT_SYSTEM_DEFAULT)) },
                    )
                }
                Text(
                    text = s.fontReservedHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // 桌面图形渲染后端（默认 OpenGL 修复 Windows 缩放下小窗口模糊毛边）
                Text(s.renderBackendLabel, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CleanPillButton(
                        text = "OpenGL",
                        selected = settings.renderBackend == RenderBackend.OPENGL,
                        onClick = { onUpdateSettings(settings.copy(renderBackend = RenderBackend.OPENGL)) },
                    )
                    CleanPillButton(
                        text = "Direct3D",
                        selected = settings.renderBackend == RenderBackend.DIRECT3D,
                        onClick = { onUpdateSettings(settings.copy(renderBackend = RenderBackend.DIRECT3D)) },
                    )
                    CleanPillButton(
                        text = "Software",
                        selected = settings.renderBackend == RenderBackend.SOFTWARE,
                        onClick = { onUpdateSettings(settings.copy(renderBackend = RenderBackend.SOFTWARE)) },
                    )
                }
                Text(
                    text = s.renderBackendRestartHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ==================== 3. 通用与工具链（支持全球全部 38 个标准时区） ====================
            SectionHeader(s.sectionGeneralAndTools)
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Text(s.defaultTimezoneLabel, style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { showTimezonePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(currentTzOption.displayText(settings.language), style = MaterialTheme.typography.bodyMedium)
                            Text("▼", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val sysOffsetMin = TimeZone.getDefault().rawOffset / 60_000
                            onUpdateSettings(settings.copy(defaultTzOffsetMinutes = sysOffsetMin))
                        },
                    ) { Text(s.useSystemTimezoneBtn) }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // ==================== 便携数据目录透明看板（零 C 盘写入） ====================
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(es.portableDataTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = es.runtimeModeLabel(dataRoot.mode),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = dataRoot.rootDir.absolutePath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = es.portableDataSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val dir = dataRoot.rootDir.apply { mkdirs() }
                                DesktopUiHelpers.revealInExplorer(dir)
                            },
                        ) { Text(es.openDataDirBtn) }
                    }
                }

                // ==================== M4.3.2 Windows 资源管理器右键菜单（免管理员 HKCU） ====================
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(es.contextMenuTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (contextMenuRegistered) {
                                            Color(0xFF2E9E5B).copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                    ) {
                                        Text(
                                            text = if (contextMenuRegistered) es.contextMenuStatusRegistered else es.contextMenuStatusUnregistered,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (contextMenuRegistered) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = es.contextMenuSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = es.contextMenuPreviewDesc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                                )
                            }
                            Switch(
                                checked = contextMenuRegistered,
                                onCheckedChange = onToggleContextMenu,
                            )
                        }

                        if (contextMenuRegistered) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            Text(
                                text = es.contextMenuPlacementLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CleanPillButton(
                                    text = es.contextMenuPlacementMoreOptions,
                                    selected = true,
                                    onClick = {},
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                ) {
                                    Text(
                                        text = es.contextMenuPlacementTopLevelPlanned,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            }
                            Text(
                                text = es.contextMenuTopLevelPlannedHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            )
                        }

                        contextMenuNotice?.let { (ok, msg) ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // ==================== M4.3.3 桌面与开始菜单快捷方式（免管理员 · KnownFolders） ====================
                val desktopDirPreview = remember {
                    WindowsShortcutManager.resolveLocationDir(ShortcutLocation.DESKTOP)?.absolutePath.orEmpty()
                }
                val startMenuDirPreview = remember {
                    WindowsShortcutManager.resolveLocationDir(ShortcutLocation.START_MENU)?.absolutePath.orEmpty()
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(es.shortcutsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = es.shortcutsSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                        ShortcutToggleRow(
                            title = es.desktopShortcutLabel,
                            hint = es.desktopShortcutHint,
                            pathPreview = desktopDirPreview,
                            exists = desktopShortcutExists,
                            createdLabel = es.shortcutStatusCreated,
                            notCreatedLabel = es.shortcutStatusNotCreated,
                            onToggle = onToggleDesktopShortcut,
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                        ShortcutToggleRow(
                            title = es.startMenuShortcutLabel,
                            hint = es.startMenuShortcutHint,
                            pathPreview = startMenuDirPreview,
                            exists = startMenuShortcutExists,
                            createdLabel = es.shortcutStatusCreated,
                            notCreatedLabel = es.shortcutStatusNotCreated,
                            onToggle = onToggleStartMenuShortcut,
                        )

                        shortcutNotice?.let { (ok, msg) ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // ==================== M4.3 零服务端四大引擎管理卡片 ====================
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(es.engineSectionTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (engineState.isInspecting) es.probingLabel else es.engineSectionSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val hasMissingEngine = EngineId.entries.any { id ->
                        engineState.suiteReport?.get(id)?.isReady != true
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasMissingEngine && engineState.suiteReport != null) {
                            OutlinedButton(onClick = onOpenEngineOnboarding) {
                                Text(es.onboardingWizardBtn)
                            }
                        }
                        OutlinedButton(
                            enabled = !engineState.isInspecting,
                            onClick = onRedetectTools,
                        ) { Text(s.redetectToolsBtn) }
                    }
                }

                // 可选下载加速 / GitHub 镜像前缀（留空直连官方源）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = mirrorInput,
                        onValueChange = { mirrorInput = it },
                        label = { Text(es.mirrorPrefixLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("https://gh-proxy.com/") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    Button(
                        modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        onClick = { onUpdateSettings(settings.copy(engineMirrorPrefix = mirrorInput.trim())) },
                    ) { Text(es.saveMirrorBtn) }
                }
                Text(
                    text = es.mirrorPrefixHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // 4 张独立引擎卡片（ExifTool / FFmpeg / ImageMagick / ADB）
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EngineId.entries.forEach { engine ->
                        val fallbackPath = when (engine) {
                            EngineId.EXIFTOOL -> toolChain.exifToolPath
                            EngineId.FFMPEG -> toolChain.ffmpegPath
                            EngineId.IMAGEMAGICK -> toolChain.magickPath
                            EngineId.ADB -> toolChain.adbPath
                        }
                        val inspection = engineState.suiteReport?.get(engine) ?: EngineInspection(
                            engine = engine,
                            active = fallbackPath?.let {
                                io.github.nanodaovo.shioridcim.desktop.engine.EngineCandidate(
                                    path = it,
                                    source = EngineSourceKind.SYSTEM,
                                )
                            },
                        )
                        EngineCard(
                            inspection = inspection,
                            progress = engineState.activeProgress[engine],
                            inlineMessage = engineState.inlineMessages[engine],
                            highlighted = engineState.highlightedEngine == engine,
                            es = es,
                            readyLabel = s.toolReady,
                            missingLabel = s.toolMissing,
                            onDownload = { onDownloadEngine(engine) },
                            onCancelDownload = { onCancelEngineDownload(engine) },
                            onImportZip = {
                                DesktopUiHelpers.pickZipFile("${es.importZipBtn} (${engine.displayName})")?.let { zip ->
                                    onImportEngineZip(engine, zip)
                                }
                            },
                            onPickCustomExe = {
                                val preferredNames = if (engine == EngineId.EXIFTOOL) {
                                    listOf("exiftool.exe", "exiftool(-k).exe")
                                } else {
                                    listOf(engine.primaryExeName)
                                }
                                DesktopUiHelpers.pickExecutableFile(
                                    title = "${es.useMyProgramBtn} (${engine.primaryExeName})",
                                    initialPath = inspection.active?.path,
                                    preferredExeNames = preferredNames,
                                )?.let { exe ->
                                    onPickCustomEngineExe(engine, exe)
                                }
                            },
                            onOpenWebsite = { DesktopUiHelpers.openUrlInBrowser(engine.homepageUrl) },
                            onLocateExe = {
                                inspection.active?.path?.let { DesktopUiHelpers.revealInExplorer(File(it)) }
                            },
                            onSwitchToNewer = { newerPath -> onSwitchToNewerSystemEngine(engine, newerPath) },
                            onResetOverride = { onResetEngineOverride(engine) },
                            onRemoveManaged = { onRemoveManagedEngine(engine) },
                        )
                    }
                }

                // 可折叠高级项：旧版公共工具目录（向后兼容）
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { showLegacyCustomDir = !showLegacyCustomDir }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (showLegacyCustomDir) "▾ ${es.legacyCustomDirToggle}" else "▸ ${es.legacyCustomDirToggle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showLegacyCustomDir) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customToolsInput,
                            onValueChange = { customToolsInput = it },
                            label = { Text(s.customToolsDirLabel) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedButton(
                            modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                            onClick = {
                                DesktopUiHelpers.pickDirectory(s.customToolsDirLabel, customToolsInput)?.let { picked ->
                                    customToolsInput = picked
                                    onUpdateSettings(settings.copy(customToolsDir = picked))
                                }
                            },
                        ) { Text(s.pickFolderBtn) }
                        Button(
                            modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                            onClick = { onUpdateSettings(settings.copy(customToolsDir = customToolsInput.trim())) },
                        ) { Text("✓") }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // M4.1 桌面端缩略图持久缓存统计与一键清理（对齐移动端！）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(s.thumbCacheLabel, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${thumbStats.fileCount} files  ·  ${DesktopUiHelpers.formatFileSize(thumbStats.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        enabled = thumbStats.fileCount > 0,
                        onClick = {
                            DesktopThumbnailCache.clearAll()
                            thumbStats = DesktopThumbnailCache.computeDiskStats()
                        },
                    ) { Text(s.clearCacheBtn) }
                }

                Text(
                    text = s.generalReservedHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ==================== 4. 关于与开源许可 ====================
            SectionHeader(s.sectionAbout)
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Shiori DCIM", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "v0.4.5",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = s.aboutDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(s.githubRepoTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = s.githubRepoPlaceholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

                Text(s.openSourceLicensesTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = s.openSourceLicensesDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    // ---------- 弹窗 1：可视化色相/色度/色调取色器 ----------
    if (showColorPicker) {
        VisualColorPickerDialog(
            initialHex = settings.seedColorHex,
            initialThemeMode = settings.themeMode,
            onDismiss = { showColorPicker = false },
            onApply = { newHex, newMode ->
                onUpdateSettings(settings.copy(seedColorHex = newHex, themeMode = newMode))
                showColorPicker = false
            },
        )
    }

    // ---------- 弹窗 2：全球全部 38 个标准时区快速搜索选择器（完整 4 语本地化！） ----------
    if (showTimezonePicker) {
        GlobalTimezonePickerDialog(
            language = settings.language,
            currentOffsetMinutes = settings.defaultTzOffsetMinutes,
            onDismiss = { showTimezonePicker = false },
            onSelect = { offsetMin ->
                onUpdateSettings(settings.copy(defaultTzOffsetMinutes = offsetMin))
                showTimezonePicker = false
            },
        )
    }
}

/** 全球全部 38 个标准时区选择器弹窗（完整支持 4 语本地化展示与按任意语言城市名搜索） */
@Composable
private fun GlobalTimezonePickerDialog(
    language: AppLanguage,
    currentOffsetMinutes: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val s = LocalStrings.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, language) {
        val q = query.trim()
        if (q.isEmpty()) TimezoneCatalog.ALL
        else TimezoneCatalog.ALL.filter {
            it.offsetLabel.contains(q, ignoreCase = true) ||
                it.regionsFor(language).contains(q, ignoreCase = true) ||
                it.regionsEn.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(480.dp).height(520.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.defaultTimezoneLabel, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(s.timezoneSearchLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.offsetMinutes }) { tz ->
                        val isSelected = tz.offsetMinutes == currentOffsetMinutes
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onSelect(tz.offsetMinutes) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = tz.offsetLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(86.dp),
                                )
                                Text(
                                    text = tz.regionsFor(language),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onDismiss) { Text(s.cancelBtn) }
                }
            }
        }
    }
}

@Composable
private fun ShortcutToggleRow(
    title: String,
    hint: String,
    pathPreview: String,
    exists: Boolean,
    createdLabel: String,
    notCreatedLabel: String,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (exists) {
                        Color(0xFF2E9E5B).copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = if (exists) createdLabel else notCreatedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (exists) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pathPreview.isNotBlank()) {
                Text(
                    text = pathPreview,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = exists,
            onCheckedChange = onToggle,
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = WorkbenchLayout.CONTENT_CARD_PADDING_DP.dp, top = 4.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EngineCard(
    inspection: EngineInspection,
    progress: EngineInstallProgress?,
    inlineMessage: Pair<Boolean, String>?,
    highlighted: Boolean,
    es: EngineManagerStrings,
    readyLabel: String,
    missingLabel: String,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onImportZip: () -> Unit,
    onPickCustomExe: () -> Unit,
    onOpenWebsite: () -> Unit,
    onLocateExe: () -> Unit,
    onSwitchToNewer: (String) -> Unit,
    onResetOverride: () -> Unit,
    onRemoveManaged: () -> Unit,
) {
    val engine = inspection.engine
    val isReady = inspection.isReady
    val isBusy = progress != null &&
        progress !is EngineInstallProgress.Completed &&
        progress !is EngineInstallProgress.Failed

    val borderColor = when {
        highlighted -> MaterialTheme.colorScheme.primary
        !isReady -> MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
        },
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 第一行：引擎名 + 推荐/按需标签 + 影响模块 + 右侧版本与来源胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isReady) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error),
                    )
                    Text(
                        text = engine.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (engine.recommended) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ) {
                        Text(
                            text = if (engine.recommended) es.recommendedBadge else es.optionalBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (engine.recommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    Text(
                        text = es.engineScopeTags(engine),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val verText = inspection.active?.version?.let { "v$it" }
                    val statusText = if (isReady) {
                        if (verText != null) "$readyLabel · $verText" else readyLabel
                    } else {
                        "$missingLabel · ${engine.estimatedSizeLabel}"
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isReady) {
                            Color(0xFF2E9E5B).copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        },
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (isReady) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }

                    if (isReady) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = es.sourceLabel(inspection.sourceKind),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            // 第二行：能力说明 + 当前路径/体积
            Text(
                text = es.engineCapability(engine),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            inspection.active?.let { act ->
                val sizeSuffix = if (inspection.managedDirBytes > 0L && act.source == EngineSourceKind.MANAGED_PORTABLE) {
                    "  ·  ${DesktopUiHelpers.formatFileSize(inspection.managedDirBytes)}"
                } else {
                    ""
                }
                Text(
                    text = "${act.path}$sizeSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 发现本机更新系统版本提示条（一键改用）
            inspection.newerSystemCandidate?.let { newer ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${es.newerSystemBannerPrefix}: v${newer.version} (${newer.path})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        CompactActionButton(
                            text = es.switchToNewerBtn,
                            horizontalPaddingDp = 8.dp,
                            verticalPaddingDp = 4.dp,
                            onClick = { onSwitchToNewer(newer.path) },
                        )
                    }
                }
            }

            // 实时下载 / 解压 / 校验进度区
            if (isBusy) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val stageText = when (progress) {
                            is EngineInstallProgress.Resolving -> es.stageResolving
                            is EngineInstallProgress.Downloading -> {
                                val readStr = DesktopUiHelpers.formatFileSize(progress.bytesRead)
                                val totalStr = progress.totalBytes?.let { " / ${DesktopUiHelpers.formatFileSize(it)}" }.orEmpty()
                                val pctStr = progress.ratio?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                                "${es.stageDownloading}: $readStr$totalStr$pctStr"
                            }
                            is EngineInstallProgress.Extracting -> "${es.stageExtracting} (${progress.entriesDone})"
                            is EngineInstallProgress.Verifying -> es.stageVerifying
                            else -> ""
                        }
                        Text(
                            text = stageText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        CompactActionButton(
                            text = es.cancelDownloadBtn,
                            horizontalPaddingDp = 8.dp,
                            verticalPaddingDp = 3.dp,
                            onClick = onCancelDownload,
                        )
                    }
                    val ratio = (progress as? EngineInstallProgress.Downloading)?.ratio
                    if (ratio != null) {
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                }
            }

            // 冷静行内反馈（无顶部浮窗气泡）
            if (!isBusy && inlineMessage != null) {
                Text(
                    text = inlineMessage.second,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (inlineMessage.first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 底部操作按钮行
            if (!isBusy) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!isReady) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(onClick = onDownload),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = "${es.downloadBtn} (${engine.estimatedSizeLabel})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    } else {
                        CompactActionButton(
                            text = es.updateRedownloadBtn,
                            horizontalPaddingDp = 9.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = onDownload,
                        )
                    }

                    CompactActionButton(
                        text = es.importZipBtn,
                        horizontalPaddingDp = 9.dp,
                        verticalPaddingDp = 5.dp,
                        onClick = onImportZip,
                    )
                    CompactActionButton(
                        text = es.useMyProgramBtn,
                        horizontalPaddingDp = 9.dp,
                        verticalPaddingDp = 5.dp,
                        onClick = onPickCustomExe,
                    )
                    CompactActionButton(
                        text = es.websiteBtn,
                        horizontalPaddingDp = 9.dp,
                        verticalPaddingDp = 5.dp,
                        onClick = onOpenWebsite,
                    )
                    if (isReady) {
                        CompactActionButton(
                            text = es.locateBtn,
                            horizontalPaddingDp = 9.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = onLocateExe,
                        )
                    }
                    if (inspection.sourceKind == EngineSourceKind.CUSTOM_OVERRIDE) {
                        CompactActionButton(
                            text = es.resetOverrideBtn,
                            horizontalPaddingDp = 9.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = onResetOverride,
                        )
                    }
                    if (inspection.hasManagedInstall) {
                        CompactActionButton(
                            text = es.removeManagedBtn,
                            horizontalPaddingDp = 9.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = onRemoveManaged,
                        )
                    }
                }
            }
        }
    }
}
