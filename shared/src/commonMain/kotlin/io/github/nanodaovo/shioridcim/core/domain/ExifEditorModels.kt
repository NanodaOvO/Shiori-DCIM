package io.github.nanodaovo.shioridcim.core.domain

/**
 * ============================================================================
 * 单文件 EXIF / 全量元数据精修模型与标签分类词典（Windows 桌面端 M2.4 与 Android 端 M3 共享）
 *
 * 【设计目标】
 * 1. 按用户直觉把几百条冰冷的原始 EXIF / QuickTime / XMP / IPTC 标签归类为 6 大分组：
 *    时间与时区、拍摄地点、设备与光学、作者与描述、视频与容器、其他原始标签；
 * 2. 严格区分「安全可写标签」与「只读结构标签」（如 FileSize / ImageWidth / Composite 等），
 *    避免新手误改导致 ExifTool 报错或破坏文件结构；
 * 3. 提供常见标签的中英文友好释义、常用新增标签预设，以及“一键隐私脱敏”白名单。
 * ============================================================================
 */

/** 元数据标签语义分组 */
enum class ExifTagCategory {
    /** 拍摄时间、创建时间、时区偏移 */
    TIME,

    /** 经纬度、海拔、方向、地点标签 */
    LOCATION,

    /** 相机品牌、型号、镜头、光圈、快门、ISO、焦距、方向等光学参数 */
    CAMERA,

    /** 作者、版权、标题、描述、关键词、评分、软件 */
    AUTHOR,

    /** 视频编码、帧率、码率、音轨与 QuickTime / MP4 容器标签 */
    VIDEO,

    /** 其他全部原始标签与文件信息 */
    OTHER,
}

/** 单条读取出来的元数据标签项 */
data class ExifTagEntry(
    /** ExifTool 精细分组名（如 "EXIF", "XMP", "IPTC", "Keys", "QuickTime", "UserData", "File", "Composite"） */
    val group: String,
    /** 标签短名（如 "DateTimeOriginal", "Model", "LensModel", "ISO"） */
    val tagName: String,
    /** 完整限定键（格式 "Group:TagName"，直接用于 ExifTool 精准写入与时光机回滚） */
    val qualifiedKey: String = "$group:$tagName",
    /** 供界面展示的可读值 */
    val displayValue: String,
    /** 供写回使用的原始/标准值（若与展示值一致则相同） */
    val rawValue: String = displayValue,
    /** 所属语义分类 */
    val category: ExifTagCategory,
    /** 是否允许用户在 EXIF 编辑器中直接修改/删除 */
    val writable: Boolean,
    /** 可选：对常见标签提供的中文友好释义 */
    val friendlyNameZh: String? = null,
)

/** 单个文件的全量元数据扫描快照 */
data class SingleFileMetadataDump(
    val filePath: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val kind: MediaKind,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val fileModifiedTime: LocalDateTimeParts?,
    val embeddedCaptureTime: LocalDateTimeParts?,
    val location: GeoLocation?,
    /** 探测到的原文件时区偏移分钟数（优先取 OffsetTimeOriginal / OffsetTime / Keys:CreationDate） */
    val captureTzOffsetMinutes: Int? = null,
    /** 探测到的原图 EXIF Orientation 标准码（"1"~"8"；视频或未知时为 null） */
    val orientationCode: String? = null,
    /** 是否检测到为动态照片（MVIMG_ 或包含 MotionPhoto / MicroVideo XMP，需防 ExifTool 截断尾部视频！） */
    val isMotionPhotoWarning: Boolean = false,
    /** 是否由 ExifTool 完整读取（false 表示当前环境未检测到 ExifTool，仅显示基础文件与 MP4 盒子信息） */
    val loadedViaExifTool: Boolean = true,
    /** 按分组整理好的全部标签列表 */
    val tags: List<ExifTagEntry> = emptyList(),
)

