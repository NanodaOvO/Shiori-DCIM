package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopLaunchIntent
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstallProgress
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstaller
import io.github.nanodaovo.shioridcim.desktop.engine.EngineProbe
import io.github.nanodaovo.shioridcim.desktop.engine.ExternalTools
import io.github.nanodaovo.shioridcim.desktop.engine.LaunchTargetTab
import io.github.nanodaovo.shioridcim.desktop.engine.SettingsManager
import io.github.nanodaovo.shioridcim.desktop.engine.ShortcutLocation
import io.github.nanodaovo.shioridcim.desktop.engine.UndoHistoryManager
import io.github.nanodaovo.shioridcim.desktop.engine.WindowsContextMenuManager
import io.github.nanodaovo.shioridcim.desktop.engine.WindowsShortcutManager
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.icons.AppIcons
import io.github.nanodaovo.shioridcim.ui.theme.ShioriDcimTheme
import io.github.nanodaovo.shioridcim.ui.theme.isEffectiveDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/** 桌面端主页面顺序（长期规范：所有接入时光机的模块一律排在时光机上方）：去iOS化 -> 批量修复 -> EXIF 编辑 -> 手机联机 -> 时光机 -> 底部设置 */
private enum class DesktopTab {
    IOS_MIGRATION,
    BATCH_REPAIR,
    EXIF_EDITOR,
    PHONE_BRIDGE,
    UNDO_HISTORY,
    SETTINGS,
}

/**
 * ============================================================================
 * Windows 桌面端正式主工作台框架（M4.1.1：可拖拽分栏持久化 + 零气泡极简反馈）
 * ============================================================================
 */
