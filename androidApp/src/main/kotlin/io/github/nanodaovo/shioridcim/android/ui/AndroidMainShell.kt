package io.github.nanodaovo.shioridcim.android.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.nanodaovo.shioridcim.android.data.AndroidAlbumSummary
import io.github.nanodaovo.shioridcim.android.data.AndroidGalleryViewModel
import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.GallerySortMode
import io.github.nanodaovo.shioridcim.android.data.SmartCategory
import io.github.nanodaovo.shioridcim.android.engine.AndroidGalleryActions
import io.github.nanodaovo.shioridcim.android.engine.AndroidRepairJobHub
import io.github.nanodaovo.shioridcim.android.engine.AndroidUndoManager
import io.github.nanodaovo.shioridcim.android.engine.PhoneBridgeHub
import io.github.nanodaovo.shioridcim.ui.CleanPillButton
import io.github.nanodaovo.shioridcim.ui.icons.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Android 端 4 大核心导航页（严格遵守长期规范：图库与编辑模块排在时光机之前，砍掉去iOS化） */
private enum class AndroidMainTab {
    GALLERY,
    EXIF_EDITOR,
    TIME_MACHINE,
    SETTINGS,
    ;

    fun label(a: AndroidStrings): String = when (this) {
        GALLERY -> a.tabGallery
        EXIF_EDITOR -> a.tabExif
        TIME_MACHINE -> a.tabTimeMachine
        SETTINGS -> a.tabSettings
    }
}

/** 当前图库页浏览层级 */
private sealed interface GalleryDrillState {
    data object AllPhotos : GalleryDrillState
    data object AlbumsHome : GalleryDrillState
    data class CategoryView(val category: SmartCategory) : GalleryDrillState
    data class AlbumView(val album: AndroidAlbumSummary) : GalleryDrillState
}

/** 待确认的系统媒体操作（用于确认返回后 0ms 乐观更新界面，彻底消除旧图滞留！） */
private sealed interface PendingSystemMediaOp {
    data class Favorite(val ids: List<Long>, val favorite: Boolean) : PendingSystemMediaOp
    data class Trash(val items: List<AndroidMediaItem>) : PendingSystemMediaOp
    data class Restore(val items: List<AndroidMediaItem>) : PendingSystemMediaOp
    data class PermanentDelete(val items: List<AndroidMediaItem>) : PendingSystemMediaOp
}

