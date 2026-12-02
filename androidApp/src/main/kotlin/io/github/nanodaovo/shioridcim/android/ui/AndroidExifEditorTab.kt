package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionState
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.engine.AndroidEditableExifDocument
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifEditRequest
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifEditorEngine
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifTagCategory
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifTagItem
import io.github.nanodaovo.shioridcim.android.engine.AndroidUndoManager
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ExifEditorSubMode {
    FORM,
    ALL_TAGS,
    ;

    fun label(a: AndroidStrings): String = when (this) {
        FORM -> a.exifSubModeQuick
        ALL_TAGS -> a.exifSubModeAllTags
    }
}

/**
 * ============================================================================
 * M3.3 Android 端单文件 EXIF / 视频元数据全量精修工作台
 *
 * - 支持图片（JPG / PNG / WebP / DNG）完整原位读写：时间/时区/mtime、GPS（含地图选点）、
 *   相机/镜头/软件/方向、作者/版权/描述/备注、全量标签搜索与逐项改写、一键隐私脱敏；
 * - 支持视频（MP4 / MOV / M4V / 3GP）：10ms 原位改时间、无损重封装写入/修改或清除 GPS；
 * - 动态照片自动防截断保护，HEIC 清晰只读提醒；每次修改与隐私脱敏自动入账「时光机」随时无损回滚！
 * ============================================================================
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidExifEditorTab(
    selectedItem: AndroidMediaItem?,
    tzOffsetMinutes: Int,
    permissionState: AndroidPermissionState,
    undoManager: AndroidUndoManager,
    onPickFromGallery: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSavedAndRefresh: () -> Unit,
    externalRefreshToken: Long = 0L,
) {
    val a = LocalAndroidStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var doc by remember(selectedItem?.id) { mutableStateOf<AndroidEditableExifDocument?>(null) }
    var loading by remember(selectedItem?.id) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusBanner by remember(selectedItem?.id) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var subMode by remember(selectedItem?.id) { mutableStateOf(ExifEditorSubMode.FORM) }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    // 表单可编辑字段状态
    var captureTimeText by remember(selectedItem?.id) { mutableStateOf("") }
    var tzOffsetText by remember(selectedItem?.id) { mutableStateOf(LocalDateTimeParts.formatTzOffset(tzOffsetMinutes)) }
    var syncMtime by remember(selectedItem?.id) { mutableStateOf(true) }

    var latText by remember(selectedItem?.id) { mutableStateOf("") }
    var lngText by remember(selectedItem?.id) { mutableStateOf("") }
    var altText by remember(selectedItem?.id) { mutableStateOf("") }
    var clearGpsFlag by remember(selectedItem?.id) { mutableStateOf(false) }

    var makeText by remember(selectedItem?.id) { mutableStateOf("") }
    var modelText by remember(selectedItem?.id) { mutableStateOf("") }
    var lensMakeText by remember(selectedItem?.id) { mutableStateOf("") }
    var lensModelText by remember(selectedItem?.id) { mutableStateOf("") }
    var softwareText by remember(selectedItem?.id) { mutableStateOf("") }
    var orientationVal by remember(selectedItem?.id) { mutableIntStateOf(1) }

    var artistText by remember(selectedItem?.id) { mutableStateOf("") }
    var copyrightText by remember(selectedItem?.id) { mutableStateOf("") }
    var descText by remember(selectedItem?.id) { mutableStateOf("") }
    var commentText by remember(selectedItem?.id) { mutableStateOf("") }

    // 「全量标签」页的搜索/筛选与单项改动缓存
    var tagSearchQuery by remember(selectedItem?.id) { mutableStateOf("") }
    var tagCategoryFilter by remember(selectedItem?.id) { mutableStateOf(AndroidExifTagCategory.ALL) }
    val extraTagOverrides = remember(selectedItem?.id) { mutableStateMapOf<String, String>() }
    var editingTagDialogItem by remember { mutableStateOf<AndroidExifTagItem?>(null) }

    // 弹窗控制：地图选点 / 一键隐私脱敏确认
    var showMapPicker by remember { mutableStateOf(false) }
    var showPrivacyScrubDialog by remember { mutableStateOf(false) }

    fun hydrateForm(loaded: AndroidEditableExifDocument) {
        captureTimeText = loaded.captureTimeText
        tzOffsetText = loaded.tzOffsetText
        latText = loaded.location?.let { "%.6f".format(Locale.US, it.latitude) }.orEmpty()
        lngText = loaded.location?.let { "%.6f".format(Locale.US, it.longitude) }.orEmpty()
        altText = loaded.location?.altitude?.let { "%.1f".format(Locale.US, it) }.orEmpty()
        clearGpsFlag = false
        makeText = loaded.make
        modelText = loaded.model
        lensMakeText = loaded.lensMake
        lensModelText = loaded.lensModel
        softwareText = loaded.software
        orientationVal = loaded.orientation
        artistText = loaded.artist
        copyrightText = loaded.copyright
        descText = loaded.imageDescription
        commentText = loaded.userComment
        extraTagOverrides.clear()
    }

    LaunchedEffect(selectedItem?.id, reloadTrigger, externalRefreshToken) {
        val item = selectedItem ?: run {
            doc = null
            return@LaunchedEffect
        }
        loading = true
        val loaded = AndroidExifEditorEngine.loadDocument(context, item, tzOffsetMinutes)
        doc = loaded
        hydrateForm(loaded)
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---------- 顶部标题栏（固定 48dp 行高 + 8dp 左缩进，稳居圆角卡片左铅垂线内侧，与时光机/设置像素对齐！） ----------
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(a.tabExif, style = MaterialTheme.typography.headlineMedium)
        }

        if (selectedItem == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(a.exifEmptyTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = a.exifEmptyBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onPickFromGallery) { Text(a.exifPickFromGalleryBtn) }
                }
            }
            Spacer(Modifier.height(72.dp))
            return
        }

        // ---------- 当前文件摘要卡片 ----------
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = selectedItem.toContentUri(),
                    contentDescription = selectedItem.displayName,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.size(66.dp).clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = selectedItem.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val dimPart = if (selectedItem.width > 0 && selectedItem.height > 0) {
                        " · ${selectedItem.width}×${selectedItem.height}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${GalleryOrganizer.formatFileSize(selectedItem.sizeBytes)}$dimPart · ${selectedItem.relativePath.trimEnd('/')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    doc?.let { d ->
                        val extUpper = selectedItem.displayName.substringAfterLast('.', "").uppercase(Locale.ROOT).ifEmpty { "FILE" }
                        val localizedBadge = when {
                            d.isMotionPhoto -> a.exifBadgeMotionReadOnly
                            d.isHeicReadOnly -> a.exifBadgeHeicReadOnly
                            d.canEditFullExif -> a.exifBadgeFullEditable.format(extUpper)
                            d.canEditVideoTimeAndGps -> a.exifBadgeVideoEditable.format(extUpper)
                            else -> a.exifBadgeUnsupported.format(extUpper)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (d.canEditFullExif || d.canEditVideoTimeAndGps) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ) {
                            Text(
                                text = localizedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (d.canEditFullExif || d.canEditVideoTimeAndGps) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        // 操作结果反馈横幅（紧凑高度 + 清晰大号关闭叉号图标）
        statusBanner?.let { (ok, msg) ->
            val tintColor = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (ok) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (ok) "✓ $msg" else "✗ $msg",
                        style = MaterialTheme.typography.bodySmall,
                        color = tintColor,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { statusBanner = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AndroidUiIcons.Close,
                            contentDescription = a.closeNoticeDesc,
                            tint = tintColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (loading || doc == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        val currentDoc = doc!!

        // 安全/只读提示条（按当前语言动态生成，确保热切换语言实时刷新！）
        val localizedWarning: String? = when {
            currentDoc.isMotionPhoto -> a.exifWarnMotionPhoto
            currentDoc.isHeicReadOnly -> a.exifWarnHeic
            !permissionState.hasAllFilesAccess -> a.exifWarnNoAllFiles
            else -> currentDoc.warningBanner
        }
        localizedWarning?.let { warn ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = warn,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (!permissionState.hasAllFilesAccess) {
                        TextButton(onClick = onRequestAllFilesAccess) { Text(a.grantPermission) }
                    }
                }
            }
        }

        // ---------- 双视图切换胶囊：「快捷编辑」 / 「全量标签」 ----------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CleanPillButton(
                text = ExifEditorSubMode.FORM.label(a),
                selected = subMode == ExifEditorSubMode.FORM,
                onClick = { subMode = ExifEditorSubMode.FORM },
                modifier = Modifier.weight(1f),
            )
            CleanPillButton(
                text = "${ExifEditorSubMode.ALL_TAGS.label(a)} (${currentDoc.allTags.size})",
                selected = subMode == ExifEditorSubMode.ALL_TAGS,
                onClick = { subMode = ExifEditorSubMode.ALL_TAGS },
                modifier = Modifier.weight(1f),
            )
        }

        val canEditTime = permissionState.hasAllFilesAccess &&
            (currentDoc.canEditFullExif || currentDoc.canEditVideoTimeAndGps || currentDoc.isMotionPhoto || currentDoc.isHeicReadOnly)
        val canEditGps = permissionState.hasAllFilesAccess &&
            (currentDoc.canEditFullExif || currentDoc.canEditVideoTimeAndGps)

        fun performSave() {
            if (isSaving) return
            val parsedLat = latText.trim().toDoubleOrNull()
            val parsedLng = lngText.trim().toDoubleOrNull()
            val parsedAlt = altText.trim().toDoubleOrNull()

            val targetLoc: GeoLocation? = when {
                clearGpsFlag -> null
                latText.isBlank() && lngText.isBlank() -> null
                parsedLat != null && parsedLng != null -> {
                    val candidate = GeoLocation(parsedLat, parsedLng, parsedAlt)
                    if (!candidate.isValid()) {
                        statusBanner = false to a.exifErrGpsRange
                        return
                    }
                    candidate
                }
                else -> {
                    statusBanner = false to a.exifErrGpsIncomplete
                    return
                }
            }

            scope.launch {
                isSaving = true
                statusBanner = null
                val res = AndroidExifEditorEngine.saveEdits(
                    context = context,
                    doc = currentDoc,
                    req = AndroidExifEditRequest(
                        captureTimeText = captureTimeText.trim(),
                        tzOffsetText = tzOffsetText.trim(),
                        syncFileMtime = syncMtime,
                        newLocation = targetLoc,
                        clearLocation = clearGpsFlag || (latText.isBlank() && lngText.isBlank() && currentDoc.location != null),
                        make = makeText,
                        model = modelText,
                        lensMake = lensMakeText,
                        lensModel = lensModelText,
                        software = softwareText,
                        orientation = orientationVal,
                        artist = artistText,
                        copyright = copyrightText,
                        imageDescription = descText,
                        userComment = commentText,
                        extraTagOverrides = extraTagOverrides.toMap(),
                    ),
                    defaultTzOffsetMinutes = tzOffsetMinutes,
                    undoManager = undoManager,
                )
                isSaving = false
                statusBanner = res.success to res.message
                if (res.success && res.changedCount > 0) {
                    reloadTrigger++
                    onSavedAndRefresh()
                }
            }
        }

        if (subMode == ExifEditorSubMode.FORM) {
            // ==================== 1. 时间与时区 ====================
            ExifSectionCard(title = a.exifSectionTime) {
                OutlinedTextField(
                    value = captureTimeText,
                    onValueChange = { captureTimeText = it },
                    enabled = canEditTime && !isSaving,
                    label = { Text(a.exifCaptureTimeLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CleanPillButton(
                        text = a.exifSetNowBtn,
                        selected = false,
                        onClick = {
                            if (canEditTime) {
                                captureTimeText = LocalDateTimeParts
                                    .fromUtcEpochSeconds(System.currentTimeMillis() / 1_000L, tzOffsetMinutes)
                                    .toDisplayString()
                            }
                        },
                    )
                    if (currentDoc.fileModifiedText.isNotEmpty()) {
                        CleanPillButton(
                            text = a.exifUseMtimeBtn,
                            selected = false,
                            onClick = { if (canEditTime) captureTimeText = currentDoc.fileModifiedText },
                        )
                    }
                    if (currentDoc.canEditFullExif) {
                        CleanPillButton(
                            text = a.exifClearTimeBtn,
                            selected = false,
                            onClick = { if (canEditTime) captureTimeText = "" },
                        )
                    }
                }

                if (currentDoc.kind == MediaKind.IMAGE && currentDoc.canEditFullExif) {
                    OutlinedTextField(
                        value = tzOffsetText,
                        onValueChange = { tzOffsetText = it },
                        enabled = !isSaving,
                        label = { Text(a.exifTzOffsetLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("+08:00", "+09:00", "+00:00", "-05:00", "-08:00").forEach { tz ->
                            CleanPillButton(
                                text = tz,
                                selected = tzOffsetText.trim() == tz,
                                onClick = { tzOffsetText = tz },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(a.exifSyncMtimeLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${a.exifOrigMtimePrefix}${currentDoc.fileModifiedText.ifEmpty { a.unknown }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = syncMtime, onCheckedChange = { syncMtime = it })
                }
            }

            // ==================== 2. 拍摄地点（GPS + 内嵌双源地图选点） ====================
            ExifSectionCard(title = a.exifSectionLocation) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = {
                            latText = it
                            clearGpsFlag = false
                        },
                        enabled = canEditGps && !isSaving,
                        label = { Text(a.exifLatLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = {
                            lngText = it
                            clearGpsFlag = false
                        },
                        enabled = canEditGps && !isSaving,
                        label = { Text(a.exifLngLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (currentDoc.kind == MediaKind.IMAGE) {
                    OutlinedTextField(
                        value = altText,
                        onValueChange = {
                            altText = it
                            clearGpsFlag = false
                        },
                        enabled = canEditGps && !isSaving,
                        label = { Text(a.exifAltLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = canEditGps && !isSaving,
                        onClick = { showMapPicker = true },
                        modifier = Modifier.weight(1f),
                    ) { Text(a.exifMapPickBtn) }

                    val hasAnyGpsInput = latText.isNotBlank() || lngText.isNotBlank() || currentDoc.location != null
                    OutlinedButton(
                        enabled = canEditGps && !isSaving && hasAnyGpsInput,
                        onClick = {
                            latText = ""
                            lngText = ""
                            altText = ""
                            clearGpsFlag = true
                        },
                    ) { Text(a.exifClearGpsBtn) }
                }
                if (clearGpsFlag) {
                    Text(
                        text = a.exifGpsClearPending,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // ==================== 3. 相机与镜头设备（图片专属） ====================
            if (currentDoc.kind == MediaKind.IMAGE) {
                ExifSectionCard(title = a.exifSectionDevice) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = makeText,
                            onValueChange = { makeText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifMakeLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = modelText,
                            onValueChange = { modelText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifModelLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lensMakeText,
                            onValueChange = { lensMakeText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifLensMakeLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = lensModelText,
                            onValueChange = { lensModelText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifLensModelLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = softwareText,
                        onValueChange = { softwareText = it },
                        enabled = currentDoc.canEditFullExif && !isSaving,
                        label = { Text(a.exifSoftwareLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(a.exifOrientationLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AndroidExifEditorEngine.ORIENTATION_OPTIONS.forEach { (code, _) ->
                            CleanPillButton(
                                text = androidOrientationLabel(code, a.language),
                                selected = orientationVal == code,
                                onClick = { if (currentDoc.canEditFullExif && !isSaving) orientationVal = code },
                            )
                        }
                    }
                }

                // ==================== 4. 作者、版权与备注 ====================
                ExifSectionCard(title = a.exifSectionAuthor) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = artistText,
                            onValueChange = { artistText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifArtistLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = copyrightText,
                            onValueChange = { copyrightText = it },
                            enabled = currentDoc.canEditFullExif && !isSaving,
                            label = { Text(a.exifCopyrightLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = descText,
                        onValueChange = { descText = it },
                        enabled = currentDoc.canEditFullExif && !isSaving,
                        label = { Text(a.exifDescLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it },
                        enabled = currentDoc.canEditFullExif && !isSaving,
                        label = { Text(a.exifCommentLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            // ==================== 全量标签搜索、分类检视与逐项编辑 ====================
            ExifSectionCard(title = a.exifAllTagsTitle) {
                OutlinedTextField(
                    value = tagSearchQuery,
                    onValueChange = { tagSearchQuery = it },
                    label = { Text(a.exifAllTagsSearchLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AndroidExifTagCategory.entries.forEach { cat ->
                        CleanPillButton(
                            text = cat.label(a),
                            selected = tagCategoryFilter == cat,
                            onClick = { tagCategoryFilter = cat },
                        )
                    }
                }
                if (extraTagOverrides.isNotEmpty()) {
                    Text(
                        text = a.exifPendingOverridesHint.format(extraTagOverrides.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val filteredTags = remember(currentDoc.allTags, tagSearchQuery, tagCategoryFilter) {
                    val q = tagSearchQuery.trim()
                    currentDoc.allTags.filter { t ->
                        val catOk = tagCategoryFilter == AndroidExifTagCategory.ALL || t.category == tagCategoryFilter
                        val queryOk = q.isEmpty() ||
                            t.labelZh.contains(q, ignoreCase = true) ||
                            t.tagKey.contains(q, ignoreCase = true) ||
                            t.value.contains(q, ignoreCase = true) ||
                            t.displayValue.contains(q, ignoreCase = true)
                        catOk && queryOk
                    }
                }

                if (filteredTags.isEmpty()) {
                    Text(
                        text = a.exifNoTagMatches,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    filteredTags.forEach { tag ->
                        val overrideVal = extraTagOverrides[tag.tagKey]
                        val displayVal = if (overrideVal != null) {
                            AndroidExifEditorEngine.formatExifTagDisplayValue(tag.tagKey, overrideVal)
                        } else {
                            tag.displayValue
                        }
                        val isModified = overrideVal != null && overrideVal != tag.value

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (tag.editable && !isSaving) {
                                        Modifier.clickable { editingTagDialogItem = tag }
                                    } else {
                                        Modifier
                                    }
                                )
                                .background(
                                    if (isModified) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.surface,
                                )
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag.labelZh,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isModified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = displayVal.ifEmpty { a.exifTagWillClear },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isModified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (tag.editable) {
                                Text(
                                    text = if (isModified) a.exifTagEdited else a.exifTagEdit,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // ==================== 底部统一操作条：保存修改 + 重置 + 一键隐私脱敏 ====================
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        enabled = !isSaving,
                        onClick = {
                            hydrateForm(currentDoc)
                            statusBanner = null
                        },
                    ) { Text(a.exifResetBtn) }

                    Button(
                        enabled = canEditTime && !isSaving,
                        onClick = { performSave() },
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(a.exifSavingBtn)
                        } else {
                            Text(a.exifSaveWithUndoBtn)
                        }
                    }
                }

                // 一键隐私脱敏（图片清除 GPS + 设备/序列号/作者备注；视频无损清除 GPS）
                val canScrub = permissionState.hasAllFilesAccess &&
                    (currentDoc.canEditFullExif || currentDoc.canEditVideoTimeAndGps)
                OutlinedButton(
                    enabled = canScrub && !isSaving,
                    onClick = { showPrivacyScrubDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (canScrub) 0.55f else 0.2f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (currentDoc.kind == MediaKind.VIDEO) {
                            a.exifScrubVideoBtn
                        } else {
                            a.exifScrubPhotoBtn
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(72.dp))
    }

    // ---------- 地图选点弹窗 ----------
    if (showMapPicker) {
        val currentLoc = remember(latText, lngText, doc) {
            val la = latText.toDoubleOrNull()
            val ln = lngText.toDoubleOrNull()
            if (la != null && ln != null) GeoLocation(la, ln) else doc?.location
        }
        AndroidMapPickerDialog(
            initialLocation = currentLoc,
            onDismiss = { showMapPicker = false },
            onLocationPicked = { wgs84, provider ->
                latText = "%.6f".format(Locale.US, wgs84.latitude)
                lngText = "%.6f".format(Locale.US, wgs84.longitude)
                clearGpsFlag = false
                showMapPicker = false
                statusBanner = true to a.exifMapPickedMsg.format(provider)
            },
        )
    }

    // ---------- 「全量标签」单项精修弹窗 ----------
    editingTagDialogItem?.let { tag ->
        var editVal by remember(tag.tagKey) { mutableStateOf(extraTagOverrides[tag.tagKey] ?: tag.value) }
        AlertDialog(
            onDismissRequest = { editingTagDialogItem = null },
            title = { Text(a.exifEditTagDialogTitle.format(tag.labelZh)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = a.exifEditTagKeyHint.format(tag.tagKey),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editVal,
                        onValueChange = { editVal = it },
                        label = { Text(a.exifEditTagValueLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editVal.trim()
                        if (trimmed == tag.value) {
                            extraTagOverrides.remove(tag.tagKey)
                        } else {
                            extraTagOverrides[tag.tagKey] = trimmed
                        }
                        editingTagDialogItem = null
                    },
                ) { Text(a.exifStageChangeBtn) }
            },
            dismissButton = {
                TextButton(onClick = { editingTagDialogItem = null }) { Text(a.cancel) }
            },
        )
    }

    // ---------- 一键隐私脱敏二次确认弹窗 ----------
    if (showPrivacyScrubDialog && doc != null) {
        val currentDoc = doc!!
        var alsoClearTime by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPrivacyScrubDialog = false },
            title = { Text(a.exifScrubDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (currentDoc.kind == MediaKind.VIDEO) {
                            a.exifScrubDialogVideoBody
                        } else {
                            a.exifScrubDialogPhotoBody
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (currentDoc.kind == MediaKind.IMAGE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { alsoClearTime = !alsoClearTime },
                        ) {
                            Checkbox(checked = alsoClearTime, onCheckedChange = { alsoClearTime = it })
                            Text(
                                text = a.exifScrubAlsoTimeCheck,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showPrivacyScrubDialog = false
                        scope.launch {
                            isSaving = true
                            val res = AndroidExifEditorEngine.scrubPrivacy(
                                context = context,
                                doc = currentDoc,
                                alsoStripCaptureTime = alsoClearTime,
                                defaultTzOffsetMinutes = tzOffsetMinutes,
                                undoManager = undoManager,
                            )
                            isSaving = false
                            statusBanner = res.success to res.message
                            if (res.success && res.changedCount > 0) {
                                reloadTrigger++
                                onSavedAndRefresh()
                            }
                        }
                    },
                ) { Text(a.exifScrubConfirmBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyScrubDialog = false }) { Text(a.cancel) }
            },
        )
    }
}

@Composable
private fun ExifSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}