/** 一次单文件精修提交的变更补丁 */
data class SingleFileEditPatch(
    /** 被修改、新增或删除的原始标签：key = "Group:TagName"，value = 新值（空字符串 "" 表示删除该标签） */
    val tagChanges: Map<String, String> = emptyMap(),
    /** 若非空，写入新的标准 WGS-84 拍摄地点（图片写 EXIF GPS，视频双写 UserData + Keys） */
    val newLocation: GeoLocation? = null,
    /** 是否明确清除全部 GPS 地理位置标签 */
    val clearLocation: Boolean = false,
    /** 快捷时间更新（若非空，自动同步写入图片 EXIF 三时间 + OffsetTime，或视频 QuickTime + Keys） */
    val quickCaptureTime: LocalDateTimeParts? = null,
    /** 写入 quickCaptureTime 时是否同步修改文件系统的修改日期与创建日期（mtime / CreationTime） */
    val syncFileTimestamps: Boolean = true,
    /** 解析/写入快捷时间所用的时区偏移（分钟） */
    val tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
) {
    /** 判断当前补丁是否实际包含任何待提交修改 */
    fun hasAnyChanges(): Boolean =
        tagChanges.isNotEmpty() || newLocation != null || clearLocation || quickCaptureTime != null
}

/** 常用可新增标签模板（供“+ 新增标签”弹窗一键点选） */
data class AddableTagPreset(
    val qualifiedKey: String,
    val labelZh: String,
    val sampleValue: String,
    val category: ExifTagCategory,
)

/**
 * 元数据标签分类器、友好名称字典与隐私脱敏规则库
 */
object ExifTagCatalog {

    /** 只读组（严禁用户直接改写这些结构性/计算型标签） */
    private val READ_ONLY_GROUPS = setOf(
        "ExifTool",
        "System",
        "File",
        "Composite",
        "ICC_Profile",
        "JFIF",
        "MPF",
        "APP14",
        "Adobe",
        "H264",
        "MPEG",
        "FLAC",
        "Matroska",
    )

    /** 即使落在可写组内也属于只读结构字段的标签名 */
    private val READ_ONLY_TAG_NAMES = setOf(
        "SourceFile",
        "ExifByteOrder",
        "Compression",
        "ThumbnailOffset",
        "ThumbnailLength",
        "ThumbnailImage",
        "PreviewImage",
        "ExifImageWidth",
        "ExifImageHeight",
        "ImageWidth",
        "ImageHeight",
        "BitsPerSample",
        "ColorComponents",
        "EncodingProcess",
        "YCbCrSubSampling",
        "MIMEType",
        "FileType",
        "FileTypeExtension",
        "MajorBrand",
        "MinorVersion",
        "CompatibleBrands",
        "Duration",
        "MediaDuration",
        "TrackDuration",
        "VideoFrameRate",
        "AvgBitrate",
        "AudioSampleRate",
        "AudioChannels",
        "CompressorID",
        "MicroVideo",
        "MicroVideoVersion",
        "MicroVideoOffset",
        "MotionPhoto",
        "MotionPhotoVersion",
        "Directory",
    )

    /** 允许在编辑器内直接修改/新增的主流可写组（ExifTool `-G1` 输出组名，大小写不敏感匹配） */
    private val WRITABLE_GROUP_PREFIXES = listOf(
        "EXIF",
        "IFD0",
        "IFD1",
        "ExifIFD",
        "GPS",
        "XMP",
        "IPTC",
        "QuickTime",
        "Keys",
        "UserData",
        "ItemList",
        "Track",
        "Media",
        "PNG",
        "RIFF",
        "MakerNotes",
    )

