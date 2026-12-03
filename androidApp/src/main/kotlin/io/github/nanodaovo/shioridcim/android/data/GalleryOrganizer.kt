package io.github.nanodaovo.shioridcim.android.data

import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import java.util.Locale

/**
 * ============================================================================
 * 纯 Kotlin 相册聚合、分类筛选、列数缩放与年份时间轴锚点计算器
 *
 * 设计为纯函数无 Android Framework 依赖，可在 JVM 端直接跑高速单元测试！
 * ============================================================================
 */
object GalleryOrganizer {

    /** 支持的网格密度档位：3列（大图精选）→ 4列（默认）→ 5列 → 6列 → 8列（3.5万图库极速扫图！） */
    val GRID_COLUMN_STEPS = listOf(3, 4, 5, 6, 8)

    /** 根据双指捏合缩放系数计算目标列数（放大>1.18 减列看大图；缩小<0.84 增列一屏多图） */
    fun nextZoomColumnCount(currentColumns: Int, scaleFactor: Float): Int {
        val idx = GRID_COLUMN_STEPS.indexOf(currentColumns).takeIf { it >= 0 } ?: 1
        return when {
            scaleFactor > 1.18f -> GRID_COLUMN_STEPS[(idx - 1).coerceAtLeast(0)]
            scaleFactor < 0.84f -> GRID_COLUMN_STEPS[(idx + 1).coerceAtMost(GRID_COLUMN_STEPS.lastIndex)]
            else -> currentColumns
        }
    }

    /** 单手点按顶栏按钮循环切换列数（4 → 5 → 6 → 8 → 3 → 4） */
    fun cycleColumnCount(currentColumns: Int): Int {
        val idx = GRID_COLUMN_STEPS.indexOf(currentColumns)
        if (idx < 0) return 4
        return GRID_COLUMN_STEPS[(idx + 1) % GRID_COLUMN_STEPS.size]
    }

