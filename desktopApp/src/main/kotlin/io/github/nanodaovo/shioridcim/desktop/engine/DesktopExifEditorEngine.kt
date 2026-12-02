package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.ExifTagCatalog
import io.github.nanodaovo.shioridcim.core.domain.ExifTagCategory
import io.github.nanodaovo.shioridcim.core.domain.ExifTagEntry
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.SingleFileEditPatch
import io.github.nanodaovo.shioridcim.core.domain.SingleFileMetadataDump
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.domain.UndoFileSnapshot
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.core.engine.repair.TimestampResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.math.abs

/**
 * ============================================================================
 * Windows 端单文件全量 EXIF / 视频元数据读取与精修引擎（M2.4）
 *
 * 【核心能力】
 * 1. 全量体检读取：调用 `exiftool -j -G1 -s -c %.6f -api QuickTimeUTC` 一次性导出
 *    EXIF / XMP / IPTC / QuickTime / Keys / UserData / File / Composite 全部标签，
 *    自动分类到 6 大语义组并标注可写/只读状态与中文友好名；
 * 2. 动态照片截断防护：自动识别 `MVIMG_*.jpg` 或包含 `MotionPhoto=1` / `MicroVideo=1`
 *    的动态照片并置位警示标志，提醒用户避免误截断尾部视频流；
 * 3. 无 ExifTool 兜底：若本机暂未配置 ExifTool，对 MP4/MOV 自动降级为纯 Kotlin
 *    `Mp4BoxPatcher` 零拷贝读写，保证基础时间体检与修改依然可用；
 * 4. 时光机无缝联动：每次精修写盘均自动留存修改前原始标签、时间与 GPS 快照，
 *    在「时光机」页可一键无损还原单个文件的全部 EXIF 改动！
 * ============================================================================
 */
object DesktopExifEditorEngine {

    private val IMAGE_EXTS = setOf(
        "jpg", "jpeg", "heic", "heif", "png", "webp", "dng", "gif",
        "tif", "tiff", "bmp", "arw", "cr2", "cr3", "nef", "raf",
    )
    private val VIDEO_EXTS = setOf("mp4", "mov", "m4v", "3gp", "mkv", "avi", "wmv", "webm", "mts")
    private val MP4_CONTAINER_EXTS = setOf("mp4", "mov", "m4v", "3gp")

    private val lenientJson = Json { ignoreUnknownKeys = true }

    /** 单文件精修提交结果 */
    data class ExifEditApplyResult(
        val success: Boolean,
        val message: String,
        val undoRecord: UndoBatchRecord? = null,
    )

    /** 判断文件所属媒体大类 */
    fun detectMediaKind(file: File): MediaKind {
        val ext = file.extension.lowercase()
        return when {
            ext in IMAGE_EXTS -> MediaKind.IMAGE
            ext in VIDEO_EXTS -> MediaKind.VIDEO
            else -> MediaKind.UNKNOWN
        }
    }

    /**
     * 读取单个媒体文件的全量元数据快照（供「EXIF 编辑」工作台展示与精修）
     */
    suspend fun inspectFile(
        file: File,
        toolChain: ToolChainStatus,
        tzOffsetMinutes: Int = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
    ): SingleFileMetadataDump = withContext(Dispatchers.IO) {
        val kind = detectMediaKind(file)
        val fileSize = if (file.exists()) file.length() else 0L
        val mtime = if (file.exists()) {
            LocalDateTimeParts.fromUtcEpochSeconds(file.lastModified() / 1_000L, tzOffsetMinutes)
        } else {
            null
        }

        // 优先走 ExifTool 读取全量精细分组标签
        if (file.exists() && toolChain.hasExifTool) {
            val args = listOf(
                "-j",
                "-G1",
                "-s",
                "-c",
                "%.6f",
                "-api",
                "QuickTimeUTC",
                file.absolutePath,
            )
            val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, args)
            if (cmd.isSuccess && cmd.stdout.isNotBlank()) {
                val parsed = parseExifToolDumpJson(
                    jsonText = cmd.stdout,
                    file = file,
                    kind = kind,
                    fileSizeBytes = fileSize,
                    fileModifiedTime = mtime,
                )
                if (parsed != null) return@withContext parsed
            }
        }

