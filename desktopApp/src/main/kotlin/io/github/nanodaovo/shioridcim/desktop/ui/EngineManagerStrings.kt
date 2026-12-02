package io.github.nanodaovo.shioridcim.desktop.ui

import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopAppPaths
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSourceKind

/**
 * ============================================================================
 * M4.3 桌面端引擎管理与纯便携路径四语词典（独立接口，零 JVM 255 参数限制）
 * ============================================================================
 */
interface EngineManagerStrings {
    val portableDataTitle: String
    val portableDataSubtitle: String
    val openDataDirBtn: String
    val modePortablePackaged: String
    val modeDevWorkspace: String
    val modeCustomOverride: String

    val engineSectionTitle: String
    val engineSectionSubtitle: String
    val mirrorPrefixLabel: String
    val mirrorPrefixHint: String
    val saveMirrorBtn: String
    val probingLabel: String

    val recommendedBadge: String
    val optionalBadge: String
    val sourceManaged: String
    val sourceBundled: String
    val sourceSystem: String
    val sourceCustomOverride: String
    val sourceCustomDir: String
    val sourceMissing: String

    val downloadBtn: String
    val updateRedownloadBtn: String
    val importZipBtn: String
    val useMyProgramBtn: String
    val websiteBtn: String
    val locateBtn: String
    val removeManagedBtn: String
    val resetOverrideBtn: String
    val cancelDownloadBtn: String

    val stageResolving: String
    val stageDownloading: String
    val stageExtracting: String
    val stageVerifying: String

    val newerSystemBannerPrefix: String
    val switchToNewerBtn: String
    val legacyCustomDirToggle: String
    val goInstallEngineBtn: String
    val missingEngineHintPrefix: String

    // M4.3.2 Windows 资源管理器右键菜单设置
    val contextMenuTitle: String
    val contextMenuSubtitle: String
    val contextMenuSwitchLabel: String
    val contextMenuPlacementLabel: String
    val contextMenuPlacementMoreOptions: String
    val contextMenuPlacementTopLevelPlanned: String
    val contextMenuTopLevelPlannedHint: String
    val contextMenuPreviewDesc: String
    val contextMenuStatusRegistered: String
    val contextMenuStatusUnregistered: String

    // M4.3.3 桌面与开始菜单快捷方式设置
    val shortcutsTitle: String
    val shortcutsSubtitle: String
    val desktopShortcutLabel: String
    val desktopShortcutHint: String
    val startMenuShortcutLabel: String
    val startMenuShortcutHint: String
    val shortcutStatusCreated: String
    val shortcutStatusNotCreated: String

    // M4.4 Lite 首启引擎勾选引导弹窗
    val onboardingTitle: String
    val onboardingSubtitle: String
    val onboardingSelectRecommendedBtn: String
    val onboardingSelectAllMissingBtn: String
    val onboardingSkipBtn: String
    val onboardingInstallSelectedBtn: String
    val onboardingWizardBtn: String
    val onboardingAlreadyReadyPrefix: String

    fun engineCapability(engine: EngineId): String
    fun engineScopeTags(engine: EngineId): String
    fun sourceLabel(source: EngineSourceKind): String = when (source) {
        EngineSourceKind.MANAGED_PORTABLE -> sourceManaged
        EngineSourceKind.BUNDLED -> sourceBundled
        EngineSourceKind.SYSTEM -> sourceSystem
        EngineSourceKind.CUSTOM_OVERRIDE -> sourceCustomOverride
        EngineSourceKind.CUSTOM_DIR -> sourceCustomDir
        EngineSourceKind.MISSING -> sourceMissing
    }
    fun runtimeModeLabel(mode: DesktopAppPaths.DataRootMode): String = when (mode) {
        DesktopAppPaths.DataRootMode.PORTABLE_PACKAGED -> modePortablePackaged
        DesktopAppPaths.DataRootMode.DEV_WORKSPACE -> modeDevWorkspace
        DesktopAppPaths.DataRootMode.CUSTOM_OVERRIDE -> modeCustomOverride
    }
}

