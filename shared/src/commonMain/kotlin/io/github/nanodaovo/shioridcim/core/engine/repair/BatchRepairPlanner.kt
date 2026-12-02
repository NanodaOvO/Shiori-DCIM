package io.github.nanodaovo.shioridcim.core.engine.repair

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaAnomaly
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.domain.TimeSource
import kotlin.math.abs

/** 策略 6「三处时间同步对齐」的同步方向 */
enum class TimeSyncMode {
    /** 以内嵌拍摄时间（EXIF / MP4 mvhd）为基准，统一对齐三组内嵌时间与文件系统修改时间 (mtime) */
    CAPTURE_TO_MTIME,
    /** 以文件系统修改时间 (mtime) 为基准，补全或覆写内嵌拍摄时间（EXIF / MP4 mvhd） */
    MTIME_TO_CAPTURE,
}

/**
 * ============================================================================
 * 批量修复计划与时间异常体检引擎（Windows + Android 双端共用）
 *
 * 所有批量修改操作都遵循“先生成预览 Diff 计划 -> 用户确认 -> 底层执行”的安全流程：
 *   0. 异常体检（detectAnomalies）：自动抓出无拍摄时间、扎堆在同一分钟、与文件名冲突的异常文件
 *   1. 文件名反推计划（planByFilename）：标准日期/时间格式、微信时间戳、自定义模板批量恢复
 *   2. 锚点序号插值计划（planByAnchorInterpolation）：夹在两张照片中间的丢时间视频自动插值 + 继承 GPS！
 *   3. 区间均匀分布计划（planByTimeRangeDistribution）：只记得大致时间段的大批视频均匀铺开
 *   4. 起点顺延递增计划（planBySequentialStep）：统一时间点逐条 +N 秒
 *   5. 整体时间偏移计划（planByTimeOffset）：全体 +8 小时修时区错乱
 * ============================================================================
 */
object BatchRepairPlanner {

    // 从文件名中提取拍照连续编号（如 "IMG_4308.MOV" -> 4308，"2026_10_22_IMG_4308.MOV" -> 4308）
    private val SEQUENCE_NUMBER_REGEX = Regex("""(?i)(?:IMG|VID|MOV|DSC|MVIMG)[_\-]?E?(\d{3,6})""")

    /**
     * 时间异常体检：给每个文件打上异常标签，方便用户一键筛选出“急需抢救”的视频/图片
     *
     * @param items                    待体检文件列表
     * @param sameMinuteClusterMinSize 同一分钟内扎堆达到多少个文件就判定为“疑似导出丢失时间”（默认 5 个）
     * @param filenameMismatchSeconds  文件名时间与内嵌拍摄时间相差超过多少秒判定为冲突（默认 1 小时）
     */
    fun detectAnomalies(
        items: List<MediaFileItem>,
        sameMinuteClusterMinSize: Int = 5,
        filenameMismatchSeconds: Long = 3_600L,
    ): List<MediaFileItem> {
        // 按“有效显示时间的精确到分钟键”统计扎堆数量
        val minuteKeyCounts = mutableMapOf<String, Int>()
        for (item in items) {
            val effective = item.embeddedCaptureTime ?: item.fileModifiedTime ?: continue
            val minuteKey = "${effective.year}-${effective.month}-${effective.day} ${effective.hour}:${effective.minute}"
            minuteKeyCounts[minuteKey] = (minuteKeyCounts[minuteKey] ?: 0) + 1
        }

        return items.map { item ->
            val tags = mutableSetOf<MediaAnomaly>()

            // 体检项 1：压根没有内嵌拍摄时间（最常见的丢失症状）
            if (item.embeddedCaptureTime == null) {
                tags.add(MediaAnomaly.MISSING_CAPTURE_TIME)
            }

            // 体检项 2：多个文件集中扎堆在同一分钟（例如一次批量导出把 100 个视频都写成了 18:25）
            val effective = item.embeddedCaptureTime ?: item.fileModifiedTime
            if (effective != null) {
                val minuteKey = "${effective.year}-${effective.month}-${effective.day} ${effective.hour}:${effective.minute}"
                if ((minuteKeyCounts[minuteKey] ?: 0) >= sameMinuteClusterMinSize) {
                    tags.add(MediaAnomaly.CLUSTERED_SAME_MINUTE)
                }
            }

            // 体检项 3：文件名里明明带有日期时间，但文件内嵌拍摄时间却相差很大
            if (item.embeddedCaptureTime != null) {
                val fromName = FilenameTimeParser.parse(item.fileName, offsetDuplicateSeconds = false)
                if (fromName != null) {
                    val diff = abs(
                        fromName.localTime.toUtcEpochSeconds(0) - item.embeddedCaptureTime.toUtcEpochSeconds(0)
                    )
                    if (diff >= filenameMismatchSeconds) {
                        tags.add(MediaAnomaly.FILENAME_TIME_MISMATCH)
                    }
                }
            }

            item.copy(anomalies = tags)
        }
    }

