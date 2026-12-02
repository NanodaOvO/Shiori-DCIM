package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import java.awt.Cursor
import java.awt.Desktop
import java.io.File
import javax.swing.JFileChooser
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * ============================================================================
 * 桌面端全局统一布局标尺与通用 UI 组件（M4.1.1：可拖拽分栏 + 绝对居中控件）
 * ============================================================================
 */
object WorkbenchLayout {
    val PAGE_PADDING = 18.dp
    val SECTION_SPACING = 14.dp
    const val TOP_CARD_PADDING_DP = 14
    const val CONTENT_CARD_PADDING_DP = 14
    val TERMINAL_HEIGHT = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP.dp
    const val MIN_TERMINAL_HEIGHT_DP = 64f
    const val MAX_TERMINAL_HEIGHT_DP = 280f
    val TERMINAL_CORNER = 12.dp
    val TEXT_FIELD_ACTION_TOP_OFFSET = 4.dp
}

/**
 * 全站统一的底部进度条 + 可上下拖拽调节高度的日志终端组件（全页同步高度，双击分隔条还原默认高度！）
 */
@Composable
fun WorkbenchLogTerminal(
    logs: List<String>,
    isBusy: Boolean = false,
    progressRatio: Float = 0f,
    terminalHeightDp: Float = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP,
    onTerminalHeightChange: ((Float) -> Unit)? = null,
    onTerminalHeightCommit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (onTerminalHeightChange != null) {
            HorizontalPaneSplitter(
                currentHeightDp = terminalHeightDp,
                minHeightDp = WorkbenchLayout.MIN_TERMINAL_HEIGHT_DP,
                maxHeightDp = WorkbenchLayout.MAX_TERMINAL_HEIGHT_DP,
                onHeightChange = onTerminalHeightChange,
                onDragEnd = { onTerminalHeightCommit?.invoke() },
                onDoubleClickReset = {
                    onTerminalHeightChange(AppSettings.DEFAULT_TERMINAL_HEIGHT_DP)
                    onTerminalHeightCommit?.invoke()
                },
            )
        } else {
            Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))
        }

        if (isBusy) {
            LinearProgressIndicator(
                progress = { progressRatio },
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(terminalHeightDp.coerceIn(WorkbenchLayout.MIN_TERMINAL_HEIGHT_DP, WorkbenchLayout.MAX_TERMINAL_HEIGHT_DP).dp),
            shape = RoundedCornerShape(WorkbenchLayout.TERMINAL_CORNER),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                items(logs) { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 左右双栏可拖拽分隔条（鼠标悬停自动切换系统水平双向箭头 ↔ + 微光手柄；支持实时拖拽 & 双击恢复默认比例）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerticalPaneSplitter(
    totalWidthPx: Float,
    currentRatio: Float,
    minRatio: Float,
    maxRatio: Float,
    onRatioChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDoubleClickReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }

    val latestTotalWidth by rememberUpdatedState(totalWidthPx)
    val latestRatio by rememberUpdatedState(currentRatio)
    val latestOnChange by rememberUpdatedState(onRatioChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    val handleColor by animateColorAsState(
        targetValue = when {
            isDragging -> MaterialTheme.colorScheme.primary
            isHovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        },
    )

    Box(
        modifier = modifier
            .width(14.dp)
            .fillMaxHeight()
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)))
            .hoverable(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
                onDoubleClick = onDoubleClickReset,
            )
            .pointerInput(minRatio, maxRatio) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val w = latestTotalWidth
                        if (w > 120f) {
                            val next = (latestRatio + dragAmount / w).coerceIn(minRatio, maxRatio)
                            latestOnChange(next)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(if (isHovered || isDragging) 4.dp else 3.dp)
                .height(if (isHovered || isDragging) 48.dp else 32.dp)
                .clip(CircleShape)
                .background(handleColor),
        )
    }
}