fun engineStringsFor(language: AppLanguage): EngineManagerStrings = when (language) {
    AppLanguage.ZH_CN -> EngineStringsZhCn
    AppLanguage.ZH_TW -> EngineStringsZhTw
    AppLanguage.EN -> EngineStringsEn
    AppLanguage.JA -> EngineStringsJa
}

private object EngineStringsZhCn : EngineManagerStrings {
    override val portableDataTitle = "便携数据目录（零 C 盘写入）"
    override val portableDataSubtitle = "配置、时光机快照、缩略图缓存、下载的引擎与临时文件全部透明存放在此目录内。"
    override val openDataDirBtn = "打开数据目录"
    override val modePortablePackaged = "便携模式"
    override val modeDevWorkspace = "开发便携目录"
    override val modeCustomOverride = "自定义数据目录"

    override val engineSectionTitle = "引擎管理（零服务端 · 官方直链按需安装）"
    override val engineSectionSubtitle = "按需直连上游官方源下载至便携 tools 目录，或离线导入 .zip / 指认本机已有程序。"
    override val mirrorPrefixLabel = "可选下载加速 / GitHub 镜像前缀（留空直连官方源，自动继承系统代理）"
    override val mirrorPrefixHint = "例：https://gh-proxy.com/ ；仅作用于 GitHub 官方发布源，留空则直接连接官网。"
    override val saveMirrorBtn = "保存"
    override val probingLabel = "正在检测版本..."

    override val recommendedBadge = "推荐"
    override val optionalBadge = "按需"
    override val sourceManaged = "便携目录"
    override val sourceBundled = "内置"
    override val sourceSystem = "系统环境"
    override val sourceCustomOverride = "手动指认"
    override val sourceCustomDir = "自定义目录"
    override val sourceMissing = "未安装"

    override val downloadBtn = "在线下载"
    override val updateRedownloadBtn = "重新下载"
    override val importZipBtn = "导入 .zip…"
    override val useMyProgramBtn = "使用我的程序…"
    override val websiteBtn = "官网"
    override val locateBtn = "定位"
    override val removeManagedBtn = "移除"
    override val resetOverrideBtn = "恢复默认"
    override val cancelDownloadBtn = "取消"

    override val stageResolving = "正在解析官方最新版本链接..."
    override val stageDownloading = "正在下载"
    override val stageExtracting = "正在安全解压并装配运行库..."
    override val stageVerifying = "正在冒烟校验可执行文件..."

    override val newerSystemBannerPrefix = "电脑上检测到更新版本"
    override val switchToNewerBtn = "一键改用"
    override val legacyCustomDirToggle = "高级：旧版公共工具目录"
    override val goInstallEngineBtn = "去设置安装 →"
    override val missingEngineHintPrefix = "未检测到所需引擎："

    override val contextMenuTitle = "Windows 资源管理器右键菜单（免管理员）"
    override val contextMenuSubtitle = "仅写入当前用户注册表 HKCU，无需管理员权限；关闭开关即可一键彻底清理零残留。"
    override val contextMenuSwitchLabel = "在右键菜单中显示 Shiori DCIM"
    override val contextMenuPlacementLabel = "菜单展示位置"
    override val contextMenuPlacementMoreOptions = "显示更多选项（稳健纯净 · Win10 直出一级）"
    override val contextMenuPlacementTopLevelPlanned = "Win11 一级菜单（待办 · 需开发者模式）"
    override val contextMenuTopLevelPlannedHint = "Win11 现代一级菜单需原生 COM 扩展与 Sparse 包（依赖开发者模式或签名证书），已列入后续 TODO。"
    override val contextMenuPreviewDesc = "悬停展开：文件夹显示「去iOS化 / 时间戳修复」；单文件显示「去iOS化 / 时间戳修复 / EXIF 编辑」。"
    override val contextMenuStatusRegistered = "已注册至当前用户右键菜单"
    override val contextMenuStatusUnregistered = "未注册（已保持系统干净）"

    override val shortcutsTitle = "桌面与开始菜单快捷方式（免管理员）"
    override val shortcutsSubtitle = "严格读取系统当前用户目录，绝不硬编码路径；关闭开关即刻删除 .lnk 零残留。"
    override val desktopShortcutLabel = "添加快捷方式到桌面"
    override val desktopShortcutHint = "在当前用户桌面创建 Shiori DCIM.lnk 图标。"
    override val startMenuShortcutLabel = "添加到开始菜单（所有应用）"
    override val startMenuShortcutHint = "写入当前用户 Start Menu\\Programs，按 Win 键可直接搜索 Shiori 启动。"
    override val shortcutStatusCreated = "已创建"
    override val shortcutStatusNotCreated = "未创建"

