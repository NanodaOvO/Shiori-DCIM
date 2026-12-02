package io.github.nanodaovo.shioridcim.android.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.nanodaovo.shioridcim.android.data.GallerySortMode
import io.github.nanodaovo.shioridcim.android.data.SmartCategory
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifTagCategory
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage

/**
 * ============================================================================
 * M4.2.2 Android 端完整四语本地化词典（简中 / 繁中 / English / 日本語）
 *
 * 与 `:shared` 的 [AppStrings]（`LocalStrings`）协同工作：
 * 通用术语（主题、语言、批量策略、方向、通用按钮等）优先复用 `LocalStrings`，
 * 移动端专属模块（极简图库、外部选图器、全屏看图器、离线批量修复、手机 EXIF、联机卡片等）由本词典统一驱动，
 * 实现设置页一键热切换语言，无需重启 Activity。
 * ============================================================================
 */
interface AndroidStrings {
    val language: AppLanguage
    // 底部 4 栏导航
    val tabGallery: String
    val tabExif: String
    val tabTimeMachine: String
    val tabSettings: String

    // 通用基础词汇与格式器
    val itemsUnit: String
    val columnsUnit: String
    val closeDesc: String
    val backDesc: String
    val refreshDesc: String
    val cancel: String
    val confirm: String
    val ok: String
    val clear: String
    val grantPermission: String
    val goToSettings: String
    val granted: String
    val unknown: String
    val closeNoticeDesc: String

    // 8 大常用分类
    val catAll: String
    val catCamera: String
    val catVideo: String
    val catFavorites: String
    val catScreenshots: String
    val catGif: String
    val catMotionPhoto: String
    val catTrash: String

    // 6 种图库排序模式
    val sortCaptureDescTitle: String
    val sortCaptureDescShort: String
    val sortCaptureDescSub: String
    val sortCaptureAscTitle: String
    val sortCaptureAscShort: String
    val sortCaptureAscSub: String
    val sortModifiedDescTitle: String
    val sortModifiedDescShort: String
    val sortModifiedDescSub: String
    val sortModifiedAscTitle: String
    val sortModifiedAscShort: String
    val sortModifiedAscSub: String
    val sortDateAddedDescTitle: String
    val sortDateAddedDescShort: String
    val sortDateAddedDescSub: String
    val sortNameAscTitle: String
    val sortNameAscShort: String
    val sortNameAscSub: String

    // 图库首页 / 顶栏 / 权限引导 / 提示条
    val albumsTab: String
    val allPhotosTab: String
    val oneClickSortBtn: String
    val sortedByCountToast: String
    val exitReorderDesc: String
    val albumReorderModeDesc: String
    val sortModeDesc: String
    val cancelSelectionDesc: String
    val selectedCountFormat: String // e.g. "已选 %d 项"
    val selectAllDesc: String
    val deselectAllDesc: String
    val moreActionsDesc: String
    val backToAlbumsDesc: String
    val actionShare: String
    val actionAddTo: String
    val actionFavorite: String
    val actionUnfavorite: String
    val actionRepairTimestamp: String
    val actionExifEdit: String
    val actionDelete: String
    val actionRestoreToAlbum: String
    val actionPermanentDelete: String
    val toastFavSingleAdded: String
    val toastFavSingleRemoved: String
    val toastFavBatchAdded: String // %d
    val toastFavBatchRemoved: String // %d
    val toastLocalFavSingleAdded: String
    val toastLocalFavBatchAdded: String // %d
    val toastMovedToTrash: String // %d
    val toastRestoredFromTrash: String // %d
    val toastPermanentlyDeleted: String // %d
    val bgJobRunningPrefix: String
    val trashNoticeBanner: String
    val readOnlyBannerText: String
    val loadingGalleryHint: String
    val emptyCategoryHint: String
    val motionBadgeShort: String
    val onboardingTitle: String
    val onboardingDesc: String
    val onboardingBullets: String
    val onboardingAllFilesBtn: String
    val onboardingReadOnlyBtn: String
    val fallbackDeleteTitle: String // %d
    val fallbackDeleteBody: String
    val fallbackDeleteConfirmBtn: String
    val fallbackDeletedToast: String // %d

    // 相册首页（AlbumsHomeSection）
    val commonCategoriesTitle: String
    val swipeHorizontalHint: String
    val reorderAlbumsTitle: String // %d
    val albumsSectionTitle: String // %d
    val reorderAlbumsHint: String
    val albumsLongPressHint: String
    val collapseHiddenBtn: String // %d
    val hiddenCountBtn: String // %d
    val badgePinned: String
    val badgeHidden: String
    val dragToReorderDesc: String
    val albumRealDirPrefix: String
    val albumRenameAliasAction: String
    val albumRestoreRealNameAction: String // %s
    val albumUnpinAction: String
    val albumPinAction: String
    val albumUnhideAction: String
    val albumHideAction: String
    val renameAliasDialogTitle: String
    val renameAliasDialogBody: String // %s
    val renameAliasFieldLabel: String

    // 添加到相册抽屉（AddToAlbumSheet）
    val addToAlbumTitle: String // %d
    val newAlbumBtn: String
    val moveToAlbumPill: String
    val copyToAlbumPill: String
    val transferNeedPermission: String
    val movingFilesProgress: String
    val copyingFilesProgress: String
    val movedResultToast: String // %1$d, %2$s
    val copiedResultToast: String // %1$d, %2$s
    val transferFailedSuffix: String // %d
    val newAlbumDialogTitle: String
    val newAlbumDialogBodyMove: String
    val newAlbumDialogBodyCopy: String
    val newAlbumNameLabel: String
    val createAndAddBtn: String

    // 全屏看图器（FullScreenMediaViewer）
    val viewerSelectedOrder: String // %d
    val viewerSelectBtn: String
    val metadataDetailsTitle: String
    val viewerMotionPhotoWarning: String
    val viewerHeicReadOnlyHint: String
    val openInExifPageBtn: String

    // 外部选图器（MediaPickerActivity）
    val pickerAllTab: String // %d
    val pickerNeedReadPermission: String
    val pickerGrantReadBtn: String
    val pickerGrantAllFilesBtn: String
    val pickerEmptyHint: String
    val pickerSelectedSummary: String // %d
    val pickerPinchHint: String
    val pickerConfirmBtn: String // %d

    // 离线批量修复抽屉（BatchRepairSheet）
    val batchSheetTitle: String // %d
    val batchInspectingHint: String
    val batchInspectSummary: String // %1$d anomalies, %2$d actionable
    val batchFgRunning: String // %1$d, %2$d
    val batchCloudSafetyHint: String
    val batchDiffPreviewHeader: String // %1$d, %2$d
    val batchNoEmbeddedPrefix: String
    val batchKeepOriginalTime: String
    val batchShowMoreBtn: String // %1$d, %2$d
    val batchCollapseBtn: String
    val batchNeedAllFilesBtn: String
    val batchFgWritingBtn: String // %1$d, %2$d
    val batchExecuteBtn: String // %d
    val offsetMinus8h: String
    val offsetMinus1h: String
    val offsetPlus1h: String
    val offsetPlus8h: String

    // 地图选点弹窗（AndroidMapPickerDialog）
    val mapDialogTitle: String
    val mapDialogSubtitle: String
    val mapCloseDesc: String
    val mapGaodeLabel: String
    val mapTapPrompt: String
    val mapConfirmBtn: String
    val mapHintGcj02: String
    val mapHintWgs84: String

    // 单文件 EXIF 编辑页（AndroidExifEditorTab）
    val exifSubModeQuick: String
    val exifSubModeAllTags: String
    val exifEmptyTitle: String
    val exifEmptyBody: String
    val exifPickFromGalleryBtn: String
    val exifBadgeFullEditable: String // %s ext
    val exifBadgeVideoEditable: String // %s ext
    val exifBadgeMotionReadOnly: String
    val exifBadgeHeicReadOnly: String
    val exifBadgeUnsupported: String // %s ext
    val exifWarnMotionPhoto: String
    val exifWarnHeic: String
    val exifWarnNoAllFiles: String
    val exifErrGpsRange: String
    val exifErrGpsIncomplete: String
    val exifMapPickedMsg: String // %s provider
    val exifSectionTime: String
    val exifCaptureTimeLabel: String
    val exifSetNowBtn: String
    val exifUseMtimeBtn: String
    val exifClearTimeBtn: String
    val exifTzOffsetLabel: String
    val exifSyncMtimeLabel: String
    val exifOrigMtimePrefix: String
    val exifSectionLocation: String
    val exifLatLabel: String
    val exifLngLabel: String
    val exifAltLabel: String
    val exifMapPickBtn: String
    val exifClearGpsBtn: String
    val exifGpsClearPending: String
    val exifSectionDevice: String
    val exifMakeLabel: String
    val exifModelLabel: String
    val exifLensMakeLabel: String
    val exifLensModelLabel: String
    val exifSoftwareLabel: String
    val exifOrientationLabel: String
    val exifSectionAuthor: String
    val exifArtistLabel: String
    val exifCopyrightLabel: String
    val exifDescLabel: String
    val exifCommentLabel: String
    val exifAllTagsTitle: String
    val exifAllTagsSearchLabel: String
    val exifPendingOverridesHint: String // %d
    val exifNoTagMatches: String
    val exifTagWillClear: String
    val exifTagEdited: String
    val exifTagEdit: String
    val exifResetBtn: String
    val exifSavingBtn: String
    val exifSaveWithUndoBtn: String
    val exifScrubVideoBtn: String
    val exifScrubPhotoBtn: String
    val exifEditTagDialogTitle: String // %s
    val exifEditTagKeyHint: String // %s
    val exifEditTagValueLabel: String
    val exifStageChangeBtn: String
    val exifScrubDialogTitle: String
    val exifScrubDialogVideoBody: String
    val exifScrubDialogPhotoBody: String
    val exifScrubAlsoTimeCheck: String
    val exifScrubConfirmBtn: String
    val exifCatAll: String
    val exifCatTime: String
    val exifCatLocation: String
    val exifCatCamera: String
    val exifCatAuthor: String
    val exifCatOther: String

    // 时光机页（AndroidTimeMachineTab）
    val tmRefreshDesc: String
    val tmClearDesc: String
    val tmSummaryCount: String // %d
    val tmEmptyTitle: String
    val tmEmptyBody: String
    val tmRestoredTag: String
    val tmRestoredBtn: String
    val tmRestoreBtn: String
    val tmExifEditEntry: String // %s
    val tmMoreTagsSuffix: String // %d
    val tmMoreFilesFormat: String // %d
    val tmClearDialogTitle: String
    val tmClearDialogBody: String // %d
    val tmClearConfirmBtn: String

    // 设置页（AndroidSettingsScreen）
    val settingsLangCardTitle: String
    val settingsBridgeCardTitle: String
    val settingsBridgeRunning: String // %d port
    val settingsBridgeStartTitle: String
    val settingsBridgeDesc: String
    val settingsBridgeErrorPrefix: String
    val settingsBridgeUsbHint: String
    val settingsBridgeNoLanIp: String
    val settingsBridgeWifiLabel: String
    val settingsBridgePinLabel: String
    val settingsBridgeRefreshPinBtn: String
    val settingsBridgeClientsCount: String // %d
    val settingsBridgeRemoteRunning: String // %1$s, %2$d, %3$d
    val settingsThumbCardTitle: String
    val settingsThumbStats: String // %1$d, %2$d, %3$s
    val settingsThumbDesc: String
    val settingsThumbPreWarmRunning: String // %1$d, %2$d, %3$d
    val settingsThumbPreWarmDone: String // %1$d, %2$d
    val settingsThumbStopBtn: String
    val settingsThumbStartBtn: String
    val settingsThumbClearBtn: String
    val settingsGalleryCardTitle: String
    val settingsGridColsTitle: String
    val settingsMotionBadgeTitle: String
    val settingsMotionBadgeSub: String
    val settingsRealPathTitle: String
    val settingsRealPathSub: String
    val settingsShowHiddenTitle: String
    val settingsShowHiddenSub: String
    val settingsAppearanceCardTitle: String
    val settingsThemeModeTitle: String
    val settingsSeedColorTitle: String
    val settingsColorPickerBtn: String
    val settingsPermCardTitle: String
    val settingsPermAllFiles: String
    val settingsPermMediaLoc: String
    val settingsPermNotify: String
    val settingsPickerGuideCardTitle: String
    val settingsPickerGuideBody: String
    val settingsAboutCardTitle: String
    val settingsAboutEdition: String
    val settingsAboutBody: String
}

