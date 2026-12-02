package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import io.github.nanodaovo.shioridcim.core.domain.BridgeAlbumDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeConstants
import io.github.nanodaovo.shioridcim.core.domain.BridgeDeviceInfo
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaItemDto
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.SingleFileMetadataDump
import io.github.nanodaovo.shioridcim.core.engine.repair.TimeSyncMode
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopSortMode
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstallProgress
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSuiteReport
import io.github.nanodaovo.shioridcim.desktop.engine.IosMigrationEngine
import io.github.nanodaovo.shioridcim.desktop.engine.PhoneBridgeClient
import kotlinx.coroutines.Job
import java.io.File

/** 桌面端批量修复策略 UI 枚举（6 大策略全齐） */
enum class RepairStrategyUi {
    FILENAME,
    ANCHOR,
    RANGE,
    STEP,
    OFFSET,
    TIME_SYNC,
}

/** 批量修复筛选胶囊 */
enum class ListFilterUi {
    ALL,
    ANOMALY,
    VIDEO,
    IMAGE,
}

/** 批量修复列表 / 图格双视图切换 */
enum class BatchViewMode {
    LIST,
    GRID,
}

/** EXIF 标签分类筛选胶囊 */
enum class ExifCategoryFilterUi {
    ALL,
    TIME,
    LOCATION,
    CAMERA,
    AUTHOR,
    VIDEO,
    OTHER,
}

/** 去iOS化任务类型筛选胶囊 */
enum class IosTaskFilterUi {
    ALL,
    LIVE_PHOTO,
    MOV_TO_MP4,
    HEIC_PHOTO,
}

/** 手机联机通道模式 */
enum class BridgeConnectionMode {
    USB_ADB,
    WIFI_LAN,
}

/** 手机联机右侧面板操作模式 */
enum class BridgePanelMode {
    REMOTE_REPAIR,
    DIRECT_PUSH,
}

/**
 * ============================================================================
 * M4.1 桌面端三大工作台保活状态持有器（彻底终结切 Tab 丢状态痛点！）
 *
 * 挂在 `DesktopWorkbenchScreen` 根层，切换至「时光机」「设置」或其他页签再切回时，
 * 扫描清单、勾选状态、搜索/排序、未保存 EXIF 草稿与执行日志 100% 完整保留！
 * ============================================================================
 */

@Stable
class BatchRepairTabState {
    var dirPath by mutableStateOf("")
    var looseDroppedFiles by mutableStateOf<List<File>>(emptyList())
    var recursiveScan by mutableStateOf(false)

    var isBusy by mutableStateOf(false)
    var progressRatio by mutableFloatStateOf(0f)
    var scannedItems by mutableStateOf<List<MediaFileItem>>(emptyList())
    var selectedPaths by mutableStateOf<Set<String>>(emptySet())
    var lastClickedVisibleIndex by mutableIntStateOf(-1)
    var activeFilter by mutableStateOf(ListFilterUi.ALL)
    var sortMode by mutableStateOf(DesktopSortMode.CAPTURE_DESC)
    var searchQuery by mutableStateOf("")
    var viewMode by mutableStateOf(BatchViewMode.LIST)
    /** 用户手动微调过顺序（用于区间均匀分布 / 起点顺延） */
    var customManualOrder by mutableStateOf<List<String>>(emptyList())

    // 默认同时保护 iOS 实况照片对 + 已合成安卓动态照片（MVIMG）
    var ignoreLivePhotoPairs by mutableStateOf(true)
    var ignoreMotionPhotos by mutableStateOf(true)

    // 6 大修复策略参数
    var strategy by mutableStateOf(RepairStrategyUi.FILENAME)
    var customTemplate by mutableStateOf("")
    var offsetDupSeconds by mutableStateOf(true)
    var onlyFixAnomaly by mutableStateOf(true)
    var inheritAnchorGps by mutableStateOf(true)

    var rangeStartText by mutableStateOf("2025-10-01 09:00:00")
    var rangeEndText by mutableStateOf("2025-10-05 18:00:00")
    var stepStartText by mutableStateOf("2025-10-01 12:00:00")
    var stepSecondsText by mutableStateOf("10")
    var offsetSecondsText by mutableStateOf("28800")
    var timeSyncMode by mutableStateOf(TimeSyncMode.CAPTURE_TO_MTIME)
    var timeSyncOnlyFillMissing by mutableStateOf(true)

