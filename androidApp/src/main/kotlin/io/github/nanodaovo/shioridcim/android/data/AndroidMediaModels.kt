package io.github.nanodaovo.shioridcim.android.data

import android.net.Uri
import kotlinx.serialization.Serializable

/**
 * ============================================================================
 * Android 端极简大相册核心数据模型（面向 3.5 万+ 图库的高效轻量设计）
 *
 * 【为什么采用轻量字段？】
 * 3.5 万张照片如果启动时全量跑 ExifInterface 解析，耗时超过 1 分钟且必爆内存；
 * 因此列表层仅从 MediaStore SQL 毫秒级读取索引字段，单图查看/精修或批量体检时
 * 再按需深度读取 EXIF 或 MP4 Box！
 * ============================================================================
 */

/** 单个媒体条目（MediaStore 轻量快照） */
data class AndroidMediaItem(
    /** MediaStore 唯一 ID */
    val id: Long,
    /** content://media/... 字符串（存为 String 便于纯 JVM 单元测试零依赖运行） */
    val contentUriString: String,
    /** 磁盘真实绝对路径（如 /storage/emulated/0/DCIM/Camera/IMG_20261130.jpg） */
    val filePath: String,
    /** 文件名 */
    val displayName: String,
    /** MIME 类型（如 image/jpeg、video/mp4、image/gif） */
    val mimeType: String,
    /** 是否为视频 */
    val isVideo: Boolean,
    /** 是否为 GIF 动图 */
    val isGif: Boolean,
    /** 快速文件名启发式判断是否为动态照片（如 MVIMG_*.jpg / *.MP.jpg） */
    val isMotionPhoto: Boolean,
    /** 文件大小（字节） */
    val sizeBytes: Long,
    /** 视频时长（毫秒，图片为 0） */
    val durationMs: Long,
    /** 宽度（像素） */
    val width: Int,
    /** 高度（像素） */
    val height: Int,
    /** MediaStore 记录的内嵌拍摄时间（毫秒，缺失时为 0） */
    val dateTakenMs: Long,
    /** 文件系统修改日期（秒，mtime） */
    val dateModifiedSec: Long,
    /** 所属实体目录的 MediaStore bucket_id */
    val bucketId: Long,
    /** 实体目录原名（如 Camera / WeiXin / Screenshots） */
    val bucketDisplayName: String,
    /** 相对路径（如 DCIM/Camera/、Pictures/WeiXin/） */
    val relativePath: String,
    /** Android 11+ MediaStore 系统标准收藏标记（IS_FAVORITE） */
    val isFavorite: Boolean = false,
    /** Android 11+ MediaStore 30 天系统回收站标记（IS_TRASHED） */
    val isTrashed: Boolean = false,
    /** Android MediaStore 入库时间戳（秒，DATE_ADDED，供微信/系统入库排序模式参考） */
    val dateAddedSec: Long = 0L,
) {
    /** 用于时间轴排序与年份滑块的有效时间戳（优先 dateTaken，缺失则回退 mtime） */
    val effectiveTimestampMs: Long
        get() = if (dateTakenMs > 0L) dateTakenMs else dateModifiedSec * 1_000L

    /** 根据当前选中的图库排序模式返回用于时间轴/浮动气泡展示的毫秒时间戳 */
    fun sortTimestampMs(mode: GallerySortMode): Long = when (mode) {
        GallerySortMode.CAPTURE_DESC, GallerySortMode.CAPTURE_ASC, GallerySortMode.NAME_ASC -> effectiveTimestampMs
        GallerySortMode.MODIFIED_DESC, GallerySortMode.MODIFIED_ASC ->
            if (dateModifiedSec > 0L) dateModifiedSec * 1_000L else dateAddedSec * 1_000L
        GallerySortMode.DATE_ADDED_DESC ->
            if (dateAddedSec > 0L) dateAddedSec * 1_000L else dateModifiedSec * 1_000L
    }

    /** 是否缺失内嵌拍摄时间（仅在用户开启可选「体检角标」时展示） */
    val hasMissingDateTaken: Boolean
        get() = dateTakenMs <= 0L

    /** 转为 Android Content URI（用于 Coil 加载与外部选图器直返原图） */
    fun toContentUri(): Uri = Uri.parse(contentUriString)
}