private object AndroidStringsZhCn : AndroidStrings {
    override val language = AppLanguage.ZH_CN
    override val tabGallery = "图库"
    override val tabExif = "EXIF 编辑"
    override val tabTimeMachine = "时光机"
    override val tabSettings = "设置"
    override val itemsUnit = "项"
    override val columnsUnit = "列"
    override val closeDesc = "关闭"
    override val backDesc = "返回"
    override val refreshDesc = "刷新"
    override val cancel = "取消"
    override val confirm = "确定"
    override val ok = "确定"
    override val clear = "清空"
    override val grantPermission = "授权"
    override val goToSettings = "去设置"
    override val granted = "已授权"
    override val unknown = "未知"
    override val closeNoticeDesc = "关闭提示"
    override val catAll = "全部照片"
    override val catCamera = "相机"
    override val catVideo = "视频"
    override val catFavorites = "收藏"
    override val catScreenshots = "截屏录屏"
    override val catGif = "GIF 动图"
    override val catMotionPhoto = "动态照片"
    override val catTrash = "最近删除"
    override val sortCaptureDescTitle = "拍摄时间（新 → 旧）"
    override val sortCaptureDescShort = "拍摄降序"
    override val sortCaptureDescSub = "内嵌拍摄时间优先，缺失时回退文件修改时间"
    override val sortCaptureAscTitle = "拍摄时间（旧 → 新）"
    override val sortCaptureAscShort = "拍摄升序"
    override val sortCaptureAscSub = "按拍摄时间由旧到新排列，老照片排在最前"
    override val sortModifiedDescTitle = "添加 / 修改时间（新 → 旧）"
    override val sortModifiedDescShort = "添加降序"
    override val sortModifiedDescSub = "按文件修改时间 (mtime) 降序排列"
    override val sortModifiedAscTitle = "添加 / 修改时间（旧 → 新）"
    override val sortModifiedAscShort = "添加升序"
    override val sortModifiedAscSub = "按文件修改时间 (mtime) 升序排列"
    override val sortDateAddedDescTitle = "系统入库时间（新 → 旧）"
    override val sortDateAddedDescShort = "入库降序"
    override val sortDateAddedDescSub = "按 Android MediaStore 入库顺序 (DATE_ADDED) 降序"
    override val sortNameAscTitle = "文件名（A → Z）"
    override val sortNameAscShort = "名称正序"
    override val sortNameAscSub = "按文件名升序排列，便于核对连拍与锚点序号"
    override val albumsTab = "相册"
    override val allPhotosTab = "全部照片"
    override val oneClickSortBtn = "一键排序"
    override val sortedByCountToast = "已按图片数量一键排序"
    override val exitReorderDesc = "退出排序模式"
    override val albumReorderModeDesc = "相册排序模式"
    override val sortModeDesc = "排序模式"
    override val cancelSelectionDesc = "取消多选"
    override val selectedCountFormat = "已选 %d 项"
    override val selectAllDesc = "全选"
    override val deselectAllDesc = "全不选"
    override val moreActionsDesc = "更多操作"
    override val backToAlbumsDesc = "返回相册"
    override val actionShare = "分享"
    override val actionAddTo = "添加到"
    override val actionFavorite = "收藏"
    override val actionUnfavorite = "取消收藏"
    override val actionRepairTimestamp = "时间戳修复"
    override val actionExifEdit = "EXIF 编辑"
    override val actionDelete = "删除"
    override val actionRestoreToAlbum = "还原到原相册"
    override val actionPermanentDelete = "彻底删除"
    override val toastFavSingleAdded = "已加入收藏"
    override val toastFavSingleRemoved = "已取消收藏"
    override val toastFavBatchAdded = "已收藏 %d 项"
    override val toastFavBatchRemoved = "已取消收藏 %d 项"
    override val toastLocalFavSingleAdded = "已加入本地收藏"
    override val toastLocalFavBatchAdded = "已本地收藏 %d 项"
    override val toastMovedToTrash = "已将 %d 项移入「最近删除」（保留 30 天）"
    override val toastRestoredFromTrash = "已从最近删除还原 %d 项"
    override val toastPermanentlyDeleted = "已彻底删除 %d 项"
    override val bgJobRunningPrefix = "后台执行中："
    override val trashNoticeBanner = "Android 系统标准 30 天回收站（与自带相册私有回收站独立）· 到期自动清理，长按可还原或彻底删除"
    override val readOnlyBannerText = "只读浏览模式 · 授予「所有文件访问」可原地修改时间与移动相册"
    override val loadingGalleryHint = "正在极速加载相册索引..."
    override val emptyCategoryHint = "当前分类下暂无媒体文件"
    override val motionBadgeShort = "动态"
    override val onboardingTitle = "欢迎使用 Shiori DCIM"
    override val onboardingDesc = "为了能极速浏览上万张大相册、作为外部选图器，并在手机端本地 10ms 原位修复视频时间与 EXIF，请先授予存储访问权限："
    override val onboardingBullets = "• 所有文件访问权限（推荐）：支持原地修改视频字节、相册移动与精确还原 mtime。\n• 只读相册权限：暂不修改文件，仅用于极速浏览与给外部 App 选原图。"
    override val onboardingAllFilesBtn = "授予「所有文件访问」权限（推荐）"
    override val onboardingReadOnlyBtn = "仅以只读相册权限体验"
    override val fallbackDeleteTitle = "确认删除 %d 项？"
    override val fallbackDeleteBody = "当前系统版本不支持系统 30 天回收站 API，将直接永久删除所选文件。"
    override val fallbackDeleteConfirmBtn = "确认删除"
    override val fallbackDeletedToast = "已删除 %d 项"
    override val commonCategoriesTitle = "常用分类"
    override val swipeHorizontalHint = "左右滑动查看更多 →"
    override val reorderAlbumsTitle = "调整相册顺序 (%d)"
    override val albumsSectionTitle = "相册 (%d)"
    override val reorderAlbumsHint = "长按任意相册并拖动即可排序；再点右上角图标退出"
    override val albumsLongPressHint = "长按相册可无损改名、置顶或隐藏（不破坏磁盘真实目录）"
    override val collapseHiddenBtn = "收起隐藏(%d)"
    override val hiddenCountBtn = "已隐藏(%d)"
    override val badgePinned = "置顶"
    override val badgeHidden = "已隐藏"
    override val dragToReorderDesc = "拖动排序"
    override val albumRealDirPrefix = "真实目录："
    override val albumRenameAliasAction = "重命名显示别名（不改动磁盘真实目录）"
    override val albumRestoreRealNameAction = "恢复真实目录名（%s）"
    override val albumUnpinAction = "取消置顶"
    override val albumPinAction = "置顶到相册最前"
    override val albumUnhideAction = "取消隐藏此相册"
    override val albumHideAction = "隐藏此相册（防杂图干扰）"
    override val renameAliasDialogTitle = "设置相册显示别名"
    override val renameAliasDialogBody = "仅在 Shiori DCIM 内按你的习惯显示名称，绝不修改磁盘目录「%s」，防止第三方 App 存图断链。"
    override val renameAliasFieldLabel = "自定义名称（留空则恢复原名）"
    override val addToAlbumTitle = "添加到相册 (%d 项)"
    override val newAlbumBtn = "+ 新建相册"
    override val moveToAlbumPill = "移动到相册"
    override val copyToAlbumPill = "复制到相册"
    override val transferNeedPermission = "跨目录移动/复制需要「所有文件访问权限」"
    override val movingFilesProgress = "正在安全移动文件..."
    override val copyingFilesProgress = "正在复制文件..."
    override val movedResultToast = "已移动 %1\$d 项至「%2\$s」"
    override val copiedResultToast = "已复制 %1\$d 项至「%2\$s」"
    override val transferFailedSuffix = "（失败 %d 项）"
    override val newAlbumDialogTitle = "新建相册文件夹"
    override val newAlbumDialogBodyMove = "将在手机 Pictures/ 目录下创建真实相册文件夹，并把选中文件直接移动进去。"
    override val newAlbumDialogBodyCopy = "将在手机 Pictures/ 目录下创建真实相册文件夹，并把选中文件直接复制进去。"
    override val newAlbumNameLabel = "新相册名称"
    override val createAndAddBtn = "创建并添加"
    override val viewerSelectedOrder = "已选 #%d"
    override val viewerSelectBtn = "选择"
    override val metadataDetailsTitle = "元数据详情"
    override val viewerMotionPhotoWarning = "检测到动态照片（含尾部 MP4 视频流）：直接用手机 ExifInterface 覆盖可能截断视频，建议仅查看或在电脑端重合成。"
    override val viewerHeicReadOnlyHint = "HEIC 格式受 Android 官方 ExifInterface 限制仅支持读取，如需改写 EXIF 请在电脑端或联机完成。"
    override val openInExifPageBtn = "在「EXIF 编辑」页打开此文件"
    override val pickerAllTab = "全部 (%d)"
    override val pickerNeedReadPermission = "请先授予相册读取权限以选择原图"
    override val pickerGrantReadBtn = "授予相册读取权限"
    override val pickerGrantAllFilesBtn = "授予所有文件访问权限"
    override val pickerEmptyHint = "点角标或长按滑动多选 · 点画面预览大图"
    override val pickerSelectedSummary = "已选 %d 项（原图直发）"
    override val pickerPinchHint = "双指捏合可实时缩放 3~8 列"
    override val pickerConfirmBtn = "确认 (%d)"
    override val batchSheetTitle = "离线批量修复 (%d 项)"
    override val batchInspectingHint = "正在读取内嵌拍摄时间与 GPS..."
    override val batchInspectSummary = "体检异常 %1\$d 项 · 预计修改 %2\$d 项"
    override val batchFgRunning = "前台服务执行中：%1\$d / %2\$d（可安全切后台）"
    override val batchCloudSafetyHint = "提示：若开启了云相册同步，建议先选 2~3 项小范围试跑确认无重复上传后再批量执行；视频纯改时间走 10ms 原位引擎，写 GPS 自动无损重封装。"
    override val batchDiffPreviewHeader = "修改前 Diff 预览（已展示 %1\$d / %2\$d）"
    override val batchNoEmbeddedPrefix = "无内嵌"
    override val batchKeepOriginalTime = "保持原时间"
    override val batchShowMoreBtn = "展示更多（下 %1\$d 条，剩余 %2\$d 条）"
    override val batchCollapseBtn = "收起"
    override val batchNeedAllFilesBtn = "请先授予「所有文件访问权限」再写入修改"
    override val batchFgWritingBtn = "前台服务写入中 (%1\$d/%2\$d)..."
    override val batchExecuteBtn = "确认执行修改 (%d)"
    override val offsetMinus8h = "-8小时"
    override val offsetMinus1h = "-1小时"
    override val offsetPlus1h = "+1小时"
    override val offsetPlus8h = "+8小时"
    override val mapDialogTitle = "地图选点（自动写入标准 WGS-84）"
    override val mapDialogSubtitle = "点选地图任意位置后点击底部「确认此地点」即可回传坐标"
    override val mapCloseDesc = "关闭地图"
    override val mapGaodeLabel = "高德地图"
    override val mapTapPrompt = "点击地图任意位置标定坐标"
    override val mapConfirmBtn = "确认此地点"
    override val mapHintGcj02 = "（回传自动反算 WGS-84）"
    override val mapHintWgs84 = "（国际标准 WGS-84）"
    override val exifSubModeQuick = "快捷编辑"
    override val exifSubModeAllTags = "全量标签"
    override val exifEmptyTitle = "尚未选择文件"
    override val exifEmptyBody = "在「图库」中点开任意照片或视频，点击右下角「更多」→「EXIF 编辑」，或点击右上角详情图标 (i) 并选择「在 EXIF 编辑页打开此文件」，即可在此逐项编辑时间、GPS、相机设备、作者备注或一键隐私脱敏。"
    override val exifPickFromGalleryBtn = "前往图库选择照片 / 视频"
    override val exifBadgeFullEditable = "可完整原位编辑 EXIF (%s)"
    override val exifBadgeVideoEditable = "视频支持 10ms 改时间 & 无损写/清 GPS (%s)"
    override val exifBadgeMotionReadOnly = "动态照片（防截断保护 · 仅改 mtime）"
    override val exifBadgeHeicReadOnly = "HEIC 只读查看（可改 mtime）"
    override val exifBadgeUnsupported = "仅查看 (%s)"
    override val exifWarnMotionPhoto = "检测到动态照片（含尾部 MP4 视频流）：为防止 ExifInterface 重写头部截断尾部动态视频，已锁定内嵌 EXIF 写入，仅允许同步文件时间或到电脑端重合成。"
    override val exifWarnHeic = "Android 官方 ExifInterface 暂不支持回写 HEIC 容器，当前可完整检视全部标签，改写请通过电脑端处理。"
    override val exifWarnNoAllFiles = "当前为只读模式，授予「所有文件访问权限」后即可原地保存修改。"
    override val exifErrGpsRange = "GPS 经纬度超出合法范围（纬度 -90~90，经度 -180~180）"
    override val exifErrGpsIncomplete = "请同时填写合法的纬度与经度，或直接点击「地图选点」"
    override val exifMapPickedMsg = "已从 %s 拾取 WGS-84 坐标，点「保存修改」写盘"
    override val exifSectionTime = "拍摄时间与时区"
    override val exifCaptureTimeLabel = "拍摄时间（YYYY-MM-DD HH:mm:ss）"
    override val exifSetNowBtn = "设为当前时间"
    override val exifUseMtimeBtn = "用修改时间 (mtime)"
    override val exifClearTimeBtn = "清空拍摄时间"
    override val exifTzOffsetLabel = "时区偏移（如 +08:00 / +09:00）"
    override val exifSyncMtimeLabel = "同步更新文件修改时间 (mtime)"
    override val exifOrigMtimePrefix = "原 mtime："
    override val exifSectionLocation = "拍摄地点（标准 WGS-84 GPS）"
    override val exifLatLabel = "纬度 (Lat)"
    override val exifLngLabel = "经度 (Lng)"
    override val exifAltLabel = "海拔高度（米，可选）"
    override val exifMapPickBtn = "地图选点"
    override val exifClearGpsBtn = "清除 GPS"
    override val exifGpsClearPending = "已标记清除 GPS，点击下方「保存修改」生效。"
    override val exifSectionDevice = "拍摄设备与方向"
    override val exifMakeLabel = "品牌 (Make)"
    override val exifModelLabel = "型号 (Model)"
    override val exifLensMakeLabel = "镜头品牌"
    override val exifLensModelLabel = "镜头型号"
    override val exifSoftwareLabel = "处理软件 (Software)"
    override val exifOrientationLabel = "画面方向 (Orientation)"
    override val exifSectionAuthor = "作者、版权与备注"
    override val exifArtistLabel = "作者 (Artist)"
    override val exifCopyrightLabel = "版权 (Copyright)"
    override val exifDescLabel = "图片描述 (ImageDescription)"
    override val exifCommentLabel = "用户备注 (UserComment)"
    override val exifAllTagsTitle = "全量元数据标签检视与搜索"
    override val exifAllTagsSearchLabel = "搜索标签名、EXIF 键或数值..."
    override val exifPendingOverridesHint = "待保存的单项标签改动：%d 项（点下方「保存修改」写盘）"
    override val exifNoTagMatches = "未找到匹配的元数据标签"
    override val exifTagWillClear = "（将被清除）"
    override val exifTagEdited = "已改"
    override val exifTagEdit = "编辑"
    override val exifResetBtn = "重置"
    override val exifSavingBtn = "正在安全写入..."
    override val exifSaveWithUndoBtn = "保存修改（自动留存时光机）"
    override val exifScrubVideoBtn = "一键隐私脱敏（无损清除视频 GPS 定位）"
    override val exifScrubPhotoBtn = "一键隐私脱敏（清除 GPS / 型号 / 序列号 / 厂商 MakerNote）"
    override val exifEditTagDialogTitle = "编辑标签：%s"
    override val exifEditTagKeyHint = "标准 EXIF 键名：%s（留空并确定可清除该标签）"
    override val exifEditTagValueLabel = "标签值"
    override val exifStageChangeBtn = "暂存改动"
    override val exifScrubDialogTitle = "确认一键隐私脱敏？"
    override val exifScrubDialogVideoBody = "将通过无损重封装彻底移除视频中的 GPS 定位信息（保持原画质与原时长），同时在「时光机」留存恢复快照。"
    override val exifScrubDialogPhotoBody = "将清除该照片的 GPS 经纬度/海拔/朝向/定位误差、相机品牌与型号（含拍摄主机）、镜头与机身序列号、处理软件、作者备注以及厂商私有块（MakerNote），常规标签会在「时光机」留存快照供随时还原。"
    override val exifScrubAlsoTimeCheck = "同时清除拍摄时间（默认不勾选，保持相册时间序）"
    override val exifScrubConfirmBtn = "立即脱敏"
    override val exifCatAll = "全部"
    override val exifCatTime = "时间"
    override val exifCatLocation = "地点"
    override val exifCatCamera = "设备与光学"
    override val exifCatAuthor = "作者与备注"
    override val exifCatOther = "文件与图像"
    override val tmRefreshDesc = "刷新快照"
    override val tmClearDesc = "清空历史"
    override val tmSummaryCount = "共 %d 批本机修改快照（随时可无损还原）"
    override val tmEmptyTitle = "暂无修改记录"
    override val tmEmptyBody = "在「图库」中执行时间戳修复，或在「EXIF 编辑」中精修元数据与隐私脱敏后，修改前的拍摄时间、GPS、EXIF 标签与修改日期快照会自动保存在这里，支持一键无损回滚。"
    override val tmRestoredTag = "  [已还原]"
    override val tmRestoredBtn = "已还原"
    override val tmRestoreBtn = "一键还原"
    override val tmExifEditEntry = "编辑 EXIF (%s)"
    override val tmMoreTagsSuffix = " 等 %d 项"
    override val tmMoreFilesFormat = "... 另有 %d 个文件"
    override val tmClearDialogTitle = "清空时光机历史？"
    override val tmClearDialogBody = "将清除全部 %d 批修改前快照记录（不会影响已修改的照片/视频文件，但清空后无法再一键还原）。"
    override val tmClearConfirmBtn = "确认清空"
    override val settingsLangCardTitle = "界面语言 / Language"
    override val settingsBridgeCardTitle = "电脑联机协同（USB / Wi-Fi）"
    override val settingsBridgeRunning = "联机服务运行中（端口 %d）"
    override val settingsBridgeStartTitle = "启动手机端 Ktor 联机服务"
    override val settingsBridgeDesc = "开启后可在 Windows 电脑端「手机联机」页大屏浏览本机相册、10ms 原位改时间与保时间戳直推导入"
    override val settingsBridgeErrorPrefix = "异常："
    override val settingsBridgeUsbHint = "• USB 直连：插线并在电脑端点击「USB 一键直连」（免配对码自动 adb forward）"
    override val settingsBridgeNoLanIp = "未检测到 Wi-Fi 局域网 IP"
    override val settingsBridgeWifiLabel = "• Wi-Fi 地址："
    override val settingsBridgePinLabel = "• 6 位配对码："
    override val settingsBridgeRefreshPinBtn = "刷新配对码"
    override val settingsBridgeClientsCount = "已连接电脑端：%d 台"
    override val settingsBridgeRemoteRunning = "远程执行中：%1\$s (%2\$d/%3\$d)"
    override val settingsThumbCardTitle = "缩略图高速缓存（视频与大图秒开引擎）"
    override val settingsThumbStats = "已持久缓存 %1\$d / %2\$d 张 · 占用 %3\$s"
    override val settingsThumbDesc = "日常浏览与划过的照片/视频会自动写入 64 分片极小缓存（每张仅 ~4 KB）；你也可以点下方按钮在空闲时把全部图库一次性提前缩略好，此后拖滑全盘零等待！"
    override val settingsThumbPreWarmRunning = "正在后台预热：%1\$d / %2\$d（本次新生成 %3\$d 张）"
    override val settingsThumbPreWarmDone = "✓ 已完成全部 %1\$d 项缩略图检查（本次新生成 %2\$d 张）"
    override val settingsThumbStopBtn = "停止预热"
    override val settingsThumbStartBtn = "后台预生成全部缩略图"
    override val settingsThumbClearBtn = "清空缓存"
    override val settingsGalleryCardTitle = "相册与选图器偏好"
    override val settingsGridColsTitle = "默认网格列数（支持双指捏合实时缩放）"
    override val settingsMotionBadgeTitle = "显示动态照片角标"
    override val settingsMotionBadgeSub = "默认开启；在缩略图左下角标出动态照片 (Motion Photo) 徽标"
    override val settingsRealPathTitle = "相册卡片显示真实目录路径"
    override val settingsRealPathSub = "自定义相册别名后仍以极小灰字保留原始磁盘目录对照"
    override val settingsShowHiddenTitle = "显示已隐藏的相册目录"
    override val settingsShowHiddenSub = "长按任意相册可单独隐藏或取消隐藏"
    override val settingsAppearanceCardTitle = "主题外观"
    override val settingsThemeModeTitle = "明暗模式"
    override val settingsSeedColorTitle = "主题颜色"
    override val settingsColorPickerBtn = "调色盘选色"
    override val settingsPermCardTitle = "存储与相册权限状态"
    override val settingsPermAllFiles = "所有文件访问权限（原地修改必需）"
    override val settingsPermMediaLoc = "读取原图真实 GPS（防系统抹除坐标）"
    override val settingsPermNotify = "通知权限（后台批量任务进度保活）"
    override val settingsPickerGuideCardTitle = "外部选图器用法"
    override val settingsPickerGuideBody = "本应用已注册为 Android 系统外部选图器。在外部应用选原图时，点击「使用其它应用打开...」→ 选择「Shiori DCIM」，即可在上万张图库中享受 3~8 列双指缩放、年份快速滑块与浮动日期精准找老图！"
    override val settingsAboutCardTitle = "关于 Shiori DCIM"
    override val settingsAboutEdition = "Android 独立版"
    override val settingsAboutBody = "零重型外部引擎 · 系统原生缩略图管线 + 64 分片持久缓存 + 内置 Media3 ExoPlayer 视频播放器 + 10ms MP4 原位引擎 + Jetpack ExifInterface。"
}

