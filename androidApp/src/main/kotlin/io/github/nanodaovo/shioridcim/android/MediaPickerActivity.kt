package io.github.nanodaovo.shioridcim.android

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.android.data.AndroidAlbumSummary
import io.github.nanodaovo.shioridcim.android.data.AndroidGalleryViewModel
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionHelper
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.SmartCategory
import io.github.nanodaovo.shioridcim.android.ui.AlbumsHomeSection
import io.github.nanodaovo.shioridcim.android.ui.AndroidUiIcons
import io.github.nanodaovo.shioridcim.android.ui.FullScreenMediaViewer
import io.github.nanodaovo.shioridcim.android.ui.LocalAndroidStrings
import io.github.nanodaovo.shioridcim.android.ui.ZoomableMediaGrid
import io.github.nanodaovo.shioridcim.android.ui.androidStringsFor
import io.github.nanodaovo.shioridcim.android.ui.label
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.theme.ShioriDcimTheme
import io.github.nanodaovo.shioridcim.ui.theme.isEffectiveDarkTheme

private sealed interface PickerDrill {
    data object AllPhotos : PickerDrill
    data object AlbumsHome : PickerDrill
    data class Category(val category: SmartCategory) : PickerDrill
    data class Album(val album: AndroidAlbumSummary) : PickerDrill
}

/**
 * ============================================================================
 * Android 系统外部超级选图器 Activity（专治 Telegram 等软件选原图痛点！）
 *
 * 触发方式：
 *   在 Telegram 点击发文件/原图 → 「使用其它应用打开...」→ 选择「Shiori DCIM」
 *
 * 超级能力：
 * 1. 支持 3 / 4 / 5 / 6 / 8 列双指捏合缩放 + 顶栏一键切列（记住你的偏好密度！）；
 * 2. 全部照片 & 单个相册 全模式统一配备右侧年份刻度快速滑块 + 居中浮动日期气泡；
 * 3. 直接使用你在 Shiori DCIM 中设好的相册自定义别名与置顶顺序，零冗余干扰；
 * 4. 返回原始 `content://media/...` URI（支持多选 `ClipData` 按选中序号原图直发！）。
 * ============================================================================
 */
class MediaPickerActivity : ComponentActivity() {

    private val galleryViewModel: AndroidGalleryViewModel by viewModels()

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        galleryViewModel.refreshPermissionsAndLoad(forceReload = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val requestedMime = intent?.type
        val allowMultiple = intent?.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) == true

        setContent {
            val prefs by galleryViewModel.prefs.collectAsState()
            val isDark = isEffectiveDarkTheme(prefs.themeMode)

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
            }

            val sharedStrings = remember(prefs.language) { stringsFor(prefs.language) }
            val androidStrings = remember(prefs.language) { androidStringsFor(prefs.language) }