    var fastMp4InPlace by mutableStateOf(true)
    var enableManualGps by mutableStateOf(false)
    var latText by mutableStateOf("31.2304")
    var lngText by mutableStateOf("121.4737")
    var inputIsGcj02 by mutableStateOf(false)
    var mapPickedNotice by mutableStateOf<String?>(null)

    val logs = mutableStateListOf<String>()

    fun appendLog(msg: String) {
        logs.add(0, msg)
        if (logs.size > 200) logs.removeRange(200, logs.size)
    }
}

@Stable
class ExifEditorTabState {
    var filePathText by mutableStateOf("")
    var currentDump by mutableStateOf<SingleFileMetadataDump?>(null)
    var thumbnailBitmap by mutableStateOf<ImageBitmap?>(null)

    var isBusy by mutableStateOf(false)
    var progressRatio by mutableFloatStateOf(0f)

    // 左侧标签表过滤与 ICC 降噪开关（默认折叠底层 ICC 矩阵噪音！）
    var activeCategory by mutableStateOf(ExifCategoryFilterUi.ALL)
    var onlyWritable by mutableStateOf(false)
    var onlyModified by mutableStateOf(false)
    var collapseIccNoise by mutableStateOf(true)
    var searchQuery by mutableStateOf("")

    // 待保存修改缓冲区
    var pendingTagEdits by mutableStateOf<Map<String, String>>(emptyMap())
    var quickTimeText by mutableStateOf("")
    var quickTimeDirty by mutableStateOf(false)
    var quickTzOffsetText by mutableStateOf("+08:00")
    var quickTzDirty by mutableStateOf(false)
    var quickOrientationCode by mutableStateOf<String?>(null)
    var quickOrientationDirty by mutableStateOf(false)
    var syncMtime by mutableStateOf(true)

    var latText by mutableStateOf("")
    var lngText by mutableStateOf("")
    var inputIsGcj02 by mutableStateOf(false)
    var gpsEditDirty by mutableStateOf(false)
    var clearGpsPending by mutableStateOf(false)
    var mapPickedNotice by mutableStateOf<String?>(null)

    val logs = mutableStateListOf<String>()

    fun appendLog(msg: String) {
        logs.add(0, msg)
        if (logs.size > 200) logs.removeRange(200, logs.size)
    }

    fun resetEditsFromDump(dump: SingleFileMetadataDump?, defaultTzOffsetMinutes: Int) {
        pendingTagEdits = emptyMap()
        quickTimeText = dump?.embeddedCaptureTime?.toDisplayString()
            ?: dump?.fileModifiedTime?.toDisplayString()
            ?: ""
        quickTimeDirty = false
        val detectedTz = dump?.captureTzOffsetMinutes ?: defaultTzOffsetMinutes
        quickTzOffsetText = io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts.formatTzOffset(detectedTz)
        quickTzDirty = false
        quickOrientationCode = dump?.orientationCode
        quickOrientationDirty = false
        clearGpsPending = false
        gpsEditDirty = false
        inputIsGcj02 = false
        mapPickedNotice = null
        val loc = dump?.location
        latText = loc?.let { "%.6f".format(it.latitude) } ?: ""
        lngText = loc?.let { "%.6f".format(it.longitude) } ?: ""
    }
}

@Stable
class IosMigrationTabState {
    var sourceDirPath by mutableStateOf("")
    var outputDirPath by mutableStateOf("")
    var phoneTargetDir by mutableStateOf("/sdcard/DCIM/Shiori_DCIM_Output")
    var enableLivePhoto by mutableStateOf(true)
    var enableMovToMp4 by mutableStateOf(true)
    var enableHeicToJpg by mutableStateOf(true)
    var recursiveScan by mutableStateOf(false)
    var activeFilter by mutableStateOf(IosTaskFilterUi.ALL)

    var isBusy by mutableStateOf(false)
    var progressRatio by mutableFloatStateOf(0f)

    var analysis by mutableStateOf<IosMigrationEngine.MigrationAnalysis?>(null)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
    var lastProducedFiles by mutableStateOf<List<File>>(emptyList())

    val logs = mutableStateListOf<String>()

    fun appendLog(msg: String) {
        logs.add(0, msg)
        if (logs.size > 200) logs.removeRange(200, logs.size)
    }
}

