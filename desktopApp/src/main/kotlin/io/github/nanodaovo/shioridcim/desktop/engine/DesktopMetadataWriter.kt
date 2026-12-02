package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.domain.UndoFileSnapshot
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * ============================================================================
 * Windows 端批量元数据写入与回滚执行引擎
 *
 * 负责将用户在 Diff 预览表中确认好的 `List<RepairPlanItem>` 真正安全落盘：
 * 1. 视频（MP4/MOV/M4V/3GP）：
 *    - 极速模式（默认）：纯改时间且不涉及写 GPS 时，直接走 `Mp4BoxPatcher` 10ms 原位修补！
 *    - 全标签模式 / 需要写 GPS 时：调用 ExifTool `-api QuickTimeUTC` 双写 `Keys:CreationDate` +
 *      `mvhd/tkhd/mdhd` + `UserData:GPSCoordinates` (`udta/©xyz`) + `Keys:GPSCoordinates`！
 * 2. 图片（JPG/HEIC/PNG/WebP/DNG）：
 *    - 通过 ExifTool 写入 `DateTimeOriginal`/`CreateDate`/`ModifyDate` + `OffsetTime*` + GPS（含 N/S/E/W Ref）！
 * 3. 文件系统时间同步：
 *    - 全部同步更新 `LastWriteTime`（修改日期）与 `CreationTime`（创建日期）！
 * 4. 时光机快照：
 *    - 每批执行完毕自动生成 `UndoBatchRecord`，随时支持一键回滚到修改前！
 * ============================================================================
 */
object DesktopMetadataWriter {

    private val MP4_EXTS = setOf("mp4", "mov", "m4v", "3gp")
    private val EXIF_IMAGE_EXTS = setOf("jpg", "jpeg", "heic", "heif", "png", "webp", "dng")

    /** 单批执行统计摘要 */
    data class BatchExecuteSummary(
        val successCount: Int,
        val skippedCount: Int,
        val failedCount: Int,
        val undoRecord: UndoBatchRecord?,
    )

    /**
     * 执行批量修复计划
     *
     * @param plans              经过预览确认的修改计划清单
     * @param operationTitle     本次操作名称（会写入时光机撤销日志）
     * @param directoryPath      当前操作目录路径
     * @param toolChain          外部工具链状态
     * @param fastMp4InPlaceOnly true=纯改时间的 MP4 优先 10ms 零拷贝原位修补；false=强制用 ExifTool 全标签双写
     * @param onProgress         实时进度回调（供 UI 刷新进度条与底部日志）
     */
    suspend fun executeRepairPlan(
        plans: List<RepairPlanItem>,
        operationTitle: String,
        directoryPath: String,
        toolChain: ToolChainStatus,
        fastMp4InPlaceOnly: Boolean = false,
        onProgress: (done: Int, total: Int, logLine: String) -> Unit = { _, _, _ -> },
    ): BatchExecuteSummary = withContext(Dispatchers.IO) {
        val actionable = plans.filter { it.willModify && (it.newTime != null || it.newLocation != it.file.location) }
        val skipped = plans.size - actionable.size
        if (actionable.isEmpty()) {
            return@withContext BatchExecuteSummary(0, skipped, 0, null)
        }

        var okCount = 0
        var failCount = 0
        val snapshots = mutableListOf<UndoFileSnapshot>()

        actionable.forEachIndexed { idx, plan ->
            val file = File(plan.file.path)
            if (!file.exists()) {
                failCount++
                onProgress(idx + 1, actionable.size, "[跳过] 文件不存在: ${plan.file.fileName}")
                return@forEachIndexed
            }

            val needWriteLocation = plan.newLocation != null && plan.newLocation != plan.file.location
            val res = applySingleFile(
                file = file,
                kind = plan.file.kind,
                newTime = plan.newTime,
                tzOffsetMinutes = plan.tzOffsetMinutes,
                newLocation = if (needWriteLocation) plan.newLocation else null,
                toolChain = toolChain,
                fastMp4InPlaceOnly = fastMp4InPlaceOnly,
                hasExistingGps = plan.file.location != null,
            )

            if (res.first) {
                okCount++
                snapshots.add(
                    UndoFileSnapshot(
                        filePath = file.absolutePath,
                        fileName = file.name,
                        kind = plan.file.kind,
                        originalCaptureTime = plan.file.embeddedCaptureTime,
                        originalFileModifiedTime = plan.file.fileModifiedTime,
                        originalLocation = plan.file.location,
                        appliedNewTime = plan.newTime,
                        appliedNewLocation = if (needWriteLocation) plan.newLocation else plan.file.location,
                        tzOffsetMinutes = plan.tzOffsetMinutes,
                    )
                )
                onProgress(idx + 1, actionable.size, "[成功] ${file.name} -> ${res.second}")
            } else {
                failCount++
                onProgress(idx + 1, actionable.size, "[失败] ${file.name} -> ${res.second}")
            }
        }

        val nowParts = LocalDateTimeParts.fromUtcEpochSeconds(System.currentTimeMillis() / 1_000L)
        val undoRecord = if (snapshots.isNotEmpty()) {
            UndoBatchRecord(
                batchId = "batch_${System.currentTimeMillis()}",
                createdAtDisplay = nowParts.toDisplayString(),
                operationTitle = operationTitle,
                directoryPath = directoryPath,
                snapshots = snapshots,
                restored = false,
            )
        } else {
            null
        }

        BatchExecuteSummary(okCount, skipped, failCount, undoRecord)
    }

