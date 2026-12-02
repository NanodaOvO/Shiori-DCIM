package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInspection
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSuiteReport
import java.io.File

/**
 * ============================================================================
 * M4.4 桌面端 Lite 便携版首启引擎按需勾选引导弹窗
 *
 * 【触发策略（零打扰原则）】
 * - 仅当 `settings.engineOnboardingDone == false` 且 4 大引擎存在至少 1 项缺失时自动弹出；
 * - 若为 Full 便携版（内置 4 引擎全部就绪）或用户本机已完整安装，绝不弹出打扰并静默标记已完成；
 * - 用户可一键勾选所需引擎（默认预勾推荐的 ExifTool 与 FFmpeg），支持首启即填 GitHub 加速镜像前缀，
 *   也可一键跳过并在「设置 → 引擎管理」随时重新呼出或离线导入 .zip。
 * ============================================================================
 */
internal fun shouldShowEngineOnboarding(
    settings: AppSettings,
    report: EngineSuiteReport,
): Boolean {
    if (settings.engineOnboardingDone) return false
    if (report.inspections.isEmpty()) return false
    return EngineId.entries.any { id -> report.inspections[id]?.isReady != true }
}

internal fun defaultSelectedOnboardingEngines(report: EngineSuiteReport): Set<EngineId> {
    val missingRecommended = EngineId.entries.filter { id ->
        id.recommended && report.inspections[id]?.isReady != true
    }
    if (missingRecommended.isNotEmpty()) return missingRecommended.toSet()
    return emptySet()
}

@Composable
fun EngineOnboardingDialog(
    settings: AppSettings,
    report: EngineSuiteReport,
    onSkip: (mirrorPrefix: String) -> Unit,
    onInstallSelected: (engines: List<EngineId>, mirrorPrefix: String) -> Unit,
) {
    val es = remember(settings.language) { engineStringsFor(settings.language) }
    val missingIds = remember(report) {
        EngineId.entries.filter { report.get(it).isReady.not() }
    }
    var selected by remember(report) { mutableStateOf(defaultSelectedOnboardingEngines(report)) }
    var mirrorInput by remember(settings.engineMirrorPrefix) { mutableStateOf(settings.engineMirrorPrefix) }

    Dialog(
        onDismissRequest = { onSkip(mirrorInput.trim()) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .width(680.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 头部：诗织头像 + 标题 + 副标题
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val logoPx = with(LocalDensity.current) { 42.dp.roundToPx() }
                    val logo = remember(logoPx) { WindowsNativeWindow.loadNavLogoBitmap(targetPx = logoPx) }
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (logo != null) Color.Transparent else MaterialTheme.colorScheme.primary,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                    ) {
                        if (logo != null) {
                            Image(
                                bitmap = logo,
                                contentDescription = "Shiori DCIM",
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.Medium,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text("SD", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = es.onboardingTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = es.onboardingSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 快捷选择行 + 便携落盘目录提示
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactActionButton(
                            text = es.onboardingSelectRecommendedBtn,
                            outlined = true,
                            onClick = { selected = defaultSelectedOnboardingEngines(report) },
                        )
                        CompactActionButton(
                            text = es.onboardingSelectAllMissingBtn,
                            outlined = true,
                            enabled = missingIds.isNotEmpty(),
                            onClick = { selected = missingIds.toSet() },
                        )
                    }
                    Text(
                        text = File(report.dataRoot.rootDir, "tools").absolutePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }

                // 四引擎勾选列表
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EngineId.entries.forEach { engine ->
                        val inspection = report.get(engine)
                        val isSelected = engine in selected
                        OnboardingEngineRow(
                            inspection = inspection,
                            selected = isSelected,
                            es = es,
                            onToggle = {
                                if (!inspection.isReady) {
                                    selected = if (isSelected) selected - engine else selected + engine
                                }
                            },
                        )
                    }
                }

                // 可选下载加速 / GitHub 镜像前缀
                OutlinedTextField(
                    value = mirrorInput,
                    onValueChange = { mirrorInput = it },
                    label = { Text(es.mirrorPrefixLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("https://gh-proxy.com/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 底部按钮行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(onClick = { onSkip(mirrorInput.trim()) }) {
                        Text(es.onboardingSkipBtn)
                    }
                    val orderedSelected = EngineId.entries.filter { it in selected && !report.get(it).isReady }
                    Button(
                        enabled = orderedSelected.isNotEmpty(),
                        onClick = { onInstallSelected(orderedSelected, mirrorInput.trim()) },
                    ) {
                        Text("${es.onboardingInstallSelectedBtn} (${orderedSelected.size})")
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingEngineRow(
    inspection: EngineInspection,
    selected: Boolean,
    es: EngineManagerStrings,
    onToggle: () -> Unit,
) {
    val engine = inspection.engine
    val isReady = inspection.isReady
    val borderColor = when {
        isReady -> Color(0xFF2E9E5B).copy(alpha = 0.35f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val bgColor = when {
        isReady -> Color(0xFF2E9E5B).copy(alpha = 0.06f)
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (!isReady) {
                    Modifier
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onToggle)
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (selected && !isReady) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 左侧勾选框（已就绪则显示绿色圆点对勾）
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(if (isReady) CircleShape else RoundedCornerShape(5.dp))
                    .background(
                        when {
                            isReady -> Color(0xFF2E9E5B)
                            selected -> MaterialTheme.colorScheme.primary
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        width = 1.5.dp,
                        color = when {
                            isReady -> Color(0xFF2E9E5B)
                            selected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        shape = if (isReady) CircleShape else RoundedCornerShape(5.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isReady || selected) {
                    Text(
                        text = "✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = engine.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (engine.recommended) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ) {
                            Text(
                                text = if (engine.recommended) es.recommendedBadge else es.optionalBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (engine.recommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        Text(
                            text = es.engineScopeTags(engine),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val badgeText = if (isReady) {
                        val ver = inspection.active?.version?.let { " v$it" }.orEmpty()
                        "${es.onboardingAlreadyReadyPrefix}$ver · ${es.sourceLabel(inspection.sourceKind)}"
                    } else {
                        engine.estimatedSizeLabel
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isReady) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = es.engineCapability(engine),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