    override val onboardingTitle = "欢迎使用 Shiori DCIM — 按需安装运行引擎"
    override val onboardingSubtitle = "检测到部分外部引擎尚未安装。勾选你需要的功能组件，软件将直连官方源下载至便携目录（绝不写入 C 盘），也可先跳过稍后在「设置」安装或离线导入 .zip。"
    override val onboardingSelectRecommendedBtn = "仅选推荐"
    override val onboardingSelectAllMissingBtn = "全选未安装"
    override val onboardingSkipBtn = "暂不安装，直接进入"
    override val onboardingInstallSelectedBtn = "一键下载并安装"
    override val onboardingWizardBtn = "首启向导"
    override val onboardingAlreadyReadyPrefix = "已就绪"

    override fun engineCapability(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "读写全格式图片/视频 EXIF、GPS、时区与实况元数据克隆（单文件 EXIF 与时间戳修复核心）。"
        EngineId.FFMPEG -> "iOS MOV 无损转 MP4、实况视频流提取与桌面端视频首帧缩略图解码（纯 MP4 改时间不依赖它）。"
        EngineId.IMAGEMAGICK -> "iOS HEIC / HEIF 转高画质 JPG 与桌面端 HEIC / RAW 缩略图预览（不处理 HEIC 可不装）。"
        EngineId.ADB -> "USB 一键直连手机图库（adb forward）与去iOS化 ADB 直推手机（纯 Wi-Fi 联机不依赖它）。"
    }

    override fun engineScopeTags(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "EXIF 编辑 · 时间戳修复 · 去iOS化"
        EngineId.FFMPEG -> "去iOS化 · 视频缩略图"
        EngineId.IMAGEMAGICK -> "去iOS化 (HEIC) · HEIC 缩略图"
        EngineId.ADB -> "手机联机 (USB) · ADB 直推"
    }
}

private object EngineStringsZhTw : EngineManagerStrings {
    override val portableDataTitle = "可攜資料目錄（零 C 槽寫入）"
    override val portableDataSubtitle = "設定、時光機快照、縮圖快取、下載的引擎與暫存檔全部透明存放於此目錄。"
    override val openDataDirBtn = "開啟資料目錄"
    override val modePortablePackaged = "可攜模式"
    override val modeDevWorkspace = "開發可攜目錄"
    override val modeCustomOverride = "自訂資料目錄"

    override val engineSectionTitle = "引擎管理（零後端 · 官方直鏈按需安裝）"
    override val engineSectionSubtitle = "按需直連上游官方來源下載至可攜 tools 目錄，或離線匯入 .zip / 指定本機既有程式。"
    override val mirrorPrefixLabel = "選用下載加速 / GitHub 鏡像前綴（留空直連官方源，自動繼承系統代理）"
    override val mirrorPrefixHint = "例：https://gh-proxy.com/ ；僅作用於 GitHub 官方發佈源，留空則直接連線官網。"
    override val saveMirrorBtn = "儲存"
    override val probingLabel = "正在偵測版本..."

    override val recommendedBadge = "推薦"
    override val optionalBadge = "按需"
    override val sourceManaged = "可攜目錄"
    override val sourceBundled = "內建"
    override val sourceSystem = "系統環境"
    override val sourceCustomOverride = "手動指定"
    override val sourceCustomDir = "自訂目錄"
    override val sourceMissing = "未安裝"

    override val downloadBtn = "線上下載"
    override val updateRedownloadBtn = "重新下載"
    override val importZipBtn = "匯入 .zip…"
    override val useMyProgramBtn = "使用我的程式…"
    override val websiteBtn = "官網"
    override val locateBtn = "定位"
    override val removeManagedBtn = "移除"
    override val resetOverrideBtn = "恢復預設"
    override val cancelDownloadBtn = "取消"