    /** 常见标签中文友好名称（让非专业用户也能一眼看懂每条 EXIF 是什么） */
    val FRIENDLY_NAMES_ZH: Map<String, String> = mapOf(
        "DateTimeOriginal" to "原始拍摄时间",
        "CreateDate" to "创建时间 / 数字化时间",
        "ModifyDate" to "元数据修改时间",
        "OffsetTimeOriginal" to "原始拍摄时区",
        "OffsetTimeDigitized" to "数字化时区",
        "OffsetTime" to "修改时区",
        "SubSecTimeOriginal" to "拍摄亚秒（毫秒）",
        "SubSecTimeDigitized" to "数字化亚秒（毫秒）",
        "CreationDate" to "媒体拍摄时间（含时区）",
        "MediaCreateDate" to "媒体轨道创建时间",
        "MediaModifyDate" to "媒体轨道修改时间",
        "TrackCreateDate" to "轨道创建时间",
        "TrackModifyDate" to "轨道修改时间",
        "FileModifyDate" to "文件修改日期 (mtime)",
        "FileCreateDate" to "文件创建日期",
        "GPSLatitude" to "GPS 纬度",
        "GPSLatitudeRef" to "纬度南北半球 (N/S)",
        "GPSLongitude" to "GPS 经度",
        "GPSLongitudeRef" to "经度东西半球 (E/W)",
        "GPSAltitude" to "GPS 海拔高度",
        "GPSAltitudeRef" to "海拔基准 (0海平面上/1下)",
        "GPSDateStamp" to "GPS 纯 UTC 日期",
        "GPSTimeStamp" to "GPS 纯 UTC 时间",
        "GPSHPositioningError" to "GPS 水平定位误差",
        "GPSDestBearing" to "GPS 目标方位角",
        "GPSProcessingMethod" to "GPS 定位方式",
        "GPSCoordinates" to "视频 GPS 坐标 (ISO-6709)",
        "GPSPosition" to "综合 GPS 位置（只读）",
        "GPSImgDirection" to "拍摄朝向角度",
        "Make" to "相机 / 手机品牌",
        "Model" to "相机 / 手机型号",
        "LensMake" to "镜头品牌",
        "LensModel" to "镜头型号",
        "LensInfo" to "镜头规格参数",
        "ExposureTime" to "快门速度 / 曝光时间",
        "ShutterSpeedValue" to "快门 APEX 值",
        "FNumber" to "光圈值 (F)",
        "ApertureValue" to "光圈 APEX 值",
        "ISO" to "感光度 (ISO)",
        "FocalLength" to "实际焦距",
        "FocalLengthIn35mmFormat" to "等效 35mm 焦距",
        "ExposureCompensation" to "曝光补偿 (EV)",
        "ExposureProgram" to "曝光程序模式",
        "ExposureMode" to "曝光模式",
        "MeteringMode" to "测光模式",
        "Flash" to "闪光灯状态",
        "WhiteBalance" to "白平衡",
        "Orientation" to "画面旋转方向",
        "ColorSpace" to "色彩空间",
        "ProfileDescription" to "色彩配置文件 (ICC)",
        "Software" to "处理软件 / 系统版本",
        "Encoder" to "视频封装编码器",
        "HostComputer" to "拍摄设备主机名",
        "Artist" to "作者 / 摄影师",
        "Copyright" to "版权声明",
        "ImageDescription" to "图片描述",
        "UserComment" to "用户备注",
        "Description" to "XMP / 视频描述",
        "Title" to "标题",
        "Subject" to "关键词 / 标签",
        "Rating" to "星级评分 (0-5)",
        "Creator" to "创作者",
        "Rights" to "版权信息 (XMP)",
        "OwnerName" to "相机机主名称",
        "SerialNumber" to "机身序列号",
        "InternalSerialNumber" to "内部序列号",
        "LensSerialNumber" to "镜头序列号",
        "ContentIdentifier" to "苹果实况照片 UUID",
        "PhotoIdentifier" to "苹果照片唯一 UUID",
        "ImageSize" to "分辨率尺寸",
        "Megapixels" to "总像素（百万）",
        "FileSize" to "文件大小",
        "FileType" to "文件格式",
        "MIMEType" to "MIME 类型",
        "Duration" to "视频时长",
        "VideoFrameRate" to "视频帧率 (FPS)",
        "AvgBitrate" to "平均码率",
        "Rotation" to "视频旋转角度",
        "CompressorName" to "视频编码器",
    )

