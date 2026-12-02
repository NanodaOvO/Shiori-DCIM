package io.github.nanodaovo.shioridcim.desktop.engine

import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * ============================================================================
 * 桌面端个性化配置持久化管理器（保存界面语言、浅色/深色模式、主题强调色、时区与自定义工具路径）
 *
 * 默认存储位置：由 `DesktopAppPaths.settingsFile()` 管理的便携目录 `settings.json`
 * ============================================================================
 */
class SettingsManager(
    private val storageFile: File = defaultSettingsFile(),
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 读取已保存的配置，若文件不存在或损坏则安全回退默认值 */
    fun load(): AppSettings {
        if (!storageFile.exists()) return AppSettings()
        val rawText = runCatching { storageFile.readText(Charsets.UTF_8) }.getOrNull() ?: return AppSettings()
        val decoded = runCatching {
            json.decodeFromString<AppSettings>(rawText)
        }.getOrDefault(AppSettings())

        // 一次性迁移：将旧版（< v3）settings.json 中偏窄的默认分栏比统一升级为 M4.1.2 标准黄金比例（批量 67:33 / EXIF 61:39）
        // 升级写入 layoutPrefsVersion = 3 后，用户后续任何手动拖拽都将永久保留不再覆盖
        val hasVersionField = rawText.contains("\"layoutPrefsVersion\"")
        val needsMigration = !hasVersionField || decoded.layoutPrefsVersion < AppSettings.CURRENT_LAYOUT_PREFS_VERSION
        return if (needsMigration) {
            val migrated = decoded.copy(
                batchSplitRatio = AppSettings.DEFAULT_BATCH_SPLIT_RATIO,
                exifSplitRatio = AppSettings.DEFAULT_EXIF_SPLIT_RATIO,
                layoutPrefsVersion = AppSettings.CURRENT_LAYOUT_PREFS_VERSION,
            )
            runCatching { save(migrated) }
            migrated
        } else {
            decoded
        }
    }

    /** 持久化保存配置到磁盘 */
    fun save(settings: AppSettings) {
        storageFile.parentFile?.mkdirs()
        storageFile.writeText(json.encodeToString(settings), Charsets.UTF_8)
    }

    companion object {
        fun defaultSettingsFile(): File = DesktopAppPaths.settingsFile()
    }
}