private object AndroidStringsZhTw : AndroidStrings {
    override val language = AppLanguage.ZH_TW
    override val tabGallery = "圖庫"
    override val tabExif = "EXIF 編輯"
    override val tabTimeMachine = "時光機"
    override val tabSettings = "設定"
    override val itemsUnit = "項"
    override val columnsUnit = "欄"
    override val closeDesc = "關閉"
    override val backDesc = "返回"
    override val refreshDesc = "重新整理"
    override val cancel = "取消"
    override val confirm = "確定"
    override val ok = "確定"
    override val clear = "清空"
    override val grantPermission = "授權"
    override val goToSettings = "前往設定"
    override val granted = "已授權"
    override val unknown = "未知"
    override val closeNoticeDesc = "關閉提示"
    override val catAll = "全部相片"
    override val catCamera = "相機"
    override val catVideo = "影片"
    override val catFavorites = "收藏"
    override val catScreenshots = "截圖錄影"
    override val catGif = "GIF 動圖"
    override val catMotionPhoto = "動態相片"
    override val catTrash = "最近刪除"
    override val sortCaptureDescTitle = "拍攝時間（新 → 舊）"
    override val sortCaptureDescShort = "拍攝降冪"
    override val sortCaptureDescSub = "內嵌拍攝時間優先，缺失時回退檔案修改時間"
    override val sortCaptureAscTitle = "拍攝時間（舊 → 新）"
    override val sortCaptureAscShort = "拍攝升冪"
    override val sortCaptureAscSub = "依拍攝時間由舊到新排列，老相片排在最前"
    override val sortModifiedDescTitle = "加入 / 修改時間（新 → 舊）"
    override val sortModifiedDescShort = "修改降冪"
    override val sortModifiedDescSub = "依檔案修改時間 (mtime) 降冪排列"
    override val sortModifiedAscTitle = "加入 / 修改時間（舊 → 新）"
    override val sortModifiedAscShort = "修改升冪"
    override val sortModifiedAscSub = "依檔案修改時間 (mtime) 升冪排列"
    override val sortDateAddedDescTitle = "系統入庫時間（新 → 舊）"
    override val sortDateAddedDescShort = "入庫降冪"
    override val sortDateAddedDescSub = "依 Android MediaStore 入庫順序 (DATE_ADDED) 降冪"
    override val sortNameAscTitle = "檔名（A → Z）"
    override val sortNameAscShort = "名稱正序"
    override val sortNameAscSub = "依檔名升冪排列，便於核對連拍與錨點序號"
    override val albumsTab = "相簿"
    override val allPhotosTab = "全部相片"
    override val oneClickSortBtn = "一鍵排序"
    override val sortedByCountToast = "已依媒體數量一鍵排序"
    override val exitReorderDesc = "退出排序模式"
    override val albumReorderModeDesc = "相簿排序模式"
    override val sortModeDesc = "排序模式"
    override val cancelSelectionDesc = "取消多選"
    override val selectedCountFormat = "已選 %d 項"
    override val selectAllDesc = "全選"
    override val deselectAllDesc = "全不選"
    override val moreActionsDesc = "更多操作"
    override val backToAlbumsDesc = "返回相簿"
    override val actionShare = "分享"
    override val actionAddTo = "加入到"
    override val actionFavorite = "收藏"
    override val actionUnfavorite = "取消收藏"
    override val actionRepairTimestamp = "時間戳修復"
    override val actionExifEdit = "EXIF 編輯"
    override val actionDelete = "刪除"
    override val actionRestoreToAlbum = "還原到原相簿"
    override val actionPermanentDelete = "徹底刪除"
    override val toastFavSingleAdded = "已加入收藏"
    override val toastFavSingleRemoved = "已取消收藏"
    override val toastFavBatchAdded = "已收藏 %d 項"
    override val toastFavBatchRemoved = "已取消收藏 %d 項"
    override val toastLocalFavSingleAdded = "已加入本機收藏"
    override val toastLocalFavBatchAdded = "已本機收藏 %d 項"
    override val toastMovedToTrash = "已將 %d 項移入「最近刪除」（保留 30 天）"
    override val toastRestoredFromTrash = "已從最近刪除還原 %d 項"
    override val toastPermanentlyDeleted = "已徹底刪除 %d 項"
    override val bgJobRunningPrefix = "背景執行中："
    override val trashNoticeBanner = "Android 系統標準 30 天資源回收桶（與內建相簿私有回收桶獨立）· 到期自動清理，長按可還原或徹底刪除"
    override val readOnlyBannerText = "唯讀瀏覽模式 · 授予「所有檔案存取」可原地修改時間與移動相簿"
    override val loadingGalleryHint = "正在極速載入相簿索引..."
    override val emptyCategoryHint = "目前分類下暫無媒體檔案"
    override val motionBadgeShort = "動態"
    override val onboardingTitle = "歡迎使用 Shiori DCIM"
    override val onboardingDesc = "為了極速瀏覽上萬張大相簿、作為外部選圖器，並在手機本機 10ms 原位修復影片時間與 EXIF，請先授予儲存存取權限："
    override val onboardingBullets = "• 所有檔案存取權限（推薦）：支援原地修改影片位元組、相簿移動與精確還原 mtime。\n• 唯讀相簿權限：暫不修改檔案，僅用於極速瀏覽與給外部 App 選原圖。"
    override val onboardingAllFilesBtn = "授予「所有檔案存取」權限（推薦）"
    override val onboardingReadOnlyBtn = "僅以唯讀相簿權限體驗"
    override val fallbackDeleteTitle = "確認刪除 %d 項？"
    override val fallbackDeleteBody = "目前系統版本不支援系統 30 天資源回收桶 API，將直接永久刪除所選檔案。"
    override val fallbackDeleteConfirmBtn = "確認刪除"
    override val fallbackDeletedToast = "已刪除 %d 項"
    override val commonCategoriesTitle = "常用分類"
    override val swipeHorizontalHint = "左右滑動檢視更多 →"
    override val reorderAlbumsTitle = "調整相簿順序 (%d)"
    override val albumsSectionTitle = "相簿 (%d)"
    override val reorderAlbumsHint = "長按任意相簿並拖曳即可排序；再點右上角圖示退出"
    override val albumsLongPressHint = "長按相簿可無損改名、置頂或隱藏（不破壞磁碟真實目錄）"
    override val collapseHiddenBtn = "收合隱藏(%d)"
    override val hiddenCountBtn = "已隱藏(%d)"
    override val badgePinned = "置頂"
    override val badgeHidden = "已隱藏"
    override val dragToReorderDesc = "拖曳排序"
    override val albumRealDirPrefix = "真實目錄："
    override val albumRenameAliasAction = "重新命名顯示別名（不更動磁碟真實目錄）"
    override val albumRestoreRealNameAction = "恢復真實目錄名（%s）"
    override val albumUnpinAction = "取消置頂"
    override val albumPinAction = "置頂到相簿最前"
    override val albumUnhideAction = "取消隱藏此相簿"
    override val albumHideAction = "隱藏此相簿（防雜圖干擾）"
    override val renameAliasDialogTitle = "設定相簿顯示別名"
    override val renameAliasDialogBody = "僅在 Shiori DCIM 內依您的習慣顯示名稱，絕不修改磁碟目錄「%s」，防止第三方 App 存圖斷鏈。"
    override val renameAliasFieldLabel = "自訂名稱（留空則恢復原名）"
    override val addToAlbumTitle = "加入到相簿 (%d 項)"
    override val newAlbumBtn = "+ 新增相簿"
    override val moveToAlbumPill = "移動到相簿"
    override val copyToAlbumPill = "複製到相簿"
    override val transferNeedPermission = "跨目錄移動/複製需要「所有檔案存取權限」"
    override val movingFilesProgress = "正在安全移動檔案..."
    override val copyingFilesProgress = "正在複製檔案..."
    override val movedResultToast = "已移動 %1\$d 項至「%2\$s」"
    override val copiedResultToast = "已複製 %1\$d 項至「%2\$s」"
    override val transferFailedSuffix = "（失敗 %d 項）"
    override val newAlbumDialogTitle = "新增相簿資料夾"
    override val newAlbumDialogBodyMove = "將在手機 Pictures/ 目錄下建立真實相簿資料夾，並把選中檔案直接移動進去。"
    override val newAlbumDialogBodyCopy = "將在手機 Pictures/ 目錄下建立真實相簿資料夾，並把選中檔案直接複製進去。"
    override val newAlbumNameLabel = "新相簿名稱"
    override val createAndAddBtn = "建立並加入"
    override val viewerSelectedOrder = "已選 #%d"
    override val viewerSelectBtn = "選取"
    override val metadataDetailsTitle = "中繼資料詳情"
    override val viewerMotionPhotoWarning = "偵測到動態相片（含尾端 MP4 影片流）：直接以手機 ExifInterface 覆寫可能截斷影片，建議僅檢視或在電腦端重新合成。"
    override val viewerHeicReadOnlyHint = "HEIC 格式受 Android 官方 ExifInterface 限制僅支援讀取，如需改寫 EXIF 請在電腦端或連線完成。"
    override val openInExifPageBtn = "在「EXIF 編輯」頁開啟此檔案"
    override val pickerAllTab = "全部 (%d)"
    override val pickerNeedReadPermission = "請先授予相簿讀取權限以選取原圖"
    override val pickerGrantReadBtn = "授予相簿讀取權限"
    override val pickerGrantAllFilesBtn = "授予所有檔案存取權限"
    override val pickerEmptyHint = "點角標或長按滑動多選 · 點畫面預覽大圖"
    override val pickerSelectedSummary = "已選 %d 項（原圖直傳）"
    override val pickerPinchHint = "雙指捏合可即時縮放 3~8 欄"
    override val pickerConfirmBtn = "確認 (%d)"
    override val batchSheetTitle = "離線批次修復 (%d 項)"
    override val batchInspectingHint = "正在讀取內嵌拍攝時間與 GPS..."
    override val batchInspectSummary = "體檢異常 %1\$d 項 · 預計修改 %2\$d 項"
    override val batchFgRunning = "前景服務執行中：%1\$d / %2\$d（可安全切背景）"
    override val batchCloudSafetyHint = "提示：若開啟了雲端相簿同步，建議先選 2~3 項小範圍試跑確認無重複上傳後再批次執行；影片純改時間走 10ms 原位引擎，寫 GPS 自動無損重封裝。"
    override val batchDiffPreviewHeader = "修改前 Diff 預覽（已展示 %1\$d / %2\$d）"
    override val batchNoEmbeddedPrefix = "無內嵌"
    override val batchKeepOriginalTime = "維持原時間"
    override val batchShowMoreBtn = "顯示更多（下 %1\$d 筆，剩餘 %2\$d 筆）"
    override val batchCollapseBtn = "收合"
    override val batchNeedAllFilesBtn = "請先授予「所有檔案存取權限」再寫入修改"
    override val batchFgWritingBtn = "前景服務寫入中 (%1\$d/%2\$d)..."
    override val batchExecuteBtn = "確認執行修改 (%d)"
    override val offsetMinus8h = "-8小時"
    override val offsetMinus1h = "-1小時"
    override val offsetPlus1h = "+1小時"
    override val offsetPlus8h = "+8小時"
    override val mapDialogTitle = "地圖選點（自動寫入標準 WGS-84）"
    override val mapDialogSubtitle = "點選地圖任意位置後點擊底部「確認此地點」即可回傳座標"
    override val mapCloseDesc = "關閉地圖"
    override val mapGaodeLabel = "高德地圖"
    override val mapTapPrompt = "點擊地圖任意位置標定座標"
    override val mapConfirmBtn = "確認此地點"
    override val mapHintGcj02 = "（回傳自動反算 WGS-84）"
    override val mapHintWgs84 = "（國際標準 WGS-84）"
    override val exifSubModeQuick = "快捷編輯"
    override val exifSubModeAllTags = "全量標籤"
    override val exifEmptyTitle = "尚未選取檔案"
    override val exifEmptyBody = "在「圖庫」中點開任意相片或影片，點擊右下角「更多」→「EXIF 編輯」，或點擊右上角詳情圖示 (i) 並選擇「在 EXIF 編輯頁開啟此檔案」，即可在此逐項編輯時間、GPS、相機設備、作者備註或一鍵隱私去敏。"
    override val exifPickFromGalleryBtn = "前往圖庫選取相片 / 影片"
    override val exifBadgeFullEditable = "可完整原位編輯 EXIF (%s)"
    override val exifBadgeVideoEditable = "影片支援 10ms 改時間 & 無損寫/清 GPS (%s)"
    override val exifBadgeMotionReadOnly = "動態相片（防截斷保護 · 僅改 mtime）"
    override val exifBadgeHeicReadOnly = "HEIC 唯讀檢視（可改 mtime）"
    override val exifBadgeUnsupported = "僅檢視 (%s)"
    override val exifWarnMotionPhoto = "偵測到動態相片（含尾端 MP4 影片流）：為防止 ExifInterface 重寫檔頭截斷尾端動態影片，已鎖定內嵌 EXIF 寫入，僅允許同步檔案時間或到電腦端重新合成。"
    override val exifWarnHeic = "Android 官方 ExifInterface 暫不支援回寫 HEIC 容器，目前可完整檢視全部標籤，改寫請透過電腦端處理。"
    override val exifWarnNoAllFiles = "目前為唯讀模式，授予「所有檔案存取權限」後即可原地儲存修改。"
    override val exifErrGpsRange = "GPS 經緯度超出合法範圍（緯度 -90~90，經度 -180~180）"
    override val exifErrGpsIncomplete = "請同時填寫合法的緯度與經度，或直接點擊「地圖選點」"
    override val exifMapPickedMsg = "已從 %s 拾取 WGS-84 座標，點「儲存修改」寫入磁碟"
    override val exifSectionTime = "拍攝時間與時區"
    override val exifCaptureTimeLabel = "拍攝時間（YYYY-MM-DD HH:mm:ss）"
    override val exifSetNowBtn = "設為目前時間"
    override val exifUseMtimeBtn = "用修改時間 (mtime)"
    override val exifClearTimeBtn = "清空拍攝時間"
    override val exifTzOffsetLabel = "時區偏移（如 +08:00 / +09:00）"
    override val exifSyncMtimeLabel = "同步更新檔案修改時間 (mtime)"
    override val exifOrigMtimePrefix = "原 mtime："
    override val exifSectionLocation = "拍攝地點（標準 WGS-84 GPS）"
    override val exifLatLabel = "緯度 (Lat)"
    override val exifLngLabel = "經度 (Lng)"
    override val exifAltLabel = "海拔高度（公尺，選填）"
    override val exifMapPickBtn = "地圖選點"
    override val exifClearGpsBtn = "清除 GPS"
    override val exifGpsClearPending = "已標記清除 GPS，點擊下方「儲存修改」生效。"
    override val exifSectionDevice = "拍攝設備與方向"
    override val exifMakeLabel = "品牌 (Make)"
    override val exifModelLabel = "型號 (Model)"
    override val exifLensMakeLabel = "鏡頭品牌"
    override val exifLensModelLabel = "鏡頭型號"
    override val exifSoftwareLabel = "處理軟體 (Software)"
    override val exifOrientationLabel = "畫面方向 (Orientation)"
    override val exifSectionAuthor = "作者、版權與備註"
    override val exifArtistLabel = "作者 (Artist)"
    override val exifCopyrightLabel = "版權 (Copyright)"
    override val exifDescLabel = "圖片描述 (ImageDescription)"
    override val exifCommentLabel = "使用者備註 (UserComment)"
    override val exifAllTagsTitle = "全量中繼資料標籤檢視與搜尋"
    override val exifAllTagsSearchLabel = "搜尋標籤名、EXIF 鍵或數值..."
    override val exifPendingOverridesHint = "待儲存的單項標籤改動：%d 項（點下方「儲存修改」寫入）"
    override val exifNoTagMatches = "未找到相符的中繼資料標籤"
    override val exifTagWillClear = "（將被清除）"
    override val exifTagEdited = "已改"
    override val exifTagEdit = "編輯"
    override val exifResetBtn = "重設"
    override val exifSavingBtn = "正在安全寫入..."
    override val exifSaveWithUndoBtn = "儲存修改（自動留存時光機）"
    override val exifScrubVideoBtn = "一鍵隱私去敏（無損清除影片 GPS 定位）"
    override val exifScrubPhotoBtn = "一鍵隱私去敏（清除 GPS / 型號 / 序號 / 廠商 MakerNote）"
    override val exifEditTagDialogTitle = "編輯標籤：%s"
    override val exifEditTagKeyHint = "標準 EXIF 鍵名：%s（留空並確定可清除該標籤）"
    override val exifEditTagValueLabel = "標籤值"
    override val exifStageChangeBtn = "暫存改動"
    override val exifScrubDialogTitle = "確認一鍵隱私去敏？"
    override val exifScrubDialogVideoBody = "將透過無損重封裝徹底移除影片中的 GPS 定位資訊（維持原畫質與原時長），同時在「時光機」留存還原快照。"
    override val exifScrubDialogPhotoBody = "將清除該相片的 GPS 經緯度/海拔/朝向/定位誤差、相機品牌與型號（含拍攝主機）、鏡頭與機身序號、處理軟體、作者備註以及廠商私有區塊（MakerNote），一般標籤會在「時光機」留存快照供隨時還原。"
    override val exifScrubAlsoTimeCheck = "同時清除拍攝時間（預設不勾選，保持相簿時間序）"
    override val exifScrubConfirmBtn = "立即去敏"
    override val exifCatAll = "全部"
    override val exifCatTime = "時間"
    override val exifCatLocation = "地點"
    override val exifCatCamera = "設備與光學"
    override val exifCatAuthor = "作者與備註"
    override val exifCatOther = "檔案與影像"
    override val tmRefreshDesc = "重新整理快照"
    override val tmClearDesc = "清空紀錄"
    override val tmSummaryCount = "共 %d 批本機修改快照（隨時可無損還原）"
    override val tmEmptyTitle = "暫無修改紀錄"
    override val tmEmptyBody = "在「圖庫」中執行時間戳修復，或在「EXIF 編輯」中精修中繼資料與隱私去敏後，修改前的拍攝時間、GPS、EXIF 標籤與修改日期快照會自動儲存在這裡，支援一鍵無損還原。"
    override val tmRestoredTag = "  [已還原]"
    override val tmRestoredBtn = "已還原"
    override val tmRestoreBtn = "一鍵還原"
    override val tmExifEditEntry = "編輯 EXIF (%s)"
    override val tmMoreTagsSuffix = " 等 %d 項"
    override val tmMoreFilesFormat = "... 另有 %d 個檔案"
    override val tmClearDialogTitle = "清空時光機紀錄？"
    override val tmClearDialogBody = "將清除全部 %d 批修改前快照紀錄（不會影響已修改的相片/影片檔案，但清空後無法再一鍵還原）。"
    override val tmClearConfirmBtn = "確認清空"
    override val settingsLangCardTitle = "介面語言 / Language"
    override val settingsBridgeCardTitle = "電腦連線協同（USB / Wi-Fi）"
    override val settingsBridgeRunning = "連線服務執行中（連接埠 %d）"
    override val settingsBridgeStartTitle = "啟動手機端 Ktor 連線服務"
    override val settingsBridgeDesc = "開啟後可在 Windows 電腦端「手機連線」頁大螢幕瀏覽本機相簿、10ms 原位改時間與保時間戳直推匯入"
    override val settingsBridgeErrorPrefix = "異常："
    override val settingsBridgeUsbHint = "• USB 直連：插線並在電腦端點擊「USB 一鍵直連」（免配對碼自動 adb forward）"
    override val settingsBridgeNoLanIp = "未偵測到 Wi-Fi 區網 IP"
    override val settingsBridgeWifiLabel = "• Wi-Fi 位址："
    override val settingsBridgePinLabel = "• 6 位配對碼："
    override val settingsBridgeRefreshPinBtn = "重新整理配對碼"
    override val settingsBridgeClientsCount = "已連線電腦端：%d 台"
    override val settingsBridgeRemoteRunning = "遠端執行中：%1\$s (%2\$d/%3\$d)"
    override val settingsThumbCardTitle = "縮圖高速快取（影片與大圖秒開引擎）"
    override val settingsThumbStats = "已持久快取 %1\$d / %2\$d 張 · 佔用 %3\$s"
    override val settingsThumbDesc = "日常瀏覽與滑過的相片/影片會自動寫入 64 分片極小快取（每張僅 ~4 KB）；您也可點擊下方按鈕於空閒時一次性預先產生全圖庫縮圖，此後拖滑零等待！"
    override val settingsThumbPreWarmRunning = "正在背景預熱：%1\$d / %2\$d（本次新產生 %3\$d 張）"
    override val settingsThumbPreWarmDone = "✓ 已完成全部 %1\$d 項縮圖檢查（本次新產生 %2\$d 張）"
    override val settingsThumbStopBtn = "停止預熱"
    override val settingsThumbStartBtn = "背景預先產生全部縮圖"
    override val settingsThumbClearBtn = "清空快取"
    override val settingsGalleryCardTitle = "相簿與選圖器偏好"
    override val settingsGridColsTitle = "預設網格欄數（支援雙指捏合即時縮放）"
    override val settingsMotionBadgeTitle = "顯示動態相片角標"
    override val settingsMotionBadgeSub = "預設開啟；在縮圖左下角標示動態相片 (Motion Photo) 徽標"
    override val settingsRealPathTitle = "相簿卡片顯示真實目錄路徑"
    override val settingsRealPathSub = "自訂相簿別名後仍以極小灰字保留原始磁碟目錄對照"
    override val settingsShowHiddenTitle = "顯示已隱藏的相簿目錄"
    override val settingsShowHiddenSub = "長按任意相簿可單獨隱藏或取消隱藏"
    override val settingsAppearanceCardTitle = "主題外觀"
    override val settingsThemeModeTitle = "明暗模式"
    override val settingsSeedColorTitle = "主題顏色"
    override val settingsColorPickerBtn = "調色盤選色"
    override val settingsPermCardTitle = "儲存與相簿權限狀態"
    override val settingsPermAllFiles = "所有檔案存取權限（原地修改必需）"
    override val settingsPermMediaLoc = "讀取原圖真實 GPS（防系統抹除座標）"
    override val settingsPermNotify = "通知權限（背景批次任務進度保活）"
    override val settingsPickerGuideCardTitle = "外部選圖器用法"
    override val settingsPickerGuideBody = "本應用已註冊為 Android 系統外部選圖器。在外部應用選原圖時，點擊「使用其他應用程式開啟...」→ 選擇「Shiori DCIM」，即可在上萬張圖庫中享受 3~8 欄雙指縮放、年份快速滑塊與浮動日期精準找老圖！"
    override val settingsAboutCardTitle = "關於 Shiori DCIM"
    override val settingsAboutEdition = "Android 獨立版"
    override val settingsAboutBody = "零重型外部引擎 · 系統原生縮圖管線 + 64 分片持久快取 + 內建 Media3 ExoPlayer 影片播放器 + 10ms MP4 原位引擎 + Jetpack ExifInterface。"
}

