package io.github.nanodaovo.shioridcim.android.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.nanodaovo.shioridcim.android.MainActivity
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ============================================================================
 * 批量修复 & 时光机还原全局进度状态中心（供 ForegroundService 与 Compose UI 实时联动）
 * ============================================================================
 */
data class AndroidRepairJobState(
    val isRunning: Boolean = false,
    val isUndoJob: Boolean = false,
    val operationTitle: String = "",
    val done: Int = 0,
    val total: Int = 0,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val logs: List<String> = emptyList(),
    val summaryText: String? = null,
    /** 每次任务完成时递增，触发主界面自动刷新 MediaStore 与时光机记录 */
    val completedEventId: Long = 0L,
)

/** 待执行的后台作业载荷（进程内安全传递，避免超长列表塞进 Intent Binder 超 1MB 崩掉！） */
internal sealed interface PendingAndroidJob {
    data class BatchRepair(
        val plans: List<RepairPlanItem>,
        val operationTitle: String,
    ) : PendingAndroidJob

    data class UndoRestore(
        val batchId: String,
        val operationTitle: String,
    ) : PendingAndroidJob
}

object AndroidRepairJobHub {

    private val _state = MutableStateFlow(AndroidRepairJobState())
    val state: StateFlow<AndroidRepairJobState> = _state.asStateFlow()

    @Volatile
    internal var pendingJob: PendingAndroidJob? = null

    /** 启动后台前台服务执行批量修复（即使切去回微信也不会被系统杀掉！） */
    fun startBatchRepair(
        context: Context,
        plans: List<RepairPlanItem>,
        operationTitle: String,
    ): Boolean {
        if (_state.value.isRunning) return false
        pendingJob = PendingAndroidJob.BatchRepair(plans, operationTitle)
        _state.value = AndroidRepairJobState(
            isRunning = true,
            isUndoJob = false,
            operationTitle = operationTitle,
            done = 0,
            total = plans.count { it.willModify },
            logs = listOf("=== 开始执行：$operationTitle ==="),
        )
        val intent = Intent(context, BatchRepairForegroundService::class.java)
        ContextCompat.startForegroundService(context, intent)
        return true
    }

    /** 启动后台前台服务执行时光机一键还原 */
    fun startUndoRestore(
        context: Context,
        batchId: String,
        operationTitle: String,
        snapshotCount: Int,
    ): Boolean {
        if (_state.value.isRunning) return false
        pendingJob = PendingAndroidJob.UndoRestore(batchId, operationTitle)
        _state.value = AndroidRepairJobState(
            isRunning = true,
            isUndoJob = true,
            operationTitle = "时光机还原：$operationTitle",
            done = 0,
            total = snapshotCount,
            logs = listOf("=== 开始还原：$operationTitle ($snapshotCount 项) ==="),
        )
        val intent = Intent(context, BatchRepairForegroundService::class.java)
        ContextCompat.startForegroundService(context, intent)
        return true
    }

    fun clearFinishedNotice() {
        if (!_state.value.isRunning) {
            _state.value = _state.value.copy(summaryText = null)
        }
    }

    internal fun appendProgress(done: Int, total: Int, logLine: String) {
        val cur = _state.value
        val nextLogs = (listOf(logLine) + cur.logs).take(120)
        _state.value = cur.copy(done = done, total = total, logs = nextLogs)
    }

    internal fun markCompleted(ok: Int, fail: Int, summary: String) {
        val cur = _state.value
        val nextLogs = (listOf("=== $summary ===") + cur.logs).take(120)
        _state.value = cur.copy(
            isRunning = false,
            successCount = ok,
            failedCount = fail,
            logs = nextLogs,
            summaryText = summary,
            completedEventId = System.nanoTime(),
        )
    }
}

/**
 * ============================================================================
 * Android 前台保活服务（Foreground Service · dataSync 类型）
 *
 * 批量写盘几百张照片或无损重封装大视频写入 GPS 时常驻通知栏进度条，
 * 彻底防止小米 HyperOS / 国产 ROM 在锁屏或切去回微信时杀后台中断任务！
 * ============================================================================
 */
class BatchRepairForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val job = AndroidRepairJobHub.pendingJob
        AndroidRepairJobHub.pendingJob = null

        val initTitle = when (job) {
            is PendingAndroidJob.BatchRepair -> "正在修复：${job.operationTitle}"
            is PendingAndroidJob.UndoRestore -> "正在还原：${job.operationTitle}"
            null -> "Shiori DCIM 后台任务"
        }
        startForegroundSafe(buildNotification(initTitle, "准备开始...", 0, 0, indeterminate = true))

        if (job == null) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            var lastNotifTimeMs = 0L
            fun pushNotifThrottled(title: String, line: String, done: Int, total: Int, force: Boolean = false) {
                val now = System.currentTimeMillis()
                if (force || now - lastNotifTimeMs >= 200L) {
                    lastNotifTimeMs = now
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(title, line, done, total, indeterminate = total <= 0))
                }
            }

            try {
                when (job) {
                    is PendingAndroidJob.BatchRepair -> {
                        val summary = AndroidMetadataWriter.executeRepairPlan(
                            context = applicationContext,
                            plans = job.plans,
                            operationTitle = job.operationTitle,
                            onProgress = { done, total, line ->
                                AndroidRepairJobHub.appendProgress(done, total, line)
                                pushNotifThrottled("正在修复 ($done/$total)", line, done, total)
                            },
                        )
                        summary.undoRecord?.let { rec ->
                            AndroidUndoManager.defaultFor(applicationContext).appendRecord(rec)
                        }
                        val msg = "批量修复完成：成功 ${summary.successCount} · 跳过 ${summary.skippedCount} · 失败 ${summary.failedCount}"
                        AndroidRepairJobHub.markCompleted(summary.successCount, summary.failedCount, msg)
                    }

                    is PendingAndroidJob.UndoRestore -> {
                        val undoMgr = AndroidUndoManager.defaultFor(applicationContext)
                        val (ok, fail) = undoMgr.restoreBatch(
                            context = applicationContext,
                            batchId = job.batchId,
                            onProgress = { done, total, line ->
                                AndroidRepairJobHub.appendProgress(done, total, line)
                                pushNotifThrottled("正在还原 ($done/$total)", line, done, total)
                            },
                        )
                        val msg = "时光机还原完成：已还原 $ok · 失败 $fail"
                        AndroidRepairJobHub.markCompleted(ok, fail, msg)
                    }
                }
            } catch (e: Exception) {
                AndroidRepairJobHub.markCompleted(0, 1, "执行异常: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                stopSelfSafely()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun stopSelfSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "批量修复与时光机进度",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "在后台安全执行照片/视频时间与 GPS 修复时的进度通知"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(
        title: String,
        content: String,
        done: Int,
        total: Int,
        indeterminate: Boolean,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), done.coerceIn(0, total.coerceAtLeast(1)), indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "mtf_repair_progress"
        private const val NOTIF_ID = 3201
    }
}
