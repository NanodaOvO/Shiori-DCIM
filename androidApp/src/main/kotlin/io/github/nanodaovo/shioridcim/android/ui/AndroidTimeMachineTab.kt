package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionState
import io.github.nanodaovo.shioridcim.android.engine.AndroidRepairJobHub
import io.github.nanodaovo.shioridcim.android.engine.AndroidUndoManager
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord

/**
 * ============================================================================
 * Android 端「时光机」撤销历史页（M3.2 完整可用版）
 *
 * 与 Windows 桌面端共享同一套 `UndoBatchRecord` 快照协议：
 * 每次离线批量修复或单图 EXIF 精修后自动留存修改前快照，一键通过前台服务安全还原！
 * ============================================================================
 */
@Composable
fun AndroidTimeMachineTab(
    records: List<UndoBatchRecord>,
    permissionState: AndroidPermissionState,
    undoManager: AndroidUndoManager,
    onRefresh: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    val context = LocalContext.current
    val jobState by AndroidRepairJobHub.state.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---------- 顶部标题与操作栏（固定 48dp 行高 + 8dp 左缩进，稳居圆角卡片左铅垂线内侧！） ----------
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(a.tabTimeMachine, style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = !jobState.isRunning, onClick = onRefresh) {
                    Icon(
                        imageVector = AndroidUiIcons.Refresh,
                        contentDescription = a.tmRefreshDesc,
                        modifier = Modifier.size(20.dp),
                    )
                }
                val canClear = !jobState.isRunning && records.isNotEmpty()
                IconButton(enabled = canClear, onClick = { showClearConfirm = true }) {
                    Icon(
                        imageVector = AndroidUiIcons.Delete,
                        contentDescription = a.tmClearDesc,
                        tint = if (canClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 快照汇总小字单独置于标题下方、具体修改记录卡片上方，与标题保持 8dp 左对齐
        Text(
            text = a.tmSummaryCount.format(records.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )

        // ---------- 实时还原进度提示卡 ----------
        if (jobState.isRunning || (jobState.isUndoJob && !jobState.summaryText.isNullOrBlank())) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (jobState.isRunning) {
                            "${jobState.operationTitle} (${jobState.done}/${jobState.total})"
                        } else {
                            "✓ ${jobState.summaryText}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (jobState.isRunning) {
                        val ratio = if (jobState.total > 0) jobState.done.toFloat() / jobState.total else 0f
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                    }
                    jobState.logs.take(3).forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // ---------- 历史批次卡片列表 ----------
        if (records.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(a.tmEmptyTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = a.tmEmptyBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(records, key = { it.batchId }) { batch ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "${batch.operationTitle} (${batch.snapshots.size} ${a.itemsUnit})" +
                                            if (batch.restored) a.tmRestoredTag else "",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${batch.createdAtDisplay} · ${batch.directoryPath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Button(
                                    enabled = !jobState.isRunning && !batch.restored,
                                    onClick = {
                                        if (!permissionState.hasAllFilesAccess) {
                                            onRequestAllFilesAccess()
                                        } else {
                                            AndroidRepairJobHub.startUndoRestore(
                                                context = context,
                                                batchId = batch.batchId,
                                                operationTitle = batch.operationTitle,
                                                snapshotCount = batch.snapshots.size,
                                            )
                                        }
                                    },
                                ) {
                                    Text(if (batch.restored) a.tmRestoredBtn else a.tmRestoreBtn)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            batch.snapshots.take(5).forEach { snap ->
                                val lineText = if (snap.appliedRawTags.isNotEmpty()) {
                                    val keysPreview = snap.appliedRawTags.keys.take(3).joinToString(", ")
                                    val suffix = if (snap.appliedRawTags.size > 3) a.tmMoreTagsSuffix.format(snap.appliedRawTags.size) else ""
                                    "• ${snap.fileName}: ${a.tmExifEditEntry.format("$keysPreview$suffix")}"
                                } else {
                                    val oldDisp = snap.originalCaptureTime?.toDisplayString()
                                        ?: "mtime:${snap.originalFileModifiedTime?.toDisplayString() ?: "?"}"
                                    val newDisp = snap.appliedNewTime?.toDisplayString() ?: "—"
                                    val gpsNote = if (snap.originalLocation != snap.appliedNewLocation) " · GPS" else ""
                                    "• ${snap.fileName}: $oldDisp ← $newDisp$gpsNote"
                                }
                                Text(
                                    text = lineText,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (batch.snapshots.size > 5) {
                                Text(
                                    text = a.tmMoreFilesFormat.format(batch.snapshots.size - 5),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(a.tmClearDialogTitle) },
            text = { Text(a.tmClearDialogBody.format(records.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        undoManager.clearHistory()
                        onRefresh()
                    },
                ) { Text(a.tmClearConfirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(a.cancel) }
            },
        )
    }
}
