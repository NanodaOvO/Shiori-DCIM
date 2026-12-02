package io.github.nanodaovo.shioridcim.android.ui

import android.view.LayoutInflater
import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.nanodaovo.shioridcim.R
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidQuickExifSummary
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository
import io.github.nanodaovo.shioridcim.ui.icons.AppIcons
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * ============================================================================
 * 极简全屏看图器 & 内置 Media3 ExoPlayer 视频播放器（M3.2.2 体感精修版）
 *
 * 1. 照片缩放：双击围绕落点放大、双指捏合围绕中心放大、放大后四向自由拖动看任意角落，
 *    滑至图片真实左/右边界后再继续滑动丝滑切换上/下一张；
 * 2. 内置视频播放：Media3 ExoPlayer (TextureView) 零穿帮硬解播放、进度条拖动、双击暂停与切页自动释放；
 * 3. 右下角「更多」弹窗紧贴图标上方弹出，零多余留空；
 * 4. 元数据详情抽屉按内容自适应包裹（正常仅半屏以内零多余空白，超长路径最高自动展开至 3/4 屏高），
 *    点击「在 EXIF 编辑页打开此文件」返回图库后仍保持该图全屏打开状态！
 * ============================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenMediaViewer(
    items: List<AndroidMediaItem>,
    initialIndex: Int,
    tzOffsetMinutes: Int,
    selectedIdsOrdered: Collection<Long>,
    showSelectionControl: Boolean,
    onToggleSelect: (Long) -> Unit,
    onOpenInExifTab: ((AndroidMediaItem) -> Unit)?,
    onDismiss: () -> Unit,
    onPageChanged: (Int) -> Unit = {},
    isPickerMode: Boolean = false,
    autoPlayVideos: Boolean = !isPickerMode,
    isFavorite: (AndroidMediaItem) -> Boolean = { it.isFavorite },
    onShare: (AndroidMediaItem) -> Unit = {},
    onAddToAlbum: (AndroidMediaItem) -> Unit = {},
    onToggleFavorite: (AndroidMediaItem, Boolean) -> Unit = { _, _ -> },
    onRepairTimestamp: (AndroidMediaItem) -> Unit = {},
    onDelete: (AndroidMediaItem) -> Unit = {},
    onRestoreFromTrash: ((AndroidMediaItem) -> Unit)? = null,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val safeStart = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { items.size })
    var showChrome by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val a = LocalAndroidStrings.current
    val safePage = pagerState.currentPage.coerceIn(0, items.lastIndex)
    val currentItem = items[safePage]
    val currentIsFav = isFavorite(currentItem)
    val context = LocalContext.current
    val density = LocalDensity.current

    // 同步当前页码给外层，保证跳转到 EXIF 编辑页再切回「图库」后原样停留在当前这张图！
    LaunchedEffect(safePage) {
        onPageChanged(safePage)
    }

    // 切页时自动收起更多菜单
    LaunchedEffect(currentItem.id) {
        showMoreMenu = false
    }

    // 仅在打开详情抽屉时按需读取 EXIF / MP4 元数据
    var exifSummary by remember(currentItem.id, showInfoSheet) { mutableStateOf<AndroidQuickExifSummary?>(null) }
    var loadingExif by remember(currentItem.id, showInfoSheet) { mutableStateOf(false) }

    LaunchedEffect(currentItem.id, showInfoSheet) {
        if (showInfoSheet) {
            loadingExif = true
            exifSummary = MediaStoreGalleryRepository.inspectQuickExif(context, currentItem, tzOffsetMinutes)
            loadingExif = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { idx -> items[idx].id },
        ) { page ->
            val item = items[page]
            val isCurrent = (pagerState.currentPage == page)
            if (item.isVideo) {
                InlineVideoPlayerPage(
                    item = item,
                    isCurrentPage = isCurrent,
                    showChrome = showChrome,
                    autoPlay = autoPlayVideos,
                    isPickerMode = isPickerMode,
                    onTapChrome = { showChrome = !showChrome },
                )
            } else {
                ZoomablePhotoPage(
                    item = item,
                    isCurrentPage = isCurrent,
                    onTapChrome = { showChrome = !showChrome },
                )
            }
        }

        // ---------- 顶部沉浸浮层栏 ----------
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(AndroidUiIcons.ArrowBack, contentDescription = a.backDesc, tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentItem.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val durationPart = if (currentItem.isVideo && currentItem.durationMs > 0L) {
                        " · ${GalleryOrganizer.formatVideoDuration(currentItem.durationMs)}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${GalleryOrganizer.formatFloatingDate(currentItem.effectiveTimestampMs, tzOffsetMinutes, a.language)} · ${GalleryOrganizer.formatFileSize(currentItem.sizeBytes)}$durationPart",
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showSelectionControl) {
                    val order = selectedIdsOrdered.indexOf(currentItem.id).takeIf { it >= 0 }?.plus(1)
                    Surface(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onToggleSelect(currentItem.id) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (order != null) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                    ) {
                        Text(
                            text = if (order != null) a.viewerSelectedOrder.format(order) else a.viewerSelectBtn,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                IconButton(onClick = { showInfoSheet = true }) {
                    Icon(AndroidUiIcons.Info, contentDescription = a.metadataDetailsTitle, tint = Color.White)
                }
            }
        }

        // ---------- 底部极简栏（左：页码；右：无字「更多」按钮，紧贴上方弹出二级菜单） ----------
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .navigationBarsPadding()
                    .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${safePage + 1} / ${items.size}",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.labelMedium,
                )

                if (!isPickerMode) {
                    Box {
                        IconButton(onClick = { showMoreMenu = !showMoreMenu }) {
                            Icon(
                                imageVector = AndroidUiIcons.Menu,
                                contentDescription = a.moreActionsDesc,
                                tint = Color.White,
                            )
                        }

                        // 贴近右下角「更多」图标正上方弹出，同时留出 60dp 合理拇指安全余量，避免误触底部「删除」！
                        if (showMoreMenu) {
                            val popupOffset = remember(density) {
                                with(density) { IntOffset(x = (-4).dp.roundToPx(), y = (-60).dp.roundToPx()) }
                            }
                            Popup(
                                alignment = Alignment.BottomEnd,
                                offset = popupOffset,
                                onDismissRequest = { showMoreMenu = false },
                                properties = PopupProperties(focusable = true),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xF51E222B),
                                    shadowElevation = 10.dp,
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(IntrinsicSize.Max)
                                            .widthIn(min = 172.dp)
                                            .padding(vertical = 6.dp),
                                    ) {
                                        if (currentItem.isTrashed) {
                                            if (onRestoreFromTrash != null) {
                                                ViewerMoreMenuRow(
                                                    icon = AndroidUiIcons.RestoreFromTrash,
                                                    label = a.actionRestoreToAlbum,
                                                    tint = Color.White,
                                                    onClick = {
                                                        showMoreMenu = false
                                                        onRestoreFromTrash(currentItem)
                                                    },
                                                )
                                            }
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Delete,
                                                label = a.actionPermanentDelete,
                                                tint = Color(0xFFFF6B6B),
                                                onClick = {
                                                    showMoreMenu = false
                                                    onDelete(currentItem)
                                                },
                                            )
                                        } else {
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Share,
                                                label = a.actionShare,
                                                tint = Color.White,
                                                onClick = {
                                                    showMoreMenu = false
                                                    onShare(currentItem)
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.AddCircle,
                                                label = a.actionAddTo,
                                                tint = Color.White,
                                                onClick = {
                                                    showMoreMenu = false
                                                    onAddToAlbum(currentItem)
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = if (currentIsFav) AndroidUiIcons.FavoriteFilled else AndroidUiIcons.FavoriteOutline,
                                                label = if (currentIsFav) a.actionUnfavorite else a.actionFavorite,
                                                tint = if (currentIsFav) Color(0xFFFF5A6E) else Color.White,
                                                onClick = {
                                                    showMoreMenu = false
                                                    onToggleFavorite(currentItem, !currentIsFav)
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AppIcons.EditSquare,
                                                label = a.actionRepairTimestamp,
                                                tint = Color.White,
                                                onClick = {
                                                    showMoreMenu = false
                                                    onRepairTimestamp(currentItem)
                                                },
                                            )
                                            if (onOpenInExifTab != null) {
                                                ViewerMoreMenuRow(
                                                    icon = AppIcons.InstantMix,
                                                    label = a.actionExifEdit,
                                                    tint = Color.White,
                                                    onClick = {
                                                        showMoreMenu = false
                                                        onOpenInExifTab(currentItem)
                                                    },
                                                )
                                            }
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                color = Color.White.copy(alpha = 0.12f),
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Delete,
                                                label = a.actionDelete,
                                                tint = Color(0xFFFF6B6B),
                                                onClick = {
                                                    showMoreMenu = false
                                                    onDelete(currentItem)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- 元数据详情抽屉（按实际内容紧凑包裹零多余空白，长路径最高可自动展开至 3/4 屏高！） ----------
    if (showInfoSheet) {
        val infoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            sheetState = infoSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = a.metadataDetailsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 10.dp),
                )

                // weight(1f, fill = false)：内容少时严密紧贴按钮无多余空白；超长路径超过 3/4 屏高时才内部滚动！
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (loadingExif) {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val info = exifSummary
                        if (info != null) {
                            if (info.isMotionPhotoWarning) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                ) {
                                    Text(
                                        text = a.viewerMotionPhotoWarning,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                            if (info.isHeicReadOnly) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = a.viewerHeicReadOnlyHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }

                            HorizontalDivider()
                            info.rawDetails.forEach { (k, v) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = k,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(108.dp),
                                    )
                                    Text(
                                        text = v,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                // 点击跳转「EXIF 编辑」页时保留当前看图器状态，切回「图库」仍停留在当前打开的这张图！
                if (onOpenInExifTab != null && !currentItem.isTrashed) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 14.dp),
                        onClick = {
                            showInfoSheet = false
                            onOpenInExifTab(currentItem)
                        },
                    ) { Text(a.openInExifPageBtn) }
                } else {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
internal fun ViewerMoreMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = tint,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * ============================================================================
 * 内置 Media3 ExoPlayer 纯净视频播放页（TextureView 防 Pager 穿帮 + 退后台自动暂停 + 切页即时释放）
 * ============================================================================
 */
@AndroidOptIn(UnstableApi::class)
@Composable
private fun InlineVideoPlayerPage(
    item: AndroidMediaItem,
    isCurrentPage: Boolean,
    showChrome: Boolean,
    autoPlay: Boolean,
    isPickerMode: Boolean,
    onTapChrome: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val posterRequest = remember(item.contentUriString) {
        ImageRequest.Builder(context)
            .data(item.toContentUri())
            .crossfade(false)
            .build()
    }

    // 非当前页绝不分配硬件解码器，仅展示极轻首帧图，划大规模图库零解码器泄露！
    if (!isCurrentPage) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = posterRequest,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.58f),
                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.8f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AndroidUiIcons.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
        return
    }

    val exoPlayer = remember(item.id, autoPlay) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(item.toContentUri()))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = autoPlay
            prepare()
        }
    }

    var isPlaying by remember(item.id, autoPlay) { mutableStateOf(autoPlay) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember(item.id) { mutableStateOf(false) }
    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var isSeeking by remember(item.id) { mutableStateOf(false) }
    var seekPreviewMs by remember(item.id) { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = exoPlayer.duration
                if (d != C.TIME_UNSET && d > 0L) durationMs = d
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        exoPlayer.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(playerListener)
            exoPlayer.release()
        }
    }

    // 仅在播放或展开控制条时以 200ms 轻轮询更新进度条
    LaunchedEffect(exoPlayer, isPlaying, showChrome) {
        while (true) {
            if (!isSeeking) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d != C.TIME_UNSET && d > 0L) durationMs = d
            }
            delay(if (isPlaying) 200L else 500L)
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTapChrome() },
                    onDoubleTap = { togglePlayPause() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!hasRenderedFirstFrame) {
            AsyncImage(
                model = posterRequest,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
        )

        if (!isPlaying) {
            Surface(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .clickable { exoPlayer.play() },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(1.4.dp, Color.White.copy(alpha = 0.85f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AndroidUiIcons.PlayArrow,
                        contentDescription = "播放",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = if (isPickerMode) 14.dp else 62.dp),
        ) {
            val safeDuration = durationMs.coerceAtLeast(1L)
            val displayPos = (if (isSeeking) seekPreviewMs else positionMs).coerceIn(0L, safeDuration)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xBD14171F),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        modifier = Modifier.size(36.dp),
                        onClick = { togglePlayPause() },
                    ) {
                        Icon(
                            imageVector = if (isPlaying) AndroidUiIcons.Pause else AndroidUiIcons.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Text(
                        text = GalleryOrganizer.formatVideoDuration(displayPos).ifEmpty { "0:00" },
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.labelSmall,
                    )

                    Slider(
                        value = (displayPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isSeeking = true
                            seekPreviewMs = (frac * safeDuration).toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(seekPreviewMs)
                            positionMs = seekPreviewMs
                            isSeeking = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        ),
                    )

                    Text(
                        text = GalleryOrganizer.formatVideoDuration(safeDuration).ifEmpty { "0:00" },
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                    )

                    IconButton(
                        modifier = Modifier.size(36.dp),
                        onClick = {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        },
                    ) {
                        Icon(
                            imageVector = if (isMuted) AndroidUiIcons.VolumeOff else AndroidUiIcons.VolumeUp,
                            contentDescription = if (isMuted) "取消静音" else "静音",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * ============================================================================
 * 专业相册级缩放看图页：
 * - 双击围绕落点放大/还原，双指捏合围绕双指中心缩放；
 * - 放大后单指自由拖动浏览图片四个角落（按实际解码后的真实宽高计算边界，不拖进黑边）；
 * - 拖动到图片真实左/右边界后继续滑动，立即无缝移交 HorizontalPager 切换上/下一张！
 * ============================================================================
 */
@Composable
private fun ZoomablePhotoPage(
    item: AndroidMediaItem,
    isCurrentPage: Boolean,
    onTapChrome: () -> Unit,
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var boxSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
    var loadedImageSize by remember(item.id) { mutableStateOf(IntSize.Zero) }

    // 切离当前页时自动复位缩放状态
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun computeMaxOffset(targetScale: Float): Offset {
        if (boxSize.width <= 0 || boxSize.height <= 0 || targetScale <= 1f) return Offset.Zero
        val bw = boxSize.width.toFloat()
        val bh = boxSize.height.toFloat()
        val imgW = if (loadedImageSize.width > 0) loadedImageSize.width.toFloat() else bw
        val imgH = if (loadedImageSize.height > 0) loadedImageSize.height.toFloat() else bh
        val imgAspect = imgW / imgH
        val boxAspect = bw / bh
        val fittedW: Float
        val fittedH: Float
        if (imgAspect > boxAspect) {
            fittedW = bw
            fittedH = bw / imgAspect
        } else {
            fittedH = bh
            fittedW = bh * imgAspect
        }
        val maxX = ((fittedW * targetScale - bw) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * targetScale - bh) / 2f).coerceAtLeast(0f)
        return Offset(maxX, maxY)
    }

    val request = remember(item.contentUriString) {
        ImageRequest.Builder(context)
            .data(item.toContentUri())
            .crossfade(false)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            // 外层：单击显隐栏 + 双击围绕落点放大/还原
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTapChrome() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val targetScale = 2.6f
                            val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                            val desired = (center - tapOffset) * (targetScale - 1f)
                            val maxOff = computeMaxOffset(targetScale)
                            scale = targetScale
                            offset = Offset(
                                x = desired.x.coerceIn(-maxOff.x, maxOff.x),
                                y = desired.y.coerceIn(-maxOff.y, maxOff.y),
                            )
                        }
                    },
                )
            }
            // 内层（Main 通道先于父级 HorizontalPager 执行）：双指捏合 + 放大后自由拖动 + 到达左右边界无缝切页！
            .pointerInput(item.id) {
                val panStartSlop = viewConfiguration.touchSlop * 0.45f
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var multiTouchActive = false
                    var handedOffToPager = false
                    var panActive = false
                    var accumPan = Offset.Zero

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break

                        if (pressedChanges.size >= 2) {
                            multiTouchActive = true
                            handedOffToPager = false
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val oldScale = scale
                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                            if (newScale <= 1.02f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                                val ratio = newScale / oldScale
                                val shifted = (offset - (centroid - center)) * ratio + (centroid - center) + panChange
                                val maxOff = computeMaxOffset(newScale)
                                scale = newScale
                                offset = Offset(
                                    x = shifted.x.coerceIn(-maxOff.x, maxOff.x),
                                    y = shifted.y.coerceIn(-maxOff.y, maxOff.y),
                                )
                            }
                            event.changes.forEach { it.consume() }
                        } else if (scale > 1.02f && !multiTouchActive && !handedOffToPager) {
                            val change = pressedChanges.first()
                            val delta = change.position - change.previousPosition
                            if (delta != Offset.Zero) {
                                accumPan += delta
                                if (!panActive && accumPan.getDistance() < panStartSlop) {
                                    // 小于半个滑动阈值时不消费事件，保证双击缩小 100% 灵敏不误杀！
                                    continue
                                }
                                panActive = true
                                val maxOff = computeMaxOffset(scale)
                                val atLeftEdge = offset.x >= maxOff.x - 1.5f
                                val atRightEdge = offset.x <= -maxOff.x + 1.5f
                                val isHorizontal = abs(delta.x) > abs(delta.y)
                                val pushingPastEdge =
                                    (atLeftEdge && delta.x > 0f && isHorizontal) ||
                                        (atRightEdge && delta.x < 0f && isHorizontal)

                                if (pushingPastEdge) {
                                    // 已抵达图片真实左/右边界且继续横滑 -> 不消费事件，丝滑交给 HorizontalPager 切换上/下一张！
                                    handedOffToPager = true
                                } else {
                                    offset = Offset(
                                        x = (offset.x + delta.x).coerceIn(-maxOff.x, maxOff.x),
                                        y = (offset.y + delta.y).coerceIn(-maxOff.y, maxOff.y),
                                    )
                                    change.consume()
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            onSuccess = { result ->
                val d = result.result.drawable
                if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                    loadedImageSize = IntSize(d.intrinsicWidth, d.intrinsicHeight)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
