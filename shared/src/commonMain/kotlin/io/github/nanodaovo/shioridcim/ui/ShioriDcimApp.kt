package io.github.nanodaovo.shioridcim.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.engine.repair.FilenameTimeParser

/**
 * ============================================================================
 * 跨平台共享基础体验界面（Android M1 入口 & 共享引擎互动演示）
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShioriDcimApp(platformName: String) {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            // 输入框状态：默认填一条标准日期/时间格式文件名
            var sampleFileName by remember { mutableStateOf("2026_10_28_10_30_36_IMG_4449(1).MP4") }
            var customTemplate by remember { mutableStateOf("") }
            var offsetBurstSeconds by remember { mutableStateOf(true) }

            val parseResult = remember(sampleFileName, customTemplate, offsetBurstSeconds) {
                if (customTemplate.isNotBlank()) {
                    FilenameTimeParser.parseWithCustomTemplate(sampleFileName, customTemplate)
                } else {
                    FilenameTimeParser.parse(
                        fileName = sampleFileName,
                        tzOffsetMinutes = LocalDateTimeParts.DEFAULT_TZ_OFFSET_MINUTES,
                        offsetDuplicateSeconds = offsetBurstSeconds,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Shiori DCIM",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "当前运行平台：$platformName  |  共享核心引擎已就绪",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "已内置的 5 大共享核心模块（Windows + Android 共用）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("1. Mp4BoxPatcher — 视频 mvhd/tkhd/mdhd 毫秒级原位改时间（不复制文件）")
                        Text("2. FilenameTimeParser — 标准日期/时间格式（_ / - / . / 纯日期）、微信戳及自定义模板反推")
                        Text("3. TimestampResolver — BUG-001 5 级时间兜底链（防网图实况重置为今天）")
                        Text("4. BatchRepairPlanner — 异常扎堆体检、锚点插值+继承GPS、区间均匀分布")
                        Text("5. GeoCoordinateUtils — ISO-6709 双写格式化、GCJ-02 <-> WGS-84 精准互转")
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "实时体验：文件名时间反推引擎",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val presets = listOf(
                                "标准日期/时间" to "2026_10_28_10_30_36_IMG_4449.MP4",
                                "纯日期(点号)" to "adawdadaw2026.11.12.jpg",
                                "连拍(1)" to "2024_05_01_14_30_22(1).jpg",
                                "微信导出" to "mmexport1714545022000.jpg",
                            )
                            presets.forEach { (label, file) ->
                                CleanPillButton(
                                    text = label,
                                    selected = sampleFileName == file,
                                    onClick = {
                                        sampleFileName = file
                                        customTemplate = ""
                                    },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = sampleFileName,
                            onValueChange = { sampleFileName = it },
                            label = { Text("输入任意文件名（支持标准日期/时间格式、纯日期、微信戳等）") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )

                        OutlinedTextField(
                            value = customTemplate,
                            onValueChange = { customTemplate = it },
                            label = { Text("可选：自定义模板（如 yyyy_MM_dd_HH_mm_ss 或 yyyy.MM.dd，留空自动识别）") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Switch(
                                checked = offsetBurstSeconds,
                                onCheckedChange = { offsetBurstSeconds = it },
                            )
                            Text("同秒连拍序号如 (1) 自动顺延 +N 秒（防止相册顺序打乱）")
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        if (parseResult != null) {
                            val local = parseResult.localTime
                            val utcSec = local.toUtcEpochSeconds()
                            val utcDisplay = LocalDateTimeParts.fromUtcEpochSeconds(utcSec, tzOffsetMinutes = 0).toDisplayString()
                            Text(
                                text = "命中规则：${parseResult.matchedRule}",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                            Text("解析本地时间 (+08:00)：${local.toDisplayString()}")
                            Text("写入图片 EXIF 原文：${local.toExifString()}  |  Offset: +08:00")
                            Text("写入视频 mvhd (UTC)：$utcDisplay  (防差 8 小时)")
                        } else {
                            Text(
                                text = "未从文件名中识别出合法日期（已触发防误判保护，执行时会安全跳过）",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}
