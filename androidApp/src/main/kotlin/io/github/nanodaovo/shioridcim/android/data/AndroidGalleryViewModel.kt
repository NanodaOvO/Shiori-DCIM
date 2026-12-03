package io.github.nanodaovo.shioridcim.android.data

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nanodaovo.shioridcim.android.engine.PhoneBridgeHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * ============================================================================
 * Android 端相册与配置状态托管 ViewModel
 *
 * 托管全部 3.5 万+ 媒体索引、权限状态与用户偏好设置，确保旋转屏幕、折叠屏展开
 * 或切到后台再切回时数据零丢失、零重复扫描！
 * ============================================================================
 */
class AndroidGalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsStore = AndroidPrefsStore(File(application.filesDir, "android_prefs.json"))

    private val _prefs = MutableStateFlow(prefsStore.load())
    val prefs: StateFlow<AndroidUserPrefs> = _prefs.asStateFlow()

    private val _permissionState = MutableStateFlow(AndroidPermissionHelper.checkState(application))
    val permissionState: StateFlow<AndroidPermissionState> = _permissionState.asStateFlow()

    private val _allMedia = MutableStateFlow<List<AndroidMediaItem>>(emptyList())
    val allMedia: StateFlow<List<AndroidMediaItem>> = _allMedia.asStateFlow()

    private val _trashedMedia = MutableStateFlow<List<AndroidMediaItem>>(emptyList())
    val trashedMedia: StateFlow<List<AndroidMediaItem>> = _trashedMedia.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isPullRefreshing = MutableStateFlow(false)
    val isPullRefreshing: StateFlow<Boolean> = _isPullRefreshing.asStateFlow()

    private val _hasLoadedOnce = MutableStateFlow(false)
    val hasLoadedOnce: StateFlow<Boolean> = _hasLoadedOnce.asStateFlow()

    private val _thumbCacheStats = MutableStateFlow(ThumbCacheStats())
    val thumbCacheStats: StateFlow<ThumbCacheStats> = _thumbCacheStats.asStateFlow()

    private val _preWarmState = MutableStateFlow(ThumbPreWarmState())
    val preWarmState: StateFlow<ThumbPreWarmState> = _preWarmState.asStateFlow()

    private var preWarmJob: Job? = null
    private var reloadJob: Job? = null
    private var observerDebounceJob: Job? = null
    private var resumeCheckJob: Job? = null

    @Volatile
    private var isHostForeground: Boolean = false

    @Volatile
    private var mediaStoreDirty: Boolean = false

    @Volatile
    private var lastLoadedFingerprint: String? = null

    private var mediaObserverRegistered: Boolean = false

    /**
     * ① 系统 MediaStore 变更监听器：
     * - 前台时防抖 900ms 自动静默刷新（合并连拍/批量写入爆发事件）；
     * - 后台时仅标脏（0 查询零耗电），待用户切回前台 `onHostResumed()` 瞬间静默同步！
     */
    private val mediaContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (!_hasLoadedOnce.value || !_permissionState.value.hasReadMediaAccess) return
            if (isHostForeground) {
                scheduleDebouncedSilentRefresh(debounceMs = 900L)
            } else {
                mediaStoreDirty = true
            }
        }
    }

    /** 短暂记录刚移走/删除的旧路径（最多 8 秒），防止系统 MediaProvider 缓存未及时落盘导致幽灵旧图回闪 */
    private val recentVanishedPaths = java.util.concurrent.ConcurrentHashMap<String, Long>()

    init {
        refreshThumbCacheStats()
        registerMediaContentObservers()
        observePhoneBridgeMutations()
    }

    private fun registerMediaContentObservers() {
        if (mediaObserverRegistered) return
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaContentObserver,
            )
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaContentObserver,
            )
            mediaObserverRegistered = true
        }
    }

    /** ⑤ 监听电脑联机服务（远程修复 / 流式保时间戳直推）落盘事件，后台自动静默防抖同步图库 */
    private fun observePhoneBridgeMutations() {
        viewModelScope.launch {
            PhoneBridgeHub.state
                .map { it.dataChangedToken }
                .distinctUntilChanged()
                .drop(1)
                .collect { token ->
                    if (token == 0L || !_permissionState.value.hasReadMediaAccess) return@collect
                    if (isHostForeground) {
                        scheduleDebouncedSilentRefresh(debounceMs = 450L)
                    } else {
                        mediaStoreDirty = true
                    }
                }
        }
    }

    private fun scheduleDebouncedSilentRefresh(debounceMs: Long) {
        observerDebounceJob?.cancel()
        observerDebounceJob = viewModelScope.launch {
            delay(debounceMs)
            mediaStoreDirty = false
            reloadMedia(silent = true)
        }
    }

    override fun onCleared() {
        if (mediaObserverRegistered) {
            runCatching {
                getApplication<Application>().contentResolver.unregisterContentObserver(mediaContentObserver)
            }
            mediaObserverRegistered = false
        }
        observerDebounceJob?.cancel()
        resumeCheckJob?.cancel()
        reloadJob?.cancel()
        preWarmJob?.cancel()
        super.onCleared()
    }

    /** 刷新缩略图持久缓存的数量与占用空间 */
    fun refreshThumbCacheStats() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            _thumbCacheStats.value = FastThumbDiskCache.computeStats(FastThumbDiskCache.cacheRootDir(ctx))
        }
    }

    /**
     * 后台预生成全部照片/视频的 240px 极小缩略图缓存（4 并发协程，已缓存自动跳过）
     * 预热完成后，3.5 万张老图与视频就像苹果相册一样已提前缩略好，拖滑全盘秒出图！
     */
    fun startPreWarmAllThumbnails() {
        if (_preWarmState.value.isRunning) return
        val items = _allMedia.value
        if (items.isEmpty()) return

        val ctx = getApplication<Application>()
        val rootDir = FastThumbDiskCache.cacheRootDir(ctx)
        preWarmJob?.cancel()
        preWarmJob = viewModelScope.launch(Dispatchers.IO) {
            val total = items.size
            val doneCounter = AtomicInteger(0)
            val bakedCounter = AtomicInteger(0)
            _preWarmState.value = ThumbPreWarmState(isRunning = true, done = 0, total = total, newlyBaked = 0)

            val sem = Semaphore(4)
            try {
                // 分块并发预热，每 60 张刷新一次进度，既不卡手机也实时反馈进度
                items.chunked(60).forEach { chunk ->
                    val jobs = chunk.map { item ->
                        launch {
                            sem.withPermit {
                                if (!FastThumbDiskCache.exists(rootDir, item.id, item.dateModifiedSec)) {
                                    val req = FastThumbRequest(
                                        mediaId = item.id,
                                        contentUriString = item.contentUriString,
                                        filePath = item.filePath,
                                        dateModifiedSec = item.dateModifiedSec,
                                        isVideo = item.isVideo,
                                        targetPx = FastThumbDiskCache.BAKED_SIZE_PX,
                                    )
                                    val (bmp, _) = FastThumbDiskCache.loadOrBakeThumbnail(ctx, req, rootDir)
                                    if (bmp != null) {
                                        bmp.recycle()
                                        bakedCounter.incrementAndGet()
                                    }
                                }
                                doneCounter.incrementAndGet()
                            }
                        }
                    }
                    jobs.forEach { it.join() }
                    _preWarmState.value = ThumbPreWarmState(
                        isRunning = true,
                        done = doneCounter.get(),
                        total = total,
                        newlyBaked = bakedCounter.get(),
                    )
                }
            } finally {
                _preWarmState.value = ThumbPreWarmState(
                    isRunning = false,
                    done = doneCounter.get(),
                    total = total,
                    newlyBaked = bakedCounter.get(),
                )
                _thumbCacheStats.value = FastThumbDiskCache.computeStats(rootDir)
            }
        }
    }

    /** 停止正在进行的后台预热 */
    fun stopPreWarmThumbnails() {
        preWarmJob?.cancel()
        preWarmJob = null
    }

    /** 清空全部已预生成的本地缩略图缓存 */
    fun clearThumbCache() {
        stopPreWarmThumbnails()
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            FastThumbDiskCache.clearAll(FastThumbDiskCache.cacheRootDir(ctx))
            _thumbCacheStats.value = ThumbCacheStats()
            _preWarmState.value = ThumbPreWarmState()
        }
    }

    /**
     * Activity 进入前台（`onResume`）：
     * 1. 重检权限，首次加载直接拉取；
     * 2. 若后台期间收到 `ContentObserver`/联机标脏，或 `< 3ms` 轻量 `MediaStore` 版本指纹发生变化，
     *    立刻执行无感静默刷新（不闪屏、不重置相册与滚动位置）；无变化时 0 次多余全量查询！
     */
    fun onHostResumed() {
        isHostForeground = true
        val ctx = getApplication<Application>()
        val state = AndroidPermissionHelper.checkState(ctx)
        _permissionState.value = state
        if (!state.hasReadMediaAccess) return

        if (!_hasLoadedOnce.value) {
            reloadMedia(silent = false)
            return
        }

        val wasDirty = mediaStoreDirty
        mediaStoreDirty = false
        resumeCheckJob?.cancel()
        resumeCheckJob = viewModelScope.launch {
            val currentFp = withContext(Dispatchers.IO) {
                MediaStoreGalleryRepository.queryMediaStoreFingerprint(ctx)
            }
            if (MediaStoreGalleryRepository.shouldTriggerSilentRefresh(lastLoadedFingerprint, currentFp, wasDirty)) {
                reloadMedia(silent = true)
            }
        }
    }

    /** Activity 退入后台（`onPause`）：暂停前台防抖触发，仅通过 `ContentObserver` 轻量标脏省电 */
    fun onHostPaused() {
        isHostForeground = false
        observerDebounceJob?.cancel()
    }

    /** 重新检测权限，并在具备读取权限时按需拉取全量 MediaStore 索引 */
    fun refreshPermissionsAndLoad(forceReload: Boolean = false) {
        val ctx = getApplication<Application>()
        val state = AndroidPermissionHelper.checkState(ctx)
        _permissionState.value = state
        if (state.hasReadMediaAccess && (forceReload || !_hasLoadedOnce.value)) {
            reloadMedia(silent = false)
        }
    }

    /** 下拉刷新（Pull-to-Refresh）：独立下拉指示器，不触发全屏转圈闪烁 */
    fun pullToRefresh() {
        if (!_permissionState.value.hasReadMediaAccess) return
        observerDebounceJob?.cancel()
        mediaStoreDirty = false
        reloadMedia(delayMs = 0L, silent = true, fromPullRefresh = true)
    }

    /**
     * 主动重新扫描系统 MediaStore（支持静默无感替换、下拉刷新与去抖重启）：
     * - `silent = true`：后台无感刷新，绝不闪现全屏加载态，仅在列表确有差异时平滑替换，保留当前滚动位置；
     * - `fromPullRefresh = true`：驱动 Material 3 下拉刷新指示器。
     */
    fun reloadMedia(
        delayMs: Long = 0L,
        silent: Boolean = false,
        fromPullRefresh: Boolean = false,
    ) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (fromPullRefresh) {
                _isPullRefreshing.value = true
            } else if (!silent) {
                _isLoading.value = true
            }
            try {
                val app = getApplication<Application>()
                val nowMs = System.currentTimeMillis()
                recentVanishedPaths.entries.removeIf { nowMs - it.value > 8_000L }
                val fingerprintSnapshot = withContext(Dispatchers.IO) {
                    MediaStoreGalleryRepository.queryMediaStoreFingerprint(app)
                }
                val rawList = MediaStoreGalleryRepository.loadAllMedia(app)
                val list = if (recentVanishedPaths.isEmpty()) {
                    rawList
                } else {
                    rawList.filterNot { item ->
                        recentVanishedPaths.containsKey(item.filePath) && !File(item.filePath).exists()
                    }
                }
                val trashed = MediaStoreGalleryRepository.loadTrashedMedia(app)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !_prefs.value.standardMediaStoreFavoritesMigrated) {
                    updatePrefs { current ->
                        current.copy(
                            localFavoriteIds = emptySet(),
                            standardMediaStoreFavoritesMigrated = true,
                        )
                    }
                }
                if (_allMedia.value != list) {
                    _allMedia.value = list
                }
                if (_trashedMedia.value != trashed) {
                    _trashedMedia.value = trashed
                }
                lastLoadedFingerprint = fingerprintSnapshot
                mediaStoreDirty = false
                _hasLoadedOnce.value = true
            } finally {
                if (fromPullRefresh) _isPullRefreshing.value = false
                if (!silent && !fromPullRefresh) _isLoading.value = false
            }
        }
    }

    /** 0ms 乐观更新：删除入回收站时立刻从主图库移除并移入「最近删除」，彻底消除界面滞留！ */
    fun applyOptimisticTrash(items: List<AndroidMediaItem>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        items.forEach { if (it.filePath.isNotBlank()) recentVanishedPaths[it.filePath] = now }
        val idSet = items.mapTo(HashSet(items.size)) { it.id }
        _allMedia.value = _allMedia.value.filterNot { it.id in idSet }
        val newlyTrashed = items.map { it.copy(isTrashed = true) }
        val existingTrashed = _trashedMedia.value.filterNot { it.id in idSet }
        _trashedMedia.value = (newlyTrashed + existingTrashed).sortedByDescending { it.effectiveTimestampMs }
    }

    /** 0ms 乐观更新：从回收站还原时立刻移出「最近删除」并无缝回到主图库！ */
    fun applyOptimisticRestore(items: List<AndroidMediaItem>) {
        if (items.isEmpty()) return
        items.forEach { recentVanishedPaths.remove(it.filePath) }
        val idSet = items.mapTo(HashSet(items.size)) { it.id }
        _trashedMedia.value = _trashedMedia.value.filterNot { it.id in idSet }
        val restored = items.map { it.copy(isTrashed = false) }
        val existing = _allMedia.value.filterNot { it.id in idSet }
        _allMedia.value = (restored + existing).sortedByDescending { it.effectiveTimestampMs }
    }

    /** 0ms 乐观更新：彻底删除时立刻从主图库与回收站双向移除！ */
    fun applyOptimisticPermanentDelete(items: List<AndroidMediaItem>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        items.forEach { if (it.filePath.isNotBlank()) recentVanishedPaths[it.filePath] = now }
        val ids = items.mapTo(HashSet(items.size)) { it.id }
        _allMedia.value = _allMedia.value.filterNot { it.id in ids }
        _trashedMedia.value = _trashedMedia.value.filterNot { it.id in ids }
    }

    /**
     * 0ms 原地乐观更新移动结果：
     * 绝不把照片从主图库删除，而是直接将其路径与所属相册更新到目标相册，
     * 做到「旧相册 0ms 消失、目标相册 0ms 出现、全部照片 0ms 不闪退」，同时记录旧路径防幽灵回闪！
     */
    fun applyOptimisticMove(
        relocated: List<io.github.nanodaovo.shioridcim.android.engine.AndroidGalleryActions.RelocatedFileRecord>,
        targetBucketId: Long?,
        targetBucketName: String,
        targetRelativePath: String,
    ) {
        if (relocated.isEmpty()) return
        val now = System.currentTimeMillis()
        val byId = HashMap<Long, io.github.nanodaovo.shioridcim.android.engine.AndroidGalleryActions.RelocatedFileRecord>(relocated.size * 2)
        for (rec in relocated) {
            if (rec.oldPath.isNotBlank() && rec.oldPath != rec.newFile.absolutePath) {
                recentVanishedPaths[rec.oldPath] = now
            }
            recentVanishedPaths.remove(rec.newFile.absolutePath)
            byId[rec.originalId] = rec
        }
        val cleanRel = targetRelativePath.trim().trim('/') + "/"
        val resolvedBucketId = targetBucketId ?: cleanRel.lowercase().hashCode().toLong()

        _allMedia.value = _allMedia.value.map { item ->
            val rec = byId[item.id] ?: return@map item
            item.copy(
                filePath = rec.newFile.absolutePath,
                displayName = rec.newFile.name,
                relativePath = cleanRel,
                bucketId = resolvedBucketId,
                bucketDisplayName = targetBucketName,
            )
        }
    }

    /** 实时乐观更新单条媒体的收藏状态（标准 MediaStore 路线：系统写入成功时不重复双写 localFavoriteIds，仅降级回退时落盘） */
    fun applyFavoriteLocally(
        mediaId: Long,
        favorite: Boolean,
        persistToLocalFallback: Boolean = false,
    ) {
        _allMedia.value = _allMedia.value.map { item ->
            if (item.id == mediaId) item.copy(isFavorite = favorite) else item
        }
        updatePrefs { current ->
            val next = current.localFavoriteIds.toMutableSet()
            if (persistToLocalFallback) {
                if (favorite) next.add(mediaId) else next.remove(mediaId)
            } else {
                // Android 11+ 以 MediaStore.IS_FAVORITE 为唯一真相源，清理可能残留的旧本地冗余 ID
                next.remove(mediaId)
            }
            if (next == current.localFavoriteIds) current else current.copy(localFavoriteIds = next)
        }
    }

    /** 统一更新并持久化偏好设置 */
    fun updatePrefs(transform: (AndroidUserPrefs) -> AndroidUserPrefs) {
        val updated = transform(_prefs.value)
        _prefs.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            prefsStore.save(updated)
        }
    }

    /** 设置或清除某个相册的无损显示别名（绝不改动磁盘真实文件夹名！） */
    fun setAlbumAlias(bucketId: Long, alias: String) {
        val key = bucketId.toString()
        val clean = alias.trim()
        updatePrefs { current ->
            val nextAliases = current.albumAliases.toMutableMap()
            if (clean.isEmpty()) nextAliases.remove(key) else nextAliases[key] = clean
            current.copy(albumAliases = nextAliases)
        }
    }

    /** 置顶 / 取消置顶相册（若当前处于自定义拖拽顺序，也同步将其提至最前） */
    fun togglePinAlbum(bucketId: Long) {
        val key = bucketId.toString()
        updatePrefs { current ->
            val next = current.pinnedBucketIds.toMutableSet()
            val nowPinned = next.add(key)
            if (!nowPinned) next.remove(key)
            val nextOrder = if (current.customAlbumOrderIds.isNotEmpty() && nowPinned) {
                listOf(key) + current.customAlbumOrderIds.filter { it != key }
            } else {
                current.customAlbumOrderIds
            }
            current.copy(pinnedBucketIds = next, customAlbumOrderIds = nextOrder)
        }
    }

    /** 保存用户手动拖拽排好的相册顺序 */
    fun setCustomAlbumOrder(orderedBucketIds: List<Long>) {
        updatePrefs { it.copy(customAlbumOrderIds = orderedBucketIds.map { id -> id.toString() }) }
    }

    /** 一键排序：清除手动拖拽顺序，恢复默认按相册内图片数量从多到少排序 */
    fun resetAlbumOrderByCount() {
        updatePrefs { it.copy(customAlbumOrderIds = emptyList()) }
    }

    /** 隐藏 / 取消隐藏相册（用于屏蔽 App 杂图缓存目录） */
    fun toggleHideAlbum(bucketId: Long) {
        val key = bucketId.toString()
        updatePrefs { current ->
            val next = current.hiddenBucketIds.toMutableSet()
            if (!next.add(key)) next.remove(key)
            current.copy(hiddenBucketIds = next)
        }
    }

    /** 保存用户喜好的网格列数（3 / 4 / 5 / 6 / 8 列） */
    fun setGridColumns(columns: Int) {
        if (columns !in GalleryOrganizer.GRID_COLUMN_STEPS) return
        if (_prefs.value.gridColumns == columns) return
        updatePrefs { it.copy(gridColumns = columns) }
    }

    /** 保存用户选择的图库媒体排序模式（对齐小米相册 HyperOS 3 多种排序模式） */
    fun setGallerySortMode(mode: GallerySortMode) {
        if (_prefs.value.gallerySortMode == mode) return
        updatePrefs { it.copy(gallerySortMode = mode) }
    }
}