private object AndroidStringsEn : AndroidStrings {
    override val language = AppLanguage.EN
    override val tabGallery = "Gallery"
    override val tabExif = "EXIF"
    override val tabTimeMachine = "Undo"
    override val tabSettings = "Settings"
    override val itemsUnit = "items"
    override val columnsUnit = "cols"
    override val closeDesc = "Close"
    override val backDesc = "Back"
    override val refreshDesc = "Refresh"
    override val cancel = "Cancel"
    override val confirm = "OK"
    override val ok = "OK"
    override val clear = "Clear"
    override val grantPermission = "Grant"
    override val goToSettings = "Settings"
    override val granted = "Granted"
    override val unknown = "Unknown"
    override val closeNoticeDesc = "Dismiss"
    override val catAll = "All Media"
    override val catCamera = "Camera"
    override val catVideo = "Videos"
    override val catFavorites = "Favorites"
    override val catScreenshots = "Screenshots"
    override val catGif = "GIFs"
    override val catMotionPhoto = "Motion"
    override val catTrash = "Trash"
    override val sortCaptureDescTitle = "Capture Time (Newest)"
    override val sortCaptureDescShort = "Capture ↓"
    override val sortCaptureDescSub = "Embedded capture time first, falling back to file mtime"
    override val sortCaptureAscTitle = "Capture Time (Oldest)"
    override val sortCaptureAscShort = "Capture ↑"
    override val sortCaptureAscSub = "Oldest capture time first"
    override val sortModifiedDescTitle = "Modified Time (Newest)"
    override val sortModifiedDescShort = "Modified ↓"
    override val sortModifiedDescSub = "Sort by file modification time (mtime) descending"
    override val sortModifiedAscTitle = "Modified Time (Oldest)"
    override val sortModifiedAscShort = "Modified ↑"
    override val sortModifiedAscSub = "Sort by file modification time (mtime) ascending"
    override val sortDateAddedDescTitle = "Date Added (Newest)"
    override val sortDateAddedDescShort = "Added ↓"
    override val sortDateAddedDescSub = "Sort by Android MediaStore DATE_ADDED descending"
    override val sortNameAscTitle = "File Name (A → Z)"
    override val sortNameAscShort = "Name A-Z"
    override val sortNameAscSub = "Alphabetical order, great for bursts and anchor sequences"
    override val albumsTab = "Albums"
    override val allPhotosTab = "All Media"
    override val oneClickSortBtn = "Sort by Count"
    override val sortedByCountToast = "Albums sorted by item count"
    override val exitReorderDesc = "Done reordering"
    override val albumReorderModeDesc = "Reorder albums"
    override val sortModeDesc = "Sort order"
    override val cancelSelectionDesc = "Clear selection"
    override val selectedCountFormat = "%d selected"
    override val selectAllDesc = "Select all"
    override val deselectAllDesc = "Deselect all"
    override val moreActionsDesc = "More actions"
    override val backToAlbumsDesc = "Back to albums"
    override val actionShare = "Share"
    override val actionAddTo = "Add to Album"
    override val actionFavorite = "Favorite"
    override val actionUnfavorite = "Unfavorite"
    override val actionRepairTimestamp = "Repair Time"
    override val actionExifEdit = "EXIF Editor"
    override val actionDelete = "Delete"
    override val actionRestoreToAlbum = "Restore"
    override val actionPermanentDelete = "Delete Permanently"
    override val toastFavSingleAdded = "Added to Favorites"
    override val toastFavSingleRemoved = "Removed from Favorites"
    override val toastFavBatchAdded = "Favorited %d items"
    override val toastFavBatchRemoved = "Unfavorited %d items"
    override val toastLocalFavSingleAdded = "Added to local Favorites"
    override val toastLocalFavBatchAdded = "Locally favorited %d items"
    override val toastMovedToTrash = "Moved %d item(s) to Trash (kept 30 days)"
    override val toastRestoredFromTrash = "Restored %d item(s) from Trash"
    override val toastPermanentlyDeleted = "Permanently deleted %d item(s)"
    override val bgJobRunningPrefix = "Running: "
    override val trashNoticeBanner = "Standard Android 30-day Trash (separate from stock gallery private trash) · Auto-clears on expiry; long-press to restore or delete"
    override val readOnlyBannerText = "Read-only mode · Grant All Files Access to edit timestamps & move albums"
    override val loadingGalleryHint = "Loading gallery index..."
    override val emptyCategoryHint = "No media files in this category"
    override val motionBadgeShort = "LIVE"
    override val onboardingTitle = "Welcome to Shiori DCIM"
    override val onboardingDesc = "Grant storage access to browse huge libraries smoothly, pick original files from other apps, and repair video timestamps & EXIF in-place:"
    override val onboardingBullets = "• All Files Access (Recommended): enables 10ms in-place MP4 patching, album moves, and exact mtime locking.\n• Read-Only Media Access: browse and pick originals without modifying files."
    override val onboardingAllFilesBtn = "Grant All Files Access (Recommended)"
    override val onboardingReadOnlyBtn = "Continue in Read-Only Mode"
    override val fallbackDeleteTitle = "Delete %d item(s)?"
    override val fallbackDeleteBody = "This Android version does not support the 30-day system Trash API. Selected files will be permanently deleted."
    override val fallbackDeleteConfirmBtn = "Delete"
    override val fallbackDeletedToast = "Deleted %d item(s)"
    override val commonCategoriesTitle = "Categories"
    override val swipeHorizontalHint = "Swipe horizontally for more →"
    override val reorderAlbumsTitle = "Reorder Albums (%d)"
    override val albumsSectionTitle = "Albums (%d)"
    override val reorderAlbumsHint = "Long-press and drag any album to reorder; tap top-right icon when done"
    override val albumsLongPressHint = "Long-press an album for lossless alias, pin, or hide (disk folder untouched)"
    override val collapseHiddenBtn = "Hide (%d)"
    override val hiddenCountBtn = "Hidden (%d)"
    override val badgePinned = "Pinned"
    override val badgeHidden = "Hidden"
    override val dragToReorderDesc = "Drag to reorder"
    override val albumRealDirPrefix = "Folder: "
    override val albumRenameAliasAction = "Set Display Alias (keeps disk folder untouched)"
    override val albumRestoreRealNameAction = "Restore Real Folder Name (%s)"
    override val albumUnpinAction = "Unpin Album"
    override val albumPinAction = "Pin to Top"
    override val albumUnhideAction = "Unhide Album"
    override val albumHideAction = "Hide Album"
    override val renameAliasDialogTitle = "Set Album Alias"
    override val renameAliasDialogBody = "Only changes the display name inside Shiori DCIM without renaming \"%s\" on disk."
    override val renameAliasFieldLabel = "Custom alias (leave blank to restore)"
    override val addToAlbumTitle = "Add to Album (%d)"
    override val newAlbumBtn = "+ New"
    override val moveToAlbumPill = "Move to Album"
    override val copyToAlbumPill = "Copy to Album"
    override val transferNeedPermission = "Moving or copying across folders requires All Files Access"
    override val movingFilesProgress = "Moving files safely..."
    override val copyingFilesProgress = "Copying files..."
    override val movedResultToast = "Moved %1\$d item(s) to \"%2\$s\""
    override val copiedResultToast = "Copied %1\$d item(s) to \"%2\$s\""
    override val transferFailedSuffix = " (%d failed)"
    override val newAlbumDialogTitle = "New Album Folder"
    override val newAlbumDialogBodyMove = "Creates a real folder under Pictures/ and moves selected items into it."
    override val newAlbumDialogBodyCopy = "Creates a real folder under Pictures/ and copies selected items into it."
    override val newAlbumNameLabel = "Album name"
    override val createAndAddBtn = "Create & Add"
    override val viewerSelectedOrder = "Selected #%d"
    override val viewerSelectBtn = "Select"
    override val metadataDetailsTitle = "Metadata Details"
    override val viewerMotionPhotoWarning = "Motion Photo detected (embedded trailing MP4): writing via Android ExifInterface may truncate the video; view-only or use PC workbench."
    override val viewerHeicReadOnlyHint = "HEIC writing is unsupported by Android ExifInterface; view-only here or edit via PC."
    override val openInExifPageBtn = "Open in EXIF Editor"
    override val pickerAllTab = "All (%d)"
    override val pickerNeedReadPermission = "Grant media access to pick original files"
    override val pickerGrantReadBtn = "Grant Media Access"
    override val pickerGrantAllFilesBtn = "Grant All Files Access"
    override val pickerEmptyHint = "Tap badge or long-press drag to multi-select · Tap photo to preview"
    override val pickerSelectedSummary = "%d selected (originals)"
    override val pickerPinchHint = "Pinch to zoom 3–8 columns"
    override val pickerConfirmBtn = "Done (%d)"
    override val batchSheetTitle = "Batch Repair (%d)"
    override val batchInspectingHint = "Reading embedded timestamps & GPS..."
    override val batchInspectSummary = "%1\$d anomalies · %2\$d to update"
    override val batchFgRunning = "Running in foreground: %1\$d / %2\$d (safe to switch apps)"
    override val batchCloudSafetyHint = "Tip: If cloud sync is enabled, test 2–3 files first. Video timestamp fixes run 10ms in-place; GPS writes remux losslessly."
    override val batchDiffPreviewHeader = "Diff Preview (%1\$d / %2\$d shown)"
    override val batchNoEmbeddedPrefix = "No EXIF"
    override val batchKeepOriginalTime = "Keep time"
    override val batchShowMoreBtn = "Show More (+%1\$d, %2\$d left)"
    override val batchCollapseBtn = "Collapse"
    override val batchNeedAllFilesBtn = "Grant All Files Access to write changes"
    override val batchFgWritingBtn = "Writing (%1\$d/%2\$d)..."
    override val batchExecuteBtn = "Apply Changes (%d)"
    override val offsetMinus8h = "-8h"
    override val offsetMinus1h = "-1h"
    override val offsetPlus1h = "+1h"
    override val offsetPlus8h = "+8h"
    override val mapDialogTitle = "Map Picker (Writes Standard WGS-84)"
    override val mapDialogSubtitle = "Tap any location on the map, then tap Confirm below"
    override val mapCloseDesc = "Close map"
    override val mapGaodeLabel = "AMap (Gaode)"
    override val mapTapPrompt = "Tap anywhere on map to drop pin"
    override val mapConfirmBtn = "Confirm Spot"
    override val mapHintGcj02 = "(Auto-converted to WGS-84)"
    override val mapHintWgs84 = "(Standard WGS-84)"
    override val exifSubModeQuick = "Quick Edit"
    override val exifSubModeAllTags = "All Tags"
    override val exifEmptyTitle = "No File Selected"
    override val exifEmptyBody = "Open any photo or video in Gallery, tap More → EXIF Editor (or Info (i) → Open in EXIF Editor) to inspect and edit time, GPS, device info, or scrub privacy metadata."
    override val exifPickFromGalleryBtn = "Pick from Gallery"
    override val exifBadgeFullEditable = "Full in-place EXIF (%s)"
    override val exifBadgeVideoEditable = "10ms video time & lossless GPS (%s)"
    override val exifBadgeMotionReadOnly = "Motion Photo (protected · mtime only)"
    override val exifBadgeHeicReadOnly = "HEIC read-only (mtime editable)"
    override val exifBadgeUnsupported = "Read-only (%s)"
    override val exifWarnMotionPhoto = "Motion Photo detected (embedded MP4): EXIF writes are locked to prevent truncating the video stream. Only mtime sync is enabled here."
    override val exifWarnHeic = "Android ExifInterface cannot write back to HEIC containers. All tags can be viewed here; use PC for writing."
    override val exifWarnNoAllFiles = "Read-only mode. Grant All Files Access to save edits in-place."
    override val exifErrGpsRange = "GPS coordinates out of range (Lat -90..90, Lng -180..180)"
    override val exifErrGpsIncomplete = "Enter valid Latitude and Longitude, or use Map Picker"
    override val exifMapPickedMsg = "Picked WGS-84 from %s. Tap Save to apply."
    override val exifSectionTime = "Capture Time & Timezone"
    override val exifCaptureTimeLabel = "Capture Time (YYYY-MM-DD HH:mm:ss)"
    override val exifSetNowBtn = "Now"
    override val exifUseMtimeBtn = "Use mtime"
    override val exifClearTimeBtn = "Clear Time"
    override val exifTzOffsetLabel = "Timezone Offset (e.g. +08:00 / +09:00)"
    override val exifSyncMtimeLabel = "Sync file modified time (mtime)"
    override val exifOrigMtimePrefix = "Original mtime: "
    override val exifSectionLocation = "Location (Standard WGS-84 GPS)"
    override val exifLatLabel = "Latitude (Lat)"
    override val exifLngLabel = "Longitude (Lng)"
    override val exifAltLabel = "Altitude (meters, optional)"
    override val exifMapPickBtn = "Map Picker"
    override val exifClearGpsBtn = "Clear GPS"
    override val exifGpsClearPending = "GPS marked for removal — tap Save below to apply."
    override val exifSectionDevice = "Camera & Orientation"
    override val exifMakeLabel = "Make"
    override val exifModelLabel = "Model"
    override val exifLensMakeLabel = "Lens Make"
    override val exifLensModelLabel = "Lens Model"
    override val exifSoftwareLabel = "Software"
    override val exifOrientationLabel = "Orientation"
    override val exifSectionAuthor = "Author, Copyright & Notes"
    override val exifArtistLabel = "Artist"
    override val exifCopyrightLabel = "Copyright"
    override val exifDescLabel = "ImageDescription"
    override val exifCommentLabel = "UserComment"
    override val exifAllTagsTitle = "All Metadata Tags & Search"
    override val exifAllTagsSearchLabel = "Search tag name, EXIF key, or value..."
    override val exifPendingOverridesHint = "%d staged tag edit(s) (tap Save below to write)"
    override val exifNoTagMatches = "No matching metadata tags"
    override val exifTagWillClear = "(will be cleared)"
    override val exifTagEdited = "Edited"
    override val exifTagEdit = "Edit"
    override val exifResetBtn = "Reset"
    override val exifSavingBtn = "Saving..."
    override val exifSaveWithUndoBtn = "Save (Auto Time Machine Backup)"
    override val exifScrubVideoBtn = "Scrub Privacy (Remove Video GPS Losslessly)"
    override val exifScrubPhotoBtn = "Scrub Privacy (GPS / Model / Serial / MakerNote)"
    override val exifEditTagDialogTitle = "Edit Tag: %s"
    override val exifEditTagKeyHint = "EXIF key: %s (leave empty to clear)"
    override val exifEditTagValueLabel = "Tag Value"
    override val exifStageChangeBtn = "Stage Edit"
    override val exifScrubDialogTitle = "Scrub Privacy Metadata?"
    override val exifScrubDialogVideoBody = "Losslessly remuxes this video to strip GPS location while preserving quality and duration, with a Time Machine backup."
    override val exifScrubDialogPhotoBody = "Strips GPS location, camera make/model/host, lens & body serials, software, author comments, and vendor MakerNote. Standard tags are backed up in Time Machine."
    override val exifScrubAlsoTimeCheck = "Also clear capture time (unchecked by default to keep timeline order)"
    override val exifScrubConfirmBtn = "Scrub Now"
    override val exifCatAll = "All"
    override val exifCatTime = "Time"
    override val exifCatLocation = "Location"
    override val exifCatCamera = "Camera"
    override val exifCatAuthor = "Author"
    override val exifCatOther = "File/Image"
    override val tmRefreshDesc = "Refresh snapshots"
    override val tmClearDesc = "Clear history"
    override val tmSummaryCount = "%d local backup batch(es) ready for lossless undo"
    override val tmEmptyTitle = "No History Yet"
    override val tmEmptyBody = "After running Timestamp Repair or EXIF edits (including privacy scrubbing), pre-change timestamps, GPS, EXIF tags, and mtime snapshots appear here for 1-tap lossless restore."
    override val tmRestoredTag = "  [Restored]"
    override val tmRestoredBtn = "Restored"
    override val tmRestoreBtn = "Restore"
    override val tmExifEditEntry = "Edit EXIF (%s)"
    override val tmMoreTagsSuffix = " +%d"
    override val tmMoreFilesFormat = "... and %d more files"
    override val tmClearDialogTitle = "Clear Time Machine History?"
    override val tmClearDialogBody = "Removes all %d backup batch(es). Your media files stay untouched, but past edits can no longer be auto-restored."
    override val tmClearConfirmBtn = "Clear All"
    override val settingsLangCardTitle = "Language / 界面语言"
    override val settingsBridgeCardTitle = "PC Link (USB / Wi-Fi)"
    override val settingsBridgeRunning = "Bridge running (Port %d)"
    override val settingsBridgeStartTitle = "Start Ktor PC Bridge Service"
    override val settingsBridgeDesc = "Browse phone albums on Windows PC, run 10ms remote in-place repairs, and stream files with preserved timestamps."
    override val settingsBridgeErrorPrefix = "Error: "
    override val settingsBridgeUsbHint = "• USB Direct: Plug in cable and click \"USB Connect\" on PC (auto adb forward, no PIN needed)"
    override val settingsBridgeNoLanIp = "No Wi-Fi LAN IP detected"
    override val settingsBridgeWifiLabel = "• Wi-Fi Address: "
    override val settingsBridgePinLabel = "• 6-Digit PIN: "
    override val settingsBridgeRefreshPinBtn = "New PIN"
    override val settingsBridgeClientsCount = "Connected PCs: %d"
    override val settingsBridgeRemoteRunning = "Remote job: %1\$s (%2\$d/%3\$d)"
    override val settingsThumbCardTitle = "Fast Thumbnail Cache"
    override val settingsThumbStats = "Cached %1\$d / %2\$d items · %3\$s"
    override val settingsThumbDesc = "Browsed media are cached in 64 shards (~4 KB each). Pre-warm your entire library below for zero-lag fast scrubbing."
    override val settingsThumbPreWarmRunning = "Pre-warming: %1\$d / %2\$d (+%3\$d new)"
    override val settingsThumbPreWarmDone = "✓ Checked all %1\$d items (+%2\$d new)"
    override val settingsThumbStopBtn = "Stop"
    override val settingsThumbStartBtn = "Pre-warm All Thumbnails"
    override val settingsThumbClearBtn = "Clear Cache"
    override val settingsGalleryCardTitle = "Gallery & Picker"
    override val settingsGridColsTitle = "Default Grid Columns (pinch to zoom)"
    override val settingsMotionBadgeTitle = "Show Motion Photo Badge"
    override val settingsMotionBadgeSub = "Shows a badge on the bottom-left of Motion Photo thumbnails"
    override val settingsRealPathTitle = "Show Real Folder Path on Albums"
    override val settingsRealPathSub = "Displays original disk path below custom album aliases"
    override val settingsShowHiddenTitle = "Show Hidden Albums"
    override val settingsShowHiddenSub = "Long-press any album to hide or unhide it"
    override val settingsAppearanceCardTitle = "Appearance"
    override val settingsThemeModeTitle = "Theme Mode"
    override val settingsSeedColorTitle = "Accent Color"
    override val settingsColorPickerBtn = "Color Picker"
    override val settingsPermCardTitle = "Permissions"
    override val settingsPermAllFiles = "All Files Access (required for in-place edits)"
    override val settingsPermMediaLoc = "Media Location (read original EXIF GPS)"
    override val settingsPermNotify = "Notifications (background batch progress)"
    override val settingsPickerGuideCardTitle = "External Media Picker"
    override val settingsPickerGuideBody = "Shiori DCIM registers as a system media picker. Choose \"Open with another app\" → \"Shiori DCIM\" in chat apps to pick originals with 3–8 column pinch zoom and the year scrubber."
    override val settingsAboutCardTitle = "About Shiori DCIM"
    override val settingsAboutEdition = "Android Edition"
    override val settingsAboutBody = "Zero heavy external binaries · Native thumbnail pipeline + 64-shard cache + Media3 ExoPlayer + 10ms in-place MP4 patcher + Jetpack ExifInterface."
}