    /**
     * 策略 1：按文件名反推拍摄时间（支持标准日期/时间格式、微信时间戳、纯日期及自定义模板）
     *
     * @param onlyFixMissingOrAnomaly 若为 true，只修缺少拍摄时间或被体检标异常的文件，跳过已有正确时间的文件
     * @param customTemplate          若不为空，则优先使用用户自定义可视化模板（如 "yyyy_MM_dd_HH_mm_ss" 或 "yyyy.MM.dd"）
     */
    fun planByFilename(
        items: List<MediaFileItem>,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        offsetDuplicateSeconds: Boolean = true,
        onlyFixMissingOrAnomaly: Boolean = false,
        customTemplate: String? = null,
    ): List<RepairPlanItem> {
        // 记录本批次中已经分配出去的时间秒，当开启连拍/同日防重名顺延时，避免多个同日纯日期文件完全重叠
        val usedTimeKeys = mutableSetOf<Long>()

        return items.map { item ->
            if (onlyFixMissingOrAnomaly && item.embeddedCaptureTime != null && item.anomalies.isEmpty()) {
                return@map RepairPlanItem(
                    file = item,
                    newTime = item.embeddedCaptureTime,
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = null,
                    reason = "已有正常拍摄时间，按策略跳过",
                    willModify = false,
                )
            }

            val parsed = if (!customTemplate.isNullOrBlank()) {
                FilenameTimeParser.parseWithCustomTemplate(item.fileName, customTemplate)
            } else {
                FilenameTimeParser.parse(
                    fileName = item.fileName,
                    tzOffsetMinutes = tzOffsetMinutes,
                    offsetDuplicateSeconds = offsetDuplicateSeconds,
                )
            }

            if (parsed == null) {
                RepairPlanItem(
                    file = item,
                    newTime = null,
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = null,
                    reason = "文件名未匹配到合法时间，跳过",
                    willModify = false,
                )
            } else {
                var finalTime = parsed.localTime
                var extraBump = 0
                if (offsetDuplicateSeconds) {
                    while (!usedTimeKeys.add(finalTime.toUtcEpochSeconds(0))) {
                        finalTime = finalTime.plusSeconds(1)
                        extraBump++
                    }
                }
                val bumpNote = if (extraBump > 0) "（同秒自动顺延 +${extraBump}秒）" else ""
                RepairPlanItem(
                    file = item,
                    newTime = finalTime,
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = TimeSource.FILENAME,
                    reason = "命中：${parsed.matchedRule}$bumpNote",
                    willModify = true,
                )
            }
        }
    }