/**
 * 上下区块可拖拽分隔条（用于拖动调节底部日志终端高度；鼠标悬停切系统垂直双向箭头 ↕，双击恢复默认 96dp）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HorizontalPaneSplitter(
    currentHeightDp: Float,
    minHeightDp: Float,
    maxHeightDp: Float,
    onHeightChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDoubleClickReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }

    val latestHeight by rememberUpdatedState(currentHeightDp)
    val latestOnChange by rememberUpdatedState(onHeightChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    val handleColor by animateColorAsState(
        targetValue = when {
            isDragging -> MaterialTheme.colorScheme.primary
            isHovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        },
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)))
            .hoverable(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
                onDoubleClick = onDoubleClickReset,
            )
            .pointerInput(density, minHeightDp, maxHeightDp) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnDragEnd()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val deltaDp = with(density) { dragAmount.toDp().value }
                        // 向上拖（dragAmount < 0）增大底部终端高度，向下拖减小高度
                        val next = (latestHeight - deltaDp).coerceIn(minHeightDp, maxHeightDp)
                        latestOnChange(next)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(if (isHovered || isDragging) 52.dp else 36.dp)
                .height(if (isHovered || isDragging) 4.dp else 3.dp)
                .clip(CircleShape)
                .background(handleColor),
        )
    }
}

/**
 * 水平垂直绝对居中的桌面端紧凑小按钮（彻底杜绝 Material3 TextButton/OutlinedButton 强压高度时中文偏高/偏歪！）
 */