    /**
     * 一键隐私脱敏时自动标记删除的敏感标签名集合：
     * 清除拍摄位置、相机/手机品牌型号、序列号、镜头、拍摄主机、作者与机主信息，但保留拍摄时间与画质参数！
     */
    val PRIVACY_TAG_NAMES: Set<String> = setOf(
        "GPSLatitude",
        "GPSLatitudeRef",
        "GPSLongitude",
        "GPSLongitudeRef",
        "GPSAltitude",
        "GPSAltitudeRef",
        "GPSCoordinates",
        "GPSImgDirection",
        "GPSImgDirectionRef",
        "GPSSpeed",
        "GPSSpeedRef",
        "GPSDestBearing",
        "GPSDestBearingRef",
        "GPSDateStamp",
        "GPSTimeStamp",
        "GPSHPositioningError",
        "GPSProcessingMethod",
        "Make",
        "Model",
        "LensMake",
        "LensModel",
        "LensInfo",
        "LensSerialNumber",
        "SerialNumber",
        "BodySerialNumber",
        "InternalSerialNumber",
        "CameraOwnerName",
        "OwnerName",
        "Artist",
        "Creator",
        "Author",
        "HostComputer",
        "Software",
        "CreatorTool",
        "ImageDescription",
        "UserComment",
        "ContentIdentifier",
        "PhotoIdentifier",
    )

