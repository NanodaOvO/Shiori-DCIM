package io.github.nanodaovo.shioridcim.android.engine

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * ============================================================================
 * Android 图库基础高频操作引擎（原图分享 / 系统收藏 / 系统回收站 / 移动复制相册）
 * ============================================================================
 */
object AndroidGalleryActions {

    /**
     * 1. 原图分享（支持单选 ACTION_SEND 与多选 ACTION_SEND_MULTIPLE）
     * 直接传递 MediaStore 原始 `content://media/...` 文件流 URI（零二次压缩！）
     */
    fun shareMedia(context: Context, items: List<AndroidMediaItem>) {
        if (items.isEmpty()) return
        val hasImages = items.any { !it.isVideo }
        val hasVideos = items.any { it.isVideo }
        val mime = when {
            items.size == 1 -> items.first().mimeType.ifBlank { if (items.first().isVideo) "video/*" else "image/*" }
            hasImages && hasVideos -> "*/*"
            hasVideos -> "video/*"
            else -> "image/*"
        }

        val shareIntent = if (items.size == 1) {
            val uri = items.first().toContentUri()
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("share_media", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList<Uri>(items.size)
            items.forEach { uris.add(it.toContentUri()) }
            val clip = ClipData.newRawUri("share_media", uris.first())
            for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(shareIntent, "分享 (${items.size} 项原文件)").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(chooser) }
    }

    /**
     * 2. 写入系统标准收藏状态（Android 11+ MediaStore.IS_FAVORITE）
     * 优先尝试静默直写；若 ROM 要求用户确认则返回一个 `IntentSender` 供 Activity 拉起系统确认弹窗。
     */
    fun updateSystemFavoriteOrGetPrompt(
        context: Context,
        items: List<AndroidMediaItem>,
        favorite: Boolean,
    ): Pair<Boolean, IntentSender?> {
        if (items.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false to null
        }
        val uris = items.map { it.toContentUri() }
        // 尝试直接更新（具备 MANAGE_EXTERNAL_STORAGE 时部分机型可直接生效）
        val directOk = runCatching {
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_FAVORITE, if (favorite) 1 else 0)
            }
            uris.all { uri -> context.contentResolver.update(uri, cv, null, null) > 0 }
        }.getOrDefault(false)
        if (directOk) return true to null

