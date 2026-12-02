package io.github.nanodaovo.shioridcim.android.engine

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.ui.parseAndroidDateTimeInput
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.domain.UndoFileSnapshot
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.core.engine.repair.TimestampResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

/** 单文件 EXIF 全量标签分组 */
enum class AndroidExifTagCategory(val labelZh: String) {
    ALL("全部"),
    TIME("时间"),
    LOCATION("地点"),
    CAMERA("设备与光学"),
    AUTHOR("作者与备注"),
    OTHER("文件与图像"),
}

/** 单条可视化元数据标签（value 保留原始键值用于编辑写回，displayValue 展示中文释义 + 原码） */
data class AndroidExifTagItem(
    val tagKey: String,
    val labelZh: String,
    val category: AndroidExifTagCategory,
    val value: String,
    val editable: Boolean,
    val displayValue: String = value,
)

/** 单文件 EXIF 编辑工作台完整文档快照 */
data class AndroidEditableExifDocument(
    val item: AndroidMediaItem,
    val kind: MediaKind,
    val canEditFullExif: Boolean,
    val canEditVideoTimeAndGps: Boolean,
    val isMotionPhoto: Boolean,
    val isHeicReadOnly: Boolean,
    val statusBadge: String,
    val warningBanner: String?,
    // 1. 时间与时区
    val captureTimeText: String,
    val tzOffsetText: String,
    val fileModifiedText: String,
    // 2. 拍摄地点
    val location: GeoLocation?,
    // 3. 相机与设备
    val make: String,
    val model: String,
    val lensMake: String,
    val lensModel: String,
    val software: String,
    val orientation: Int,
    // 4. 作者与备注
    val artist: String,
    val copyright: String,
    val imageDescription: String,
    val userComment: String,
    // 5. 全量标签（用于「全量标签」检索与逐项精修）
    val allTags: List<AndroidExifTagItem>,
    // 原始原始标签键值（用于精确生成时光机快照）
    val rawEditableSnapshot: Map<String, String>,
)

/** 单文件表单编辑补丁 */
data class AndroidExifEditRequest(
    val captureTimeText: String,
    val tzOffsetText: String,
    val syncFileMtime: Boolean,
    val newLocation: GeoLocation?,
    val clearLocation: Boolean,
    val make: String,
    val model: String,
    val lensMake: String,
    val lensModel: String,
    val software: String,
    val orientation: Int,
    val artist: String,
    val copyright: String,
    val imageDescription: String,
    val userComment: String,
    /** 来自「全量标签」页的额外单个标签改动（tagKey -> 新值，空串代表清除） */
    val extraTagOverrides: Map<String, String> = emptyMap(),
)

/** 写入结果（含生成的时光机快照） */
data class AndroidExifSaveResult(
    val success: Boolean,
    val message: String,
    val changedCount: Int,
    val undoRecord: UndoBatchRecord?,
)

/**
 * ============================================================================
 * Android 端单文件 EXIF / 视频元数据离线精修引擎（M3.3 核心）
 *
 * 零外部重型引擎：
 * - 图片 (`JPG / PNG / WebP / DNG`)：基于 Jetpack `ExifInterface` 全量读取、逐项修改与一键隐私脱敏；
 * - 视频 (`MP4 / MOV / M4V / 3GP`)：基于共享层 10ms `Mp4BoxPatcher` + 系统原生 `MediaExtractor/MediaMuxer`
 *   支持修改拍摄时间、写入/修改 GPS 与无损清除视频 GPS 隐私；
 * - 动态照片 (`MVIMG_*.jpg` / `MotionPhoto=1`)：严守防截断红线，避免破坏尾部 MP4 视频流；
 * - 时光机保护：每次精修与一键隐私脱敏前自动记录全部修改前原始标签快照，随时一键无损还原！
 * ============================================================================
 */
object AndroidExifEditorEngine {

