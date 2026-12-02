package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionState
import io.github.nanodaovo.shioridcim.android.engine.AndroidMetadataWriter
import io.github.nanodaovo.shioridcim.android.engine.AndroidRepairJobHub
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaFileItem
import io.github.nanodaovo.shioridcim.core.domain.RepairPlanItem
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.core.engine.repair.BatchRepairPlanner
import io.github.nanodaovo.shioridcim.core.engine.repair.TimeSyncMode
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.AppStrings
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import java.util.Locale

private enum class AndroidStrategyUi {
    FILENAME,
    ANCHOR,
    RANGE,
    STEP,
    OFFSET,
    TIME_SYNC,
    ;

    fun label(s: AppStrings): String = when (this) {
        FILENAME -> s.strategyFilename
        ANCHOR -> s.strategyAnchor
        RANGE -> s.strategyRange
        STEP -> s.strategyStep
        OFFSET -> s.strategyOffset
        TIME_SYNC -> s.strategyTimeSync
    }
}

/**
 * ============================================================================
 * Android 端完整离线批量修复抽屉（M3.2 核心交互）
 *
 * 100% 复用 `:shared` 共享核心引擎 `BatchRepairPlanner`（5 大策略 + 异常体检 + 实时 Diff 预览），
 * 接入高德/Google 双源地图选点、前台服务后台保活写盘、动态照片防截断保护与可选 MediaStore 重索引！
 * ============================================================================
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchRepairSheet(
    selectedMedia: List<AndroidMediaItem>,
    tzOffsetMinutes: Int,
    permissionState: AndroidPermissionState,
    onRequestAllFilesAccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    val s = LocalStrings.current
    val context = LocalContext.current
    val jobState by AndroidRepairJobHub.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 预检选中的媒体文件真实内嵌时间与 GPS
    var isInspecting by remember { mutableStateOf(true) }
    var inspectedFiles by remember { mutableStateOf<List<MediaFileItem>>(emptyList()) }

    LaunchedEffect(selectedMedia, tzOffsetMinutes) {
        isInspecting = true
        inspectedFiles = AndroidMetadataWriter.inspectForBatchRepair(selectedMedia, tzOffsetMinutes)
        isInspecting = false
    }

    // 6 大策略参数状态
    var strategy by remember { mutableStateOf(AndroidStrategyUi.FILENAME) }
    var customTemplate by remember { mutableStateOf("") }
    var offsetDupSeconds by remember { mutableStateOf(true) }
    var onlyFixAnomaly by remember { mutableStateOf(true) }
    var inheritAnchorGps by remember { mutableStateOf(true) }

    var rangeStartText by remember { mutableStateOf("2025-10-01 09:00:00") }
    var rangeEndText by remember { mutableStateOf("2025-10-05 18:00:00") }
    var stepStartText by remember { mutableStateOf("2025-10-01 12:00:00") }
    var stepSecondsText by remember { mutableStateOf("10") }
    var offsetSecondsText by remember { mutableStateOf("28800") }
    var timeSyncMode by remember { mutableStateOf(TimeSyncMode.CAPTURE_TO_MTIME) }
    var timeSyncOnlyFillMissing by remember { mutableStateOf(true) }

    // 可选批量 GPS 补写与地图选点
    var enableManualGps by remember { mutableStateOf(false) }
    var latText by remember { mutableStateOf("31.2304") }
    var lngText by remember { mutableStateOf("121.4737") }
    var inputIsGcj02 by remember { mutableStateOf(false) }
    var mapNotice by remember { mutableStateOf<String?>(null) }
    var showMapPicker by remember { mutableStateOf(false) }

    // 修改前 Diff 预览分批展示上限：首屏 10 条起步（防抽屉弹起卡顿），后续每次点击再展开 25 条
    val initialPreviewCount = 10
    val expandPreviewStep = 25
    var visiblePreviewCount by remember(selectedMedia) { mutableIntStateOf(initialPreviewCount) }

    val resolvedManualLocation: GeoLocation? = remember(enableManualGps, latText, lngText, inputIsGcj02) {
        if (!enableManualGps) return@remember null
        val lat = latText.trim().toDoubleOrNull() ?: return@remember null
        val lng = lngText.trim().toDoubleOrNull() ?: return@remember null
        val raw = GeoLocation(lat, lng)
        if (!raw.isValid()) return@remember null
        if (inputIsGcj02) GeoCoordinateUtils.gcj02ToWgs84(lat, lng) else raw
    }

    // 实时运行共享核心规划引擎计算每条文件的 Diff 预览！
    val plans: List<RepairPlanItem> = remember(
        inspectedFiles,
        strategy,
        customTemplate,
        offsetDupSeconds,
        onlyFixAnomaly,
        inheritAnchorGps,
        rangeStartText,
        rangeEndText,
        stepStartText,
        stepSecondsText,
        offsetSecondsText,
        timeSyncMode,
        timeSyncOnlyFillMissing,
        resolvedManualLocation,
        tzOffsetMinutes,
    ) {
        if (inspectedFiles.isEmpty()) return@remember emptyList()
        val rawPlans = when (strategy) {
            AndroidStrategyUi.FILENAME -> BatchRepairPlanner.planByFilename(
                items = inspectedFiles,
                tzOffsetMinutes = tzOffsetMinutes,
                offsetDuplicateSeconds = offsetDupSeconds,
                onlyFixMissingOrAnomaly = onlyFixAnomaly,
                customTemplate = customTemplate.ifBlank { null },
            )
            AndroidStrategyUi.ANCHOR -> BatchRepairPlanner.planByAnchorInterpolation(
                items = inspectedFiles,
                tzOffsetMinutes = tzOffsetMinutes,
                inheritAnchorLocation = inheritAnchorGps,
            )
            AndroidStrategyUi.RANGE -> {
                val st = parseAndroidDateTimeInput(rangeStartText)
                val en = parseAndroidDateTimeInput(rangeEndText)
                if (st != null && en != null) {
                    BatchRepairPlanner.planByTimeRangeDistribution(inspectedFiles, st, en, tzOffsetMinutes, resolvedManualLocation)
                } else emptyList()
            }
            AndroidStrategyUi.STEP -> {
                val st = parseAndroidDateTimeInput(stepStartText)
                val sec = stepSecondsText.trim().toLongOrNull()
                if (st != null && sec != null) {
                    BatchRepairPlanner.planBySequentialStep(inspectedFiles, st, sec, tzOffsetMinutes, resolvedManualLocation)
                } else emptyList()
            }
            AndroidStrategyUi.OFFSET -> {
                val delta = offsetSecondsText.trim().toLongOrNull()
                if (delta != null) {
                    BatchRepairPlanner.planByTimeOffset(inspectedFiles, delta, tzOffsetMinutes)
                } else emptyList()
            }
            AndroidStrategyUi.TIME_SYNC -> BatchRepairPlanner.planByTimeSyncAlignment(
                items = inspectedFiles,
                mode = timeSyncMode,
                tzOffsetMinutes = tzOffsetMinutes,
                onlyFillMissingCapture = timeSyncOnlyFillMissing,
            )
        }
        if (resolvedManualLocation != null) {
            rawPlans.map { plan ->
                plan.copy(
                    newLocation = resolvedManualLocation,
                    willModify = true,
                    reason = "${plan.reason} + GPS",
                )
            }
        } else {
            rawPlans
        }
    }

    val actionableCount = remember(plans) {
        plans.count { it.willModify && (it.newTime != null || it.newLocation != it.file.location) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ---------- 标题栏 ----------
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(a.batchSheetTitle.format(selectedMedia.size), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    val anomalyCnt = inspectedFiles.count { it.anomalies.isNotEmpty() }
                    Text(
                        text = if (isInspecting) a.batchInspectingHint else a.batchInspectSummary.format(anomalyCnt, actionableCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onDismiss) { Text(a.closeDesc) }
            }

            // ---------- 实时执行进度与日志卡片（如果后台前台服务正在运行或刚刚完成） ----------
            if (jobState.isRunning || !jobState.summaryText.isNullOrBlank()) {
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
                                a.batchFgRunning.format(jobState.done, jobState.total)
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
                        jobState.logs.take(4).forEach { line ->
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

            if (isInspecting) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                // ---------- 可滚动策略配置 + Diff 预览区 ----------
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1. 策略选择胶囊
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AndroidStrategyUi.entries.forEach { st ->
                            CleanPillButton(
                                text = st.label(s),
                                selected = strategy == st,
                                onClick = { strategy = st },
                            )
                        }
                    }

                    // 2. 各策略专属参数
                    when (strategy) {
                        AndroidStrategyUi.FILENAME -> {
                            Text(
                                text = s.filenameStrategyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = customTemplate,
                                onValueChange = { customTemplate = it },
                                label = { Text(s.customTemplateLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            CompactSwitchLine(s.offsetDupSwitch, offsetDupSeconds) { offsetDupSeconds = it }
                            CompactSwitchLine(s.onlyFixAnomalySwitch, onlyFixAnomaly) { onlyFixAnomaly = it }
                        }

                        AndroidStrategyUi.ANCHOR -> {
                            Text(
                                text = s.anchorStrategyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            CompactSwitchLine(s.inheritAnchorGpsSwitch, inheritAnchorGps) { inheritAnchorGps = it }
                        }

                        AndroidStrategyUi.RANGE -> {
                            Text(
                                text = s.rangeStrategyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = rangeStartText,
                                onValueChange = { rangeStartText = it },
                                label = { Text(s.startTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = rangeEndText,
                                onValueChange = { rangeEndText = it },
                                label = { Text(s.endTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        AndroidStrategyUi.STEP -> {
                            OutlinedTextField(
                                value = stepStartText,
                                onValueChange = { stepStartText = it },
                                label = { Text(s.startTimeLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = stepSecondsText,
                                onValueChange = { stepSecondsText = it },
                                label = { Text(s.stepSecondsLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }

                        AndroidStrategyUi.OFFSET -> {
                            OutlinedTextField(
                                value = offsetSecondsText,
                                onValueChange = { offsetSecondsText = it },
                                label = { Text(s.offsetSecondsLabel) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    a.offsetMinus8h to "-28800",
                                    a.offsetMinus1h to "-3600",
                                    a.offsetPlus1h to "3600",
                                    a.offsetPlus8h to "28800",
                                ).forEach { (label, secs) ->
                                    CleanPillButton(
                                        text = label,
                                        selected = offsetSecondsText == secs,
                                        onClick = { offsetSecondsText = secs },
                                    )
                                }
                            }
                        }

                        AndroidStrategyUi.TIME_SYNC -> {
                            Text(
                                text = s.timeSyncStrategyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CleanPillButton(
                                    text = s.timeSyncCaptureToMtime,
                                    selected = timeSyncMode == TimeSyncMode.CAPTURE_TO_MTIME,
                                    onClick = { timeSyncMode = TimeSyncMode.CAPTURE_TO_MTIME },
                                )
                                CleanPillButton(
                                    text = s.timeSyncMtimeToCapture,
                                    selected = timeSyncMode == TimeSyncMode.MTIME_TO_CAPTURE,
                                    onClick = { timeSyncMode = TimeSyncMode.MTIME_TO_CAPTURE },
                                )
                            }
                            if (timeSyncMode == TimeSyncMode.MTIME_TO_CAPTURE) {
                                CompactSwitchLine(
                                    label = s.timeSyncOnlyFillMissingSwitch,
                                    checked = timeSyncOnlyFillMissing,
                                ) { timeSyncOnlyFillMissing = it }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 3. 批量 GPS 补写 + 地图选点
                    CompactSwitchLine(s.batchGpsSwitch, enableManualGps) { enableManualGps = it }
                    if (enableManualGps) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showMapPicker = true },
                        ) { Text(s.openMapPickerBtn) }

                        mapNotice?.let { notice ->
                            Text(
                                text = "✓ $notice",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = latText,
                                onValueChange = {
                                    latText = it
                                    mapNotice = null
                                },
                                label = { Text(s.latitudeLabel) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = lngText,
                                onValueChange = {
                                    lngText = it
                                    mapNotice = null
                                },
                                label = { Text(s.longitudeLabel) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = inputIsGcj02, onCheckedChange = { inputIsGcj02 = it })
                            Text(s.gcj02Checkbox, style = MaterialTheme.typography.bodySmall)
                        }
                        resolvedManualLocation?.let { wgs ->
                            Text(
                                text = "${s.finalWgs84Prefix}${"%.5f".format(Locale.US, wgs.latitude)}, ${"%.5f".format(Locale.US, wgs.longitude)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 4. 安全提示
                    Text(
                        text = a.batchCloudSafetyHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 5. 修改前 Diff 预览列表（首屏 10 条起步，后续每次展开 25 条）
                    val shownCount = minOf(visiblePreviewCount, plans.size)
                    Text(
                        text = a.batchDiffPreviewHeader.format(shownCount, plans.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    plans.take(visiblePreviewCount).forEach { plan ->
                        val hasChange = plan.willModify && (plan.newTime != null || plan.newLocation != plan.file.location)
                        val oldStr = plan.file.embeddedCaptureTime?.toDisplayString()
                            ?: "${a.batchNoEmbeddedPrefix} (mtime:${plan.file.fileModifiedTime?.toDisplayString() ?: "?"})"
                        val newStr = if (hasChange && plan.newTime != null) plan.newTime!!.toDisplayString() else a.batchKeepOriginalTime
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasChange) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = plan.file.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$oldStr  →  $newStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasChange) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = plan.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (plans.size > visiblePreviewCount || visiblePreviewCount > initialPreviewCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (plans.size > visiblePreviewCount) {
                                val remaining = plans.size - visiblePreviewCount
                                val nextStep = minOf(expandPreviewStep, remaining)
                                OutlinedButton(
                                    onClick = { visiblePreviewCount += expandPreviewStep },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(a.batchShowMoreBtn.format(nextStep, remaining))
                                }
                            } else {
                                // 全部展开后仍保持「收起」按钮严格靠右对齐，与未展开完时的「收起」位置像素对齐！
                                Spacer(Modifier.weight(1f))
                            }
                            if (visiblePreviewCount > initialPreviewCount) {
                                OutlinedButton(
                                    onClick = { visiblePreviewCount = initialPreviewCount },
                                ) {
                                    Text(a.batchCollapseBtn)
                                }
                            }
                        }
                    }
                }

                // ---------- 底部固定执行按钮（检查所有文件访问权限） ----------
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (!permissionState.hasAllFilesAccess) {
                    Button(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        onClick = onRequestAllFilesAccess,
                    ) { Text(a.batchNeedAllFilesBtn) }
                } else {
                    Button(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = !jobState.isRunning && actionableCount > 0,
                        onClick = {
                            AndroidRepairJobHub.startBatchRepair(
                                context = context,
                                plans = plans,
                                operationTitle = strategy.label(s),
                            )
                        },
                    ) {
                        Text(
                            if (jobState.isRunning) a.batchFgWritingBtn.format(jobState.done, jobState.total)
                            else a.batchExecuteBtn.format(actionableCount)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // 地图选点全屏弹窗
    if (showMapPicker) {
        AndroidMapPickerDialog(
            initialLocation = resolvedManualLocation,
            onDismiss = { showMapPicker = false },
            onLocationPicked = { wgs84, provider ->
                enableManualGps = true
                latText = "%.6f".format(Locale.US, wgs84.latitude)
                lngText = "%.6f".format(Locale.US, wgs84.longitude)
                inputIsGcj02 = false
                mapNotice = "$provider → WGS-84 ($latText, $lngText)"
                showMapPicker = false
            },
        )
    }
}

@Composable
private fun CompactSwitchLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 解析用户输入日期时间字符串（兼容 yyyy-MM-dd HH:mm:ss 与纯日期 yyyy-MM-dd） */
internal fun parseAndroidDateTimeInput(raw: String): LocalDateTimeParts? {
    val text = raw.trim()
    val full = Regex("""^(\d{4})[\-/:](\d{1,2})[\-/:](\d{1,2})\s+(\d{1,2}):(\d{1,2}):(\d{1,2})$""").matchEntire(text)
    if (full != null) {
        return LocalDateTimeParts.createOrNull(
            year = full.groupValues[1].toInt(),
            month = full.groupValues[2].toInt(),
            day = full.groupValues[3].toInt(),
            hour = full.groupValues[4].toInt(),
            minute = full.groupValues[5].toInt(),
            second = full.groupValues[6].toInt(),
        )
    }
    val dateOnly = Regex("""^(\d{4})[\-/:](\d{1,2})[\-/:](\d{1,2})$""").matchEntire(text)
    if (dateOnly != null) {
        return LocalDateTimeParts.createOrNull(
            year = dateOnly.groupValues[1].toInt(),
            month = dateOnly.groupValues[2].toInt(),
            day = dateOnly.groupValues[3].toInt(),
            hour = 12,
            minute = 0,
            second = 0,
        )
    }
    return null
}
