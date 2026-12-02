package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * ============================================================================
 * “时光机”撤销历史持久化管理器
 *
 * 将每次批量修改前的元数据快照保存为纯 JSON 文件（由 `DesktopAppPaths.undoHistoryFile()` 托管），
 * 零数据库驱动依赖、跨平台通用、可直接用记事本查看，并支持“一键还原整批修改”！
 * ============================================================================
 */
class UndoHistoryManager(
    private val storageFile: File = defaultStorageFile(),
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    /** 读取全部历史批次（最新的排在最上面） */
    fun loadHistory(): List<UndoBatchRecord> {
        if (!storageFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<UndoBatchRecord>>(storageFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    /** 追加一条新的批量操作撤销记录（最多保留最近 100 批，防止文件无限膨胀） */
    fun appendRecord(record: UndoBatchRecord) {
        val current = loadHistory().toMutableList()
        current.add(0, record)
        val trimmed = current.take(100)
        saveAll(trimmed)
    }

    /**
     * 一键还原指定批次：把该批所有文件恢复到修改前的拍摄时间、修改日期与地理位置！
     */
    suspend fun restoreBatch(
        batchId: String,
        toolChain: ToolChainStatus,
        onProgress: (done: Int, total: Int, logLine: String) -> Unit = { _, _, _ -> },
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val all = loadHistory().toMutableList()
        val idx = all.indexOfFirst { it.batchId == batchId }
        if (idx < 0) return@withContext 0 to 0

        val batch = all[idx]
        var restoredOk = 0
        var failed = 0

        batch.snapshots.forEachIndexed { i, snap ->
            val file = File(snap.filePath)
            if (!file.exists()) {
                failed++
                onProgress(i + 1, batch.snapshots.size, "[跳过] 文件已被移动或删除: ${snap.fileName}")
                return@forEachIndexed
            }

            // 优先判断是否属于单文件 EXIF 精修（含原始标签快照或 GPS 清除/新增变更）
            val origMtime = snap.originalFileModifiedTime
            val origLoc = snap.originalLocation
            val targetTime = snap.originalCaptureTime ?: origMtime
            val hasRawTagDiffs = snap.originalRawTags.isNotEmpty() || snap.appliedRawTags.isNotEmpty()
            val gpsChanged = origLoc != snap.appliedNewLocation
            val gpsWasClearedOrAdded = gpsChanged && (origLoc == null || snap.appliedNewLocation == null)

            val res = if (hasRawTagDiffs || gpsWasClearedOrAdded) {
                if (!toolChain.hasExifTool) {
                    false to "还原自定义 EXIF 标签或 GPS 清除记录需要 ExifTool，当前未检测到"
                } else {
                    val args = DesktopExifEditorEngine.buildUndoRestoreArgs(file, snap)
                    val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, args)
                    if (!cmd.isSuccess) {
                        false to "ExifTool 还原失败: ${cmd.combinedOutput}"
                    } else {
                        if (origMtime != null) {
                            ExternalTools.setFileTimestamps(file, origMtime, snap.tzOffsetMinutes)
                        }
                        true to "已还原 ${snap.originalRawTags.size} 项标签与原时间/GPS"
                    }
                }
            } else if (snap.originalCaptureTime != null || (gpsChanged && origLoc != null)) {
                DesktopMetadataWriter.applySingleFile(
                    file = file,
                    kind = snap.kind,
                    newTime = targetTime,
                    tzOffsetMinutes = snap.tzOffsetMinutes,
                    newLocation = if (gpsChanged && origLoc != null) origLoc else null,
                    toolChain = toolChain,
                    fastMp4InPlaceOnly = false,
                )
            } else if (snap.appliedNewTime != null) {
                // 【修复 BUG-007】原文件原本没有内嵌拍摄时间（如 mvhd=0000:00:00 的视频或无 EXIF 照片）：
                // 同步清零新写入的 MP4 容器时间盒或清除新增 EXIF 日期，再精准还原原文件 mtime！
                val ext = file.extension.lowercase()
                val clearedNote = when {
                    snap.kind == MediaKind.VIDEO && ext in setOf("mp4", "mov", "m4v", "3gp") -> {
                        val clearRes = runCatching {
                            FileRandomAccessByteStore(file, readOnly = false).use { store ->
                                Mp4BoxPatcher.clearCreationTimeInPlace(store)
                            }
                        }.getOrNull()
                        if (clearRes?.success == true) "已清零 ${clearRes.patchedBoxes} 个 MP4 时间盒" else null
                    }
                    snap.kind == MediaKind.IMAGE && toolChain.hasExifTool -> {
                        val clearArgs = listOf(
                            "-overwrite_original",
                            "-EXIF:DateTimeOriginal=",
                            "-EXIF:CreateDate=",
                            "-EXIF:ModifyDate=",
                            "-EXIF:OffsetTimeOriginal=",
                            "-EXIF:OffsetTimeDigitized=",
                            "-EXIF:OffsetTime=",
                            file.absolutePath,
                        )
                        val cmd = ExternalTools.runExifTool(toolChain.exifToolPath!!, clearArgs)
                        if (cmd.isSuccess) "已清除新增 EXIF 拍摄时间" else null
                    }
                    else -> null
                }
                if (origMtime != null) {
                    ExternalTools.setFileTimestamps(file, origMtime, snap.tzOffsetMinutes)
                }
                val parts = listOfNotNull(
                    clearedNote,
                    origMtime?.let { "已还原修改时间 ${it.toDisplayString()}" },
                )
                true to parts.joinToString(" + ").ifEmpty { "已还原无拍摄时间状态" }
            } else if (origMtime != null) {
                // 原来没有内嵌拍摄时间，先把 mtime 精准还原回去
                ExternalTools.setFileTimestamps(file, origMtime, snap.tzOffsetMinutes)
                true to "已还原原修改时间 ${origMtime.toDisplayString()}"
            } else {
                false to "无原始时间记录"
            }

            if (res.first) {
                restoredOk++
                onProgress(i + 1, batch.snapshots.size, "[已还原] ${snap.fileName} -> ${res.second}")
            } else {
                failed++
                onProgress(i + 1, batch.snapshots.size, "[还原失败] ${snap.fileName} -> ${res.second}")
            }
        }

        // 标记该批次为“已还原”
        if (restoredOk > 0) {
            all[idx] = batch.copy(restored = true)
            saveAll(all)
        }
        restoredOk to failed
    }

    /** 清空全部历史记录 */
    fun clearHistory() {
        if (storageFile.exists()) storageFile.delete()
    }

    private fun saveAll(records: List<UndoBatchRecord>) {
        storageFile.parentFile?.mkdirs()
        storageFile.writeText(json.encodeToString(records), Charsets.UTF_8)
    }

    companion object {
        fun defaultStorageFile(): File = DesktopAppPaths.undoHistoryFile()
    }
}
