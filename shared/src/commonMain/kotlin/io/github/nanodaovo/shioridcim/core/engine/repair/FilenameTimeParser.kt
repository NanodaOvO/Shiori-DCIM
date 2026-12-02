package io.github.nanodaovo.shioridcim.core.engine.repair

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts

/**
 * ============================================================================
 * 文件名时间反推引擎（核心补救工具：专治各类按日期/时间重命名的照片与视频）
 *
 * 支持内置 4 级全自动匹配规则（均支持前后包含任意随机字母或文字前缀/后缀）：
 *   1. 标准日期/时间格式（带时分秒）：分隔符支持 `_`、`-`、`.`、空格、中文年月日，
 *      例如 `2026_10_28_10_30_36_IMG_4449`、`2024_05_01_14_30_22(1)`、`2026.11.12_14.30.00`、`2024-11-29-18-00-00_2`
 *   2. 紧凑日期/时间格式：`IMG_20240501_143022`、`VID_20240501143022`
 *   3. 微信/QQ 13 位 Unix 毫秒时间戳：`mmexport1714545022000`、`wx_camera_1714545022000`
 *   4. 标准纯日期格式兜底（无时分秒，自动补 12:00:00）：支持 `_`、`-`、`.`、空格、中文年月日及 8 位紧凑日期，
 *      例如 `2026-11-12`、`adawdadaw2026.11.12`、`adawdadaw2026_11_12    dawdada`、`2026年11月12日`
 *   5. 自定义可视化模板：用户无需懂正则，直接输入如 `yyyy.MM.dd` 或 `yyyy_MM_dd_HH_mm_ss` 即可实时匹配！
 * ============================================================================
 */
object FilenameTimeParser {

    /** 解析结果封装 */
    data class ParseResult(
        /** 解析出的本地拍摄时间（若开启同秒连拍顺延，已加上序号秒数） */
        val localTime: LocalDateTimeParts,
        /** 命中的规则名称（用于界面展示提示） */
        val matchedRule: String,
        /** 同秒连拍重名后缀序号（如 (1) -> 1，无后缀则为 0） */
        val duplicateIndex: Int = 0,
        /** 是否为“纯日期（无时分秒，自动补 12:00:00）”匹配 */
        val isDateOnly: Boolean = false,
    )

    // 规则 1：标准日期/时间格式（带时分秒；兼容 1~2 位数字、_ / - / . / 空格 / 中文年月日 分隔，以及可选连拍后缀 (1) 或 _1）
    private val REGEX_DATETIME_SEPARATED = Regex(
        """(?<!\d)(20\d{2}|199\d)[_\-.\s年](1[0-2]|0?[1-9])[_\-.\s月]([12]\d|3[01]|0?[1-9])[_\-.\sT日]+(2[0-3]|[01]?\d)[_\-.:\s时]([0-5]?\d)[_\-.:\s分]([0-5]?\d)(?:秒)?(?:\((\d+)\)|_(\d{1,2})(?!\d))?"""
    )

    // 规则 2：紧凑格式 YYYYMMDD_HHmmss（允许中间有 _ / - / . / 空格 / T 或无分隔符）
    private val REGEX_DATETIME_COMPACT = Regex(
        """(?<!\d)(20\d{2}|199\d)(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])[_\-.\sT]?([01]\d|2[0-3])([0-5]\d)([0-5]\d)(?!\d)"""
    )

    // 规则 3：13 位 Unix 毫秒时间戳（微信 mmexport、wx_camera 等常见格式，覆盖 2011~2033 年区间）
    private val REGEX_UNIX_MILLIS = Regex(
        """(?<!\d)(1[3-9]\d{11})(?!\d)"""
    )

    // 规则 4A：带分隔符的标准纯日期格式（支持 2026-11-12、adawdadaw2026.11.12、adawdadaw2026_11_12    dawdada、2026年11月12日）
    // 要求月日两侧分隔符一致（或中文年/月），防止把乱七八糟的数字误判为日期
    private val REGEX_DATE_ONLY_SEPARATED = Regex(
        """(?<!\d)(20\d{2}|199\d)([_\-.\s年])(1[0-2]|0?[1-9])(?:\2|月)([12]\d|3[01]|0?[1-9])(?:日)?(?!\d)(?:\((\d+)\)|_(\d{1,2})(?!\d))?"""
    )

