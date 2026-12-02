package io.github.nanodaovo.shioridcim.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.ExifTagCatalog
import io.github.nanodaovo.shioridcim.core.domain.ExifTagCategory
import io.github.nanodaovo.shioridcim.core.domain.ExifTagEntry
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.SingleFileEditPatch
import io.github.nanodaovo.shioridcim.core.engine.geo.GeoCoordinateUtils
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopExifEditorEngine
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.LocalMapPickerServer
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.UndoHistoryManager
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * ============================================================================
 * Tab 3：EXIF 编辑 — 单文件全量元数据精修工作台（M4.1 全面升级版）
 *
 * M4.1 核心对齐与超越移动端：
 * 1. 全状态保活（[ExifEditorTabState]）+ 支持从「批量修复」一键跳转载入 + 时光机回滚自动重读；
 * 2. 全格式缩略图（JPG/PNG/GIF/WEBP + FFmpeg 视频首帧 + ImageMagick HEIC）+ 点击弹出大图灯箱预览 + 定位文件；
 * 3. 右侧快捷工作室新增 **单文件时区偏移 (`OffsetTime`)** 与 **6 档方向 (`EXIF:Orientation`)** 可视化编辑；
 * 4. 左侧全量标签表新增 **ICC 矩阵噪音默认折叠（仅保留单行色彩配置名）** + **中文枚举可读语义层**；
 * 5. 原生快捷键：`Ctrl+O` 选文件、`Ctrl+S` 保存全部待提交修改！
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExifEditorTab(
    state: ExifEditorTabState,
    settings: AppSettings,
    toolChain: ToolChainStatus,
    undoManager: UndoHistoryManager,
    splitRatio: Float,
    terminalHeightDp: Float,
    incomingDrop: FileDropEvent?,
    incomingExternalFile: Pair<Long, File>?,
    externalRefreshToken: Long,
    openShortcutToken: Long,
    saveShortcutToken: Long,
    onSplitRatioChange: (Float) -> Unit,
    onTerminalHeightChange: (Float) -> Unit,
    onCommitLayoutPrefs: () -> Unit,
    onDropConsumed: () -> Unit,
    onExternalFileConsumed: () -> Unit,
    onUndoHistoryChanged: () -> Unit,
    onOpenEngineSettings: (EngineId) -> Unit = {},
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()

    var showAddTagDialog by remember { mutableStateOf(false) }
    var showLightbox by remember { mutableStateOf(false) }

    val mapPickerServer = remember {
        LocalMapPickerServer { wgs84, providerName ->
            scope.launch(Dispatchers.Main) {
                state.latText = "%.6f".format(wgs84.latitude)
                state.lngText = "%.6f".format(wgs84.longitude)
                state.inputIsGcj02 = false
                state.clearGpsPending = false
                state.gpsEditDirty = true
                state.mapPickedNotice = "$providerName -> WGS-84 (${state.latText}, ${state.lngText})"
                state.appendLog("[Map] $providerName -> WGS-84 (${state.latText}, ${state.lngText})")
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { mapPickerServer.stop() }
    }

    fun loadFile(rawPath: String) {
        val target = File(rawPath.trim().trim('"'))
        if (!target.exists() || !target.isFile) {
            state.appendLog("[!] File not found: $rawPath")
            return
        }
        DesktopUiHelpers.rememberDirectory(target)
        scope.launch {
            state.isBusy = true
            state.progressRatio = 0.25f
            state.appendLog("Reading metadata: ${target.name} ...")
            val dump = DesktopExifEditorEngine.inspectFile(
                file = target,
                toolChain = toolChain,
                tzOffsetMinutes = settings.defaultTzOffsetMinutes,
            )
            state.currentDump = dump
            state.resetEditsFromDump(dump, settings.defaultTzOffsetMinutes)
            state.progressRatio = 0.72f
            state.thumbnailBitmap = DesktopThumbnailCache.loadThumbnail(
                file = target,
                kind = dump.kind,
                toolChain = toolChain,
                maxSide = 220,
            )
            state.progressRatio = 1f
            val writableCnt = dump.tags.count { it.writable }
            val motionNote = if (dump.isMotionPhotoWarning) " [Motion Photo Warning]" else ""
            state.appendLog("Loaded ${dump.tags.size} tags ($writableCnt editable)$motionNote")
            state.isBusy = false
        }
    }

    // 响应来自「批量修复」页的一键跳转精修
    LaunchedEffect(incomingExternalFile?.first) {
        val pair = incomingExternalFile ?: return@LaunchedEffect
        val file = pair.second
        state.filePathText = file.absolutePath
        loadFile(file.absolutePath)
        onExternalFileConsumed()
    }

    // 响应「时光机」批量还原后自动重读当前正在编辑的文件（对齐移动端 externalRefreshToken！）
    var handledRefreshToken by remember { mutableStateOf(externalRefreshToken) }
    LaunchedEffect(externalRefreshToken) {
        if (externalRefreshToken != handledRefreshToken) {
            handledRefreshToken = externalRefreshToken
            val openPath = state.currentDump?.filePath
            if (!openPath.isNullOrBlank() && File(openPath).exists() && !state.isBusy) {
                loadFile(openPath)
            }
        }
    }

    // 响应 Ctrl+O 快捷选文件
    var handledOpenToken by remember { mutableStateOf(openShortcutToken) }
    LaunchedEffect(openShortcutToken) {
        if (openShortcutToken != handledOpenToken && !state.isBusy) {
            handledOpenToken = openShortcutToken
            DesktopUiHelpers.pickSingleMediaFile(s.pickFileBtn, state.filePathText)?.let { picked ->
                state.filePathText = picked
                loadFile(picked)
            }
        }
    }

    // 响应来自窗口的原生拖拽投放
    LaunchedEffect(incomingDrop?.id) {
        val event = incomingDrop ?: return@LaunchedEffect
        val dropped = event.files
        val firstMediaFile = dropped.firstOrNull { it.isFile }
            ?: dropped.firstOrNull { it.isDirectory }
                ?.listFiles()
                ?.firstOrNull { it.isFile && DesktopExifEditorEngine.detectMediaKind(it) != MediaKind.UNKNOWN }
        if (firstMediaFile != null) {
            state.filePathText = firstMediaFile.absolutePath
            loadFile(firstMediaFile.absolutePath)
            if (dropped.size > 1) {
                state.appendLog("[Info] Loaded first file: ${firstMediaFile.name}")
            }
        } else {
            state.appendLog("[!] No supported media file found in dropped items")
        }
        onDropConsumed()
    }

    fun updateTagEdit(qualifiedKey: String, newValue: String) {
        val orig = state.currentDump?.tags?.firstOrNull { it.qualifiedKey.equals(qualifiedKey, ignoreCase = true) }
        val next = state.pendingTagEdits.toMutableMap()
        if (orig != null && orig.rawValue == newValue) {
            next.remove(orig.qualifiedKey)
            next.remove(qualifiedKey)
        } else if (orig == null && newValue.isEmpty()) {
            next.remove(qualifiedKey)
        } else {
            val canonicalKey = orig?.qualifiedKey ?: qualifiedKey
            next[canonicalKey] = newValue
        }
        state.pendingTagEdits = next
    }

    fun revertSingleTag(qualifiedKey: String) {
        val next = state.pendingTagEdits.toMutableMap()
        next.remove(qualifiedKey)
        state.pendingTagEdits = next
    }

    fun readQuickFieldValue(qualifiedKey: String): String {
        state.pendingTagEdits.entries.firstOrNull { it.key.equals(qualifiedKey, ignoreCase = true) }?.let { return it.value }
        return state.currentDump?.tags?.firstOrNull { it.qualifiedKey.equals(qualifiedKey, ignoreCase = true) }?.rawValue ?: ""
    }

    val resolvedNewGps: GeoLocation? = remember(state.gpsEditDirty, state.clearGpsPending, state.latText, state.lngText, state.inputIsGcj02) {
        if (!state.gpsEditDirty || state.clearGpsPending) return@remember null
        val lat = state.latText.trim().toDoubleOrNull() ?: return@remember null
        val lng = state.lngText.trim().toDoubleOrNull() ?: return@remember null
        val raw = GeoLocation(lat, lng)
        if (!raw.isValid()) return@remember null
        if (state.inputIsGcj02) GeoCoordinateUtils.gcj02ToWgs84(lat, lng) else raw
    }

    val parsedQuickTzMinutes: Int? = remember(state.quickTzOffsetText) {
        LocalDateTimeParts.parseTzOffsetMinutes(state.quickTzOffsetText)
    }
    val effectiveTzMinutes: Int = parsedQuickTzMinutes
        ?: state.currentDump?.captureTzOffsetMinutes
        ?: settings.defaultTzOffsetMinutes

    val parsedQuickTime = remember(state.quickTimeDirty, state.quickTzDirty, state.quickTimeText) {
        if (!state.quickTimeDirty && !state.quickTzDirty) {
            null
        } else {
            DesktopUiHelpers.parseUserDateTimeInput(state.quickTimeText)
        }
    }

    val effectiveTagChanges = remember(state.pendingTagEdits, state.quickOrientationDirty, state.quickOrientationCode) {
        val map = state.pendingTagEdits.toMutableMap()
        if (state.quickOrientationDirty && !state.quickOrientationCode.isNullOrBlank()) {
            map["EXIF:Orientation#"] = state.quickOrientationCode!!
        }
        map
    }

    val pendingChangeCount = remember(effectiveTagChanges, parsedQuickTime, resolvedNewGps, state.clearGpsPending) {
        effectiveTagChanges.size +
            (if (parsedQuickTime != null) 1 else 0) +
            (if (state.clearGpsPending || resolvedNewGps != null) 1 else 0)
    }

    fun submitSaveEdits() {
        val dump = state.currentDump ?: return
        if (state.isBusy || pendingChangeCount <= 0) return
        val targetFile = File(dump.filePath)
        val patch = SingleFileEditPatch(
            tagChanges = effectiveTagChanges,
            newLocation = if (state.clearGpsPending) null else resolvedNewGps,
            clearLocation = state.clearGpsPending,
            quickCaptureTime = parsedQuickTime,
            syncFileTimestamps = state.syncMtime,
            tzOffsetMinutes = effectiveTzMinutes,
        )
        scope.launch {
            state.isBusy = true
            state.progressRatio = 0.25f
            val result = DesktopExifEditorEngine.applyEdits(
                file = targetFile,
                dump = dump,
                patch = patch,
                toolChain = toolChain,
                onLog = { line -> state.appendLog(line) },
            )
            state.progressRatio = 0.75f
            if (result.success) {
                result.undoRecord?.let { rec ->
                    undoManager.appendRecord(rec)
                    onUndoHistoryChanged()
                }
                state.appendLog("[OK] ${result.message}")
                val refreshed = DesktopExifEditorEngine.inspectFile(
                    file = targetFile,
                    toolChain = toolChain,
                    tzOffsetMinutes = settings.defaultTzOffsetMinutes,
                )
                state.currentDump = refreshed
                state.resetEditsFromDump(refreshed, settings.defaultTzOffsetMinutes)
                state.thumbnailBitmap = DesktopThumbnailCache.loadThumbnail(
                    file = targetFile,
                    kind = refreshed.kind,
                    toolChain = toolChain,
                    maxSide = 220,
                )
            } else {
                state.appendLog("[FAIL] ${result.message}")
            }
            state.progressRatio = 1f
            state.isBusy = false
        }
    }

    // 响应 Ctrl+S 快捷键保存修改！
    var handledSaveToken by remember { mutableStateOf(saveShortcutToken) }
    LaunchedEffect(saveShortcutToken) {
        if (saveShortcutToken != handledSaveToken) {
            handledSaveToken = saveShortcutToken
            submitSaveEdits()
        }
    }

    val combinedTagEntries: List<ExifTagEntry> = remember(state.currentDump, state.pendingTagEdits, state.collapseIccNoise) {
        val rawBase = state.currentDump?.tags ?: emptyList()
        val base = if (state.collapseIccNoise) {
            rawBase.filterNot { ExifTagCatalog.isNoisyIccSubTag(it.group, it.tagName) }
        } else {
            rawBase
        }
        val baseKeyLower = base.map { it.qualifiedKey.lowercase() }.toSet()
        val customAdded = state.pendingTagEdits.entries
            .filter { (k, _) -> k.lowercase() !in baseKeyLower }
            .map { (k, v) ->
                val colon = k.indexOf(':')
                val grp = if (colon > 0) k.substring(0, colon) else "EXIF"
                val tag = if (colon > 0) k.substring(colon + 1) else k
                ExifTagEntry(
                    group = grp,
                    tagName = tag,
                    qualifiedKey = k,
                    displayValue = v,
                    rawValue = "",
                    category = ExifTagCatalog.classify(grp, tag),
                    writable = true,
                    friendlyNameZh = ExifTagCatalog.friendlyNameZh(tag),
                )
            }
        customAdded + base
    }

    val hiddenIccCount = remember(state.currentDump, state.collapseIccNoise) {
        if (!state.collapseIccNoise) 0 else state.currentDump?.tags?.count { ExifTagCatalog.isNoisyIccSubTag(it.group, it.tagName) } ?: 0
    }

    val filteredTags: List<ExifTagEntry> = remember(
        combinedTagEntries,
        state.activeCategory,
        state.onlyWritable,
        state.onlyModified,
        state.searchQuery,
        state.pendingTagEdits,
    ) {
        val q = state.searchQuery.trim()
        combinedTagEntries.filter { entry ->
            val catOk = when (state.activeCategory) {
                ExifCategoryFilterUi.ALL -> true
                ExifCategoryFilterUi.TIME -> entry.category == ExifTagCategory.TIME
                ExifCategoryFilterUi.LOCATION -> entry.category == ExifTagCategory.LOCATION
                ExifCategoryFilterUi.CAMERA -> entry.category == ExifTagCategory.CAMERA
                ExifCategoryFilterUi.AUTHOR -> entry.category == ExifTagCategory.AUTHOR
                ExifCategoryFilterUi.VIDEO -> entry.category == ExifTagCategory.VIDEO
                ExifCategoryFilterUi.OTHER -> entry.category == ExifTagCategory.OTHER
            }
            if (!catOk) return@filter false
            if (state.onlyWritable && !entry.writable) return@filter false
            val isEdited = entry.qualifiedKey in state.pendingTagEdits
            if (state.onlyModified && !isEdited) return@filter false
            if (q.isEmpty()) return@filter true
            val effectiveVal = state.pendingTagEdits[entry.qualifiedKey] ?: entry.displayValue
            entry.qualifiedKey.contains(q, ignoreCase = true) ||
                entry.tagName.contains(q, ignoreCase = true) ||
                (entry.friendlyNameZh?.contains(q, ignoreCase = true) == true) ||
                effectiveVal.contains(q, ignoreCase = true)
        }
    }

    val isChineseUi = settings.language == AppLanguage.ZH_CN || settings.language == AppLanguage.ZH_TW

    Column(
        modifier = Modifier.fillMaxSize().padding(WorkbenchLayout.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // ==================== 1. 顶部单文件选择栏 ====================
        SoftCard(modifier = Modifier.fillMaxWidth(), contentPaddingDp = WorkbenchLayout.TOP_CARD_PADDING_DP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.filePathText,
                    onValueChange = { state.filePathText = it },
                    label = { Text(s.exifFilePathLabel) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                OutlinedButton(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    enabled = !state.isBusy,
                    onClick = {
                        DesktopUiHelpers.pickSingleMediaFile(s.pickFileBtn, state.filePathText)?.let { picked ->
                            state.filePathText = picked
                            loadFile(picked)
                        }
                    },
                ) { Text(s.pickFileBtn) }
                Button(
                    modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                    enabled = !state.isBusy && state.filePathText.isNotBlank(),
                    onClick = { loadFile(state.filePathText) },
                ) { Text(s.exifInspectBtn) }
            }
        }

        Spacer(Modifier.height(WorkbenchLayout.SECTION_SPACING))

        // ==================== 2. 中间可拖拽双栏主体（左：双列 EXIF 详表 ↔ 右：宽裕快捷工作室） ====================
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val clampedRatio = splitRatio.coerceIn(0.45f, 0.78f)
            Row(modifier = Modifier.fillMaxSize()) {
                // ---------- 左侧双列全量 EXIF 标签表 ----------
                SoftCard(
                    modifier = Modifier.weight(clampedRatio).fillMaxHeight(),
                    contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
                ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val total = combinedTagEntries.size
                    CleanPillButton(
                        text = "${s.exifCatAll} ($total)",
                        selected = state.activeCategory == ExifCategoryFilterUi.ALL,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.ALL },
                    )
                    CleanPillButton(
                        text = "${s.exifCatTime} (${combinedTagEntries.count { it.category == ExifTagCategory.TIME }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.TIME,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.TIME },
                    )
                    CleanPillButton(
                        text = "${s.exifCatLocation} (${combinedTagEntries.count { it.category == ExifTagCategory.LOCATION }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.LOCATION,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.LOCATION },
                    )
                    CleanPillButton(
                        text = "${s.exifCatCamera} (${combinedTagEntries.count { it.category == ExifTagCategory.CAMERA }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.CAMERA,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.CAMERA },
                    )
                    CleanPillButton(
                        text = "${s.exifCatAuthor} (${combinedTagEntries.count { it.category == ExifTagCategory.AUTHOR }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.AUTHOR,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.AUTHOR },
                    )
                    CleanPillButton(
                        text = "${s.exifCatVideo} (${combinedTagEntries.count { it.category == ExifTagCategory.VIDEO }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.VIDEO,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.VIDEO },
                    )
                    CleanPillButton(
                        text = "${s.exifCatOther} (${combinedTagEntries.count { it.category == ExifTagCategory.OTHER }})",
                        selected = state.activeCategory == ExifCategoryFilterUi.OTHER,
                        onClick = { state.activeCategory = ExifCategoryFilterUi.OTHER },
                    )
                    CleanPillButton(
                        text = s.exifOnlyWritable,
                        selected = state.onlyWritable,
                        onClick = { state.onlyWritable = !state.onlyWritable },
                    )
                    CleanPillButton(
                        text = "${s.exifOnlyModified} (${state.pendingTagEdits.size})",
                        selected = state.onlyModified,
                        onClick = { state.onlyModified = !state.onlyModified },
                    )
                }

                // 搜索框 + 新增标签 + ICC 降噪折叠开关
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { state.searchQuery = it },
                        label = { Text(s.exifSearchTagLabel) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedButton(
                        modifier = Modifier.padding(top = WorkbenchLayout.TEXT_FIELD_ACTION_TOP_OFFSET),
                        enabled = state.currentDump != null && !state.isBusy,
                        onClick = { showAddTagDialog = true },
                    ) { Text(s.exifAddTagBtn) }
                }

                SettingSwitchRow(
                    checked = state.collapseIccNoise,
                    onCheckedChange = { state.collapseIccNoise = it },
                    label = s.exifCollapseIccNoiseSwitch + if (hiddenIccCount > 0) " (-$hiddenIccCount)" else "",
                )

                if (state.currentDump != null && !state.currentDump!!.loadedViaExifTool) {
                    val es = remember(settings.language) { engineStringsFor(settings.language) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = s.exifFallbackWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            CompactActionButton(
                                text = es.goInstallEngineBtn,
                                horizontalPaddingDp = 8.dp,
                                verticalPaddingDp = 4.dp,
                                onClick = { onOpenEngineSettings(EngineId.EXIFTOOL) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                when {
                    state.currentDump == null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = s.exifEmptyHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    filteredTags.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = s.exifNoMatchingTagsHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        val existingKeySet = remember(state.currentDump) {
                            state.currentDump?.tags?.map { it.qualifiedKey }?.toSet() ?: emptySet()
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            gridItems(filteredTags, key = { it.qualifiedKey }) { entry ->
                                val isEdited = entry.qualifiedKey in state.pendingTagEdits
                                val isNewCustom = entry.qualifiedKey !in existingKeySet
                                val currentVal = state.pendingTagEdits[entry.qualifiedKey] ?: entry.rawValue
                                val isMarkedDeleted = isEdited && !isNewCustom && currentVal.isEmpty()

                                ExifTagRow(
                                    entry = entry,
                                    currentValue = currentVal,
                                    isChineseUi = isChineseUi,
                                    isEdited = isEdited,
                                    isNewCustom = isNewCustom,
                                    isMarkedDeleted = isMarkedDeleted,
                                    onValueChange = { newVal -> updateTagEdit(entry.qualifiedKey, newVal) },
                                    onMarkDelete = { updateTagEdit(entry.qualifiedKey, "") },
                                    onRevert = { revertSingleTag(entry.qualifiedKey) },
                                )
                            }
                        }
                    }
                }
            }

            // ---------- 可拖拽左右分隔条（默认 61:39，双击复原！） ----------
            VerticalPaneSplitter(
                totalWidthPx = totalWidthPx,
                currentRatio = clampedRatio,
                minRatio = 0.45f,
                maxRatio = 0.78f,
                onRatioChange = onSplitRatioChange,
                onDragEnd = onCommitLayoutPrefs,
                onDoubleClickReset = {
                    onSplitRatioChange(AppSettings.DEFAULT_EXIF_SPLIT_RATIO)
                    onCommitLayoutPrefs()
                },
            )

            // ---------- 右侧快捷精修工作室 ----------
            SoftCard(
                modifier = Modifier.weight(1f - clampedRatio).fillMaxHeight(),
                contentPaddingDp = WorkbenchLayout.CONTENT_CARD_PADDING_DP,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = s.exifQuickPanelTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        Text(
                            text = s.exifShortcutHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val dump = state.currentDump
                        if (dump != null) {
                            // 文件概览与全格式缩略图预览卡片（点击放大灯箱 + 定位文件！）
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable { showLightbox = true },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (state.thumbnailBitmap != null) {
                                            Image(
                                                bitmap = state.thumbnailBitmap!!,
                                                contentDescription = dump.fileName,
                                                contentScale = ContentScale.Crop,
                                                filterQuality = FilterQuality.Medium,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text(
                                                text = if (dump.kind == MediaKind.VIDEO) "VIDEO" else "IMG",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = dump.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val dimStr = if (dump.widthPx != null && dump.heightPx != null) {
                                            "${dump.widthPx}×${dump.heightPx}  |  "
                                        } else ""
                                        Text(
                                            text = "$dimStr${DesktopUiHelpers.formatFileSize(dump.fileSizeBytes)}  |  ${dump.tags.size} tags",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "mtime: ${dump.fileModifiedTime?.toDisplayString() ?: "?"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    CompactActionButton(
                                        text = s.openInExplorerBtn,
                                        outlined = true,
                                        horizontalPaddingDp = 10.dp,
                                        verticalPaddingDp = 6.dp,
                                        onClick = { DesktopUiHelpers.revealInExplorer(File(dump.filePath)) },
                                    )
                                }
                            }

                            if (dump.isMotionPhotoWarning) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = "! ${s.exifMotionPhotoWarningTitle}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = s.exifMotionPhotoWarningBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        // ---- 快捷拍摄时间 + 单文件时区偏移（对齐移动端！） ----
                        OutlinedTextField(
                            value = state.quickTimeText,
                            onValueChange = {
                                state.quickTimeText = it
                                state.quickTimeDirty = true
                            },
                            label = {
                                Text(
                                    text = s.exifQuickTimeLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            enabled = state.currentDump != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = state.quickTzOffsetText,
                            onValueChange = {
                                state.quickTzOffsetText = it
                                state.quickTzDirty = true
                            },
                            label = {
                                Text(
                                    text = s.exifTimezoneLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            enabled = state.currentDump != null && !state.isBusy,
                            isError = state.quickTzOffsetText.isNotBlank() && parsedQuickTzMinutes == null,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("+08:00", "+09:00", "+00:00", "-05:00", "-08:00").forEach { tz ->
                                CleanPillButton(
                                    text = tz,
                                    selected = state.quickTzOffsetText.trim() == tz,
                                    onClick = {
                                        if (state.currentDump != null && !state.isBusy) {
                                            state.quickTzOffsetText = tz
                                            state.quickTzDirty = true
                                        }
                                    },
                                )
                            }
                        }
                        SettingSwitchRow(
                            checked = state.syncMtime,
                            onCheckedChange = { state.syncMtime = it },
                            label = s.exifSyncMtimeSwitch,
                        )

                        // ---- 6 档画面旋转方向快捷选择（图片模式展示，对齐移动端！） ----
                        if (state.currentDump?.kind == MediaKind.IMAGE) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(s.exifOrientationLabel, style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ExifTagCatalog.ORIENTATION_OPTIONS.forEach { (code, _) ->
                                    CleanPillButton(
                                        text = ExifTagCatalog.orientationLabel(code, settings.language),
                                        selected = state.quickOrientationCode == code,
                                        onClick = {
                                            if (!state.isBusy) {
                                                state.quickOrientationCode = code
                                                state.quickOrientationDirty = (code != state.currentDump?.orientationCode)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // ---- 快捷 GPS 拍摄地点 ----
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(s.exifQuickGpsTitle, style = MaterialTheme.typography.titleSmall)
                            val gpsStatusLabel = when {
                                state.clearGpsPending -> s.exifDeletedBadge
                                state.currentDump?.location != null -> {
                                    val loc = state.currentDump!!.location!!
                                    "${s.exifCurrentGpsPrefix}${"%.4f".format(loc.latitude)}, ${"%.4f".format(loc.longitude)}"
                                }
                                else -> s.exifNoGpsText
                            }
                            Text(
                                text = gpsStatusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.clearGpsPending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                modifier = Modifier.weight(1f),
                                enabled = state.currentDump != null && !state.isBusy,
                                onClick = {
                                    val seedLoc = resolvedNewGps ?: state.currentDump?.location
                                    val url = mapPickerServer.openInBrowser(seedLoc)
                                    state.appendLog("[Map] $url")
                                },
                            ) { Text(s.openMapPickerBtn, maxLines = 1, overflow = TextOverflow.Ellipsis) }

                            OutlinedButton(
                                enabled = state.currentDump != null && !state.isBusy && (state.currentDump?.location != null || state.gpsEditDirty),
                                onClick = {
                                    state.clearGpsPending = true
                                    state.gpsEditDirty = false
                                    state.latText = ""
                                    state.lngText = ""
                                    state.mapPickedNotice = null
                                    state.appendLog("Marked GPS for removal (click Save to apply)")
                                },
                            ) { Text(s.exifClearGpsBtn) }
                        }

                        state.mapPickedNotice?.let { notice ->
                            Text(
                                text = "✓ $notice",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.latText,
                                onValueChange = {
                                    state.latText = it
                                    state.clearGpsPending = false
                                    state.gpsEditDirty = true
                                    state.mapPickedNotice = null
                                },
                                label = { Text(s.latitudeLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = state.lngText,
                                onValueChange = {
                                    state.lngText = it
                                    state.clearGpsPending = false
                                    state.gpsEditDirty = true
                                    state.mapPickedNotice = null
                                },
                                label = { Text(s.longitudeLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.inputIsGcj02,
                                enabled = state.currentDump != null && !state.isBusy,
                                onCheckedChange = { state.inputIsGcj02 = it },
                            )
                            Text(s.gcj02Checkbox, style = MaterialTheme.typography.bodySmall)
                        }
                        resolvedNewGps?.let { wgs ->
                            Text(
                                text = "${s.finalWgs84Prefix}${"%.5f".format(wgs.latitude)}, ${"%.5f".format(wgs.longitude)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // ---- 常用设备与作者字段（双语 + 底层英文键名） ----
                        Text(s.exifQuickCameraTitle, style = MaterialTheme.typography.titleSmall)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = readQuickFieldValue("EXIF:Make"),
                                onValueChange = { updateTagEdit("EXIF:Make", it) },
                                label = { Text(s.exifCameraMakeLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = readQuickFieldValue("EXIF:Model"),
                                onValueChange = { updateTagEdit("EXIF:Model", it) },
                                label = { Text(s.exifCameraModelLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                        }
                        OutlinedTextField(
                            value = readQuickFieldValue("EXIF:LensModel"),
                            onValueChange = { updateTagEdit("EXIF:LensModel", it) },
                            label = { Text(s.exifCameraLensLabel) },
                            enabled = state.currentDump != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = readQuickFieldValue("EXIF:Artist"),
                                onValueChange = { updateTagEdit("EXIF:Artist", it) },
                                label = { Text(s.exifAuthorArtistLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = readQuickFieldValue("EXIF:Copyright"),
                                onValueChange = { updateTagEdit("EXIF:Copyright", it) },
                                label = { Text(s.exifAuthorCopyrightLabel) },
                                enabled = state.currentDump != null && !state.isBusy,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                            )
                        }
                        OutlinedTextField(
                            value = readQuickFieldValue("EXIF:UserComment"),
                            onValueChange = { updateTagEdit("EXIF:UserComment", it) },
                            label = { Text(s.exifAuthorCommentLabel) },
                            enabled = state.currentDump != null && !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )

                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = state.currentDump != null && !state.isBusy,
                            onClick = {
                                val dump = state.currentDump ?: return@OutlinedButton
                                val scrubMap = DesktopExifEditorEngine.collectPrivacyScrubTags(dump)
                                val merged = state.pendingTagEdits.toMutableMap()
                                merged.putAll(scrubMap)
                                state.pendingTagEdits = merged
                                if (dump.location != null) {
                                    state.clearGpsPending = true
                                    state.gpsEditDirty = false
                                    state.latText = ""
                                    state.lngText = ""
                                }
                                state.appendLog("Marked ${scrubMap.size} privacy tags for scrubbing (click Save to apply)")
                            },
                        ) { Text(s.exifStripPrivacyBtn) }
                    }

                    // ---- 底部固定提交栏：重置全部 + 保存修改 (N) ----
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            modifier = Modifier.height(44.dp),
                            enabled = !state.isBusy && pendingChangeCount > 0,
                            onClick = {
                                state.resetEditsFromDump(state.currentDump, settings.defaultTzOffsetMinutes)
                                state.appendLog("Reset all unsaved changes")
                            },
                        ) { Text(s.exifResetEditsBtn) }

                        Button(
                            modifier = Modifier.weight(1f).height(44.dp),
                            enabled = !state.isBusy && state.currentDump != null && pendingChangeCount > 0,
                            onClick = { submitSaveEdits() },
                        ) {
                            Text(if (state.isBusy) s.exifSavingBtn else "${s.exifSaveBtnPrefix} ($pendingChangeCount)")
                        }
                    }
                }
            }
        }
        }

        // ==================== 3. 底部可拖拽统一日志终端 ====================
        WorkbenchLogTerminal(
            logs = state.logs,
            isBusy = state.isBusy,
            progressRatio = state.progressRatio,
            terminalHeightDp = terminalHeightDp,
            onTerminalHeightChange = onTerminalHeightChange,
            onTerminalHeightCommit = onCommitLayoutPrefs,
        )
    }

    // ==================== 弹窗 1：+ 新增自定义标签 ====================
    if (showAddTagDialog) {
        AddCustomTagDialog(
            onDismiss = { showAddTagDialog = false },
            onConfirm = { key, value ->
                updateTagEdit(key, value)
                state.appendLog("Added pending tag: $key = $value")
                showAddTagDialog = false
            },
        )
    }

    // ==================== 弹窗 2：大图灯箱预览 ====================
    if (showLightbox && state.currentDump != null) {
        val dump = state.currentDump!!
        MediaLightboxDialog(
            file = File(dump.filePath),
            kind = dump.kind,
            toolChain = toolChain,
            subtitle = dump.embeddedCaptureTime?.toDisplayString() ?: "mtime: ${dump.fileModifiedTime?.toDisplayString() ?: "?"}",
            onOpenInExif = null,
            onDismiss = { showLightbox = false },
        )
    }
}

/** 左侧单条 EXIF / 元数据标签行（中文释义 + 底层标准英文键名 + 枚举中文语义辅助显示） */
@Composable
private fun ExifTagRow(
    entry: ExifTagEntry,
    currentValue: String,
    isChineseUi: Boolean,
    isEdited: Boolean,
    isNewCustom: Boolean,
    isMarkedDeleted: Boolean,
    onValueChange: (String) -> Unit,
    onMarkDelete: () -> Unit,
    onRevert: () -> Unit,
) {
    val s = LocalStrings.current
    val bgColor = when {
        isMarkedDeleted -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f)
        isEdited || isNewCustom -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
    }

    val friendlyDisplay = remember(entry.tagName, currentValue, isChineseUi) {
        if (isChineseUi) ExifTagCatalog.formatDisplayValueZh(entry.tagName, currentValue) else currentValue
    }
    val hasSemanticTranslation = isChineseUi && friendlyDisplay != currentValue.trim() && currentValue.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, shape = RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val primaryLabel = if (isChineseUi && !entry.friendlyNameZh.isNullOrBlank()) {
                    "${entry.friendlyNameZh} (${entry.qualifiedKey})"
                } else {
                    entry.qualifiedKey
                }
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                when {
                    !entry.writable -> StatusBadge(s.exifReadOnlyBadge, isError = false, isHighlight = false)
                    isNewCustom -> StatusBadge(s.exifNewTagBadge, isError = false, isHighlight = true)
                    isMarkedDeleted -> StatusBadge(s.exifDeletedBadge, isError = true, isHighlight = false)
                    isEdited -> StatusBadge(s.exifModifiedBadge, isError = false, isHighlight = true)
                }
            }

            if (entry.writable) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (isEdited || isNewCustom) {
                        CompactActionButton(
                            text = "↺",
                            horizontalPaddingDp = 6.dp,
                            verticalPaddingDp = 3.dp,
                            onClick = onRevert,
                        )
                    }
                    if (!isNewCustom && !isMarkedDeleted) {
                        CompactActionButton(
                            text = "×",
                            tint = MaterialTheme.colorScheme.error,
                            horizontalPaddingDp = 6.dp,
                            verticalPaddingDp = 3.dp,
                            onClick = onMarkDelete,
                        )
                    }
                }
            }
        }

        if (entry.writable) {
            OutlinedTextField(
                value = currentValue,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                supportingText = if (hasSemanticTranslation) {
                    { Text(friendlyDisplay, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                } else {
                    null
                },
                placeholder = {
                    if (isMarkedDeleted) {
                        Text(
                            text = "(${s.exifDeletedBadge})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
        } else {
            Text(
                text = if (isChineseUi) ExifTagCatalog.formatDisplayValueZh(entry.tagName, entry.displayValue) else entry.displayValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    isError: Boolean,
    isHighlight: Boolean,
) {
    val bg = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isHighlight -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        isError -> MaterialTheme.colorScheme.error
        isHighlight -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomTagDialog(
    onDismiss: () -> Unit,
    onConfirm: (qualifiedKey: String, value: String) -> Unit,
) {
    val s = LocalStrings.current
    var keyInput by remember { mutableStateOf("EXIF:Artist") }
    var valueInput by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(520.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(s.exifAddTagDialogTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = s.exifAddTagPresetHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExifTagCatalog.COMMON_ADDABLE_PRESETS.forEach { preset ->
                        CleanPillButton(
                            text = "${preset.labelZh} (${preset.qualifiedKey.substringAfter(':')})",
                            selected = keyInput.equals(preset.qualifiedKey, ignoreCase = true),
                            onClick = {
                                keyInput = preset.qualifiedKey
                                if (preset.sampleValue.isNotBlank()) {
                                    valueInput = preset.sampleValue
                                }
                            },
                        )
                    }
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(s.exifTagKeyLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = valueInput,
                    onValueChange = { valueInput = it },
                    label = { Text(s.exifTagValueLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onDismiss) { Text(s.cancelBtn) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = keyInput.trim().isNotEmpty(),
                        onClick = { onConfirm(keyInput.trim(), valueInput) },
                    ) { Text(s.applyBtn) }
                }
            }
        }
    }
}
