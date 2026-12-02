package io.github.nanodaovo.shioridcim.core.domain

import kotlinx.serialization.Serializable

/**
 * ============================================================================
 * M4.2 PC <-> Android 无缝协同通道协议定义（双端 :shared 共享 DTO）
 *
 * 通信传输双通道：
 * 1. USB 直连：PC 执行 `adb forward tcp:<port> tcp:<port>`，经手机回环 `127.0.0.1` 免密秒连；
 * 2. Wi-Fi 局域网：凭手机端生成的 6 位配对码通过请求头 `X-MTF-Token` 鉴权连接。
 *
 * 三大核心协同能力：
 * - 轻量相册/媒体分页浏览 + 手机 64 分片缩略图流；
 * - 远程下发批量修复指令 → 手机 10ms 原位改写 + mtime + MediaStore 刷新 + 留存时光机快照 + WebSocket 实时进度；
 * - 流式保时间戳直推导入（落地原子写盘 + 锁定精确 mtime + 即时入库，彻底告别 Windows MTP）。
 * ============================================================================
 */
object BridgeConstants {
    const val DEFAULT_PORT = 18765
    const val HEADER_TOKEN = "X-MTF-Token"
    const val HEADER_FILE_NAME = "X-MTF-File-Name"
    const val HEADER_TARGET_DIR = "X-MTF-Target-Dir"
    const val HEADER_MTIME_MS = "X-MTF-Mtime-Ms"
    const val HEADER_CAPTURE_TIME = "X-MTF-Capture-Time"
    const val HEADER_TZ_OFFSET_MIN = "X-MTF-Tz-Offset-Min"
    const val HEADER_IS_VIDEO = "X-MTF-Is-Video"

    const val WS_EVENT_HELLO = "HELLO"
    const val WS_EVENT_JOB_PROGRESS = "JOB_PROGRESS"
    const val WS_EVENT_JOB_COMPLETED = "JOB_COMPLETED"
    const val WS_EVENT_PUSH_RECEIVED = "PUSH_RECEIVED"
}

/** 手机端设备信息与权限体检概要 */
@Serializable
data class BridgeDeviceInfo(
    val deviceName: String,
    val androidRelease: String,
    val sdkInt: Int,
    val appVersion: String,
    val hasAllFilesAccess: Boolean,
    val totalMediaCount: Int,
    val albumCount: Int,
    val defaultTzOffsetMinutes: Int,
    val serverPort: Int,
)

/** 手机端相册目录概要（保留用户在手机上设置的无损自定义别名与置顶状态） */
@Serializable
data class BridgeAlbumDto(
    val bucketId: Long,
    val displayName: String,
    val realName: String,
    val relativePath: String,
    val itemCount: Int,
    val coverMediaId: Long,
    val coverDateModifiedSec: Long,
    val latestTimestampMs: Long,
    val isPinned: Boolean = false,
)

/** 手机端单条媒体轻量索引（零视频搬运，供 PC 大屏浏览与批量排程） */
@Serializable
data class BridgeMediaItemDto(
    val id: Long,
    val filePath: String,
    val displayName: String,
    val relativePath: String,
    val bucketId: Long,
    val bucketDisplayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val isMotionPhoto: Boolean = false,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateTakenMs: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val dateAddedSec: Long = 0L,
    val isFavorite: Boolean = false,
) {
    /** 转换为共享批量修复引擎通用的 [MediaFileItem]，无缝复用 6 大批量修复算法！ */
    fun toMediaFileItem(tzOffsetMinutes: Int): MediaFileItem {
        val captureParts = if (dateTakenMs > 0L) {
            LocalDateTimeParts.fromUtcEpochSeconds(dateTakenMs / 1_000L, tzOffsetMinutes)
        } else {
            null
        }
        val mtimeParts = if (dateModifiedSec > 0L) {
            LocalDateTimeParts.fromUtcEpochSeconds(dateModifiedSec, tzOffsetMinutes)
        } else {
            null
        }
        val anomalies = mutableSetOf<MediaAnomaly>()
        if (captureParts == null) {
            anomalies += MediaAnomaly.MISSING_CAPTURE_TIME
        }
        return MediaFileItem(
            path = filePath,
            fileName = displayName,
            kind = if (isVideo) MediaKind.VIDEO else MediaKind.IMAGE,
            sizeBytes = sizeBytes,
            embeddedCaptureTime = captureParts,
            fileModifiedTime = mtimeParts,
            location = null,
            anomalies = anomalies,
            isLivePhotoComponent = false,
            isMotionPhoto = isMotionPhoto,
        )
    }
}

/** 分页媒体清单响应 */
@Serializable
data class BridgeMediaPageResponse(
    val totalCount: Int,
    val offset: Int,
    val limit: Int,
    val items: List<BridgeMediaItemDto>,
)

/** 单条远程原地修复指令 */
@Serializable
data class BridgeRepairTarget(
    val mediaId: Long,
    val filePath: String,
    val isVideo: Boolean,
    val newTime: LocalDateTimeParts? = null,
    val newLocation: GeoLocation? = null,
)

/** PC 下发给手机的批量原地修复请求 */
@Serializable
data class BridgeRemoteRepairRequest(
    val operationTitle: String,
    val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    val fastMp4InPlaceOnly: Boolean = true,
    val targets: List<BridgeRepairTarget>,
)

/** 手机端接单响应 */
@Serializable
data class BridgeRepairAcceptedResponse(
    val jobId: String,
    val acceptedCount: Int,
)

/** 手机端正在执行/最近完成的远程任务状态快照（支持轮询兜底） */
@Serializable
data class BridgeJobStatusResponse(
    val jobId: String = "",
    val operationTitle: String = "",
    val isRunning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val successCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val summaryText: String? = null,
    val lastLog: String = "",
)

/** 流式保时间戳直推结果 */
@Serializable
data class BridgePushResultResponse(
    val success: Boolean,
    val savedPath: String,
    val fileName: String,
    val bytesWritten: Long,
    val appliedMtimeMs: Long,
    val message: String,
)

/** WebSocket 实时事件推送帧（`/ws/events`） */
@Serializable
data class BridgeWsEvent(
    val type: String,
    val jobId: String = "",
    val done: Int = 0,
    val total: Int = 0,
    val successCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val message: String = "",
    val timestampMs: Long = 0L,
)
