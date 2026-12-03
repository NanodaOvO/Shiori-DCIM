package io.github.nanodaovo.shioridcim.android.data

import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.TimeZone

/** 根据系统语言自动推断默认界面语言（首次启动无配置文件时使用） */
fun detectDefaultAppLanguage(locale: Locale = Locale.getDefault()): AppLanguage {
    val lang = locale.language.lowercase(Locale.ROOT)
    val country = locale.country.uppercase(Locale.ROOT)
    val script = locale.script
    return when {
        lang == "ja" -> AppLanguage.JA
        lang == "zh" && (script.equals("Hant", ignoreCase = true) || country in setOf("TW", "HK", "MO")) -> AppLanguage.ZH_TW
        lang == "zh" -> AppLanguage.ZH_CN
        else -> AppLanguage.EN
    }
}

/**
 * ============================================================================
 * Android 端本地用户偏好与相册自定义别名配置（纯 JSON 持久化，零数据库负担）
 *
 * 【破解小米相册伪更名痛点】
 * 绝不擅自改写手机磁盘上的真实文件夹名（防微信/QQ/相机下次存图新建重复目录）；
 * 而是通过本配置文件把「自定义显示别名 / 置顶排序 / 隐藏干扰目录」安全保存在 App 私有目录中！
 * ============================================================================
 */
@Serializable
data class AndroidUserPrefs(
    /** 界面语言（支持简中 / 繁中 / English / 日本語，实时热切换） */
    val language: AppLanguage = AppLanguage.ZH_CN,
    /** 明暗主题模式（默认跟随系统） */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 主题种子色 Hex（默认海蓝 #1867C0，与桌面端视觉同源） */
    val seedColorHex: String = "#1867C0",
    /** 默认时区偏移（分钟），默认自动读取本机时区 */
    val defaultTzOffsetMinutes: Int = TimeZone.getDefault().rawOffset / 60_000,
    /** 相册网格默认列数（支持 3 / 4 / 5 / 6 / 8 列自由缩放并自动记忆） */
    val gridColumns: Int = 4,
    /** 显示动态照片角标（默认开启，在缩略图左下角清晰标出 Motion Photo 动态照片） */
    val showMotionPhotoBadge: Boolean = true,
    /** 是否在相册卡片下方用极小灰字展示真实磁盘路径（方便对照真实目录） */
    val showRealFolderPath: Boolean = true,
    /** 是否在相册列表显示被隐藏的干扰目录 */
    val showHiddenAlbums: Boolean = false,
    /** 相册无损自定义别名映射：bucketId.toString() -> 用户自定义名称 */
    val albumAliases: Map<String, String> = emptyMap(),
    /** 置顶相册 bucketId 集合 */
    val pinnedBucketIds: Set<String> = emptySet(),
    /** 隐藏相册 bucketId 集合 */
    val hiddenBucketIds: Set<String> = emptySet(),
    /** 本地兜底收藏 ID 集合（仅用于 Android 10 及以下或系统 MediaStore 写入受限时的降级兜底；Android 11+ 以 MediaStore.IS_FAVORITE 为唯一真相源） */
    val localFavoriteIds: Set<Long> = emptySet(),
    /** M4.1.2 一次性迁移标记：Android 11+ 清理旧版双写残留的 localFavoriteIds，回归标准 MediaStore.IS_FAVORITE 单轨 */
    val standardMediaStoreFavoritesMigrated: Boolean = false,
    /** 用户在相册排序模式下手动拖拽定制的相册顺序（bucketId.toString() 有序列表；空列表表示默认按数量排序） */
    val customAlbumOrderIds: List<String> = emptyList(),
    /** 图库媒体列表排序模式（默认拍摄时间降序） */
    val gallerySortMode: GallerySortMode = GallerySortMode.CAPTURE_DESC,
)

/** 本地 JSON 偏好读写器 */
class AndroidPrefsStore(
    private val storageFile: File,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): AndroidUserPrefs {
        if (!storageFile.exists()) return AndroidUserPrefs(language = detectDefaultAppLanguage())
        return runCatching {
            val loaded = json.decodeFromString<AndroidUserPrefs>(storageFile.readText(Charsets.UTF_8))
            val safeCols = if (loaded.gridColumns in GalleryOrganizer.GRID_COLUMN_STEPS) loaded.gridColumns else 4
            loaded.copy(gridColumns = safeCols)
        }.getOrDefault(AndroidUserPrefs(language = detectDefaultAppLanguage()))
    }

    fun save(prefs: AndroidUserPrefs) {
        runCatching {
            storageFile.parentFile?.mkdirs()
            storageFile.writeText(json.encodeToString(prefs), Charsets.UTF_8)
        }
    }
}
