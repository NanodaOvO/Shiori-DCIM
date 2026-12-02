package io.github.nanodaovo.shioridcim.core.engine.repair

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.ResolvedTimestamp
import io.github.nanodaovo.shioridcim.core.domain.TimeSource

/**
 * ============================================================================
 * 多级时间兜底推断引擎（BUG-001 强制架构约束的正式跨平台实现）
 *
 * 教训回顾（见 error_log.md -> BUG-001）：
 * 存自小红书/微博的网图实况（JPG + MOV），主图 JPG 往往完全没有 EXIF 拍摄时间，
 * 配对 MOV 也没有苹果私有 Keys:CreationDate，但 MOV 容器 mvhd、文件名或源文件 mtime 是准确的！
 *
 * 因此所有转换/修复流程【严禁】只读单一标签，必须统一经过本引擎的 5 级优先级链：
 *   1. 图片 EXIF 拍摄时间（DateTimeOriginal / CreateDate）
 *   2. 视频苹果带时区拍摄时间（Keys:CreationDate）
 *   3. 视频容器 mvhd UTC 时间（自动按目标时区换算，自动剔除 1904-01-01 占位零值）
 *   4. 文件名时间反推（标准日期/时间格式、微信时间戳、自定义模板等）
 *   5. 源文件修改时间 mtime（若有图+视频两个关联文件，取较早的有效时间）
 * ============================================================================
 */
object TimestampResolver {

    /** 输入给推断引擎的所有可用线索集合 */
    data class TimeEvidence(
        val fileName: String,
        /** 图片 EXIF DateTimeOriginal 或 CreateDate 原文，如 "2026:10:24 12:00:55" */
        val imageExifDateRaw: String? = null,
        /** 视频苹果 Keys:CreationDate 原文，如 "2026-10-22T14:11:45+0800" */
        val videoAppleCreationDateRaw: String? = null,
        /** 视频容器 mvhd 的 UTC Unix 秒数（若原文件 mvhd=0 即 1904 年，请传 null 或 <=0） */
        val videoMvhdUtcEpochSeconds: Long? = null,
        /** 主文件/关联文件的修改日期（mtime）列表 */
        val sourceFileModifiedTimes: List<LocalDateTimeParts> = emptyList(),
        /** 默认本地时区偏移（分钟），默认 +08:00 */
        val defaultTzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        /** 是否对同秒连拍文件名 (1) 做顺延 */
        val offsetDuplicateSeconds: Boolean = false,
    )

    // 匹配常见的 EXIF / ISO 日期时间原文（可选尾部时区）
    private val RAW_DATETIME_REGEX = Regex(
        """(\d{4})[:\-](\d{2})[:\-](\d{2})[\sT]+(\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|[+\-]\d{2}:?\d{2})?"""
    )

    /**
     * 执行 5 级兜底推断，返回最可信的 [ResolvedTimestamp]（并标注清晰来源）
     */
    fun resolve(evidence: TimeEvidence): ResolvedTimestamp? {
        // ---------- 优先级 1：图片 EXIF 拍摄时间 ----------
        parseRawDateTime(evidence.imageExifDateRaw)?.let { (dt, tz) ->
            return ResolvedTimestamp(
                localTime = dt,
                tzOffsetMinutes = tz ?: evidence.defaultTzOffsetMinutes,
                source = TimeSource.IMAGE_EXIF,
                detail = TimeSource.IMAGE_EXIF.labelZh,
                sourceHadEmbeddedCaptureTime = true,
            )
        }

        // ---------- 优先级 2：视频苹果 Keys:CreationDate ----------
        parseRawDateTime(evidence.videoAppleCreationDateRaw)?.let { (dt, tz) ->
            return ResolvedTimestamp(
                localTime = dt,
                tzOffsetMinutes = tz ?: evidence.defaultTzOffsetMinutes,
                source = TimeSource.VIDEO_APPLE_KEYS,
                detail = TimeSource.VIDEO_APPLE_KEYS.labelZh,
                sourceHadEmbeddedCaptureTime = false,
            )
        }

        // ---------- 优先级 3：视频容器 mvhd UTC 时间（自动过滤 1904/1970 无效零值） ----------
        val mvhdSec = evidence.videoMvhdUtcEpochSeconds
        if (mvhdSec != null && mvhdSec > MIN_VALID_UNIX_EPOCH_SEC) {
            val dt = LocalDateTimeParts.fromUtcEpochSeconds(mvhdSec, evidence.defaultTzOffsetMinutes)
            if (dt.year in 1990..2035) {
                return ResolvedTimestamp(
                    localTime = dt,
                    tzOffsetMinutes = evidence.defaultTzOffsetMinutes,
                    source = TimeSource.VIDEO_MP4_MVHD,
                    detail = TimeSource.VIDEO_MP4_MVHD.labelZh,
                    sourceHadEmbeddedCaptureTime = false,
                )
            }
        }

        // ---------- 优先级 4：从文件名反推（标准日期/时间格式、微信、截图等） ----------
        FilenameTimeParser.parse(
            fileName = evidence.fileName,
            tzOffsetMinutes = evidence.defaultTzOffsetMinutes,
            offsetDuplicateSeconds = evidence.offsetDuplicateSeconds,
        )?.let { parsed ->
            return ResolvedTimestamp(
                localTime = parsed.localTime,
                tzOffsetMinutes = evidence.defaultTzOffsetMinutes,
                source = TimeSource.FILENAME,
                detail = "文件名反推(${parsed.matchedRule})",
                sourceHadEmbeddedCaptureTime = false,
            )
        }

        // ---------- 优先级 5：源文件修改时间 mtime（取关联文件中较早的有效时间） ----------
        val earliestMtime = evidence.sourceFileModifiedTimes
            .filter { it.year in 1990..2035 }
            .minOrNull()
        if (earliestMtime != null) {
            return ResolvedTimestamp(
                localTime = earliestMtime,
                tzOffsetMinutes = evidence.defaultTzOffsetMinutes,
                source = TimeSource.FILE_MTIME,
                detail = TimeSource.FILE_MTIME.labelZh,
                sourceHadEmbeddedCaptureTime = false,
            )
        }

        return null
    }

    /**
     * 解析 EXIF 或 ISO-8601 原文，自动过滤 "0000:00:00" 与 "1904-01-01" 等占位假时间
     */
    fun parseRawDateTime(raw: String?): Pair<LocalDateTimeParts, Int?>? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.startsWith("0000") || trimmed.startsWith("1904")) return null

        val m = RAW_DATETIME_REGEX.find(trimmed) ?: return null
        val dt = LocalDateTimeParts.createOrNull(
            year = m.groupValues[1].toInt(),
            month = m.groupValues[2].toInt(),
            day = m.groupValues[3].toInt(),
            hour = m.groupValues[4].toInt(),
            minute = m.groupValues[5].toInt(),
            second = m.groupValues[6].toInt(),
            minYear = 1990,
            maxYear = 2035,
        ) ?: return null

        val tzRaw = m.groupValues[7]
        val tzMin = if (tzRaw.isNotEmpty()) LocalDateTimeParts.parseTzOffsetMinutes(tzRaw) else null
        return dt to tzMin
    }

    // 1990-01-01 00:00:00 UTC 对应的 Unix 秒数（早于此年份的 MP4 时间戳通常为未初始化的零值）
    private const val MIN_VALID_UNIX_EPOCH_SEC = 631_152_000L
}