    override val stageResolving = "正在解析官方最新版本連結..."
    override val stageDownloading = "正在下載"
    override val stageExtracting = "正在安全解壓並組裝執行庫..."
    override val stageVerifying = "正在驗證可執行檔..."

    override val newerSystemBannerPrefix = "電腦上偵測到更新版本"
    override val switchToNewerBtn = "一鍵改用"
    override val legacyCustomDirToggle = "進階：舊版共用工具目錄"
    override val goInstallEngineBtn = "前往設定安裝 →"
    override val missingEngineHintPrefix = "未偵測到所需引擎："

    override val contextMenuTitle = "Windows 檔案總管右鍵選單（免系統管理員）"
    override val contextMenuSubtitle = "僅寫入目前使用者登錄檔 HKCU，無需系統管理員權限；關閉開關即可一鍵徹底清除零殘留。"
    override val contextMenuSwitchLabel = "在右鍵選單中顯示 Shiori DCIM"
    override val contextMenuPlacementLabel = "選單顯示位置"
    override val contextMenuPlacementMoreOptions = "顯示更多選項（穩健純淨 · Win10 直出一級）"
    override val contextMenuPlacementTopLevelPlanned = "Win11 一級選單（待辦 · 需開發人員模式）"
    override val contextMenuTopLevelPlannedHint = "Win11 現代一級選單需原生 COM 擴充與 Sparse 封裝（依賴開發人員模式或簽章憑證），已列入後續 TODO。"
    override val contextMenuPreviewDesc = "懸停展開：資料夾顯示「去iOS化 / 時間戳修復」；單檔顯示「去iOS化 / 時間戳修復 / EXIF 編輯」。"
    override val contextMenuStatusRegistered = "已註冊至目前使用者右鍵選單"
    override val contextMenuStatusUnregistered = "未註冊（保持系統乾淨）"

    override val shortcutsTitle = "桌面與開始功能表捷徑（免系統管理員）"
    override val shortcutsSubtitle = "動態讀取目前使用者系統目錄，絕不寫死路徑；關閉開關即刻刪除 .lnk 零殘留。"
    override val desktopShortcutLabel = "新增捷徑到桌面"
    override val desktopShortcutHint = "於目前使用者桌面建立 Shiori DCIM.lnk 圖示。"
    override val startMenuShortcutLabel = "新增到開始功能表（所有應用程式）"
    override val startMenuShortcutHint = "寫入目前使用者 Start Menu\\Programs，按 Win 鍵即可直接搜尋 Shiori 啟動。"
    override val shortcutStatusCreated = "已建立"
    override val shortcutStatusNotCreated = "未建立"

    override val onboardingTitle = "歡迎使用 Shiori DCIM — 按需安裝執行引擎"
    override val onboardingSubtitle = "偵測到部分外部引擎尚未安裝。勾選你需要的功能元件，軟體將直連官方源下載至可攜目錄（絕不寫入 C 槽），也可先跳過稍後在「設定」安裝或離線匯入 .zip。"
    override val onboardingSelectRecommendedBtn = "僅選推薦"
    override val onboardingSelectAllMissingBtn = "全選未安裝"
    override val onboardingSkipBtn = "暫不安裝，直接進入"
    override val onboardingInstallSelectedBtn = "一鍵下載並安裝"
    override val onboardingWizardBtn = "首次精靈"
    override val onboardingAlreadyReadyPrefix = "已就緒"

    override fun engineCapability(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "讀寫全格式圖片/影片 EXIF、GPS、時區與實況中繼資料複製（單檔 EXIF 與時間戳修復核心）。"
        EngineId.FFMPEG -> "iOS MOV 無損轉 MP4、實況影片流提取與桌面端影片首幀縮圖解碼（純 MP4 改時間不依賴它）。"
        EngineId.IMAGEMAGICK -> "iOS HEIC / HEIF 轉高畫質 JPG 與桌面端 HEIC / RAW 縮圖預覽（不處理 HEIC 可免裝）。"
        EngineId.ADB -> "USB 一鍵直連手機圖庫（adb forward）與去iOS化 ADB 直推手機（純 Wi-Fi 連線不依賴它）。"
    }