    /** 常用「+ 新增标签」预设，让用户无需背诵 ExifTool 字段名 */
    val COMMON_ADDABLE_PRESETS: List<AddableTagPreset> = listOf(
        AddableTagPreset("EXIF:Artist", "作者 / 摄影师", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("EXIF:Copyright", "版权声明", "© 2026", ExifTagCategory.AUTHOR),
        AddableTagPreset("EXIF:ImageDescription", "图片描述", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("EXIF:UserComment", "用户备注", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("EXIF:Make", "相机 / 手机品牌", "Apple", ExifTagCategory.CAMERA),
        AddableTagPreset("EXIF:Model", "相机 / 手机型号", "iPhone 16 Pro", ExifTagCategory.CAMERA),
        AddableTagPreset("EXIF:LensModel", "镜头型号", "24mm f/1.78", ExifTagCategory.CAMERA),
        AddableTagPreset("EXIF:Software", "处理软件", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("XMP:Title", "XMP 标题", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("XMP:Description", "XMP 描述", "", ExifTagCategory.AUTHOR),
        AddableTagPreset("XMP:Rating", "星级评分 (0-5)", "5", ExifTagCategory.AUTHOR),
        AddableTagPreset("EXIF:DateTimeOriginal", "原始拍摄时间", "2026:11:30 12:00:00", ExifTagCategory.TIME),
        AddableTagPreset("EXIF:OffsetTimeOriginal", "原始拍摄时区", "+08:00", ExifTagCategory.TIME),
    )

    /** 将 ExifTool 精细组名归一为写入时最稳妥的标准组名（例如 ExifIFD / IFD0 -> EXIF） */
    fun normalizeWritableGroup(rawGroup: String): String {
        return when {
            rawGroup.equals("IFD0", true) || rawGroup.equals("IFD1", true) || rawGroup.equals("ExifIFD", true) -> "EXIF"
            rawGroup.startsWith("XMP", true) -> "XMP"
            rawGroup.startsWith("Track", true) || rawGroup.startsWith("Media", true) -> "QuickTime"
            else -> rawGroup
        }
    }

    /** 判断一条标签是否允许用户安全改写 */
    fun isWritable(group: String, tagName: String): Boolean {
        if (READ_ONLY_GROUPS.any { it.equals(group, ignoreCase = true) }) return false
        if (tagName in READ_ONLY_TAG_NAMES) return false
        if (tagName.endsWith("Binary", ignoreCase = true) || tagName.startsWith("Unknown", ignoreCase = true)) return false
        return WRITABLE_GROUP_PREFIXES.any { prefix ->
            group.equals(prefix, ignoreCase = true) || group.startsWith("$prefix-", ignoreCase = true) || group.startsWith(prefix, ignoreCase = true)
        }
    }

    /** 根据组名与标签名自动归入 6 大语义分组 */
    fun classify(group: String, tagName: String): ExifTagCategory {
        val t = tagName.lowercase()
        val g = group.lowercase()

        if (t.contains("gps") || t.contains("location") || t.contains("latitude") || t.contains("longitude") || t.contains("altitude") || g == "gps") {
            return ExifTagCategory.LOCATION
        }
        if (t.contains("date") || t.contains("time") || t.contains("offset") || t.contains("subsec") || t.contains("timezone")) {
            return ExifTagCategory.TIME
        }
        if (t in setOf(
                "make", "model", "lensmake", "lensmodel", "lensinfo", "lensid", "lensspec",
                "exposuretime", "shutter", "shutterspeed", "shutterspeedvalue", "fnumber", "aperture", "aperturevalue",
                "iso", "focallength", "focallengthin35mmformat", "exposurecompensation", "exposureprogram",
                "exposuremode", "meteringmode", "flash", "whitebalance", "orientation", "colorspace",
                "digitalzoomratio", "scenecapturetype", "gaincontrol", "contrast", "saturation", "sharpness",
                "serialnumber", "bodyserialnumber", "lensserialnumber", "internalserialnumber", "hostcomputer",
            )
        ) {
            return ExifTagCategory.CAMERA
        }
        if (t in setOf(
                "artist", "author", "creator", "ownername", "cameraownername", "copyright", "rights",
                "title", "description", "imagedescription", "usercomment", "comment", "caption-abstract",
                "subject", "keywords", "rating", "software", "creatortool", "label",
            ) || g.startsWith("iptc") || g.startsWith("xmp")
        ) {
            return ExifTagCategory.AUTHOR
        }
        if (g.startsWith("quicktime") || g.startsWith("keys") || g.startsWith("userdata") || g.startsWith("track") || g.startsWith("media") || g.startsWith("itemlist") ||
            t.contains("video") || t.contains("audio") || t.contains("bitrate") || t.contains("framerate") || t.contains("duration") || t.contains("compressor")
        ) {
            return ExifTagCategory.VIDEO
        }
        return ExifTagCategory.OTHER
    }

    /** 友好中文释义查询 */
    fun friendlyNameZh(tagName: String): String? = FRIENDLY_NAMES_ZH[tagName]

    /** 常用 6 档 EXIF 画面方向选项（标准码 -> 简体中文默认说明） */
    val ORIENTATION_OPTIONS: List<Pair<String, String>> = listOf(
        "1" to "水平正常 (1)",
        "6" to "顺时针 90° (6)",
        "3" to "旋转 180° (3)",
        "8" to "逆时针 90° (8)",
        "2" to "水平镜像 (2)",
        "4" to "垂直镜像 (4)",
    )

    /** 常用 6 档 EXIF 画面方向四语本地化标签（简中 / 繁中 / English / 日本語） */
    fun orientationLabel(code: String, language: AppLanguage): String = when (language) {
        AppLanguage.ZH_CN -> when (code) {
            "1" -> "水平正常 (1)"
            "6" -> "顺时针 90° (6)"
            "3" -> "旋转 180° (3)"
            "8" -> "逆时针 90° (8)"
            "2" -> "水平镜像 (2)"
            "4" -> "垂直镜像 (4)"
            else -> "#$code"
        }
        AppLanguage.ZH_TW -> when (code) {
            "1" -> "水平正常 (1)"
            "6" -> "順時針 90° (6)"
            "3" -> "旋轉 180° (3)"
            "8" -> "逆時針 90° (8)"
            "2" -> "水平鏡像 (2)"
            "4" -> "垂直鏡像 (4)"
            else -> "#$code"
        }
        AppLanguage.EN -> when (code) {
            "1" -> "Normal (1)"
            "6" -> "90° CW (6)"
            "3" -> "180° (3)"
            "8" -> "90° CCW (8)"
            "2" -> "Flip H (2)"
            "4" -> "Flip V (4)"
            else -> "#$code"
        }
        AppLanguage.JA -> when (code) {
            "1" -> "標準 (1)"
            "6" -> "右 90° (6)"
            "3" -> "180° (3)"
            "8" -> "左 90° (8)"
            "2" -> "左右反転 (2)"
            "4" -> "上下反転 (4)"
            else -> "#$code"
        }
    }

    /** 将 ExifTool 人类字符串或数字统一归一为 EXIF Orientation 标准码（"1"~"8"） */
    fun normalizeOrientationCode(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return null
        if (t in setOf("1", "2", "3", "4", "5", "6", "7", "8")) return t
        val lower = t.lowercase()
        return when {
            lower.contains("horizontal") && lower.contains("normal") -> "1"
            lower.contains("mirror horizontal") && lower.contains("270") -> "5"
            lower.contains("mirror horizontal") && lower.contains("90") -> "7"
            lower.contains("mirror horizontal") -> "2"
            lower.contains("180") -> "3"
            lower.contains("mirror vertical") -> "4"
            lower.contains("90 cw") -> "6"
            lower.contains("270 cw") || lower.contains("90 ccw") -> "8"
            else -> null
        }
    }

    /** 判断某条 ICC_Profile 标签是否属于底层矩阵/曲线噪音（保留 ProfileDescription 单行摘要！） */
    fun isNoisyIccSubTag(group: String, tagName: String): Boolean {
        if (!group.equals("ICC_Profile", ignoreCase = true)) return false
        return !tagName.equals("ProfileDescription", ignoreCase = true)
    }

    /**
     * 展示层中文枚举/数值可读翻译（仅用于显示，绝不篡改 rawValue 写盘值！）
     */
    fun formatDisplayValueZh(tagName: String, rawValue: String): String {
        val v = rawValue.trim()
        if (v.isEmpty()) return v
        return when (tagName) {
            "Orientation" -> when (normalizeOrientationCode(v)) {
                "1" -> "水平正常 (1)"
                "2" -> "水平镜像 (2)"
                "3" -> "旋转 180° (3)"
                "4" -> "垂直镜像 (4)"
                "5" -> "镜像 + 逆时针 90° (5)"
                "6" -> "顺时针 90° (6)"
                "7" -> "镜像 + 顺时针 90° (7)"
                "8" -> "逆时针 90° (8)"
                else -> v
            }
            "Flash" -> when {
                v.equals("No Flash", true) || v == "0" -> "未闪光 (0)"
                v.equals("Off, Did not fire", true) || v == "16" -> "关闭，未闪光 (16)"
                v.equals("Auto, Did not fire", true) || v == "24" -> "自动，未闪光 (24)"
                v.equals("Auto, Fired", true) || v == "25" -> "自动，已闪光 (25)"
                v.equals("On, Fired", true) || v == "9" -> "强制开启，已闪光 (9)"
                v.equals("Fired", true) || v == "1" -> "已闪光 (1)"
                else -> v
            }
            "WhiteBalance" -> when {
                v.equals("Auto", true) || v == "0" -> "自动白平衡 (Auto)"
                v.equals("Manual", true) || v == "1" -> "手动白平衡 (Manual)"
                else -> v
            }
            "ExposureProgram" -> when {
                v.equals("Program AE", true) || v == "2" -> "程序自动 AE (Program AE)"
                v.equals("Manual", true) || v == "1" -> "手动曝光 (Manual)"
                v.equals("Aperture-priority AE", true) || v == "3" -> "光圈优先 (Av)"
                v.equals("Shutter speed priority AE", true) || v == "4" -> "快门优先 (Tv)"
                else -> v
            }
            "ExposureMode" -> when {
                v.equals("Auto", true) || v == "0" -> "自动曝光 (Auto)"
                v.equals("Manual", true) || v == "1" -> "手动曝光 (Manual)"
                v.equals("Auto bracket", true) || v == "2" -> "自动包围曝光 (Auto bracket)"
                else -> v
            }
            "MeteringMode" -> when {
                v.equals("Multi-segment", true) || v == "5" -> "多区评价测光 (Multi-segment)"
                v.equals("Center-weighted average", true) || v == "2" -> "中央重点测光 (Center-weighted)"
                v.equals("Spot", true) || v == "3" -> "点测光 (Spot)"
                v.equals("Average", true) || v == "1" -> "平均测光 (Average)"
                else -> v
            }
            "ColorSpace" -> when {
                v.equals("sRGB", true) || v == "1" -> "标准 sRGB (1)"
                v.equals("Uncalibrated", true) || v == "65535" -> "未校准 / 广色域 (Uncalibrated)"
                else -> v
            }
            else -> v
        }
    }
}
