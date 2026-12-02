package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.ExternalTools
import io.github.nanodaovo.shioridcim.desktop.engine.IosMigrationEngine
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlinx.coroutines.launch
import java.io.File

/**
 * ============================================================================
 * Tab 1：去iOS化 — iOS 源头保真迁移工作台（M4.1.1：统一可拖拽双栏 + 三大开关 + 常驻执行底栏）
 *
 * M4.1.1 布局与交互革新：
 * 1. 顶部卡片收束为紧凑单行（与「批量修复」「EXIF 编辑」等高对齐，切页零跳动）；
 * 2. 主体升级为「左：预检任务清单 ↔ 右：转换配置与输出面板」可拖拽双栏（默认 67:33，双击复原）；
 * 3. 右侧面板提供三大无歧义开关（实况照片→动态照片 / MOV→MP4 / HEIC→JPG），默认全开，关闭后实时跳过且绝不复制；
 * 4. 底部常驻主按钮「开始保真转换 (数量)」与「ADB 直推手机」，括号内实时标示本次处理的媒体数量（实况对 + 单张图片/视频）。
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IosMigrationTab(
    state: IosMigrationTabState,
    settings: AppSettings,
    toolChain: ToolChainStatus,
    splitRatio: Float,
    terminalHeightDp: Float,
    incomingDrop: FileDropEvent?,
    openShortcutToken: Long,
    onSplitRatioChange: (Float) -> Unit,
    onTerminalHeightChange: (Float) -> Unit,
    onCommitLayoutPrefs: () -> Unit,
    onDropConsumed: () -> Unit,
    bridgeState: PhoneBridgeTabState? = null,
    onOpenEngineSettings: (EngineId) -> Unit = {},
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var lightboxTask by remember { mutableStateOf<IosMigrationEngine.MigrationTaskItem?>(null) }

    val activeOptions = IosMigrationEngine.MigrationOptions(
        enableLivePhotoToMotion = state.enableLivePhoto,
        enableMovToMp4 = state.enableMovToMp4,
        enableHeicToJpg = state.enableHeicToJpg,
        tzOffsetMinutes = settings.defaultTzOffsetMinutes,
    )

    fun applyAnalysisResult(res: IosMigrationEngine.MigrationAnalysis) {
        state.analysis = res
        state.selectedIds = res.tasks.map { it.id }.toSet()
        val liveCount = res.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.LIVE_PHOTO }
        val movCount = res.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4 }
        val heicCount = res.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.HEIC_PHOTO }
        state.appendLog("Analyzed: Live=$liveCount, MOV=$movCount, HEIC=$heicCount (ignored .AAE x${res.ignoredAaeCount})")
    }

    fun runAnalyzeDir(srcPath: String) {
        val dir = File(srcPath.trim())
        if (!dir.exists() || !dir.isDirectory) {
            state.appendLog("[!] Source directory not found: $srcPath")
            return
        }
        DesktopUiHelpers.rememberDirectory(dir)
        if (state.outputDirPath.isBlank()) {
            state.outputDirPath = File(dir, "Shiori_DCIM_Output").absolutePath
        }
        scope.launch {
            state.isBusy = true
            state.appendLog("Analyzing: ${dir.absolutePath} (recursive=${state.recursiveScan}) ...")
            // 扫描时采集全部候选类型缓存至 state.analysis，方便右侧三开关随时实时开关生效无需重扫
            val res = IosMigrationEngine.analyzeDirectory(
                sourceDir = dir,
                toolChain = toolChain,
                options = IosMigrationEngine.MigrationOptions(
                    tzOffsetMinutes = settings.defaultTzOffsetMinutes,
                ),
                recursive = state.recursiveScan,
            )
            applyAnalysisResult(res)
            state.isBusy = false
        }
    }

    fun runAnalyzeFiles(files: List<File>) {
        val baseDir = files.firstOrNull()?.parentFile
        if (baseDir != null) {
            DesktopUiHelpers.rememberDirectory(baseDir)
            state.sourceDirPath = baseDir.absolutePath
            if (state.outputDirPath.isBlank()) {
                state.outputDirPath = File(baseDir, "Shiori_DCIM_Output").absolutePath
            }
        }
        scope.launch {
            state.isBusy = true
            state.appendLog("Analyzing ${files.size} dropped iOS files ...")
            val res = IosMigrationEngine.analyzeFiles(
                files = files,
                toolChain = toolChain,
                options = IosMigrationEngine.MigrationOptions(
                    tzOffsetMinutes = settings.defaultTzOffsetMinutes,
                ),
            )
            applyAnalysisResult(res)
            state.isBusy = false
        }
    }

    // 响应 Ctrl+O 快捷键选源目录
    var handledOpenToken by remember { mutableStateOf(openShortcutToken) }
    LaunchedEffect(openShortcutToken) {
        if (openShortcutToken != handledOpenToken && !state.isBusy) {
            handledOpenToken = openShortcutToken
            DesktopUiHelpers.pickDirectory(s.iosPickSourceBtn, state.sourceDirPath)?.let { picked ->
                state.sourceDirPath = picked
                state.outputDirPath = File(picked, "Shiori_DCIM_Output").absolutePath
                runAnalyzeDir(picked)
            }
        }
    }

    // 响应原生拖拽文件夹或实况文件对进窗口
    LaunchedEffect(incomingDrop?.id) {
        val event = incomingDrop ?: return@LaunchedEffect
        val dropped = event.files
        if (dropped.size == 1 && dropped.first().isDirectory) {
            val picked = dropped.first().absolutePath
            state.sourceDirPath = picked
            state.outputDirPath = File(picked, "Shiori_DCIM_Output").absolutePath
            runAnalyzeDir(picked)
        } else {
            val expanded = mutableListOf<File>()
            for (f in dropped) {
                if (f.isDirectory) f.listFiles()?.filter { it.isFile }?.let { expanded.addAll(it) }
                else if (f.isFile) expanded.add(f)
            }
            if (expanded.isNotEmpty()) runAnalyzeFiles(expanded)
        }
        onDropConsumed()
    }

    // 若用户关掉了当前正在筛选的类型开关，自动切回「全部」避免空屏困惑
    LaunchedEffect(state.enableLivePhoto, state.enableMovToMp4, state.enableHeicToJpg) {
        when (state.activeFilter) {
            IosTaskFilterUi.LIVE_PHOTO -> if (!state.enableLivePhoto) state.activeFilter = IosTaskFilterUi.ALL
            IosTaskFilterUi.MOV_TO_MP4 -> if (!state.enableMovToMp4) state.activeFilter = IosTaskFilterUi.ALL
            IosTaskFilterUi.HEIC_PHOTO -> if (!state.enableHeicToJpg) state.activeFilter = IosTaskFilterUi.ALL
            IosTaskFilterUi.ALL -> Unit
        }
    }

    val allTasks = state.analysis?.tasks ?: emptyList()
    val enabledTasks = remember(allTasks, state.enableLivePhoto, state.enableMovToMp4, state.enableHeicToJpg) {
        allTasks.filter { activeOptions.isEnabled(it.type) }
    }
    val filteredTasks = remember(enabledTasks, state.activeFilter) {
        when (state.activeFilter) {
            IosTaskFilterUi.ALL -> enabledTasks
            IosTaskFilterUi.LIVE_PHOTO -> enabledTasks.filter { it.type == IosMigrationEngine.MigrationTaskType.LIVE_PHOTO }
            IosTaskFilterUi.MOV_TO_MP4 -> enabledTasks.filter { it.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4 }
            IosTaskFilterUi.HEIC_PHOTO -> enabledTasks.filter { it.type == IosMigrationEngine.MigrationTaskType.HEIC_PHOTO }
        }
    }
    val tasksToRun = remember(enabledTasks, state.selectedIds) {
        enabledTasks.filter { it.id in state.selectedIds }
    }

    fun onToggleTypeSwitch(type: IosMigrationEngine.MigrationTaskType, enabled: Boolean) {
        when (type) {
            IosMigrationEngine.MigrationTaskType.LIVE_PHOTO -> state.enableLivePhoto = enabled
            IosMigrationEngine.MigrationTaskType.MOV_TO_MP4 -> state.enableMovToMp4 = enabled
            IosMigrationEngine.MigrationTaskType.HEIC_PHOTO -> state.enableHeicToJpg = enabled
        }
        if (enabled && allTasks.isNotEmpty()) {
            // 重新开启某类时自动勾选该类条目，免去再次手点
            state.selectedIds = state.selectedIds + allTasks.filter { it.type == type }.map { it.id }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(WorkbenchLayout.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // ==================== 1. 顶部精简单行源目录栏（与批量修复 / EXIF 编辑等高对齐） ====================
        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = WorkbenchLayout.TOP_CARD_PADDING_DP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.sourceDirPath,
                    onValueChange = { state.sourceDirPath = it },
                    label = { Text(s.iosSourceDirLabel) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    enabled = !state.isBusy,
                    onClick = {
                        DesktopUiHelpers.pickDirectory(s.iosPickSourceBtn, state.sourceDirPath)?.let { picked ->
                            state.sourceDirPath = picked
                            state.outputDirPath = File(picked, "Shiori_DCIM_Output").absolutePath
                            runAnalyzeDir(picked)
                        }
                    },
                ) { Text(s.iosPickSourceBtn) }
                Spacer(Modifier.width(6.dp))
                CompactCheckboxLabel(
                    checked = state.recursiveScan,
                    onCheckedChange = { state.recursiveScan = it },
                    label = s.includeSubfolders,
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                )
                Spacer(Modifier.width(16.dp))
                Button(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    enabled = !state.isBusy && state.sourceDirPath.isNotBlank(),
                    onClick = { runAnalyzeDir(state.sourceDirPath) },
                ) { Text(s.iosAnalyzeBtn) }
            }
        }

        Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))

        // ==================== 2. 主体可拖拽双栏：左预检任务清单 ↔ 右转换配置与常驻执行栏 ====================
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val clampedRatio = splitRatio.coerceIn(0.48f, 0.78f)
            Row(modifier = Modifier.fillMaxSize()) {
                // ---------- 左栏：预检任务清单 ----------
                SoftCard(
                    modifier = Modifier.weight(clampedRatio).fillMaxHeight(),
                    contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val aaeNote = state.analysis?.let { if (it.ignoredAaeCount > 0) " (.AAE x${it.ignoredAaeCount})" else "" } ?: ""
                        Text(
                            text = "${s.iosTaskListTitle} (${tasksToRun.size}/${enabledTasks.size})$aaeNote",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (enabledTasks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                CompactActionButton(
                                    text = s.selectAllCurrent,
                                    horizontalPaddingDp = 8.dp,
                                    verticalPaddingDp = 3.dp,
                                    onClick = { state.selectedIds = state.selectedIds + filteredTasks.map { it.id } },
                                )
                                CompactActionButton(
                                    text = s.clearSelection,
                                    horizontalPaddingDp = 8.dp,
                                    verticalPaddingDp = 3.dp,
                                    onClick = { state.selectedIds = state.selectedIds - filteredTasks.map { it.id }.toSet() },
                                )
                            }
                        }
                    }

                    // 类型筛选胶囊（仅展示当前右侧已开启的类别）
                    if (enabledTasks.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val liveCnt = enabledTasks.count { it.type == IosMigrationEngine.MigrationTaskType.LIVE_PHOTO }
                            val movCnt = enabledTasks.count { it.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4 }
                            val heicCnt = enabledTasks.count { it.type == IosMigrationEngine.MigrationTaskType.HEIC_PHOTO }
                            CleanPillButton(
                                text = "${s.iosFilterAll} (${enabledTasks.size})",
                                selected = state.activeFilter == IosTaskFilterUi.ALL,
                                onClick = { state.activeFilter = IosTaskFilterUi.ALL },
                            )
                            if (state.enableLivePhoto) {
                                CleanPillButton(
                                    text = "${s.iosFilterLive} ($liveCnt)",
                                    selected = state.activeFilter == IosTaskFilterUi.LIVE_PHOTO,
                                    onClick = { state.activeFilter = IosTaskFilterUi.LIVE_PHOTO },
                                )
                            }
                            if (state.enableMovToMp4) {
                                CleanPillButton(
                                    text = "${s.iosFilterMov} ($movCnt)",
                                    selected = state.activeFilter == IosTaskFilterUi.MOV_TO_MP4,
                                    onClick = { state.activeFilter = IosTaskFilterUi.MOV_TO_MP4 },
                                )
                            }
                            if (state.enableHeicToJpg) {
                                CleanPillButton(
                                    text = "${s.iosFilterHeic} ($heicCnt)",
                                    selected = state.activeFilter == IosTaskFilterUi.HEIC_PHOTO,
                                    onClick = { state.activeFilter = IosTaskFilterUi.HEIC_PHOTO },
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (filteredTasks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = when {
                                    allTasks.isEmpty() -> s.iosEmptyHint
                                    enabledTasks.isEmpty() -> s.iosAllDisabledHint
                                    else -> s.emptyFilterHint
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredTasks, key = { it.id }) { task ->
                                val checked = task.id in state.selectedIds
                                val mediaKind = if (task.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4) MediaKind.VIDEO else MediaKind.IMAGE
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), shape = RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { now ->
                                            state.selectedIds = if (now) state.selectedIds + task.id else state.selectedIds - task.id
                                        },
                                    )
                                    DesktopMediaThumb(
                                        file = task.primaryFile,
                                        kind = mediaKind,
                                        toolChain = toolChain,
                                        sizeDp = 44.dp,
                                        cornerDp = 8.dp,
                                        isMotionPhoto = task.type == IosMigrationEngine.MigrationTaskType.LIVE_PHOTO,
                                        onClick = { lightboxTask = task },
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "[${task.type.labelZh}]",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                            val srcDesc = if (task.companionVideoFile != null) {
                                                "${task.primaryFile.name} + ${task.companionVideoFile.name} (${task.pairMethod})"
                                            } else {
                                                task.primaryFile.name
                                            }
                                            Text(
                                                text = srcDesc,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = "→ ${task.outputFileName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val timeInfo = task.resolvedTime?.let {
                                            "${it.localTime.toDisplayString()}  |  ${it.detail}"
                                        } ?: s.noEmbeddedTimeLabel
                                        Text(
                                            text = timeInfo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (task.resolvedTime != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ---------- 可拖拽左右分隔条（默认 67:33，双击复原！） ----------
                VerticalPaneSplitter(
                    totalWidthPx = totalWidthPx,
                    currentRatio = clampedRatio,
                    minRatio = 0.48f,
                    maxRatio = 0.78f,
                    onRatioChange = onSplitRatioChange,
                    onDragEnd = onCommitLayoutPrefs,
                    onDoubleClickReset = {
                        onSplitRatioChange(AppSettings.DEFAULT_IOS_SPLIT_RATIO)
                        onCommitLayoutPrefs()
                    },
                )

                // ---------- 右栏：三大转换开关 + 输出与 ADB 配置 + 底部常驻执行按钮 ----------
                SoftCard(
                    modifier = Modifier.weight(1f - clampedRatio).fillMaxHeight(),
                    contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(s.iosConfigPanelTitle, style = MaterialTheme.typography.titleMedium)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingSwitchRow(
                                checked = state.enableLivePhoto,
                                onCheckedChange = { onToggleTypeSwitch(IosMigrationEngine.MigrationTaskType.LIVE_PHOTO, it) },
                                label = s.iosEnableLivePhotoSwitch,
                            )
                            SettingSwitchRow(
                                checked = state.enableMovToMp4,
                                onCheckedChange = { onToggleTypeSwitch(IosMigrationEngine.MigrationTaskType.MOV_TO_MP4, it) },
                                label = s.iosEnableMovToMp4Switch,
                            )
                            SettingSwitchRow(
                                checked = state.enableHeicToJpg,
                                onCheckedChange = { onToggleTypeSwitch(IosMigrationEngine.MigrationTaskType.HEIC_PHOTO, it) },
                                label = s.iosEnableHeicToJpgSwitch,
                            )
                            Text(
                                text = s.iosSwitchRuleHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            val missingIosEngine = when {
                                (state.enableLivePhoto || state.enableMovToMp4 || state.enableHeicToJpg) && !toolChain.hasExifTool -> EngineId.EXIFTOOL
                                (state.enableLivePhoto || state.enableMovToMp4) && !toolChain.hasFfmpeg -> EngineId.FFMPEG
                                (state.enableLivePhoto || state.enableHeicToJpg) && !toolChain.hasMagick -> EngineId.IMAGEMAGICK
                                else -> null
                            }
                            if (missingIosEngine != null) {
                                val es = remember(settings.language) { engineStringsFor(settings.language) }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${es.missingEngineHintPrefix} ${missingIosEngine.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        )
                                        CompactActionButton(
                                            text = es.goInstallEngineBtn,
                                            horizontalPaddingDp = 7.dp,
                                            verticalPaddingDp = 3.dp,
                                            onClick = { onOpenEngineSettings(missingIosEngine) },
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 2.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )

                            OutlinedTextField(
                                value = state.outputDirPath,
                                onValueChange = { state.outputDirPath = it },
                                label = {
                                    Text(
                                        text = s.iosOutputDirLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isBusy,
                                    onClick = {
                                        DesktopUiHelpers.pickDirectory(s.iosPickOutputBtn, state.outputDirPath)?.let { state.outputDirPath = it }
                                    },
                                ) { Text(s.iosPickOutputBtn, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    enabled = state.outputDirPath.isNotBlank() && File(state.outputDirPath.trim()).exists(),
                                    onClick = { DesktopUiHelpers.revealInExplorer(File(state.outputDirPath.trim())) },
                                ) { Text(s.iosOpenOutputDirBtn, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }

                            OutlinedTextField(
                                value = state.phoneTargetDir,
                                onValueChange = { state.phoneTargetDir = it },
                                label = {
                                    Text(
                                        text = s.iosPhoneTargetDirLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // 底部常驻执行区（括号内展示本次将转换的媒体数：实况对 + 图片/视频单张数）
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                enabled = !state.isBusy && tasksToRun.isNotEmpty() && state.outputDirPath.isNotBlank(),
                                onClick = {
                                    val runList = tasksToRun
                                    val runOptions = activeOptions
                                    scope.launch {
                                        state.isBusy = true
                                        state.progressRatio = 0f
                                        state.appendLog("=== Start (${runList.size}) ===")
                                        val (produced, failed) = IosMigrationEngine.executeTasks(
                                            tasks = runList,
                                            outputDir = File(state.outputDirPath.trim()),
                                            toolChain = toolChain,
                                            options = runOptions,
                                            onProgress = { done, total, line ->
                                                state.progressRatio = if (total > 0) done.toFloat() / total else 1f
                                                state.appendLog(line)
                                            },
                                        )
                                        state.lastProducedFiles = produced
                                        val summary = "OK ${produced.size}, Fail $failed -> ${state.outputDirPath}"
                                        state.appendLog("=== Done: $summary ===")
                                        state.isBusy = false
                                    }
                                },
                            ) {
                                Text(if (state.isBusy) s.iosConvertingBtn else "${s.iosStartConvertBtn} (${tasksToRun.size})")
                            }

                            val bridgeActive = bridgeState?.isConnected == true && bridgeState.client != null
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                enabled = !state.isBusy && (bridgeActive || toolChain.hasAdb) && (state.lastProducedFiles.isNotEmpty() || File(state.outputDirPath).exists()),
                                onClick = {
                                    val filesToPush = if (state.lastProducedFiles.isNotEmpty()) {
                                        state.lastProducedFiles.filter { it.exists() }
                                    } else {
                                        File(state.outputDirPath.trim()).listFiles()?.filter { it.isFile } ?: emptyList()
                                    }
                                    if (filesToPush.isEmpty()) {
                                        state.appendLog("[!] No output files ready to push.")
                                        return@OutlinedButton
                                    }
                                    val targetRemote = state.phoneTargetDir.trim().ifEmpty { "/sdcard/DCIM/Shiori_DCIM_Output" }
                                    scope.launch {
                                        state.isBusy = true
                                        state.progressRatio = 0f
                                        val activeBridgeClient = if (bridgeState?.isConnected == true) bridgeState.client else null
                                        if (activeBridgeClient != null) {
                                            state.appendLog("=== Ktor Bridge Streaming Push (${filesToPush.size}) -> $targetRemote ===")
                                            var okCount = 0
                                            var failCount = 0
                                            filesToPush.forEachIndexed { idx, file ->
                                                runCatching {
                                                    val res = activeBridgeClient.pushFileStreaming(
                                                        localFile = file,
                                                        targetRemoteDir = targetRemote,
                                                        tzOffsetMinutes = settings.defaultTzOffsetMinutes,
                                                        onBytesSent = { sent, total ->
                                                            val frac = if (total > 0L) sent.toFloat() / total else 1f
                                                            state.progressRatio = (idx + frac) / filesToPush.size.toFloat()
                                                        },
                                                    )
                                                    if (res.success) {
                                                        okCount++
                                                        state.appendLog("[✓ Bridge Push] ${res.savedPath}")
                                                    } else {
                                                        failCount++
                                                        state.appendLog("[!] Bridge Push rejected: ${file.name} -> ${res.message}")
                                                    }
                                                }.onFailure { err ->
                                                    failCount++
                                                    state.appendLog("[!] Bridge Push error (${file.name}): ${err.message}")
                                                }
                                            }
                                            state.appendLog("Bridge push complete: OK $okCount / ${filesToPush.size} (Fail $failCount) -> $targetRemote")
                                        } else {
                                            val (_, msg) = ExternalTools.pushFilesToAndroidViaAdb(
                                                adbPath = toolChain.adbPath!!,
                                                files = filesToPush,
                                                remoteDir = targetRemote,
                                                tzOffsetMinutes = settings.defaultTzOffsetMinutes,
                                                onProgress = { done, total, line ->
                                                    state.progressRatio = if (total > 0) done.toFloat() / total else 1f
                                                    state.appendLog(line)
                                                },
                                            )
                                            state.appendLog(msg)
                                        }
                                        state.isBusy = false
                                    }
                                },
                            ) {
                                Text(
                                    text = if (bridgeActive) "${s.bridgePushExecuteBtn} (Bridge)" else s.iosAdbPushBtn,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ==================== 3. 统一底部可拖拽日志终端 ====================
        WorkbenchLogTerminal(
            logs = state.logs,
            isBusy = state.isBusy,
            progressRatio = state.progressRatio,
            terminalHeightDp = terminalHeightDp,
            onTerminalHeightChange = onTerminalHeightChange,
            onTerminalHeightCommit = onCommitLayoutPrefs,
        )
    }

    lightboxTask?.let { task ->
        val kind = if (task.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4) MediaKind.VIDEO else MediaKind.IMAGE
        MediaLightboxDialog(
            file = task.primaryFile,
            kind = kind,
            toolChain = toolChain,
            subtitle = task.resolvedTime?.localTime?.toDisplayString() ?: s.noEmbeddedTimeLabel,
            onOpenInExif = null,
            onDismiss = { lightboxTask = null },
        )
    }
}
