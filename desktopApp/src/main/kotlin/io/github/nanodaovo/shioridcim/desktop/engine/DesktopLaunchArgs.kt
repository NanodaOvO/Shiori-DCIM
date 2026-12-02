package io.github.nanodaovo.shioridcim.desktop.engine

import kotlinx.serialization.Serializable
import java.io.File

/**
 * ============================================================================
 * M4.3.2 桌面端启动入参解析器（供 Windows 资源管理器右键菜单直达对应工作台）
 *
 * 支持形态：
 * - `--tab ios "D:\Photos\iPhone"`      → 打开「去iOS化」并自动预检
 * - `--tab repair "D:\Photos\Trips"`    → 打开「时间戳修复」并自动扫描
 * - `--tab exif "D:\Photos\IMG_01.jpg"` → 打开「EXIF 编辑」并自动读取该文件
 * - 直接传入一个或多个文件/文件夹路径（无 `--tab`）→ 单文件自动进 EXIF，文件夹或多文件进时间戳修复
 * ============================================================================
 */
@Serializable
enum class LaunchTargetTab {
    IOS_MIGRATION,
    TIMESTAMP_REPAIR,
    EXIF_EDITOR,
}

@Serializable
data class DesktopLaunchIntent(
    val id: Long = System.nanoTime(),
    val targetTab: LaunchTargetTab,
    val paths: List<String>,
) {
    fun existingFiles(): List<File> = paths.map { File(it) }.filter { it.exists() }
}

object DesktopLaunchArgs {

    fun parse(args: Array<String>): DesktopLaunchIntent? {
        if (args.isEmpty()) return null
        var explicitTab: LaunchTargetTab? = null
        val rawPaths = mutableListOf<String>()

        var i = 0
        while (i < args.size) {
            val token = args[i].trim()
            when {
                token.equals("--tab", ignoreCase = true) || token.equals("-t", ignoreCase = true) -> {
                    val next = args.getOrNull(i + 1)?.trim().orEmpty()
                    explicitTab = parseTabToken(next)
                    i += 2
                    continue
                }
                token.startsWith("--tab=", ignoreCase = true) -> {
                    explicitTab = parseTabToken(token.substringAfter('=').trim())
                }
                token.isNotEmpty() && !token.startsWith("--") -> {
                    val cleaned = sanitizeWindowsPathArg(token)
                    if (cleaned.isNotEmpty()) rawPaths += cleaned
                }
            }
            i++
        }

        if (rawPaths.isEmpty()) return null

        val resolvedTab = explicitTab ?: inferTabFromPaths(rawPaths)
        return DesktopLaunchIntent(
            id = System.nanoTime(),
            targetTab = resolvedTab,
            paths = rawPaths.distinct(),
        )
    }

    internal fun parseTabToken(raw: String): LaunchTargetTab? = when (raw.lowercase()) {
        "ios", "iconvert", "ios_migration" -> LaunchTargetTab.IOS_MIGRATION
        "repair", "timestamp", "timestamps", "batch", "batch_repair", "timestamp_repair" -> LaunchTargetTab.TIMESTAMP_REPAIR
        "exif", "exif_editor" -> LaunchTargetTab.EXIF_EDITOR
        else -> null
    }

    /**
     * 清理 Windows 资源管理器传参 `%1` / `%V` 遇驱动器根目录（如 `"D:\"`）时可能残留的尾部双引号
     */
    internal fun sanitizeWindowsPathArg(raw: String): String {
        var s = raw.trim()
        while (s.startsWith('"')) s = s.drop(1)
        while (s.endsWith('"')) s = s.dropLast(1)
        s = s.trim()
        // 兼容 "D:\" 被 Windows 解析为 "D:" 丢失反斜杠的情况
        if (s.length == 2 && s[0].isLetter() && s[1] == ':') {
            s = "$s\\"
        }
        return s
    }

    private fun inferTabFromPaths(paths: List<String>): LaunchTargetTab {
        if (paths.size == 1) {
            val f = File(paths.first())
            if (f.exists() && f.isFile) return LaunchTargetTab.EXIF_EDITOR
        }
        return LaunchTargetTab.TIMESTAMP_REPAIR
    }
}