    /** 根据外部选图器调用方请求的 MIME 类型过滤媒体（如 Telegram 选图/选视频/选全部） */
    fun filterByMimeRequest(items: List<AndroidMediaItem>, requestedMimeType: String?): List<AndroidMediaItem> {
        val mime = requestedMimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime.isEmpty() || mime == "*/*" -> items
            mime.startsWith("image/") -> items.filter { !it.isVideo }
            mime.startsWith("video/") -> items.filter { it.isVideo }
            else -> items
        }
    }

    /** 按首页高频刚需分类筛选 */
    fun filterBySmartCategory(
        items: List<AndroidMediaItem>,
        category: SmartCategory,
        trashedItems: List<AndroidMediaItem> = emptyList(),
        localFavoriteIds: Set<Long> = emptySet(),
    ): List<AndroidMediaItem> {
        return when (category) {
            SmartCategory.ALL -> items
            SmartCategory.CAMERA -> items.filter { item ->
                val rel = item.relativePath.lowercase(Locale.ROOT)
                val bucket = item.bucketDisplayName.lowercase(Locale.ROOT)
                rel.contains("dcim/camera") || bucket == "camera" || bucket == "相机"
            }
            SmartCategory.VIDEO -> items.filter { it.isVideo }
            SmartCategory.FAVORITES -> items.filter { it.isFavorite || it.id in localFavoriteIds }
            SmartCategory.SCREENSHOTS -> items.filter { item ->
                val rel = item.relativePath.lowercase(Locale.ROOT)
                val bucket = item.bucketDisplayName.lowercase(Locale.ROOT)
                val name = item.displayName.lowercase(Locale.ROOT)
                rel.contains("screenshot") || rel.contains("screenrecorder") ||
                    bucket.contains("screenshot") || bucket.contains("截屏") || bucket.contains("录屏") ||
                    name.startsWith("screenshot_") || name.startsWith("screenrecorder_")
            }
            SmartCategory.GIF -> items.filter { it.isGif }
            SmartCategory.MOTION_PHOTO -> items.filter { it.isMotionPhoto }
            SmartCategory.TRASH -> trashedItems
        }
    }

    /** 一次性统计 8 个核心分类的媒体数量 */
    fun countSmartCategories(
        items: List<AndroidMediaItem>,
        trashedItems: List<AndroidMediaItem> = emptyList(),
        localFavoriteIds: Set<Long> = emptySet(),
    ): Map<SmartCategory, Int> {
        return SmartCategory.entries.associateWith { cat ->
            when (cat) {
                SmartCategory.ALL -> items.size
                SmartCategory.TRASH -> trashedItems.size
                else -> filterBySmartCategory(items, cat, trashedItems, localFavoriteIds).size
            }
        }
    }

    /**
     * 将全部媒体按真实 `bucketId` 聚合为相册卡片列表：
     * - 应用用户自定义的显示别名（不改磁盘真实目录名）
     * - 置顶相册优先排在最前，其余按照片数量从多到少（大相册优先，不被 1 张缓存图顶掉）
     */
    fun buildAlbums(
        items: List<AndroidMediaItem>,
        prefs: AndroidUserPrefs,
        includeHidden: Boolean = prefs.showHiddenAlbums,
    ): List<AndroidAlbumSummary> {
        if (items.isEmpty()) return emptyList()
        val grouped = items.groupBy { it.bucketId }
        val result = ArrayList<AndroidAlbumSummary>(grouped.size)

        for ((bucketId, groupItems) in grouped) {
            val idKey = bucketId.toString()
            val isHidden = idKey in prefs.hiddenBucketIds
            if (isHidden && !includeHidden) continue

            val first = groupItems.first()
            val realName = first.bucketDisplayName.ifBlank { "未命名目录" }
            val customAlias = prefs.albumAliases[idKey]?.trim()?.takeIf { it.isNotEmpty() }
            val cleanRelPath = first.relativePath.trimEnd('/')

            result.add(
                AndroidAlbumSummary(
                    bucketId = bucketId,
                    realName = realName,
                    displayName = customAlias ?: realName,
                    relativePath = cleanRelPath.ifBlank { realName },
                    itemCount = groupItems.size,
                    coverUriString = first.contentUriString,
                    coverMediaId = first.id,
                    coverFilePath = first.filePath,
                    coverDateModifiedSec = first.dateModifiedSec,
                    coverIsVideo = first.isVideo,
                    isPinned = idKey in prefs.pinnedBucketIds,
                    isHidden = isHidden,
                    hasCustomAlias = customAlias != null,
                    latestTimestampMs = first.effectiveTimestampMs,
                )
            )
        }

        val customOrder = prefs.customAlbumOrderIds
        if (customOrder.isNotEmpty()) {
            val rankMap = HashMap<String, Int>(customOrder.size * 2)
            customOrder.forEachIndexed { idx, idKey -> rankMap.putIfAbsent(idKey, idx) }
            return result.sortedWith(
                compareBy<AndroidAlbumSummary> { it.isHidden }
                    .thenBy { rankMap[it.bucketId.toString()] ?: Int.MAX_VALUE }
                    .thenByDescending { it.isPinned }
                    .thenByDescending { it.itemCount }
                    .thenByDescending { it.latestTimestampMs }
            )
        }

        return result.sortedWith(
            compareByDescending<AndroidAlbumSummary> { it.isPinned }
                .thenBy { it.isHidden }
                .thenByDescending { it.itemCount }
                .thenByDescending { it.latestTimestampMs }
        )
    }

    /**
     * 计算图库网格长按上下滑动框选后的有序选中 ID 集合：
     * - 若起始锚点原未选中（selectRange = true）：将 [min(anchor, current)..max(anchor, current)] 区间全部并入基础选区；
     * - 若起始锚点原已选中（selectRange = false）：将该区间从基础选区批量移除；
     * - 手指往回滑时自动精准撤回越界项，保持选区与「锚点 → 当前指尖」严格一致！
     */
    fun computeDragRangeSelection(
        items: List<AndroidMediaItem>,
        baseSelectedIds: Set<Long>,
        anchorIndex: Int,
        currentIndex: Int,
        selectRange: Boolean,
    ): Set<Long> {
        if (items.isEmpty()) return baseSelectedIds
        val start = minOf(anchorIndex, currentIndex).coerceIn(0, items.lastIndex)
        val end = maxOf(anchorIndex, currentIndex).coerceIn(0, items.lastIndex)
        val result = LinkedHashSet<Long>(baseSelectedIds)
        if (selectRange) {
            for (i in start..end) result.add(items[i].id)
        } else {
            for (i in start..end) result.remove(items[i].id)
        }
        return result
    }

    /** 按选定排序模式对媒体列表进行排序（完整支持 HyperOS 拍摄/添加/入库/文件名 6 种模式） */
    fun sortMedia(
        items: List<AndroidMediaItem>,
        mode: GallerySortMode,
    ): List<AndroidMediaItem> {
        if (items.size <= 1) return items
        return when (mode) {
            GallerySortMode.CAPTURE_DESC -> items.sortedWith(
                compareByDescending<AndroidMediaItem> { it.effectiveTimestampMs }.thenByDescending { it.id }
            )
            GallerySortMode.CAPTURE_ASC -> items.sortedWith(
                compareBy<AndroidMediaItem> { it.effectiveTimestampMs }.thenBy { it.id }
            )
            GallerySortMode.MODIFIED_DESC -> items.sortedWith(
                compareByDescending<AndroidMediaItem> { it.sortTimestampMs(mode) }.thenByDescending { it.id }
            )
            GallerySortMode.MODIFIED_ASC -> items.sortedWith(
                compareBy<AndroidMediaItem> { it.sortTimestampMs(mode) }.thenBy { it.id }
            )
            GallerySortMode.DATE_ADDED_DESC -> items.sortedWith(
                compareByDescending<AndroidMediaItem> { it.sortTimestampMs(mode) }.thenByDescending { it.id }
            )
            GallerySortMode.NAME_ASC -> items.sortedWith(
                compareBy<AndroidMediaItem> { it.displayName.lowercase(Locale.ROOT) }.thenBy { it.id }
            )
        }
    }

    /**
     * 预计算已排序列表的年份刻度锚点（O(N) 单次遍历，供右侧快速滑块毫秒级渲染与精准跳转）
     */
    fun computeYearAnchors(
        items: List<AndroidMediaItem>,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        sortMode: GallerySortMode = GallerySortMode.CAPTURE_DESC,
    ): List<YearAnchor> {
        if (items.isEmpty() || sortMode == GallerySortMode.NAME_ASC) return emptyList()
        val total = items.size
        val anchors = mutableListOf<YearAnchor>()
        var lastYear = Int.MIN_VALUE

        items.forEachIndexed { idx, item ->
            val sec = item.sortTimestampMs(sortMode) / 1_000L
            if (sec <= 0L) return@forEachIndexed
            val parts = LocalDateTimeParts.fromUtcEpochSeconds(sec, tzOffsetMinutes)
            if (parts.year != lastYear && parts.year in 1970..2100) {
                lastYear = parts.year
                val frac = if (total <= 1) 0f else idx.toFloat() / (total - 1).toFloat()
                anchors.add(YearAnchor(year = parts.year, firstIndex = idx, fraction = frac))
            }
        }
        return anchors
    }

    /** 格式化居中浮动日期气泡文本（按界面语言自适应：2026年4月19日 / Apr 19, 2026） */
    fun formatFloatingDate(
        timestampMs: Long,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
        language: io.github.nanodaovo.shioridcim.core.domain.AppLanguage = io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_CN,
    ): String {
        if (timestampMs <= 0L) {
            return when (language) {
                io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_CN -> "未知日期"
                io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_TW -> "未知日期"
                io.github.nanodaovo.shioridcim.core.domain.AppLanguage.EN -> "Unknown date"
                io.github.nanodaovo.shioridcim.core.domain.AppLanguage.JA -> "日付不明"
            }
        }
        val p = LocalDateTimeParts.fromUtcEpochSeconds(timestampMs / 1_000L, tzOffsetMinutes)
        return when (language) {
            io.github.nanodaovo.shioridcim.core.domain.AppLanguage.EN -> {
                val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val mName = months.getOrElse(p.month - 1) { p.month.toString() }
                "$mName ${p.day}, ${p.year}"
            }
            else -> "${p.year}年${p.month}月${p.day}日"
        }
    }

    /** 格式化视频时长（如 37000ms -> "0:37"，3725000ms -> "1:02:05"） */
    fun formatVideoDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = durationMs / 1_000L
        val h = totalSec / 3_600L
        val m = (totalSec % 3_600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            "%d:%02d:%02d".format(Locale.US, h, m, s)
        } else {
            "%d:%02d".format(Locale.US, m, s)
        }
    }

    /** 格式化文件大小（KB / MB / GB） */
    fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(Locale.US, bytes / (1024.0 * 1024.0 * 1024.0))
            bytes >= 1024L * 1024L -> "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.0f KB".format(Locale.US, bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    /** 快速文件名启发式检测是否为动态照片（避免 3.5 万图库逐文件开流读 XMP 导致卡顿） */
    fun looksLikeMotionPhoto(displayName: String, isVideo: Boolean): Boolean {
        if (isVideo) return false
        val upper = displayName.uppercase(Locale.ROOT)
        return (upper.startsWith("MVIMG_") && (upper.endsWith(".JPG") || upper.endsWith(".JPEG"))) ||
            upper.endsWith(".MP.JPG") ||
            upper.endsWith(".MP.JPEG")
    }
}
