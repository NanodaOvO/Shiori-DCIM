package io.github.nanodaovo.shioridcim.core.domain

import kotlinx.serialization.Serializable

/**
 * ============================================================================
 * 领域数据模型定义（Windows 桌面端与 Android 手机端 100% 共用）
 *
 * 设计说明（给不熟悉 Java/Kotlin 的朋友看）：
 * 这里用 Kotlin 的 `data class` 定义整个软件流转的核心数据结构，
 * 包括：日期时间、GPS 经纬度、时间来源枚举、单个媒体文件信息、批量修复预览条目。
 * 加上 `@Serializable` 注解后，这些结构未来可以直接转成 JSON，在电脑和手机间传输！
 * ============================================================================
 */

/**
 * 轻量级纯 Kotlin 本地日期时间结构（不依赖特定平台的 Calendar/Date 实现，杜绝跨端差异）
 *
 * @property year   四位年份（如 2026）
 * @property month  月份（1~12）
 * @property day    日期（1~31）
 * @property hour   小时（0~23）
 * @property minute 分钟（0~59）
 * @property second 秒（0~59）
 */
@Serializable
data class LocalDateTimeParts(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
) : Comparable<LocalDateTimeParts> {

    /**
     * 格式化为图片 EXIF 标准字符串，例如："2026:10:24 12:00:55"
     */
    fun toExifString(): String {
        return "${pad4(year)}:${pad2(month)}:${pad2(day)} ${pad2(hour)}:${pad2(minute)}:${pad2(second)}"
    }

    /**
     * 格式化为人类易读的展示字符串，例如："2026-10-24 12:00:55"
     */
    fun toDisplayString(): String {
        return "${pad4(year)}-${pad2(month)}-${pad2(day)} ${pad2(hour)}:${pad2(minute)}:${pad2(second)}"
    }

    /**
     * 格式化为带时区的 ISO-8601 字符串（用于写入视频 Keys:CreationDate），
     * 例如："2026-10-24T12:00:55+08:00"
     */
    fun toIsoString(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): String {
        return "${pad4(year)}-${pad2(month)}-${pad2(day)}T${pad2(hour)}:${pad2(minute)}:${pad2(second)}${formatTzOffset(tzOffsetMinutes)}"
    }

    /**
     * 格式化为 ExifTool 识别的带时区字符串，例如："2026:10:24 12:00:55+08:00"
     */
    fun toExifWithTzString(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): String {
        return "${toExifString()}${formatTzOffset(tzOffsetMinutes)}"
    }

    /**
     * 换算为纯 UTC 的 EXIF GPSDateStamp（标准格式 "YYYY:MM:DD"）
     * 示例：首尔时间 2026-08-26 14:48:20 (+09:00) -> UTC "2026:08:26"
     */
    fun toUtcGpsDateStamp(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): String {
        val utc = fromUtcEpochSeconds(toUtcEpochSeconds(tzOffsetMinutes), tzOffsetMinutes = 0)
        return "${pad4(utc.year)}:${pad2(utc.month)}:${pad2(utc.day)}"
    }

    /**
     * 换算为纯 UTC 的 EXIF GPSTimeStamp（标准格式 "HH:mm:ss"）
     * 示例：首尔时间 2026-08-26 14:48:20 (+09:00) -> UTC "05:48:20"
     */
    fun toUtcGpsTimeStamp(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): String {
        val utc = fromUtcEpochSeconds(toUtcEpochSeconds(tzOffsetMinutes), tzOffsetMinutes = 0)
        return "${pad2(utc.hour)}:${pad2(utc.minute)}:${pad2(utc.second)}"
    }

    /**
     * 将“当前本地墙钟时间 + 时区偏移”换算为标准 Unix UTC 秒数（自 1970-01-01 00:00:00 UTC 起）。
     * 示例：北京时间 2026-10-22 14:11:45 (+08:00) -> UTC 2026-10-22 06:11:45 对应的秒数。
     */
    fun toUtcEpochSeconds(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): Long {
        val localDays = civilToDaysSince1970(year, month, day)
        val localSec = localDays * 86_400L + hour * 3_600L + minute * 60L + second
        return localSec - tzOffsetMinutes * 60L
    }

    /**
     * 将“当前本地墙钟时间 + 时区偏移”换算为 Unix 毫秒时间戳（用于设置文件系统 mtime 和 Android MediaStore DATE_TAKEN）
     */
    fun toUtcEpochMillis(tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES): Long {
        return toUtcEpochSeconds(tzOffsetMinutes) * 1_000L
    }

    /**
     * 对当前时间做加减秒数运算（用于“顺延 +1 秒”、“整体偏移 +8 小时”、“区间插值”等批处理）
     */
    fun plusSeconds(deltaSeconds: Long): LocalDateTimeParts {
        // 先按无时区偏移当作 UTC 基准秒运算，再还原回年月日时分秒，完美处理跨日、跨月、闰年！
        val baseSec = toUtcEpochSeconds(tzOffsetMinutes = 0) + deltaSeconds
        return fromUtcEpochSeconds(baseSec, tzOffsetMinutes = 0)
    }

    override fun compareTo(other: LocalDateTimeParts): Int {
        return toUtcEpochSeconds(0).compareTo(other.toUtcEpochSeconds(0))
    }

    companion object {
        /** 默认时区：东八区（北京时间，+480 分钟 = +08:00） */
        const val DEFAULT_TZ_OFFSET_MINUTES: Int = 8 * 60

        /**
         * 校验年月日时分秒是否构成一个真实合法的公历日期（防止把随机数字或 2 月 30 日误当成拍摄时间）
         */
        fun isValid(
            year: Int,
            month: Int,
            day: Int,
            hour: Int,
            minute: Int,
            second: Int,
            minYear: Int = 1990,
            maxYear: Int = 2100,
        ): Boolean {
            if (year !in minYear..maxYear) return false
            if (month !in 1..12) return false
            if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return false
            val maxDay = daysInMonth(year, month)
            return day in 1..maxDay
        }

        /**
         * 安全构造入口：日期合法才返回对象，不合法直接返回 null
         */
        fun createOrNull(
            year: Int,
            month: Int,
            day: Int,
            hour: Int,
            minute: Int,
            second: Int,
            minYear: Int = 1990,
            maxYear: Int = 2100,
        ): LocalDateTimeParts? {
            if (!isValid(year, month, day, hour, minute, second, minYear, maxYear)) return null
            return LocalDateTimeParts(year, month, day, hour, minute, second)
        }

        /**
         * 从 Unix UTC 秒数 + 目标时区偏移，反算回本地年月日时分秒
         */
        fun fromUtcEpochSeconds(
            utcEpochSeconds: Long,
            tzOffsetMinutes: Int = DEFAULT_TZ_OFFSET_MINUTES,
        ): LocalDateTimeParts {
            val shifted = utcEpochSeconds + tzOffsetMinutes * 60L
            // 使用向下取整除法，确保 1970 年以前的负数时间戳也能正确处理
            val days = floorDiv(shifted, 86_400L)
            val secOfDay = (shifted - days * 86_400L).toInt()
            val (y, m, d) = daysSince1970ToCivil(days)
            val h = secOfDay / 3_600
            val mi = (secOfDay % 3_600) / 60
            val s = secOfDay % 60
            return LocalDateTimeParts(y, m, d, h, mi, s)
        }

        /**
         * 将分钟偏移格式化为 "+08:00" / "-05:00" 形式的时区字符串
         */
        fun formatTzOffset(tzOffsetMinutes: Int): String {
            val sign = if (tzOffsetMinutes >= 0) "+" else "-"
            val absMin = kotlin.math.abs(tzOffsetMinutes)
            val h = absMin / 60
            val m = absMin % 60
            return "$sign${pad2(h)}:${pad2(m)}"
        }

        /**
         * 解析 "+08:00" 或 "+0800" 或 "Z" 格式的时区字符串为分钟数
         */
        fun parseTzOffsetMinutes(raw: String): Int? {
            val trimmed = raw.trim()
            if (trimmed.equals("Z", ignoreCase = true)) return 0
            val m = Regex("""^([+\-])(\d{2}):?(\d{2})$""").matchEntire(trimmed) ?: return null
            val sign = if (m.groupValues[1] == "-") -1 else 1
            val h = m.groupValues[2].toInt()
            val min = m.groupValues[3].toInt()
            if (h > 14 || min > 59) return null
            return sign * (h * 60 + min)
        }

        /** 判断是否闰年 */
        fun isLeapYear(year: Int): Boolean {
            return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
        }

        /** 返回指定年月的天数 */
        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }

        /**
         * Howard Hinnant 经典公历算法：公历日期 -> 距离 1970-01-01 的天数（纯整数、零误差、跨平台无依赖）
         */
        private fun civilToDaysSince1970(year: Int, month: Int, day: Int): Long {
            val y = year.toLong() - if (month <= 2) 1L else 0L
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400 // [0, 399]
            val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1 // [0, 365]
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy // [0, 146096]
            return era * 146_097 + doe - 719_468
        }

        /**
         * Howard Hinnant 逆算法：距离 1970-01-01 的天数 -> 公历 (年, 月, 日)
         */
        private fun daysSince1970ToCivil(daysSince1970: Long): Triple<Int, Int, Int> {
            val z = daysSince1970 + 719_468
            val era = (if (z >= 0) z else z - 146_096) / 146_097
            val doe = z - era * 146_097 // [0, 146096]
            val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365 // [0, 399]
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100) // [0, 365]
            val mp = (5 * doy + 2) / 153 // [0, 11]
            val d = doy - (153 * mp + 2) / 5 + 1 // [1, 31]
            val m = mp + if (mp < 10) 3 else -9 // [1, 12]
            val finalYear = y + if (m <= 2) 1 else 0
            return Triple(finalYear.toInt(), m.toInt(), d.toInt())
        }

        private fun floorDiv(a: Long, b: Long): Long {
            var q = a / b
            if ((a xor b) < 0 && q * b != a) q--
            return q
        }

        private fun pad2(v: Int): String = v.toString().padStart(2, '0')
        private fun pad4(v: Int): String = v.toString().padStart(4, '0')
    }
}