    /**
     * 策略 2：锚点序号插值法（核心杀器！）
     *
     * 工作原理：
     * 例如目录里有：
     *   - IMG_4021.JPG（有拍摄时间 14:10:00，有上海 GPS）  <- 前锚点
     *   - IMG_4022.MOV（时间与地点都丢了）                  <- 自动插值为 14:15:00 + 继承上海 GPS！
     *   - IMG_4023.MOV（时间与地点都丢了）                  <- 自动插值为 14:20:00 + 继承上海 GPS！
     *   - IMG_4024.JPG（有拍摄时间 14:25:00）              <- 后锚点
     *
     * @param inheritAnchorLocation 当目标文件无 GPS 时，是否顺便继承最近锚点照片的地理位置
     */
    fun planByAnchorInterpolation(
        items: List<MediaFileItem>,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        inheritAnchorLocation: Boolean = true,
    ): List<RepairPlanItem> {
        // 先提取每个文件的序号并按序号从小到大排好（没有编号的保持在原位）
        data class IndexedItem(val originalIndex: Int, val seq: Int?, val item: MediaFileItem)

        val ordered = items.mapIndexed { idx, item ->
            IndexedItem(idx, extractSequenceNumber(item.fileName), item)
        }.sortedWith(compareBy<IndexedItem> { it.seq == null }.thenBy { it.seq ?: it.originalIndex })

        // 找出所有具备可信拍摄时间的“锚点”下标
        val anchorIndices = ordered.indices.filter { ordered[it].item.embeddedCaptureTime != null }

        val planByOriginalIdx = arrayOfNulls<RepairPlanItem>(items.size)

        for (pos in ordered.indices) {
            val current = ordered[pos]
            val item = current.item

            // 已经有拍摄时间的文件本身就是锚点，无需修改
            if (item.embeddedCaptureTime != null) {
                planByOriginalIdx[current.originalIndex] = RepairPlanItem(
                    file = item,
                    newTime = item.embeddedCaptureTime,
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = null,
                    reason = "锚点文件（已有拍摄时间，无需修改）",
                    willModify = false,
                )
                continue
            }

            // 寻找左边最近的锚点和右边最近的锚点
            val prevAnchorPos = anchorIndices.lastOrNull { it < pos }
            val nextAnchorPos = anchorIndices.firstOrNull { it > pos }

            val prevItem = prevAnchorPos?.let { ordered[it].item }
            val nextItem = nextAnchorPos?.let { ordered[it].item }

            val interpolatedTime: LocalDateTimeParts?
            val inheritedLoc: GeoLocation?
            val reasonText: String

            when {
                // 情况 A：前后都有锚点 -> 按序号位置做精准线性插值！
                prevAnchorPos != null && nextAnchorPos != null && prevItem?.embeddedCaptureTime != null && nextItem?.embeddedCaptureTime != null -> {
                    val t1 = prevItem.embeddedCaptureTime.toUtcEpochSeconds(0)
                    val t2 = nextItem.embeddedCaptureTime.toUtcEpochSeconds(0)
                    val prevSeq = ordered[prevAnchorPos].seq
                    val nextSeq = ordered[nextAnchorPos].seq
                    val curSeq = current.seq

                    val ratio = if (prevSeq != null && nextSeq != null && curSeq != null && nextSeq > prevSeq) {
                        (curSeq - prevSeq).toDouble() / (nextSeq - prevSeq).toDouble()
                    } else {
                        (pos - prevAnchorPos).toDouble() / (nextAnchorPos - prevAnchorPos).toDouble()
                    }
                    val targetSec = t1 + kotlin.math.round((t2 - t1) * ratio).toLong()
                    interpolatedTime = LocalDateTimeParts.fromUtcEpochSeconds(targetSec, tzOffsetMinutes = 0)
                    inheritedLoc = if (inheritAnchorLocation && item.location == null) {
                        if (ratio <= 0.5) prevItem.location ?: nextItem.location else nextItem.location ?: prevItem.location
                    } else item.location
                    val gpsNote = if (item.location == null && inheritedLoc != null) " + 继承锚点地点" else ""
                    reasonText = "在 ${prevItem.fileName} 与 ${nextItem.fileName} 之间线性插值$gpsNote"
                }

                // 情况 B：只有前锚点 -> 按间距顺延 +30 秒/个
                prevAnchorPos != null && prevItem?.embeddedCaptureTime != null -> {
                    val step = (pos - prevAnchorPos) * 30L
                    interpolatedTime = prevItem.embeddedCaptureTime.plusSeconds(step)
                    inheritedLoc = if (inheritAnchorLocation && item.location == null) prevItem.location else item.location
                    reasonText = "沿用前锚点 ${prevItem.fileName} 顺延 +${step}秒"
                }

                // 情况 C：只有后锚点 -> 按间距倒推 -30 秒/个
                nextAnchorPos != null && nextItem?.embeddedCaptureTime != null -> {
                    val step = (nextAnchorPos - pos) * 30L
                    interpolatedTime = nextItem.embeddedCaptureTime.plusSeconds(-step)
                    inheritedLoc = if (inheritAnchorLocation && item.location == null) nextItem.location else item.location
                    reasonText = "沿用后锚点 ${nextItem.fileName} 倒推 -${step}秒"
                }

                else -> {
                    interpolatedTime = null
                    inheritedLoc = item.location
                    reasonText = "同批文件中没有任何可用锚点，无法插值"
                }
            }

            planByOriginalIdx[current.originalIndex] = RepairPlanItem(
                file = item,
                newTime = interpolatedTime,
                tzOffsetMinutes = tzOffsetMinutes,
                newLocation = inheritedLoc,
                source = if (interpolatedTime != null) TimeSource.ANCHOR_INTERPOLATION else null,
                reason = reasonText,
                willModify = interpolatedTime != null,
            )
        }

        return planByOriginalIdx.filterNotNull()
    }

