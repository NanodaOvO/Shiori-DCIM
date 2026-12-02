package io.github.nanodaovo.shioridcim.core.domain

import kotlinx.serialization.Serializable

/**
 * ============================================================================
 * “时光机”撤销日志数据模型（Windows 桌面端与 Android 手机端共享）
 *
 * 设计目的：
 * 批量修改几百张照片/视频时间最怕手滑设错年份。
 * 因为改时间几乎不占存储空间，我们只需在每次批处理前，把每个文件的原始时间与坐标记录下来，
 * 存成 JSON 快照文件；万一改错，点击“一键还原”就能精准恢复到修改前的状态！
 * ============================================================================
 */

/** 单个文件在被修改前的“原始元数据快照” */
@Serializable
data class UndoFileSnapshot(
    /** 文件完整路径 */
    val filePath: String,
    /** 纯文件名（用于界面展示） */
    val fileName: String,
    /** 文件类型（IMAGE / VIDEO 等） */
    val kind: MediaKind,
    /** 修改前的内嵌拍摄时间（原文件若没有拍摄时间则为 null） */
    val originalCaptureTime: LocalDateTimeParts?,
    /** 修改前的文件修改时间（mtime） */
    val originalFileModifiedTime: LocalDateTimeParts?,
    /** 修改前的地理位置（原文件若无 GPS 则为 null） */
    val originalLocation: GeoLocation?,
    /** 本次修改写入的新时间（方便在撤销列表中对照） */
    val appliedNewTime: LocalDateTimeParts?,
    /** 本次修改写入的新地点 */
    val appliedNewLocation: GeoLocation?,
    /** 时区偏移（分钟），默认 +480 (+08:00) */
    val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    /** 单文件 EXIF 精修专用：修改前的原始标签快照（qualifiedKey -> 原值，空串表示原本不存在该标签） */
    val originalRawTags: Map<String, String> = emptyMap(),
    /** 单文件 EXIF 精修专用：本次写入的新标签值（空串表示已删除） */
    val appliedRawTags: Map<String, String> = emptyMap(),
)

/** 一次批量修改任务的完整撤销记录 */
@Serializable
data class UndoBatchRecord(
    /** 唯一批次 ID（时间戳毫秒 + 随机数） */
    val batchId: String,
    /** 执行该批操作的时刻字符串（如 "2026-11-29 20:05:12"） */
    val createdAtDisplay: String,
    /** 操作描述（如 "文件名反推时间"、"锚点序号插值"、"区间均匀分布"） */
    val operationTitle: String,
    /** 操作所在目录 */
    val directoryPath: String,
    /** 该批次中所有实际被修改的文件快照 */
    val snapshots: List<UndoFileSnapshot>,
    /** 是否已经执行过撤销（已撤销的记录保留展示，避免重复误点） */
    val restored: Boolean = false,
)