private object AndroidStringsJa : AndroidStrings {
    override val language = AppLanguage.JA
    override val tabGallery = "ギャラリー"
    override val tabExif = "EXIF 編集"
    override val tabTimeMachine = "復元履歴"
    override val tabSettings = "設定"
    override val itemsUnit = "件"
    override val columnsUnit = "列"
    override val closeDesc = "閉じる"
    override val backDesc = "戻る"
    override val refreshDesc = "更新"
    override val cancel = "キャンセル"
    override val confirm = "OK"
    override val ok = "OK"
    override val clear = "クリア"
    override val grantPermission = "許可"
    override val goToSettings = "設定へ"
    override val granted = "許可済み"
    override val unknown = "不明"
    override val closeNoticeDesc = "閉じる"
    override val catAll = "すべての写真"
    override val catCamera = "カメラ"
    override val catVideo = "動画"
    override val catFavorites = "お気に入り"
    override val catScreenshots = "スクショ・録画"
    override val catGif = "GIF"
    override val catMotionPhoto = "モーション"
    override val catTrash = "最近削除"
    override val sortCaptureDescTitle = "撮影日時（新しい順）"
    override val sortCaptureDescShort = "撮影降順"
    override val sortCaptureDescSub = "埋め込み撮影日時を優先し、欠損時は更新日時を使用"
    override val sortCaptureAscTitle = "撮影日時（古い順）"
    override val sortCaptureAscShort = "撮影昇順"
    override val sortCaptureAscSub = "古い写真から順に表示"
    override val sortModifiedDescTitle = "更新日時（新しい順）"
    override val sortModifiedDescShort = "更新降順"
    override val sortModifiedDescSub = "ファイル更新日時 (mtime) の新しい順"
    override val sortModifiedAscTitle = "更新日時（古い順）"
    override val sortModifiedAscShort = "更新昇順"
    override val sortModifiedAscSub = "ファイル更新日時 (mtime) の古い順"
    override val sortDateAddedDescTitle = "登録日時（新しい順）"
    override val sortDateAddedDescShort = "登録降順"
    override val sortDateAddedDescSub = "Android MediaStore の登録日時 (DATE_ADDED) 降順"
    override val sortNameAscTitle = "ファイル名（A → Z）"
    override val sortNameAscShort = "名前昇順"
    override val sortNameAscSub = "ファイル名順（連写やアンカー補間の確認に便利）"
    override val albumsTab = "アルバム"
    override val allPhotosTab = "すべて"
    override val oneClickSortBtn = "枚数順"
    override val sortedByCountToast = "枚数順に並び替えました"
    override val exitReorderDesc = "並び替えを終了"
    override val albumReorderModeDesc = "アルバムを並び替え"
    override val sortModeDesc = "並び替え"
    override val cancelSelectionDesc = "選択解除"
    override val selectedCountFormat = "%d 件選択中"
    override val selectAllDesc = "すべて選択"
    override val deselectAllDesc = "選択を解除"
    override val moreActionsDesc = "その他の操作"
    override val backToAlbumsDesc = "アルバムに戻る"
    override val actionShare = "共有"
    override val actionAddTo = "アルバムに追加"
    override val actionFavorite = "お気に入り"
    override val actionUnfavorite = "お気に入り解除"
    override val actionRepairTimestamp = "日時修復"
    override val actionExifEdit = "EXIF 編集"
    override val actionDelete = "削除"
    override val actionRestoreToAlbum = "元のアルバムへ復元"
    override val actionPermanentDelete = "完全に削除"
    override val toastFavSingleAdded = "お気に入りに追加しました"
    override val toastFavSingleRemoved = "お気に入りを解除しました"
    override val toastFavBatchAdded = "%d 件をお気に入りに追加しました"
    override val toastFavBatchRemoved = "%d 件のお気に入りを解除しました"
    override val toastLocalFavSingleAdded = "ローカルお気に入りに追加しました"
    override val toastLocalFavBatchAdded = "%d 件をローカルお気に入りに追加しました"
    override val toastMovedToTrash = "%d 件をゴミ箱へ移動しました（30日間保持）"
    override val toastRestoredFromTrash = "%d 件をゴミ箱から復元しました"
    override val toastPermanentlyDeleted = "%d 件を完全に削除しました"
    override val bgJobRunningPrefix = "バックグラウンド実行中："
    override val trashNoticeBanner = "Android 標準の 30 日ゴミ箱（端末標準ギャラリーの独自ゴミ箱とは独立）· 期限後に自動削除、長押しで復元/完全削除"
    override val readOnlyBannerText = "閲覧専用モード · 「すべてのファイルへのアクセス」許可で直接修復・移動が可能"
    override val loadingGalleryHint = "ギャラリーを読み込み中..."
    override val emptyCategoryHint = "このカテゴリにメディアはありません"
    override val motionBadgeShort = "LIVE"
    override val onboardingTitle = "Shiori DCIM へようこそ"
    override val onboardingDesc = "数万枚のライブラリを快適に閲覧し、外部ピッカーや 10ms 動画日時修復・EXIF 編集を行うため、ストレージ権限を許可してください："
    override val onboardingBullets = "• すべてのファイルへのアクセス（推奨）：動画インプレース修復、アルバム移動、正確な mtime 保持が可能。\n• 閲覧専用アクセス：ファイルを変更せず高速閲覧・原本選択のみ利用。"
    override val onboardingAllFilesBtn = "「すべてのファイルへのアクセス」を許可（推奨）"
    override val onboardingReadOnlyBtn = "閲覧専用モードで続ける"
    override val fallbackDeleteTitle = "%d 件を削除しますか？"
    override val fallbackDeleteBody = "この Android バージョンでは 30 日ゴミ箱 API に非対応のため、選択したファイルは完全に削除されます。"
    override val fallbackDeleteConfirmBtn = "削除"
    override val fallbackDeletedToast = "%d 件を削除しました"
    override val commonCategoriesTitle = "カテゴリ"
    override val swipeHorizontalHint = "横スワイプでもっと見る →"
    override val reorderAlbumsTitle = "アルバムの並び替え (%d)"
    override val albumsSectionTitle = "アルバム (%d)"
    override val reorderAlbumsHint = "アルバムを長押しドラッグで移動・右上アイコンで終了"
    override val albumsLongPressHint = "長押しで別名設定・固定・非表示（実フォルダ名は変更しません）"
    override val collapseHiddenBtn = "非表示を閉じる(%d)"
    override val hiddenCountBtn = "非表示(%d)"
    override val badgePinned = "固定"
    override val badgeHidden = "非表示"
    override val dragToReorderDesc = "ドラッグで並び替え"
    override val albumRealDirPrefix = "実フォルダ："
    override val albumRenameAliasAction = "表示名（別名）を設定（実フォルダは変更しない）"
    override val albumRestoreRealNameAction = "元のフォルダ名に戻す（%s）"
    override val albumUnpinAction = "固定を解除"
    override val albumPinAction = "先頭に固定"
    override val albumUnhideAction = "非表示を解除"
    override val albumHideAction = "このアルバムを非表示"
    override val renameAliasDialogTitle = "アルバム表示名を設定"
    override val renameAliasDialogBody = "Shiori DCIM 内の表示名のみを変更し、ディスク上の「%s」は一切変更しません。"
    override val renameAliasFieldLabel = "カスタム表示名（空欄で元に戻す）"
    override val addToAlbumTitle = "アルバムに追加 (%d 件)"
    override val newAlbumBtn = "+ 新規"
    override val moveToAlbumPill = "アルバムへ移動"
    override val copyToAlbumPill = "アルバムへコピー"
    override val transferNeedPermission = "フォルダ間の移動/コピーには「すべてのファイルへのアクセス」が必要です"
    override val movingFilesProgress = "安全に移動中..."
    override val copyingFilesProgress = "コピー中..."
    override val movedResultToast = "%1\$d 件を「%2\$s」へ移動しました"
    override val copiedResultToast = "%1\$d 件を「%2\$s」へコピーしました"
    override val transferFailedSuffix = "（%d 件失敗）"
    override val newAlbumDialogTitle = "新しいアルバムフォルダ"
    override val newAlbumDialogBodyMove = "Pictures/ 配下にフォルダを作成し、選択項目を移動します。"
    override val newAlbumDialogBodyCopy = "Pictures/ 配下にフォルダを作成し、選択項目をコピーします。"
    override val newAlbumNameLabel = "アルバム名"
    override val createAndAddBtn = "作成して追加"
    override val viewerSelectedOrder = "選択 #%d"
    override val viewerSelectBtn = "選択"
    override val metadataDetailsTitle = "メタデータ詳細"
    override val viewerMotionPhotoWarning = "モーションフォト（末尾に MP4 動画あり）：Android の ExifInterface で上書きすると動画が破損する恐れがあるため閲覧専用です。"
    override val viewerHeicReadOnlyHint = "Android の ExifInterface は HEIC 書き込み非対応のため閲覧専用です。PC 版または PC 連携で編集してください。"
    override val openInExifPageBtn = "「EXIF 編集」タブで開く"
    override val pickerAllTab = "すべて (%d)"
    override val pickerNeedReadPermission = "原本を選択するためメディア読み取り権限を許可してください"
    override val pickerGrantReadBtn = "メディア権限を許可"
    override val pickerGrantAllFilesBtn = "すべてのファイル権限を許可"
    override val pickerEmptyHint = "右上丸をタップ・長押しドラッグで複数選択 · 画像タップで拡大"
    override val pickerSelectedSummary = "%d 件選択中（原本送信）"
    override val pickerPinchHint = "ピンチで 3〜8 列をリアルタイム切替"
    override val pickerConfirmBtn = "決定 (%d)"
    override val batchSheetTitle = "オフライン一括修復 (%d 件)"
    override val batchInspectingHint = "埋め込み撮影日時と GPS を読み込み中..."
    override val batchInspectSummary = "異常 %1\$d 件 · 変更予定 %2\$d 件"
    override val batchFgRunning = "フォアグラウンド実行中：%1\$d / %2\$d（切替可）"
    override val batchCloudSafetyHint = "ヒント：クラウド同期が有効な場合は 2〜3 件で先に試してください。動画の日時変更は 10ms インプレース、GPS 書込は無劣化リマックスで行います。"
    override val batchDiffPreviewHeader = "変更前 Diff プレビュー（%1\$d / %2\$d 件表示）"
    override val batchNoEmbeddedPrefix = "日時なし"
    override val batchKeepOriginalTime = "変更なし"
    override val batchShowMoreBtn = "さらに表示（次の %1\$d 件・残り %2\$d 件）"
    override val batchCollapseBtn = "折りたたむ"
    override val batchNeedAllFilesBtn = "「すべてのファイルへのアクセス」を許可してください"
    override val batchFgWritingBtn = "書き込み中 (%1\$d/%2\$d)..."
    override val batchExecuteBtn = "変更を実行 (%d)"
    override val offsetMinus8h = "-8時間"
    override val offsetMinus1h = "-1時間"
    override val offsetPlus1h = "+1時間"
    override val offsetPlus8h = "+8時間"
    override val mapDialogTitle = "地図で地点を選択（WGS-84 自動変換）"
    override val mapDialogSubtitle = "地図上をタップして下の「この地点で確定」を押してください"
    override val mapCloseDesc = "地図を閉じる"
    override val mapGaodeLabel = "高徳地図 (AMap)"
    override val mapTapPrompt = "地図上の任意の地点をタップ"
    override val mapConfirmBtn = "この地点で確定"
    override val mapHintGcj02 = "（WGS-84 に自動変換）"
    override val mapHintWgs84 = "（国際標準 WGS-84）"
    override val exifSubModeQuick = "クイック編集"
    override val exifSubModeAllTags = "全タグ"
    override val exifEmptyTitle = "ファイル未選択"
    override val exifEmptyBody = "「ギャラリー」で写真や動画を開き、右下の「その他」→「EXIF 編集」（または詳細 (i) →「EXIF 編集」タブで開く）から編集できます。"
    override val exifPickFromGalleryBtn = "ギャラリーから選択"
    override val exifBadgeFullEditable = "EXIF インプレース編集可 (%s)"
    override val exifBadgeVideoEditable = "動画 10ms 日時変更＆無劣化 GPS (%s)"
    override val exifBadgeMotionReadOnly = "モーションフォト（保護中 · mtime のみ）"
    override val exifBadgeHeicReadOnly = "HEIC 閲覧専用（mtime 編集可）"
    override val exifBadgeUnsupported = "閲覧専用 (%s)"
    override val exifWarnMotionPhoto = "モーションフォト（末尾 MP4 動画あり）：動画破損を防ぐため EXIF 書き込みをロックしています。mtime 同期のみ可能です。"
    override val exifWarnHeic = "Android 公式 ExifInterface は HEIC への書き戻しに非対応です。編集は PC 版をご利用ください。"
    override val exifWarnNoAllFiles = "閲覧専用モードです。「すべてのファイルへのアクセス」を許可すると保存できます。"
    override val exifErrGpsRange = "GPS 座標が範囲外です（緯度 -90〜90、経度 -180〜180）"
    override val exifErrGpsIncomplete = "有効な緯度・経度を入力するか「地図で選択」を使ってください"
    override val exifMapPickedMsg = "%s から WGS-84 座標を取得しました。「保存」で反映します。"
    override val exifSectionTime = "撮影日時とタイムゾーン"
    override val exifCaptureTimeLabel = "撮影日時（YYYY-MM-DD HH:mm:ss）"
    override val exifSetNowBtn = "現在時刻"
    override val exifUseMtimeBtn = "更新日時 (mtime)"
    override val exifClearTimeBtn = "日時をクリア"
    override val exifTzOffsetLabel = "タイムゾーン（例：+09:00 / +08:00）"
    override val exifSyncMtimeLabel = "ファイル更新日時 (mtime) も同期"
    override val exifOrigMtimePrefix = "元の mtime："
    override val exifSectionLocation = "撮影場所（標準 WGS-84 GPS）"
    override val exifLatLabel = "緯度 (Lat)"
    override val exifLngLabel = "経度 (Lng)"
    override val exifAltLabel = "標高（m・任意）"
    override val exifMapPickBtn = "地図で選択"
    override val exifClearGpsBtn = "GPS を消去"
    override val exifGpsClearPending = "GPS 消去を予約済み。下の「保存」で反映されます。"
    override val exifSectionDevice = "カメラ・向き"
    override val exifMakeLabel = "メーカー (Make)"
    override val exifModelLabel = "機種 (Model)"
    override val exifLensMakeLabel = "レンズメーカー"
    override val exifLensModelLabel = "レンズ名"
    override val exifSoftwareLabel = "ソフトウェア (Software)"
    override val exifOrientationLabel = "画像の向き (Orientation)"
    override val exifSectionAuthor = "作成者・著作権・メモ"
    override val exifArtistLabel = "作成者 (Artist)"
    override val exifCopyrightLabel = "著作権 (Copyright)"
    override val exifDescLabel = "説明 (ImageDescription)"
    override val exifCommentLabel = "コメント (UserComment)"
    override val exifAllTagsTitle = "全メタデータタグ検索・編集"
    override val exifAllTagsSearchLabel = "タグ名・EXIF キー・値で検索..."
    override val exifPendingOverridesHint = "未保存のタグ変更：%d 件（下の「保存」で書込）"
    override val exifNoTagMatches = "一致するメタデータタグがありません"
    override val exifTagWillClear = "（削除予定）"
    override val exifTagEdited = "変更済"
    override val exifTagEdit = "編集"
    override val exifResetBtn = "リセット"
    override val exifSavingBtn = "書き込み中..."
    override val exifSaveWithUndoBtn = "変更を保存（復元履歴に自動記録）"
    override val exifScrubVideoBtn = "ワンクリック個人情報消去（動画 GPS を無劣化削除）"
    override val exifScrubPhotoBtn = "ワンクリック個人情報消去（GPS・機種・シリアル・MakerNote）"
    override val exifEditTagDialogTitle = "タグ編集：%s"
    override val exifEditTagKeyHint = "標準 EXIF キー：%s（空欄で削除）"
    override val exifEditTagValueLabel = "タグ値"
    override val exifStageChangeBtn = "変更を保留"
    override val exifScrubDialogTitle = "個人情報を一括消去しますか？"
    override val exifScrubDialogVideoBody = "画質と再生時間を保ったまま無劣化リマックスで動画の GPS 情報を削除し、復元履歴にバックアップします。"
    override val exifScrubDialogPhotoBody = "GPS 座標、カメラ機種/シリアル、レンズ情報、ソフトウェア、コメント、メーカー独自情報 (MakerNote) を消去します。標準タグは復元履歴に保存されます。"
    override val exifScrubAlsoTimeCheck = "撮影日時も同時に消去（通常はオフ推奨）"
    override val exifScrubConfirmBtn = "今すぐ消去"
    override val exifCatAll = "すべて"
    override val exifCatTime = "日時"
    override val exifCatLocation = "位置情報"
    override val exifCatCamera = "カメラ・光学"
    override val exifCatAuthor = "作成者・メモ"
    override val exifCatOther = "ファイル・画像"
    override val tmRefreshDesc = "履歴を更新"
    override val tmClearDesc = "履歴を消去"
    override val tmSummaryCount = "合計 %d 件のローカル復元スナップショット（いつでも無劣化復元可能）"
    override val tmEmptyTitle = "復元履歴はまだありません"
    override val tmEmptyBody = "「ギャラリー」での日時修復や「EXIF 編集」（プライバシー消去を含む）を実行すると、変更前の撮影日時・GPS・EXIF タグ・更新日時がここに自動保存され、ワンタップで無劣化復元できます。"
    override val tmRestoredTag = "  [復元済]"
    override val tmRestoredBtn = "復元済"
    override val tmRestoreBtn = "元に戻す"
    override val tmExifEditEntry = "EXIF 編集 (%s)"
    override val tmMoreTagsSuffix = " 他 %d 件"
    override val tmMoreFilesFormat = "... 他 %d ファイル"
    override val tmClearDialogTitle = "復元履歴をすべて消去しますか？"
    override val tmClearDialogBody = "%d 件のスナップショットを削除します（メディアファイル自体は削除されませんが、過去の変更を自動復元できなくなります）。"
    override val tmClearConfirmBtn = "すべて消去"
    override val settingsLangCardTitle = "表示言語 / Language"
    override val settingsBridgeCardTitle = "PC 連携（USB / Wi-Fi）"
    override val settingsBridgeRunning = "連携サービス稼働中（ポート %d）"
    override val settingsBridgeStartTitle = "Ktor PC 連携サービスを開始"
    override val settingsBridgeDesc = "有効にすると Windows 版「スマホ連携」から大画面でアルバム閲覧、10ms リモート日時修復、日時保持の直接転送が行えます。"
    override val settingsBridgeErrorPrefix = "エラー："
    override val settingsBridgeUsbHint = "• USB 直結：ケーブル接続後に PC 側で「USB ワンクリック接続」（PIN 不要の自動 adb forward）"
    override val settingsBridgeNoLanIp = "Wi-Fi LAN IP が見つかりません"
    override val settingsBridgeWifiLabel = "• Wi-Fi アドレス："
    override val settingsBridgePinLabel = "• 6 桁コード："
    override val settingsBridgeRefreshPinBtn = "コード更新"
    override val settingsBridgeClientsCount = "接続中の PC：%d 台"
    override val settingsBridgeRemoteRunning = "リモート実行中：%1\$s (%2\$d/%3\$d)"
    override val settingsThumbCardTitle = "高速サムネイルキャッシュ"
    override val settingsThumbStats = "キャッシュ済 %1\$d / %2\$d 件 · %3\$s"
    override val settingsThumbDesc = "閲覧した写真・動画は 64 分割キャッシュ（1 件約 4 KB）に自動保存されます。下のボタンで事前生成しておくと高速スクロールが即座に描画されます。"
    override val settingsThumbPreWarmRunning = "事前生成中：%1\$d / %2\$d（新規 %3\$d 件）"
    override val settingsThumbPreWarmDone = "✓ 全 %1\$d 件の確認完了（新規 %2\$d 件）"
    override val settingsThumbStopBtn = "停止"
    override val settingsThumbStartBtn = "全サムネイルを事前生成"
    override val settingsThumbClearBtn = "キャッシュ消去"
    override val settingsGalleryCardTitle = "ギャラリー＆ピッカー設定"
    override val settingsGridColsTitle = "デフォルト列数（ピンチズーム対応）"
    override val settingsMotionBadgeTitle = "モーションフォトバッジを表示"
    override val settingsMotionBadgeSub = "サムネイル左下にモーションフォトのバッジを表示します"
    override val settingsRealPathTitle = "アルバムに実フォルダパスを表示"
    override val settingsRealPathSub = "別名設定後も元のディスクパスを小さく表示します"
    override val settingsShowHiddenTitle = "非表示アルバムを表示"
    override val settingsShowHiddenSub = "アルバム長押しで個別に表示/非表示を切替できます"
    override val settingsAppearanceCardTitle = "テーマ外観"
    override val settingsThemeModeTitle = "テーマモード"
    override val settingsSeedColorTitle = "アクセントカラー"
    override val settingsColorPickerBtn = "カラーピッカー"
    override val settingsPermCardTitle = "権限ステータス"
    override val settingsPermAllFiles = "すべてのファイルへのアクセス（インプレース修復に必須）"
    override val settingsPermMediaLoc = "メディアの位置情報（元画像の GPS 読み取り）"
    override val settingsPermNotify = "通知権限（バックグラウンド進捗維持）"
    override val settingsPickerGuideCardTitle = "外部メディアピッカーの使い方"
    override val settingsPickerGuideBody = "本アプリはシステム外部ピッカーとして登録されています。他アプリで原本を選ぶ際「他のアプリで開く…」→「Shiori DCIM」を選ぶと、3〜8 列ピンチズーム＆年スライダーで素早く選べます。"
    override val settingsAboutCardTitle = "Shiori DCIM について"
    override val settingsAboutEdition = "Android 版"
    override val settingsAboutBody = "外部重量バイナリ不要 · ネイティブサムネイル管線 + 64 分割キャッシュ + Media3 ExoPlayer + 10ms MP4 インプレース修復 + Jetpack ExifInterface。"
}