@Composable
fun CompactActionButton(
    text: String,
    onClick: () -> Unit,
    outlined: Boolean = false,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    horizontalPaddingDp: Dp = 10.dp,
    verticalPaddingDp: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(999.dp)

    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            isHovered -> tint.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
    )
    val textColor = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
    val border = if (outlined) {
        BorderStroke(
            width = 1.dp,
            color = if (enabled) {
                if (isHovered) tint.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            },
        )
    } else {
        null
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .hoverable(interactionSource, enabled = enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        shape = shape,
        color = bgColor,
        border = border,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = horizontalPaddingDp, vertical = verticalPaddingDp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/**
 * 紧凑勾选框 + 标签（移除 Material3 Checkbox 左右各 15dp 隐形热区膨胀，精确控制同行按钮间距！）
 */
@Composable
fun CompactCheckboxLabel(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val boxBg by animateColorAsState(
        targetValue = when {
            checked -> MaterialTheme.colorScheme.primary
            isHovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
    )
    val boxBorder = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .hoverable(interactionSource, enabled = enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(17.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(boxBg)
                .border(1.5.dp, boxBorder, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            maxLines = 1,
        )
    }
}

/**
 * Clash Nyanpasu 风格扁平大圆角卡片
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    contentPaddingDp: Int = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPaddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * 统一字号与视觉间距的开关行组件
 */
@Composable
fun SettingSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.85f),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

object DesktopUiHelpers {

    @Volatile
    private var lastVisitedDirectory: File? = null

    fun rememberDirectory(fileOrDir: File?) {
        if (fileOrDir == null || !fileOrDir.exists()) return
        lastVisitedDirectory = if (fileOrDir.isDirectory) fileOrDir else fileOrDir.parentFile
    }

    private val MEDIA_NATIVE_FILTERS = listOf(
        WindowsNativeFileDialog.FileFilterSpec(
            label = "媒体文件 (JPG, HEIC, PNG, WEBP, DNG, MP4, MOV, MKV...)",
            spec = "*.jpg;*.jpeg;*.heic;*.heif;*.png;*.webp;*.dng;*.gif;*.tif;*.tiff;*.mp4;*.mov;*.m4v;*.3gp;*.mkv;*.avi;*.wmv;*.webm",
        ),
        WindowsNativeFileDialog.FileFilterSpec(
            label = "所有文件 (*.*)",
            spec = "*.*",
        ),
    )

    private fun resolveStartTarget(initialPath: String?): File? =
        initialPath
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?: lastVisitedDirectory?.takeIf { it.exists() }

    fun pickDirectory(title: String, initialDir: String? = null): String? {
        val startDir = resolveStartTarget(initialDir)

        when (val nativeRes = WindowsNativeFileDialog.pickDirectory(title = title, initialDir = startDir)) {
            is WindowsNativeFileDialog.NativeDialogResult.Selected -> {
                rememberDirectory(nativeRes.value)
                return nativeRes.value.absolutePath
            }
            WindowsNativeFileDialog.NativeDialogResult.Cancelled -> return null
            is WindowsNativeFileDialog.NativeDialogResult.Unavailable -> Unit
        }

        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
            if (startDir != null) {
                currentDirectory = if (startDir.isDirectory) startDir else startDir.parentFile
            }
        }
        val ret = chooser.showOpenDialog(null)
        return if (ret == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { rememberDirectory(it) }?.absolutePath
        } else {
            null
        }
    }

    fun pickSingleMediaFile(title: String, initialPath: String? = null): String? {
        val startTarget = resolveStartTarget(initialPath)

        when (
            val nativeRes = WindowsNativeFileDialog.pickSingleFile(
                title = title,
                initialDir = startTarget,
                filters = MEDIA_NATIVE_FILTERS,
            )
        ) {
            is WindowsNativeFileDialog.NativeDialogResult.Selected -> {
                rememberDirectory(nativeRes.value)
                return nativeRes.value.absolutePath
            }
            WindowsNativeFileDialog.NativeDialogResult.Cancelled -> return null
            is WindowsNativeFileDialog.NativeDialogResult.Unavailable -> Unit
        }

        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.FILES_ONLY
            isAcceptAllFileFilterUsed = true
            addChoosableFileFilter(
                FileNameExtensionFilter(
                    "媒体文件 (JPG, HEIC, PNG, WEBP, DNG, MP4, MOV, MKV...)",
                    "jpg", "jpeg", "heic", "heif", "png", "webp", "dng", "gif", "tif", "tiff",
                    "mp4", "mov", "m4v", "3gp", "mkv", "avi", "wmv", "webm",
                )
            )
            if (startTarget != null) {
                currentDirectory = if (startTarget.isDirectory) startTarget else startTarget.parentFile
            }
        }
        val ret = chooser.showOpenDialog(null)
        return if (ret == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { rememberDirectory(it) }?.absolutePath
        } else {
            null
        }
    }

    fun pickMultipleMediaFiles(title: String, initialDir: String? = null): List<File> {
        val startTarget = resolveStartTarget(initialDir)

        when (
            val nativeRes = WindowsNativeFileDialog.pickMultipleFiles(
                title = title,
                initialDir = startTarget,
                filters = MEDIA_NATIVE_FILTERS,
            )
        ) {
            is WindowsNativeFileDialog.NativeDialogResult.Selected -> {
                val files = nativeRes.value.filter { it.isFile }
                files.firstOrNull()?.let { rememberDirectory(it) }
                return files
            }
            WindowsNativeFileDialog.NativeDialogResult.Cancelled -> return emptyList()
            is WindowsNativeFileDialog.NativeDialogResult.Unavailable -> Unit
        }

        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.FILES_ONLY
            isMultiSelectionEnabled = true
            isAcceptAllFileFilterUsed = true
            addChoosableFileFilter(
                FileNameExtensionFilter(
                    "媒体文件 (JPG, HEIC, PNG, WEBP, DNG, MP4, MOV, MKV...)",
                    "jpg", "jpeg", "heic", "heif", "png", "webp", "dng", "gif", "tif", "tiff",
                    "mp4", "mov", "m4v", "3gp", "mkv", "avi", "wmv", "webm",
                )
            )
            if (startTarget != null) {
                currentDirectory = if (startTarget.isDirectory) startTarget else startTarget.parentFile
            }
        }
        val ret = chooser.showOpenDialog(null)
        return if (ret == JFileChooser.APPROVE_OPTION) {
            val files = chooser.selectedFiles?.filter { it.isFile }.orEmpty()
            files.firstOrNull()?.let { rememberDirectory(it) }
            files
        } else {
            emptyList()
        }
    }

    fun parseUserDateTimeInput(raw: String): LocalDateTimeParts? {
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

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L * 1024L -> "${"%.2f".format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
            bytes >= 1024L * 1024L -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
            bytes >= 1024L -> "${"%.0f".format(bytes / 1024.0)} KB"
            else -> "$bytes B"
        }
    }

    fun revealInExplorer(target: File) {
        if (!target.exists()) return
        val os = System.getProperty("os.name").orEmpty().lowercase()
        runCatching {
            if (os.contains("win")) {
                if (target.isDirectory) {
                    ProcessBuilder("explorer.exe", target.absolutePath).start()
                } else {
                    ProcessBuilder("explorer.exe", "/select,${target.absolutePath}").start()
                }
            } else if (Desktop.isDesktopSupported()) {
                val dir = if (target.isDirectory) target else target.parentFile ?: target
                Desktop.getDesktop().open(dir)
            }
        }
    }

    fun pickZipFile(title: String, initialPath: String? = null): File? {
        val startTarget = resolveStartTarget(initialPath)
        val zipFilters = listOf(
            WindowsNativeFileDialog.FileFilterSpec("ZIP 压缩包 (*.zip)", "*.zip"),
            WindowsNativeFileDialog.FileFilterSpec("所有文件 (*.*)", "*.*"),
        )
        when (val nativeRes = WindowsNativeFileDialog.pickSingleFile(title = title, initialDir = startTarget, filters = zipFilters)) {
            is WindowsNativeFileDialog.NativeDialogResult.Selected -> {
                rememberDirectory(nativeRes.value)
                return nativeRes.value
            }
            WindowsNativeFileDialog.NativeDialogResult.Cancelled -> return null
            is WindowsNativeFileDialog.NativeDialogResult.Unavailable -> Unit
        }

        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.FILES_ONLY
            isAcceptAllFileFilterUsed = true
            addChoosableFileFilter(FileNameExtensionFilter("ZIP 压缩包 (*.zip)", "zip"))
            if (startTarget != null) {
                currentDirectory = if (startTarget.isDirectory) startTarget else startTarget.parentFile
            }
        }
        val ret = chooser.showOpenDialog(null)
        return if (ret == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { rememberDirectory(it) }
        } else {
            null
        }
    }

    fun pickExecutableFile(
        title: String,
        initialPath: String? = null,
        preferredExeNames: List<String> = emptyList(),
    ): File? {
        val startTarget = resolveStartTarget(initialPath)
        val cleanNames = preferredExeNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val exeFilters = buildList {
            if (cleanNames.isNotEmpty()) {
                val pattern = cleanNames.joinToString(";")
                add(WindowsNativeFileDialog.FileFilterSpec("${cleanNames.first()} ($pattern)", pattern))
            }
            add(WindowsNativeFileDialog.FileFilterSpec("Windows 可执行文件 (*.exe)", "*.exe"))
            add(WindowsNativeFileDialog.FileFilterSpec("所有文件 (*.*)", "*.*"))
        }
        when (val nativeRes = WindowsNativeFileDialog.pickSingleFile(title = title, initialDir = startTarget, filters = exeFilters)) {
            is WindowsNativeFileDialog.NativeDialogResult.Selected -> {
                rememberDirectory(nativeRes.value)
                return nativeRes.value
            }
            WindowsNativeFileDialog.NativeDialogResult.Cancelled -> return null
            is WindowsNativeFileDialog.NativeDialogResult.Unavailable -> Unit
        }

        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.FILES_ONLY
            isAcceptAllFileFilterUsed = true
            addChoosableFileFilter(FileNameExtensionFilter("Windows 可执行文件 (*.exe)", "exe"))
            if (startTarget != null) {
                currentDirectory = if (startTarget.isDirectory) startTarget else startTarget.parentFile
            }
        }
        val ret = chooser.showOpenDialog(null)
        return if (ret == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.also { rememberDirectory(it) }
        } else {
            null
        }
    }

    fun openUrlInBrowser(url: String) {
        runCatching {
            val uri = java.net.URI(url)
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
            } else {
                ProcessBuilder("cmd", "/c", "start", "", url).start()
            }
        }
    }
}