    /**
     * 对单个文件写入新拍摄时间/地理位置并对齐文件系统 mtime & CreationTime
     */
    suspend fun applySingleFile(
        file: File,
        kind: MediaKind,
        newTime: LocalDateTimeParts?,
        tzOffsetMinutes: Int,
        newLocation: GeoLocation?,
        toolChain: ToolChainStatus,
        fastMp4InPlaceOnly: Boolean,
        hasExistingGps: Boolean = false,
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val ext = file.extension.lowercase()
        val tzStr = LocalDateTimeParts.formatTzOffset(tzOffsetMinutes)

        try {
            // ---------- 情况 1：MP4 / MOV 视频 ----------
            if (kind == MediaKind.VIDEO && ext in MP4_EXTS) {
                val canUseFastInPlace = newLocation == null && (fastMp4InPlaceOnly || !toolChain.hasExifTool)
                if (canUseFastInPlace && newTime != null) {
                    // 极速 10ms 零拷贝原位修改 mvhd/tkhd/mdhd 与已有定长苹果带时区时间
                    val patchRes = FileRandomAccessByteStore(file, readOnly = false).use { store ->
                        Mp4BoxPatcher.patchCreationTimeInPlace(
                            store = store,
                            utcEpochSeconds = newTime.toUtcEpochSeconds(tzOffsetMinutes),
                            tzOffsetMinutes = tzOffsetMinutes,
                        )
                    }
                    if (!patchRes.success) {
                        return@withContext false to patchRes.message
                    }
                    ExternalTools.setFileTimestamps(file, newTime, tzOffsetMinutes)
                    val appleNote = if (patchRes.patchedAppleDateTags > 0) "+${patchRes.patchedAppleDateTags}苹果时间" else ""
                    return@withContext true to "${newTime.toDisplayString()} (极速原位 ${patchRes.patchedBoxes} 盒$appleNote)"
                } else {
                    if (!toolChain.hasExifTool) {
                        return@withContext false to "写入视频 GPS 或全标签需要 ExifTool，当前未检测到 exiftool.exe"
                    }
                    val args = mutableListOf("-overwrite_original", "-api", "QuickTimeUTC")
                    if (newTime != null) {
                        val exifTz = newTime.toExifWithTzString(tzOffsetMinutes)
                        args += listOf(
                            "-Keys:CreationDate=$exifTz",
                            "-QuickTime:CreateDate=$exifTz",
                            "-QuickTime:ModifyDate=$exifTz",
                            "-QuickTime:TrackCreateDate=$exifTz",
                            "-QuickTime:TrackModifyDate=$exifTz",
                            "-QuickTime:MediaCreateDate=$exifTz",
                            "-QuickTime:MediaModifyDate=$exifTz",
                        )
                    }
                    if (newLocation != null) {
                        val isoGps = GeoCoordinateUtils.formatIso6709(newLocation)
                        // 双写：UserData 给小米/安卓相册读，Keys 给苹果/谷歌读
                        args += listOf(
                            "-UserData:GPSCoordinates=$isoGps",
                            "-Keys:GPSCoordinates=$isoGps",
                        )
                    }
                    args += file.absolutePath
                    val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, args)
                    if (!cmd.isSuccess) {
                        return@withContext false to "ExifTool 写入失败: ${cmd.combinedOutput}"
                    }
                    if (newTime != null) {
                        ExternalTools.setFileTimestamps(file, newTime, tzOffsetMinutes)
                    }
                    val gpsInfo = if (newLocation != null) " + GPS" else ""
                    return@withContext true to "${newTime?.toDisplayString() ?: "保持原时间"}$gpsInfo (ExifTool 双写)"
                }
            }

            // ---------- 情况 2：可写 EXIF 的图片 ----------
            if (kind == MediaKind.IMAGE && ext in EXIF_IMAGE_EXTS) {
                if (toolChain.hasExifTool) {
                    val args = mutableListOf("-overwrite_original")
                    if (newTime != null) {
                        val exifStr = newTime.toExifString()
                        args += listOf(
                            "-EXIF:DateTimeOriginal=$exifStr",
                            "-EXIF:CreateDate=$exifStr",
                            "-EXIF:ModifyDate=$exifStr",
                            "-EXIF:OffsetTimeOriginal=$tzStr",
                            "-EXIF:OffsetTimeDigitized=$tzStr",
                            "-EXIF:OffsetTime=$tzStr",
                        )
                        // 【M4.1 对齐 M3.3.2】若照片带 GPS（原有或本次补写），同步换算写入纯 UTC GPSDateStamp / GPSTimeStamp，防止拍摄时间与卫星时间分裂！
                        if (hasExistingGps || newLocation != null) {
                            args += listOf(
                                "-EXIF:GPSDateStamp=${newTime.toUtcGpsDateStamp(tzOffsetMinutes)}",
                                "-EXIF:GPSTimeStamp=${newTime.toUtcGpsTimeStamp(tzOffsetMinutes)}",
                            )
                        }
                    }
                    if (newLocation != null) {
                        val latRef = if (newLocation.latitude >= 0.0) "N" else "S"
                        val lngRef = if (newLocation.longitude >= 0.0) "E" else "W"
                        args += listOf(
                            "-EXIF:GPSLatitude=${abs(newLocation.latitude)}",
                            "-EXIF:GPSLatitudeRef=$latRef",
                            "-EXIF:GPSLongitude=${abs(newLocation.longitude)}",
                            "-EXIF:GPSLongitudeRef=$lngRef",
                        )
                        newLocation.altitude?.let { alt ->
                            args += listOf(
                                "-EXIF:GPSAltitude=${abs(alt)}",
                                "-EXIF:GPSAltitudeRef=${if (alt >= 0.0) 0 else 1}",
                            )
                        }
                    }
                    args += file.absolutePath
                    val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, args)
                    if (!cmd.isSuccess) {
                        return@withContext false to "ExifTool 写入图片失败: ${cmd.combinedOutput}"
                    }
                    if (newTime != null) {
                        ExternalTools.setFileTimestamps(file, newTime, tzOffsetMinutes)
                    }
                    val gpsInfo = if (newLocation != null) " + GPS" else ""
                    return@withContext true to "${newTime?.toDisplayString() ?: "保持原时间"}$gpsInfo (EXIF + mtime)"
                } else {
                    // 无 ExifTool 时降级为仅同步文件系统时间戳
                    if (newTime != null) {
                        ExternalTools.setFileTimestamps(file, newTime, tzOffsetMinutes)
                        return@withContext true to "${newTime.toDisplayString()} (未装 ExifTool，仅改 mtime)"
                    }
                    return@withContext false to "未检测到 ExifTool，无法写入图片 GPS"
                }
            }

            // ---------- 情况 3：GIF/AVI 等其他格式 -> 仅改文件修改时间 ----------
            if (newTime != null) {
                ExternalTools.setFileTimestamps(file, newTime, tzOffsetMinutes)
                return@withContext true to "${newTime.toDisplayString()} (仅更新文件修改时间)"
            }
            return@withContext false to "不支持对该格式仅写入 GPS"
        } catch (e: Exception) {
            return@withContext false to "写入异常: ${e.message}"
        }
    }
}