    override fun engineScopeTags(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "EXIF 編輯 · 時間戳修復 · 去iOS化"
        EngineId.FFMPEG -> "去iOS化 · 影片縮圖"
        EngineId.IMAGEMAGICK -> "去iOS化 (HEIC) · HEIC 縮圖"
        EngineId.ADB -> "手機連線 (USB) · ADB 直推"
    }
}

private object EngineStringsEn : EngineManagerStrings {
    override val portableDataTitle = "Portable Data Folder (Zero C: Drive Pollution)"
    override val portableDataSubtitle = "Settings, Time Machine snapshots, thumbnail cache, downloaded engines, and temp files all live transparently here."
    override val openDataDirBtn = "Open Data Folder"
    override val modePortablePackaged = "Portable"
    override val modeDevWorkspace = "Dev Portable"
    override val modeCustomOverride = "Custom Data Dir"

    override val engineSectionTitle = "Engine Manager (Zero-Backend · Official Direct Downloads)"
    override val engineSectionSubtitle = "Download engines on demand from official upstream releases into portable tools/, import an offline .zip, or point to your own binary."
    override val mirrorPrefixLabel = "Optional Download Mirror / GitHub Proxy Prefix (blank = direct official source, inherits system proxy)"
    override val mirrorPrefixHint = "e.g. https://gh-proxy.com/ — applied to GitHub release URLs only; leave blank for direct download."
    override val saveMirrorBtn = "Save"
    override val probingLabel = "Probing versions..."

    override val recommendedBadge = "Recommended"
    override val optionalBadge = "Optional"
    override val sourceManaged = "Portable"
    override val sourceBundled = "Bundled"
    override val sourceSystem = "System"
    override val sourceCustomOverride = "Custom"
    override val sourceCustomDir = "Legacy Dir"
    override val sourceMissing = "Not Installed"

    override val downloadBtn = "Download"
    override val updateRedownloadBtn = "Re-download"
    override val importZipBtn = "Import .zip…"
    override val useMyProgramBtn = "Use My Binary…"
    override val websiteBtn = "Website"
    override val locateBtn = "Locate"
    override val removeManagedBtn = "Remove"
    override val resetOverrideBtn = "Reset"
    override val cancelDownloadBtn = "Cancel"

    override val stageResolving = "Resolving latest official release URL..."
    override val stageDownloading = "Downloading"
    override val stageExtracting = "Extracting & assembling runtime files..."
    override val stageVerifying = "Running executable verification..."

    override val newerSystemBannerPrefix = "Newer version found on this PC"
    override val switchToNewerBtn = "Switch to Newer"
    override val legacyCustomDirToggle = "Advanced: Legacy shared tools folder"
    override val goInstallEngineBtn = "Install in Settings →"
    override val missingEngineHintPrefix = "Missing engine:"

    override val contextMenuTitle = "Windows Explorer Context Menu (No Admin Needed)"
    override val contextMenuSubtitle = "Writes strictly to per-user HKCU registry with zero UAC elevation; turn off to cleanly remove all entries."
    override val contextMenuSwitchLabel = "Show Shiori DCIM in Explorer context menu"
    override val contextMenuPlacementLabel = "Menu placement"
    override val contextMenuPlacementMoreOptions = "Show more options (Clean & Portable · Top-level on Win10)"
    override val contextMenuPlacementTopLevelPlanned = "Win11 Top-Level (Planned · Needs Developer Mode)"
    override val contextMenuTopLevelPlannedHint = "Windows 11 modern top-level menu requires a native COM extension + Sparse MSIX package (tracked in TODO)."
    override val contextMenuPreviewDesc = "Hover submenu: Folders show \"iConvert / Timestamps\"; Files show \"iConvert / Timestamps / EXIF\"."
    override val contextMenuStatusRegistered = "Registered in per-user context menu"
    override val contextMenuStatusUnregistered = "Not registered (system untouched)"

    override val shortcutsTitle = "Desktop & Start Menu Shortcuts (No Admin Needed)"
    override val shortcutsSubtitle = "Resolves per-user Windows KnownFolders dynamically; turning off deletes the .lnk with zero residue."
    override val desktopShortcutLabel = "Add shortcut to Desktop"
    override val desktopShortcutHint = "Creates Shiori DCIM.lnk on your current Desktop."
    override val startMenuShortcutLabel = "Add to Start Menu (All Apps)"
    override val startMenuShortcutHint = "Places Shiori DCIM.lnk in per-user Start Menu\\Programs so Windows Search finds it instantly."
    override val shortcutStatusCreated = "Created"
    override val shortcutStatusNotCreated = "Not Created"