    // 规则 4B：8 位紧凑纯日期格式（如 IMG_20261112_001.jpg）
    private val REGEX_DATE_ONLY_COMPACT = Regex(
        """(?<!\d)(20\d{2})(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])(?!\d)"""
    )

    /**
     * 使用内置全部规则，尝试从文件名（可带或不带扩展名）中反推出拍摄时间。
     *
     * @param fileName               文件名（例如 "2026_10_28_10_30_36_IMG_4449.MP4" 或 "adawdadaw2026.11.12.jpg"）
     * @param tzOffsetMinutes        解析 Unix 毫秒戳时的目标时区（默认东八区 +480 分钟）
     * @param offsetDuplicateSeconds 是否对同秒连拍文件如 (1)/(2) 自动顺延 +N 秒，防止相册顺序打乱
     * @param maxValidYear           防误判最大合法年份（避免把未来年份的随机编号当日期）
     */
    fun parse(
        fileName: String,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        offsetDuplicateSeconds: Boolean = true,
        maxValidYear: Int = 2035,
    ): ParseResult? {
        val baseName = stripExtension(fileName)

        // 1. 优先匹配带时分秒的标准日期/时间格式（最高精度与准确度）
        REGEX_DATETIME_SEPARATED.find(baseName)?.let { m ->
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val d = m.groupValues[3].toInt()
            val h = m.groupValues[4].toInt()
            val mi = m.groupValues[5].toInt()
            val s = m.groupValues[6].toInt()
            val baseTime = LocalDateTimeParts.createOrNull(y, mo, d, h, mi, s, minYear = 1990, maxYear = maxValidYear)
            if (baseTime != null) {
                val dupIndex = m.groupValues[7].toIntOrNull() ?: m.groupValues[8].toIntOrNull() ?: 0
                val finalTime = if (offsetDuplicateSeconds && dupIndex > 0) {
                    baseTime.plusSeconds(dupIndex.toLong())
                } else {
                    baseTime
                }
                return ParseResult(
                    localTime = finalTime,
                    matchedRule = "标准日期/时间格式",
                    duplicateIndex = dupIndex,
                )
            }
        }

        // 2. 尝试紧凑格式 YYYYMMDD_HHmmss
        REGEX_DATETIME_COMPACT.find(baseName)?.let { m ->
            val baseTime = LocalDateTimeParts.createOrNull(
                year = m.groupValues[1].toInt(),
                month = m.groupValues[2].toInt(),
                day = m.groupValues[3].toInt(),
                hour = m.groupValues[4].toInt(),
                minute = m.groupValues[5].toInt(),
                second = m.groupValues[6].toInt(),
                minYear = 1990,
                maxYear = maxValidYear,
            )
            if (baseTime != null) {
                return ParseResult(
                    localTime = baseTime,
                    matchedRule = "紧凑日期/时间格式 YYYYMMDD_HHmmss",
                )
            }
        }

        // 3. 尝试微信/QQ 13 位 Unix 毫秒时间戳
        REGEX_UNIX_MILLIS.find(baseName)?.let { m ->
            val ms = m.groupValues[1].toLongOrNull() ?: return@let
            val dt = LocalDateTimeParts.fromUtcEpochSeconds(ms / 1_000L, tzOffsetMinutes)
            if (dt.year in 2000..maxValidYear) {
                return ParseResult(
                    localTime = dt,
                    matchedRule = "13位 Unix 毫秒时间戳（微信/QQ）",
                )
            }
        }

        // 4A. 兜底匹配标准纯日期格式（支持 - / _ / . / 空格 / 中文年月日，自动补 12:00:00）
        REGEX_DATE_ONLY_SEPARATED.find(baseName)?.let { m ->
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[3].toInt()
            val d = m.groupValues[4].toInt()
            val baseTime = LocalDateTimeParts.createOrNull(y, mo, d, 12, 0, 0, minYear = 1990, maxYear = maxValidYear)
            if (baseTime != null) {
                val dupIndex = m.groupValues[5].toIntOrNull() ?: m.groupValues[6].toIntOrNull() ?: 0
                val finalTime = if (offsetDuplicateSeconds && dupIndex > 0) {
                    baseTime.plusSeconds(dupIndex.toLong())
                } else {
                    baseTime
                }
                return ParseResult(
                    localTime = finalTime,
                    matchedRule = "标准日期格式（自动补 12:00:00）",
                    duplicateIndex = dupIndex,
                    isDateOnly = true,
                )
            }
        }

        // 4B. 兜底匹配 8 位紧凑纯日期（如 20261112，自动补 12:00:00）
        REGEX_DATE_ONLY_COMPACT.find(baseName)?.let { m ->
            val baseTime = LocalDateTimeParts.createOrNull(
                year = m.groupValues[1].toInt(),
                month = m.groupValues[2].toInt(),
                day = m.groupValues[3].toInt(),
                hour = 12,
                minute = 0,
                second = 0,
                minYear = 2000,
                maxYear = maxValidYear,
            )
            if (baseTime != null) {
                return ParseResult(
                    localTime = baseTime,
                    matchedRule = "紧凑日期格式 YYYYMMDD（自动补 12:00:00）",
                    isDateOnly = true,
                )
            }
        }

        return null
    }