            ShioriDcimTheme(
                themeMode = prefs.themeMode,
                seedColorHex = prefs.seedColorHex,
            ) {
                CompositionLocalProvider(
                    LocalStrings provides sharedStrings,
                    LocalAndroidStrings provides androidStrings,
                ) {
                    MediaPickerScreen(
                        viewModel = galleryViewModel,
                        requestedMime = requestedMime,
                        allowMultiple = allowMultiple,
                        onRequestAllFilesAccess = {
                            runCatching { startActivity(AndroidPermissionHelper.createAllFilesSettingsIntent(this)) }
                        },
                        onRequestReadOnlyAccess = {
                            runtimePermLauncher.launch(AndroidPermissionHelper.runtimeReadAndAuxPermissions())
                        },
                        onCancel = {
                            setResult(Activity.RESULT_CANCELED)
                            finish()
                        },
                        onConfirmSelection = { chosenItems ->
                            deliverPickerResult(chosenItems)
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        galleryViewModel.onHostResumed()
    }

    override fun onPause() {
        super.onPause()
        galleryViewModel.onHostPaused()
    }

    /** 将选中的原图/原视频 URI 通过标准 Android ClipData 原封不动返回给调用方（如 Telegram） */
    private fun deliverPickerResult(chosenItems: List<AndroidMediaItem>) {
        if (chosenItems.isEmpty()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        val resultIntent = Intent().apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (chosenItems.size == 1) {
                val uri = chosenItems.first().toContentUri()
                data = uri
                clipData = ClipData.newRawUri("selected_media", uri)
            } else {
                val firstUri = chosenItems.first().toContentUri()
                val clip = ClipData.newRawUri("selected_media", firstUri)
                for (i in 1 until chosenItems.size) {
                    clip.addItem(ClipData.Item(chosenItems[i].toContentUri()))
                }
                clipData = clip
            }
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaPickerScreen(
    viewModel: AndroidGalleryViewModel,
    requestedMime: String?,
    allowMultiple: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onRequestReadOnlyAccess: () -> Unit,
    onCancel: () -> Unit,
    onConfirmSelection: (List<AndroidMediaItem>) -> Unit,
) {
    val a = LocalAndroidStrings.current
    val prefs by viewModel.prefs.collectAsState()
    val permState by viewModel.permissionState.collectAsState()
    val allMediaRaw by viewModel.allMedia.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isPullRefreshing by viewModel.isPullRefreshing.collectAsState()

    val mediaPool = remember(allMediaRaw, requestedMime) {
        GalleryOrganizer.filterByMimeRequest(allMediaRaw, requestedMime)
    }
    val itemById = remember(mediaPool) { mediaPool.associateBy { it.id } }

    // 选图默认直接进入「全部照片」（一秒就能开滑找图！），顶栏一键切「相册」
    var drill by remember { mutableStateOf<PickerDrill>(PickerDrill.AllPhotos) }
    var selectedIdsOrdered by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var previewIndex by remember { mutableStateOf<Int?>(null) }

    val categoryCounts = remember(mediaPool, prefs.localFavoriteIds) {
        GalleryOrganizer.countSmartCategories(mediaPool, localFavoriteIds = prefs.localFavoriteIds)
    }
    val allAlbums = remember(mediaPool, prefs) { GalleryOrganizer.buildAlbums(mediaPool, prefs, includeHidden = true) }
    val hiddenCount = remember(allAlbums) { allAlbums.count { it.isHidden } }
    val visibleAlbums = remember(allAlbums, prefs.showHiddenAlbums) {
        if (prefs.showHiddenAlbums) allAlbums else allAlbums.filter { !it.isHidden }
    }

    val currentItems: List<AndroidMediaItem> = remember(drill, mediaPool, prefs.localFavoriteIds, prefs.gallerySortMode) {
        val raw = when (val d = drill) {
            PickerDrill.AllPhotos -> mediaPool
            PickerDrill.AlbumsHome -> emptyList()
            is PickerDrill.Category -> GalleryOrganizer.filterBySmartCategory(
                items = mediaPool,
                category = d.category,
                localFavoriteIds = prefs.localFavoriteIds,
            )
            is PickerDrill.Album -> mediaPool.filter { it.bucketId == d.album.bucketId }
        }
        GalleryOrganizer.sortMedia(raw, prefs.gallerySortMode)
    }

    val subTitle: String = remember(drill, visibleAlbums, a) {
        when (val d = drill) {
            PickerDrill.AllPhotos -> a.allPhotosTab
            PickerDrill.AlbumsHome -> a.albumsTab
            is PickerDrill.Category -> d.category.label(a)
            is PickerDrill.Album -> visibleAlbums.firstOrNull { it.bucketId == d.album.bucketId }?.displayName ?: d.album.displayName
        }
    }

    fun toggleSelect(id: Long) {
        if (!allowMultiple) {
            itemById[id]?.let { onConfirmSelection(listOf(it)) }
            return
        }
        val next = LinkedHashSet(selectedIdsOrdered)
        if (!next.remove(id)) next.add(id)
        selectedIdsOrdered = next
    }

    BackHandler(enabled = previewIndex != null || drill is PickerDrill.Album || drill is PickerDrill.Category) {
        when {
            previewIndex != null -> previewIndex = null
            drill is PickerDrill.Album || drill is PickerDrill.Category -> drill = PickerDrill.AlbumsHome
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                // ---------- 顶栏：关闭/返回 + 全部照片/相册切换 + 一键切列 ----------
                Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val inSub = drill is PickerDrill.Album || drill is PickerDrill.Category
                            IconButton(
                                onClick = {
                                    if (inSub) drill = PickerDrill.AlbumsHome else onCancel()
                                },
                            ) {
                                Icon(
                                    imageVector = if (inSub) AndroidUiIcons.ArrowBack else AndroidUiIcons.Close,
                                    contentDescription = if (inSub) a.backDesc else a.closeDesc,
                                )
                            }

                            if (inSub) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = subTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${currentItems.size} ${a.itemsUnit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CleanPillButton(
                                        text = a.pickerAllTab.format(mediaPool.size),
                                        selected = drill == PickerDrill.AllPhotos,
                                        onClick = { drill = PickerDrill.AllPhotos },
                                    )
                                    CleanPillButton(
                                        text = a.albumsTab,
                                        selected = drill == PickerDrill.AlbumsHome,
                                        onClick = { drill = PickerDrill.AlbumsHome },
                                    )
                                }
                            }

                            IconButton(
                                enabled = !isLoading,
                                onClick = { viewModel.reloadMedia() },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(AndroidUiIcons.Refresh, contentDescription = a.refreshDesc, modifier = Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // ---------- 内容区 ----------
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!permState.hasReadMediaAccess) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(a.pickerNeedReadPermission, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onRequestReadOnlyAccess) { Text(a.pickerGrantReadBtn) }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onRequestAllFilesAccess) { Text(a.pickerGrantAllFilesBtn) }
                        }
                    } else if (isLoading && mediaPool.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        PullToRefreshBox(
                            isRefreshing = isPullRefreshing,
                            onRefresh = { viewModel.pullToRefresh() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (drill == PickerDrill.AlbumsHome) {
                                AlbumsHomeSection(
                                    categoryCounts = categoryCounts,
                                    albums = visibleAlbums,
                                    hiddenCount = hiddenCount,
                                    prefs = prefs,
                                    onSelectCategory = { cat ->
                                        drill = if (cat == SmartCategory.ALL) PickerDrill.AllPhotos else PickerDrill.Category(cat)
                                    },
                                    onSelectAlbum = { album -> drill = PickerDrill.Album(album) },
                                    onRenameAlbumAlias = { id, alias -> viewModel.setAlbumAlias(id, alias) },
                                    onTogglePinAlbum = { id -> viewModel.togglePinAlbum(id) },
                                    onToggleHideAlbum = { id -> viewModel.toggleHideAlbum(id) },
                                    onToggleShowHidden = { show -> viewModel.updatePrefs { it.copy(showHiddenAlbums = show) } },
                                    showTrashCategory = false,
                                )
                            } else {
                                ZoomableMediaGrid(
                                    items = currentItems,
                                    columns = prefs.gridColumns,
                                    tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                                    showMotionPhotoBadge = prefs.showMotionPhotoBadge,
                                    selectionMode = allowMultiple,
                                    selectedIdsOrdered = selectedIdsOrdered,
                                    onColumnsChanged = { cols -> viewModel.setGridColumns(cols) },
                                    onItemClick = { idx, item ->
                                        if (allowMultiple) {
                                            // 多选模式：点击缩略图其余区域直接打开全屏详情预览！
                                            previewIndex = idx
                                        } else {
                                            toggleSelect(item.id)
                                        }
                                    },
                                    onItemLongClick = { idx, _ -> previewIndex = idx },
                                    bottomContentPaddingDp = if (allowMultiple) 86 else 24,
                                    sortMode = prefs.gallerySortMode,
                                    onDragSelectionChanged = if (allowMultiple) {
                                        { nextSet -> selectedIdsOrdered = nextSet }
                                    } else {
                                        null
                                    },
                                    onBadgeClick = if (allowMultiple) {
                                        { _, item -> toggleSelect(item.id) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }

                // ---------- 底部原图确认发送栏（多选模式下常驻，避让底部手势小白条！） ----------
                if (allowMultiple && permState.hasReadMediaAccess) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (selectedIdsOrdered.isEmpty()) a.pickerEmptyHint else a.pickerSelectedSummary.format(selectedIdsOrdered.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = a.pickerPinchHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (selectedIdsOrdered.isNotEmpty()) {
                                    TextButton(onClick = { selectedIdsOrdered = emptySet() }) { Text(a.clear) }
                                }
                                Button(
                                    enabled = selectedIdsOrdered.isNotEmpty(),
                                    onClick = {
                                        val orderedItems = selectedIdsOrdered.mapNotNull { itemById[it] }
                                        onConfirmSelection(orderedItems)
                                    },
                                ) { Text(a.pickerConfirmBtn.format(selectedIdsOrdered.size)) }
                            }
                        }
                    }
                }
            }

            // 选图器内点击图片画面可全屏核对细节后再选中（视频默认不自动播放，需手动点播放键）！
            val pIdx = previewIndex
            if (pIdx != null && currentItems.isNotEmpty()) {
                FullScreenMediaViewer(
                    items = currentItems,
                    initialIndex = pIdx,
                    tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                    selectedIdsOrdered = selectedIdsOrdered,
                    showSelectionControl = true,
                    onToggleSelect = { id -> toggleSelect(id) },
                    onOpenInExifTab = null,
                    onDismiss = { previewIndex = null },
                    isPickerMode = true,
                    autoPlayVideos = false,
                )
            }
        }
    }
}
