package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.repair.BatchRepairPlanner
import io.github.nanodaovo.shioridcim.core.engine.repair.TimeSyncMode
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopMediaScanner
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopMetadataWriter
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopSortMode
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.LocalMapPickerServer
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.UndoHistoryManager
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.AppStrings
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * ============================================================================
 * Tab 2：批量时间 / 地点修复工作台（M4.1 全面革新版 — 对齐移动端先进体验）
 *
 * M4.1 重大升级：
 * 1. 全状态保活（[BatchRepairTabState]），切去时光机/设置再切回零丢失；
 * 2. 告别纯文字盲修：内置缩略图（图片 + FFmpeg 视频首帧 + ImageMagick HEIC）、清单/图格双视图切换、点击大图灯箱预览；
 * 3. 多模式排序下拉（拍摄时间 / 修改时间 / 文件名）+ 实时文件名/异常关键词搜索；
 * 4. 桌面端 `Shift + 点击` 区间连选 + 区间/顺延策略下支持 `↑/↓` 手动调整文件顺序；
 * 5. 每行一键直达「EXIF 编辑」精修或定位资源管理器；
 * 6. 新增「已合成动态照片 MVIMG」默认保护开关，与 iOS 实况对双保险防截断！
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchRepairTab(
    state: BatchRepairTabState,
    settings: AppSettings,
    toolChain: ToolChainStatus,
    undoManager: UndoHistoryManager,
    splitRatio: Float,
    terminalHeightDp: Float,
    incomingDrop: FileDropEvent?,
    externalRefreshToken: Long,
    openShortcutToken: Long,
    onSplitRatioChange: (Float) -> Unit,
    onTerminalHeightChange: (Float) -> Unit,
    onCommitLayoutPrefs: () -> Unit,
    onDropConsumed: () -> Unit,
    onUndoHistoryChanged: () -> Unit,
    onOpenInExifEditor: (File) -> Unit,
    onOpenEngineSettings: (EngineId) -> Unit = {},
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()

    var showSortMenu by remember { mutableStateOf(false) }
    var lightboxItem by remember { mutableStateOf<MediaFileItem?>(null) }
    var shiftHeld by remember { mutableStateOf(false) }

    // 本地双源地图选点服务（高德自动转 WGS-84，Google 保留 WGS-84）
    val mapPickerServer = remember {
        LocalMapPickerServer { wgs84, providerName ->
            scope.launch(Dispatchers.Main) {
                state.enableManualGps = true
                state.latText = "%.6f".format(wgs84.latitude)
                state.lngText = "%.6f".format(wgs84.longitude)
                state.inputIsGcj02 = false
                state.mapPickedNotice = "$providerName -> WGS-84 (${state.latText}, ${state.lngText})"
                state.appendLog("[Map] $providerName -> WGS-84 (${state.latText}, ${state.lngText})")
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { mapPickerServer.stop() }
    }

    fun applyDefaultSelection(result: List<MediaFileItem>) {
        state.selectedPaths = result
            .filter { (!state.ignoreLivePhotoPairs || !it.isLivePhotoComponent) && (!state.ignoreMotionPhotos || !it.isMotionPhoto) }
            .map { it.path }
            .toSet()
        state.lastClickedVisibleIndex = -1
        state.customManualOrder = emptyList()
    }

    fun startScanDirectory(targetPath: String) {
        val dir = File(targetPath.trim())
        if (!dir.exists() || !dir.isDirectory) {
            state.appendLog("[!] Directory not found: $targetPath")
            return
        }
        DesktopUiHelpers.rememberDirectory(dir)
        state.looseDroppedFiles = emptyList()
        scope.launch {
            state.isBusy = true
            state.progressRatio = 0f
            state.appendLog("Scanning: ${dir.absolutePath} ...")
            val result = DesktopMediaScanner.scanDirectory(
                directory = dir,
                toolChain = toolChain,
                recursive = state.recursiveScan,
                tzOffsetMinutes = settings.defaultTzOffsetMinutes,
            )
            state.scannedItems = result
            applyDefaultSelection(result)
            val anomalyCount = result.count { it.anomalies.isNotEmpty() }
            val motionCount = result.count { it.isMotionPhoto }
            state.appendLog("Scan OK: ${result.size} files, $anomalyCount anomalies, $motionCount motion photos.")
            state.isBusy = false
        }
    }

    fun startScanLooseFiles(newFiles: List<File>, appendToExisting: Boolean) {
        val combined = if (appendToExisting) {
            (state.looseDroppedFiles + newFiles).distinctBy { it.canonicalPath.lowercase() }
        } else {
            newFiles.distinctBy { it.canonicalPath.lowercase() }
        }
        DesktopUiHelpers.rememberDirectory(combined.firstOrNull())
        state.looseDroppedFiles = combined
        scope.launch {
            state.isBusy = true
            state.progressRatio = 0f
            state.appendLog("Scanning ${combined.size} dropped files ...")
            val result = DesktopMediaScanner.scanFiles(
                files = combined,
                toolChain = toolChain,
                tzOffsetMinutes = settings.defaultTzOffsetMinutes,
            )
            state.scannedItems = result
            applyDefaultSelection(result)
            val anomalyCount = result.count { it.anomalies.isNotEmpty() }
            state.appendLog("Dropped import OK: ${result.size} files, $anomalyCount anomalies.")
            state.isBusy = false
        }
    }

    // 响应 Ctrl+O 快捷键快速选择目录
    var handledOpenToken by remember { mutableStateOf(openShortcutToken) }
    LaunchedEffect(openShortcutToken) {
        if (openShortcutToken != handledOpenToken && !state.isBusy) {
            handledOpenToken = openShortcutToken
            DesktopUiHelpers.pickDirectory(s.pickFolderBtn, state.dirPath)?.let { picked ->
                state.dirPath = picked
                startScanDirectory(picked)
            }
        }
    }

    // 响应「时光机」批量还原事件 -> 自动重新读取已加载目录/文件的最新磁盘元数据！
    var handledRefreshToken by remember { mutableStateOf(externalRefreshToken) }
    LaunchedEffect(externalRefreshToken) {
        if (externalRefreshToken != handledRefreshToken) {
            handledRefreshToken = externalRefreshToken
            if (state.scannedItems.isNotEmpty() && !state.isBusy) {
                state.isBusy = true
                state.scannedItems = if (state.looseDroppedFiles.isNotEmpty()) {
                    DesktopMediaScanner.scanFiles(state.looseDroppedFiles, toolChain, settings.defaultTzOffsetMinutes)
                } else if (state.dirPath.isNotBlank()) {
                    DesktopMediaScanner.scanDirectory(File(state.dirPath), toolChain, state.recursiveScan, settings.defaultTzOffsetMinutes)
                } else {
                    state.scannedItems
                }
                state.isBusy = false
            }
        }
    }

    // 响应来自窗口的原生文件 / 文件夹拖拽投放
    LaunchedEffect(incomingDrop?.id) {
        val event = incomingDrop ?: return@LaunchedEffect
        val dropped = event.files
        if (dropped.size == 1 && dropped.first().isDirectory) {
            val folderPath = dropped.first().absolutePath
            state.dirPath = folderPath
            startScanDirectory(folderPath)
        } else {
            val expanded = mutableListOf<File>()
            for (f in dropped) {
                if (f.isDirectory) {
                    f.listFiles()?.filter { it.isFile }?.let { expanded.addAll(it) }
                } else if (f.isFile) {
                    expanded.add(f)
                }
            }
            if (expanded.isNotEmpty()) {
                state.dirPath = expanded.first().parent ?: ""
                startScanLooseFiles(expanded, appendToExisting = state.looseDroppedFiles.isNotEmpty())
            }
        }
        onDropConsumed()
    }

    val resolvedManualLocation: GeoLocation? = remember(state.enableManualGps, state.latText, state.lngText, state.inputIsGcj02) {
        if (!state.enableManualGps) return@remember null
        val lat = state.latText.trim().toDoubleOrNull() ?: return@remember null
        val lng = state.lngText.trim().toDoubleOrNull() ?: return@remember null
        val raw = GeoLocation(lat, lng)
        if (!raw.isValid()) return@remember null
        if (state.inputIsGcj02) GeoCoordinateUtils.gcj02ToWgs84(lat, lng) else raw
    }

    // 实况照片对 & 已合成动态照片保护过滤
    val livePhotoIgnoredCount = remember(state.scannedItems, state.ignoreLivePhotoPairs) {
        if (state.ignoreLivePhotoPairs) state.scannedItems.count { it.isLivePhotoComponent } else 0
    }
    val motionPhotoIgnoredCount = remember(state.scannedItems, state.ignoreMotionPhotos) {
        if (state.ignoreMotionPhotos) state.scannedItems.count { it.isMotionPhoto } else 0
    }
    val candidatePool = remember(
        state.scannedItems,
        state.ignoreLivePhotoPairs,
        state.ignoreMotionPhotos,
        state.sortMode,
        state.customManualOrder,
    ) {
        val filtered = state.scannedItems.filter { item ->
            (!state.ignoreLivePhotoPairs || !item.isLivePhotoComponent) &&
                (!state.ignoreMotionPhotos || !item.isMotionPhoto)
        }
        if (state.customManualOrder.isNotEmpty()) {
            val rank = state.customManualOrder.withIndex().associate { (i, p) -> p to i }
            filtered.sortedWith(compareBy<MediaFileItem> { rank[it.path] ?: Int.MAX_VALUE }.thenBy { it.fileName.lowercase() })
        } else {
            DesktopMediaScanner.sortItems(filtered, state.sortMode)
        }
    }

    val visibleItems = remember(candidatePool, state.activeFilter, state.searchQuery) {
        val byFilter = when (state.activeFilter) {
            ListFilterUi.ALL -> candidatePool
            ListFilterUi.ANOMALY -> candidatePool.filter { it.anomalies.isNotEmpty() }
            ListFilterUi.VIDEO -> candidatePool.filter { it.kind == MediaKind.VIDEO }
            ListFilterUi.IMAGE -> candidatePool.filter { it.kind == MediaKind.IMAGE }
        }
        val q = state.searchQuery.trim()
        if (q.isEmpty()) {
            byFilter
        } else {
            byFilter.filter { item ->
                item.fileName.contains(q, ignoreCase = true) ||
                    item.anomalies.any { it.labelZh.contains(q, ignoreCase = true) }
            }
        }
    }

    val selectedItemsInOrder = remember(candidatePool, state.selectedPaths) {
        candidatePool.filter { it.path in state.selectedPaths }
    }

    val previewPlans: Map<String, RepairPlanItem> = remember(
        selectedItemsInOrder,
        state.strategy,
        state.customTemplate,
        state.offsetDupSeconds,
        state.onlyFixAnomaly,
        state.inheritAnchorGps,
        state.rangeStartText,
        state.rangeEndText,
        state.stepStartText,
        state.stepSecondsText,
        state.offsetSecondsText,
        state.timeSyncMode,
        state.timeSyncOnlyFillMissing,
        resolvedManualLocation,
        settings.defaultTzOffsetMinutes,
    ) {
        val tz = settings.defaultTzOffsetMinutes
        val rawPlans = when (state.strategy) {
            RepairStrategyUi.FILENAME -> BatchRepairPlanner.planByFilename(
                items = selectedItemsInOrder,
                tzOffsetMinutes = tz,
                offsetDuplicateSeconds = state.offsetDupSeconds,
                onlyFixMissingOrAnomaly = state.onlyFixAnomaly,
                customTemplate = state.customTemplate.ifBlank { null },
            )
            RepairStrategyUi.ANCHOR -> BatchRepairPlanner.planByAnchorInterpolation(
                items = selectedItemsInOrder,
                tzOffsetMinutes = tz,
                inheritAnchorLocation = state.inheritAnchorGps,
            )
            RepairStrategyUi.RANGE -> {
                val st = DesktopUiHelpers.parseUserDateTimeInput(state.rangeStartText)
                val en = DesktopUiHelpers.parseUserDateTimeInput(state.rangeEndText)
                if (st != null && en != null) {
                    BatchRepairPlanner.planByTimeRangeDistribution(selectedItemsInOrder, st, en, tz, resolvedManualLocation)
                } else emptyList()
            }
            RepairStrategyUi.STEP -> {
                val st = DesktopUiHelpers.parseUserDateTimeInput(state.stepStartText)
                val stepSec = state.stepSecondsText.trim().toLongOrNull()
                if (st != null && stepSec != null) {
                    BatchRepairPlanner.planBySequentialStep(selectedItemsInOrder, st, stepSec, tz, resolvedManualLocation)
                } else emptyList()
            }
            RepairStrategyUi.OFFSET -> {
                val delta = state.offsetSecondsText.trim().toLongOrNull()
                if (delta != null) {
                    BatchRepairPlanner.planByTimeOffset(selectedItemsInOrder, delta, tz)
                } else emptyList()
            }
            RepairStrategyUi.TIME_SYNC -> BatchRepairPlanner.planByTimeSyncAlignment(
                items = selectedItemsInOrder,
                mode = state.timeSyncMode,
                tzOffsetMinutes = tz,
                onlyFillMissingCapture = state.timeSyncOnlyFillMissing,
            )
        }
        val merged = if (resolvedManualLocation != null) {
            rawPlans.map { plan ->
                plan.copy(
                    newLocation = resolvedManualLocation,
                    willModify = true,
                    reason = "${plan.reason} + GPS",
                )
            }
        } else rawPlans

        merged.associateBy { it.file.path }
    }

    val actionableCount = remember(previewPlans) {
        previewPlans.values.count { it.willModify && (it.newTime != null || it.newLocation != it.file.location) }
    }

    val showManualReorderButtons = state.strategy == RepairStrategyUi.RANGE || state.strategy == RepairStrategyUi.STEP

    fun moveVisibleItem(itemPath: String, delta: Int) {
        val currentOrder = candidatePool.map { it.path }.toMutableList()
        val idx = currentOrder.indexOf(itemPath)
        val target = idx + delta
        if (idx < 0 || target !in currentOrder.indices) return
        val moved = currentOrder.removeAt(idx)
        currentOrder.add(target, moved)
        state.customManualOrder = currentOrder
    }

    /** 处理普通勾选与按住 Shift 的区间连选（对齐移动端长按滑动框选效率！） */
    fun handleRowSelectionToggle(visibleIdx: Int, item: MediaFileItem, nowChecked: Boolean) {
        if (shiftHeld && state.lastClickedVisibleIndex in visibleItems.indices && visibleIdx in visibleItems.indices) {
            val lo = minOf(state.lastClickedVisibleIndex, visibleIdx)
            val hi = maxOf(state.lastClickedVisibleIndex, visibleIdx)
            val rangePaths = (lo..hi).map { visibleItems[it].path }.toSet()
            state.selectedPaths = if (nowChecked) state.selectedPaths + rangePaths else state.selectedPaths - rangePaths
        } else {
            state.selectedPaths = if (nowChecked) state.selectedPaths + item.path else state.selectedPaths - item.path
        }
        state.lastClickedVisibleIndex = visibleIdx
    }

    fun strategyTitle(st: RepairStrategyUi): String = when (st) {
        RepairStrategyUi.FILENAME -> s.strategyFilename
        RepairStrategyUi.ANCHOR -> s.strategyAnchor
        RepairStrategyUi.RANGE -> s.strategyRange
        RepairStrategyUi.STEP -> s.strategyStep
        RepairStrategyUi.OFFSET -> s.strategyOffset
        RepairStrategyUi.TIME_SYNC -> s.strategyTimeSync
    }

    fun sortLabel(mode: DesktopSortMode, st: AppStrings): String = when (mode) {
        DesktopSortMode.CAPTURE_DESC -> st.sortCaptureDesc
        DesktopSortMode.CAPTURE_ASC -> st.sortCaptureAsc
        DesktopSortMode.MODIFIED_DESC -> st.sortModifiedDesc
        DesktopSortMode.MODIFIED_ASC -> st.sortModifiedAsc
        DesktopSortMode.NAME_ASC -> st.sortNameAsc
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        shiftHeld = ev.keyboardModifiers.isShiftPressed
                    }
                }
            }
            .padding(WorkbenchLayout.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // ---------- 顶部目录 / 拖拽栏（「含子目录」紧靠选择文件夹，远离扫描体检！） ----------
        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = WorkbenchLayout.TOP_CARD_PADDING_DP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.dirPath,
                    onValueChange = { state.dirPath = it },
                    label = { Text(s.folderPathLabel) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    enabled = !state.isBusy,
                    onClick = {
                        DesktopUiHelpers.pickDirectory(s.pickFolderBtn, state.dirPath)?.let { picked ->
                            state.dirPath = picked
                            startScanDirectory(picked)
                        }
                    },
                ) { Text(s.pickFolderBtn) }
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
                    enabled = !state.isBusy && state.dirPath.isNotBlank(),
                    onClick = { startScanDirectory(state.dirPath) },
                ) { Text(s.scanBtn) }
            }

            if (state.looseDroppedFiles.isNotEmpty() || state.scannedItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (state.looseDroppedFiles.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = "${s.looseFilesModeBadge} (${state.looseDroppedFiles.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    CompactActionButton(
                        text = s.clearLooseFilesBtn,
                        onClick = {
                            state.looseDroppedFiles = emptyList()
                            state.scannedItems = emptyList()
                            state.selectedPaths = emptySet()
                            state.customManualOrder = emptyList()
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))

        // ---------- 主体可拖拽双栏：左侧缩略图 Diff 清单/图格 ↔ 右侧策略面板 ----------
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val clampedRatio = splitRatio.coerceIn(0.48f, 0.78f)
            Row(modifier = Modifier.fillMaxSize()) {
                // === 左栏：筛选、排序、搜索与 Diff 对比清单/图格 ===
                SoftCard(modifier = Modifier.weight(clampedRatio).fillMaxHeight(), contentPaddingDp = 14) {
                // 第一行：分类筛选胶囊 + 批量勾选快捷操作（使用 CompactActionButton 消除 TextButton 48dp 隐形高度，与右栏标题严格齐平！）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        val anomalyTotal = candidatePool.count { it.anomalies.isNotEmpty() }
                        listOf(
                            ListFilterUi.ALL to "${s.filterAll} (${candidatePool.size})",
                            ListFilterUi.ANOMALY to "${s.filterAnomaly} ($anomalyTotal)",
                            ListFilterUi.VIDEO to s.filterVideo,
                            ListFilterUi.IMAGE to s.filterImage,
                        ).forEach { (f, label) ->
                            CleanPillButton(
                                text = label,
                                selected = state.activeFilter == f,
                                onClick = { state.activeFilter = f },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CompactActionButton(
                            text = s.selectAllCurrent,
                            horizontalPaddingDp = 8.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = { state.selectedPaths = visibleItems.map { it.path }.toSet() },
                        )
                        CompactActionButton(
                            text = s.selectAnomaliesOnly,
                            horizontalPaddingDp = 8.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = {
                                state.selectedPaths = candidatePool.filter { it.anomalies.isNotEmpty() }.map { it.path }.toSet()
                            },
                        )
                        CompactActionButton(
                            text = s.clearSelection,
                            horizontalPaddingDp = 8.dp,
                            verticalPaddingDp = 5.dp,
                            onClick = { state.selectedPaths = emptySet() },
                        )
                    }
                }

                // 第二行：关键词搜索框 + 5 模式排序下拉 + 清单/图格视图切换
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { state.searchQuery = it },
                        label = { Text(s.searchFileLabel) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    Box(modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET)) {
                        OutlinedButton(onClick = { showSortMenu = true }) {
                            Text("${s.sortLabel}: ${sortLabel(state.sortMode, s)}", maxLines = 1)
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            DesktopSortMode.entries.forEach { mode ->
                                val active = state.customManualOrder.isEmpty() && state.sortMode == mode
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (active) "✓ ${sortLabel(mode, s)}" else sortLabel(mode, s),
                                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        state.sortMode = mode
                                        state.customManualOrder = emptyList()
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CleanPillButton(
                            text = s.viewListLabel,
                            selected = state.viewMode == BatchViewMode.LIST,
                            onClick = { state.viewMode = BatchViewMode.LIST },
                        )
                        CleanPillButton(
                            text = s.viewGridLabel,
                            selected = state.viewMode == BatchViewMode.GRID,
                            onClick = { state.viewMode = BatchViewMode.GRID },
                        )
                    }
                }

                // 第三行：双安全保护开关（实况照片对 + 已合成动态照片 MVIMG，按实际宽度均衡分配 0.95:1.05 权重兼容 Windows 125% 缩放不换行）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SettingSwitchRow(
                        checked = state.ignoreLivePhotoPairs,
                        onCheckedChange = { nowIgnore ->
                            state.ignoreLivePhotoPairs = nowIgnore
                            state.selectedPaths = if (nowIgnore) {
                                state.selectedPaths.filter { p -> state.scannedItems.none { it.path == p && it.isLivePhotoComponent } }.toSet()
                            } else {
                                state.selectedPaths + state.scannedItems.filter { it.isLivePhotoComponent }.map { it.path }
                            }
                        },
                        label = s.ignoreLivePhotoSwitch + if (livePhotoIgnoredCount > 0) " ($livePhotoIgnoredCount)" else "",
                        modifier = Modifier.weight(0.95f),
                    )
                    SettingSwitchRow(
                        checked = state.ignoreMotionPhotos,
                        onCheckedChange = { nowIgnore ->
                            state.ignoreMotionPhotos = nowIgnore
                            state.selectedPaths = if (nowIgnore) {
                                state.selectedPaths.filter { p -> state.scannedItems.none { it.path == p && it.isMotionPhoto } }.toSet()
                            } else {
                                state.selectedPaths + state.scannedItems.filter { it.isMotionPhoto }.map { it.path }
                            }
                        },
                        label = s.ignoreMotionPhotoSwitch + if (motionPhotoIgnoredCount > 0) " ($motionPhotoIgnoredCount)" else "",
                        modifier = Modifier.weight(1.05f),
                    )
                }

                if (visibleItems.isNotEmpty()) {
                    Text(
                        text = s.shiftSelectHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (visibleItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.scannedItems.isEmpty()) s.emptyScanHint else s.emptyFilterHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (state.viewMode == BatchViewMode.LIST) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(visibleItems, key = { _, item -> item.path }) { idx, item ->
                            val isChecked = item.path in state.selectedPaths
                            val plan = previewPlans[item.path]
                            RepairDiffRow(
                                item = item,
                                checked = isChecked,
                                plan = plan,
                                toolChain = toolChain,
                                showReorderButtons = showManualReorderButtons,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < visibleItems.lastIndex,
                                onCheckedChange = { nowChecked -> handleRowSelectionToggle(idx, item, nowChecked) },
                                onPreviewClick = { lightboxItem = item },
                                onOpenInExif = { onOpenInExifEditor(File(item.path)) },
                                onRevealFile = { DesktopUiHelpers.revealInExplorer(File(item.path)) },
                                onMoveUp = { moveVisibleItem(item.path, -1) },
                                onMoveDown = { moveVisibleItem(item.path, 1) },
                            )
                        }
                    }
                } else {
                    // M4.1 缩略图网格视图（直观核图排序，点击角标/卡片勾选，点击预览键看大图！）
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gridItemsIndexed(visibleItems, key = { _, item -> item.path }) { idx, item ->
                            val isChecked = item.path in state.selectedPaths
                            val plan = previewPlans[item.path]
                            RepairGridCard(
                                item = item,
                                checked = isChecked,
                                plan = plan,
                                toolChain = toolChain,
                                onToggleSelect = { handleRowSelectionToggle(idx, item, !isChecked) },
                                onPreviewClick = { lightboxItem = item },
                                onOpenInExif = { onOpenInExifEditor(File(item.path)) },
                            )
                        }
                    }
                }
            }

            // === 可拖拽左右分隔条（悬停切 ↔ 光标，双击复原 67:33） ===
            VerticalPaneSplitter(
                totalWidthPx = totalWidthPx,
                currentRatio = clampedRatio,
                minRatio = 0.48f,
                maxRatio = 0.78f,
                onRatioChange = onSplitRatioChange,
                onDragEnd = onCommitLayoutPrefs,
                onDoubleClickReset = {
                    onSplitRatioChange(AppSettings.DEFAULT_BATCH_SPLIT_RATIO)
                    onCommitLayoutPrefs()
                },
            )

            // === 右栏：修复策略参数与常驻底部执行面板（与 EXIF 编辑 / 去iOS化 统一底部常驻结构！） ===
            SoftCard(
                modifier = Modifier.weight(1f - clampedRatio).fillMaxHeight(),
                contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(s.repairStrategyTitle, style = MaterialTheme.typography.titleMedium)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RepairStrategyUi.entries.forEach { st ->
                                CleanPillButton(
                                    text = strategyTitle(st),
                                    selected = state.strategy == st,
                                    onClick = { state.strategy = st },
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    when (state.strategy) {
                        RepairStrategyUi.FILENAME -> {
                            Text(s.filenameStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = state.customTemplate,
                                onValueChange = { state.customTemplate = it },
                                label = { Text(s.customTemplateLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            SettingSwitchRow(
                                checked = state.offsetDupSeconds,
                                onCheckedChange = { state.offsetDupSeconds = it },
                                label = s.offsetDupSwitch,
                            )
                            SettingSwitchRow(
                                checked = state.onlyFixAnomaly,
                                onCheckedChange = { state.onlyFixAnomaly = it },
                                label = s.onlyFixAnomalySwitch,
                            )
                        }

                        RepairStrategyUi.ANCHOR -> {
                            Text(s.anchorStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SettingSwitchRow(
                                checked = state.inheritAnchorGps,
                                onCheckedChange = { state.inheritAnchorGps = it },
                                label = s.inheritAnchorGpsSwitch,
                            )
                        }

                        RepairStrategyUi.RANGE -> {
                            Text(s.rangeStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = state.rangeStartText,
                                onValueChange = { state.rangeStartText = it },
                                label = { Text(s.startTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = state.rangeEndText,
                                onValueChange = { state.rangeEndText = it },
                                label = { Text(s.endTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        RepairStrategyUi.STEP -> {
                            Text(s.stepStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = state.stepStartText,
                                onValueChange = { state.stepStartText = it },
                                label = { Text(s.startTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = state.stepSecondsText,
                                onValueChange = { state.stepSecondsText = it },
                                label = { Text(s.stepSecondsLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        RepairStrategyUi.OFFSET -> {
                            Text(s.offsetStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CleanPillButton(text = "+8h", selected = state.offsetSecondsText == "28800", onClick = { state.offsetSecondsText = "28800" })
                                CleanPillButton(text = "-8h", selected = state.offsetSecondsText == "-28800", onClick = { state.offsetSecondsText = "-28800" })
                                CleanPillButton(text = "-1d", selected = state.offsetSecondsText == "-86400", onClick = { state.offsetSecondsText = "-86400" })
                            }
                            OutlinedTextField(
                                value = state.offsetSecondsText,
                                onValueChange = { state.offsetSecondsText = it },
                                label = { Text(s.offsetSecondsLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        RepairStrategyUi.TIME_SYNC -> {
                            Text(s.timeSyncStrategyDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CleanPillButton(
                                    text = s.timeSyncCaptureToMtime,
                                    selected = state.timeSyncMode == TimeSyncMode.CAPTURE_TO_MTIME,
                                    onClick = { state.timeSyncMode = TimeSyncMode.CAPTURE_TO_MTIME },
                                )
                                CleanPillButton(
                                    text = s.timeSyncMtimeToCapture,
                                    selected = state.timeSyncMode == TimeSyncMode.MTIME_TO_CAPTURE,
                                    onClick = { state.timeSyncMode = TimeSyncMode.MTIME_TO_CAPTURE },
                                )
                            }
                            if (state.timeSyncMode == TimeSyncMode.MTIME_TO_CAPTURE) {
                                SettingSwitchRow(
                                    checked = state.timeSyncOnlyFillMissing,
                                    onCheckedChange = { state.timeSyncOnlyFillMissing = it },
                                    label = s.timeSyncOnlyFillMissingSwitch,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingSwitchRow(
                        checked = state.fastMp4InPlace,
                        onCheckedChange = { state.fastMp4InPlace = it },
                        label = s.mp4FastInPlaceSwitch,
                    )

                    SettingSwitchRow(
                        checked = state.enableManualGps,
                        onCheckedChange = { state.enableManualGps = it },
                        label = s.batchGpsSwitch,
                    )
                    if (state.enableManualGps) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val url = mapPickerServer.openInBrowser(resolvedManualLocation)
                                state.appendLog("[Map] $url")
                            },
                        ) { Text(s.openMapPickerBtn) }

                        state.mapPickedNotice?.let { notice ->
                            Text(
                                text = "✓ $notice",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.latText,
                                onValueChange = {
                                    state.latText = it
                                    state.mapPickedNotice = null
                                },
                                label = { Text(s.latitudeLabel) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = state.lngText,
                                onValueChange = {
                                    state.lngText = it
                                    state.mapPickedNotice = null
                                },
                                label = { Text(s.longitudeLabel) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.inputIsGcj02, onCheckedChange = { state.inputIsGcj02 = it })
                            Text(s.gcj02Checkbox, style = MaterialTheme.typography.bodySmall)
                        }
                        resolvedManualLocation?.let { wgs ->
                            Text(
                                text = "${s.finalWgs84Prefix}${"%.5f".format(wgs.latitude)}, ${"%.5f".format(wgs.longitude)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (!toolChain.hasExifTool) {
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
                                    text = "${es.missingEngineHintPrefix} ExifTool",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                )
                                CompactActionButton(
                                    text = es.goInstallEngineBtn,
                                    horizontalPaddingDp = 7.dp,
                                    verticalPaddingDp = 3.dp,
                                    onClick = { onOpenEngineSettings(EngineId.EXIFTOOL) },
                                )
                            }
                        }
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        enabled = !state.isBusy && actionableCount > 0,
                        onClick = {
                            val plansToRun = selectedItemsInOrder.mapNotNull { previewPlans[it.path] }
                            scope.launch {
                                state.isBusy = true
                                state.progressRatio = 0f
                                val title = strategyTitle(state.strategy)
                                state.appendLog("=== $title ($actionableCount) ===")
                                val summary = DesktopMetadataWriter.executeRepairPlan(
                                    plans = plansToRun,
                                    operationTitle = title,
                                    directoryPath = if (state.looseDroppedFiles.isNotEmpty()) "[${state.looseDroppedFiles.size}] ${state.dirPath}" else state.dirPath,
                                    toolChain = toolChain,
                                    fastMp4InPlaceOnly = state.fastMp4InPlace,
                                    onProgress = { done, total, line ->
                                        state.progressRatio = if (total > 0) done.toFloat() / total else 1f
                                        state.appendLog(line)
                                    },
                                )
                                summary.undoRecord?.let { rec ->
                                    undoManager.appendRecord(rec)
                                    onUndoHistoryChanged()
                                }
                                val summaryText = "$title: OK ${summary.successCount}, Skip ${summary.skippedCount}, Fail ${summary.failedCount}"
                                state.appendLog("=== $summaryText ===")
                                state.scannedItems = if (state.looseDroppedFiles.isNotEmpty()) {
                                    DesktopMediaScanner.scanFiles(state.looseDroppedFiles, toolChain, settings.defaultTzOffsetMinutes)
                                } else {
                                    DesktopMediaScanner.scanDirectory(File(state.dirPath), toolChain, state.recursiveScan, settings.defaultTzOffsetMinutes)
                                }
                                state.isBusy = false
                            }
                        },
                    ) {
                        Text(if (state.isBusy) s.executeBtnWorking else "${s.executeBtnPrefix} ($actionableCount)")
                    }
                }
            }
        }
        }

        // ---------- 底部可上下拖拽调节高度的日志终端 ----------
        WorkbenchLogTerminal(
            logs = state.logs,
            isBusy = state.isBusy,
            progressRatio = state.progressRatio,
            terminalHeightDp = terminalHeightDp,
            onTerminalHeightChange = onTerminalHeightChange,
            onTerminalHeightCommit = onCommitLayoutPrefs,
        )
    }

    // ---------- 大图灯箱预览弹窗 ----------
    lightboxItem?.let { item ->
        val timeLabel = item.embeddedCaptureTime?.toDisplayString()
            ?: "${s.noEmbeddedTimeLabel} (mtime: ${item.fileModifiedTime?.toDisplayString() ?: "?"})"
        MediaLightboxDialog(
            file = File(item.path),
            kind = item.kind,
            toolChain = toolChain,
            subtitle = timeLabel,
            onOpenInExif = { onOpenInExifEditor(File(item.path)) },
            onDismiss = { lightboxItem = null },
        )
    }
}

@Composable
private fun RepairDiffRow(
    item: MediaFileItem,
    checked: Boolean,
    plan: RepairPlanItem?,
    toolChain: ToolChainStatus,
    showReorderButtons: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onPreviewClick: () -> Unit,
    onOpenInExif: () -> Unit,
    onRevealFile: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val s = LocalStrings.current
    val hasChange = checked && plan != null && plan.willModify && (plan.newTime != null || plan.newLocation != item.location)
    val bgColor = when {
        hasChange -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        item.anomalies.isNotEmpty() -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)

        // 实时异步缩略图（支持图片 / FFmpeg 视频首帧 / ImageMagick HEIC），点击直接放大看大图！
        DesktopMediaThumb(
            file = File(item.path),
            kind = item.kind,
            toolChain = toolChain,
            sizeDp = 46.dp,
            cornerDp = 8.dp,
            isMotionPhoto = item.isMotionPhoto,
            onClick = onPreviewClick,
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "[${if (item.kind == MediaKind.VIDEO) "VIDEO" else "IMG"} ${DesktopUiHelpers.formatFileSize(item.sizeBytes)}]",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.isMotionPhoto) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = s.motionPhotoBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                item.anomalies.forEach { anomaly ->
                    Text(
                        text = anomaly.labelZh,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                    )
                }
            }

            val oldTimeStr = item.embeddedCaptureTime?.toDisplayString()
                ?: "${s.noEmbeddedTimeLabel} (mtime: ${item.fileModifiedTime?.toDisplayString() ?: "?"})"
            val newTimeStr = if (hasChange && plan?.newTime != null) plan.newTime!!.toDisplayString() else "—"
            Text(
                text = "$oldTimeStr  →  $newTimeStr",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasChange) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val gpsChanged = hasChange && plan?.newLocation != null && plan.newLocation != item.location
            val gpsInfo = when {
                gpsChanged -> "GPS: + (${"%.4f".format(plan!!.newLocation!!.latitude)}, ${"%.4f".format(plan.newLocation!!.longitude)})"
                item.location != null -> "GPS: (${"%.4f".format(item.location!!.latitude)}, ${"%.4f".format(item.location!!.longitude)})"
                else -> "GPS: —"
            }
            val reason = if (checked && plan != null) plan.reason else "—"
            Text(
                text = "$gpsInfo  |  $reason",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 右侧快捷操作区（绝对垂直居中 CompactActionButton）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showReorderButtons) {
                CompactActionButton(
                    text = "↑",
                    enabled = canMoveUp,
                    horizontalPaddingDp = 7.dp,
                    verticalPaddingDp = 5.dp,
                    onClick = onMoveUp,
                )
                CompactActionButton(
                    text = "↓",
                    enabled = canMoveDown,
                    horizontalPaddingDp = 7.dp,
                    verticalPaddingDp = 5.dp,
                    onClick = onMoveDown,
                )
            }
            CompactActionButton(
                text = "EXIF",
                horizontalPaddingDp = 9.dp,
                verticalPaddingDp = 5.dp,
                onClick = onOpenInExif,
            )
            CompactActionButton(
                text = s.openInExplorerBtn,
                horizontalPaddingDp = 9.dp,
                verticalPaddingDp = 5.dp,
                onClick = onRevealFile,
            )
        }
    }
}

@Composable
private fun RepairGridCard(
    item: MediaFileItem,
    checked: Boolean,
    plan: RepairPlanItem?,
    toolChain: ToolChainStatus,
    onToggleSelect: () -> Unit,
    onPreviewClick: () -> Unit,
    onOpenInExif: () -> Unit,
) {
    val s = LocalStrings.current
    val hasChange = checked && plan != null && plan.willModify && (plan.newTime != null || plan.newLocation != item.location)
    val borderColor = when {
        hasChange -> MaterialTheme.colorScheme.primary
        checked -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onToggleSelect),
        shape = RoundedCornerShape(12.dp),
        color = if (hasChange) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(if (checked) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1.25f)) {
                DesktopMediaThumb(
                    file = File(item.path),
                    kind = item.kind,
                    toolChain = toolChain,
                    sizeDp = 180.dp,
                    cornerDp = 8.dp,
                    isMotionPhoto = item.isMotionPhoto,
                    onClick = onPreviewClick,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (checked) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.4f))
                        .border(1.dp, Color.White, CircleShape)
                        .clickable(onClick = onToggleSelect),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) Text("✓", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = item.fileName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (hasChange && plan?.newTime != null) {
                    "→ ${plan.newTime!!.toDisplayString()}"
                } else {
                    item.embeddedCaptureTime?.toDisplayString() ?: s.noEmbeddedTimeLabel
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hasChange) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactActionButton(
                    text = s.previewBtn,
                    horizontalPaddingDp = 6.dp,
                    verticalPaddingDp = 4.dp,
                    onClick = onPreviewClick,
                )
                CompactActionButton(
                    text = "EXIF",
                    horizontalPaddingDp = 6.dp,
                    verticalPaddingDp = 4.dp,
                    onClick = onOpenInExif,
                )
            }
        }
    }
}