        // 标准 Android 11+ 系统收藏授权请求（100% 同步系统 MediaStore IS_FAVORITE）
        val sender = runCatching {
            MediaStore.createFavoriteRequest(context.contentResolver, uris, favorite).intentSender
        }.getOrNull()
        return false to sender
    }

    /**
     * 4. 移入系统 30 天回收站（最近删除）或从回收站一键还原（Android 11+ 标准 API）
     */
    fun createSystemTrashRequest(
        context: Context,
        items: List<AndroidMediaItem>,
        moveToTrash: Boolean,
    ): IntentSender? {
        if (items.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = items.map { it.toContentUri() }
        return runCatching {
            MediaStore.createTrashRequest(context.contentResolver, uris, moveToTrash).intentSender
        }.getOrNull()
    }

    /**
     * 5. 在「最近删除」内永久彻底删除（Android 11+ 系统确认弹窗）
     */
    fun createPermanentDeleteRequest(
        context: Context,
        items: List<AndroidMediaItem>,
    ): IntentSender? {
        if (items.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = items.map { it.toContentUri() }
        return runCatching {
            MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
        }.getOrNull()
    }

    /** Android 8~10 或回退场景下的物理删除 + 清理 MediaStore 索引 */
    suspend fun fallbackPhysicalDelete(
        context: Context,
        items: List<AndroidMediaItem>,
    ): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (item in items) {
            val f = File(item.filePath)
            val removed = (f.exists() && f.delete()) ||
                runCatching { context.contentResolver.delete(item.toContentUri(), null, null) > 0 }.getOrDefault(false)
            if (removed) {
                deleted++
                MediaScannerConnection.scanFile(context, arrayOf(item.filePath), null, null)
            }
        }
        deleted
    }

    /** 单个被安全移动的文件迁移记录（用于 0ms 原地刷新目标相册状态） */
    data class RelocatedFileRecord(
        val originalId: Long,
        val oldPath: String,
        val newFile: File,
    )

    /** 移动/复制批量结果 */
    data class TransferSummary(
        val successCount: Int,
        val failCount: Int,
        val relocatedFiles: List<RelocatedFileRecord>,
    )

    /**
     * 6. 添加到相册（支持【移动】或【复制】到任意已有目录或新建目录，完整保留原 mtime 与 EXIF！）
     *
     * 【零丢图铁律】：
     * 严禁在移动后调用 `contentResolver.delete(oldItem.toContentUri())`！
     * Android 11+ FUSE 文件系统执行 `renameTo()` 时，系统 `MediaProvider` 会原地将旧 URI 行更新指向新文件，
     * 对其调用 `delete()` 会把目标文件连带物理删除！此处只使用 100% 非破坏性的 `MediaScannerConnection.scanFile()`。
     */
    suspend fun copyOrMoveToDirectory(
        context: Context,
        items: List<AndroidMediaItem>,
        targetDir: File,
        move: Boolean,
        tzOffsetMinutes: Int,
    ): TransferSummary = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        if (!targetDir.exists() || !targetDir.isDirectory) {
            return@withContext TransferSummary(0, items.size, emptyList())
        }

        var ok = 0
        var fail = 0
        val refreshTargets = mutableListOf<AndroidMediaStoreRefresher.RefreshTarget>()
        val relocated = mutableListOf<RelocatedFileRecord>()
        val oldPathsToScan = mutableListOf<String>()

        for (item in items) {
            val src = File(item.filePath)
            if (!src.exists() || !src.isFile) {
                fail++
                continue
            }
            // 若目标目录与原目录相同且为移动，则直接算成功跳过
            val sameDir = runCatching { src.parentFile?.canonicalPath == targetDir.canonicalPath }.getOrDefault(false)
            if (sameDir && move) {
                ok++
                continue
            }

            val destFile = resolveUniqueDestFile(targetDir, src.name)
            val origMtimeMs = src.lastModified().takeIf { it > 0L } ?: item.effectiveTimestampMs
            val targetTimeParts = if (item.effectiveTimestampMs > 0L) {
                LocalDateTimeParts.fromUtcEpochSeconds(item.effectiveTimestampMs / 1_000L, tzOffsetMinutes)
            } else {
                null
            }

            var usedCopyFallback = false
            val success = runCatching {
                if (move && src.renameTo(destFile) && destFile.exists() && destFile.length() > 0L) {
                    destFile.setLastModified(origMtimeMs)
                    true
                } else {
                    usedCopyFallback = true
                    src.copyTo(destFile, overwrite = false)
                    val copiedOk = destFile.exists() && destFile.length() == src.length()
                    if (!copiedOk) {
                        destFile.delete()
                        false
                    } else {
                        destFile.setLastModified(origMtimeMs)
                        if (move) {
                            // 仅在确认目标副本字节大小完全一致后，才安全删除旧路径源文件
                            if (src.delete()) {
                                oldPathsToScan.add(src.absolutePath)
                            }
                        }
                        true
                    }
                }
            }.getOrDefault(false)

            if (success && destFile.exists() && destFile.length() > 0L) {
                ok++
                if (move) {
                    relocated.add(
                        RelocatedFileRecord(
                            originalId = item.id,
                            oldPath = item.filePath,
                            newFile = destFile,
                        )
                    )
                    // 对 renameTo 场景若旧路径已不存在，同样登记给非破坏性 MediaScanner 通知（仅清理空路径绝不删真文件！）
                    if (!usedCopyFallback && !File(item.filePath).exists()) {
                        oldPathsToScan.add(item.filePath)
                    }
                }
                refreshTargets.add(
                    AndroidMediaStoreRefresher.RefreshTarget(
                        file = destFile,
                        isVideo = item.isVideo,
                        targetTime = targetTimeParts,
                        tzOffsetMinutes = tzOffsetMinutes,
                    )
                )
            } else {
                fail++
            }
        }

        // 1. 同步等待所有新落地文件完成 MediaStore 入库与日期更新（100% 无 delete 调用！）
        if (refreshTargets.isNotEmpty()) {
            AndroidMediaStoreRefresher.refreshBatch(context, refreshTargets)
        }
        // 2. 仅通过 100% 非破坏性的 MediaScannerConnection.scanFile 通知系统旧路径已不存在（绝不调用 contentResolver.delete！）
        val missingOldPaths = oldPathsToScan.distinct().filter { !File(it).exists() }
        if (missingOldPaths.isNotEmpty()) {
            val done = CompletableDeferred<Unit>()
            val remaining = AtomicInteger(missingOldPaths.size)
            MediaScannerConnection.scanFile(context.applicationContext, missingOldPaths.toTypedArray(), null) { _, _ ->
                if (remaining.decrementAndGet() <= 0) done.complete(Unit)
            }
            withTimeoutOrNull(2_000L) { done.await() }
        }

        TransferSummary(ok, fail, relocated)
    }

    /** 根据相册相对路径解析实际磁盘目录（默认落在 /storage/emulated/0/<relativePath>） */
    fun resolveAlbumDirectory(relativePath: String): File {
        val root = Environment.getExternalStorageDirectory()
        val clean = relativePath.trim().trim('/')
        return if (clean.isEmpty()) File(root, "Pictures") else File(root, clean)
    }

    /** 在 /storage/emulated/0/Pictures/<albumName> 下创建新相册目录 */
    fun resolveNewAlbumDirectory(albumName: String): File {
        val safeName = albumName.trim().replace(Regex("""[\\/:*?"<>|]"""), "_")
        val pics = File(Environment.getExternalStorageDirectory(), "Pictures")
        return File(pics, safeName.ifBlank { "新建相册" })
    }

    private fun resolveUniqueDestFile(dir: File, originalName: String): File {
        var candidate = File(dir, originalName)
        if (!candidate.exists()) return candidate
        val base = originalName.substringBeforeLast('.', originalName)
        val ext = originalName.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            candidate = File(dir, nextName)
            idx++
        }
        return candidate
    }
}