fun androidStringsFor(language: AppLanguage): AndroidStrings = when (language) {
    AppLanguage.ZH_CN -> AndroidStringsZhCn
    AppLanguage.ZH_TW -> AndroidStringsZhTw
    AppLanguage.EN -> AndroidStringsEn
    AppLanguage.JA -> AndroidStringsJa
}

val LocalAndroidStrings = staticCompositionLocalOf<AndroidStrings> { AndroidStringsZhCn }

fun SmartCategory.label(as_: AndroidStrings): String = when (this) {
    SmartCategory.ALL -> as_.catAll
    SmartCategory.CAMERA -> as_.catCamera
    SmartCategory.VIDEO -> as_.catVideo
    SmartCategory.FAVORITES -> as_.catFavorites
    SmartCategory.SCREENSHOTS -> as_.catScreenshots
    SmartCategory.GIF -> as_.catGif
    SmartCategory.MOTION_PHOTO -> as_.catMotionPhoto
    SmartCategory.TRASH -> as_.catTrash
}

fun GallerySortMode.title(as_: AndroidStrings): String = when (this) {
    GallerySortMode.CAPTURE_DESC -> as_.sortCaptureDescTitle
    GallerySortMode.CAPTURE_ASC -> as_.sortCaptureAscTitle
    GallerySortMode.MODIFIED_DESC -> as_.sortModifiedDescTitle
    GallerySortMode.MODIFIED_ASC -> as_.sortModifiedAscTitle
    GallerySortMode.DATE_ADDED_DESC -> as_.sortDateAddedDescTitle
    GallerySortMode.NAME_ASC -> as_.sortNameAscTitle
}

