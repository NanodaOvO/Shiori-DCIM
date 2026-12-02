package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.nanodaovo.shioridcim.android.data.AndroidAlbumSummary
import io.github.nanodaovo.shioridcim.android.data.AndroidUserPrefs
import io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache
import io.github.nanodaovo.shioridcim.android.data.FastThumbRequest
import io.github.nanodaovo.shioridcim.android.data.SmartCategory
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import kotlinx.coroutines.delay

/**
 * ============================================================================
 * 反仿 iOS 极简相册首页（零回忆 / 零人物 / 零旅程 / 零创作，主次分明！）
 *
 * 1. 顶部 2 行可左右滑动的高频媒体分类（全部照片 / 相机 / 视频 / 收藏 / 截屏录屏 / GIF / 动态照片 / 最近删除）；
 * 2. 下方直接铺开全部实体相册卡片：
 *    - 常规模式：点按进入，长按无损设置显示别名、置顶或隐藏；
 *    - 排序模式（`isReorderMode = true`）：长按任意相册即可实时拖拽调整顺序并自动持久保存！
 * ============================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsHomeSection(
    categoryCounts: Map<SmartCategory, Int>,
    albums: List<AndroidAlbumSummary>,
    hiddenCount: Int,
    prefs: AndroidUserPrefs,
    onSelectCategory: (SmartCategory) -> Unit,
    onSelectAlbum: (AndroidAlbumSummary) -> Unit,
    onRenameAlbumAlias: (bucketId: Long, newAlias: String) -> Unit,
    onTogglePinAlbum: (bucketId: Long) -> Unit,
    onToggleHideAlbum: (bucketId: Long) -> Unit,
    onToggleShowHidden: (Boolean) -> Unit,
    showTrashCategory: Boolean = true,
    isReorderMode: Boolean = false,
    onReorderAlbums: (List<Long>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val a = LocalAndroidStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gridState = rememberLazyGridState()

    var actionTargetAlbum by remember { mutableStateOf<AndroidAlbumSummary?>(null) }
    var renameTargetAlbum by remember { mutableStateOf<AndroidAlbumSummary?>(null) }

    // 拖拽排序工作副本与实时拖动坐标
    var displayAlbums by remember { mutableStateOf(albums) }
    var draggingBucketId by remember { mutableStateOf<Long?>(null) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var pointerPosInGrid by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(albums, draggingBucketId) {
        if (draggingBucketId == null) {
            displayAlbums = albums
        }
    }

    // 退出排序模式时自动清理任何残留拖拽态
    LaunchedEffect(isReorderMode) {
        if (!isReorderMode) {
            draggingBucketId = null
            dragDelta = Offset.Zero
        }
    }

    // 拖动至列表顶部/底部边缘时自动匀速滚动，方便跨数十个相册长距离调整顺序！
    LaunchedEffect(draggingBucketId) {
        if (draggingBucketId == null) return@LaunchedEffect
        val edgeThresholdPx = with(density) { 74.dp.toPx() }
        val maxStepPx = with(density) { 18.dp.toPx() }
        while (draggingBucketId != null) {
            val viewportH = gridState.layoutInfo.viewportSize.height.toFloat()
            val py = pointerPosInGrid.y
            val deltaScroll = when {
                py < edgeThresholdPx -> -((edgeThresholdPx - py) / edgeThresholdPx).coerceIn(0.2f, 1f) * maxStepPx
                viewportH > 0f && py > viewportH - edgeThresholdPx ->
                    ((py - (viewportH - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0.2f, 1f) * maxStepPx
                else -> 0f
            }
            if (deltaScroll != 0f) {
                gridState.scrollBy(deltaScroll)
            }
            delay(16L)
        }
    }

    val dragReorderModifier = if (isReorderMode) {
        Modifier.pointerInput(isReorderMode) {
            detectDragGesturesAfterLongPress(
                onDragStart = { startOffset ->
                    val topPadPx = gridState.layoutInfo.beforeContentPadding
                    val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                        val k = info.key as? Long ?: return@firstOrNull false
                        val left = info.offset.x.toFloat()
                        val top = (info.offset.y + topPadPx).toFloat()
                        startOffset.x in left..(left + info.size.width) &&
                            startOffset.y in top..(top + info.size.height) &&
                            displayAlbums.any { it.bucketId == k }
                    }
                    val hitId = hit?.key as? Long
                    if (hitId != null) {
                        draggingBucketId = hitId
                        dragDelta = Offset.Zero
                        pointerPosInGrid = startOffset
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDrag = { change, dragAmount ->
                    val activeId = draggingBucketId ?: return@detectDragGesturesAfterLongPress
                    change.consume()
                    dragDelta += dragAmount
                    pointerPosInGrid += dragAmount

                    val topPadPx = gridState.layoutInfo.beforeContentPadding
                    val visible = gridState.layoutInfo.visibleItemsInfo
                    val targetInfo = visible.firstOrNull { info ->
                        val k = info.key as? Long ?: return@firstOrNull false
                        if (k == activeId) return@firstOrNull false
                        val left = info.offset.x.toFloat()
                        val top = (info.offset.y + topPadPx).toFloat()
                        pointerPosInGrid.x in left..(left + info.size.width) &&
                            pointerPosInGrid.y in top..(top + info.size.height)
                    }
                    val targetId = targetInfo?.key as? Long ?: return@detectDragGesturesAfterLongPress
                    val draggedInfo = visible.firstOrNull { it.key == activeId }

                    val fromIdx = displayAlbums.indexOfFirst { it.bucketId == activeId }
                    val toIdx = displayAlbums.indexOfFirst { it.bucketId == targetId }
                    if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                        val updated = displayAlbums.toMutableList()
                        val moved = updated.removeAt(fromIdx)
                        updated.add(toIdx, moved)
                        displayAlbums = updated
                        if (draggedInfo != null) {
                            dragDelta = Offset(
                                x = dragDelta.x + (draggedInfo.offset.x - targetInfo.offset.x),
                                y = dragDelta.y + (draggedInfo.offset.y - targetInfo.offset.y),
                            )
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onDragEnd = {
                    if (draggingBucketId != null) {
                        onReorderAlbums(displayAlbums.map { it.bucketId })
                    }
                    draggingBucketId = null
                    dragDelta = Offset.Zero
                },
                onDragCancel = {
                    if (draggingBucketId != null) {
                        onReorderAlbums(displayAlbums.map { it.bucketId })
                    }
                    draggingBucketId = null
                    dragDelta = Offset.Zero
                },
            )
        }
    } else {
        Modifier
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        state = gridState,
        modifier = modifier
            .fillMaxSize()
            .then(dragReorderModifier),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---------- 1. 常用媒体分类直达（固定 2 行可左右滑动；排序模式下收起以专注拖拽相册） ----------
        if (!isReorderMode) {
            item(key = "smart_categories_section", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 与下方「相册」标题区块保持完全一致的上下两行排版，整齐划一！
                    Column {
                        Text(
                            text = a.commonCategoriesTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = a.swipeHorizontalHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // 按列填充两行：第1行(全部照片/相机/视频/收藏)，第2行(截屏录屏/GIF/动态照片/最近删除)
                    val orderedCats = remember(showTrashCategory) {
                        buildList {
                            add(SmartCategory.ALL)
                            add(SmartCategory.SCREENSHOTS)
                            add(SmartCategory.CAMERA)
                            add(SmartCategory.GIF)
                            add(SmartCategory.VIDEO)
                            add(SmartCategory.MOTION_PHOTO)
                            add(SmartCategory.FAVORITES)
                            if (showTrashCategory) add(SmartCategory.TRASH)
                        }
                    }
                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height(126.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(orderedCats, key = { it.name }) { cat ->
                            val cnt = categoryCounts[cat] ?: 0
                            val countColor = when (cat) {
                                SmartCategory.ALL -> MaterialTheme.colorScheme.primary
                                SmartCategory.FAVORITES -> MaterialTheme.colorScheme.error
                                SmartCategory.TRASH -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                modifier = Modifier
                                    .width(114.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectCategory(cat) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = cat.label(a),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = cnt.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = countColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---------- 2. 全部相册标题行 ----------
        item(key = "albums_header_section", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = if (isReorderMode) 2.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isReorderMode) a.reorderAlbumsTitle.format(displayAlbums.size) else a.albumsSectionTitle.format(displayAlbums.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isReorderMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (isReorderMode) a.reorderAlbumsHint else a.albumsLongPressHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!isReorderMode && hiddenCount > 0) {
                    CleanPillButton(
                        text = if (prefs.showHiddenAlbums) a.collapseHiddenBtn.format(hiddenCount) else a.hiddenCountBtn.format(hiddenCount),
                        selected = prefs.showHiddenAlbums,
                        onClick = { onToggleShowHidden(!prefs.showHiddenAlbums) },
                    )
                }
            }
        }

        // ---------- 3. 相册方格卡片列表 ----------
        items(displayAlbums, key = { it.bucketId }) { album ->
            val isDraggingThis = draggingBucketId == album.bucketId
            val itemModifier = if (isDraggingThis) {
                Modifier
                    .zIndex(10f)
                    .graphicsLayer {
                        translationX = dragDelta.x
                        translationY = dragDelta.y
                        scaleX = 1.06f
                        scaleY = 1.06f
                        shadowElevation = 18f
                    }
            } else {
                Modifier.animateItem()
            }

            AlbumCard(
                album = album,
                showRealFolderPath = prefs.showRealFolderPath,
                isReorderMode = isReorderMode,
                isDragging = isDraggingThis,
                onClick = { if (!isReorderMode) onSelectAlbum(album) },
                onLongClick = { if (!isReorderMode) actionTargetAlbum = album },
                modifier = itemModifier,
            )
        }
    }

    // ---------- 长按相册操作抽屉（改显示别名 / 置顶 / 隐藏） ----------
    actionTargetAlbum?.let { target ->
        ModalBottomSheet(onDismissRequest = { actionTargetAlbum = null }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = target.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${a.albumRealDirPrefix}${target.relativePath}  ·  ${target.itemCount} ${a.itemsUnit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                AlbumSheetActionRow(
                    icon = AndroidUiIcons.Edit,
                    title = a.albumRenameAliasAction,
                    onClick = {
                        actionTargetAlbum = null
                        renameTargetAlbum = target
                    },
                )
                if (target.hasCustomAlias) {
                    AlbumSheetActionRow(
                        icon = AndroidUiIcons.Folder,
                        title = a.albumRestoreRealNameAction.format(target.realName),
                        onClick = {
                            onRenameAlbumAlias(target.bucketId, "")
                            actionTargetAlbum = null
                        },
                    )
                }
                AlbumSheetActionRow(
                    icon = AndroidUiIcons.PushPin,
                    title = if (target.isPinned) a.albumUnpinAction else a.albumPinAction,
                    onClick = {
                        onTogglePinAlbum(target.bucketId)
                        actionTargetAlbum = null
                    },
                )
                AlbumSheetActionRow(
                    icon = AndroidUiIcons.VisibilityOff,
                    title = if (target.isHidden) a.albumUnhideAction else a.albumHideAction,
                    onClick = {
                        onToggleHideAlbum(target.bucketId)
                        actionTargetAlbum = null
                    },
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // ---------- 无损相册重命名弹窗 ----------
    renameTargetAlbum?.let { target ->
        var aliasText by remember(target.bucketId) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renameTargetAlbum = null },
            title = { Text(a.renameAliasDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = a.renameAliasDialogBody.format(target.relativePath),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = aliasText,
                        onValueChange = { aliasText = it },
                        label = { Text(a.renameAliasFieldLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameAlbumAlias(target.bucketId, aliasText)
                        renameTargetAlbum = null
                    },
                ) { Text(a.ok) }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetAlbum = null }) { Text(a.cancel) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    album: AndroidAlbumSummary,
    showRealFolderPath: Boolean,
    isReorderMode: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a = LocalAndroidStrings.current
    val context = LocalContext.current
    val coverRequest = remember(album.coverUriString, album.coverMediaId, album.coverDateModifiedSec) {
        album.coverUriString?.let { uriStr ->
            val fastReq = FastThumbRequest(
                mediaId = album.coverMediaId,
                contentUriString = uriStr,
                filePath = album.coverFilePath,
                dateModifiedSec = album.coverDateModifiedSec,
                isVideo = album.coverIsVideo,
                targetPx = FastThumbDiskCache.COVER_SIZE_PX,
                isAlbumCover = true,
            )
            ImageRequest.Builder(context)
                .data(fastReq)
                .memoryCacheKey(fastReq.memoryCacheKey())
                .allowRgb565(false)
                .crossfade(false)
                .build()
        }
    }

    val clickModifier = if (isReorderMode) {
        Modifier
    } else {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(clickModifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(
                    when {
                        isDragging -> Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                        isReorderMode -> Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        else -> Modifier
                    }
                ),
        ) {
            if (coverRequest != null) {
                AsyncImage(
                    model = coverRequest,
                    contentDescription = album.displayName,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (album.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(text = a.badgePinned, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (album.isHidden && !isReorderMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(text = a.badgeHidden, color = Color.White, fontSize = 9.5.sp)
                }
            }
            if (isReorderMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isDragging) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AndroidUiIcons.OpenWith,
                        contentDescription = a.dragToReorderDesc,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = album.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = album.itemCount.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showRealFolderPath && (album.hasCustomAlias || album.relativePath != album.realName)) {
                Text(
                    text = album.relativePath,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AlbumSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
    }
}
