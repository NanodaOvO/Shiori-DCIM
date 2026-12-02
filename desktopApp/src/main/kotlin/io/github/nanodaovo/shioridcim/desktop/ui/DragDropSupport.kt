package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import java.io.File
import java.net.URI
import java.net.URLDecoder

/**
 * ============================================================================
 * Windows 原生文件 & 文件夹拖拽支持（BUG-003 彻底根治版！）
 *
 * 【为什么之前 M2.2 拖拽会显示红叉 🚫？】
 * Compose Desktop 1.7 的真正渲染层是铺满窗口的最顶层 `SkiaLayer`，它自带默认拒绝拖拽的内部 DropTarget，
 * 所以之前把 AWT DropTarget 挂在底层 `window.contentPane` 时事件完全被 SkiaLayer 拦截拒绝了！
 *
 * 【本文件根治方案】
 * 使用 Compose Multiplatform 1.7 官方原生 `Modifier.dragAndDropTarget` 直接挂在 Compose 根容器上，
 * SkiaLayer 会主动接受 Windows 资源管理器拖入的单个/多个文件与文件夹，并安全解码中文/空格 URI！
 * ============================================================================
 */

/** 一次拖拽投放事件（带递增 ID，保证连续拖入同一目录也能响应） */
data class FileDropEvent(
    val id: Long,
    val files: List<File>,
)

/**
 * 为 Compose 根容器附加原生跨文件/文件夹拖拽 Modifier
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun Modifier.mediaFileDropTarget(
    onDraggingChanged: (Boolean) -> Unit,
    onFilesDropped: (List<File>) -> Unit,
): Modifier {
    val target = remember(onDraggingChanged, onFilesDropped) {
        object : DragAndDropTarget {
            override fun onStarted(event: DragAndDropEvent) {
                onDraggingChanged(true)
            }

            override fun onEntered(event: DragAndDropEvent) {
                onDraggingChanged(true)
            }

            override fun onExited(event: DragAndDropEvent) {
                onDraggingChanged(false)
            }

            override fun onEnded(event: DragAndDropEvent) {
                onDraggingChanged(false)
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                onDraggingChanged(false)
                val data = event.dragData()
                if (data is DragData.FilesList) {
                    val files = data.readFiles().mapNotNull { parseDroppedFileUri(it) }
                    if (files.isNotEmpty()) {
                        onFilesDropped(files)
                        return true
                    }
                }
                return false
            }
        }
    }

    return this.dragAndDropTarget(
        // 允许一切外部文件/文件夹拖拽进入（不再被 SkiaLayer 显示红叉拒绝！）
        shouldStartDragAndDrop = { true },
        target = target,
    )
}

/**
 * 健壮解析 Windows 拖拽传入的文件 URI（兼容中文路径、空格、括号与不同前缀格式）
 */
internal fun parseDroppedFileUri(raw: String): File? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    // 1. 标准 URI 解码（如 file:/D:/%E6%B5%8B%E8%AF%95/a%20b.mp4）
    runCatching {
        val f = File(URI(trimmed))
        if (f.exists()) return f
    }

    // 2. 兼容包含未转义空格的 file:/ 字符串
    runCatching {
        val f = File(URI(trimmed.replace(" ", "%20")))
        if (f.exists()) return f
    }

    // 3. 兜底剥离 file:/// 前缀并做 UTF-8 URL 解码
    val stripped = trimmed.removePrefix("file:///").removePrefix("file:/")
    val decoded = runCatching { URLDecoder.decode(stripped, "UTF-8") }.getOrDefault(stripped)
    return File(decoded).takeIf { it.exists() }
}