fun GallerySortMode.shortLabel(as_: AndroidStrings): String = when (this) {
    GallerySortMode.CAPTURE_DESC -> as_.sortCaptureDescShort
    GallerySortMode.CAPTURE_ASC -> as_.sortCaptureAscShort
    GallerySortMode.MODIFIED_DESC -> as_.sortModifiedDescShort
    GallerySortMode.MODIFIED_ASC -> as_.sortModifiedAscShort
    GallerySortMode.DATE_ADDED_DESC -> as_.sortDateAddedDescShort
    GallerySortMode.NAME_ASC -> as_.sortNameAscShort
}

fun GallerySortMode.subtitle(as_: AndroidStrings): String = when (this) {
    GallerySortMode.CAPTURE_DESC -> as_.sortCaptureDescSub
    GallerySortMode.CAPTURE_ASC -> as_.sortCaptureAscSub
    GallerySortMode.MODIFIED_DESC -> as_.sortModifiedDescSub
    GallerySortMode.MODIFIED_ASC -> as_.sortModifiedAscSub
    GallerySortMode.DATE_ADDED_DESC -> as_.sortDateAddedDescSub
    GallerySortMode.NAME_ASC -> as_.sortNameAscSub
}

fun AndroidExifTagCategory.label(as_: AndroidStrings): String = when (this) {
    AndroidExifTagCategory.ALL -> as_.exifCatAll
    AndroidExifTagCategory.TIME -> as_.exifCatTime
    AndroidExifTagCategory.LOCATION -> as_.exifCatLocation
    AndroidExifTagCategory.CAMERA -> as_.exifCatCamera
    AndroidExifTagCategory.AUTHOR -> as_.exifCatAuthor
    AndroidExifTagCategory.OTHER -> as_.exifCatOther
}