    /**
     * 使用用户自定义可视化模板解析文件名（无需懂正则表达式！支持任意分隔符与前后杂乱文字）
     *
     * 示例模板：
     * - "yyyy_MM_dd_HH_mm_ss"
     * - "yyyy.MM.dd"（缺少时分秒时默认补 12:00:00）
     * - "IMG-yyyy-MM-dd-HHmmss"
     */
    fun parseWithCustomTemplate(
        fileName: String,
        template: String,
        maxValidYear: Int = 2035,
    ): ParseResult? {
        if (template.isBlank()) return null
        val baseName = stripExtension(fileName)

        val tokenOrder = mutableListOf<String>()
        val tokenRegex = Regex("""yyyy|MM|dd|HH|mm|ss""")
        val regexBuilder = StringBuilder()
        var lastIndex = 0

        for (match in tokenRegex.findAll(template)) {
            if (match.range.first > lastIndex) {
                regexBuilder.append(Regex.escape(template.substring(lastIndex, match.range.first)))
            }
            val token = match.value
            tokenOrder.add(token)
            val groupPattern = when (token) {
                "yyyy" -> """(\d{4})"""
                "MM", "dd", "HH", "mm", "ss" -> """(\d{1,2})"""
                else -> ""
            }
            regexBuilder.append(groupPattern)
            lastIndex = match.range.last + 1
        }
        if (lastIndex < template.length) {
            regexBuilder.append(Regex.escape(template.substring(lastIndex)))
        }

        if (tokenOrder.isEmpty()) return null
        val compiled = Regex(regexBuilder.toString())
        val found = compiled.find(baseName) ?: return null

        val values = mutableMapOf<String, Int>()
        tokenOrder.forEachIndexed { idx, token ->
            values[token] = found.groupValues[idx + 1].toIntOrNull() ?: return null
        }

        val y = values["yyyy"] ?: return null
        val mo = values["MM"] ?: 1
        val d = values["dd"] ?: 1
        val hasTimePart = values.containsKey("HH") || values.containsKey("mm") || values.containsKey("ss")
        val h = values["HH"] ?: 12
        val mi = values["mm"] ?: 0
        val s = values["ss"] ?: 0

        val dt = LocalDateTimeParts.createOrNull(y, mo, d, h, mi, s, minYear = 1990, maxYear = maxValidYear) ?: return null
        return ParseResult(
            localTime = dt,
            matchedRule = "自定义模板($template)",
            isDateOnly = !hasTimePart,
        )
    }

    /** 去掉常见媒体文件扩展名（注意保留如 `adawdadaw2026.11.12` 中间不含扩展名的点号！） */
    private fun stripExtension(fileName: String): String {
        val slash = maxOf(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'))
        val pureName = if (slash >= 0) fileName.substring(slash + 1) else fileName
        val dot = pureName.lastIndexOf('.')
        if (dot <= 0 || dot == pureName.lastIndex) return pureName
        val ext = pureName.substring(dot + 1)
        // 仅当末尾后缀是字母数字混合的常规扩展名（且不全是纯数字，避免把 `2026.11.12` 里的 `.12` 误当扩展名切掉！）时才剥离！
        val isRealExtension = ext.length in 2..5 && ext.any { it.isLetter() } && ext.all { it.isLetterOrDigit() }
        return if (isRealExtension) pureName.substring(0, dot) else pureName
    }
}