    override val onboardingTitle = "Welcome to Shiori DCIM — Optional Engine Setup"
    override val onboardingSubtitle = "Some optional engines are not installed yet. Check what you need to download directly from official releases into the portable data folder (zero C: drive pollution), or skip and install / import .zip later in Settings."
    override val onboardingSelectRecommendedBtn = "Recommended Only"
    override val onboardingSelectAllMissingBtn = "Select All Missing"
    override val onboardingSkipBtn = "Skip for Now"
    override val onboardingInstallSelectedBtn = "Download & Install"
    override val onboardingWizardBtn = "Setup Wizard"
    override val onboardingAlreadyReadyPrefix = "Ready"

    override fun engineCapability(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "Full EXIF/GPS/timezone read-write for photos & videos plus Live Photo metadata cloning."
        EngineId.FFMPEG -> "Lossless iOS MOV → MP4 remuxing, Live Photo video extraction, and video thumbnail decoding."
        EngineId.IMAGEMAGICK -> "iOS HEIC/HEIF → high-quality JPG conversion and desktop HEIC/RAW thumbnail preview."
        EngineId.ADB -> "USB 1-click phone link (adb forward) and ADB push bypassing Windows MTP."
    }

    override fun engineScopeTags(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "EXIF Editor · Timestamp Repair · iConvert"
        EngineId.FFMPEG -> "iConvert · Video Thumbs"
        EngineId.IMAGEMAGICK -> "iConvert (HEIC) · HEIC Thumbs"
        EngineId.ADB -> "Phone Link (USB) · ADB Push"
    }
}

private object EngineStringsJa : EngineManagerStrings {
    override val portableDataTitle = "ポータブルデータフォルダ（C ドライブ無汚染）"
    override val portableDataSubtitle = "設定、復元履歴、サムネイルキャッシュ、ダウンロード済みエンジン、一時ファイルをすべてここに一元保存します。"
    override val openDataDirBtn = "フォルダを開く"
    override val modePortablePackaged = "ポータブル"
    override val modeDevWorkspace = "開発ポータブル"
    override val modeCustomOverride = "カスタム指定"

    override val engineSectionTitle = "エンジン管理（サーバーレス・公式直リンク導入）"
    override val engineSectionSubtitle = "必要なエンジンのみ公式配布元からポータブル tools へ導入。オフライン .zip 読込や既存バイナリ指定にも対応。"
    override val mirrorPrefixLabel = "ダウンロード高速化 / GitHub ミラー接頭辞（任意・空欄で公式直結、システムプロキシ自動継承）"
    override val mirrorPrefixHint = "例: https://gh-proxy.com/（GitHub リリース URL にのみ適用。空欄なら公式サイトへ直接接続）"
    override val saveMirrorBtn = "保存"
    override val probingLabel = "バージョン確認中..."

    override val recommendedBadge = "推奨"
    override val optionalBadge = "任意"
    override val sourceManaged = "ポータブル"
    override val sourceBundled = "同梱"
    override val sourceSystem = "システム"
    override val sourceCustomOverride = "手動指定"
    override val sourceCustomDir = "旧共通フォルダ"
    override val sourceMissing = "未導入"

    override val downloadBtn = "オンライン導入"
    override val updateRedownloadBtn = "再ダウンロード"
    override val importZipBtn = ".zip を読込…"
    override val useMyProgramBtn = "既存を指定…"
    override val websiteBtn = "公式"
    override val locateBtn = "場所を開く"
    override val removeManagedBtn = "削除"
    override val resetOverrideBtn = "規定に戻す"
    override val cancelDownloadBtn = "中止"

    override val stageResolving = "公式最新版の URL を取得中..."
    override val stageDownloading = "ダウンロード中"
    override val stageExtracting = "安全に展開してランタイムを構成中..."
    override val stageVerifying = "実行ファイルの動作検証中..."