    /**
     * 策略 3：大致时间区间均匀分布（解决“只记得这一批是某几天拍的”的批量急救需求）
     *
     * 按当前传入列表顺序，把所有文件均匀铺在 [startTime] 到 [endTime] 之间，确保先后顺序完全不乱！
     */
    fun planByTimeRangeDistribution(
        items: List<MediaFileItem>,
        startTime: LocalDateTimeParts,
        endTime: LocalDateTimeParts,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        targetLocation: GeoLocation? = null,
    ): List<RepairPlanItem> {
        if (items.isEmpty()) return emptyList()
        val startSec = startTime.toUtcEpochSeconds(0)
        val endSec = endTime.toUtcEpochSeconds(0)
        val spanSec = maxOf(0L, endSec - startSec)
        val count = items.size

        return items.mapIndexed { idx, item ->
            val offsetSec = if (count <= 1) {
                0L
            } else {
                kotlin.math.round(spanSec.toDouble() * idx / (count - 1)).toLong()
            }
            val assigned = LocalDateTimeParts.fromUtcEpochSeconds(startSec + offsetSec, tzOffsetMinutes = 0)
            RepairPlanItem(
                file = item,
                newTime = assigned,
                tzOffsetMinutes = tzOffsetMinutes,
                newLocation = targetLocation ?: item.location,
                source = TimeSource.RANGE_DISTRIBUTION,
                reason = "区间均匀分布（第 ${idx + 1}/$count 项）",
                willModify = true,
            )
        }
    }

    /**
     * 策略 4：指定起点顺延递增（例如从 2024-10-01 12:00:00 起，每个文件递增 +10 秒）
     */
    fun planBySequentialStep(
        items: List<MediaFileItem>,
        startTime: LocalDateTimeParts,
        stepSeconds: Long,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        targetLocation: GeoLocation? = null,
    ): List<RepairPlanItem> {
        return items.mapIndexed { idx, item ->
            val assigned = startTime.plusSeconds(idx * stepSeconds)
            RepairPlanItem(
                file = item,
                newTime = assigned,
                tzOffsetMinutes = tzOffsetMinutes,
                newLocation = targetLocation ?: item.location,
                source = if (stepSeconds == 0L) TimeSource.MANUAL_FIXED else TimeSource.SEQUENTIAL_STEP,
                reason = if (stepSeconds == 0L) "统一设定时间" else "起点顺延 +${idx * stepSeconds}秒",
                willModify = true,
            )
        }
    }

