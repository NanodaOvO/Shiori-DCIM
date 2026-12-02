package io.github.nanodaovo.shioridcim.android.engine

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

/**
 * ============================================================================
 * Android 端「时光机」撤销历史持久化与一键回滚管理器
 *
 * 与 Windows 桌面端共享完全一致的 `UndoBatchRecord` / `UndoFileSnapshot` 模型，
 * 存在 App 私有目录 `filesDir/undo_history.json` 中，零数据库驱动负担，最多保留最近 100 批！
 * ============================================================================
 */
class AndroidUndoManager(
    private val storageFile: File,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun storagePath(): String = storageFile.absolutePath

    fun loadHistory(): List<UndoBatchRecord> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<UndoBatchRecord>>(storageFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun appendRecord(record: UndoBatchRecord) {
        val current = loadHistory().toMutableList()
        current.add(0, record)
        saveAll(current.take(100))
    }

    fun clearHistory() {
        if (storageFile.exists()) storageFile.delete()
    }

    /** 一键还原指定批次（同步还原内嵌拍摄时间、原 GPS、原文件 mtime 并刷新 Android 系统相册） */
    suspend fun restoreBatch(
        context: Context,
        batchId: String,
        onProgress: (done: Int, total: Int, logLine: String) -> Unit = { _, _, _ -> },
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val all = loadHistory().toMutableList()
        val idx = all.indexOfFirst { it.batchId == batchId }
        if (idx < 0) return@withContext 0 to 0

        val batch = all[idx]
        var okCount = 0
        var failCount = 0
        val refreshTargets = mutableListOf<AndroidMediaStoreRefresher.RefreshTarget>()

        batch.snapshots.forEachIndexed { i, snap ->
            val file = File(snap.filePath)
            if (!file.exists()) {
                failCount++
                onProgress(i + 1, batch.snapshots.size, "[跳过] 文件已被移动或删除: ${snap.fileName}")
                return@forEachIndexed
            }

            val origMtime = snap.originalFileModifiedTime
            val origLoc = snap.originalLocation
            val targetTime = snap.originalCaptureTime ?: origMtime
            val gpsChanged = origLoc != snap.appliedNewLocation
            val ext = file.extension.lowercase(Locale.ROOT)
            val isMp4Like = snap.kind == MediaKind.VIDEO && ext in setOf("mp4", "mov", "m4v", "3gp")

            val (ok, msg) = when {
                // 1. 单图 EXIF 精修 / 隐私脱敏快照：逐项无损恢复原始标签与 mtime！
                snap.kind == MediaKind.IMAGE && snap.originalRawTags.isNotEmpty() -> {
                    AndroidExifEditorEngine.restoreImageRawTags(file, snap)
                }
                // 2. 视频：若原本无 GPS 但新写入了 GPS，则无损剥离新增的 GPS 并回填原时间（原本无拍摄时间则同步清零 mvhd！）
                snap.kind == MediaKind.VIDEO && gpsChanged && origLoc == null -> {
                    val res = AndroidMetadataWriter.remuxVideoWithLocationAtomic(
                        sourceFile = file,
                        location = null,
                        captureTime = snap.originalCaptureTime,
                        tzOffsetMinutes = snap.tzOffsetMinutes,
                    )
                    if (res.first && snap.originalCaptureTime == null && isMp4Like) {
                        runCatching {
                            FileRandomAccessByteStore(file, readOnly = false).use { store ->
                                Mp4BoxPatcher.clearCreationTimeInPlace(store)
                            }
                        }
                    }
                    if (res.first && origMtime != null) {
                        file.setLastModified(origMtime.toUtcEpochMillis(snap.tzOffsetMinutes))
                    }
                    res.first to if (res.first) "已还原视频无 GPS 状态与原时间" else res.second
                }
                // 3. 批量修复 / 视频还原原本存在的内嵌拍摄时间或原有 GPS
                snap.originalCaptureTime != null || (gpsChanged && origLoc != null) -> {
                    AndroidMetadataWriter.applySingleFile(
                        file = file,
                        kind = snap.kind,
                        newTime = targetTime,
                        tzOffsetMinutes = snap.tzOffsetMinutes,
                        newLocation = if (gpsChanged && origLoc != null) origLoc else null,
                        fallbackTimeForMuxer = targetTime,
                    )
                }
                // 4. 【修复 BUG-007】原文件原本没有内嵌拍摄时间（如 mvhd=0000:00:00 的视频或无 EXIF 照片）：
                //    必须把批量修复写入的 mvhd/tkhd/mdhd 清零（或清除新增的 EXIF 日期），再把磁盘 mtime 还原回去！
                snap.appliedNewTime != null -> {
                    val embeddedClearedNote = when {
                        isMp4Like -> {
                            val clearRes = runCatching {
                                FileRandomAccessByteStore(file, readOnly = false).use { store ->
                                    Mp4BoxPatcher.clearCreationTimeInPlace(store)
                                }
                            }.getOrNull()
                            if (clearRes?.success == true) "已清零 ${clearRes.patchedBoxes} 个 MP4 时间盒" else null
                        }
                        snap.kind == MediaKind.IMAGE && ext in setOf("jpg", "jpeg", "png", "webp", "dng") -> {
                            runCatching {
                                val exif = ExifInterface(file)
                                val xmp = exif.getAttribute(ExifInterface.TAG_XMP).orEmpty()
                                val isMotion = file.name.startsWith("MVIMG_", true) ||
                                    file.name.endsWith(".MP.jpg", true) ||
                                    xmp.contains("MotionPhoto=\"1\"") ||
                                    xmp.contains("MicroVideo=\"1\"")
                                if (!isMotion) {
                                    listOf(
                                        ExifInterface.TAG_DATETIME_ORIGINAL,
                                        ExifInterface.TAG_DATETIME_DIGITIZED,
                                        ExifInterface.TAG_DATETIME,
                                        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                                        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
                                        ExifInterface.TAG_OFFSET_TIME,
                                    ).forEach { exif.setAttribute(it, null) }
                                    exif.saveAttributes()
                                    "已清除新增 EXIF 拍摄时间"
                                } else null
                            }.getOrNull()
                        }
                        else -> null
                    }
                    val touched = origMtime?.let { file.setLastModified(it.toUtcEpochMillis(snap.tzOffsetMinutes)) } ?: true
                    if (touched || embeddedClearedNote != null) {
                        val parts = listOfNotNull(
                            embeddedClearedNote,
                            origMtime?.let { "已还原修改时间 ${it.toDisplayString()}" },
                        )
                        true to parts.joinToString(" + ").ifEmpty { "已还原无拍摄时间状态" }
                    } else {
                        false to "无法还原时间（请检查存储权限）"
                    }
                }
                origMtime != null -> {
                    val touched = file.setLastModified(origMtime.toUtcEpochMillis(snap.tzOffsetMinutes))
                    if (touched) true to "已还原原修改时间 ${origMtime.toDisplayString()}"
                    else false to "无法还原修改时间（请检查存储权限）"
                }
                else -> false to "无原始时间记录"
            }

            if (ok) {
                okCount++
                // 若原文件原本没有内嵌拍摄时间但记录了原 mtime，再次确保磁盘 mtime 精准一致
                if (origMtime != null && snap.originalCaptureTime == null) {
                    file.setLastModified(origMtime.toUtcEpochMillis(snap.tzOffsetMinutes))
                }
                refreshTargets.add(
                    AndroidMediaStoreRefresher.RefreshTarget(
                        file = file,
                        isVideo = snap.kind == MediaKind.VIDEO,
                        targetTime = snap.originalCaptureTime,
                        tzOffsetMinutes = snap.tzOffsetMinutes,
                        fallbackMtime = origMtime,
                    )
                )
                onProgress(i + 1, batch.snapshots.size, "[已还原] ${snap.fileName} -> $msg")
            } else {
                failCount++
                onProgress(i + 1, batch.snapshots.size, "[还原失败] ${snap.fileName} -> $msg")
            }
        }

        if (refreshTargets.isNotEmpty()) {
            onProgress(batch.snapshots.size, batch.snapshots.size, "正在刷新系统媒体库索引（${refreshTargets.size} 项）...")
            AndroidMediaStoreRefresher.refreshBatch(
                context = context,
                items = refreshTargets,
            )
        }

        if (okCount > 0) {
            all[idx] = batch.copy(restored = true)
            saveAll(all)
        }
        okCount to failCount
    }

    private fun saveAll(records: List<UndoBatchRecord>) {
        storageFile.parentFile?.mkdirs()
        storageFile.writeText(json.encodeToString(records), Charsets.UTF_8)
    }

    companion object {
        fun defaultFor(context: Context): AndroidUndoManager {
            return AndroidUndoManager(File(context.filesDir, "undo_history.json"))
        }
    }
}