    override val newerSystemBannerPrefix = "PC 内に新しいバージョンを検出"
    override val switchToNewerBtn = "最新版へ切替"
    override val legacyCustomDirToggle = "詳細：旧共通ツールフォルダ"
    override val goInstallEngineBtn = "設定で導入 →"
    override val missingEngineHintPrefix = "未導入エンジン："

    override val contextMenuTitle = "Windows エクスプローラー右クリックメニュー（管理者不要）"
    override val contextMenuSubtitle = "ユーザー専用 HKCU レジストリのみ使用（UAC 不要）。オフにすると痕跡なく完全削除されます。"
    override val contextMenuSwitchLabel = "右クリックメニューに Shiori DCIM を表示"
    override val contextMenuPlacementLabel = "表示位置"
    override val contextMenuPlacementMoreOptions = "その他のオプションを表示（安全・Win10 は第一階層）"
    override val contextMenuPlacementTopLevelPlanned = "Win11 第一階層（予定・開発者モード要）"
    override val contextMenuTopLevelPlannedHint = "Win11 新第一階層メニューには COM 拡張 DLL と Sparse MSIX パッケージが必要なため TODO に登録済みです。"
    override val contextMenuPreviewDesc = "ホバー展開：フォルダは「脱iOS化 / 日時修復」、ファイルは「脱iOS化 / 日時修復 / EXIF 編集」を表示。"
    override val contextMenuStatusRegistered = "現在のユーザーの右クリックメニューに登録済み"
    override val contextMenuStatusUnregistered = "未登録（システム変更なし）"

    override val shortcutsTitle = "デスクトップ / スタートメニュー ショートカット（管理者不要）"
    override val shortcutsSubtitle = "Windows 既知フォルダを動的取得して配置します。オフにすると .lnk を即座に削除し痕跡を残しません。"
    override val desktopShortcutLabel = "デスクトップにショートカットを作成"
    override val desktopShortcutHint = "現在のデスクトップに Shiori DCIM.lnk を作成します。"
    override val startMenuShortcutLabel = "スタートメニューに追加（すべてのアプリ）"
    override val startMenuShortcutHint = "ユーザー専用 Start Menu\\Programs に配置し、Win キー検索から即起動できます。"
    override val shortcutStatusCreated = "作成済み"
    override val shortcutStatusNotCreated = "未作成"

    override val onboardingTitle = "Shiori DCIM へようこそ — エンジンの初期セットアップ"
    override val onboardingSubtitle = "未導入の外部エンジンがあります。必要な機能を選んで公式配布元からポータブルフォルダへ直接導入できます（C ドライブ無汚染）。後ほど「設定」から導入や .zip 読込も可能です。"
    override val onboardingSelectRecommendedBtn = "推奨のみ"
    override val onboardingSelectAllMissingBtn = "未導入を全選択"
    override val onboardingSkipBtn = "あとで設定する"
    override val onboardingInstallSelectedBtn = "選択した項目を導入"
    override val onboardingWizardBtn = "初期ガイド"
    override val onboardingAlreadyReadyPrefix = "導入済み"

    override fun engineCapability(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "画像・動画の EXIF / GPS / タイムゾーン読み書きおよび Live Photos メタデータ複製の中核。"
        EngineId.FFMPEG -> "iOS MOV の無劣化 MP4 化、Live Photos 動画抽出、動画サムネイル生成（MP4 日時修正単体は不要）。"
        EngineId.IMAGEMAGICK -> "iOS HEIC / HEIF の高画質 JPG 変換と HEIC / RAW サムネイル表示（HEIC 未使用なら不要）。"
        EngineId.ADB -> "USB ワンクリック連携（adb forward）と MTP 回避の ADB 転送（Wi-Fi 連携のみなら不要）。"
    }

    override fun engineScopeTags(engine: EngineId): String = when (engine) {
        EngineId.EXIFTOOL -> "EXIF 編集・日時修復・脱iOS化"
        EngineId.FFMPEG -> "脱iOS化・動画サムネイル"
        EngineId.IMAGEMAGICK -> "脱iOS化 (HEIC)・HEIC サムネイル"
        EngineId.ADB -> "スマホ連携 (USB)・ADB 転送"
    }
}