    /**
     * 策略 5：整体时间偏移（例如相机/导入时差了 8 小时，全体 +28800 秒）
     */
    fun planByTimeOffset(
        items: List<MediaFileItem>,
        offsetSeconds: Long,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    ): List<RepairPlanItem> {
        return items.map { item ->
            val base = item.embeddedCaptureTime ?: item.fileModifiedTime
            if (base == null) {
                RepairPlanItem(
                    file = item,
                    newTime = null,
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = null,
                    reason = "缺少基准时间，无法偏移",
                    willModify = false,
                )
            } else {
                val sign = if (offsetSeconds >= 0) "+" else ""
                RepairPlanItem(
                    file = item,
                    newTime = base.plusSeconds(offsetSeconds),
                    tzOffsetMinutes = tzOffsetMinutes,
                    source = TimeSource.TIME_OFFSET,
                    reason = "整体偏移 ${sign}${offsetSeconds}秒",
                    willModify = true,
                )
            }
        }
    }

    /**
     * 策略 6：三处时间同步对齐（补齐大纲第六大策略，双端共用！）
     *
     * - [TimeSyncMode.CAPTURE_TO_MTIME]：以内嵌拍摄时间（EXIF / MP4 mvhd）为基准，
     *   同步对齐文件修改时间 (`mtime`) 与全部内嵌时间字段（跳过无内嵌拍摄时间或已完全一致的文件）；
     * - [TimeSyncMode.MTIME_TO_CAPTURE]：以文件修改时间 (`mtime`) 为基准，写回内嵌拍摄时间；
     *   当 [onlyFillMissingCapture] 为 true（默认）时，严格保护已有内嵌拍摄时间的原图，只补全缺失项！
     */
    fun planByTimeSyncAlignment(
        items: List<MediaFileItem>,
        mode: TimeSyncMode,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        onlyFillMissingCapture: Boolean = true,
    ): List<RepairPlanItem> {
        return items.map { item ->
            when (mode) {
                TimeSyncMode.CAPTURE_TO_MTIME -> {
                    val cap = item.embeddedCaptureTime
                    if (cap == null) {
                        RepairPlanItem(
                            file = item,
                            newTime = null,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = null,
                            reason = "缺少内嵌拍摄时间，无法向 mtime 同步",
                            willModify = false,
                        )
                    } else if (item.fileModifiedTime == cap) {
                        RepairPlanItem(
                            file = item,
                            newTime = cap,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = null,
                            reason = "拍摄时间与修改时间已一致，跳过",
                            willModify = false,
                        )
                    } else {
                        RepairPlanItem(
                            file = item,
                            newTime = cap,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = TimeSource.TIME_SYNC,
                            reason = "以拍摄时间同步对齐修改时间 (mtime) 与三组内嵌时间",
                            willModify = true,
                        )
                    }
                }

                TimeSyncMode.MTIME_TO_CAPTURE -> {
                    val mtime = item.fileModifiedTime
                    if (mtime == null) {
                        RepairPlanItem(
                            file = item,
                            newTime = null,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = null,
                            reason = "缺少文件修改时间 (mtime)，无法同步",
                            willModify = false,
                        )
                    } else if (onlyFillMissingCapture && item.embeddedCaptureTime != null) {
                        RepairPlanItem(
                            file = item,
                            newTime = item.embeddedCaptureTime,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = null,
                            reason = "已有内嵌拍摄时间，按保护策略跳过",
                            willModify = false,
                        )
                    } else if (item.embeddedCaptureTime == mtime) {
                        RepairPlanItem(
                            file = item,
                            newTime = mtime,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = null,
                            reason = "内嵌拍摄时间与 mtime 已一致，跳过",
                            willModify = false,
                        )
                    } else {
                        RepairPlanItem(
                            file = item,
                            newTime = mtime,
                            tzOffsetMinutes = tzOffsetMinutes,
                            source = TimeSource.TIME_SYNC,
                            reason = if (item.embeddedCaptureTime == null) {
                                "以修改时间 (mtime) 补全缺失的内嵌拍摄时间"
                            } else {
                                "以修改时间 (mtime) 覆写对齐内嵌拍摄时间"
                            },
                            willModify = true,
                        )
                    }
                }
            }
        }
    }

    /** 提取文件名中的拍照编号（如 IMG_4369 -> 4369），用于锚点插值排序 */
    fun extractSequenceNumber(fileName: String): Int? {
        return SEQUENCE_NUMBER_REGEX.find(fileName)?.groupValues?.get(1)?.toIntOrNull()
    }
}
