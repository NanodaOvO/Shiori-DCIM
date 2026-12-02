package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.nanodaovo.shioridcim.android.data.AndroidAlbumSummary
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.FastThumbRequest
import io.github.nanodaovo.shioridcim.android.engine.AndroidGalleryActions
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import kotlinx.coroutines.launch
import java.io.File

/**
 * ============================================================================
 * 「添加到相册」抽屉（支持单选 & 多选，支持移动/复制切换 + 新建相册文件夹，保留原 mtime！）
 * ============================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToAlbumSheet(
    items: List<AndroidMediaItem>,
    albums: List<AndroidAlbumSummary>,
    tzOffsetMinutes: Int,
    hasAllFilesAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onCompleted: (
        message: String,
        relocated: List<AndroidGalleryActions.RelocatedFileRecord>,
        targetBucketId: Long?,
        targetBucketName: String,
        targetRelativePath: String,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var moveMode by remember { mutableStateOf(true) }
    var isWorking by remember { mutableStateOf(false) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }

    fun executeTransfer(
        targetDir: File,
        targetDisplayName: String,
        targetBucketId: Long?,
        targetRelativePath: String,
    ) {
        if (isWorking) return
        scope.launch {
            isWorking = true
            val summary = AndroidGalleryActions.copyOrMoveToDirectory(
                context = context,
                items = items,
                targetDir = targetDir,
                move = moveMode,
                tzOffsetMinutes = tzOffsetMinutes,
            )
            isWorking = false
            val baseMsg = if (moveMode) {
                a.movedResultToast.format(summary.successCount, targetDisplayName)
            } else {
                a.copiedResultToast.format(summary.successCount, targetDisplayName)
            }
            val msg = baseMsg + if (summary.failCount > 0) a.transferFailedSuffix.format(summary.failCount) else ""
            onCompleted(msg, summary.relocatedFiles, targetBucketId, targetDisplayName, targetRelativePath)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isWorking) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = a.addToAlbumTitle.format(items.size),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(enabled = !isWorking, onClick = { showNewAlbumDialog = true }) {
                    Text(a.newAlbumBtn)
                }
            }

            // 移动 / 复制 切换胶囊（精简文案确保一行内齐平）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CleanPillButton(
                    text = a.moveToAlbumPill,
                    selected = moveMode,
                    onClick = { moveMode = true },
                    modifier = Modifier.weight(1f),
                )
                CleanPillButton(
                    text = a.copyToAlbumPill,
                    selected = !moveMode,
                    onClick = { moveMode = false },
                    modifier = Modifier.weight(1f),
                )
            }

            if (!hasAllFilesAccess) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = a.transferNeedPermission,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRequestAllFilesAccess) { Text(a.grantPermission) }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isWorking) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text(if (moveMode) a.movingFilesProgress else a.copyingFilesProgress, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(albums, key = { it.bucketId }) { album ->
                        val coverReq = remember(album.coverUriString, album.coverMediaId) {
                            album.coverUriString?.let { uriStr ->
                                val fast = FastThumbRequest(
                                    mediaId = album.coverMediaId,
                                    contentUriString = uriStr,
                                    filePath = album.coverFilePath,
                                    dateModifiedSec = album.coverDateModifiedSec,
                                    isVideo = album.coverIsVideo,
                                    targetPx = 160,
                                )
                                ImageRequest.Builder(context)
                                    .data(fast)
                                    .memoryCacheKey(fast.memoryCacheKey())
                                    .allowRgb565(true)
                                    .crossfade(false)
                                    .build()
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = hasAllFilesAccess) {
                                    executeTransfer(
                                        targetDir = AndroidGalleryActions.resolveAlbumDirectory(album.relativePath),
                                        targetDisplayName = album.displayName,
                                        targetBucketId = album.bucketId,
                                        targetRelativePath = album.relativePath,
                                    )
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (coverReq != null) {
                                        AsyncImage(
                                            model = coverReq,
                                            contentDescription = album.displayName,
                                            contentScale = ContentScale.Crop,
                                            filterQuality = FilterQuality.Medium,
                                            modifier = Modifier.matchParentSize(),
                                        )
                                    } else {
                                        Icon(AndroidUiIcons.Folder, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${album.itemCount} ${a.itemsUnit} · ${album.relativePath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showNewAlbumDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewAlbumDialog = false },
            title = { Text(a.newAlbumDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (moveMode) a.newAlbumDialogBodyMove else a.newAlbumDialogBodyCopy,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(a.newAlbumNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.trim().isNotEmpty() && hasAllFilesAccess,
                    onClick = {
                        val name = newName.trim()
                        showNewAlbumDialog = false
                        val dir = AndroidGalleryActions.resolveNewAlbumDirectory(name)
                        executeTransfer(
                            targetDir = dir,
                            targetDisplayName = name,
                            targetBucketId = null,
                            targetRelativePath = "Pictures/${dir.name}",
                        )
                    },
                ) { Text(a.createAndAddBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showNewAlbumDialog = false }) { Text(a.cancel) }
            },
        )
    }
}