/**
 * ============================================================================
 * Android 独立版主工作台骨架（M3.2.1：极简主力图库 + 内置视频播放器 + 系统收藏/回收站 + 批量修复）
 *
 * - 手机竖屏（< 600dp）：底部 4 栏 NavigationBar（图库 / EXIF 编辑 / 时光机 / 设置）；
 * - 折叠屏展开 / 平板 / 横屏（>= 600dp）：自动切换为左侧 NavigationRail！
 * ============================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidMainShell(
    viewModel: AndroidGalleryViewModel,
    onRequestAllFilesAccess: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.prefs.collectAsState()
    val permState by viewModel.permissionState.collectAsState()
    val allMedia by viewModel.allMedia.collectAsState()
    val trashedMedia by viewModel.trashedMedia.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isPullRefreshing by viewModel.isPullRefreshing.collectAsState()
    val thumbCacheStats by viewModel.thumbCacheStats.collectAsState()
    val preWarmState by viewModel.preWarmState.collectAsState()
    val jobState by AndroidRepairJobHub.state.collectAsState()
    val bridgeState by PhoneBridgeHub.state.collectAsState()

    val undoManager = remember(context) { AndroidUndoManager.defaultFor(context) }
    var undoRecords by remember { mutableStateOf(undoManager.loadHistory()) }

    // 后台前台服务完成批量修复或时光机还原后，自动静默刷新相册索引与时光机列表！
    LaunchedEffect(jobState.completedEventId) {
        if (jobState.completedEventId != 0L) {
            undoRecords = undoManager.loadHistory()
            viewModel.reloadMedia(silent = true)
        }
    }

    // M4.2/M4.3.1 PC 远程原地修复或流式直推落盘完成后，同步时光机列表（图库由 ViewModel 统一防抖静默刷新）
    LaunchedEffect(bridgeState.dataChangedToken) {
        if (bridgeState.dataChangedToken != 0L) {
            undoRecords = undoManager.loadHistory()
        }
    }

    var activeTab by remember { mutableStateOf(AndroidMainTab.GALLERY) }
    var drillState by remember { mutableStateOf<GalleryDrillState>(GalleryDrillState.AlbumsHome) }
    var isAlbumReorderMode by remember { mutableStateOf(false) }
    // 使用有序 LinkedHashSet：取消 2,000 张全选上限，同时保持选中顺序与 O(1) 极速查找！
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var viewerStartIndex by remember { mutableStateOf<Int?>(null) }
    var repairTargetItems by remember { mutableStateOf<List<AndroidMediaItem>?>(null) }
    var addToAlbumTargetItems by remember { mutableStateOf<List<AndroidMediaItem>?>(null) }
    var addToAlbumTriggeredFromViewer by remember { mutableStateOf(false) }
    var fallbackDeleteConfirmItems by remember { mutableStateOf<List<AndroidMediaItem>?>(null) }
    var fallbackDeleteTriggeredFromViewer by remember { mutableStateOf(false) }
    var readOnlyBannerDismissed by remember { mutableStateOf(false) }

    // 轻量即时反馈条（收藏/移动/回收站等操作完成后自动提示并 2.8 秒后淡出）
    var toastBannerText by remember { mutableStateOf<String?>(null) }
    var pendingActionToast by remember { mutableStateOf<String?>(null) }
    var pendingSystemOp by remember { mutableStateOf<PendingSystemMediaOp?>(null) }

    LaunchedEffect(toastBannerText) {
        if (toastBannerText != null) {
            delay(2_800L)
            toastBannerText = null
        }
    }

    // Android 11+ 系统标准弹窗回调：成功瞬间立刻 0ms 乐观更新内存列表，随后后台短延迟对齐 MediaStore！
    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            when (val op = pendingSystemOp) {
                is PendingSystemMediaOp.Favorite -> {
                    op.ids.forEach { id ->
                        viewModel.applyFavoriteLocally(id, op.favorite, persistToLocalFallback = false)
                    }
                }
                is PendingSystemMediaOp.Trash -> {
                    viewModel.applyOptimisticTrash(op.items)
                }
                is PendingSystemMediaOp.Restore -> {
                    viewModel.applyOptimisticRestore(op.items)
                }
                is PendingSystemMediaOp.PermanentDelete -> {
                    viewModel.applyOptimisticPermanentDelete(op.items)
                }
                null -> Unit
            }
            pendingActionToast?.let { toastBannerText = it }
            selectedIds = emptySet()
            viewModel.reloadMedia(delayMs = 300L, silent = true)
        }
        pendingSystemOp = null
        pendingActionToast = null
    }

    // 供「EXIF 编辑」页检视的当前选中文件
    var activeExifItem by remember { mutableStateOf<AndroidMediaItem?>(null) }

    // 派生计算：8 大常用分类数量（含收藏与最近删除）& 相册聚合列表
    val categoryCounts = remember(allMedia, trashedMedia, prefs.localFavoriteIds) {
        GalleryOrganizer.countSmartCategories(
            items = allMedia,
            trashedItems = trashedMedia,
            localFavoriteIds = prefs.localFavoriteIds,
        )
    }
    val allAlbumsIncludingHidden = remember(allMedia, prefs) {
        GalleryOrganizer.buildAlbums(allMedia, prefs, includeHidden = true)
    }
    val hiddenAlbumCount = remember(allAlbumsIncludingHidden) {
        allAlbumsIncludingHidden.count { it.isHidden }
    }
    val visibleAlbums = remember(allAlbumsIncludingHidden, prefs.showHiddenAlbums) {
        if (prefs.showHiddenAlbums) allAlbumsIncludingHidden else allAlbumsIncludingHidden.filter { !it.isHidden }
    }

    val isInTrashView = (drillState as? GalleryDrillState.CategoryView)?.category == SmartCategory.TRASH

    // 当前网格正在展示的媒体列表（按用户选定的 HyperOS 排序模式实时排序）
    val currentGridItems: List<AndroidMediaItem> = remember(
        drillState,
        allMedia,
        trashedMedia,
        prefs.localFavoriteIds,
        prefs.gallerySortMode,
    ) {
        val raw = when (val st = drillState) {
            GalleryDrillState.AllPhotos -> allMedia
            GalleryDrillState.AlbumsHome -> emptyList()
            is GalleryDrillState.CategoryView -> GalleryOrganizer.filterBySmartCategory(
                items = allMedia,
                category = st.category,
                trashedItems = trashedMedia,
                localFavoriteIds = prefs.localFavoriteIds,
            )
            is GalleryDrillState.AlbumView -> allMedia.filter { it.bucketId == st.album.bucketId }
        }
        GalleryOrganizer.sortMedia(raw, prefs.gallerySortMode)
    }

    val currentGridTitle: String = remember(drillState, visibleAlbums, a) {
        when (val st = drillState) {
            GalleryDrillState.AllPhotos -> a.allPhotosTab
            GalleryDrillState.AlbumsHome -> a.albumsTab
            is GalleryDrillState.CategoryView -> st.category.label(a)
            is GalleryDrillState.AlbumView -> {
                visibleAlbums.firstOrNull { it.bucketId == st.album.bucketId }?.displayName ?: st.album.displayName
            }
        }
    }

    fun resolveSelectedItems(): List<AndroidMediaItem> {
        if (selectedIds.isEmpty()) return emptyList()
        val map = currentGridItems.associateBy { it.id }
        return selectedIds.mapNotNull { map[it] }
    }

    fun toggleSelect(id: Long) {
        val next = LinkedHashSet(selectedIds)
        if (!next.remove(id)) next.add(id)
        selectedIds = next
    }

    fun handleToggleFavoriteBatch(
        targets: List<AndroidMediaItem>,
        newFavorite: Boolean,
        clearSelectionAfter: Boolean = false,
        showToastBanner: Boolean = true,
    ) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }
        val (directOk, sender) = AndroidGalleryActions.updateSystemFavoriteOrGetPrompt(
            context = context,
            items = targets,
            favorite = newFavorite,
        )
        val single = targets.size == 1
        val sysToast = if (single) {
            if (newFavorite) a.toastFavSingleAdded else a.toastFavSingleRemoved
        } else {
            if (newFavorite) a.toastFavBatchAdded.format(targets.size) else a.toastFavBatchRemoved.format(targets.size)
        }
        val localToast = if (single) {
            if (newFavorite) a.toastLocalFavSingleAdded else a.toastFavSingleRemoved
        } else {
            if (newFavorite) a.toastLocalFavBatchAdded.format(targets.size) else a.toastFavBatchRemoved.format(targets.size)
        }
        when {
            directOk -> {
                ids.forEach { id ->
                    viewModel.applyFavoriteLocally(id, newFavorite, persistToLocalFallback = false)
                }
                if (showToastBanner) toastBannerText = sysToast
                if (clearSelectionAfter) selectedIds = emptySet()
            }
            sender != null -> {
                pendingSystemOp = PendingSystemMediaOp.Favorite(ids, newFavorite)
                pendingActionToast = if (showToastBanner) sysToast else null
                intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }
            else -> {
                ids.forEach { id ->
                    viewModel.applyFavoriteLocally(id, newFavorite, persistToLocalFallback = true)
                }
                if (showToastBanner) toastBannerText = localToast
                if (clearSelectionAfter) selectedIds = emptySet()
            }
        }
    }

    /** 大图页单图收藏切换：静默生效（图标即时变红/取消），绝不在底层相册顶部弹出气泡！ */
    fun handleToggleFavoriteFromViewer(item: AndroidMediaItem, newFavorite: Boolean) {
        handleToggleFavoriteBatch(
            targets = listOf(item),
            newFavorite = newFavorite,
            clearSelectionAfter = false,
            showToastBanner = false,
        )
    }

    fun handleMoveToTrash(targets: List<AndroidMediaItem>, fromViewer: Boolean = false) {
        if (targets.isEmpty()) return
        val sender = AndroidGalleryActions.createSystemTrashRequest(context, targets, moveToTrash = true)
        if (sender != null) {
            pendingSystemOp = PendingSystemMediaOp.Trash(targets)
            pendingActionToast = if (fromViewer) null else a.toastMovedToTrash.format(targets.size)
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } else {
            fallbackDeleteTriggeredFromViewer = fromViewer
            fallbackDeleteConfirmItems = targets
        }
    }

    fun handleRestoreFromTrash(targets: List<AndroidMediaItem>, fromViewer: Boolean = false) {
        if (targets.isEmpty()) return
        val sender = AndroidGalleryActions.createSystemTrashRequest(context, targets, moveToTrash = false)
        if (sender != null) {
            pendingSystemOp = PendingSystemMediaOp.Restore(targets)
            pendingActionToast = if (fromViewer) null else a.toastRestoredFromTrash.format(targets.size)
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    fun handlePermanentDelete(targets: List<AndroidMediaItem>, fromViewer: Boolean = false) {
        if (targets.isEmpty()) return
        val sender = AndroidGalleryActions.createPermanentDeleteRequest(context, targets)
        if (sender != null) {
            pendingSystemOp = PendingSystemMediaOp.PermanentDelete(targets)
            pendingActionToast = if (fromViewer) null else a.toastPermanentlyDeleted.format(targets.size)
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } else {
            fallbackDeleteTriggeredFromViewer = fromViewer
            fallbackDeleteConfirmItems = targets
        }
    }

    // 拦截系统返回键：先关图库内的全屏看图器 -> 再退相册排序模式 -> 再退多选 -> 再从子相册/分类退回相册首页
    BackHandler(
        enabled = activeTab == AndroidMainTab.GALLERY && (
            viewerStartIndex != null ||
                isAlbumReorderMode ||
                selectedIds.isNotEmpty() ||
                drillState is GalleryDrillState.AlbumView ||
                drillState is GalleryDrillState.CategoryView
            ),
    ) {
        when {
            viewerStartIndex != null -> viewerStartIndex = null
            isAlbumReorderMode -> isAlbumReorderMode = false
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            drillState is GalleryDrillState.AlbumView || drillState is GalleryDrillState.CategoryView -> {
                drillState = GalleryDrillState.AlbumsHome
            }
        }
    }

    val tabIcon: (AndroidMainTab) -> ImageVector = { tab ->
        when (tab) {
            AndroidMainTab.GALLERY -> AppIcons.Gallery
            AndroidMainTab.EXIF_EDITOR -> AppIcons.InstantMix
            AndroidMainTab.TIME_MACHINE -> AppIcons.History
            AndroidMainTab.SETTINGS -> AppIcons.Settings
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
            Box(modifier = contentMod.fillMaxSize()) {
                when (activeTab) {
                    AndroidMainTab.GALLERY -> {
                        if (!permState.hasReadMediaAccess) {
                            PermissionOnboardingView(
                                onRequestAllFilesAccess = onRequestAllFilesAccess,
                                onRequestReadOnlyAccess = onRequestRuntimePermissions,
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // ---------- 顶部紧凑工具栏 ----------
                                val allSelectedAreFavorite = remember(selectedIds, currentGridItems, prefs.localFavoriteIds) {
                                    if (selectedIds.isEmpty()) {
                                        false
                                    } else {
                                        val map = currentGridItems.associateBy { it.id }
                                        val resolved = selectedIds.mapNotNull { map[it] }
                                        resolved.isNotEmpty() && resolved.all { it.isFavorite || it.id in prefs.localFavoriteIds }
                                    }
                                }
                                GalleryTopHeader(
                                    drillState = drillState,
                                    title = currentGridTitle,
                                    totalCount = if (drillState == GalleryDrillState.AlbumsHome) allMedia.size else currentGridItems.size,
                                    sortMode = prefs.gallerySortMode,
                                    isLoading = isLoading,
                                    selectedCount = selectedIds.size,
                                    isInTrashView = isInTrashView,
                                    allSelectedAreFavorite = allSelectedAreFavorite,
                                    isAlbumReorderMode = isAlbumReorderMode && drillState == GalleryDrillState.AlbumsHome,
                                    onSwitchRoot = { nextRoot ->
                                        isAlbumReorderMode = false
                                        selectedIds = emptySet()
                                        drillState = nextRoot
                                    },
                                    onBackToAlbums = {
                                        selectedIds = emptySet()
                                        drillState = GalleryDrillState.AlbumsHome
                                    },
                                    onSelectSortMode = { mode ->
                                        viewModel.setGallerySortMode(mode)
                                    },
                                    onRefresh = { viewModel.reloadMedia() },
                                    onToggleAlbumReorderMode = {
                                        isAlbumReorderMode = !isAlbumReorderMode
                                    },
                                    onOneClickSortByCount = {
                                        viewModel.resetAlbumOrderByCount()
                                        toastBannerText = a.sortedByCountToast
                                    },
                                    onClearSelection = { selectedIds = emptySet() },
                                    onOpenSelectedInExif = {
                                        resolveSelectedItems().firstOrNull()?.let { single ->
                                            activeExifItem = single
                                            selectedIds = emptySet()
                                            activeTab = AndroidMainTab.EXIF_EDITOR
                                        }
                                    },
                                    onToggleSelectAllCurrent = {
                                        if (currentGridItems.isNotEmpty()) {
                                            selectedIds = if (selectedIds.size >= currentGridItems.size) {
                                                emptySet()
                                            } else {
                                                LinkedHashSet<Long>(currentGridItems.size).apply {
                                                    currentGridItems.forEach { add(it.id) }
                                                }
                                            }
                                        }
                                    },
                                    onShareSelected = {
                                        AndroidGalleryActions.shareMedia(context, resolveSelectedItems())
                                    },
                                    onAddSelectedToAlbum = {
                                        addToAlbumTriggeredFromViewer = false
                                        addToAlbumTargetItems = resolveSelectedItems()
                                    },
                                    onToggleFavoriteSelected = { newFav ->
                                        handleToggleFavoriteBatch(
                                            targets = resolveSelectedItems(),
                                            newFavorite = newFav,
                                            clearSelectionAfter = true,
                                        )
                                    },
                                    onRepairSelectedTimestamp = {
                                        repairTargetItems = resolveSelectedItems()
                                    },
                                    onDeleteSelected = {
                                        val targets = resolveSelectedItems()
                                        if (isInTrashView) {
                                            handlePermanentDelete(targets)
                                        } else {
                                            handleMoveToTrash(targets)
                                        }
                                    },
                                    onRestoreSelected = {
                                        handleRestoreFromTrash(resolveSelectedItems())
                                    },
                                )

                                // 操作完成即时反馈条
                                toastBannerText?.let { notice ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = notice,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                // 全局后台任务运行/完成状态横幅（紧凑高度 + 清晰大号关闭叉号图标）
                                if (jobState.isRunning || !jobState.summaryText.isNullOrBlank()) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = if (jobState.isRunning) {
                                                    "${a.bgJobRunningPrefix}${jobState.operationTitle} (${jobState.done}/${jobState.total})"
                                                } else {
                                                    "✓ ${jobState.summaryText}"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!jobState.isRunning) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .clickable { AndroidRepairJobHub.clearFinishedNotice() },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = AndroidUiIcons.Close,
                                                        contentDescription = a.closeNoticeDesc,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 「最近删除」说明提示条（准确说明 Android 标准 30 天回收站定位）
                                if (isInTrashView) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    ) {
                                        Text(
                                            text = a.trashNoticeBanner,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }

                                // 只读降级模式的温和提示条
                                if (permState.isReadOnlyMode && !readOnlyBannerDismissed) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = a.readOnlyBannerText,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = onRequestAllFilesAccess) { Text(a.grantPermission) }
                                            TextButton(onClick = { readOnlyBannerDismissed = true }) { Text("×") }
                                        }
                                    }
                                }

                                // ---------- 主内容区：相册首页 或 3~8 列缩放网格 ----------
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    if (isLoading && allMedia.isEmpty()) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            CircularProgressIndicator()
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = a.loadingGalleryHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    } else if (drillState == GalleryDrillState.AlbumsHome && isAlbumReorderMode) {
                                        // 拖拽重排相册期间不包裹下拉刷新，避免手势冲突
                                        AlbumsHomeSection(
                                            categoryCounts = categoryCounts,
                                            albums = visibleAlbums,
                                            hiddenCount = hiddenAlbumCount,
                                            prefs = prefs,
                                            onSelectCategory = { cat ->
                                                drillState = if (cat == SmartCategory.ALL) {
                                                    GalleryDrillState.AllPhotos
                                                } else {
                                                    GalleryDrillState.CategoryView(cat)
                                                }
                                            },
                                            onSelectAlbum = { album ->
                                                drillState = GalleryDrillState.AlbumView(album)
                                            },
                                            onRenameAlbumAlias = { id, alias -> viewModel.setAlbumAlias(id, alias) },
                                            onTogglePinAlbum = { id -> viewModel.togglePinAlbum(id) },
                                            onToggleHideAlbum = { id -> viewModel.toggleHideAlbum(id) },
                                            onToggleShowHidden = { show ->
                                                viewModel.updatePrefs { it.copy(showHiddenAlbums = show) }
                                            },
                                            isReorderMode = true,
                                            onReorderAlbums = { orderedIds ->
                                                viewModel.setCustomAlbumOrder(orderedIds)
                                            },
                                        )
                                    } else {
                                        PullToRefreshBox(
                                            isRefreshing = isPullRefreshing,
                                            onRefresh = { viewModel.pullToRefresh() },
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            if (drillState == GalleryDrillState.AlbumsHome) {
                                                AlbumsHomeSection(
                                                    categoryCounts = categoryCounts,
                                                    albums = visibleAlbums,
                                                    hiddenCount = hiddenAlbumCount,
                                                    prefs = prefs,
                                                    onSelectCategory = { cat ->
                                                        drillState = if (cat == SmartCategory.ALL) {
                                                            GalleryDrillState.AllPhotos
                                                        } else {
                                                            GalleryDrillState.CategoryView(cat)
                                                        }
                                                    },
                                                    onSelectAlbum = { album ->
                                                        drillState = GalleryDrillState.AlbumView(album)
                                                    },
                                                    onRenameAlbumAlias = { id, alias -> viewModel.setAlbumAlias(id, alias) },
                                                    onTogglePinAlbum = { id -> viewModel.togglePinAlbum(id) },
                                                    onToggleHideAlbum = { id -> viewModel.toggleHideAlbum(id) },
                                                    onToggleShowHidden = { show ->
                                                        viewModel.updatePrefs { it.copy(showHiddenAlbums = show) }
                                                    },
                                                    isReorderMode = false,
                                                    onReorderAlbums = { orderedIds ->
                                                        viewModel.setCustomAlbumOrder(orderedIds)
                                                    },
                                                )
                                            } else {
                                                ZoomableMediaGrid(
                                                    items = currentGridItems,
                                                    columns = prefs.gridColumns,
                                                    tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                                                    showMotionPhotoBadge = prefs.showMotionPhotoBadge,
                                                    selectionMode = selectedIds.isNotEmpty(),
                                                    selectedIdsOrdered = selectedIds,
                                                    onColumnsChanged = { cols -> viewModel.setGridColumns(cols) },
                                                    onItemClick = { index, item ->
                                                        if (selectedIds.isNotEmpty()) {
                                                            toggleSelect(item.id)
                                                        } else {
                                                            viewerStartIndex = index
                                                        }
                                                    },
                                                    onItemLongClick = { _, item -> toggleSelect(item.id) },
                                                    bottomContentPaddingDp = 28,
                                                    sortMode = prefs.gallerySortMode,
                                                    onDragSelectionChanged = { nextSet -> selectedIds = nextSet },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AndroidMainTab.EXIF_EDITOR -> {
                        val resolvedExifItem = activeExifItem?.let { cur ->
                            allMedia.firstOrNull { it.filePath == cur.filePath } ?: cur
                        }
                        AndroidExifEditorTab(
                            selectedItem = resolvedExifItem,
                            tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                            permissionState = permState,
                            undoManager = undoManager,
                            onPickFromGallery = {
                                viewerStartIndex = null
                                activeTab = AndroidMainTab.GALLERY
                            },
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onSavedAndRefresh = {
                                undoRecords = undoManager.loadHistory()
                                viewModel.reloadMedia(delayMs = 200L, silent = true)
                            },
                            externalRefreshToken = jobState.completedEventId,
                        )
                    }

                    AndroidMainTab.TIME_MACHINE -> {
                        LaunchedEffect(Unit) {
                            undoRecords = undoManager.loadHistory()
                        }
                        AndroidTimeMachineTab(
                            records = undoRecords,
                            permissionState = permState,
                            undoManager = undoManager,
                            onRefresh = { undoRecords = undoManager.loadHistory() },
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                        )
                    }

                    AndroidMainTab.SETTINGS -> {
                        LaunchedEffect(Unit) {
                            viewModel.refreshThumbCacheStats()
                        }
                        AndroidSettingsScreen(
                            prefs = prefs,
                            permissionState = permState,
                            totalMediaCount = allMedia.size,
                            thumbCacheStats = thumbCacheStats,
                            preWarmState = preWarmState,
                            bridgeState = bridgeState,
                            onStartBridge = { PhoneBridgeHub.startService(context) },
                            onStopBridge = { PhoneBridgeHub.stopService(context) },
                            onRegenerateBridgePin = { PhoneBridgeHub.regeneratePairingCode() },
                            onUpdatePrefs = { transform -> viewModel.updatePrefs(transform) },
                            onStartPreWarmThumbs = { viewModel.startPreWarmAllThumbnails() },
                            onStopPreWarmThumbs = { viewModel.stopPreWarmThumbnails() },
                            onClearThumbCache = { viewModel.clearThumbCache() },
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onRequestRuntimePermissions = onRequestRuntimePermissions,
                        )
                    }
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(12.dp))
                    AndroidMainTab.entries.forEach { tab ->
                        val tabLabel = tab.label(a)
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(tabIcon(tab), contentDescription = tabLabel, modifier = Modifier.size(22.dp)) },
                            label = { Text(tabLabel, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                mainContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AndroidMainTab.entries.forEach { tab ->
                            val tabLabel = tab.label(a)
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tabIcon(tab), contentDescription = tabLabel, modifier = Modifier.size(22.dp)) },
                                label = { Text(tabLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }

        // ---------- 全屏看图器 & 内置 ExoPlayer 视频播放器覆盖层（仅在「图库」页展示；切去 EXIF 编辑再切回时自动恢复原图！） ----------
        val openIdx = viewerStartIndex
        if (activeTab == AndroidMainTab.GALLERY && openIdx != null && currentGridItems.isNotEmpty()) {
            FullScreenMediaViewer(
                items = currentGridItems,
                initialIndex = openIdx,
                tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
                selectedIdsOrdered = selectedIds,
                showSelectionControl = selectedIds.isNotEmpty(),
                onToggleSelect = { id -> toggleSelect(id) },
                onOpenInExifTab = { item ->
                    activeExifItem = item
                    activeTab = AndroidMainTab.EXIF_EDITOR
                },
                onDismiss = { viewerStartIndex = null },
                onPageChanged = { newPage -> viewerStartIndex = newPage },
                isFavorite = { item -> item.isFavorite || item.id in prefs.localFavoriteIds },
                onShare = { item -> AndroidGalleryActions.shareMedia(context, listOf(item)) },
                onAddToAlbum = { item ->
                    addToAlbumTriggeredFromViewer = true
                    addToAlbumTargetItems = listOf(item)
                },
                onToggleFavorite = { item, newFav -> handleToggleFavoriteFromViewer(item, newFav) },
                onRepairTimestamp = { item -> repairTargetItems = listOf(item) },
                onDelete = { item ->
                    if (item.isTrashed) {
                        handlePermanentDelete(listOf(item), fromViewer = true)
                    } else {
                        handleMoveToTrash(listOf(item), fromViewer = true)
                    }
                },
                onRestoreFromTrash = { item -> handleRestoreFromTrash(listOf(item), fromViewer = true) },
            )
        }
    }

    // ---------- 批量/单图时间戳修复抽屉 ----------
    repairTargetItems?.let { targets ->
        BatchRepairSheet(
            selectedMedia = targets,
            tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
            permissionState = permState,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onDismiss = { repairTargetItems = null },
        )
    }

    // ---------- 添加到相册抽屉（移动 / 复制 / 新建相册） ----------
    addToAlbumTargetItems?.let { targets ->
        AddToAlbumSheet(
            items = targets,
            albums = visibleAlbums,
            tzOffsetMinutes = prefs.defaultTzOffsetMinutes,
            hasAllFilesAccess = permState.hasAllFilesAccess,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onCompleted = { msg, relocated, targetBucketId, targetBucketName, targetRelativePath ->
                val suppressToast = addToAlbumTriggeredFromViewer || viewerStartIndex != null
                addToAlbumTargetItems = null
                addToAlbumTriggeredFromViewer = false
                selectedIds = emptySet()
                if (!suppressToast) {
                    toastBannerText = msg
                }
                if (relocated.isNotEmpty()) {
                    viewModel.applyOptimisticMove(
                        relocated = relocated,
                        targetBucketId = targetBucketId,
                        targetBucketName = targetBucketName,
                        targetRelativePath = targetRelativePath,
                    )
                }
                viewModel.reloadMedia(delayMs = 200L, silent = true)
            },
            onDismiss = {
                addToAlbumTargetItems = null
                addToAlbumTriggeredFromViewer = false
            },
        )
    }

    // ---------- Android 8~10 回退物理删除二次确认弹窗 ----------
    fallbackDeleteConfirmItems?.let { targets ->
        AlertDialog(
            onDismissRequest = {
                fallbackDeleteConfirmItems = null
                fallbackDeleteTriggeredFromViewer = false
            },
            title = { Text(a.fallbackDeleteTitle.format(targets.size)) },
            text = { Text(a.fallbackDeleteBody) },
            confirmButton = {
                Button(
                    onClick = {
                        val suppressToast = fallbackDeleteTriggeredFromViewer || viewerStartIndex != null
                        fallbackDeleteConfirmItems = null
                        fallbackDeleteTriggeredFromViewer = false
                        scope.launch {
                            val deleted = AndroidGalleryActions.fallbackPhysicalDelete(context, targets)
                            selectedIds = emptySet()
                            if (!suppressToast) {
                                toastBannerText = a.fallbackDeletedToast.format(deleted)
                            }
                            viewModel.applyOptimisticPermanentDelete(targets)
                            viewModel.reloadMedia(delayMs = 200L, silent = true)
                        }
                    },
                ) { Text(a.fallbackDeleteConfirmBtn) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        fallbackDeleteConfirmItems = null
                        fallbackDeleteTriggeredFromViewer = false
                    },
                ) { Text(a.cancel) }
            },
        )
    }
}

/** 顶部相册切换、拖拽排序模式、多选顶栏（单选 EXIF 编辑 + 全选 + 大图同款更多菜单）与排序下拉栏（全状态严格固定 56dp 高度） */
@Composable
private fun GalleryTopHeader(
    drillState: GalleryDrillState,
    title: String,
    totalCount: Int,
    sortMode: GallerySortMode,
    isLoading: Boolean,
    selectedCount: Int,
    isInTrashView: Boolean,
    allSelectedAreFavorite: Boolean,
    isAlbumReorderMode: Boolean,
    onSwitchRoot: (GalleryDrillState) -> Unit,
    onBackToAlbums: () -> Unit,
    onSelectSortMode: (GallerySortMode) -> Unit,
    onRefresh: () -> Unit,
    onToggleAlbumReorderMode: () -> Unit,
    onOneClickSortByCount: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenSelectedInExif: () -> Unit,
    onToggleSelectAllCurrent: () -> Unit,
    onShareSelected: () -> Unit,
    onAddSelectedToAlbum: () -> Unit,
    onToggleFavoriteSelected: (Boolean) -> Unit,
    onRepairSelectedTimestamp: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRestoreSelected: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    val isInSubView = drillState is GalleryDrillState.AlbumView || drillState is GalleryDrillState.CategoryView
    val density = LocalDensity.current
    var showSortMenu by remember { mutableStateOf(false) }
    var showSelectionMoreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCount) {
        if (selectedCount == 0) showSelectionMoreMenu = false
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isAlbumReorderMode) {
                    // 相册自由排序模式：左侧留空（隐藏「相册 / 全部照片 / 刷新」），右侧显示「一键排序」与高亮退出键！
                    Spacer(Modifier.weight(1f))
                    CleanPillButton(
                        text = a.oneClickSortBtn,
                        selected = false,
                        onClick = onOneClickSortByCount,
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        IconButton(
                            onClick = onToggleAlbumReorderMode,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = AndroidUiIcons.OpenWith,
                                contentDescription = a.exitReorderDesc,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else if (selectedCount > 0) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(AndroidUiIcons.Close, contentDescription = a.cancelSelectionDesc)
                    }
                    Text(
                        text = a.selectedCountFormat.format(selectedCount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 仅在单选（且非回收站）时展示 EXIF 编辑键，置于全选键左侧，图标直接复用底部导航栏的 EXIF 编辑图标！
                    if (selectedCount == 1 && !isInTrashView) {
                        IconButton(
                            onClick = onOpenSelectedInExif,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.InstantMix,
                                contentDescription = a.actionExifEdit,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    val allSelected = selectedCount >= totalCount && totalCount > 0
                    Surface(
                        shape = CircleShape,
                        color = if (allSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    ) {
                        IconButton(
                            onClick = onToggleSelectAllCurrent,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = AndroidUiIcons.SelectAll,
                                contentDescription = if (allSelected) a.deselectAllDesc else a.selectAllDesc,
                                tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    // 复用大图页右下角「更多」菜单的布局、圆角与行间距（不含 EXIF 编辑），挂在全选键右侧！
                    Box {
                        IconButton(
                            onClick = { showSelectionMoreMenu = !showSelectionMoreMenu },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = AndroidUiIcons.ListArrow,
                                contentDescription = a.moreActionsDesc,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        if (showSelectionMoreMenu) {
                            val popupOffset = remember(density) {
                                with(density) { IntOffset(x = (-4).dp.roundToPx(), y = 46.dp.roundToPx()) }
                            }
                            Popup(
                                alignment = Alignment.TopEnd,
                                offset = popupOffset,
                                onDismissRequest = { showSelectionMoreMenu = false },
                                properties = PopupProperties(focusable = true),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    shadowElevation = 10.dp,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(IntrinsicSize.Max)
                                            .widthIn(min = 172.dp)
                                            .padding(vertical = 6.dp),
                                    ) {
                                        if (isInTrashView) {
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.RestoreFromTrash,
                                                label = a.actionRestoreToAlbum,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onRestoreSelected()
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Delete,
                                                label = a.actionPermanentDelete,
                                                tint = MaterialTheme.colorScheme.error,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onDeleteSelected()
                                                },
                                            )
                                        } else {
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Share,
                                                label = a.actionShare,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onShareSelected()
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.AddCircle,
                                                label = a.actionAddTo,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onAddSelectedToAlbum()
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = if (allSelectedAreFavorite) AndroidUiIcons.FavoriteFilled else AndroidUiIcons.FavoriteOutline,
                                                label = if (allSelectedAreFavorite) a.actionUnfavorite else a.actionFavorite,
                                                tint = if (allSelectedAreFavorite) Color(0xFFFF5A6E) else MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onToggleFavoriteSelected(!allSelectedAreFavorite)
                                                },
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AppIcons.EditSquare,
                                                label = a.actionRepairTimestamp,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onRepairSelectedTimestamp()
                                                },
                                            )
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                            )
                                            ViewerMoreMenuRow(
                                                icon = AndroidUiIcons.Delete,
                                                label = a.actionDelete,
                                                tint = MaterialTheme.colorScheme.error,
                                                onClick = {
                                                    showSelectionMoreMenu = false
                                                    onDeleteSelected()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (isInSubView) {
                    IconButton(
                        onClick = onBackToAlbums,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(AndroidUiIcons.ArrowBack, contentDescription = a.backToAlbumsDesc)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$totalCount ${a.itemsUnit} · ${sortMode.shortLabel(a)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    // 顶层双视角：相册（置顶刚需分类+真实目录） / 全部照片（双指捏合 3~8 列缩放）
                    Row(
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CleanPillButton(
                            text = a.albumsTab,
                            selected = drillState == GalleryDrillState.AlbumsHome,
                            onClick = { onSwitchRoot(GalleryDrillState.AlbumsHome) },
                        )
                        CleanPillButton(
                            text = "${a.allPhotosTab} ($totalCount)",
                            selected = drillState == GalleryDrillState.AllPhotos,
                            onClick = { onSwitchRoot(GalleryDrillState.AllPhotos) },
                        )
                    }
                }

                // 右侧固定双图标位（均 40dp 像素对齐）：
                // - 槽位 1（右二）：相册总览为「拖拽排序」，进入相册/全部照片为「排序方式下拉」
                // - 槽位 2（最右）：两种界面下均为「刷新图库」，切换界面零跳动！
                if (!isAlbumReorderMode && selectedCount == 0) {
                    if (drillState == GalleryDrillState.AlbumsHome) {
                        IconButton(
                            onClick = onToggleAlbumReorderMode,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(AndroidUiIcons.OpenWith, contentDescription = a.albumReorderModeDesc, modifier = Modifier.size(20.dp))
                        }
                    } else {
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = AndroidUiIcons.Sort,
                                    contentDescription = a.sortModeDesc,
                                    tint = if (sortMode == GallerySortMode.CAPTURE_DESC) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                            ) {
                                GallerySortMode.entries.forEach { mode ->
                                    val active = mode == sortMode
                                    DropdownMenuItem(
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = if (active) "✓ ${mode.title(a)}" else mode.title(a),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = mode.subtitle(a),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        },
                                        onClick = {
                                            showSortMenu = false
                                            onSelectSortMode(mode)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        enabled = !isLoading,
                        onClick = onRefresh,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(AndroidUiIcons.Refresh, contentDescription = a.refreshDesc, modifier = Modifier.size(20.dp))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** 首次权限引导卡（白话说明 + 支持只读降级体验） */
@Composable
private fun PermissionOnboardingView(
    onRequestAllFilesAccess: () -> Unit,
    onRequestReadOnlyAccess: () -> Unit,
) {
    val a = LocalAndroidStrings.current
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = a.onboardingTitle,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = a.onboardingDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = a.onboardingBullets,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = onRequestAllFilesAccess,
                ) { Text(a.onboardingAllFilesBtn) }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    onClick = onRequestReadOnlyAccess,
                ) { Text(a.onboardingReadOnlyBtn) }
            }
        }
    }
}
