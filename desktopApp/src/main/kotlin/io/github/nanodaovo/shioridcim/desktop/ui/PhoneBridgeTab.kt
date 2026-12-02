package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.BridgeConstants
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaItemDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeRemoteRepairRequest
import io.github.nanodaovo.shioridcim.core.domain.BridgeRepairTarget
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.repair.BatchRepairPlanner
import io.github.nanodaovo.shioridcim.core.engine.repair.TimeSyncMode
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopSortMode
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.ExternalTools
import io.github.nanodaovo.shioridcim.desktop.engine.LocalMapPickerServer
import io.github.nanodaovo.shioridcim.desktop.engine.PhoneBridgeClient
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.AppStrings
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * ============================================================================
 * Tab 4：手机联机协同工作台（M4.2：Ktor + USB adb forward / Wi-Fi LAN）
 *
 * 三大核心能力（与去iOS化 / 批量修复 / EXIF 编辑严格统一 1 行顶栏 + 67:33 可拖拽双栏 + 底部终端）：
 * 1. USB `adb forward` 一键免密直连（走手机回环 127.0.0.1，彻底绕开 Windows MTP）；
 *    Wi-Fi 局域网 6 位配对码直连（免插线跨屏浏览与协同）；
 * 2. 电脑大屏分页浏览手机图库与相册 + 复用 6 大批量修复策略实时 Diff 预览 + 一键遥控手机 10ms 原位修改
 *    （自动留存手机端时光机撤销快照 + WebSocket 实时进度回传）；
 * 3. 流式保时间戳直推（64 KB 分块流式上传，零整文件堆内存占用，原子写盘 + 精确锁死 mtime + 即时入库）。
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneBridgeTab(
    state: PhoneBridgeTabState,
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
    onOpenEngineSettings: (EngineId) -> Unit = {},
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()

    var showAlbumMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showTargetAlbumMenu by remember { mutableStateOf(false) }
    var shiftHeld by remember { mutableStateOf(false) }

    // 复用双源地图选点服务，远程给手机照片批量补齐精确 WGS-84 GPS 坐标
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

    val effectiveTzMinutes = state.deviceInfo?.defaultTzOffsetMinutes ?: settings.defaultTzOffsetMinutes

    fun loadPhonePage(resetOffset: Boolean = false, reloadMeta: Boolean = false) {
        val activeClient = state.client ?: return
        if (!state.isConnected) return
        if (resetOffset) state.pageOffset = 0
        scope.launch {
            runCatching {
                if (reloadMeta) {
                    state.deviceInfo = activeClient.fetchDeviceInfo()
                    state.albums = activeClient.fetchAlbums()
                }
                val page = activeClient.fetchMediaPage(
                    bucketId = state.selectedAlbumBucketId,
                    query = state.searchQuery,
                    filter = state.mediaFilter,
                    sort = state.sortMode.name,
                    offset = state.pageOffset,
                    limit = state.pageLimit,
                )
                state.mediaItems = page.items
                state.totalMediaInQuery = page.totalCount
                // 仅保留当前页仍存在的已选项，避免误操作不可见页的旧选择
                val pageIdSet = page.items.map { it.id }.toSet()
                state.selectedMediaIds = state.selectedMediaIds.filter { it in pageIdSet }.toSet()
                state.lastClickedVisibleIndex = -1
            }.onFailure { err ->
                state.appendLog("[!] Load phone media failed: ${err.message}")
            }
        }
    }

    fun disconnectBridge(logReason: String? = null) {
        val prevPort = state.activeForwardedPort
        val prevSerial = state.activeAdbSerial
        state.disconnectClient()
        state.activeAdbSerial = null
        state.activeForwardedPort = null
        state.albums = emptyList()
        state.mediaItems = emptyList()
        state.selectedMediaIds = emptySet()
        state.totalMediaInQuery = 0
        state.pageOffset = 0
        state.isBusy = false
        if (prevPort != null && toolChain.adbPath != null) {
            scope.launch {
                ExternalTools.removeAdbForward(toolChain.adbPath, prevPort, prevSerial)
            }
        }
        state.appendLog(logReason ?: "Disconnected from phone.")
    }

    fun connectBridge() {
        val port = state.portText.trim().toIntOrNull()?.takeIf { it in 1024..65535 }
        if (port == null) {
            state.appendLog("[!] Invalid port: ${state.portText} (must be 1024..65535)")
            return
        }
        if (state.connectionMode == BridgeConnectionMode.USB_ADB && !toolChain.hasAdb) {
            state.appendLog("[!] ADB not detected. Configure ADB in Settings or switch to Wi-Fi LAN mode.")
            return
        }
        val wifiHost = state.wifiHostText.trim()
        val pin = state.pairingCodeText.trim()
        if (state.connectionMode == BridgeConnectionMode.WIFI_LAN) {
            if (wifiHost.isBlank()) {
                state.appendLog("[!] Please enter the phone LAN IP (e.g. 192.168.1.8).")
                return
            }
            if (pin.length < 4) {
                state.appendLog("[!] Please enter the 6-digit pairing PIN shown on the phone.")
                return
            }
        }

        scope.launch {
            state.isConnecting = true
            state.disconnectClient()
            try {
                val targetHost: String
                val targetToken: String
                if (state.connectionMode == BridgeConnectionMode.USB_ADB) {
                    val adb = toolChain.adbPath!!
                    state.appendLog("Detecting USB Android device via ADB...")
                    val devices = ExternalTools.listConnectedAdbDevices(adb)
                    val online = devices.firstOrNull { it.isOnline }
                    if (online == null) {
                        val hint = if (devices.any { it.state == "unauthorized" }) {
                            "USB device unauthorized — please tap \"Allow USB debugging\" on your phone."
                        } else {
                            "No online USB Android device found. Check USB cable & USB debugging."
                        }
                        state.appendLog("[!] $hint")
                        state.isConnecting = false
                        return@launch
                    }
                    state.appendLog("Found USB device: ${online.displayName}, setting up adb forward tcp:$port...")
                    val fwd = ExternalTools.setupAdbForward(adb, localPort = port, remotePort = port, serial = online.serial)
                    if (!fwd.isSuccess) {
                        state.appendLog("[!] adb forward failed: ${fwd.stderr.ifBlank { fwd.stdout }}")
                        state.isConnecting = false
                        return@launch
                    }
                    state.activeAdbSerial = online.serial
                    state.activeForwardedPort = port
                    targetHost = "127.0.0.1"
                    targetToken = ""
                } else {
                    state.activeAdbSerial = null
                    state.activeForwardedPort = null
                    targetHost = wifiHost
                    targetToken = pin
                }

                val newClient = PhoneBridgeClient(host = targetHost, port = port, token = targetToken)
                val info = newClient.fetchDeviceInfo()
                val albums = newClient.fetchAlbums()
                val firstPage = newClient.fetchMediaPage(
                    bucketId = null,
                    query = state.searchQuery,
                    filter = state.mediaFilter,
                    sort = state.sortMode.name,
                    offset = 0,
                    limit = state.pageLimit,
                )

                state.client = newClient
                state.isConnected = true
                state.deviceInfo = info
                state.albums = albums
                state.selectedAlbumBucketId = null
                state.pageOffset = 0
                state.mediaItems = firstPage.items
                state.totalMediaInQuery = firstPage.totalCount
                state.selectedMediaIds = emptySet()

                val modeTag = if (state.connectionMode == BridgeConnectionMode.USB_ADB) "USB adb forward" else "Wi-Fi $targetHost"
                state.appendLog(
                    "Connected [$modeTag]: ${info.deviceName} (Android ${info.androidRelease}, ${info.totalMediaCount} items, ${info.albumCount} albums)"
                )

                state.wsJob = newClient.launchEventStream(
                    scope = scope,
                    onEvent = { ev ->
                        scope.launch(Dispatchers.Main) {
                            when (ev.type) {
                                BridgeConstants.WS_EVENT_HELLO -> {
                                    state.appendLog("[WS] ${ev.message}")
                                }
                                BridgeConstants.WS_EVENT_JOB_PROGRESS -> {
                                    state.isBusy = true
                                    state.progressRatio = if (ev.total > 0) ev.done.toFloat() / ev.total else 0f
                                    if (ev.message.isNotBlank()) state.appendLog("[Phone] ${ev.message}")
                                }
                                BridgeConstants.WS_EVENT_JOB_COMPLETED -> {
                                    state.isBusy = false
                                    state.progressRatio = 1f
                                    state.appendLog("=== [Phone Done] ${ev.message} ===")
                                    loadPhonePage(resetOffset = false, reloadMeta = true)
                                }
                                BridgeConstants.WS_EVENT_PUSH_RECEIVED -> {
                                    if (ev.message.isNotBlank()) state.appendLog("[Phone] ${ev.message}")
                                }
                            }
                        }
                    },
                    onClosed = { reason ->
                        scope.launch(Dispatchers.Main) {
                            if (state.isConnected && state.client === newClient) {
                                state.appendLog("[WS] $reason")
                            }
                        }
                    },
                )
            } catch (e: Exception) {
                state.disconnectClient()
                state.appendLog("[!] Connect failed: ${e.message}. Make sure PC Link service is running in Android Settings.")
            } finally {
                state.isConnecting = false
            }
        }
    }

    fun appendPushFiles(newFiles: List<File>) {
        if (newFiles.isEmpty()) return
        val combined = (state.pushFiles + newFiles)
            .filter { it.isFile }
            .distinctBy { f -> runCatching { f.canonicalPath.lowercase() }.getOrElse { f.absolutePath.lowercase() } }
        state.pushFiles = combined
        state.panelMode = BridgePanelMode.DIRECT_PUSH
        state.appendLog("Queued ${newFiles.size} file(s) for direct push (total=${combined.size}).")
    }

    // 响应筛选、排序、相册、页码与搜索关键词变化（搜索 240ms 防抖）
    var filterInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(
        state.isConnected,
        state.selectedAlbumBucketId,
        state.mediaFilter,
        state.sortMode,
        state.pageOffset,
        state.searchQuery,
    ) {
        if (!state.isConnected) {
            filterInitialized = false
            return@LaunchedEffect
        }
        if (!filterInitialized) {
            filterInitialized = true
            return@LaunchedEffect
        }
        if (state.searchQuery.isNotEmpty()) {
            delay(240)
        }
        loadPhonePage(resetOffset = false, reloadMeta = false)
    }

    // 响应 Ctrl+O：添加待直推本地文件
    var handledOpenToken by remember { mutableStateOf(openShortcutToken) }
    LaunchedEffect(openShortcutToken) {
        if (openShortcutToken != handledOpenToken && !state.isBusy) {
            handledOpenToken = openShortcutToken
            val picked = DesktopUiHelpers.pickMultipleMediaFiles(s.bridgePickPushFilesBtn)
            if (picked.isNotEmpty()) appendPushFiles(picked)
        }
    }

    // 响应拖拽文件/文件夹进窗口 -> 自动加入「保时间戳直推」队列！
    LaunchedEffect(incomingDrop?.id) {
        val event = incomingDrop ?: return@LaunchedEffect
        val expanded = mutableListOf<File>()
        for (f in event.files) {
            if (f.isDirectory) {
                f.walkTopDown().filter { it.isFile }.forEach { expanded.add(it) }
            } else if (f.isFile) {
                expanded.add(f)
            }
        }
        if (expanded.isNotEmpty()) {
            appendPushFiles(expanded)
        }
        onDropConsumed()
    }

    // 解析批量 GPS 坐标
    val resolvedManualLocation: GeoLocation? = remember(state.enableManualGps, state.latText, state.lngText, state.inputIsGcj02) {
        if (!state.enableManualGps) return@remember null
        val lat = state.latText.trim().toDoubleOrNull() ?: return@remember null
        val lng = state.lngText.trim().toDoubleOrNull() ?: return@remember null
        val raw = GeoLocation(lat, lng)
        if (!raw.isValid()) return@remember null
        if (state.inputIsGcj02) GeoCoordinateUtils.gcj02ToWgs84(lat, lng) else raw
    }

    // 把当前页手机媒体映射为 :shared 通用的 MediaFileItem，直接复用全部 6 大批量修复策略实时算出 Diff！
    val mediaItemModels: List<Pair<BridgeMediaItemDto, MediaFileItem>> = remember(state.mediaItems, effectiveTzMinutes) {
        state.mediaItems.map { dto -> dto to dto.toMediaFileItem(effectiveTzMinutes) }
    }
    val selectedModelsInOrder = remember(mediaItemModels, state.selectedMediaIds) {
        mediaItemModels.filter { (dto, _) -> dto.id in state.selectedMediaIds }
    }

    val previewPlansById: Map<Long, RepairPlanItem> = remember(
        selectedModelsInOrder,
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
        effectiveTzMinutes,
    ) {
        if (selectedModelsInOrder.isEmpty()) return@remember emptyMap()
        val domainItems = selectedModelsInOrder.map { it.second }
        val pathToId = selectedModelsInOrder.associate { (dto, model) -> model.path to dto.id }
        val rawPlans = when (state.strategy) {
            RepairStrategyUi.FILENAME -> BatchRepairPlanner.planByFilename(
                items = domainItems,
                tzOffsetMinutes = effectiveTzMinutes,
                offsetDuplicateSeconds = state.offsetDupSeconds,
                onlyFixMissingOrAnomaly = state.onlyFixAnomaly,
                customTemplate = state.customTemplate.ifBlank { null },
            )
            RepairStrategyUi.ANCHOR -> BatchRepairPlanner.planByAnchorInterpolation(
                items = domainItems,
                tzOffsetMinutes = effectiveTzMinutes,
                inheritAnchorLocation = state.inheritAnchorGps,
            )
            RepairStrategyUi.RANGE -> {
                val st = DesktopUiHelpers.parseUserDateTimeInput(state.rangeStartText)
                val en = DesktopUiHelpers.parseUserDateTimeInput(state.rangeEndText)
                if (st != null && en != null) {
                    BatchRepairPlanner.planByTimeRangeDistribution(domainItems, st, en, effectiveTzMinutes, resolvedManualLocation)
                } else emptyList()
            }
            RepairStrategyUi.STEP -> {
                val st = DesktopUiHelpers.parseUserDateTimeInput(state.stepStartText)
                val stepSec = state.stepSecondsText.trim().toLongOrNull()
                if (st != null && stepSec != null) {
                    BatchRepairPlanner.planBySequentialStep(domainItems, st, stepSec, effectiveTzMinutes, resolvedManualLocation)
                } else emptyList()
            }
            RepairStrategyUi.OFFSET -> {
                val delta = state.offsetSecondsText.trim().toLongOrNull()
                if (delta != null) {
                    BatchRepairPlanner.planByTimeOffset(domainItems, delta, effectiveTzMinutes)
                } else emptyList()
            }
            RepairStrategyUi.TIME_SYNC -> BatchRepairPlanner.planByTimeSyncAlignment(
                items = domainItems,
                mode = state.timeSyncMode,
                tzOffsetMinutes = effectiveTzMinutes,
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

        merged.mapNotNull { plan ->
            val id = pathToId[plan.file.path] ?: return@mapNotNull null
            id to plan
        }.toMap()
    }

    val actionableTargets: List<BridgeRepairTarget> = remember(selectedModelsInOrder, previewPlansById) {
        selectedModelsInOrder.mapNotNull { (dto, _) ->
            val plan = previewPlansById[dto.id] ?: return@mapNotNull null
            if (!plan.willModify || (plan.newTime == null && plan.newLocation == null)) return@mapNotNull null
            BridgeRepairTarget(
                mediaId = dto.id,
                filePath = dto.filePath,
                isVideo = dto.isVideo,
                newTime = plan.newTime,
                newLocation = plan.newLocation,
            )
        }
    }

    fun handleRowSelectionToggle(visibleIdx: Int, dto: BridgeMediaItemDto, nowChecked: Boolean) {
        if (shiftHeld && state.lastClickedVisibleIndex in state.mediaItems.indices && visibleIdx in state.mediaItems.indices) {
            val lo = minOf(state.lastClickedVisibleIndex, visibleIdx)
            val hi = maxOf(state.lastClickedVisibleIndex, visibleIdx)
            val rangeIds = (lo..hi).map { state.mediaItems[it].id }.toSet()
            state.selectedMediaIds = if (nowChecked) state.selectedMediaIds + rangeIds else state.selectedMediaIds - rangeIds
        } else {
            state.selectedMediaIds = if (nowChecked) state.selectedMediaIds + dto.id else state.selectedMediaIds - dto.id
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

    val currentAlbumLabel = remember(state.selectedAlbumBucketId, state.albums, state.deviceInfo, s) {
        val bid = state.selectedAlbumBucketId
        if (bid == null) {
            val total = state.deviceInfo?.totalMediaCount ?: state.totalMediaInQuery
            "${s.bridgeAlbumAll} ($total)"
        } else {
            val hit = state.albums.firstOrNull { it.bucketId == bid }
            if (hit != null) "${hit.displayName} (${hit.itemCount})" else s.bridgeAlbumAll
        }
    }

    val currentPageNum = (state.pageOffset / state.pageLimit) + 1
    val totalPageNum = ((state.totalMediaInQuery + state.pageLimit - 1) / state.pageLimit).coerceAtLeast(1)
    val gridState = rememberLazyGridState()
    var pageJumpText by remember { mutableStateOf(currentPageNum.toString()) }

    LaunchedEffect(currentPageNum, totalPageNum) {
        pageJumpText = currentPageNum.toString()
    }
    LaunchedEffect(state.pageOffset, state.selectedAlbumBucketId) {
        gridState.scrollToItem(0)
    }

    fun submitPageJump() {
        val parsed = pageJumpText.trim().toIntOrNull()
        if (parsed == null) {
            pageJumpText = currentPageNum.toString()
            return
        }
        val clamped = parsed.coerceIn(1, totalPageNum)
        pageJumpText = clamped.toString()
        val nextOffset = (clamped - 1) * state.pageLimit
        if (nextOffset != state.pageOffset) {
            state.pageOffset = nextOffset
        }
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
        // ==================== 1. 顶部精简单行连接栏（与其余三大工作台等高齐平） ====================
        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = WorkbenchLayout.TOP_CARD_PADDING_DP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CleanPillButton(
                        text = s.bridgeModeUsb,
                        selected = state.connectionMode == BridgeConnectionMode.USB_ADB,
                        onClick = { if (!state.isConnected) state.connectionMode = BridgeConnectionMode.USB_ADB },
                    )
                    CleanPillButton(
                        text = s.bridgeModeWifi,
                        selected = state.connectionMode == BridgeConnectionMode.WIFI_LAN,
                        onClick = { if (!state.isConnected) state.connectionMode = BridgeConnectionMode.WIFI_LAN },
                    )
                }

                OutlinedTextField(
                    value = state.portText,
                    onValueChange = { next ->
                        if (!state.isConnected) state.portText = next.filter { it.isDigit() }.take(5)
                    },
                    label = { Text(s.bridgePortLabel, maxLines = 1) },
                    modifier = Modifier.width(88.dp),
                    enabled = !state.isConnected,
                    singleLine = true,
                )

                if (state.connectionMode == BridgeConnectionMode.WIFI_LAN) {
                    OutlinedTextField(
                        value = state.wifiHostText,
                        onValueChange = { state.wifiHostText = it },
                        label = { Text(s.bridgeWifiHostLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1.3f),
                        enabled = !state.isConnected,
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = state.pairingCodeText,
                        onValueChange = { next -> state.pairingCodeText = next.filter { it.isDigit() }.take(8) },
                        label = { Text(s.bridgePinLabel, maxLines = 1) },
                        modifier = Modifier.weight(0.7f),
                        enabled = !state.isConnected,
                        singleLine = true,
                    )
                } else {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.isConnected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (state.isConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            state.isConnected -> Color(0xFF2E9E5B)
                                            toolChain.hasAdb -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.error
                                        }
                                    ),
                            )
                            val info = state.deviceInfo
                            val statusText = when {
                                state.isConnected && info != null ->
                                    "${info.deviceName} · Android ${info.androidRelease} · ${info.totalMediaCount} items · 127.0.0.1:${info.serverPort}"
                                toolChain.hasAdb ->
                                    "ADB ${s.toolReady} · adb forward 127.0.0.1:${state.portText.ifBlank { "18765" }}"
                                else ->
                                    "ADB ${s.toolMissing}"
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.isConnected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!state.isConnected && !toolChain.hasAdb) {
                                val es = remember(settings.language) { engineStringsFor(settings.language) }
                                Spacer(Modifier.weight(1f))
                                CompactActionButton(
                                    text = es.goInstallEngineBtn,
                                    horizontalPaddingDp = 8.dp,
                                    verticalPaddingDp = 3.dp,
                                    onClick = { onOpenEngineSettings(EngineId.ADB) },
                                )
                            }
                        }
                    }
                }

                if (state.isConnected) {
                    OutlinedButton(
                        modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        enabled = !state.isBusy,
                        onClick = { disconnectBridge() },
                    ) { Text(s.bridgeDisconnectBtn) }
                } else {
                    Button(
                        modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        enabled = !state.isConnecting && (state.connectionMode == BridgeConnectionMode.WIFI_LAN || toolChain.hasAdb),
                        onClick = { connectBridge() },
                    ) {
                        Text(
                            when {
                                state.isConnecting -> s.bridgeConnectingBtn
                                state.connectionMode == BridgeConnectionMode.USB_ADB -> s.bridgeConnectUsbBtn
                                else -> s.bridgeConnectWifiBtn
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))

        // ==================== 2. 主体可拖拽 67:33 双栏：左手机图库分页清单 ↔ 右远程修复/直推面板 ====================
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val clampedRatio = splitRatio.coerceIn(0.48f, 0.78f)
            Row(modifier = Modifier.fillMaxSize()) {
                // === 左栏：手机相册分页浏览 + 远程 Diff 预览清单 ===
                SoftCard(
                    modifier = Modifier.weight(clampedRatio).fillMaxHeight(),
                    contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
                ) {
                    // 第一行：相册下拉切换 + 刷新 / 全选 / 清空（全部采用 CompactActionButton，与右栏标题严丝合缝对齐！）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .pointerHoverIcon(if (state.isConnected) PointerIcon.Hand else PointerIcon.Default)
                                    .clickable(enabled = state.isConnected) { showAlbumMenu = true },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (state.isConnected) 0.55f else 0.25f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = "$currentAlbumLabel  ▾",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (state.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            DropdownMenu(expanded = showAlbumMenu, onDismissRequest = { showAlbumMenu = false }) {
                                val allActive = state.selectedAlbumBucketId == null
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = (if (allActive) "✓ " else "") + "${s.bridgeAlbumAll} (${state.deviceInfo?.totalMediaCount ?: 0})",
                                            fontWeight = if (allActive) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (allActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        state.selectedAlbumBucketId = null
                                        state.pageOffset = 0
                                        showAlbumMenu = false
                                    },
                                )
                                state.albums.forEach { album ->
                                    val active = state.selectedAlbumBucketId == album.bucketId
                                    val prefix = buildString {
                                        if (active) append("✓ ")
                                        if (album.isPinned) append("📌 ")
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "$prefix${album.displayName} (${album.itemCount})",
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            state.selectedAlbumBucketId = album.bucketId
                                            state.pageOffset = 0
                                            showAlbumMenu = false
                                        },
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            CompactActionButton(
                                text = s.refreshBtn,
                                enabled = state.isConnected && !state.isBusy,
                                horizontalPaddingDp = 8.dp,
                                verticalPaddingDp = 5.dp,
                                onClick = { loadPhonePage(resetOffset = false, reloadMeta = true) },
                            )
                            CompactActionButton(
                                text = s.selectAllCurrent,
                                enabled = state.mediaItems.isNotEmpty(),
                                horizontalPaddingDp = 8.dp,
                                verticalPaddingDp = 5.dp,
                                onClick = { state.selectedMediaIds = state.mediaItems.map { it.id }.toSet() },
                            )
                            CompactActionButton(
                                text = s.clearSelection,
                                enabled = state.selectedMediaIds.isNotEmpty(),
                                horizontalPaddingDp = 8.dp,
                                verticalPaddingDp = 5.dp,
                                onClick = { state.selectedMediaIds = emptySet() },
                            )
                        }
                    }

                    // 第二行：关键词搜索 + 媒体类型筛选 + 排序下拉
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = {
                                state.searchQuery = it
                                state.pageOffset = 0
                            },
                            label = { Text(s.searchFileLabel) },
                            modifier = Modifier.weight(1f),
                            enabled = state.isConnected,
                            singleLine = true,
                        )
                        Row(
                            modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(
                                "ALL" to s.filterAll,
                                "VIDEO" to s.filterVideo,
                                "IMAGE" to s.filterImage,
                            ).forEach { (code, label) ->
                                CleanPillButton(
                                    text = label,
                                    selected = state.mediaFilter == code,
                                    onClick = {
                                        if (state.isConnected) {
                                            state.mediaFilter = code
                                            state.pageOffset = 0
                                        }
                                    },
                                )
                            }
                        }
                        Box(modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET)) {
                            OutlinedButton(enabled = state.isConnected, onClick = { showSortMenu = true }) {
                                Text("${s.sortLabel}: ${sortLabel(state.sortMode, s)}", maxLines = 1)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                DesktopSortMode.entries.forEach { mode ->
                                    val active = state.sortMode == mode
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
                                            state.pageOffset = 0
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 第三行：分页控制（支持输入数字回车/点击跳转）与已选统计
                    if (state.isConnected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${state.selectedMediaIds.size} / ${state.mediaItems.size} (Total ${state.totalMediaInQuery})  ·  Shift+Click",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CompactActionButton(
                                    text = s.bridgePrevPageBtn,
                                    outlined = true,
                                    enabled = state.pageOffset > 0 && !state.isBusy,
                                    horizontalPaddingDp = 8.dp,
                                    verticalPaddingDp = 4.dp,
                                    onClick = { state.pageOffset = (state.pageOffset - state.pageLimit).coerceAtLeast(0) },
                                )
                                Surface(
                                    modifier = Modifier.width(44.dp).height(26.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BasicTextField(
                                            value = pageJumpText,
                                            onValueChange = { raw ->
                                                pageJumpText = raw.filter { it.isDigit() }.take(5)
                                            },
                                            enabled = !state.isBusy && totalPageNum > 1,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Go,
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onGo = { submitPageJump() },
                                                onDone = { submitPageJump() },
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onPreviewKeyEvent { ev ->
                                                    if (ev.type == KeyEventType.KeyDown &&
                                                        (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                                    ) {
                                                        submitPageJump()
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                },
                                        )
                                    }
                                }
                                Text(
                                    text = "/ $totalPageNum",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                CompactActionButton(
                                    text = s.bridgeJumpPageBtn,
                                    outlined = true,
                                    enabled = !state.isBusy && totalPageNum > 1,
                                    horizontalPaddingDp = 7.dp,
                                    verticalPaddingDp = 4.dp,
                                    onClick = { submitPageJump() },
                                )
                                CompactActionButton(
                                    text = s.bridgeNextPageBtn,
                                    outlined = true,
                                    enabled = state.pageOffset + state.pageLimit < state.totalMediaInQuery && !state.isBusy,
                                    horizontalPaddingDp = 8.dp,
                                    verticalPaddingDp = 4.dp,
                                    onClick = { state.pageOffset += state.pageLimit },
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 媒体清单内容区（M4.2.1：双列 40 张/页 + 右侧可上下拖拽快速滚动滑块）
                    if (!state.isConnected) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = s.bridgeNotConnectedHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else if (state.mediaItems.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = s.emptyFilterHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        val activeClient = state.client
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                state = gridState,
                                modifier = Modifier.fillMaxSize().padding(end = 13.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(mediaItemModels, key = { _, (dto, _) -> dto.id }) { idx, (dto, model) ->
                                    val isChecked = dto.id in state.selectedMediaIds
                                    val plan = if (state.panelMode == BridgePanelMode.REMOTE_REPAIR) previewPlansById[dto.id] else null
                                    BridgeMediaRow(
                                        dto = dto,
                                        model = model,
                                        client = activeClient,
                                        checked = isChecked,
                                        plan = plan,
                                        onCheckedChange = { nowChecked -> handleRowSelectionToggle(idx, dto, nowChecked) },
                                    )
                                }
                            }
                            VerticalScrollbar(
                                adapter = rememberScrollbarAdapter(gridState),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp),
                                style = defaultScrollbarStyle().copy(
                                    thickness = 8.dp,
                                    unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                                    hoverColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                                    shape = RoundedCornerShape(4.dp),
                                ),
                            )
                        }
                    }
                }

                // === 可拖拽左右分隔条（双击恢复 67:33） ===
                VerticalPaneSplitter(
                    totalWidthPx = totalWidthPx,
                    currentRatio = clampedRatio,
                    minRatio = 0.48f,
                    maxRatio = 0.78f,
                    onRatioChange = onSplitRatioChange,
                    onDragEnd = onCommitLayoutPrefs,
                    onDoubleClickReset = {
                        onSplitRatioChange(AppSettings.DEFAULT_BRIDGE_SPLIT_RATIO)
                        onCommitLayoutPrefs()
                    },
                )

                // === 右栏：远程原地修时间 / 保时间戳流式直推双模式面板（常驻底栏执行键） ===
                SoftCard(
                    modifier = Modifier.weight(1f - clampedRatio).fillMaxHeight(),
                    contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(s.bridgePanelTitle, style = MaterialTheme.typography.titleMedium)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CleanPillButton(
                                text = s.bridgeTabRemoteRepair,
                                selected = state.panelMode == BridgePanelMode.REMOTE_REPAIR,
                                onClick = { state.panelMode = BridgePanelMode.REMOTE_REPAIR },
                            )
                            CleanPillButton(
                                text = s.bridgeTabDirectPush,
                                selected = state.panelMode == BridgePanelMode.DIRECT_PUSH,
                                onClick = { state.panelMode = BridgePanelMode.DIRECT_PUSH },
                            )
                        }

                        if (state.isConnected && state.deviceInfo?.hasAllFilesAccess == false) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            ) {
                                Text(
                                    text = s.bridgeNoPermissionWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (state.panelMode == BridgePanelMode.REMOTE_REPAIR) {
                                // 6 大批量修复策略胶囊（3+3 两行，严格对齐批量修复页！）
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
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
                            } else {
                                // === 保时间戳流式直推面板 ===
                                OutlinedTextField(
                                    value = state.pushTargetDir,
                                    onValueChange = { state.pushTargetDir = it },
                                    label = { Text(s.iosPhoneTargetDirLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                )

                                if (state.albums.isNotEmpty()) {
                                    Box {
                                        OutlinedButton(
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { showTargetAlbumMenu = true },
                                        ) {
                                            Text("${s.bridgeAlbumAll} / 相册快速填入 ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        DropdownMenu(
                                            expanded = showTargetAlbumMenu,
                                            onDismissRequest = { showTargetAlbumMenu = false },
                                        ) {
                                            state.albums.take(25).forEach { album ->
                                                val rel = album.relativePath.trim('/')
                                                val fullDir = if (rel.isNotEmpty()) "/sdcard/$rel" else "/sdcard/DCIM/${album.realName}"
                                                DropdownMenuItem(
                                                    text = { Text("${album.displayName}  ($fullDir)") },
                                                    onClick = {
                                                        state.pushTargetDir = fullDir
                                                        showTargetAlbumMenu = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !state.isBusy,
                                        onClick = {
                                            val picked = DesktopUiHelpers.pickMultipleMediaFiles(s.bridgePickPushFilesBtn)
                                            if (picked.isNotEmpty()) appendPushFiles(picked)
                                        },
                                    ) { Text(s.bridgePickPushFilesBtn, maxLines = 1, overflow = TextOverflow.Ellipsis) }

                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !state.isBusy,
                                        onClick = {
                                            DesktopUiHelpers.pickDirectory(s.bridgePickPushFolderBtn)?.let { dirPath ->
                                                val files = File(dirPath).listFiles()?.filter { it.isFile }.orEmpty()
                                                if (files.isNotEmpty()) appendPushFiles(files)
                                            }
                                        },
                                    ) { Text(s.bridgePickPushFolderBtn, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    val totalBytes = remember(state.pushFiles) { state.pushFiles.sumOf { it.length() } }
                                    Text(
                                        text = "${s.bridgePushQueueTitle} (${state.pushFiles.size}) · ${DesktopUiHelpers.formatFileSize(totalBytes)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (state.pushFiles.isNotEmpty()) {
                                        CompactActionButton(
                                            text = s.clearSelection,
                                            onClick = { state.pushFiles = emptyList() },
                                        )
                                    }
                                }

                                if (state.pushFiles.isEmpty()) {
                                    Text(
                                        text = s.bridgePushEmptyHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    val shownFiles = state.pushFiles.take(80)
                                    shownFiles.forEach { file ->
                                        val mtimeParts = remember(file.absolutePath, file.lastModified(), effectiveTzMinutes) {
                                            LocalDateTimeParts.fromUtcEpochSeconds(file.lastModified() / 1_000L, effectiveTzMinutes)
                                        }
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                                    Text(
                                                        text = file.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${DesktopUiHelpers.formatFileSize(file.length())} · mtime ${mtimeParts.toDisplayString()}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                                CompactActionButton(
                                                    text = "×",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    horizontalPaddingDp = 6.dp,
                                                    verticalPaddingDp = 2.dp,
                                                    onClick = { state.pushFiles = state.pushFiles.filter { it !== file } },
                                                )
                                            }
                                        }
                                    }
                                    if (state.pushFiles.size > shownFiles.size) {
                                        Text(
                                            text = "... +${state.pushFiles.size - shownFiles.size} files",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // === 常驻底部主执行按钮 ===
                        val canWritePhone = state.isConnected && (state.deviceInfo?.hasAllFilesAccess != false)
                        if (state.panelMode == BridgePanelMode.REMOTE_REPAIR) {
                            Button(
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                enabled = canWritePhone && !state.isBusy && actionableTargets.isNotEmpty(),
                                onClick = {
                                    val activeClient = state.client ?: return@Button
                                    val req = BridgeRemoteRepairRequest(
                                        operationTitle = "[PC] ${strategyTitle(state.strategy)}",
                                        tzOffsetMinutes = effectiveTzMinutes,
                                        fastMp4InPlaceOnly = true,
                                        targets = actionableTargets,
                                    )
                                    scope.launch {
                                        state.isBusy = true
                                        state.progressRatio = 0f
                                        state.appendLog("=== Dispatch remote repair: ${req.operationTitle} (${req.targets.size}) ===")
                                        runCatching {
                                            val accepted = activeClient.submitRemoteRepair(req)
                                            state.appendLog("Phone accepted job ${accepted.jobId} (${accepted.acceptedCount} targets)...")
                                            // 兜底轮询同步：即使 WebSocket 偶发闪断也能拿到准确进度和完结状态
                                            var safetyTicks = 0
                                            while (state.isBusy && state.isConnected && safetyTicks < 600) {
                                                delay(700)
                                                safetyTicks++
                                                val status = runCatching { activeClient.fetchJobStatus() }.getOrNull() ?: continue
                                                if (status.jobId == accepted.jobId) {
                                                    if (status.total > 0) {
                                                        state.progressRatio = status.done.toFloat() / status.total
                                                    }
                                                    if (!status.isRunning) {
                                                        if (state.isBusy) {
                                                            state.isBusy = false
                                                            state.progressRatio = 1f
                                                            state.appendLog("=== [Phone Done] ${status.summaryText ?: "OK ${status.successCount}"} ===")
                                                            loadPhonePage(resetOffset = false, reloadMeta = true)
                                                        }
                                                        break
                                                    }
                                                }
                                            }
                                        }.onFailure { err ->
                                            state.isBusy = false
                                            state.appendLog("[!] Remote repair failed: ${err.message}")
                                        }
                                    }
                                },
                            ) {
                                Text(if (state.isBusy) s.executeBtnWorking else "${s.bridgeExecuteRemoteBtn} (${actionableTargets.size})")
                            }
                        } else {
                            Button(
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                enabled = canWritePhone && !state.isBusy && state.pushFiles.isNotEmpty(),
                                onClick = {
                                    val activeClient = state.client ?: return@Button
                                    val queue = state.pushFiles.filter { it.exists() && it.isFile }
                                    val targetDir = state.pushTargetDir.trim().ifBlank { "/sdcard/DCIM/Shiori_DCIM_Output" }
                                    if (queue.isEmpty()) return@Button
                                    scope.launch {
                                        state.isBusy = true
                                        state.progressRatio = 0f
                                        state.appendLog("=== Streaming push (${queue.size}) -> $targetDir ===")
                                        var okCount = 0
                                        var failCount = 0
                                        queue.forEachIndexed { idx, file ->
                                            runCatching {
                                                val res = activeClient.pushFileStreaming(
                                                    localFile = file,
                                                    targetRemoteDir = targetDir,
                                                    tzOffsetMinutes = effectiveTzMinutes,
                                                    onBytesSent = { sent, total ->
                                                        val fileFrac = if (total > 0L) sent.toFloat() / total else 1f
                                                        state.progressRatio = (idx + fileFrac) / queue.size.toFloat()
                                                    },
                                                )
                                                if (res.success) {
                                                    okCount++
                                                    val mtimeStr = LocalDateTimeParts
                                                        .fromUtcEpochSeconds(res.appliedMtimeMs / 1_000L, effectiveTzMinutes)
                                                        .toDisplayString()
                                                    state.appendLog("[✓ Pushed] ${res.savedPath} (mtime=$mtimeStr)")
                                                } else {
                                                    failCount++
                                                    state.appendLog("[!] Push rejected: ${file.name} -> ${res.message}")
                                                }
                                            }.onFailure { err ->
                                                failCount++
                                                state.appendLog("[!] Push error (${file.name}): ${err.message}")
                                            }
                                        }
                                        state.progressRatio = 1f
                                        state.isBusy = false
                                        state.appendLog("=== Streaming push finished: OK $okCount, Fail $failCount -> $targetDir ===")
                                        if (okCount > 0) {
                                            loadPhonePage(resetOffset = false, reloadMeta = true)
                                        }
                                    }
                                },
                            ) {
                                Text(if (state.isBusy) s.executeBtnWorking else "${s.bridgePushExecuteBtn} (${state.pushFiles.size})")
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
}

@Composable
private fun BridgeMediaRow(
    dto: BridgeMediaItemDto,
    model: MediaFileItem,
    client: PhoneBridgeClient?,
    checked: Boolean,
    plan: RepairPlanItem?,
    onCheckedChange: (Boolean) -> Unit,
) {
    val s = LocalStrings.current
    val hasChange = checked && plan != null && plan.willModify && (plan.newTime != null || plan.newLocation != null)
    val bgColor = when {
        hasChange -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        model.anomalies.isNotEmpty() -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // 紧凑勾选方框（节省双列卡片横向空间，整卡点击同样可勾选）
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(4.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        PhoneBridgeThumb(
            client = client,
            dto = dto,
            sizeDp = 44.dp,
            cornerDp = 8.dp,
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = dto.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (dto.isMotionPhoto) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                if (dto.isFavorite) {
                    Text(
                        text = "★",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Text(
                text = "[${if (dto.isVideo) "VID" else "IMG"} ${DesktopUiHelpers.formatFileSize(dto.sizeBytes)}] · ${dto.bucketDisplayName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val captureText = model.embeddedCaptureTime?.toDisplayString()
            val mtimeText = model.fileModifiedTime?.toDisplayString() ?: "-"
            val timeSummary = if (captureText != null) "拍摄: $captureText" else "${s.noEmbeddedTimeLabel} · $mtimeText"
            Text(
                text = timeSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (hasChange) {
                val activePlan = plan!!
                val targetDesc = buildString {
                    activePlan.newTime?.let { append("→ ${it.toDisplayString()}") }
                    activePlan.newLocation?.let {
                        if (isNotEmpty()) append(" + ")
                        append("GPS(${"%.3f".format(it.latitude)}, ${"%.3f".format(it.longitude)})")
                    }
                }
                Text(
                    text = targetDesc,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PhoneBridgeThumb(
    client: PhoneBridgeClient?,
    dto: BridgeMediaItemDto,
    sizeDp: Dp = 46.dp,
    cornerDp: Dp = 8.dp,
) {
    var bitmap by remember(client, dto.id, dto.dateModifiedSec) {
        mutableStateOf<ImageBitmap?>(client?.getCachedThumbnail(dto.id, dto.dateModifiedSec))
    }

    LaunchedEffect(client, dto.id, dto.dateModifiedSec) {
        if (bitmap == null && client != null) {
            bitmap = client.fetchThumbnailBitmap(
                mediaId = dto.id,
                mtimeSec = dto.dateModifiedSec,
                isVideo = dto.isVideo,
                sizePx = 180,
            )
        }
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(cornerDp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = dto.displayName,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = if (dto.isVideo) "VID" else dto.displayName.substringAfterLast('.', "IMG").uppercase().take(4),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        if (dto.isVideo) {
            VideoPlayCornerBadge(
                compact = sizeDp < 96.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(if (sizeDp < 96.dp) 3.dp else 5.dp),
            )
        }
    }
}