/**
 * 图库媒体排序模式（覆盖拍摄时间、文件修改时间、系统入库时间与文件名 6 种常用维度）
 */
@Serializable
enum class GallerySortMode(
    val titleZh: String,
    val shortLabelZh: String,
    val subtitleZh: String,
) {
    CAPTURE_DESC(
        titleZh = "拍摄时间（新 → 旧）",
        shortLabelZh = "拍摄降序",
        subtitleZh = "内嵌拍摄时间优先，缺失时回退文件修改时间",
    ),
    CAPTURE_ASC(
        titleZh = "拍摄时间（旧 → 新）",
        shortLabelZh = "拍摄升序",
        subtitleZh = "按拍摄时间由旧到新排列，老照片排在最前",
    ),
    MODIFIED_DESC(
        titleZh = "添加 / 修改时间（新 → 旧）",
        shortLabelZh = "添加降序",
        subtitleZh = "按文件修改时间 (mtime) 降序，与 QQ 选图顺序一致",
    ),
    MODIFIED_ASC(
        titleZh = "添加 / 修改时间（旧 → 新）",
        shortLabelZh = "添加升序",
        subtitleZh = "按文件修改时间 (mtime) 升序排列",
    ),
    DATE_ADDED_DESC(
        titleZh = "系统入库时间（新 → 旧）",
        shortLabelZh = "入库降序",
        subtitleZh = "按 Android MediaStore 入库顺序 (DATE_ADDED) 降序",
    ),
    NAME_ASC(
        titleZh = "文件名（A → Z）",
        shortLabelZh = "名称正序",
        subtitleZh = "按文件名升序排列，便于核对连拍与锚点序号",
    ),
}

/** 首页顶部高频刚需媒体分类（2 行可横向滑动，彻底摒弃回忆/人物/旅程/墙纸/创作等冗余干扰项！） */
enum class SmartCategory(val titleZh: String) {
    ALL("全部照片"),
    CAMERA("相机"),
    VIDEO("视频"),
    FAVORITES("收藏"),
    SCREENSHOTS("截屏录屏"),
    GIF("GIF 动图"),
    MOTION_PHOTO("动态照片"),
    TRASH("最近删除"),
}

/** 相册卡片聚合模型（忠实映射真实磁盘目录 + 无损自定义别名与置顶） */
data class AndroidAlbumSummary(
    val bucketId: Long,
    /** 真实文件夹名 */
    val realName: String,
    /** 展示名（若用户设置了自定义别名则优先显示别名，否则显示 realName） */
    val displayName: String,
    /** 真实磁盘相对路径（如 Pictures/WeiXin） */
    val relativePath: String,
    /** 该相册内的媒体总数 */
    val itemCount: Int,
    /** 封面缩略图 URI 字符串（取最新一张） */
    val coverUriString: String?,
    val coverMediaId: Long = 0L,
    val coverFilePath: String = "",
    val coverDateModifiedSec: Long = 0L,
    val coverIsVideo: Boolean = false,
    /** 是否被用户置顶 */
    val isPinned: Boolean,
    /** 是否被用户隐藏 */
    val isHidden: Boolean,
    /** 是否设置了自定义别名 */
    val hasCustomAlias: Boolean,
    /** 最新文件时间戳 */
    val latestTimestampMs: Long,
)

/** 右侧时间轴快速滑块的年份刻度锚点 */
data class YearAnchor(
    val year: Int,
    /** 该年份在当前已排序列表中的首条索引 */
    val firstIndex: Int,
    /** 在整个列表中的比例位置 [0f, 1f] */
    val fraction: Float,
)

/** 单图看图器 / EXIF 预览页的快速元数据摘要 */
data class AndroidQuickExifSummary(
    val captureTimeDisplay: String?,
    val fileModifiedDisplay: String,
    val cameraMakeModel: String?,
    val lensModel: String?,
    val exposureParams: String?,
    val gpsDisplay: String?,
    val isMotionPhotoWarning: Boolean,
    val isHeicReadOnly: Boolean,
    val rawDetails: List<Pair<String, String>>,
)