/**
 * 通用桌面缩略图瓷砖（自动加载 JPG/PNG/GIF/WEBP、FFmpeg 视频首帧、ImageMagick HEIC 并支持点击放大预览）
 */
@Composable
fun DesktopMediaThumb(
    file: File,
    kind: MediaKind,
    toolChain: ToolChainStatus,
    sizeDp: Dp = 48.dp,
    cornerDp: Dp = 9.dp,
    isMotionPhoto: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val decodePx = remember(sizeDp) { (sizeDp.value * 2.4f).toInt().coerceIn(120, 320) }
    var bitmap by remember(file.absolutePath, file.lastModified(), file.length()) {
        mutableStateOf(DesktopThumbnailCache.peekMemory(file, decodePx))
    }

    LaunchedEffect(file.absolutePath, file.lastModified(), file.length(), toolChain) {
        if (bitmap == null) {
            bitmap = DesktopThumbnailCache.loadThumbnail(file, kind, toolChain, maxSide = decodePx)
        }
    }

    val clickMod = if (onClick != null) {
        Modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(cornerDp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = if (kind == MediaKind.VIDEO) "VID" else file.extension.uppercase().take(4).ifEmpty { "IMG" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }

        if (kind == MediaKind.VIDEO) {
            VideoPlayCornerBadge(
                compact = sizeDp < 96.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(if (sizeDp < 96.dp) 3.dp else 5.dp),
            )
        } else if (isMotionPhoto) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text("LIVE", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

/**
 * 精致右下角视频播放角标（风格 B）：
 * 采用 Canvas 矢量绘制光学居中白色三角，彻底消除 Windows 字体 `▶` 字符基线偏右/偏下的视觉偏移。
 */
@Composable
fun VideoPlayCornerBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val badgeWidth = if (compact) 18.dp else 24.dp
    val badgeHeight = if (compact) 14.dp else 18.dp
    val cornerRadius = if (compact) 4.dp else 5.dp

    Box(
        modifier = modifier
            .size(width = badgeWidth, height = badgeHeight)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(0.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val triHeight = size.height * 0.56f
            val triWidth = triHeight * 0.866f
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            // 光学微右移 0.08 * triWidth，使正三角形视觉重心精确落于胶囊正中
            val left = centerX - triWidth * 0.42f
            val right = centerX + triWidth * 0.58f
            val top = centerY - triHeight / 2f
            val bottom = centerY + triHeight / 2f

            val triangle = Path().apply {
                moveTo(left, top)
                lineTo(right, centerY)
                lineTo(left, bottom)
                close()
            }
            drawPath(path = triangle, color = Color.White)
        }
    }
}

/**
 * 桌面端大图灯箱预览弹窗
 */
@Composable
fun MediaLightboxDialog(
    file: File,
    kind: MediaKind,
    toolChain: ToolChainStatus,
    subtitle: String = "",
    onOpenInExif: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val s = LocalStrings.current
    var fullBitmap by remember(file.absolutePath, file.lastModified()) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(file.absolutePath, file.lastModified()) { mutableStateOf(true) }

    LaunchedEffect(file.absolutePath, file.lastModified(), toolChain) {
        loading = true
        fullBitmap = DesktopThumbnailCache.loadFullPreview(file, kind, toolChain, maxSide = 1400)
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 560.dp, max = 960.dp)
                .heightIn(min = 420.dp, max = 760.dp)
                .padding(24.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val info = buildString {
                            append(DesktopUiHelpers.formatFileSize(file.length()))
                            if (subtitle.isNotBlank()) append("  ·  $subtitle")
                        }
                        Text(
                            text = info,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { DesktopUiHelpers.revealInExplorer(file) }) {
                            Text(s.openInExplorerBtn)
                        }
                        if (onOpenInExif != null) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenInExif()
                                },
                            ) {
                                Text(s.openInExifBtn)
                            }
                        }
                        OutlinedButton(onClick = onDismiss) {
                            Text(s.closeBtn)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101318)),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        loading -> CircularProgressIndicator()
                        fullBitmap != null -> Image(
                            bitmap = fullBitmap!!,
                            contentDescription = file.name,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.Medium,
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                        )
                        else -> Text(
                            text = file.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    }
}