/**
 * M4.2 手机联机协同工作台保活状态持有器（切 Tab 不断开 USB/Wi-Fi 连接与 WebSocket 事件流！）
 */
@Stable
class PhoneBridgeTabState {
    var connectionMode by mutableStateOf(BridgeConnectionMode.USB_ADB)
    var portText by mutableStateOf(BridgeConstants.DEFAULT_PORT.toString())
    var wifiHostText by mutableStateOf("")
    var pairingCodeText by mutableStateOf("")

    var isConnecting by mutableStateOf(false)
    var isConnected by mutableStateOf(false)
    var activeAdbSerial by mutableStateOf<String?>(null)
    var activeForwardedPort by mutableStateOf<Int?>(null)
    var client by mutableStateOf<PhoneBridgeClient?>(null)
    var wsJob by mutableStateOf<Job?>(null)

    var deviceInfo by mutableStateOf<BridgeDeviceInfo?>(null)
    var albums by mutableStateOf<List<BridgeAlbumDto>>(emptyList())
    var selectedAlbumBucketId by mutableStateOf<Long?>(null)
    var mediaItems by mutableStateOf<List<BridgeMediaItemDto>>(emptyList())
    var totalMediaInQuery by mutableIntStateOf(0)
    var pageOffset by mutableIntStateOf(0)
    val pageLimit: Int = 40

    var searchQuery by mutableStateOf("")
    var mediaFilter by mutableStateOf("ALL") // ALL | VIDEO | IMAGE
    var sortMode by mutableStateOf(DesktopSortMode.CAPTURE_DESC)
    var selectedMediaIds by mutableStateOf<Set<Long>>(emptySet())
    var lastClickedVisibleIndex by mutableIntStateOf(-1)

    // 右侧协同面板模式（远程原地修复 / 保时间戳直推）
    var panelMode by mutableStateOf(BridgePanelMode.REMOTE_REPAIR)
    var strategy by mutableStateOf(RepairStrategyUi.FILENAME)
    var customTemplate by mutableStateOf("")
    var offsetDupSeconds by mutableStateOf(true)
    var onlyFixAnomaly by mutableStateOf(true)
    var inheritAnchorGps by mutableStateOf(true)
    var rangeStartText by mutableStateOf("2025-10-01 09:00:00")
    var rangeEndText by mutableStateOf("2025-10-05 18:00:00")
    var stepStartText by mutableStateOf("2025-10-01 12:00:00")
    var stepSecondsText by mutableStateOf("10")
    var offsetSecondsText by mutableStateOf("28800")
    var timeSyncMode by mutableStateOf(TimeSyncMode.CAPTURE_TO_MTIME)
    var timeSyncOnlyFillMissing by mutableStateOf(true)

    var enableManualGps by mutableStateOf(false)
    var latText by mutableStateOf("31.2304")
    var lngText by mutableStateOf("121.4737")
    var inputIsGcj02 by mutableStateOf(false)
    var mapPickedNotice by mutableStateOf<String?>(null)

    // 流式保时间戳直推队列
    var pushFiles by mutableStateOf<List<File>>(emptyList())
    var pushTargetDir by mutableStateOf("/sdcard/DCIM/Shiori_DCIM_Output")

    var isBusy by mutableStateOf(false)
    var progressRatio by mutableFloatStateOf(0f)
    val logs = mutableStateListOf<String>()

    fun appendLog(msg: String) {
        logs.add(0, msg)
        if (logs.size > 200) logs.removeRange(200, logs.size)
    }

    fun disconnectClient() {
        wsJob?.cancel()
        wsJob = null
        client?.close()
        client = null
        isConnected = false
        deviceInfo = null
    }
}

/**
 * M4.3 桌面端引擎管理保活状态（切 Tab 期间在线下载 / 校验不中断，状态与进度完整保留）
 */
@Stable
class EngineManagerState {
    var suiteReport by mutableStateOf<EngineSuiteReport?>(null)
    var isInspecting by mutableStateOf(false)
    val activeProgress = mutableStateMapOf<EngineId, EngineInstallProgress>()
    val activeJobs = mutableMapOf<EngineId, Job>()
    val inlineMessages = mutableStateMapOf<EngineId, Pair<Boolean, String>>()
    var highlightedEngine by mutableStateOf<EngineId?>(null)

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        activeProgress.clear()
    }
}
