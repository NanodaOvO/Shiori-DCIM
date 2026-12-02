package io.github.nanodaovo.shioridcim.android.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.provider.MediaStore
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/**
 * ============================================================================
 * Android 相册媒体库安全刷新器（标准刷新 + 可选按时间序重索引）
 *
 * 【零误删安全铁律】
 * Android 11+ 调用 `contentResolver.delete(mediaStoreUri)` 会连同磁盘物理文件一并删除！
 * 因此本刷新器严禁调用 `delete()`，一律采用 100% 无损安全链路：
 *   1. 更新文件 mtime (`File.setLastModified`)；
 *   2. 触发 `MediaScannerConnection.scanFile()` 让系统重读 EXIF / MP4 `mvhd`；
 *   3. 补写 `ContentResolver.update()` 同步 `DATE_TAKEN` 与 `DATE_MODIFIED`
 *      （强力重索引模式下按历史时间从旧到新依次写入 `DATE_ADDED`，适配微信等选图排序）。
 * ============================================================================
 */
object AndroidMediaStoreRefresher {

    /** 刷新单个已修改的文件，使系统 MediaStore 与本应用图库立即同步最新拍摄日期 */
    suspend fun refreshSingleFile(
        context: Context,
        file: File,
        isVideo: Boolean,
        targetTime: LocalDateTimeParts?,
        tzOffsetMinutes: Int,
        fallbackMtime: LocalDateTimeParts? = null,
    ) = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext

        // 1. 先确保文件系统 mtime 对齐（回滚无拍摄时间文件时使用 fallbackMtime）
        val diskMtimeMs = (targetTime ?: fallbackMtime)?.toUtcEpochMillis(tzOffsetMinutes)
        if (diskMtimeMs != null && diskMtimeMs > 0L) {
            runCatching { file.setLastModified(diskMtimeMs) }
        }

        // 2. 触发 MediaScanner 完整扫描（等待回调，最多 4 秒超时防止卡死）
        val scannedUri = scanFileAwait(context, file.absolutePath)

        // 3. 精准补写 MediaStore 里的 DATE_TAKEN / DATE_MODIFIED
        val targetUri = scannedUri ?: findMediaStoreUriByPath(context, file.absolutePath, isVideo)
        if (targetUri != null) {
            val cv = ContentValues()
            val takenMs = targetTime?.toUtcEpochMillis(tzOffsetMinutes)
            if (takenMs != null && takenMs > 0L) {
                cv.put(MediaStore.MediaColumns.DATE_TAKEN, takenMs)
            } else if (targetTime == null) {
                cv.putNull(MediaStore.MediaColumns.DATE_TAKEN)
            }
            if (diskMtimeMs != null && diskMtimeMs > 0L) {
                cv.put(MediaStore.MediaColumns.DATE_MODIFIED, diskMtimeMs / 1_000L)
            }
            if (cv.size() > 0) {
                runCatching { context.contentResolver.update(targetUri, cv, null, null) }
                runCatching { context.contentResolver.notifyChange(targetUri, null) }
            }
        }
    }

    /**
     * 批量刷新：依次安全更新 mtime、触发 MediaScanner 重扫并同步 MediaStore 字段
     */
    suspend fun refreshBatch(
        context: Context,
        items: List<RefreshTarget>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        items.forEachIndexed { idx, item ->
            refreshSingleFile(
                context = context,
                file = item.file,
                isVideo = item.isVideo,
                targetTime = item.targetTime,
                tzOffsetMinutes = item.tzOffsetMinutes,
                fallbackMtime = item.fallbackMtime,
            )
            onProgress(idx + 1, items.size)
        }
    }

    data class RefreshTarget(
        val file: File,
        val isVideo: Boolean,
        val targetTime: LocalDateTimeParts?,
        val tzOffsetMinutes: Int,
        val fallbackMtime: LocalDateTimeParts? = null,
    )

    private suspend fun scanFileAwait(context: Context, absolutePath: String): android.net.Uri? {
        return withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(absolutePath),
                    null,
                ) { _, uri ->
                    if (cont.isActive) cont.resume(uri)
                }
            }
        }
    }

    private fun findMediaStoreUriByPath(
        context: Context,
        absolutePath: String,
        isVideo: Boolean,
    ): android.net.Uri? {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DATA} = ?"
        return runCatching {
            context.contentResolver.query(collection, projection, selection, arrayOf(absolutePath), null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    ContentUris.withAppendedId(collection, id)
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