        // 降级兜底：纯 Kotlin 读取基础文件信息与 MP4/MOV 二进制盒子元数据
        inspectFilePureKotlinFallback(
            file = file,
            kind = kind,
            fileSizeBytes = fileSize,
            fileModifiedTime = mtime,
            tzOffsetMinutes = tzOffsetMinutes,
        )
    }

    /**
     * 解析 ExifTool `-j -G1 -s -c %.6f -api QuickTimeUTC` 返回的 JSON 文本
     * （设为 internal 以便单元测试直接验证解析准确性）
     */
    internal fun parseExifToolDumpJson(
        jsonText: String,
        file: File,
        kind: MediaKind,
        fileSizeBytes: Long,
        fileModifiedTime: LocalDateTimeParts?,
    ): SingleFileMetadataDump? {
        return runCatching {
            val arr: JsonArray = lenientJson.parseToJsonElement(jsonText).jsonArray
            val obj: JsonObject = arr.firstOrNull()?.jsonObject ?: return null

            val rawEntries = mutableListOf<Triple<String, String, String>>() // rawGroup, tagName, valueStr
            for ((fullKey, element) in obj) {
                if (fullKey.equals("SourceFile", ignoreCase = true)) continue
                val colonIdx = fullKey.indexOf(':')
                val rawGroup = if (colonIdx > 0) fullKey.substring(0, colonIdx) else "File"
                val tagName = if (colonIdx > 0) fullKey.substring(colonIdx + 1) else fullKey
                val valueStr = formatJsonElement(element)
                rawEntries.add(Triple(rawGroup, tagName, valueStr))
            }

            // 1. 提取尺寸、动态照片警示、主拍摄时间与 GPS
            var widthPx: Int? = null
            var heightPx: Int? = null
            var isMotionPhoto = file.name.startsWith("MVIMG_", ignoreCase = true)

            val valueByTag = mutableMapOf<String, String>()
            val valueByQualified = mutableMapOf<String, String>()

            for ((rawGroup, tagName, valueStr) in rawEntries) {
                if (tagName !in valueByTag) valueByTag[tagName] = valueStr
                valueByQualified["$rawGroup:$tagName"] = valueStr

                when {
                    (tagName == "ImageWidth" || tagName == "ExifImageWidth") && widthPx == null -> {
                        widthPx = valueStr.toIntOrNull()
                    }
                    (tagName == "ImageHeight" || tagName == "ExifImageHeight") && heightPx == null -> {
                        heightPx = valueStr.toIntOrNull()
                    }
                    (tagName.equals("MicroVideo", true) || tagName.equals("MotionPhoto", true)) && valueStr == "1" -> {
                        isMotionPhoto = true
                    }
                    tagName.equals("MicroVideoOffset", true) && (valueStr.toLongOrNull() ?: 0L) > 0L -> {
                        isMotionPhoto = true
                    }
                }
            }

            val embeddedCaptureTime = extractPrimaryCaptureTime(valueByQualified, valueByTag)
            val captureTzOffset = extractPrimaryTzOffsetMinutes(valueByQualified, valueByTag)
            val orientationCode = ExifTagCatalog.normalizeOrientationCode(
                valueByQualified["IFD0:Orientation"] ?: valueByQualified["EXIF:Orientation"] ?: valueByTag["Orientation"]
            )
            val location = extractGeoLocation(valueByTag)

            // 2. 构造分组排序、且 qualifiedKey 100% 唯一的标签条目列表（防 LazyColumn key 冲突）
            val usedKeys = mutableSetOf<String>()
            val tags = rawEntries.map { (rawGroup, tagName, valueStr) ->
                // 缩略图 IFD1 不直接允许当成主图 EXIF 改写，避免与 IFD0 冲突
                val isThumbnailIfd = rawGroup.equals("IFD1", ignoreCase = true)
                val writable = !isThumbnailIfd && ExifTagCatalog.isWritable(rawGroup, tagName)
                val preferredGroup = if (writable) ExifTagCatalog.normalizeWritableGroup(rawGroup) else rawGroup
                val candidateKey = "$preferredGroup:$tagName"
                val finalKey = if (usedKeys.add(candidateKey)) {
                    candidateKey
                } else {
                    val fallbackKey = "$rawGroup:$tagName"
                    if (usedKeys.add(fallbackKey)) fallbackKey else "$rawGroup:$tagName#${usedKeys.size}"
                }

                ExifTagEntry(
                    group = if (finalKey == candidateKey) preferredGroup else rawGroup,
                    tagName = tagName,
                    qualifiedKey = finalKey,
                    displayValue = valueStr,
                    rawValue = valueStr,
                    category = ExifTagCatalog.classify(rawGroup, tagName),
                    writable = writable && !finalKey.contains('#'),
                    friendlyNameZh = ExifTagCatalog.friendlyNameZh(tagName),
                )
            }.sortedWith(
                compareBy<ExifTagEntry>(
                    { it.category.ordinal },
                    { if (it.writable) 0 else 1 },
                    { it.tagName.lowercase() },
                )
            )

            SingleFileMetadataDump(
                filePath = file.absolutePath,
                fileName = file.name,
                fileSizeBytes = fileSizeBytes,
                kind = kind,
                widthPx = widthPx,
                heightPx = heightPx,
                fileModifiedTime = fileModifiedTime,
                embeddedCaptureTime = embeddedCaptureTime,
                location = location,
                captureTzOffsetMinutes = captureTzOffset,
                orientationCode = orientationCode,
                isMotionPhotoWarning = isMotionPhoto,
                loadedViaExifTool = true,
                tags = tags,
            )
        }.getOrNull()
    }

    /**
     * 根据单文件精修补丁构造 ExifTool 写入参数列表（公开方法，便于单元测试精准断言！）
     *
     * @param syncExistingGpsTimestamp 若原图片已包含 `GPSDateStamp`/`GPSTimeStamp` 且本次修改拍摄时间、未清除 GPS，
     *                                 同步将它们换算为纯 UTC 写回，防止 GPS 卫星时间与拍摄时间分裂！
     */
    fun buildExifToolWriteArgs(
        file: File,
        kind: MediaKind,
        patch: SingleFileEditPatch,
        syncExistingGpsTimestamp: Boolean = false,
    ): List<String> {
        val args = mutableListOf("-overwrite_original")
        val touchesQuickTime = kind == MediaKind.VIDEO || patch.tagChanges.keys.any { k ->
            k.startsWith("QuickTime:", true) ||
                k.startsWith("Keys:", true) ||
                k.startsWith("UserData:", true) ||
                k.startsWith("Track", true) ||
                k.startsWith("Media", true)
        }
        if (touchesQuickTime) {
            args += listOf("-api", "QuickTimeUTC")
        }

        // 1. 快捷拍摄时间同步写入（自动按图片/视频写全套标准时间字段）
        patch.quickCaptureTime?.let { dt ->
            if (kind == MediaKind.VIDEO) {
                val exifTz = dt.toExifWithTzString(patch.tzOffsetMinutes)
                args += listOf(
                    "-Keys:CreationDate=$exifTz",
                    "-QuickTime:CreateDate=$exifTz",
                    "-QuickTime:ModifyDate=$exifTz",
                    "-QuickTime:TrackCreateDate=$exifTz",
                    "-QuickTime:TrackModifyDate=$exifTz",
                    "-QuickTime:MediaCreateDate=$exifTz",
                    "-QuickTime:MediaModifyDate=$exifTz",
                )
            } else {
                val exifStr = dt.toExifString()
                val tzStr = LocalDateTimeParts.formatTzOffset(patch.tzOffsetMinutes)
                args += listOf(
                    "-EXIF:DateTimeOriginal=$exifStr",
                    "-EXIF:CreateDate=$exifStr",
                    "-EXIF:ModifyDate=$exifStr",
                    "-EXIF:OffsetTimeOriginal=$tzStr",
                    "-EXIF:OffsetTimeDigitized=$tzStr",
                    "-EXIF:OffsetTime=$tzStr",
                )
                if (syncExistingGpsTimestamp && !patch.clearLocation) {
                    val hasManualGpsDate = patch.tagChanges.keys.any { it.endsWith("GPSDateStamp", ignoreCase = true) }
                    val hasManualGpsTime = patch.tagChanges.keys.any { it.endsWith("GPSTimeStamp", ignoreCase = true) }
                    if (!hasManualGpsDate) {
                        args += "-EXIF:GPSDateStamp=${dt.toUtcGpsDateStamp(patch.tzOffsetMinutes)}"
                    }
                    if (!hasManualGpsTime) {
                        args += "-EXIF:GPSTimeStamp=${dt.toUtcGpsTimeStamp(patch.tzOffsetMinutes)}"
                    }
                }
            }
        }

        // 2. 快捷 GPS 清除或双写
        val loc = patch.newLocation
        if (patch.clearLocation) {
            args += listOf(
                "-GPS:all=",
                "-UserData:GPSCoordinates=",
                "-Keys:GPSCoordinates=",
                "-XMP:GPSLatitude=",
                "-XMP:GPSLongitude=",
            )
        } else if (loc != null) {
            if (kind == MediaKind.VIDEO) {
                val isoGps = GeoCoordinateUtils.formatIso6709(loc)
                args += listOf(
                    "-UserData:GPSCoordinates=$isoGps",
                    "-Keys:GPSCoordinates=$isoGps",
                )
            } else {
                args += listOf(
                    "-EXIF:GPSLatitude=${abs(loc.latitude)}",
                    "-EXIF:GPSLatitudeRef=${if (loc.latitude >= 0.0) "N" else "S"}",
                    "-EXIF:GPSLongitude=${abs(loc.longitude)}",
                    "-EXIF:GPSLongitudeRef=${if (loc.longitude >= 0.0) "E" else "W"}",
                )
                loc.altitude?.let { alt ->
                    args += listOf(
                        "-EXIF:GPSAltitude=${abs(alt)}",
                        "-EXIF:GPSAltitudeRef=${if (alt >= 0.0) 0 else 1}",
                    )
                }
            }
        }

        // 3. 逐条任意 EXIF / XMP / IPTC / QuickTime 标签修改、新增或删除（空值即删除）
        for ((rawKey, newVal) in patch.tagChanges) {
            val cleanKey = rawKey.trim().trimStart('-')
            if (cleanKey.isBlank()) continue
            args += "-$cleanKey=$newVal"
        }

        args += file.absolutePath
        return args
    }

    /**
     * 为「时光机」撤销单文件 EXIF 精修构造 ExifTool 还原参数列表
     */
    fun buildUndoRestoreArgs(
        file: File,
        snap: UndoFileSnapshot,
    ): List<String> {
        val args = mutableListOf("-overwrite_original")
        val touchesQuickTime = snap.kind == MediaKind.VIDEO || snap.originalRawTags.keys.any { k ->
            k.startsWith("QuickTime:", true) ||
                k.startsWith("Keys:", true) ||
                k.startsWith("UserData:", true)
        }
        if (touchesQuickTime) {
            args += listOf("-api", "QuickTimeUTC")
        }

        // 1. 还原拍摄时间（若之前通过快捷时间修改过）
        if (snap.appliedNewTime != null) {
            val origTime = snap.originalCaptureTime
            if (origTime != null) {
                if (snap.kind == MediaKind.VIDEO) {
                    val exifTz = origTime.toExifWithTzString(snap.tzOffsetMinutes)
                    args += listOf(
                        "-Keys:CreationDate=$exifTz",
                        "-QuickTime:CreateDate=$exifTz",
                        "-QuickTime:ModifyDate=$exifTz",
                        "-QuickTime:TrackCreateDate=$exifTz",
                        "-QuickTime:TrackModifyDate=$exifTz",
                        "-QuickTime:MediaCreateDate=$exifTz",
                        "-QuickTime:MediaModifyDate=$exifTz",
                    )
                } else {
                    val exifStr = origTime.toExifString()
                    val tzStr = LocalDateTimeParts.formatTzOffset(snap.tzOffsetMinutes)
                    args += listOf(
                        "-EXIF:DateTimeOriginal=$exifStr",
                        "-EXIF:CreateDate=$exifStr",
                        "-EXIF:ModifyDate=$exifStr",
                        "-EXIF:OffsetTimeOriginal=$tzStr",
                        "-EXIF:OffsetTimeDigitized=$tzStr",
                        "-EXIF:OffsetTime=$tzStr",
                    )
                }
            } else {
                // 原文件原本没有内嵌拍摄时间 -> 清除新增的内嵌拍摄时间
                if (snap.kind == MediaKind.VIDEO) {
                    args += listOf("-Keys:CreationDate=")
                } else {
                    args += listOf(
                        "-EXIF:DateTimeOriginal=",
                        "-EXIF:CreateDate=",
                        "-EXIF:ModifyDate=",
                        "-EXIF:OffsetTimeOriginal=",
                        "-EXIF:OffsetTimeDigitized=",
                        "-EXIF:OffsetTime=",
                    )
                }
            }
        }

        // 2. 还原地理位置（若之前写入、修改或清除过 GPS）
        if (snap.originalLocation != snap.appliedNewLocation) {
            val origLoc = snap.originalLocation
            if (origLoc == null) {
                args += listOf(
                    "-GPS:all=",
                    "-UserData:GPSCoordinates=",
                    "-Keys:GPSCoordinates=",
                    "-XMP:GPSLatitude=",
                    "-XMP:GPSLongitude=",
                )
            } else if (snap.kind == MediaKind.VIDEO) {
                val isoGps = GeoCoordinateUtils.formatIso6709(origLoc)
                args += listOf(
                    "-UserData:GPSCoordinates=$isoGps",
                    "-Keys:GPSCoordinates=$isoGps",
                )
            } else {
                args += listOf(
                    "-EXIF:GPSLatitude=${abs(origLoc.latitude)}",
                    "-EXIF:GPSLatitudeRef=${if (origLoc.latitude >= 0.0) "N" else "S"}",
                    "-EXIF:GPSLongitude=${abs(origLoc.longitude)}",
                    "-EXIF:GPSLongitudeRef=${if (origLoc.longitude >= 0.0) "E" else "W"}",
                )
                origLoc.altitude?.let { alt ->
                    args += listOf(
                        "-EXIF:GPSAltitude=${abs(alt)}",
                        "-EXIF:GPSAltitudeRef=${if (alt >= 0.0) 0 else 1}",
                    )
                }
            }
        }

        // 3. 逐条还原被修改/删除/新增的原始标签（原值为 "" 表示原本不存在 -> 删掉）
        for ((rawKey, origVal) in snap.originalRawTags) {
            val cleanKey = rawKey.trim().trimStart('-')
            if (cleanKey.isBlank()) continue
            args += "-$cleanKey=$origVal"
        }

        args += file.absolutePath
        return args
    }

    /**
     * 将单文件精修补丁真正写入磁盘，并自动生成可供「时光机」一键回滚的快照记录
     */
    suspend fun applyEdits(
        file: File,
        dump: SingleFileMetadataDump,
        patch: SingleFileEditPatch,
        toolChain: ToolChainStatus,
        onLog: (String) -> Unit = {},
    ): ExifEditApplyResult = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
            return@withContext ExifEditApplyResult(false, "文件不存在或已被移动：${file.absolutePath}")
        }
        if (!patch.hasAnyChanges()) {
            return@withContext ExifEditApplyResult(false, "没有检测到待保存的修改项")
        }

        // 记录修改前的每一条涉及到的原始标签值（供时光机精准还原）
        val originalRawTags = linkedMapOf<String, String>()
        val appliedRawTags = linkedMapOf<String, String>()
        for ((k, newVal) in patch.tagChanges) {
            val cleanKey = k.trim().trimStart('-')
            if (cleanKey.isBlank()) continue
            val lookupKey = cleanKey.removeSuffix("#")
            val existing = dump.tags.firstOrNull { it.qualifiedKey.equals(lookupKey, ignoreCase = true) }
            val origVal = if (cleanKey.endsWith("#") && lookupKey.endsWith(":Orientation", ignoreCase = true)) {
                ExifTagCatalog.normalizeOrientationCode(existing?.rawValue) ?: ""
            } else {
                existing?.rawValue ?: ""
            }
            originalRawTags[cleanKey] = origVal
            appliedRawTags[cleanKey] = newVal
        }

        val ext = file.extension.lowercase()
        val pureMp4TimeOnly = !toolChain.hasExifTool &&
            dump.kind == MediaKind.VIDEO &&
            ext in MP4_CONTAINER_EXTS &&
            patch.quickCaptureTime != null &&
            patch.tagChanges.isEmpty() &&
            patch.newLocation == null &&
            !patch.clearLocation

        if (pureMp4TimeOnly) {
            val targetDt = patch.quickCaptureTime!!
            onLog("未检测到 ExifTool，自动使用纯 Kotlin MP4 原位引擎修改拍摄时间...")
            val patchRes = FileRandomAccessByteStore(file, readOnly = false).use { store ->
                Mp4BoxPatcher.patchCreationTimeInPlace(
                    store = store,
                    utcEpochSeconds = targetDt.toUtcEpochSeconds(patch.tzOffsetMinutes),
                    tzOffsetMinutes = patch.tzOffsetMinutes,
                )
            }
            if (!patchRes.success) {
                return@withContext ExifEditApplyResult(false, "MP4 原位修补失败: ${patchRes.message}")
            }
            if (patch.syncFileTimestamps) {
                ExternalTools.setFileTimestamps(file, targetDt, patch.tzOffsetMinutes)
            }
            val undoRecord = buildSingleFileUndoRecord(file, dump, patch, originalRawTags, appliedRawTags)
            val appleNote = if (patchRes.patchedAppleDateTags > 0) " + ${patchRes.patchedAppleDateTags} 苹果时间" else ""
            return@withContext ExifEditApplyResult(
                success = true,
                message = "已通过纯 Kotlin 原位写入时间 ${targetDt.toDisplayString()} (${patchRes.patchedBoxes} 盒$appleNote)",
                undoRecord = undoRecord,
            )
        }

        if (!toolChain.hasExifTool) {
            return@withContext ExifEditApplyResult(
                success = false,
                message = "未检测到 ExifTool，请在「设置」页配置 ExifTool 后再执行完整 EXIF 编辑",
            )
        }

        // 若原照片已有 GPS 卫星 UTC 时间戳且修改了拍摄时间（未清除 GPS），同步换算纯 UTC 写回并留存时光机原值！
        val hasExistingGpsTimestamp = dump.kind == MediaKind.IMAGE &&
            patch.quickCaptureTime != null &&
            !patch.clearLocation &&
            dump.tags.any { it.tagName.equals("GPSDateStamp", ignoreCase = true) || it.tagName.equals("GPSTimeStamp", ignoreCase = true) }
        if (hasExistingGpsTimestamp) {
            val dt = patch.quickCaptureTime!!
            val hasManualGpsDate = patch.tagChanges.keys.any { it.endsWith("GPSDateStamp", ignoreCase = true) }
            val hasManualGpsTime = patch.tagChanges.keys.any { it.endsWith("GPSTimeStamp", ignoreCase = true) }
            if (!hasManualGpsDate) {
                val oldDate = dump.tags.firstOrNull { it.tagName.equals("GPSDateStamp", true) }?.rawValue ?: ""
                originalRawTags.putIfAbsent("EXIF:GPSDateStamp", oldDate)
                appliedRawTags["EXIF:GPSDateStamp"] = dt.toUtcGpsDateStamp(patch.tzOffsetMinutes)
            }
            if (!hasManualGpsTime) {
                val oldTime = dump.tags.firstOrNull { it.tagName.equals("GPSTimeStamp", true) }?.rawValue ?: ""
                originalRawTags.putIfAbsent("EXIF:GPSTimeStamp", oldTime)
                appliedRawTags["EXIF:GPSTimeStamp"] = dt.toUtcGpsTimeStamp(patch.tzOffsetMinutes)
            }
        }

        val args = buildExifToolWriteArgs(
            file = file,
            kind = dump.kind,
            patch = patch,
            syncExistingGpsTimestamp = hasExistingGpsTimestamp,
        )
        onLog("正在调用 ExifTool 写入 ${patch.tagChanges.size} 项自定义标签与快捷变更...")
        val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, args)
        if (!cmd.isSuccess) {
            return@withContext ExifEditApplyResult(false, "ExifTool 写入失败: ${cmd.combinedOutput}")
        }

        // 若开启“同步文件修改日期”，则把文件系统 mtime & CreationTime 也一并对齐！
        if (patch.syncFileTimestamps) {
            val syncTargetTime = patch.quickCaptureTime
                ?: extractTimeFromTagChanges(patch.tagChanges)
            if (syncTargetTime != null) {
                ExternalTools.setFileTimestamps(file, syncTargetTime, patch.tzOffsetMinutes)
                onLog("已同步文件系统修改日期与创建日期 -> ${syncTargetTime.toDisplayString()}")
            }
        }

        val undoRecord = buildSingleFileUndoRecord(file, dump, patch, originalRawTags, appliedRawTags)
        val summaryParts = mutableListOf<String>()
        patch.quickCaptureTime?.let { summaryParts.add("时间=${it.toDisplayString()}") }
        if (patch.clearLocation) summaryParts.add("已清除 GPS")
        else patch.newLocation?.let { summaryParts.add("GPS=(${"%.4f".format(it.latitude)}, ${"%.4f".format(it.longitude)})") }
        if (appliedRawTags.isNotEmpty()) summaryParts.add("标签变更 ${appliedRawTags.size} 项")

        ExifEditApplyResult(
            success = true,
            message = "保存成功：${summaryParts.joinToString(" / ")}",
            undoRecord = undoRecord,
        )
    }

    /**
     * 一键隐私脱敏：找出当前文件中所有命中 `PRIVACY_TAG_NAMES` 的可写标签，返回待删除映射 (key -> "")；
     * 若图片存在厂商私有 `MakerNotes`（例如苹果 `ContentIdentifier` / `PhotoIdentifier` / 传感器参数），
     * 统一使用 `-MakerNotes:all=` 彻底剥离，避免 ExifTool 提示单个苹果 MakerNotes 子项不可写！
     */
    fun collectPrivacyScrubTags(dump: SingleFileMetadataDump): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var hasMakerNotes = false
        for (entry in dump.tags) {
            if (entry.group.equals("MakerNotes", ignoreCase = true)) {
                hasMakerNotes = true
                continue
            }
            if (entry.writable && entry.tagName in ExifTagCatalog.PRIVACY_TAG_NAMES) {
                result[entry.qualifiedKey] = ""
            }
        }
        if (dump.kind == MediaKind.IMAGE && hasMakerNotes) {
            result["MakerNotes:all"] = ""
        }
        return result
    }

    // ==================== 内部解析与兜底工具 ====================

    private fun buildSingleFileUndoRecord(
        file: File,
        dump: SingleFileMetadataDump,
        patch: SingleFileEditPatch,
        originalRawTags: Map<String, String>,
        appliedRawTags: Map<String, String>,
    ): UndoBatchRecord {
        val finalLocation = when {
            patch.clearLocation -> null
            patch.newLocation != null -> patch.newLocation
            else -> dump.location
        }
        val snapshot = UndoFileSnapshot(
            filePath = file.absolutePath,
            fileName = file.name,
            kind = dump.kind,
            originalCaptureTime = dump.embeddedCaptureTime,
            originalFileModifiedTime = dump.fileModifiedTime,
            originalLocation = dump.location,
            appliedNewTime = patch.quickCaptureTime,
            appliedNewLocation = finalLocation,
            tzOffsetMinutes = patch.tzOffsetMinutes,
            originalRawTags = originalRawTags,
            appliedRawTags = appliedRawTags,
        )
        val nowParts = LocalDateTimeParts.fromUtcEpochSeconds(System.currentTimeMillis() / 1_000L, patch.tzOffsetMinutes)
        return UndoBatchRecord(
            batchId = "exif_${System.currentTimeMillis()}",
            createdAtDisplay = nowParts.toDisplayString(),
            operationTitle = "EXIF 编辑: ${file.name}",
            directoryPath = file.parent ?: "",
            snapshots = listOf(snapshot),
            restored = false,
        )
    }

    private fun inspectFilePureKotlinFallback(
        file: File,
        kind: MediaKind,
        fileSizeBytes: Long,
        fileModifiedTime: LocalDateTimeParts?,
        tzOffsetMinutes: Int,
    ): SingleFileMetadataDump {
        val tags = mutableListOf<ExifTagEntry>()
        tags += ExifTagEntry(
            group = "File",
            tagName = "FileName",
            displayValue = file.name,
            category = ExifTagCategory.OTHER,
            writable = false,
            friendlyNameZh = "文件名",
        )
        tags += ExifTagEntry(
            group = "File",
            tagName = "FileSize",
            displayValue = "$fileSizeBytes bytes",
            category = ExifTagCategory.OTHER,
            writable = false,
            friendlyNameZh = ExifTagCatalog.friendlyNameZh("FileSize"),
        )
        fileModifiedTime?.let { mtime ->
            tags += ExifTagEntry(
                group = "File",
                tagName = "FileModifyDate",
                displayValue = mtime.toDisplayString(),
                category = ExifTagCategory.TIME,
                writable = false,
                friendlyNameZh = ExifTagCatalog.friendlyNameZh("FileModifyDate"),
            )
        }

        var embeddedTime: LocalDateTimeParts? = null
        var location: GeoLocation? = null
        val ext = file.extension.lowercase()
        if (file.exists() && kind == MediaKind.VIDEO && ext in MP4_CONTAINER_EXTS) {
            runCatching {
                FileRandomAccessByteStore(file, readOnly = true).use { store ->
                    val info = Mp4BoxPatcher.inspect(store)
                    val appleParsed = TimestampResolver.parseRawDateTime(info.appleCreationDateRaw)
                    embeddedTime = appleParsed?.first ?: info.mvhdCreationUtcEpochSeconds?.let { utc ->
                        LocalDateTimeParts.fromUtcEpochSeconds(utc, tzOffsetMinutes)
                    }
                    location = info.location
                    info.appleCreationDateRaw?.let { raw ->
                        tags += ExifTagEntry(
                            group = "Keys",
                            tagName = "CreationDate",
                            displayValue = raw,
                            category = ExifTagCategory.TIME,
                            writable = true,
                            friendlyNameZh = ExifTagCatalog.friendlyNameZh("CreationDate"),
                        )
                    }
                    embeddedTime?.let { dt ->
                        tags += ExifTagEntry(
                            group = "QuickTime",
                            tagName = "CreateDate",
                            displayValue = dt.toExifWithTzString(tzOffsetMinutes),
                            category = ExifTagCategory.TIME,
                            writable = true,
                            friendlyNameZh = ExifTagCatalog.friendlyNameZh("CreateDate"),
                        )
                    }
                    location?.let { loc ->
                        tags += ExifTagEntry(
                            group = "UserData",
                            tagName = "GPSCoordinates",
                            displayValue = GeoCoordinateUtils.formatIso6709(loc),
                            category = ExifTagCategory.LOCATION,
                            writable = true,
                            friendlyNameZh = ExifTagCatalog.friendlyNameZh("GPSCoordinates"),
                        )
                    }
                }
            }
        }

        return SingleFileMetadataDump(
            filePath = file.absolutePath,
            fileName = file.name,
            fileSizeBytes = fileSizeBytes,
            kind = kind,
            fileModifiedTime = fileModifiedTime,
            embeddedCaptureTime = embeddedTime,
            location = location,
            isMotionPhotoWarning = file.name.startsWith("MVIMG_", ignoreCase = true),
            loadedViaExifTool = false,
            tags = tags.sortedBy { it.category.ordinal },
        )
    }

    private fun extractPrimaryCaptureTime(
        byQualified: Map<String, String>,
        byTag: Map<String, String>,
    ): LocalDateTimeParts? {
        val candidates = listOf(
            byQualified["ExifIFD:DateTimeOriginal"],
            byQualified["EXIF:DateTimeOriginal"],
            byTag["DateTimeOriginal"],
            byQualified["Keys:CreationDate"],
            byTag["CreationDate"],
            byQualified["ExifIFD:CreateDate"],
            byQualified["EXIF:CreateDate"],
            byQualified["QuickTime:CreateDate"],
            byTag["CreateDate"],
            byTag["MediaCreateDate"],
        )
        for (raw in candidates) {
            val parsed = TimestampResolver.parseRawDateTime(raw)?.first
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractPrimaryTzOffsetMinutes(
        byQualified: Map<String, String>,
        byTag: Map<String, String>,
    ): Int? {
        val explicitOffsets = listOf(
            byQualified["ExifIFD:OffsetTimeOriginal"],
            byQualified["EXIF:OffsetTimeOriginal"],
            byTag["OffsetTimeOriginal"],
            byQualified["ExifIFD:OffsetTimeDigitized"],
            byTag["OffsetTimeDigitized"],
            byQualified["ExifIFD:OffsetTime"],
            byTag["OffsetTime"],
        )
        for (raw in explicitOffsets) {
            if (!raw.isNullOrBlank()) {
                LocalDateTimeParts.parseTzOffsetMinutes(raw)?.let { return it }
            }
        }
        val dateWithTzCandidates = listOf(
            byQualified["Keys:CreationDate"],
            byTag["CreationDate"],
            byQualified["ExifIFD:DateTimeOriginal"],
            byTag["DateTimeOriginal"],
        )
        for (raw in dateWithTzCandidates) {
            TimestampResolver.parseRawDateTime(raw)?.second?.let { return it }
        }
        return null
    }

    private fun extractTimeFromTagChanges(tagChanges: Map<String, String>): LocalDateTimeParts? {
        val priorityKeys = listOf("DateTimeOriginal", "CreationDate", "CreateDate")
        for (suffix in priorityKeys) {
            val matched = tagChanges.entries.firstOrNull { (k, v) ->
                v.isNotBlank() && k.substringAfter(':').equals(suffix, ignoreCase = true)
            }?.value
            val parsed = TimestampResolver.parseRawDateTime(matched)?.first
            if (parsed != null) return parsed
        }
        return null
    }

    /** 从 ExifTool `-c %.6f` 的标签表中精准解析 WGS-84 经纬度与海拔 */
    internal fun extractGeoLocation(byTag: Map<String, String>): GeoLocation? {
        // 1. 优先解析单独的 GPSLatitude + GPSLongitude（适用于 JPG/HEIC/PNG/DNG 与 Composite）
        val latRaw = byTag["GPSLatitude"]
        val lngRaw = byTag["GPSLongitude"]
        if (!latRaw.isNullOrBlank() && !lngRaw.isNullOrBlank()) {
            val lat = parseSignedDecimalCoord(latRaw, byTag["GPSLatitudeRef"], negativeHemispheres = setOf("S", "SOUTH"))
            val lng = parseSignedDecimalCoord(lngRaw, byTag["GPSLongitudeRef"], negativeHemispheres = setOf("W", "WEST"))
            if (lat != null && lng != null) {
                val alt = parseAltitude(byTag["GPSAltitude"], byTag["GPSAltitudeRef"])
                val loc = GeoLocation(lat, lng, alt)
                if (loc.isValid()) return loc
            }
        }

        // 2. 次选视频 GPSCoordinates 或 Composite:GPSPosition（可能是 ISO-6709 或 "31.230400 N, 121.473700 E"）
        val coordsRaw = byTag["GPSCoordinates"] ?: byTag["GPSPosition"] ?: return null
        GeoCoordinateUtils.parseIso6709(coordsRaw)?.let { return it }

        val parts = coordsRaw.split(",").map { it.trim() }
        if (parts.size >= 2) {
            val lat = parseSignedDecimalCoord(parts[0], null, negativeHemispheres = setOf("S", "SOUTH"))
            val lng = parseSignedDecimalCoord(parts[1], null, negativeHemispheres = setOf("W", "WEST"))
            val alt = parts.getOrNull(2)?.let { parseAltitude(it, null) }
            if (lat != null && lng != null) {
                val loc = GeoLocation(lat, lng, alt)
                if (loc.isValid()) return loc
            }
        }
        return null
    }

    private fun parseSignedDecimalCoord(
        rawValue: String,
        refValue: String?,
        negativeHemispheres: Set<String>,
    ): Double? {
        val trimmed = rawValue.trim()
        val numMatch = Regex("""([+\-]?\d+(?:\.\d+)?)""").find(trimmed) ?: return null
        var value = numMatch.groupValues[1].toDoubleOrNull() ?: return null
        val upperRaw = trimmed.uppercase()
        val upperRef = refValue?.trim()?.uppercase().orEmpty()
        val isNegativeHemisphere = negativeHemispheres.any { h ->
            upperRaw.endsWith(" $h") || upperRaw.endsWith(h) || upperRef == h || upperRef.startsWith(h)
        }
        if (isNegativeHemisphere && value > 0.0) value = -value
        return value
    }

    private fun parseAltitude(altRaw: String?, refRaw: String?): Double? {
        if (altRaw.isNullOrBlank()) return null
        val m = Regex("""([+\-]?\d+(?:\.\d+)?)""").find(altRaw.trim()) ?: return null
        var v = m.groupValues[1].toDoubleOrNull() ?: return null
        val lowerAlt = altRaw.lowercase()
        val lowerRef = refRaw?.lowercase().orEmpty()
        if ((lowerAlt.contains("below") || lowerRef.contains("below") || lowerRef == "1") && v > 0.0) {
            v = -v
        }
        return v
    }

    private fun formatJsonElement(element: JsonElement): String = when (element) {
        is JsonPrimitive -> element.content
        is JsonArray -> element.joinToString(", ") { formatJsonElement(it) }
        is JsonObject -> element.toString()
    }
}