fun androidOrientationLabel(code: Int, language: AppLanguage): String = when (language) {
    AppLanguage.ZH_CN -> when (code) {
        1 -> "正常 (0°)"
        6 -> "顺时针 90°"
        3 -> "旋转 180°"
        8 -> "逆时针 90°"
        2 -> "水平镜像"
        4 -> "垂直镜像"
        else -> "正常 (0°)"
    }
    AppLanguage.ZH_TW -> when (code) {
        1 -> "正常 (0°)"
        6 -> "順時針 90°"
        3 -> "旋轉 180°"
        8 -> "逆時針 90°"
        2 -> "水平鏡像"
        4 -> "垂直鏡像"
        else -> "正常 (0°)"
    }
    AppLanguage.EN -> when (code) {
        1 -> "Normal (0°)"
        6 -> "Rotate 90° CW"
        3 -> "Rotate 180°"
        8 -> "Rotate 90° CCW"
        2 -> "Flip Horizontal"
        4 -> "Flip Vertical"
        else -> "Normal (0°)"
    }
    AppLanguage.JA -> when (code) {
        1 -> "通常 (0°)"
        6 -> "時計回り 90°"
        3 -> "180° 回転"
        8 -> "反時計回り 90°"
        2 -> "左右反転"
        4 -> "上下反転"
        else -> "通常 (0°)"
    }
}