@Composable
fun DesktopWorkbenchScreen(
    window: ComposeWindow,
    onTitleChanged: (String) -> Unit = {},
    incomingLaunchIntent: DesktopLaunchIntent? = null,
    onLaunchIntentConsumed: () -> Unit = {},
) {
    val settingsManager = remember { SettingsManager() }
    var settings by remember { mutableStateOf(settingsManager.load()) }
    val appScope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(DesktopTab.IOS_MIGRATION) }
    var toolChain by remember {
        mutableStateOf(
            ExternalTools.detectToolChain(
                customToolsDir = settings.customToolsDir,
                engineOverrides = settings.engineOverrides,
            )
        )
    }
    val engineState = remember { EngineManagerState() }
    val undoManager = remember { UndoHistoryManager() }
    var undoRecords by remember { mutableStateOf(undoManager.loadHistory()) }

    // M4.4 Lite 首启引擎勾选引导弹窗（Full 版全部就绪时静默跳过零打扰）
    var showOnboardingDialog by remember { mutableStateOf(false) }
    var onboardingEvaluated by remember { mutableStateOf(false) }

    fun refreshEngineSuite(targetSettings: AppSettings = settings) {
        appScope.launch {
            engineState.isInspecting = true
            val report = EngineProbe.inspectAll(settings = targetSettings)
            engineState.suiteReport = report
            toolChain = report.toToolChainStatus()
            engineState.isInspecting = false

            if (!onboardingEvaluated) {
                onboardingEvaluated = true
                if (!targetSettings.engineOnboardingDone) {
                    if (shouldShowEngineOnboarding(targetSettings, report)) {
                        showOnboardingDialog = true
                    } else if (report.inspections.isNotEmpty()) {
                        // Full 便携版或本机 4 引擎已全部就绪：静默标记首启引导已完成
                        val doneSettings = settings.copy(engineOnboardingDone = true)
                        settings = doneSettings
                        settingsManager.save(doneSettings)
                    }
                }
            }
        }
    }

    fun startEngineDownload(engine: EngineId, mirrorPrefixOverride: String? = null) {
        engineState.activeJobs[engine]?.cancel()
        engineState.inlineMessages.remove(engine)
        engineState.highlightedEngine = null
        val effectiveMirror = mirrorPrefixOverride ?: settings.engineMirrorPrefix
        val job = appScope.launch {
            try {
                val res = EngineInstaller.installOnline(
                    engine = engine,
                    mirrorPrefix = effectiveMirror,
                    onProgress = { prog -> engineState.activeProgress[engine] = prog },
                )
                engineState.activeProgress.remove(engine)
                engineState.inlineMessages[engine] = res.success to res.message
                if (res.success) {
                    val nextSettings = if (engine.id in settings.engineOverrides) {
                        settings.copy(engineOverrides = settings.engineOverrides - engine.id).also {
                            settings = it
                            settingsManager.save(it)
                        }
                    } else {
                        settings
                    }
                    refreshEngineSuite(nextSettings)
                }
            } catch (_: CancellationException) {
                engineState.activeProgress.remove(engine)
                engineState.inlineMessages[engine] = false to "已取消 ${engine.displayName} 下载"
            } finally {
                engineState.activeJobs.remove(engine)
            }
        }
        engineState.activeJobs[engine] = job
    }

    LaunchedEffect(Unit) {
        refreshEngineSuite(settings)
    }

    // 跨 Tab 持久保活状态持有器
    val batchState = remember { BatchRepairTabState() }
    val exifState = remember { ExifEditorTabState() }
    val iosState = remember { IosMigrationTabState() }
    val bridgeState = remember {
        PhoneBridgeTabState().apply { portText = settings.bridgePort.toString() }
    }
    DisposableEffect(Unit) {
        onDispose {
            bridgeState.disconnectClient()
            engineState.cancelAll()
        }
    }

    fun openSettingsForEngine(engine: EngineId) {
        engineState.highlightedEngine = engine
        selectedTab = DesktopTab.SETTINGS
    }

    // 可鼠标拖拽调整的实时分栏比例与底部终端高度（松手/双击复原时持久化写入 settings.json！）
    var iosSplitRatio by remember { mutableFloatStateOf(settings.iosSplitRatio.coerceIn(0.48f, 0.78f)) }
    var batchSplitRatio by remember { mutableFloatStateOf(settings.batchSplitRatio.coerceIn(0.48f, 0.78f)) }
    var exifSplitRatio by remember { mutableFloatStateOf(settings.exifSplitRatio.coerceIn(0.45f, 0.78f)) }
    var bridgeSplitRatio by remember { mutableFloatStateOf(settings.bridgeSplitRatio.coerceIn(0.48f, 0.78f)) }
    var terminalHeightDp by remember {
        mutableFloatStateOf(
            settings.terminalHeightDp.coerceIn(WorkbenchLayout.MIN_TERMINAL_HEIGHT_DP, WorkbenchLayout.MAX_TERMINAL_HEIGHT_DP)
        )
    }

    fun persistLayoutPrefs() {
        val updated = settings.copy(
            iosSplitRatio = iosSplitRatio,
            batchSplitRatio = batchSplitRatio,
            exifSplitRatio = exifSplitRatio,
            bridgeSplitRatio = bridgeSplitRatio,
            terminalHeightDp = terminalHeightDp,
        )
        if (updated != settings) {
            settings = updated
            settingsManager.save(updated)
        }
    }

    // 跨 Tab 联动事件：从批量修复直达 EXIF、时光机还原刷新令牌、快捷键事件令牌
    var pendingExifJump by remember { mutableStateOf<Pair<Long, File>?>(null) }
    var externalRefreshToken by remember { mutableLongStateOf(0L) }
    var openShortcutToken by remember { mutableLongStateOf(0L) }
    var saveShortcutToken by remember { mutableLongStateOf(0L) }

    // 拖拽悬停与投放事件状态
    var isDraggingOver by remember { mutableStateOf(false) }
    var pendingDrop by remember { mutableStateOf<FileDropEvent?>(null) }

    // M4.3.2 Windows 右键菜单注册实时状态与冷静行内反馈
    var contextMenuRegistered by remember { mutableStateOf(WindowsContextMenuManager.isRegistered()) }
    var contextMenuNotice by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    // M4.3.3 桌面与开始菜单快捷方式磁盘实时状态与冷静行内反馈
    var desktopShortcutExists by remember { mutableStateOf(WindowsShortcutManager.isShortcutPresent(ShortcutLocation.DESKTOP)) }
    var startMenuShortcutExists by remember { mutableStateOf(WindowsShortcutManager.isShortcutPresent(ShortcutLocation.START_MENU)) }
    var shortcutNotice by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    // 每次切入设置页时自动回查磁盘与注册表真实状态（若用户手动删了桌面图标，开关立刻同步！）
    LaunchedEffect(selectedTab) {
        if (selectedTab == DesktopTab.SETTINGS) {
            contextMenuRegistered = WindowsContextMenuManager.isRegistered()
            desktopShortcutExists = WindowsShortcutManager.isShortcutPresent(ShortcutLocation.DESKTOP)
            startMenuShortcutExists = WindowsShortcutManager.isShortcutPresent(ShortcutLocation.START_MENU)
        }
    }

    // M4.3.2 响应右键菜单启动入参 / 单实例唤醒：自动置顶窗口、切换目标工作台并导入文件或文件夹！
    LaunchedEffect(incomingLaunchIntent?.id) {
        val intent = incomingLaunchIntent ?: return@LaunchedEffect
        val files = intent.existingFiles()
        runCatching {
            window.isVisible = true
            window.extendedState = window.extendedState and java.awt.Frame.ICONIFIED.inv()
            window.toFront()
            window.requestFocus()
        }
        if (files.isNotEmpty()) {
            when (intent.targetTab) {
                LaunchTargetTab.IOS_MIGRATION -> {
                    selectedTab = DesktopTab.IOS_MIGRATION
                    pendingDrop = FileDropEvent(id = intent.id, files = files)
                }
                LaunchTargetTab.TIMESTAMP_REPAIR -> {
                    selectedTab = DesktopTab.BATCH_REPAIR
                    pendingDrop = FileDropEvent(id = intent.id, files = files)
                }
                LaunchTargetTab.EXIF_EDITOR -> {
                    val singleFile = files.firstOrNull { it.isFile }
                    if (singleFile != null) {
                        selectedTab = DesktopTab.EXIF_EDITOR
                        pendingExifJump = intent.id to singleFile
                    } else {
                        selectedTab = DesktopTab.BATCH_REPAIR
                        pendingDrop = FileDropEvent(id = intent.id, files = files)
                    }
                }
            }
        }
        onLaunchIntentConsumed()
    }

    val currentStrings = remember(settings.language) { stringsFor(settings.language) }
    LaunchedEffect(currentStrings.appTitle) {
        onTitleChanged(currentStrings.appTitle)
    }

    val skikoSystemDark = isSystemInDarkTheme()
    val windowsSystemDark = remember(skikoSystemDark) {
        WindowsNativeWindow.isWindowsAppsDarkTheme() ?: skikoSystemDark
    }
    val effectiveDark = isEffectiveDarkTheme(settings.themeMode, systemDarkOverride = windowsSystemDark)
    LaunchedEffect(window) {
        WindowsNativeWindow.applyMultiSizeWindowIcons(window)
    }
    LaunchedEffect(window, settings.themeMode, effectiveDark) {
        WindowsNativeWindow.applyProcessDarkMode(settings.themeMode)
        WindowsNativeWindow.applyDarkTitleBar(window, effectiveDark)
    }

    ShioriDcimTheme(
        themeMode = settings.themeMode,
        seedColorHex = settings.seedColorHex,
        systemDarkOverride = windowsSystemDark,
    ) {
        CompositionLocalProvider(LocalStrings provides currentStrings) {
            val s = LocalStrings.current

            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.isCtrlPressed) {
                                when (ev.key) {
                                    Key.One -> {
                                        selectedTab = DesktopTab.IOS_MIGRATION
                                        true
                                    }
                                    Key.Two -> {
                                        selectedTab = DesktopTab.BATCH_REPAIR
                                        true
                                    }
                                    Key.Three -> {
                                        selectedTab = DesktopTab.EXIF_EDITOR
                                        true
                                    }
                                    Key.Four -> {
                                        selectedTab = DesktopTab.PHONE_BRIDGE
                                        true
                                    }
                                    Key.Five -> {
                                        undoRecords = undoManager.loadHistory()
                                        selectedTab = DesktopTab.UNDO_HISTORY
                                        true
                                    }
                                    Key.Six -> {
                                        selectedTab = DesktopTab.SETTINGS
                                        true
                                    }
                                    Key.O -> {
                                        openShortcutToken++
                                        true
                                    }
                                    Key.S -> {
                                        if (selectedTab == DesktopTab.EXIF_EDITOR) {
                                            saveShortcutToken++
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    else -> false
                                }
                            } else {
                                false
                            }
                        }
                        .mediaFileDropTarget(
                            onDraggingChanged = { dragging -> isDraggingOver = dragging },
                            onFilesDropped = { droppedFiles ->
                                if (selectedTab != DesktopTab.BATCH_REPAIR &&
                                    selectedTab != DesktopTab.IOS_MIGRATION &&
                                    selectedTab != DesktopTab.EXIF_EDITOR &&
                                    selectedTab != DesktopTab.PHONE_BRIDGE
                                ) {
                                    selectedTab = DesktopTab.BATCH_REPAIR
                                }
                                pendingDrop = FileDropEvent(id = System.nanoTime(), files = droppedFiles)
                            },
                        ),
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // ---------- 左侧清爽矢量导航栏 ----------
                        Surface(
                            modifier = Modifier.fillMaxHeight().width(88.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val navLogoPx = with(LocalDensity.current) { 44.dp.roundToPx() }
                                val navLogo = remember(navLogoPx) { WindowsNativeWindow.loadNavLogoBitmap(targetPx = navLogoPx) }
                                Surface(
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (navLogo != null) Color.Transparent else MaterialTheme.colorScheme.primary,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                                ) {
                                    if (navLogo != null) {
                                        Image(
                                            bitmap = navLogo,
                                            contentDescription = "Shiori DCIM",
                                            contentScale = ContentScale.Crop,
                                            filterQuality = FilterQuality.Medium,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "SD",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                NavRailVectorButton(
                                    icon = AppIcons.ResetImage,
                                    label = s.navIosMigration,
                                    tooltipTitle = s.navIosMigrationTooltipTitle,
                                    tooltipBody = s.navIosMigrationTooltipBody,
                                    selected = selectedTab == DesktopTab.IOS_MIGRATION,
                                    onClick = { selectedTab = DesktopTab.IOS_MIGRATION },
                                )
                                NavRailVectorButton(
                                    icon = AppIcons.EditSquare,
                                    label = s.navBatchRepair,
                                    tooltipTitle = s.navBatchRepairTooltipTitle,
                                    tooltipBody = s.navBatchRepairTooltipBody,
                                    selected = selectedTab == DesktopTab.BATCH_REPAIR,
                                    onClick = { selectedTab = DesktopTab.BATCH_REPAIR },
                                )
                                NavRailVectorButton(
                                    icon = AppIcons.InstantMix,
                                    label = s.navExifEditor,
                                    tooltipTitle = s.navExifEditorTooltipTitle,
                                    tooltipBody = s.navExifEditorTooltipBody,
                                    selected = selectedTab == DesktopTab.EXIF_EDITOR,
                                    onClick = { selectedTab = DesktopTab.EXIF_EDITOR },
                                )
                                NavRailVectorButton(
                                    icon = AppIcons.Devices,
                                    label = s.navPhoneBridge,
                                    tooltipTitle = s.navPhoneBridgeTooltipTitle,
                                    tooltipBody = s.navPhoneBridgeTooltipBody,
                                    selected = selectedTab == DesktopTab.PHONE_BRIDGE,
                                    onClick = { selectedTab = DesktopTab.PHONE_BRIDGE },
                                )
                                NavRailVectorButton(
                                    icon = AppIcons.History,
                                    label = s.navTimeMachine,
                                    tooltipTitle = s.navTimeMachineTooltipTitle,
                                    tooltipBody = s.navTimeMachineTooltipBody,
                                    selected = selectedTab == DesktopTab.UNDO_HISTORY,
                                    onClick = {
                                        undoRecords = undoManager.loadHistory()
                                        selectedTab = DesktopTab.UNDO_HISTORY
                                    },
                                )

                                Spacer(Modifier.weight(1f))

                                NavRailVectorButton(
                                    icon = AppIcons.Settings,
                                    label = s.navSettings,
                                    selected = selectedTab == DesktopTab.SETTINGS,
                                    onClick = { selectedTab = DesktopTab.SETTINGS },
                                )
                            }
                        }

                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // ---------- 右侧主内容区（无冗余顶部气泡，纯工作区 + 底部可拖拽日志终端） ----------
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when (selectedTab) {
                                DesktopTab.BATCH_REPAIR -> BatchRepairTab(
                                    state = batchState,
                                    settings = settings,
                                    toolChain = toolChain,
                                    undoManager = undoManager,
                                    splitRatio = batchSplitRatio,
                                    terminalHeightDp = terminalHeightDp,
                                    incomingDrop = pendingDrop,
                                    externalRefreshToken = externalRefreshToken,
                                    openShortcutToken = openShortcutToken,
                                    onSplitRatioChange = { batchSplitRatio = it },
                                    onTerminalHeightChange = { terminalHeightDp = it },
                                    onCommitLayoutPrefs = { persistLayoutPrefs() },
                                    onDropConsumed = { pendingDrop = null },
                                    onUndoHistoryChanged = { undoRecords = undoManager.loadHistory() },
                                    onOpenInExifEditor = { file ->
                                        pendingExifJump = System.nanoTime() to file
                                        selectedTab = DesktopTab.EXIF_EDITOR
                                    },
                                    onOpenEngineSettings = { openSettingsForEngine(it) },
                                )

                                DesktopTab.IOS_MIGRATION -> IosMigrationTab(
                                    state = iosState,
                                    settings = settings,
                                    toolChain = toolChain,
                                    splitRatio = iosSplitRatio,
                                    terminalHeightDp = terminalHeightDp,
                                    incomingDrop = pendingDrop,
                                    openShortcutToken = openShortcutToken,
                                    onSplitRatioChange = { iosSplitRatio = it },
                                    onTerminalHeightChange = { terminalHeightDp = it },
                                    onCommitLayoutPrefs = { persistLayoutPrefs() },
                                    onDropConsumed = { pendingDrop = null },
                                    bridgeState = bridgeState,
                                    onOpenEngineSettings = { openSettingsForEngine(it) },
                                )

                                DesktopTab.PHONE_BRIDGE -> PhoneBridgeTab(
                                    state = bridgeState,
                                    settings = settings,
                                    toolChain = toolChain,
                                    splitRatio = bridgeSplitRatio,
                                    terminalHeightDp = terminalHeightDp,
                                    incomingDrop = pendingDrop,
                                    openShortcutToken = openShortcutToken,
                                    onSplitRatioChange = { bridgeSplitRatio = it },
                                    onTerminalHeightChange = { terminalHeightDp = it },
                                    onCommitLayoutPrefs = { persistLayoutPrefs() },
                                    onDropConsumed = { pendingDrop = null },
                                    onOpenEngineSettings = { openSettingsForEngine(it) },
                                )

                                DesktopTab.UNDO_HISTORY -> UndoHistoryTab(
                                    records = undoRecords,
                                    toolChain = toolChain,
                                    undoManager = undoManager,
                                    terminalHeightDp = terminalHeightDp,
                                    onTerminalHeightChange = { terminalHeightDp = it },
                                    onCommitLayoutPrefs = { persistLayoutPrefs() },
                                    onRefresh = { undoRecords = undoManager.loadHistory() },
                                    onBatchRestored = {
                                        undoRecords = undoManager.loadHistory()
                                        externalRefreshToken++
                                    },
                                )

                                DesktopTab.EXIF_EDITOR -> ExifEditorTab(
                                    state = exifState,
                                    settings = settings,
                                    toolChain = toolChain,
                                    undoManager = undoManager,
                                    splitRatio = exifSplitRatio,
                                    terminalHeightDp = terminalHeightDp,
                                    incomingDrop = pendingDrop,
                                    incomingExternalFile = pendingExifJump,
                                    externalRefreshToken = externalRefreshToken,
                                    openShortcutToken = openShortcutToken,
                                    saveShortcutToken = saveShortcutToken,
                                    onSplitRatioChange = { exifSplitRatio = it },
                                    onTerminalHeightChange = { terminalHeightDp = it },
                                    onCommitLayoutPrefs = { persistLayoutPrefs() },
                                    onDropConsumed = { pendingDrop = null },
                                    onExternalFileConsumed = { pendingExifJump = null },
                                    onUndoHistoryChanged = { undoRecords = undoManager.loadHistory() },
                                    onOpenEngineSettings = { openSettingsForEngine(it) },
                                )

                                DesktopTab.SETTINGS -> SettingsTab(
                                    settings = settings,
                                    toolChain = toolChain,
                                    engineState = engineState,
                                    contextMenuRegistered = contextMenuRegistered,
                                    contextMenuNotice = contextMenuNotice,
                                    desktopShortcutExists = desktopShortcutExists,
                                    startMenuShortcutExists = startMenuShortcutExists,
                                    shortcutNotice = shortcutNotice,
                                    onUpdateSettings = { updated ->
                                        val toolPathsChanged = updated.customToolsDir != settings.customToolsDir ||
                                            updated.engineOverrides != settings.engineOverrides
                                        val languageChanged = updated.language != settings.language
                                        settings = updated
                                        settingsManager.save(updated)
                                        if (toolPathsChanged) {
                                            refreshEngineSuite(updated)
                                        }
                                        // 若已启用右键菜单且切换了界面语言，自动同步刷新右键子菜单语言！
                                        if (languageChanged && contextMenuRegistered) {
                                            val res = WindowsContextMenuManager.registerMoreOptionsMenu(updated.language)
                                            contextMenuRegistered = WindowsContextMenuManager.isRegistered()
                                            contextMenuNotice = res.success to res.message
                                        }
                                    },
                                    onToggleContextMenu = { enable ->
                                        val res = if (enable) {
                                            WindowsContextMenuManager.registerMoreOptionsMenu(settings.language)
                                        } else {
                                            WindowsContextMenuManager.unregisterAll()
                                        }
                                        val nowRegistered = WindowsContextMenuManager.isRegistered()
                                        contextMenuRegistered = nowRegistered
                                        val detail = if (res.success && res.launchTargetSummary.isNotBlank()) {
                                            "${res.message} · ${res.launchTargetSummary}"
                                        } else {
                                            res.message
                                        }
                                        contextMenuNotice = res.success to detail
                                        val updated = settings.copy(
                                            contextMenuEnabled = nowRegistered,
                                            contextMenuPlacement = AppSettings.CONTEXT_MENU_MORE_OPTIONS,
                                        )
                                        settings = updated
                                        settingsManager.save(updated)
                                    },
                                    onToggleDesktopShortcut = { enable ->
                                        val res = if (enable) {
                                            WindowsShortcutManager.createShortcut(ShortcutLocation.DESKTOP)
                                        } else {
                                            WindowsShortcutManager.removeShortcut(ShortcutLocation.DESKTOP)
                                        }
                                        desktopShortcutExists = WindowsShortcutManager.isShortcutPresent(ShortcutLocation.DESKTOP)
                                        val detail = if (res.shortcutPath.isNotBlank()) {
                                            "${res.message} · ${res.shortcutPath}"
                                        } else {
                                            res.message
                                        }
                                        shortcutNotice = res.success to detail
                                    },
                                    onToggleStartMenuShortcut = { enable ->
                                        val res = if (enable) {
                                            WindowsShortcutManager.createShortcut(ShortcutLocation.START_MENU)
                                        } else {
                                            WindowsShortcutManager.removeShortcut(ShortcutLocation.START_MENU)
                                        }
                                        startMenuShortcutExists = WindowsShortcutManager.isShortcutPresent(ShortcutLocation.START_MENU)
                                        val detail = if (res.shortcutPath.isNotBlank()) {
                                            "${res.message} · ${res.shortcutPath}"
                                        } else {
                                            res.message
                                        }
                                        shortcutNotice = res.success to detail
                                    },
                                    onRedetectTools = {
                                        EngineProbe.clearVersionCache()
                                        refreshEngineSuite(settings)
                                    },
                                    onOpenEngineOnboarding = {
                                        if (engineState.suiteReport != null) {
                                            showOnboardingDialog = true
                                        }
                                    },
                                    onDownloadEngine = { engine -> startEngineDownload(engine) },
                                    onCancelEngineDownload = { engine ->
                                        engineState.activeJobs[engine]?.cancel()
                                    },
                                    onImportEngineZip = { engine, zipFile ->
                                        engineState.activeJobs[engine]?.cancel()
                                        engineState.inlineMessages.remove(engine)
                                        engineState.highlightedEngine = null
                                        val job = appScope.launch {
                                            try {
                                                val res = EngineInstaller.installFromLocalZip(
                                                    engine = engine,
                                                    zipFile = zipFile,
                                                    onProgress = { prog -> engineState.activeProgress[engine] = prog },
                                                )
                                                engineState.activeProgress.remove(engine)
                                                engineState.inlineMessages[engine] = res.success to res.message
                                                if (res.success) {
                                                    val nextSettings = if (engine.id in settings.engineOverrides) {
                                                        settings.copy(engineOverrides = settings.engineOverrides - engine.id).also {
                                                            settings = it
                                                            settingsManager.save(it)
                                                        }
                                                    } else {
                                                        settings
                                                    }
                                                    refreshEngineSuite(nextSettings)
                                                }
                                            } finally {
                                                engineState.activeJobs.remove(engine)
                                            }
                                        }
                                        engineState.activeJobs[engine] = job
                                    },
                                    onPickCustomEngineExe = { engine, exeFile ->
                                        engineState.highlightedEngine = null
                                        appScope.launch {
                                            val res = EngineInstaller.validateCustomExecutable(engine, exeFile)
                                            engineState.inlineMessages[engine] = res.success to res.message
                                            if (res.success && !res.exePath.isNullOrBlank()) {
                                                val updated = settings.copy(
                                                    engineOverrides = settings.engineOverrides + (engine.id to res.exePath),
                                                )
                                                settings = updated
                                                settingsManager.save(updated)
                                                refreshEngineSuite(updated)
                                            }
                                        }
                                    },
                                    onSwitchToNewerSystemEngine = { engine, newerPath ->
                                        engineState.highlightedEngine = null
                                        val updated = settings.copy(
                                            engineOverrides = settings.engineOverrides + (engine.id to newerPath),
                                        )
                                        settings = updated
                                        settingsManager.save(updated)
                                        engineState.inlineMessages[engine] = true to "已切换至本机新版：$newerPath"
                                        refreshEngineSuite(updated)
                                    },
                                    onResetEngineOverride = { engine ->
                                        val updated = settings.copy(
                                            engineOverrides = settings.engineOverrides - engine.id,
                                        )
                                        settings = updated
                                        settingsManager.save(updated)
                                        engineState.inlineMessages.remove(engine)
                                        refreshEngineSuite(updated)
                                    },
                                    onRemoveManagedEngine = { engine ->
                                        appScope.launch {
                                            val ok = EngineInstaller.removeManagedEngine(engine)
                                            engineState.inlineMessages[engine] = ok to if (ok) {
                                                "已移除便携目录中的 ${engine.displayName}"
                                            } else {
                                                "移除失败，请确认文件未被占用"
                                            }
                                            refreshEngineSuite(settings)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // ---------- M4.4 Lite 首启引擎按需勾选引导弹窗 ----------
                    val currentReport = engineState.suiteReport
                    if (showOnboardingDialog && currentReport != null) {
                        EngineOnboardingDialog(
                            settings = settings,
                            report = currentReport,
                            onSkip = { mirror ->
                                showOnboardingDialog = false
                                val updated = settings.copy(
                                    engineOnboardingDone = true,
                                    engineMirrorPrefix = mirror,
                                )
                                settings = updated
                                settingsManager.save(updated)
                            },
                            onInstallSelected = { engines, mirror ->
                                showOnboardingDialog = false
                                val updated = settings.copy(
                                    engineOnboardingDone = true,
                                    engineMirrorPrefix = mirror,
                                )
                                settings = updated
                                settingsManager.save(updated)
                                selectedTab = DesktopTab.SETTINGS
                                engines.firstOrNull()?.let { engineState.highlightedEngine = it }
                                engines.forEach { engine ->
                                    startEngineDownload(engine, mirrorPrefixOverride = mirror)
                                }
                            },
                        )
                    }

                    // ---------- 全局原生拖拽高亮蒙层 ----------
                    if (isDraggingOver) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = s.dropOverlayTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = s.dropOverlaySubtitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavRailVectorButton(
    icon: ImageVector,
    label: String,
    tooltipTitle: String? = null,
    tooltipBody: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val pillBg = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        isHovered -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    val buttonContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interactionSource)
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                modifier = Modifier.width(56.dp).height(34.dp),
                shape = RoundedCornerShape(17.dp),
                color = pillBg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }

    if (!tooltipTitle.isNullOrBlank() && !tooltipBody.isNullOrBlank()) {
        TooltipArea(
            tooltip = {
                Surface(
                    modifier = Modifier.widthIn(min = 220.dp, max = 320.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = tooltipTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = tooltipBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
            delayMillis = 260,
            tooltipPlacement = TooltipPlacement.ComponentRect(
                anchor = Alignment.CenterEnd,
                alignment = Alignment.CenterEnd,
                offset = DpOffset(10.dp, 0.dp),
            ),
        ) {
            buttonContent()
        }
    } else {
        buttonContent()
    }
}