    private val WRITABLE_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "dng")
    private val MP4_VIDEO_EXTS = setOf("mp4", "mov", "m4v", "3gp")
    private val HEIC_EXTS = setOf("heic", "heif")

    /** EXIF Orientation 常用方向选项 */
    val ORIENTATION_OPTIONS: List<Pair<Int, String>> = listOf(
        ExifInterface.ORIENTATION_NORMAL to "正常 (1)",
        ExifInterface.ORIENTATION_ROTATE_90 to "顺时针 90° (6)",
        ExifInterface.ORIENTATION_ROTATE_180 to "旋转 180° (3)",
        ExifInterface.ORIENTATION_ROTATE_270 to "逆时针 90° (8)",
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "水平翻转 (2)",
        ExifInterface.ORIENTATION_FLIP_VERTICAL to "垂直翻转 (4)",
    )

    /** TIFF 0x013C 拍摄设备主机名（如 Apple 的 "iPhone 16 Pro"），用安全字符串键访问避免不同版本常量差异 */
    const val TAG_HOST_COMPUTER: String = "HostComputer"

    /** 完整检视标准 EXIF 标签目录（键、中文释义 (标准英文名)、分组、是否支持在手机端直接改写） */
    private data class TagSpec(
        val key: String,
        val labelZh: String,
        val category: AndroidExifTagCategory,
        val editable: Boolean,
    )

    private val STANDARD_IMAGE_TAGS: List<TagSpec> = listOf(
        TagSpec(ExifInterface.TAG_DATETIME_ORIGINAL, "原始拍摄时间 (DateTimeOriginal)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_DATETIME_DIGITIZED, "数字化时间 (DateTimeDigitized)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_DATETIME, "内嵌修改时间 (DateTime)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "原始拍摄时区 (OffsetTimeOriginal)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, "数字化时区 (OffsetTimeDigitized)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_OFFSET_TIME, "修改时区 (OffsetTime)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, "拍摄亚秒 (SubSecTimeOriginal)", AndroidExifTagCategory.TIME, true),
        TagSpec(ExifInterface.TAG_SUBSEC_TIME_DIGITIZED, "数字化亚秒 (SubSecTimeDigitized)", AndroidExifTagCategory.TIME, true),

        TagSpec(ExifInterface.TAG_MAKE, "相机品牌 (Make)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_MODEL, "设备型号 (Model)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(TAG_HOST_COMPUTER, "拍摄主机 (HostComputer)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_LENS_MAKE, "镜头品牌 (LensMake)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_LENS_MODEL, "镜头型号 (LensModel)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_SOFTWARE, "处理软件 (Software)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_BODY_SERIAL_NUMBER, "机身序列号 (BodySerialNumber)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_LENS_SERIAL_NUMBER, "镜头序列号 (LensSerialNumber)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_CAMERA_OWNER_NAME, "相机所有者 (CameraOwnerName)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_F_NUMBER, "光圈值 (FNumber)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_APERTURE_VALUE, "光圈 APEX 值 (ApertureValue)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_EXPOSURE_TIME, "快门时间 (ExposureTime)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_SHUTTER_SPEED_VALUE, "快门 APEX 值 (ShutterSpeedValue)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "感光度 (ISOSpeedRatings)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_FOCAL_LENGTH, "实际焦距 (FocalLength)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "等效 35mm 焦距 (FocalLengthIn35mmFilm)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, "曝光补偿 (ExposureBiasValue)", AndroidExifTagCategory.CAMERA, true),
        TagSpec(ExifInterface.TAG_EXPOSURE_PROGRAM, "曝光程序 (ExposureProgram)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_EXPOSURE_MODE, "曝光模式 (ExposureMode)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_WHITE_BALANCE, "白平衡 (WhiteBalance)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_FLASH, "闪光灯 (Flash)", AndroidExifTagCategory.CAMERA, false),
        TagSpec(ExifInterface.TAG_METERING_MODE, "测光模式 (MeteringMode)", AndroidExifTagCategory.CAMERA, false),

        TagSpec(ExifInterface.TAG_ARTIST, "作者 (Artist)", AndroidExifTagCategory.AUTHOR, true),
        TagSpec(ExifInterface.TAG_COPYRIGHT, "版权声明 (Copyright)", AndroidExifTagCategory.AUTHOR, true),
        TagSpec(ExifInterface.TAG_IMAGE_DESCRIPTION, "图片描述 (ImageDescription)", AndroidExifTagCategory.AUTHOR, true),
        TagSpec(ExifInterface.TAG_USER_COMMENT, "用户备注 (UserComment)", AndroidExifTagCategory.AUTHOR, true),

        TagSpec(ExifInterface.TAG_ORIENTATION, "画面方向 (Orientation)", AndroidExifTagCategory.OTHER, true),
        TagSpec(ExifInterface.TAG_IMAGE_WIDTH, "图像宽度 (ImageWidth)", AndroidExifTagCategory.OTHER, false),
        TagSpec(ExifInterface.TAG_IMAGE_LENGTH, "图像高度 (ImageLength)", AndroidExifTagCategory.OTHER, false),
        TagSpec(ExifInterface.TAG_COLOR_SPACE, "色彩空间 (ColorSpace)", AndroidExifTagCategory.OTHER, false),

        TagSpec(ExifInterface.TAG_GPS_ALTITUDE, "GPS 海拔 (GPSAltitude)", AndroidExifTagCategory.LOCATION, false),
        TagSpec(ExifInterface.TAG_GPS_IMG_DIRECTION, "拍摄朝向 (GPSImgDirection)", AndroidExifTagCategory.LOCATION, false),
        TagSpec(ExifInterface.TAG_GPS_H_POSITIONING_ERROR, "GPS 定位误差 (GPSHPositioningError)", AndroidExifTagCategory.LOCATION, false),
        TagSpec(ExifInterface.TAG_GPS_DATESTAMP, "GPS 纯 UTC 日期 (GPSDateStamp)", AndroidExifTagCategory.LOCATION, false),
        TagSpec(ExifInterface.TAG_GPS_TIMESTAMP, "GPS 纯 UTC 时间 (GPSTimeStamp)", AndroidExifTagCategory.LOCATION, false),
        TagSpec(ExifInterface.TAG_GPS_PROCESSING_METHOD, "GPS 定位方式 (GPSProcessingMethod)", AndroidExifTagCategory.LOCATION, false),
    )

    /** 全部 GPS 相关原始标签键（用于彻底清除 GPS 定位/朝向/误差与时光机快照备份） */
    val ALL_GPS_TAG_KEYS: List<String> = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DEST_BEARING,
        ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
    )

    /** 一键隐私脱敏默认清理的设备与身份识别标签（含 HostComputer 与厂商私有 MakerNote） */
    val PRIVACY_IDENTITY_TAG_KEYS: List<String> = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        TAG_HOST_COMPUTER,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_MAKER_NOTE,
    )

    /** 1. 读取单个照片或视频的完整可编辑元数据文档 */
    suspend fun loadDocument(
        context: Context,
        item: AndroidMediaItem,
        defaultTzOffsetMinutes: Int,
    ): AndroidEditableExifDocument = withContext(Dispatchers.IO) {
        val file = File(item.filePath)
        val ext = item.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val kind = if (item.isVideo) MediaKind.VIDEO else MediaKind.IMAGE
        val mtimeMs = if (file.exists() && file.lastModified() > 0L) file.lastModified() else item.dateModifiedSec * 1_000L
        val mtimeDisplay = if (mtimeMs > 0L) {
            LocalDateTimeParts.fromUtcEpochSeconds(mtimeMs / 1_000L, defaultTzOffsetMinutes).toDisplayString()
        } else {
            ""
        }
        val defaultTzStr = LocalDateTimeParts.formatTzOffset(defaultTzOffsetMinutes)

        val tags = mutableListOf<AndroidExifTagItem>()
        tags += AndroidExifTagItem("File:Name", "文件名", AndroidExifTagCategory.OTHER, item.displayName, false)
        tags += AndroidExifTagItem("File:Path", "磁盘路径", AndroidExifTagCategory.OTHER, item.filePath.ifBlank { item.relativePath }, false)
        tags += AndroidExifTagItem("File:Size", "文件大小", AndroidExifTagCategory.OTHER, GalleryOrganizer.formatFileSize(item.sizeBytes), false)
        if (item.width > 0 && item.height > 0) {
            tags += AndroidExifTagItem("File:Resolution", "分辨率", AndroidExifTagCategory.OTHER, "${item.width} × ${item.height}", false)
        }
        if (mtimeDisplay.isNotEmpty()) {
            tags += AndroidExifTagItem("File:ModifyDate", "文件修改时间 (mtime)", AndroidExifTagCategory.TIME, mtimeDisplay, false)
        }

        // ==================== 视频路径 ====================
        if (kind == MediaKind.VIDEO) {
            val isMp4Like = ext in MP4_VIDEO_EXTS
            var captureText = ""
            var location: GeoLocation? = null

            if (item.durationMs > 0L) {
                tags += AndroidExifTagItem("Video:Duration", "视频时长", AndroidExifTagCategory.OTHER, GalleryOrganizer.formatVideoDuration(item.durationMs), false)
            }
            if (file.exists() && file.canRead() && isMp4Like) {
                runCatching {
                    FileRandomAccessByteStore(file, readOnly = true).use { store ->
                        val info = Mp4BoxPatcher.inspect(store)
                        info.appleCreationDateRaw?.let { raw ->
                            tags += AndroidExifTagItem("QuickTime:CreationDate", "Apple 拍摄时间 (Keys:CreationDate)", AndroidExifTagCategory.TIME, raw, false)
                            TimestampResolver.parseRawDateTime(raw)?.first?.let { captureText = it.toDisplayString() }
                        }
                        info.mvhdCreationUtcEpochSeconds?.let { utc ->
                            val localStr = LocalDateTimeParts.fromUtcEpochSeconds(utc, defaultTzOffsetMinutes).toDisplayString()
                            tags += AndroidExifTagItem("MP4:mvhd.creation_time", "容器创建时间 (mvhd)", AndroidExifTagCategory.TIME, localStr, false)
                            if (captureText.isEmpty()) captureText = localStr
                        }
                        info.mvhdModificationUtcEpochSeconds?.let { utc ->
                            val localStr = LocalDateTimeParts.fromUtcEpochSeconds(utc, defaultTzOffsetMinutes).toDisplayString()
                            tags += AndroidExifTagItem("MP4:mvhd.modification_time", "容器修改时间 (mvhd)", AndroidExifTagCategory.TIME, localStr, false)
                        }
                        info.location?.let { loc ->
                            location = loc
                            tags += AndroidExifTagItem(
                                "QuickTime:GPSCoordinates",
                                "视频 GPS (WGS-84 / ©xyz)",
                                AndroidExifTagCategory.LOCATION,
                                "%.6f, %.6f".format(Locale.US, loc.latitude, loc.longitude),
                                false,
                            )
                        }
                        info.encoderRaw?.let { enc ->
                            tags += AndroidExifTagItem("MP4:Encoder", "封装编码器 (Encoder)", AndroidExifTagCategory.CAMERA, enc, false)
                        }
                        info.descriptionRaw?.let { descStr ->
                            tags += AndroidExifTagItem("MP4:Description", "视频描述 (Description)", AndroidExifTagCategory.AUTHOR, descStr, false)
                        }
                        if (info.hasAppleContentIdentifier) {
                            tags += AndroidExifTagItem(
                                "QuickTime:ContentIdentifier",
                                "苹果实况标识 (ContentIdentifier)",
                                AndroidExifTagCategory.OTHER,
                                "已包含（Live Photo 绑定 ID）",
                                false,
                            )
                        }
                    }
                }
            }

            // 零外部依赖：使用系统原生 MediaExtractor 深度读取视频/音频轨道编码、帧率、码率、HDR 色彩标准与声道规格！
            var hasVideoBitrate = false
            var hasVideoFps = false
            if (file.exists() && file.canRead()) {
                runCatching {
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(file.absolutePath)
                        var foundVideoTrack = false
                        var foundAudioTrack = false
                        for (trackIdx in 0 until extractor.trackCount) {
                            val fmt = extractor.getTrackFormat(trackIdx)
                            val mime = runCatching { fmt.getString(MediaFormat.KEY_MIME) }.getOrNull().orEmpty()
                            if (mime.startsWith("video/") && !foundVideoTrack) {
                                foundVideoTrack = true
                                tags += AndroidExifTagItem(
                                    "Video:Codec",
                                    "视频编码 (VideoCodec)",
                                    AndroidExifTagCategory.CAMERA,
                                    mime,
                                    false,
                                    displayValue = formatVideoCodecLabel(mime),
                                )
                                val fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                                    ?: runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
                                if (fps != null && fps > 0f) {
                                    hasVideoFps = true
                                    val fpsText = if (fps % 1f == 0f) "${fps.toInt()} fps" else "%.2f fps".format(Locale.US, fps)
                                    tags += AndroidExifTagItem("Video:FrameRate", "视频帧率 (VideoFrameRate)", AndroidExifTagCategory.CAMERA, fpsText, false)
                                }
                                val vBitrate = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() else null
                                }.getOrNull()
                                if (vBitrate != null && vBitrate > 0L) {
                                    hasVideoBitrate = true
                                    tags += AndroidExifTagItem("Video:Bitrate", "视频码率 (Bitrate)", AndroidExifTagCategory.CAMERA, formatBitrateLabel(vBitrate), false)
                                }
                                val colorStd = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_COLOR_STANDARD)) fmt.getInteger(MediaFormat.KEY_COLOR_STANDARD) else null
                                }.getOrNull()
                                val colorTransfer = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else null
                                }.getOrNull()
                                formatVideoColorSpec(colorStd, colorTransfer)?.let { colorLabel ->
                                    tags += AndroidExifTagItem("Video:ColorStandard", "色彩与动态范围 (ColorStandard)", AndroidExifTagCategory.OTHER, colorLabel, false)
                                }
                            } else if (mime.startsWith("audio/") && !foundAudioTrack) {
                                foundAudioTrack = true
                                tags += AndroidExifTagItem(
                                    "Audio:Codec",
                                    "音频编码 (AudioCodec)",
                                    AndroidExifTagCategory.CAMERA,
                                    mime,
                                    false,
                                    displayValue = formatAudioCodecLabel(mime),
                                )
                                val sampleRate = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else null
                                }.getOrNull()
                                if (sampleRate != null && sampleRate > 0) {
                                    tags += AndroidExifTagItem("Audio:SampleRate", "音频采样率 (AudioSampleRate)", AndroidExifTagCategory.CAMERA, "$sampleRate Hz", false)
                                }
                                val channels = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else null
                                }.getOrNull()
                                if (channels != null && channels > 0) {
                                    val chLabel = when (channels) {
                                        1 -> "1 声道（单声道）"
                                        2 -> "2 声道（立体声）"
                                        else -> "$channels 声道"
                                    }
                                    tags += AndroidExifTagItem("Audio:Channels", "音频声道 (AudioChannels)", AndroidExifTagCategory.CAMERA, chLabel, false)
                                }
                                val aBitrate = runCatching {
                                    if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() else null
                                }.getOrNull()
                                if (aBitrate != null && aBitrate > 0L) {
                                    tags += AndroidExifTagItem("Audio:Bitrate", "音频码率 (AudioBitrate)", AndroidExifTagCategory.CAMERA, formatBitrateLabel(aBitrate), false)
                                }
                            }
                        }
                    } finally {
                        extractor.release()
                    }
                }
                // 补充画面旋转角以及兜底码率/帧率
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(file.absolutePath)
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.let { rot ->
                            tags += AndroidExifTagItem("Video:Rotation", "画面旋转角 (Rotation)", AndroidExifTagCategory.OTHER, "${rot}°", false)
                        }
                        if (!hasVideoBitrate) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.takeIf { it > 0L }?.let { br ->
                                tags += AndroidExifTagItem("Video:Bitrate", "总码率 (AvgBitrate)", AndroidExifTagCategory.CAMERA, formatBitrateLabel(br), false)
                            }
                        }
                        if (!hasVideoFps) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.let { fps ->
                                tags += AndroidExifTagItem("Video:FrameRate", "采集帧率 (CaptureFrameRate)", AndroidExifTagCategory.CAMERA, "$fps fps", false)
                            }
                        }
                    } finally {
                        mmr.release()
                    }
                }
            }

            val canEditVideo = isMp4Like && file.exists() && file.canWrite()
            return@withContext AndroidEditableExifDocument(
                item = item,
                kind = MediaKind.VIDEO,
                canEditFullExif = false,
                canEditVideoTimeAndGps = canEditVideo,
                isMotionPhoto = false,
                isHeicReadOnly = false,
                statusBadge = if (isMp4Like) "视频：支持 10ms 改时间与无损写/清 GPS" else "只读视频格式",
                warningBanner = if (!isMp4Like) {
                    "当前视频封装格式 (.$ext) 暂不支持在手机端原位修改容器元数据，建议在电脑端使用 ExifTool 编辑。"
                } else {
                    null
                },
                captureTimeText = captureText,
                tzOffsetText = defaultTzStr,
                fileModifiedText = mtimeDisplay,
                location = location,
                make = "",
                model = "",
                lensMake = "",
                lensModel = "",
                software = "",
                orientation = ExifInterface.ORIENTATION_NORMAL,
                artist = "",
                copyright = "",
                imageDescription = "",
                userComment = "",
                allTags = tags,
                rawEditableSnapshot = emptyMap(),
            )
        }

        // ==================== 图片路径 ====================
        val isHeic = ext in HEIC_EXTS || item.mimeType.contains("heic", true) || item.mimeType.contains("heif", true)
        val exif = openExifForRead(context, item)
        var isMotionPhoto = item.isMotionPhoto
        val rawSnapshot = linkedMapOf<String, String>()

        var captureText = ""
        var tzText = defaultTzStr
        var location: GeoLocation? = null
        var make = ""
        var model = ""
        var lensMake = ""
        var lensModel = ""
        var software = ""
        var orientation = ExifInterface.ORIENTATION_NORMAL
        var artist = ""
        var copyright = ""
        var desc = ""
        var comment = ""

        if (exif != null) {
            val xmpStr = exif.getAttribute(ExifInterface.TAG_XMP).orEmpty()
            if (xmpStr.contains("MotionPhoto=\"1\"") || xmpStr.contains("MicroVideo=\"1\"")) {
                isMotionPhoto = true
            }

            val dtoRaw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            captureText = TimestampResolver.parseRawDateTime(dtoRaw)?.first?.toDisplayString() ?: dtoRaw.orEmpty()
            tzText = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)?.takeIf { it.isNotBlank() } ?: defaultTzStr

            exif.latLong?.let { arr ->
                val alt = exif.getAltitude(Double.NaN).takeIf { !it.isNaN() }
                location = GeoLocation(arr[0], arr[1], alt).takeIf { it.isValid() }
                location?.let { loc ->
                    val altPart = loc.altitude?.let { " · 海拔 %.1fm".format(Locale.US, it) } ?: ""
                    tags += AndroidExifTagItem(
                        "GPS:LatLong",
                        "GPS 经纬度 (WGS-84)",
                        AndroidExifTagCategory.LOCATION,
                        "%.6f, %.6f$altPart".format(Locale.US, loc.latitude, loc.longitude),
                        false,
                    )
                }
            }

            make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty()
            model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty()
            lensMake = exif.getAttribute(ExifInterface.TAG_LENS_MAKE).orEmpty()
            lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL).orEmpty()
            software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty()
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            artist = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty()
            copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty()
            desc = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty()
            comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty()

            val canWriteTags = !isMotionPhoto && !isHeic && ext in WRITABLE_IMAGE_EXTS && file.exists() && file.canWrite()
            STANDARD_IMAGE_TAGS.forEach { spec ->
                val rawVal = runCatching { exif.getAttribute(spec.key) }.getOrNull().orEmpty()
                if (spec.editable) {
                    rawSnapshot[spec.key] = rawVal
                }
                if (rawVal.isNotEmpty()) {
                    tags += AndroidExifTagItem(
                        tagKey = spec.key,
                        labelZh = spec.labelZh,
                        category = spec.category,
                        value = rawVal,
                        editable = canWriteTags && spec.editable,
                        displayValue = formatExifTagDisplayValue(spec.key, rawVal),
                    )
                }
            }
            if (runCatching { exif.hasAttribute(ExifInterface.TAG_MAKER_NOTE) }.getOrDefault(false)) {
                tags += AndroidExifTagItem(
                    tagKey = ExifInterface.TAG_MAKER_NOTE,
                    labelZh = "厂商私有块 (MakerNote)",
                    category = AndroidExifTagCategory.CAMERA,
                    value = "present",
                    editable = false,
                    displayValue = "已包含（含设备/实况 UUID，可一键隐私脱敏清除）",
                )
            }
            ALL_GPS_TAG_KEYS.forEach { k ->
                rawSnapshot[k] = runCatching { exif.getAttribute(k) }.getOrNull().orEmpty()
            }
        }

        // 零依赖轻量提取 JPEG APP2 色彩配置文件单行摘要（如 Display P3 / sRGB IEC61966-2.1），过滤 20+ 行 ICC 矩阵噪音！
        if ((ext == "jpg" || ext == "jpeg") && file.exists() && file.canRead()) {
            extractJpegIccProfileName(file)?.let { iccName ->
                tags += AndroidExifTagItem(
                    tagKey = "ICC:ProfileDescription",
                    labelZh = "色彩配置文件 (ICC_Profile)",
                    category = AndroidExifTagCategory.OTHER,
                    value = iccName,
                    editable = false,
                )
            }
        }

        val writableFullExif = !isMotionPhoto && !isHeic && ext in WRITABLE_IMAGE_EXTS && file.exists() && file.canWrite()
        val badge = when {
            isMotionPhoto -> "动态照片保护模式（仅可同步修改时间）"
            isHeic -> "HEIC 只读 EXIF（可同步 mtime 与相册日期）"
            writableFullExif -> "可完整原位编辑 EXIF (${ext.uppercase(Locale.ROOT)})"
            !file.canWrite() -> "只读模式（需「所有文件访问」权限）"
            else -> "只读格式 (${ext.uppercase(Locale.ROOT)})"
        }
        val warning = when {
            isMotionPhoto -> "检测到动态照片（含尾部 MP4 视频流）：为防止 Android ExifInterface 截断动态视频，已锁定 EXIF 改写，仅允许安全同步文件修改时间与相册日期。"
            isHeic -> "受 Android 官方 ExifInterface 限制，手机端仅支持读取 HEIC 内嵌 EXIF（但仍可安全同步文件修改时间与相册日期）；全量改写 HEIC 请在电脑端操作。"
            !file.canWrite() -> "当前为只读权限，无法写盘保存。请前往设置授予「所有文件访问权限」。"
            ext !in WRITABLE_IMAGE_EXTS -> "格式 .$ext 暂不支持通过 Jetpack ExifInterface 原地写回 EXIF。"
            else -> null
        }

        AndroidEditableExifDocument(
            item = item,
            kind = MediaKind.IMAGE,
            canEditFullExif = writableFullExif,
            canEditVideoTimeAndGps = false,
            isMotionPhoto = isMotionPhoto,
            isHeicReadOnly = isHeic,
            statusBadge = badge,
            warningBanner = warning,
            captureTimeText = captureText,
            tzOffsetText = tzText,
            fileModifiedText = mtimeDisplay,
            location = location,
            make = make,
            model = model,
            lensMake = lensMake,
            lensModel = lensModel,
            software = software,
            orientation = orientation,
            artist = artist,
            copyright = copyright,
            imageDescription = desc,
            userComment = comment,
            allTags = tags,
            rawEditableSnapshot = rawSnapshot,
        )
    }

    /** 2. 保存单文件精修修改（写盘 + 留存完整时光机快照 + 零误删刷新 MediaStore） */
    suspend fun saveEdits(
        context: Context,
        doc: AndroidEditableExifDocument,
        req: AndroidExifEditRequest,
        defaultTzOffsetMinutes: Int,
        undoManager: AndroidUndoManager,
    ): AndroidExifSaveResult = withContext(Dispatchers.IO) {
        val file = File(doc.item.filePath)
        if (!file.exists() || !file.canWrite()) {
            return@withContext AndroidExifSaveResult(false, "无写入权限或文件已不存在", 0, null)
        }

        val tzMinutes = parseTzOffsetMinutesOrDefault(req.tzOffsetText, defaultTzOffsetMinutes)
        val tzStr = LocalDateTimeParts.formatTzOffset(tzMinutes)
        val origCapture = parseAndroidDateTimeInput(doc.captureTimeText)
        val origMtime = if (file.lastModified() > 0L) {
            LocalDateTimeParts.fromUtcEpochSeconds(file.lastModified() / 1_000L, tzMinutes)
        } else {
            parseAndroidDateTimeInput(doc.fileModifiedText)
        }

        val parsedNewTime = if (req.captureTimeText.isBlank()) {
            null
        } else {
            parseAndroidDateTimeInput(req.captureTimeText)
                ?: return@withContext AndroidExifSaveResult(false, "拍摄时间格式有误，请使用 YYYY-MM-DD HH:mm:ss", 0, null)
        }

        // ==================== 视频保存路径 ====================
        if (doc.kind == MediaKind.VIDEO) {
            if (!doc.canEditVideoTimeAndGps) {
                return@withContext AndroidExifSaveResult(false, doc.warningBanner ?: "该视频格式暂不支持写入", 0, null)
            }
            val timeChanged = parsedNewTime != null && parsedNewTime != origCapture
            val targetLoc: GeoLocation? = when {
                req.clearLocation -> null
                req.newLocation != null -> req.newLocation
                else -> doc.location
            }
            val gpsChanged = targetLoc != doc.location

            if (!timeChanged && !gpsChanged) {
                return@withContext AndroidExifSaveResult(true, "未检测到任何需要写入的改动", 0, null)
            }

            val timeToWrite = parsedNewTime ?: origCapture ?: origMtime
            val (ok, msg) = if (gpsChanged) {
                val res = AndroidMetadataWriter.remuxVideoWithLocationAtomic(
                    sourceFile = file,
                    location = targetLoc,
                    captureTime = timeToWrite,
                    tzOffsetMinutes = tzMinutes,
                )
                if (res.first && req.syncFileMtime && timeToWrite != null) {
                    file.setLastModified(timeToWrite.toUtcEpochMillis(tzMinutes))
                }
                res.first to if (res.first) {
                    if (targetLoc == null) "已无损清除视频 GPS 并保留原画质" else "已无损更新视频时间与 GPS"
                } else {
                    res.second
                }
            } else {
                AndroidMetadataWriter.applySingleFile(
                    file = file,
                    kind = MediaKind.VIDEO,
                    newTime = parsedNewTime,
                    tzOffsetMinutes = tzMinutes,
                    newLocation = null,
                    fallbackTimeForMuxer = origCapture ?: origMtime,
                )
            }

            if (!ok) return@withContext AndroidExifSaveResult(false, msg, 0, null)

            if (!req.syncFileMtime && origMtime != null) {
                file.setLastModified(origMtime.toUtcEpochMillis(tzMinutes))
            }

            AndroidMediaStoreRefresher.refreshBatch(
                context = context,
                items = listOf(
                    AndroidMediaStoreRefresher.RefreshTarget(
                        file = file,
                        isVideo = true,
                        targetTime = timeToWrite,
                        tzOffsetMinutes = tzMinutes,
                        fallbackMtime = origMtime,
                    )
                ),
            )

            val snap = UndoFileSnapshot(
                filePath = file.absolutePath,
                fileName = file.name,
                kind = MediaKind.VIDEO,
                originalCaptureTime = origCapture,
                originalFileModifiedTime = origMtime,
                originalLocation = doc.location,
                appliedNewTime = timeToWrite,
                appliedNewLocation = targetLoc,
                tzOffsetMinutes = tzMinutes,
            )
            val record = buildUndoRecord("单文件 EXIF 编辑（视频）", file, snap)
            undoManager.appendRecord(record)
            val changes = (if (timeChanged) 1 else 0) + (if (gpsChanged) 1 else 0)
            return@withContext AndroidExifSaveResult(true, msg, changes, record)
        }

        // ==================== 动态照片 / HEIC 降级仅同步日期路径 ====================
        if (!doc.canEditFullExif) {
            if (parsedNewTime != null && parsedNewTime != origCapture) {
                val touched = file.setLastModified(parsedNewTime.toUtcEpochMillis(tzMinutes))
                if (!touched) return@withContext AndroidExifSaveResult(false, "同步修改时间失败", 0, null)
                AndroidMediaStoreRefresher.refreshBatch(
                    context = context,
                    items = listOf(AndroidMediaStoreRefresher.RefreshTarget(file, false, parsedNewTime, tzMinutes)),
                    )
                val snap = UndoFileSnapshot(
                    filePath = file.absolutePath,
                    fileName = file.name,
                    kind = MediaKind.IMAGE,
                    originalCaptureTime = origCapture,
                    originalFileModifiedTime = origMtime,
                    originalLocation = doc.location,
                    appliedNewTime = parsedNewTime,
                    appliedNewLocation = doc.location,
                    tzOffsetMinutes = tzMinutes,
                )
                val record = buildUndoRecord("单图修改时间同步", file, snap)
                undoManager.appendRecord(record)
                return@withContext AndroidExifSaveResult(true, "已安全同步文件修改时间与相册日期（保护原图内嵌数据）", 1, record)
            }
            return@withContext AndroidExifSaveResult(false, doc.warningBanner ?: "该图片当前不可改写 EXIF", 0, null)
        }

        // ==================== 图片完整 EXIF 写入路径 ====================
        return@withContext try {
            val exif = ExifInterface(file)
            val beforeTags = linkedMapOf<String, String>()
            val afterTags = linkedMapOf<String, String>()

            fun applyStringTag(key: String, newValue: String) {
                val oldVal = runCatching { exif.getAttribute(key) }.getOrNull().orEmpty()
                val cleanNew = newValue.trim()
                if (oldVal != cleanNew) {
                    beforeTags.putIfAbsent(key, oldVal)
                    afterTags[key] = cleanNew
                    runCatching { exif.setAttribute(key, cleanNew.ifEmpty { null }) }
                }
            }

            // 1. 时间与时区（同步更新纯 UTC GPSDateStamp / GPSTimeStamp，若原照片已存在且未清除 GPS）
            if (req.captureTimeText.isBlank() && doc.captureTimeText.isNotBlank()) {
                listOf(
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                    ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
                    ExifInterface.TAG_OFFSET_TIME,
                ).forEach { applyStringTag(it, "") }
            } else if (parsedNewTime != null) {
                val exifTimeStr = parsedNewTime.toExifString()
                if (parsedNewTime != origCapture || req.tzOffsetText.trim() != doc.tzOffsetText.trim()) {
                    applyStringTag(ExifInterface.TAG_DATETIME_ORIGINAL, exifTimeStr)
                    applyStringTag(ExifInterface.TAG_DATETIME_DIGITIZED, exifTimeStr)
                    applyStringTag(ExifInterface.TAG_DATETIME, exifTimeStr)
                    applyStringTag(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, tzStr)
                    applyStringTag(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, tzStr)
                    applyStringTag(ExifInterface.TAG_OFFSET_TIME, tzStr)
                    val hasExistingGpsTs = !exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP).isNullOrBlank() ||
                        !exif.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP).isNullOrBlank()
                    if (hasExistingGpsTs && !req.clearLocation) {
                        applyStringTag(ExifInterface.TAG_GPS_DATESTAMP, parsedNewTime.toUtcGpsDateStamp(tzMinutes))
                        applyStringTag(ExifInterface.TAG_GPS_TIMESTAMP, parsedNewTime.toUtcGpsTimeStamp(tzMinutes))
                    }
                }
            }

            // 2. GPS
            val finalLoc: GeoLocation? = when {
                req.clearLocation -> null
                req.newLocation != null -> req.newLocation
                else -> doc.location
            }
            val gpsChanged = finalLoc != doc.location
            if (gpsChanged) {
                ALL_GPS_TAG_KEYS.forEach { k ->
                    beforeTags.putIfAbsent(k, runCatching { exif.getAttribute(k) }.getOrNull().orEmpty())
                }
                if (finalLoc == null) {
                    ALL_GPS_TAG_KEYS.forEach { k ->
                        runCatching { exif.setAttribute(k, null) }
                        afterTags[k] = ""
                    }
                } else {
                    exif.setLatLong(finalLoc.latitude, finalLoc.longitude)
                    val altVal = finalLoc.altitude
                    if (altVal != null) {
                        exif.setAltitude(altVal)
                    } else {
                        exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
                        exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null)
                    }
                    ALL_GPS_TAG_KEYS.forEach { k ->
                        afterTags[k] = runCatching { exif.getAttribute(k) }.getOrNull().orEmpty()
                    }
                }
            }

            // 3. 相机与设备
            applyStringTag(ExifInterface.TAG_MAKE, req.make)
            applyStringTag(ExifInterface.TAG_MODEL, req.model)
            applyStringTag(ExifInterface.TAG_LENS_MAKE, req.lensMake)
            applyStringTag(ExifInterface.TAG_LENS_MODEL, req.lensModel)
            applyStringTag(ExifInterface.TAG_SOFTWARE, req.software)
            if (req.orientation != doc.orientation) {
                applyStringTag(ExifInterface.TAG_ORIENTATION, req.orientation.toString())
            }

            // 4. 作者、版权与备注
            applyStringTag(ExifInterface.TAG_ARTIST, req.artist)
            applyStringTag(ExifInterface.TAG_COPYRIGHT, req.copyright)
            applyStringTag(ExifInterface.TAG_IMAGE_DESCRIPTION, req.imageDescription)
            applyStringTag(ExifInterface.TAG_USER_COMMENT, req.userComment)

            // 5. 「全量标签」页里的单标签覆盖修改
            req.extraTagOverrides.forEach { (k, v) ->
                applyStringTag(k, v)
            }

            if (beforeTags.isEmpty()) {
                return@withContext AndroidExifSaveResult(true, "未检测到任何修改", 0, null)
            }

            exif.saveAttributes()

            // 同步或保持文件 mtime
            val mtimeToSet = if (req.syncFileMtime && parsedNewTime != null) {
                parsedNewTime
            } else {
                origMtime
            }
            if (mtimeToSet != null) {
                file.setLastModified(mtimeToSet.toUtcEpochMillis(tzMinutes))
            }

            AndroidMediaStoreRefresher.refreshBatch(
                context = context,
                items = listOf(
                    AndroidMediaStoreRefresher.RefreshTarget(
                        file = file,
                        isVideo = false,
                        targetTime = parsedNewTime ?: origCapture ?: origMtime,
                        tzOffsetMinutes = tzMinutes,
                    )
                ),
            )

            val snap = UndoFileSnapshot(
                filePath = file.absolutePath,
                fileName = file.name,
                kind = MediaKind.IMAGE,
                originalCaptureTime = origCapture,
                originalFileModifiedTime = origMtime,
                originalLocation = doc.location,
                appliedNewTime = parsedNewTime ?: origCapture,
                appliedNewLocation = finalLoc,
                tzOffsetMinutes = tzMinutes,
                originalRawTags = beforeTags,
                appliedRawTags = afterTags,
            )
            val record = buildUndoRecord("单图 EXIF 编辑", file, snap)
            undoManager.appendRecord(record)

            AndroidExifSaveResult(
                success = true,
                message = "已保存 ${beforeTags.size} 项 EXIF 更改并留存时光机快照",
                changedCount = beforeTags.size,
                undoRecord = record,
            )
        } catch (e: Exception) {
            AndroidExifSaveResult(false, "保存 EXIF 失败: ${e.message ?: e.javaClass.simpleName}", 0, null)
        }
    }

    /** 3. 一键隐私脱敏（清除 GPS + 相机/设备序列号/作者备注，可选是否清除拍摄时间，全程可由时光机一键还原！） */
    suspend fun scrubPrivacy(
        context: Context,
        doc: AndroidEditableExifDocument,
        alsoStripCaptureTime: Boolean,
        defaultTzOffsetMinutes: Int,
        undoManager: AndroidUndoManager,
    ): AndroidExifSaveResult = withContext(Dispatchers.IO) {
        val file = File(doc.item.filePath)
        if (!file.exists() || !file.canWrite()) {
            return@withContext AndroidExifSaveResult(false, "无写入权限或文件已不存在", 0, null)
        }
        val tzMinutes = parseTzOffsetMinutesOrDefault(doc.tzOffsetText, defaultTzOffsetMinutes)
        val origCapture = parseAndroidDateTimeInput(doc.captureTimeText)
        val origMtime = if (file.lastModified() > 0L) {
            LocalDateTimeParts.fromUtcEpochSeconds(file.lastModified() / 1_000L, tzMinutes)
        } else {
            parseAndroidDateTimeInput(doc.fileModifiedText)
        }

        // 视频一键隐私脱敏 -> 无损清除 GPS (`©xyz`)
        if (doc.kind == MediaKind.VIDEO) {
            if (!doc.canEditVideoTimeAndGps) {
                return@withContext AndroidExifSaveResult(false, doc.warningBanner ?: "该视频暂不支持清除隐私信息", 0, null)
            }
            if (doc.location == null) {
                return@withContext AndroidExifSaveResult(true, "该视频已不含 GPS 位置信息，无需清理", 0, null)
            }
            val keepTime = if (alsoStripCaptureTime) null else (origCapture ?: origMtime)
            val (ok, msg) = AndroidMetadataWriter.remuxVideoWithLocationAtomic(
                sourceFile = file,
                location = null,
                captureTime = keepTime,
                tzOffsetMinutes = tzMinutes,
            )
            if (!ok) return@withContext AndroidExifSaveResult(false, msg, 0, null)
            if (origMtime != null) file.setLastModified(origMtime.toUtcEpochMillis(tzMinutes))
            AndroidMediaStoreRefresher.refreshBatch(
                context = context,
                items = listOf(AndroidMediaStoreRefresher.RefreshTarget(file, true, keepTime ?: origMtime, tzMinutes)),
            )
            val snap = UndoFileSnapshot(
                filePath = file.absolutePath,
                fileName = file.name,
                kind = MediaKind.VIDEO,
                originalCaptureTime = origCapture,
                originalFileModifiedTime = origMtime,
                originalLocation = doc.location,
                appliedNewTime = keepTime,
                appliedNewLocation = null,
                tzOffsetMinutes = tzMinutes,
            )
            val record = buildUndoRecord("视频一键隐私脱敏（清除 GPS）", file, snap)
            undoManager.appendRecord(record)
            return@withContext AndroidExifSaveResult(true, "已无损清除视频 GPS 位置信息并留存时光机快照", 1, record)
        }

        // 图片一键隐私脱敏
        if (!doc.canEditFullExif) {
            return@withContext AndroidExifSaveResult(false, doc.warningBanner ?: "当前图片不支持原地抹除 EXIF", 0, null)
        }

        return@withContext try {
            val exif = ExifInterface(file)
            val keysToClear = mutableListOf<String>()
            keysToClear += ALL_GPS_TAG_KEYS
            keysToClear += PRIVACY_IDENTITY_TAG_KEYS
            if (alsoStripCaptureTime) {
                keysToClear += listOf(
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                    ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
                    ExifInterface.TAG_OFFSET_TIME,
                    ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
                    ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
                )
            }

            val beforeTags = linkedMapOf<String, String>()
            val afterTags = linkedMapOf<String, String>()
            var clearedMakerNote = false
            keysToClear.distinct().forEach { key ->
                if (key == ExifInterface.TAG_MAKER_NOTE) {
                    // MakerNote 为二进制厂商私有块（含苹果 ContentIdentifier / PhotoIdentifier），单独安全剥离避免污染文本 JSON 快照
                    if (runCatching { exif.hasAttribute(ExifInterface.TAG_MAKER_NOTE) }.getOrDefault(false)) {
                        runCatching { exif.setAttribute(ExifInterface.TAG_MAKER_NOTE, null) }
                        clearedMakerNote = true
                    }
                    return@forEach
                }
                val oldVal = runCatching { exif.getAttribute(key) }.getOrNull().orEmpty()
                if (oldVal.isNotEmpty()) {
                    beforeTags[key] = oldVal
                    afterTags[key] = ""
                    runCatching { exif.setAttribute(key, null) }
                }
            }

            val totalCleared = beforeTags.size + if (clearedMakerNote) 1 else 0
            if (totalCleared == 0) {
                return@withContext AndroidExifSaveResult(true, "该图片已不含 GPS / 设备 / 厂商私有块等敏感 EXIF 信息", 0, null)
            }

            exif.saveAttributes()
            if (origMtime != null) {
                file.setLastModified(origMtime.toUtcEpochMillis(tzMinutes))
            }

            AndroidMediaStoreRefresher.refreshBatch(
                context = context,
                items = listOf(AndroidMediaStoreRefresher.RefreshTarget(file, false, if (alsoStripCaptureTime) null else origCapture, tzMinutes)),
            )

            val snap = UndoFileSnapshot(
                filePath = file.absolutePath,
                fileName = file.name,
                kind = MediaKind.IMAGE,
                originalCaptureTime = origCapture,
                originalFileModifiedTime = origMtime,
                originalLocation = doc.location,
                appliedNewTime = if (alsoStripCaptureTime) null else origCapture,
                appliedNewLocation = null,
                tzOffsetMinutes = tzMinutes,
                originalRawTags = beforeTags,
                appliedRawTags = afterTags,
            )
            val record = buildUndoRecord("EXIF 一键隐私脱敏", file, snap)
            undoManager.appendRecord(record)

            val makerNoteSuffix = if (clearedMakerNote) "（含厂商 MakerNote 私有块）" else ""
            AndroidExifSaveResult(
                success = true,
                message = "已清除 $totalCleared 项敏感隐私标签$makerNoteSuffix（常规标签可在时光机一键还原）",
                changedCount = totalCleared,
                undoRecord = record,
            )
        } catch (e: Exception) {
            AndroidExifSaveResult(false, "隐私脱敏失败: ${e.message ?: e.javaClass.simpleName}", 0, null)
        }
    }

    /** 4. 供时光机调用：精准恢复单图原始 EXIF 标签快照 */
    fun restoreImageRawTags(
        file: File,
        snapshot: UndoFileSnapshot,
    ): Pair<Boolean, String> {
        if (!file.exists() || !file.canWrite()) return false to "文件不存在或无写入权限"
        return try {
            val exif = ExifInterface(file)
            snapshot.originalRawTags.forEach { (key, oldVal) ->
                if (key == ExifInterface.TAG_MAKER_NOTE) return@forEach
                runCatching { exif.setAttribute(key, oldVal.ifEmpty { null }) }
            }
            // 若原图有 GPS 且标签表未完整还原坐标，再兜底写入一次标准 latLong
            val origLoc = snapshot.originalLocation
            if (origLoc != null && exif.latLong == null) {
                exif.setLatLong(origLoc.latitude, origLoc.longitude)
                origLoc.altitude?.let { exif.setAltitude(it) }
            }
            exif.saveAttributes()
            snapshot.originalFileModifiedTime?.let { mtime ->
                file.setLastModified(mtime.toUtcEpochMillis(snapshot.tzOffsetMinutes))
            }
            true to "已还原 ${snapshot.originalRawTags.size} 项原始 EXIF 标签"
        } catch (e: Exception) {
            false to "还原 EXIF 标签失败: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    /**
     * 将常见 EXIF 原始数值枚举 / 分数翻译为“中文释义 (原始码)”友好展示字符串，
     * 仅用于界面展示，不改变编辑与写盘时的原始标准键值！
     */
    fun formatExifTagDisplayValue(key: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when (key) {
            ExifInterface.TAG_ORIENTATION -> when (trimmed.toIntOrNull()) {
                1 -> "水平正常 (1)"
                2 -> "水平翻转 (2)"
                3 -> "旋转 180° (3)"
                4 -> "垂直翻转 (4)"
                5 -> "转置 (5)"
                6 -> "顺时针 90° (6)"
                7 -> "横向转置 (7)"
                8 -> "逆时针 90° (8)"
                else -> trimmed
            }

            ExifInterface.TAG_WHITE_BALANCE -> when (trimmed.toIntOrNull()) {
                0 -> "自动白平衡 (0)"
                1 -> "手动白平衡 (1)"
                else -> trimmed
            }

            ExifInterface.TAG_EXPOSURE_MODE -> when (trimmed.toIntOrNull()) {
                0 -> "自动曝光 (0)"
                1 -> "手动曝光 (1)"
                2 -> "自动包围曝光 (2)"
                else -> trimmed
            }

            ExifInterface.TAG_EXPOSURE_PROGRAM -> when (trimmed.toIntOrNull()) {
                0 -> "未定义 (0)"
                1 -> "手动模式 M (1)"
                2 -> "程序自动 AE (2)"
                3 -> "光圈优先 A/Av (3)"
                4 -> "快门优先 S/Tv (4)"
                5 -> "创意模式 (5)"
                6 -> "运动模式 (6)"
                7 -> "人像模式 (7)"
                8 -> "风景模式 (8)"
                else -> trimmed
            }

            ExifInterface.TAG_METERING_MODE -> when (trimmed.toIntOrNull()) {
                0 -> "未知 (0)"
                1 -> "平均测光 (1)"
                2 -> "中央重点测光 (2)"
                3 -> "点测光 (3)"
                4 -> "多点测光 (4)"
                5 -> "多区评价测光 (5)"
                6 -> "局部测光 (6)"
                255 -> "其他 (255)"
                else -> trimmed
            }

            ExifInterface.TAG_COLOR_SPACE -> when (trimmed.toIntOrNull()) {
                1 -> "sRGB (1)"
                2 -> "Adobe RGB (2)"
                65535 -> "未校准 / 广色域 (65535)"
                else -> trimmed
            }

            ExifInterface.TAG_FLASH -> {
                val code = trimmed.toIntOrNull() ?: return trimmed
                val fired = (code and 1) == 1
                val modePrefix = when ((code ushr 3) and 3) {
                    1 -> "强制，"
                    2 -> "关闭，"
                    3 -> "自动，"
                    else -> ""
                }
                val firedText = if (fired) "已闪光" else "未闪光"
                "$modePrefix$firedText ($code)"
            }

            ExifInterface.TAG_EXPOSURE_TIME -> {
                val sec = parseRationalOrDouble(trimmed) ?: return trimmed
                when {
                    sec > 0.0 && sec < 0.5 -> "1/${(1.0 / sec).roundToInt()} s ($trimmed)"
                    sec >= 0.5 -> "${"%.2f".format(Locale.US, sec).trimEnd('0').trimEnd('.')} s"
                    else -> trimmed
                }
            }

            ExifInterface.TAG_GPS_ALTITUDE -> {
                val m = parseRationalOrDouble(trimmed) ?: return trimmed
                "%.1f m".format(Locale.US, m)
            }

            ExifInterface.TAG_GPS_IMG_DIRECTION -> {
                val deg = parseRationalOrDouble(trimmed) ?: return trimmed
                "%.1f°".format(Locale.US, deg)
            }

            ExifInterface.TAG_GPS_H_POSITIONING_ERROR -> {
                val err = parseRationalOrDouble(trimmed) ?: return trimmed
                "±%.2f m".format(Locale.US, err)
            }

            else -> trimmed
        }
    }

    /**
     * 零依赖纯 Kotlin 解析 JPEG `APP2 (0xFFE2)` 内嵌的 `ICC_PROFILE` 名称单行摘要（例如 `Display P3` / `sRGB IEC61966-2.1`），
     * 只扫描 SOS (`0xFFDA`) 之前的头部段，绝不解码图片像素，耗时 < 1ms！
     */
    fun extractJpegIccProfileName(file: File): String? {
        return runCatching {
            FileInputStream(file).use { fis ->
                val headBuf = ByteArray(256 * 1024)
                val read = fis.read(headBuf)
                if (read <= 4) return@runCatching null
                extractJpegIccProfileName(headBuf, read)
            }
        }.getOrNull()
    }

    /** 纯字节数组入口（便于跨设备与单元测试直接验证 `Display P3` mluc 与 `sRGB` desc 解析） */
    fun extractJpegIccProfileName(bytes: ByteArray, length: Int = bytes.size): String? {
        if (length < 4 || (bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8) {
            return null
        }
        val chunks = sortedMapOf<Int, ByteArray>()
        var totalIccBytes = 0
        var pos = 2

        while (pos + 4 <= length) {
            // 跳过填充 0xFF
            while (pos < length && (bytes[pos].toInt() and 0xFF) != 0xFF) pos++
            while (pos < length && (bytes[pos].toInt() and 0xFF) == 0xFF) pos++
            if (pos >= length) break
            val marker = bytes[pos].toInt() and 0xFF
            pos++

            // SOS (0xDA) / EOI (0xD9) -> 头部结束，停止扫描
            if (marker == 0xDA || marker == 0xD9) break
            // 无长度字段的独立标记
            if (marker in 0xD0..0xD8 || marker == 0x01) continue
            if (pos + 2 > length) break

            val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > length) break
            val payloadStart = pos + 2
            val payloadLen = segLen - 2

            // APP2 (0xE2) + "ICC_PROFILE\0" (12B) + seqNo (1B) + totalChunks (1B)
            if (marker == 0xE2 && payloadLen > 14 && startsWithIccHeader(bytes, payloadStart)) {
                val seqNo = bytes[payloadStart + 12].toInt() and 0xFF
                val dataStart = payloadStart + 14
                val dataLen = payloadLen - 14
                if (seqNo > 0 && dataLen > 0 && totalIccBytes + dataLen <= 128 * 1024) {
                    chunks[seqNo] = bytes.copyOfRange(dataStart, dataStart + dataLen)
                    totalIccBytes += dataLen
                }
            }
            pos += segLen
        }

        if (chunks.isEmpty()) return null
        val iccOut = ByteArrayOutputStream(totalIccBytes)
        chunks.values.forEach { iccOut.write(it) }
        return parseIccProfileDescTag(iccOut.toByteArray())
    }

    private fun startsWithIccHeader(bytes: ByteArray, offset: Int): Boolean {
        val sig = "ICC_PROFILE\u0000"
        for (i in sig.indices) {
            if ((bytes[offset + i].toInt() and 0xFF) != sig[i].code) return false
        }
        return true
    }

    /** 从完整 ICC Profile 字节流中读取 `desc` 标签（兼容 ICC v2 `desc` ASCII 与 Apple ICC v4 `mluc` UTF-16BE） */
    private fun parseIccProfileDescTag(icc: ByteArray): String? {
        if (icc.size < 132) return null
        val tagCount = readUInt32BE(icc, 128).toInt().coerceIn(0, 256)
        var tablePos = 132
        for (i in 0 until tagCount) {
            if (tablePos + 12 > icc.size) break
            val sig = buildString(4) {
                for (c in 0..3) append((icc[tablePos + c].toInt() and 0xFF).toChar())
            }
            val tagOffset = readUInt32BE(icc, tablePos + 4).toInt()
            val tagSize = readUInt32BE(icc, tablePos + 8).toInt()
            if (sig == "desc" && tagOffset >= 132 && tagSize >= 12 && tagOffset + tagSize <= icc.size) {
                val typeSig = buildString(4) {
                    for (c in 0..3) append((icc[tagOffset + c].toInt() and 0xFF).toChar())
                }
                when (typeSig) {
                    "desc" -> {
                        // ICC v2 textDescriptionType: 8B header + 4B asciiLen + ASCII
                        val asciiLen = readUInt32BE(icc, tagOffset + 8).toInt()
                        if (asciiLen > 0 && tagOffset + 12 + asciiLen <= icc.size) {
                            val name = String(icc, tagOffset + 12, asciiLen, StandardCharsets.US_ASCII)
                                .trim('\u0000', ' ', '\r', '\n')
                            if (name.isNotEmpty()) return name
                        }
                    }

                    "mluc" -> {
                        // ICC v4 multiLocalizedUnicodeType (Apple Display P3 使用此格式)
                        if (tagOffset + 16 <= icc.size) {
                            val recCount = readUInt32BE(icc, tagOffset + 8).toInt().coerceIn(0, 64)
                            val recSize = readUInt32BE(icc, tagOffset + 12).toInt().coerceAtLeast(12)
                            var fallbackName: String? = null
                            for (r in 0 until recCount) {
                                val rPos = tagOffset + 16 + r * recSize
                                if (rPos + 12 > icc.size) break
                                val lang = "${(icc[rPos].toInt() and 0xFF).toChar()}${(icc[rPos + 1].toInt() and 0xFF).toChar()}"
                                val strLen = readUInt32BE(icc, rPos + 4).toInt()
                                val strOff = readUInt32BE(icc, rPos + 8).toInt()
                                if (strLen > 0 && tagOffset + strOff + strLen <= icc.size) {
                                    val text = String(icc, tagOffset + strOff, strLen, StandardCharsets.UTF_16BE)
                                        .trim('\u0000', ' ', '\r', '\n')
                                    if (text.isNotEmpty()) {
                                        if (lang.equals("en", ignoreCase = true)) return text
                                        if (fallbackName == null) fallbackName = text
                                    }
                                }
                            }
                            if (fallbackName != null) return fallbackName
                        }
                    }
                }
            }
            tablePos += 12
        }
        return null
    }

    private fun readUInt32BE(buf: ByteArray, offset: Int): Long {
        return ((buf[offset].toLong() and 0xFF) shl 24) or
            ((buf[offset + 1].toLong() and 0xFF) shl 16) or
            ((buf[offset + 2].toLong() and 0xFF) shl 8) or
            (buf[offset + 3].toLong() and 0xFF)
    }

    private fun parseRationalOrDouble(raw: String): Double? {
        val slash = raw.indexOf('/')
        if (slash > 0) {
            val num = raw.substring(0, slash).trim().toDoubleOrNull() ?: return null
            val den = raw.substring(slash + 1).trim().toDoubleOrNull() ?: return null
            if (den == 0.0) return null
            return num / den
        }
        return raw.toDoubleOrNull()
    }

    private fun formatVideoCodecLabel(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
        MediaFormat.MIMETYPE_VIDEO_AVC -> "H.264 / AVC (avc1)"
        MediaFormat.MIMETYPE_VIDEO_HEVC -> "H.265 / HEVC (hvc1)"
        MediaFormat.MIMETYPE_VIDEO_VP9 -> "VP9 (vp09)"
        "video/av01" -> "AV1 (av01)"
        MediaFormat.MIMETYPE_VIDEO_MPEG4 -> "MPEG-4 (mp4v)"
        MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION -> "Dolby Vision (dvhe)"
        else -> mime
    }

    private fun formatAudioCodecLabel(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
        MediaFormat.MIMETYPE_AUDIO_AAC -> "AAC (mp4a)"
        MediaFormat.MIMETYPE_AUDIO_OPUS -> "Opus"
        MediaFormat.MIMETYPE_AUDIO_MPEG -> "MP3"
        MediaFormat.MIMETYPE_AUDIO_FLAC -> "FLAC"
        MediaFormat.MIMETYPE_AUDIO_RAW -> "PCM"
        else -> mime
    }

    private fun formatBitrateLabel(bps: Long): String {
        return if (bps >= 1_000_000L) {
            "%.2f Mbps".format(Locale.US, bps / 1_000_000.0)
        } else {
            "${bps / 1_000L} kbps"
        }
    }

    private fun formatVideoColorSpec(colorStandard: Int?, colorTransfer: Int?): String? {
        val stdLabel = when (colorStandard) {
            MediaFormat.COLOR_STANDARD_BT709 -> "BT.709"
            MediaFormat.COLOR_STANDARD_BT2020 -> "BT.2020"
            MediaFormat.COLOR_STANDARD_BT601_PAL, MediaFormat.COLOR_STANDARD_BT601_NTSC -> "BT.601"
            else -> null
        }
        val transferLabel = when (colorTransfer) {
            MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
            MediaFormat.COLOR_TRANSFER_HLG -> "HDR (HLG)"
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> "SDR"
            else -> null
        }
        return when {
            stdLabel != null && transferLabel != null -> "$stdLabel · $transferLabel"
            stdLabel != null -> stdLabel
            transferLabel != null -> transferLabel
            else -> null
        }
    }

    /** 解析 "+08:00" / "-05:30" 等时区偏移字符串为分钟数 */
    fun parseTzOffsetMinutesOrDefault(raw: String, fallback: Int): Int {
        val m = Regex("""^([+-])(\d{1,2}):(\d{2})$""").matchEntire(raw.trim()) ?: return fallback
        val sign = if (m.groupValues[1] == "-") -1 else 1
        val h = m.groupValues[2].toIntOrNull() ?: return fallback
        val min = m.groupValues[3].toIntOrNull() ?: return fallback
        if (h > 14 || min >= 60) return fallback
        return sign * (h * 60 + min)
    }

    private fun buildUndoRecord(title: String, file: File, snapshot: UndoFileSnapshot): UndoBatchRecord {
        val nowParts = LocalDateTimeParts.fromUtcEpochSeconds(System.currentTimeMillis() / 1_000L)
        return UndoBatchRecord(
            batchId = "android_exif_${System.currentTimeMillis()}",
            createdAtDisplay = nowParts.toDisplayString(),
            operationTitle = title,
            directoryPath = file.parent ?: "手机相册",
            snapshots = listOf(snapshot),
            restored = false,
        )
    }

    private fun openExifForRead(context: Context, item: AndroidMediaItem): ExifInterface? {
        val file = File(item.filePath)
        if (file.exists() && file.canRead()) {
            return runCatching { ExifInterface(file) }.getOrNull()
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.setRequireOriginal(item.toContentUri()) }.getOrDefault(item.toContentUri())
        } else {
            item.toContentUri()
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        }.getOrNull()
    }
}