/**
 * 国际标准 WGS-84 地理坐标（iPhone、小米相册底层写入一律必须使用 WGS-84！）
 */
@Serializable
data class GeoLocation(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double? = null,
) {
    /** 经纬度是否在合法地球范围内 */
    fun isValid(): Boolean = latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/**
 * 时间信息的来源标识（用于界面 Diff 预览，让用户一眼看懂每个时间是从哪推出来的）
 */
@Serializable
enum class TimeSource(val labelZh: String) {
    IMAGE_EXIF("图片 EXIF 拍摄时间"),
    VIDEO_APPLE_KEYS("视频苹果 Keys:CreationDate"),
    VIDEO_MP4_MVHD("视频容器 mvhd 时间(UTC换算)"),
    FILENAME("文件名反推"),
    FILE_MTIME("源文件修改日期(mtime)"),
    ANCHOR_INTERPOLATION("相邻锚点照片插值"),
    RANGE_DISTRIBUTION("区间均匀分布"),
    SEQUENTIAL_STEP("起点顺延递增"),
    TIME_OFFSET("整体时间偏移"),
    TIME_SYNC("三处时间同步对齐"),
    MANUAL_FIXED("手动统一设定"),
}

/**
 * 多级兜底链推断出的最终可信时间结果
 */
@Serializable
data class ResolvedTimestamp(
    val localTime: LocalDateTimeParts,
    val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    val source: TimeSource,
    val detail: String = source.labelZh,
    /** 标记原图片本身是否已有 EXIF 拍摄时间（为 false 时，转换/合成流程必须主动回填 EXIF，防范 BUG-001） */
    val sourceHadEmbeddedCaptureTime: Boolean = false,
)

/** 媒体文件大类 */
@Serializable
enum class MediaKind {
    IMAGE,
    VIDEO,
    LIVE_PHOTO,
    UNKNOWN,
}

/** 异常体检标记：帮用户把丢失时间或扎堆的文件自动挑出来 */
@Serializable
enum class MediaAnomaly(val labelZh: String) {
    MISSING_CAPTURE_TIME("缺少内嵌拍摄时间"),
    CLUSTERED_SAME_MINUTE("大量文件扎堆在同一分钟（疑似导出丢失）"),
    FILENAME_TIME_MISMATCH("文件名时间与当前元数据相差过大"),
}

/**
 * 扫描到的单个媒体文件元数据快照（Windows 本机与 Android 手机端统一模型）
 */
@Serializable
data class MediaFileItem(
    val path: String,
    val fileName: String,
    val kind: MediaKind,
    val sizeBytes: Long,
    /** 内嵌拍摄时间（来自图片 EXIF 或视频 mvhd/Keys；若丢失则为 null） */
    val embeddedCaptureTime: LocalDateTimeParts? = null,
    /** 文件系统修改日期（mtime） */
    val fileModifiedTime: LocalDateTimeParts? = null,
    /** 当前识别到的地理坐标（WGS-84） */
    val location: GeoLocation? = null,
    /** 体检发现的异常标签集合 */
    val anomalies: Set<MediaAnomaly> = emptySet(),
    /** 标记该文件是否属于“实况照片（图片+配对MOV）组件”，用于在批量修复页默认自动排除（交由 iOS 迁移合成动态照片） */
    val isLivePhotoComponent: Boolean = false,
    /** 标记该文件是否为已合成的动态照片（如 MVIMG_*.jpg 或包含 MotionPhoto/MicroVideo XMP，需防 ExifTool 直接改写截断尾部视频！） */
    val isMotionPhoto: Boolean = false,
) {
    /** 去掉扩展名后的纯文件名 */
    val baseName: String
        get() {
            val dot = fileName.lastIndexOf('.')
            return if (dot > 0) fileName.substring(0, dot) else fileName
        }

    /** 小写扩展名（不含点），如 "mp4"、"jpg" */
    val extensionLower: String
        get() {
            val dot = fileName.lastIndexOf('.')
            return if (dot >= 0 && dot < fileName.lastIndex) fileName.substring(dot + 1).lowercase() else ""
        }
}

/**
 * 批量修改前的“对比预览（Diff）”条目
 * 用户点击“开始执行”前，先在界面看到每一项：原时间 -> 新时间、原地点 -> 新地点、修改理由。
 */
@Serializable
data class RepairPlanItem(
    val file: MediaFileItem,
    val newTime: LocalDateTimeParts?,
    val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    val newLocation: GeoLocation? = file.location,
    val source: TimeSource?,
    val reason: String,
    /** 是否需要真正写入磁盘（例如未匹配到规则或无需改动时为 false） */
    val willModify: Boolean,
)
