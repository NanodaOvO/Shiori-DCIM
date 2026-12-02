package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.UndoHistoryManager
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

/**
 * ============================================================================
 * Tab 4：时光机撤销历史（M4.1 升级版 — 对齐移动端分页展开 + 防误触二次确认 + 回滚全局联动）
 * ============================================================================
 */
@Composable
fun UndoHistoryTab(
    records: List<UndoBatchRecord>,
    toolChain: ToolChainStatus,
    undoManager: UndoHistoryManager,
    terminalHeightDp: Float,
    onTerminalHeightChange: (Float) -> Unit,
    onCommitLayoutPrefs: () -> Unit,
    onRefresh: () -> Unit,
    onBatchRestored: () -> Unit,
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var isRestoring by remember { mutableStateOf(false) }
    var progressRatio by remember { mutableStateOf(0f) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val logs = remember { mutableStateListOf<String>() }

    // 每个批次独立维护可展开条数：首屏 10 条起步，后续每次点击展开 +25 条，全部展开后收起键严格靠右对齐！
    val initialVisiblePerBatch = 10
    val expandStep = 25
    val visibleCountByBatch = remember { mutableStateMapOf<String, Int>() }

    fun appendLog(msg: String) {
        logs.add(0, msg)
        if (logs.size > 150) logs.removeRange(150, logs.size)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(WorkbenchLayout.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // 顶部标题与操作栏（水平额外内缩一层卡片间距，与下方嵌套批次卡片文字及按钮严格垂线对齐！）
        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = WorkbenchLayout.TOP_CARD_PADDING_DP) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WorkbenchLayout.CONTENT_CARD_PADDING_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(s.undoTitle, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${s.undoStoragePrefix}${UndoHistoryManager.defaultStorageFile().absolutePath}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !isRestoring, onClick = onRefresh) { Text(s.refreshBtn) }
                    OutlinedButton(
                        enabled = !isRestoring && records.isNotEmpty(),
                        onClick = { showClearConfirm = true },
                    ) { Text(s.clearHistoryBtn) }
                }
            }
        }

        Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))

        // 中间历史列表卡片
        SoftCard(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
        ) {
            if (records.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(s.undoEmptyHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(records, key = { it.batchId }) { batch ->
                        val visibleLimit = visibleCountByBatch[batch.batchId] ?: initialVisiblePerBatch
                        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = 14) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "${batch.operationTitle} (${batch.snapshots.size})" +
                                            if (batch.restored) "  [${s.restoredBadge}]" else "",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${batch.createdAtDisplay}  |  ${batch.directoryPath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    enabled = !isRestoring && !batch.restored,
                                    onClick = {
                                        scope.launch {
                                            isRestoring = true
                                            progressRatio = 0f
                                            val (ok, fail) = undoManager.restoreBatch(
                                                batchId = batch.batchId,
                                                toolChain = toolChain,
                                                onProgress = { done, total, line ->
                                                    progressRatio = if (total > 0) done.toFloat() / total else 1f
                                                    appendLog(line)
                                                },
                                            )
                                            val msg = "${s.restoreBatchBtn}: OK $ok, Fail $fail"
                                            appendLog("=== $msg ===")
                                            onBatchRestored()
                                            isRestoring = false
                                        }
                                    },
                                ) { Text(if (batch.restored) s.restoredBadge else s.restoreBatchBtn) }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            batch.snapshots.take(visibleLimit).forEach { snap ->
                                val oldDisp = snap.originalCaptureTime?.toDisplayString()
                                    ?: "mtime:${snap.originalFileModifiedTime?.toDisplayString() ?: "?"}"
                                val newDisp = snap.appliedNewTime?.toDisplayString() ?: "—"
                                val tagSummary = if (snap.appliedRawTags.isNotEmpty()) {
                                    "  |  EXIF(${snap.appliedRawTags.size}): ${snap.appliedRawTags.keys.take(3).joinToString(", ")}"
                                } else {
                                    ""
                                }
                                val gpsSummary = when {
                                    snap.originalLocation != null && snap.appliedNewLocation == null -> "  |  ${s.undoGpsCleared}"
                                    snap.originalLocation != snap.appliedNewLocation && snap.appliedNewLocation != null -> "  |  ${s.undoGpsUpdated}"
                                    else -> ""
                                }
                                Text(
                                    text = "• ${snap.fileName} : $oldDisp  ←  $newDisp$gpsSummary$tagSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }

                            if (batch.snapshots.size > visibleLimit || visibleLimit > initialVisiblePerBatch) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (batch.snapshots.size > visibleLimit) {
                                        val remaining = batch.snapshots.size - visibleLimit
                                        val nextStep = minOf(expandStep, remaining)
                                        OutlinedButton(
                                            onClick = { visibleCountByBatch[batch.batchId] = visibleLimit + expandStep },
                                        ) {
                                            Text("${s.undoExpandMorePrefix} (+$nextStep / $remaining)")
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (visibleLimit > initialVisiblePerBatch) {
                                        OutlinedButton(
                                            onClick = { visibleCountByBatch[batch.batchId] = initialVisiblePerBatch },
                                        ) {
                                            Text(s.undoCollapseBtn)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 统一底部可拖拽日志终端
        WorkbenchLogTerminal(
            logs = logs,
            isBusy = isRestoring,
            progressRatio = progressRatio,
            terminalHeightDp = terminalHeightDp,
            onTerminalHeightChange = onTerminalHeightChange,
            onTerminalHeightCommit = onCommitLayoutPrefs,
        )
    }

    // 清空全部历史二次确认弹窗（杜绝误点一键清库！）
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(s.undoClearConfirmTitle) },
            text = { Text(s.undoClearConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        undoManager.clearHistory()
                        visibleCountByBatch.clear()
                        onRefresh()
                        appendLog("Cleared all history")
                    },
                ) { Text(s.confirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(s.cancelBtn) }
            },
        )
    }
}
