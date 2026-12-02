package io.github.nanodaovo.shioridcim.android

import io.github.nanodaovo.shioridcim.android.data.AndroidMediaItem
import io.github.nanodaovo.shioridcim.android.data.AndroidPrefsStore
import io.github.nanodaovo.shioridcim.android.data.AndroidUserPrefs
import io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache
import io.github.nanodaovo.shioridcim.android.data.FastThumbRequest
import io.github.nanodaovo.shioridcim.android.data.GalleryOrganizer
import io.github.nanodaovo.shioridcim.android.data.GallerySortMode
import io.github.nanodaovo.shioridcim.android.data.SmartCategory
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifEditorEngine
import io.github.nanodaovo.shioridcim.android.engine.AndroidExifTagCategory
import io.github.nanodaovo.shioridcim.android.engine.AndroidMetadataWriter
import io.github.nanodaovo.shioridcim.android.engine.AndroidUndoManager
import io.github.nanodaovo.shioridcim.android.ui.AndroidUiIcons
import io.github.nanodaovo.shioridcim.android.ui.androidOrientationLabel
import io.github.nanodaovo.shioridcim.android.ui.androidStringsFor
import io.github.nanodaovo.shioridcim.android.ui.label
import io.github.nanodaovo.shioridcim.android.ui.parseAndroidDateTimeInput
import io.github.nanodaovo.shioridcim.android.ui.shortLabel
import io.github.nanodaovo.shioridcim.android.ui.subtitle
import io.github.nanodaovo.shioridcim.android.ui.title
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.core.domain.UndoBatchRecord
import io.github.nanodaovo.shioridcim.core.domain.UndoFileSnapshot
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.ui.icons.AppIcons
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * ============================================================================
 * M3.1 Android 极简大相册与外部选图器核心逻辑纯 JVM 单元测试
 *
 * 运行命令：.\gradlew.bat :androidApp:testDebugUnitTest
 * ============================================================================
 */
class AndroidM31GalleryTest {

    private fun fakeItem(
        id: Long,
        name: String,
        bucketId: Long,
        bucketName: String,
        relPath: String,
        year: Int,
        month: Int = 6,
        day: Int = 15,
        isVideo: Boolean = false,
        isGif: Boolean = false,
        hasDateTaken: Boolean = true,
        durationMs: Long = if (isVideo) 37_000L else 0L,
    ): AndroidMediaItem {
        val epochMs = LocalDateTimeParts(year, month, day, 12, 0, 0).toUtcEpochMillis(480)
        return AndroidMediaItem(
            id = id,
            contentUriString = "content://media/external/${if (isVideo) "video" else "images"}/media/$id",
            filePath = "/storage/emulated/0/$relPath$name",
            displayName = name,
            mimeType = when {
                isVideo -> "video/mp4"
                isGif -> "image/gif"
                else -> "image/jpeg"
            },
            isVideo = isVideo,
            isGif = isGif,
            isMotionPhoto = GalleryOrganizer.looksLikeMotionPhoto(name, isVideo),
            sizeBytes = 2_048_000L,
            durationMs = durationMs,
            width = 4032,
            height = 3024,
            dateTakenMs = if (hasDateTaken) epochMs else 0L,
            dateModifiedSec = epochMs / 1_000L,
            bucketId = bucketId,
            bucketDisplayName = bucketName,
            relativePath = relPath,
        )
    }

    @Test
    fun testGridZoomStepsAndDurationFormatting() {
        // 双指捏合放大 -> 减少列数看大图；双指缩小 -> 增加列数一屏扫老图（最高 8 列）
        assertEquals(3, GalleryOrganizer.nextZoomColumnCount(4, 1.25f))
        assertEquals(3, GalleryOrganizer.nextZoomColumnCount(3, 1.30f))
        assertEquals(5, GalleryOrganizer.nextZoomColumnCount(4, 0.78f))
        assertEquals(6, GalleryOrganizer.nextZoomColumnCount(5, 0.78f))
        assertEquals(8, GalleryOrganizer.nextZoomColumnCount(6, 0.75f))
        assertEquals(8, GalleryOrganizer.nextZoomColumnCount(8, 0.75f))
        // 循环切换列数：4 -> 5 -> 6 -> 8 -> 3 -> 4
        assertEquals(5, GalleryOrganizer.cycleColumnCount(4))
        assertEquals(8, GalleryOrganizer.cycleColumnCount(6))
        assertEquals(3, GalleryOrganizer.cycleColumnCount(8))

        assertEquals("0:37", GalleryOrganizer.formatVideoDuration(37_000L))
        assertEquals("1:02:05", GalleryOrganizer.formatVideoDuration(3_725_000L))
    }

    @Test
    fun testSmartCategoriesMimeFilterAndYearAnchors() {
        val items = listOf(
            fakeItem(1, "MVIMG_20261024_120000.jpg", 10L, "Camera", "DCIM/Camera/", 2026, 10, 24),
            fakeItem(2, "VID_20260419.mp4", 10L, "Camera", "DCIM/Camera/", 2026, 4, 19, isVideo = true),
            fakeItem(3, "Screenshot_2025-08-01.png", 20L, "Screenshots", "DCIM/Screenshots/", 2025, 8, 1),
            fakeItem(4, "meme.gif", 30L, "WeiXin", "Pictures/WeiXin/", 2024, 2, 10, isGif = true, hasDateTaken = false),
        )

        val counts = GalleryOrganizer.countSmartCategories(items)
        assertEquals(4, counts[SmartCategory.ALL])
        assertEquals(2, counts[SmartCategory.CAMERA])
        assertEquals(1, counts[SmartCategory.VIDEO])
        assertEquals(1, counts[SmartCategory.SCREENSHOTS])
        assertEquals(1, counts[SmartCategory.GIF])
        assertEquals(1, counts[SmartCategory.MOTION_PHOTO])

        // 外部选图器 MIME 过滤
        assertEquals(3, GalleryOrganizer.filterByMimeRequest(items, "image/*").size)
        assertEquals(1, GalleryOrganizer.filterByMimeRequest(items, "video/*").size)
        assertEquals(4, GalleryOrganizer.filterByMimeRequest(items, "*/*").size)

        // 年份刻度锚点与居中浮动日期气泡
        val anchors = GalleryOrganizer.computeYearAnchors(items, tzOffsetMinutes = 480)
        assertEquals(listOf(2026, 2025, 2024), anchors.map { it.year })
        assertEquals(0, anchors[0].firstIndex)
        assertEquals(2, anchors[1].firstIndex)
        assertEquals(3, anchors[2].firstIndex)
        assertEquals("2026年4月19日", GalleryOrganizer.formatFloatingDate(items[1].effectiveTimestampMs, 480))
        assertTrue(items[3].hasMissingDateTaken)
    }

    @Test
    fun testAlbumAliasesPinningHidingAndPrefsPersistence() {
        val items = listOf(
            fakeItem(1, "a1.jpg", 100L, "Pictures_Large", "Pictures/Large/", 2026),
            fakeItem(2, "a2.jpg", 100L, "Pictures_Large", "Pictures/Large/", 2026),
            fakeItem(3, "a3.jpg", 100L, "Pictures_Large", "Pictures/Large/", 2026),
            fakeItem(4, "b1.jpg", 200L, "Folder_Fav", "Pictures/Fav/", 2025),
            fakeItem(5, "c1.jpg", 300L, "Cache_Spam", "Android/Cache/", 2024),
        )

        val prefs = AndroidUserPrefs(
            themeMode = ThemeMode.DARK,
            gridColumns = 6,
            albumAliases = mapOf("200" to "千爱精选"),
            pinnedBucketIds = setOf("200"),
            hiddenBucketIds = setOf("300"),
        )
        // M3.4 默认配置下：动态照片角标必须默认开启！且老版本仅含 showHealthBadges=false 的配置升级后自动开启动态照片角标
        assertTrue(AndroidUserPrefs().showMotionPhotoBadge)
        val legacyPrefsFile = Files.createTempFile("mtf_android_legacy_prefs_", ".json").toFile()
        try {
            legacyPrefsFile.writeText("""{"gridColumns":5,"showHealthBadges":false}""")
            val migrated = AndroidPrefsStore(legacyPrefsFile).load()
            assertEquals(5, migrated.gridColumns)
            assertTrue(migrated.showMotionPhotoBadge)
        } finally {
            legacyPrefsFile.delete()
        }

        // 构建相册：置顶项排第 1（即使数量少），且显示自定义别名；隐藏目录被过滤
        val albumsVisible = GalleryOrganizer.buildAlbums(items, prefs, includeHidden = false)
        assertEquals(2, albumsVisible.size)
        assertEquals(200L, albumsVisible[0].bucketId)
        assertEquals("千爱精选", albumsVisible[0].displayName)
        assertEquals("Folder_Fav", albumsVisible[0].realName)
        assertTrue(albumsVisible[0].isPinned && albumsVisible[0].hasCustomAlias)
        assertEquals(100L, albumsVisible[1].bucketId)

        // 开启显示隐藏目录时可完整找回
        val albumsAll = GalleryOrganizer.buildAlbums(items, prefs, includeHidden = true)
        assertEquals(3, albumsAll.size)
        assertTrue(albumsAll.last().isHidden)

        // JSON 持久化往返验证
        val tmpFile = Files.createTempFile("mtf_android_prefs_", ".json").toFile()
        try {
            val store = AndroidPrefsStore(tmpFile)
            store.save(prefs)
            val reloaded = store.load()
            assertEquals(prefs, reloaded)
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun testFastThumbDiskCacheShardingAndStats() {
        // 验证 64 分片子目录名与 mtime 缓存失效键
        assertEquals("00", FastThumbDiskCache.shardDirName(0L))
        assertEquals("3f", FastThumbDiskCache.shardDirName(63L))
        assertEquals("00", FastThumbDiskCache.shardDirName(64L))
        val req1 = FastThumbRequest(1001L, "content://1", "", 1700000001L, true, 240)
        val req2 = FastThumbRequest(1001L, "content://1", "", 1700000999L, true, 240)
        assertTrue(req1.memoryCacheKey() != req2.memoryCacheKey(), "文件修改时间变化后缓存键必须自动失效")

        val tmpRoot = Files.createTempDirectory("mtf_thumb_cache_test_").toFile()
        try {
            val f = FastThumbDiskCache.resolveCacheFile(tmpRoot, 1001L, 1700000001L)
            f.parentFile?.mkdirs()
            f.writeBytes(ByteArray(512) { 0x42 })
            assertTrue(FastThumbDiskCache.exists(tmpRoot, 1001L, 1700000001L))
            assertFalse(FastThumbDiskCache.exists(tmpRoot, 1001L, 1700000999L))

            val stats = FastThumbDiskCache.computeStats(tmpRoot)
            assertEquals(1, stats.fileCount)
            assertEquals(512L, stats.totalBytes)

            FastThumbDiskCache.clearAll(tmpRoot)
            assertEquals(0, FastThumbDiskCache.computeStats(tmpRoot).fileCount)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun testM32Mp4InPlacePatchUndoJsonAndDateParsing() {
        // 1. 验证手机端日期输入解析
        assertEquals("2025-10-01 09:30:00", parseAndroidDateTimeInput("2025-10-01 09:30:00")?.toDisplayString())
        assertEquals("2025-10-01 12:00:00", parseAndroidDateTimeInput("2025-10-01")?.toDisplayString())

        // 2. 构造迷你合法 MP4 -> 验证 AndroidMetadataWriter 10ms 纯 Kotlin 原位修改与 mtime 同步
        val tmpDir = Files.createTempDirectory("mtf_m32_mp4_test_").toFile()
        try {
            val mp4 = File(tmpDir, "2026_10_28_10_30_36_clip.mp4")
            mp4.writeBytes(createMiniMp4Bytes())

            val targetTime = LocalDateTimeParts(2026, 10, 28, 10, 30, 36)
            val (ok, msg) = AndroidMetadataWriter.applySingleFile(
                file = mp4,
                kind = MediaKind.VIDEO,
                newTime = targetTime,
                tzOffsetMinutes = 480,
                newLocation = null,
            )
            assertTrue(ok, msg)

            FileRandomAccessByteStore(mp4, readOnly = true).use { store ->
                val info = Mp4BoxPatcher.inspect(store)
                assertEquals(targetTime.toUtcEpochSeconds(480), info.mvhdCreationUtcEpochSeconds)
            }
            val afterMtime = LocalDateTimeParts.fromUtcEpochSeconds(mp4.lastModified() / 1_000L, 480)
            assertEquals("2026-10-28 10:30:36", afterMtime.toDisplayString())

            // 3. 验证 AndroidUndoManager JSON 持久化读写与清空
            val undoFile = File(tmpDir, "undo_history.json")
            val undoMgr = AndroidUndoManager(undoFile)
            val rec = UndoBatchRecord(
                batchId = "android_test_1",
                createdAtDisplay = "2026-11-30 22:30:00",
                operationTitle = "文件名反推",
                directoryPath = tmpDir.absolutePath,
                snapshots = listOf(
                    UndoFileSnapshot(
                        filePath = mp4.absolutePath,
                        fileName = mp4.name,
                        kind = MediaKind.VIDEO,
                        originalCaptureTime = null,
                        originalFileModifiedTime = LocalDateTimeParts(2025, 1, 1, 8, 0, 0),
                        originalLocation = null,
                        appliedNewTime = targetTime,
                        appliedNewLocation = null,
                        tzOffsetMinutes = 480,
                    )
                ),
            )
            undoMgr.appendRecord(rec)
            val loaded = undoMgr.loadHistory()
            assertEquals(1, loaded.size)
            assertEquals("android_test_1", loaded.first().batchId)
            undoMgr.clearHistory()
            assertTrue(undoMgr.loadHistory().isEmpty())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testM321FavoritesTrashAndMaterialSymbolIcons() {
        // 1. 验证收藏（系统 IS_FAVORITE + 本地兜底）与最近删除（与主图库隔离）
        val normal = listOf(
            fakeItem(10L, "fav_sys.jpg", 1L, "Camera", "DCIM/Camera/", 2026).copy(isFavorite = true),
            fakeItem(11L, "fav_local.jpg", 1L, "Camera", "DCIM/Camera/", 2026),
            fakeItem(12L, "normal.jpg", 1L, "Camera", "DCIM/Camera/", 2025),
        )
        val trashed = listOf(
            fakeItem(99L, "deleted_photo.jpg", 1L, "Camera", "DCIM/Camera/", 2025).copy(isTrashed = true),
        )

        val counts = GalleryOrganizer.countSmartCategories(
            items = normal,
            trashedItems = trashed,
            localFavoriteIds = setOf(11L),
        )
        assertEquals(3, counts[SmartCategory.ALL])
        assertEquals(2, counts[SmartCategory.FAVORITES])
        assertEquals(1, counts[SmartCategory.TRASH])

        val favItems = GalleryOrganizer.filterBySmartCategory(normal, SmartCategory.FAVORITES, trashed, setOf(11L))
        assertEquals(listOf(10L, 11L), favItems.map { it.id })
        val trashItems = GalleryOrganizer.filterBySmartCategory(normal, SmartCategory.TRASH, trashed, setOf(11L))
        assertEquals(listOf(99L), trashItems.map { it.id })

        // 2. 验证全套 Google Material Symbols 官方路径 100% 合法解析（杜绝弯月亮/畸形路径回归！）
        val allIcons = listOf(
            AppIcons.Gallery,
            AppIcons.EditSquare,
            AppIcons.InstantMix,
            AppIcons.History,
            AppIcons.Settings,
            AndroidUiIcons.ArrowBack,
            AndroidUiIcons.Close,
            AndroidUiIcons.Refresh,
            AndroidUiIcons.Info,
            AndroidUiIcons.Menu,
            AndroidUiIcons.Share,
            AndroidUiIcons.FavoriteOutline,
            AndroidUiIcons.FavoriteFilled,
            AndroidUiIcons.Delete,
            AndroidUiIcons.RestoreFromTrash,
            AndroidUiIcons.AddCircle,
            AndroidUiIcons.Edit,
            AndroidUiIcons.PushPin,
            AndroidUiIcons.VisibilityOff,
            AndroidUiIcons.Folder,
            AndroidUiIcons.PlayArrow,
            AndroidUiIcons.Pause,
            AndroidUiIcons.VolumeUp,
            AndroidUiIcons.VolumeOff,
            AndroidUiIcons.OpenWith,
        )
        allIcons.forEach { vec ->
            assertTrue(vec.root.size > 0, "矢量图标 ${vec.name} 解析节点不能为空")
        }

        // 3. 验证相册手动拖拽排序持久化 & 「一键排序」恢复按图片数量倒序
        val multiAlbums = listOf(
            fakeItem(101L, "a1.jpg", 1L, "Small", "Pictures/Small/", 2026),
            fakeItem(102L, "b1.jpg", 2L, "Large", "Pictures/Large/", 2026),
            fakeItem(103L, "b2.jpg", 2L, "Large", "Pictures/Large/", 2026),
            fakeItem(104L, "b3.jpg", 2L, "Large", "Pictures/Large/", 2026),
            fakeItem(105L, "c1.jpg", 3L, "Mid", "Pictures/Mid/", 2026),
            fakeItem(106L, "c2.jpg", 3L, "Mid", "Pictures/Mid/", 2026),
        )
        // 默认按数量倒序：Large(3) -> Mid(2) -> Small(1)
        val byCount = GalleryOrganizer.buildAlbums(multiAlbums, AndroidUserPrefs())
        assertEquals(listOf(2L, 3L, 1L), byCount.map { it.bucketId })

        // 自定义拖拽顺序：Small -> Mid -> Large
        val draggedPrefs = AndroidUserPrefs(customAlbumOrderIds = listOf("1", "3", "2"))
        val byDrag = GalleryOrganizer.buildAlbums(multiAlbums, draggedPrefs)
        assertEquals(listOf(1L, 3L, 2L), byDrag.map { it.bucketId })

        // 一键排序（清空 customAlbumOrderIds）立刻恢复按图片数量倒序
        val resetByCount = GalleryOrganizer.buildAlbums(multiAlbums, draggedPrefs.copy(customAlbumOrderIds = emptyList()))
        assertEquals(listOf(2L, 3L, 1L), resetByCount.map { it.bucketId })

        // 4. 验证双端快捷前 8 个色点同时涵盖 #0D47A1 与 #1867C0
        val top8 = io.github.nanodaovo.shioridcim.ui.theme.ColorMath.CURATED_SWATCHES.take(8).map { it.uppercase() }
        assertTrue("#0D47A1" in top8 && "#1867C0" in top8)
    }

    @Test
    fun testM33ExifEditorTzParsingPrivacyKeysAndRawTagUndoRoundTrip() {
        // 1. 验证时区偏移解析
        assertEquals(480, AndroidExifEditorEngine.parseTzOffsetMinutesOrDefault("+08:00", 0))
        assertEquals(-330, AndroidExifEditorEngine.parseTzOffsetMinutesOrDefault("-05:30", 0))
        assertEquals(0, AndroidExifEditorEngine.parseTzOffsetMinutesOrDefault("+00:00", 480))
        assertEquals(480, AndroidExifEditorEngine.parseTzOffsetMinutesOrDefault("invalid", 480))

        // 2. 验证隐私脱敏标签表与方向表完整非空
        assertTrue(AndroidExifEditorEngine.ALL_GPS_TAG_KEYS.size >= 10)
        assertTrue(AndroidExifEditorEngine.PRIVACY_IDENTITY_TAG_KEYS.size >= 8)
        assertEquals(6, AndroidExifEditorEngine.ORIENTATION_OPTIONS.size)

        // 3. 验证单文件 EXIF 原始标签快照的时光机 JSON 持久化往返
        val tmpFile = Files.createTempFile("mtf_m33_undo_", ".json").toFile()
        try {
            val mgr = AndroidUndoManager(tmpFile)
            val snap = UndoFileSnapshot(
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_M33.jpg",
                fileName = "IMG_M33.jpg",
                kind = MediaKind.IMAGE,
                originalCaptureTime = LocalDateTimeParts(2026, 5, 1, 14, 20, 0),
                originalFileModifiedTime = LocalDateTimeParts(2026, 5, 1, 14, 20, 0),
                originalLocation = null,
                appliedNewTime = LocalDateTimeParts(2026, 5, 1, 14, 20, 0),
                appliedNewLocation = null,
                tzOffsetMinutes = 480,
                originalRawTags = mapOf("Make" to "Xiaomi", "Model" to "23049RAD8C", "Artist" to "Alice"),
                appliedRawTags = mapOf("Make" to "", "Model" to "", "Artist" to ""),
            )
            mgr.appendRecord(
                UndoBatchRecord(
                    batchId = "android_exif_m33_test",
                    createdAtDisplay = "2026-12-01 01:30:00",
                    operationTitle = "EXIF 一键隐私脱敏",
                    directoryPath = "/storage/emulated/0/DCIM/Camera",
                    snapshots = listOf(snap),
                )
            )
            val reloaded = mgr.loadHistory()
            assertEquals(1, reloaded.size)
            assertEquals("Xiaomi", reloaded.first().snapshots.first().originalRawTags["Make"])
            assertEquals("", reloaded.first().snapshots.first().appliedRawTags["Make"])
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun testM331MoveNeverCallsDestructiveContentResolverDelete() {
        // 防回退红线校验：copyOrMoveToDirectory 绝不允许调用会物理删文件的 contentResolver.delete()！
        val actionsSrc = File("src/main/kotlin/io/github/nanodaovo/shioridcim/android/engine/AndroidGalleryActions.kt")
        assertTrue(actionsSrc.exists(), "AndroidGalleryActions.kt 应存在")
        val fullText = actionsSrc.readText(Charsets.UTF_8)
        val moveFnStart = fullText.indexOf("suspend fun copyOrMoveToDirectory")
        assertTrue(moveFnStart >= 0, "未找到 copyOrMoveToDirectory")
        val moveFnBody = fullText.substring(moveFnStart)
        val nonCommentLines = moveFnBody.lines().filterNot { line ->
            val t = line.trim()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        assertFalse(
            nonCommentLines.any { it.contains("contentResolver.delete") },
            "严禁在 copyOrMoveToDirectory 中调用 contentResolver.delete()（Android 11+ FUSE 会连带物理删除目标文件！）",
        )
    }

    @Test
    fun testM332AndroidExifEnumDisplayPrivacyKeysAndIccProfileParser() {
        // 1. 验证 GPS 清除与隐私脱敏标签表已覆盖 DestBearing / HPositioningError / HostComputer / MakerNote
        assertTrue(androidx.exifinterface.media.ExifInterface.TAG_GPS_DEST_BEARING in AndroidExifEditorEngine.ALL_GPS_TAG_KEYS)
        assertTrue(androidx.exifinterface.media.ExifInterface.TAG_GPS_DEST_BEARING_REF in AndroidExifEditorEngine.ALL_GPS_TAG_KEYS)
        assertTrue(androidx.exifinterface.media.ExifInterface.TAG_GPS_H_POSITIONING_ERROR in AndroidExifEditorEngine.ALL_GPS_TAG_KEYS)
        assertTrue(androidx.exifinterface.media.ExifInterface.TAG_MAKER_NOTE in AndroidExifEditorEngine.PRIVACY_IDENTITY_TAG_KEYS)
        assertTrue(AndroidExifEditorEngine.TAG_HOST_COMPUTER in AndroidExifEditorEngine.PRIVACY_IDENTITY_TAG_KEYS)

        // 2. 验证 EXIF 常见枚举与数值中文翻译（中文释义 + 原码）
        assertEquals("水平正常 (1)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, "1"))
        assertEquals("顺时针 90° (6)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, "6"))
        assertEquals("关闭，未闪光 (16)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_FLASH, "16"))
        assertEquals("自动，已闪光 (25)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_FLASH, "25"))
        assertEquals("自动白平衡 (0)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_WHITE_BALANCE, "0"))
        assertEquals("程序自动 AE (2)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_PROGRAM, "2"))
        assertEquals("自动曝光 (0)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_MODE, "0"))
        assertEquals("多区评价测光 (5)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_METERING_MODE, "5"))
        assertEquals("未校准 / 广色域 (65535)", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_COLOR_SPACE, "65535"))
        assertEquals("±4.77 m", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_GPS_H_POSITIONING_ERROR, "477/100"))
        assertEquals("196.4°", AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_GPS_IMG_DIRECTION, "1964/10"))
        assertTrue(AndroidExifEditorEngine.formatExifTagDisplayValue(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME, "0.000279").startsWith("1/3584 s"))

        // 3. 验证纯 Kotlin JPEG APP2 ICC 色彩配置文件解析：同时支持 Apple Display P3 (mluc UTF-16BE) 与 sRGB (desc ASCII)
        fun writeU32(buf: ByteArray, off: Int, v: Int) {
            buf[off] = ((v ushr 24) and 0xFF).toByte()
            buf[off + 1] = ((v ushr 16) and 0xFF).toByte()
            buf[off + 2] = ((v ushr 8) and 0xFF).toByte()
            buf[off + 3] = (v and 0xFF).toByte()
        }
        fun wrapJpegWithIcc(icc: ByteArray): ByteArray {
            val header = "ICC_PROFILE\u0000".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 1)
            val payload = header + icc
            val segLen = payload.size + 2
            return byteArrayOf(
                0xFF.toByte(), 0xD8.toByte(),
                0xFF.toByte(), 0xE2.toByte(),
                ((segLen ushr 8) and 0xFF).toByte(), (segLen and 0xFF).toByte(),
            ) + payload + byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0xFF.toByte(), 0xD9.toByte())
        }

        // 3a. Apple ICC v4 mluc ("Display P3")
        val p3Utf16 = "Display P3".toByteArray(Charsets.UTF_16BE)
        val mlucTag = ByteArray(28 + p3Utf16.size)
        "mluc".toByteArray(Charsets.US_ASCII).copyInto(mlucTag, 0)
        writeU32(mlucTag, 8, 1) // recCount
        writeU32(mlucTag, 12, 12) // recSize
        "enUS".toByteArray(Charsets.US_ASCII).copyInto(mlucTag, 16)
        writeU32(mlucTag, 20, p3Utf16.size)
        writeU32(mlucTag, 24, 28) // strOffset relative to mlucTag start
        p3Utf16.copyInto(mlucTag, 28)
        val iccP3 = ByteArray(144 + mlucTag.size)
        writeU32(iccP3, 128, 1) // tagCount
        "desc".toByteArray(Charsets.US_ASCII).copyInto(iccP3, 132)
        writeU32(iccP3, 136, 144) // tagOffset
        writeU32(iccP3, 140, mlucTag.size)
        mlucTag.copyInto(iccP3, 144)
        assertEquals("Display P3", AndroidExifEditorEngine.extractJpegIccProfileName(wrapJpegWithIcc(iccP3)))

        // 3b. Standard ICC v2 desc ("sRGB IEC61966-2.1")
        val srgbAscii = "sRGB IEC61966-2.1\u0000".toByteArray(Charsets.US_ASCII)
        val descTag = ByteArray(12 + srgbAscii.size)
        "desc".toByteArray(Charsets.US_ASCII).copyInto(descTag, 0)
        writeU32(descTag, 8, srgbAscii.size)
        srgbAscii.copyInto(descTag, 12)
        val iccSrgb = ByteArray(144 + descTag.size)
        writeU32(iccSrgb, 128, 1)
        "desc".toByteArray(Charsets.US_ASCII).copyInto(iccSrgb, 132)
        writeU32(iccSrgb, 136, 144)
        writeU32(iccSrgb, 140, descTag.size)
        descTag.copyInto(iccSrgb, 144)
        assertEquals("sRGB IEC61966-2.1", AndroidExifEditorEngine.extractJpegIccProfileName(wrapJpegWithIcc(iccSrgb)))

        // 3c. 非 JPEG 数据应安全返回 null
        assertEquals(null, AndroidExifEditorEngine.extractJpegIccProfileName(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
    }

    @Test
    fun testM333SortModesDragRangeSelectionIconsAndUndoZeroing() {
        // 1. 验证 HyperOS 对齐的 6 种排序模式
        val t2024 = LocalDateTimeParts(2024, 5, 1, 10, 0, 0).toUtcEpochSeconds()
        val t2025 = LocalDateTimeParts(2025, 5, 1, 10, 0, 0).toUtcEpochSeconds()
        val t2026 = LocalDateTimeParts(2026, 5, 1, 10, 0, 0).toUtcEpochSeconds()
        val sample = listOf(
            fakeItem(1L, "B_middle.mp4", 1L, "Camera", "DCIM/Camera/", 2025).copy(
                dateTakenMs = t2025 * 1_000L,
                dateModifiedSec = t2026,
                dateAddedSec = t2024,
            ),
            fakeItem(2L, "C_oldest_taken.mp4", 1L, "Camera", "DCIM/Camera/", 2024).copy(
                dateTakenMs = t2024 * 1_000L,
                dateModifiedSec = t2024,
                dateAddedSec = t2026,
            ),
            fakeItem(3L, "A_newest_taken.mp4", 1L, "Camera", "DCIM/Camera/", 2026).copy(
                dateTakenMs = t2026 * 1_000L,
                dateModifiedSec = t2025,
                dateAddedSec = t2025,
            ),
        )
        assertEquals(listOf(3L, 1L, 2L), GalleryOrganizer.sortMedia(sample, GallerySortMode.CAPTURE_DESC).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), GalleryOrganizer.sortMedia(sample, GallerySortMode.CAPTURE_ASC).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), GalleryOrganizer.sortMedia(sample, GallerySortMode.MODIFIED_DESC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), GalleryOrganizer.sortMedia(sample, GallerySortMode.MODIFIED_ASC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), GalleryOrganizer.sortMedia(sample, GallerySortMode.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), GalleryOrganizer.sortMedia(sample, GallerySortMode.NAME_ASC).map { it.id })
        assertTrue(GalleryOrganizer.computeYearAnchors(sample, sortMode = GallerySortMode.NAME_ASC).isEmpty())
        // 验证排序模式文案保持中立客观，不含任何特定厂商相册品牌表述
        GallerySortMode.entries.forEach { mode ->
            assertFalse(mode.titleZh.contains("小米") || mode.subtitleZh.contains("小米"))
        }

        // 2. 验证长按滑动框选计算（向下新增、往回缩回自动撤销越界、向上反向框选、按住已选项批量反选）
        val grid = (0L..11L).map { idx -> fakeItem(idx + 100L, "p_$idx.jpg", 1L, "Cam", "DCIM/", 2026) }
        val base = setOf(100L) // 已提前选中第 0 项
        val sweepDown = GalleryOrganizer.computeDragRangeSelection(grid, base, anchorIndex = 2, currentIndex = 6, selectRange = true)
        assertEquals(setOf(100L, 102L, 103L, 104L, 105L, 106L), sweepDown)
        val shrinkBack = GalleryOrganizer.computeDragRangeSelection(grid, base, anchorIndex = 2, currentIndex = 4, selectRange = true)
        assertEquals(setOf(100L, 102L, 103L, 104L), shrinkBack)
        val sweepUp = GalleryOrganizer.computeDragRangeSelection(grid, emptySet(), anchorIndex = 5, currentIndex = 3, selectRange = true)
        assertEquals(setOf(103L, 104L, 105L), sweepUp)
        val deselectRange = GalleryOrganizer.computeDragRangeSelection(grid, sweepDown, anchorIndex = 3, currentIndex = 5, selectRange = false)
        assertEquals(setOf(100L, 102L, 106L), deselectRange)

        // 3. 验证新增的 SelectAll（全选图标）、ListArrow（多选下拉菜单图标）与 Sort（排序下拉图标）官方矢量路径解析完整
        assertTrue(AndroidUiIcons.SelectAll.root.size > 0)
        assertTrue(AndroidUiIcons.ListArrow.root.size > 0)
        assertTrue(AndroidUiIcons.Sort.root.size > 0)

        // 4. 验证时光机 MP4 原位清零回滚 + MediaStore 刷新器绝不调用破坏性 contentResolver.delete()
        val store = io.github.nanodaovo.shioridcim.core.engine.mp4.InMemoryByteStore(createMiniMp4Bytes())
        val targetUtc = LocalDateTimeParts(2025, 7, 31, 13, 19, 31).toUtcEpochSeconds(480)
        assertTrue(Mp4BoxPatcher.patchCreationTimeInPlace(store, targetUtc, 480).success)
        assertEquals(targetUtc, Mp4BoxPatcher.inspect(store).mvhdCreationUtcEpochSeconds)
        assertTrue(Mp4BoxPatcher.clearCreationTimeInPlace(store).success)
        assertEquals(null, Mp4BoxPatcher.inspect(store).mvhdCreationUtcEpochSeconds)

        val refresherSrc = File("src/main/kotlin/io/github/nanodaovo/shioridcim/android/engine/AndroidMediaStoreRefresher.kt").readText(Charsets.UTF_8)
        val nonCommentLines = refresherSrc.lines().filterNot { l ->
            val t = l.trim(); t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        assertFalse(nonCommentLines.any { it.contains("contentResolver.delete") })
    }

    @Test
    fun testM422AndroidFourLanguageLocalizationAndLocaleDetection() {
        // 1. 验证系统语言自动推断
        assertEquals(io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_CN, io.github.nanodaovo.shioridcim.android.data.detectDefaultAppLanguage(java.util.Locale.SIMPLIFIED_CHINESE))
        assertEquals(io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_TW, io.github.nanodaovo.shioridcim.android.data.detectDefaultAppLanguage(java.util.Locale.TRADITIONAL_CHINESE))
        assertEquals(io.github.nanodaovo.shioridcim.core.domain.AppLanguage.EN, io.github.nanodaovo.shioridcim.android.data.detectDefaultAppLanguage(java.util.Locale.US))
        assertEquals(io.github.nanodaovo.shioridcim.core.domain.AppLanguage.JA, io.github.nanodaovo.shioridcim.android.data.detectDefaultAppLanguage(java.util.Locale.JAPAN))

        // 2. 验证四语词典全部字段、所有枚举映射与格式化占位符均合法无异常
        for (lang in AppLanguage.entries) {
            val a = androidStringsFor(lang)
            assertEquals(lang, a.language)
            assertTrue(a.tabGallery.isNotBlank())
            assertTrue(a.tabExif.isNotBlank())
            assertTrue(a.tabTimeMachine.isNotBlank())
            assertTrue(a.tabSettings.isNotBlank())
            SmartCategory.entries.forEach { cat ->
                assertTrue(cat.label(a).isNotBlank())
            }
            GallerySortMode.entries.forEach { mode ->
                assertTrue(mode.title(a).isNotBlank())
                assertTrue(mode.shortLabel(a).isNotBlank())
                assertTrue(mode.subtitle(a).isNotBlank())
            }
            AndroidExifTagCategory.entries.forEach { cat ->
                assertTrue(cat.label(a).isNotBlank())
            }
            listOf(1, 6, 3, 8, 2, 4).forEach { code ->
                assertTrue(androidOrientationLabel(code, lang).isNotBlank())
            }
            // 校验带参数格式串均可安全 format 不抛 MissingFormatArgumentException
            assertTrue(a.selectedCountFormat.format(5).contains("5"))
            assertTrue(a.movedResultToast.format(3, "Camera").contains("Camera"))
            assertTrue(a.copiedResultToast.format(2, "Trips").contains("Trips"))
            assertTrue(a.batchInspectSummary.format(4, 3).contains("4"))
            assertTrue(a.settingsThumbStats.format(100, 500, "2.1 MB").contains("2.1 MB"))
            assertTrue(a.settingsBridgeRemoteRunning.format("Filename", 5, 10).contains("Filename"))
            assertTrue(a.exifBadgeFullEditable.format("JPG").contains("JPG"))
            // 校验 M4.2.3 品牌名已统一升级为 Shiori DCIM，无旧名残留
            assertTrue(a.onboardingTitle.contains("Shiori DCIM"), "onboardingTitle missing Shiori DCIM for $lang")
            assertTrue(a.settingsAboutCardTitle.contains("Shiori DCIM"), "about title missing Shiori DCIM for $lang")
            assertTrue(a.settingsPickerGuideBody.contains("Shiori DCIM"), "picker guide missing Shiori DCIM for $lang")
            assertTrue(a.renameAliasDialogBody.contains("Shiori DCIM"), "alias dialog missing Shiori DCIM for $lang")
        }

        // 3. 验证英/中文浮动日期格式化差异与语言偏好 JSON 持久化往返
        val sampleMs = LocalDateTimeParts(2026, 4, 19, 12, 0, 0).toUtcEpochMillis(480)
        assertEquals("2026年4月19日", GalleryOrganizer.formatFloatingDate(sampleMs, 480, io.github.nanodaovo.shioridcim.core.domain.AppLanguage.ZH_CN))
        assertEquals("Apr 19, 2026", GalleryOrganizer.formatFloatingDate(sampleMs, 480, io.github.nanodaovo.shioridcim.core.domain.AppLanguage.EN))

        val tmpPrefs = Files.createTempFile("mtf_android_lang_", ".json").toFile()
        try {
            val store = AndroidPrefsStore(tmpPrefs)
            store.save(AndroidUserPrefs(language = io.github.nanodaovo.shioridcim.core.domain.AppLanguage.JA))
            assertEquals(io.github.nanodaovo.shioridcim.core.domain.AppLanguage.JA, store.load().language)
        } finally {
            tmpPrefs.delete()
        }
    }

    @Test
    fun testM431SeamlessAutoRefreshFingerprintDecision() {
        // 1. 后台收到 ContentObserver 或联机标脏：必须触发静默刷新
        assertTrue(
            io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository.shouldTriggerSilentRefresh(
                lastFingerprint = "v=34|external_primary=100",
                currentFingerprint = "v=34|external_primary=100",
                isDirty = true,
            )
        )
        // 2. 指纹未变化且未标脏：0 次多余扫描
        assertFalse(
            io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository.shouldTriggerSilentRefresh(
                lastFingerprint = "v=34|external_primary=100",
                currentFingerprint = "v=34|external_primary=100",
                isDirty = false,
            )
        )
        // 3. 系统 MediaStore generation 递增（拍照、微信存图、系统收藏/删图）：触发无感静默刷新
        assertTrue(
            io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository.shouldTriggerSilentRefresh(
                lastFingerprint = "v=34|external_primary=100",
                currentFingerprint = "v=34|external_primary=101",
                isDirty = false,
            )
        )
        // 4. 首次无旧指纹且未标脏：不误触重复扫描
        assertFalse(
            io.github.nanodaovo.shioridcim.android.data.MediaStoreGalleryRepository.shouldTriggerSilentRefresh(
                lastFingerprint = null,
                currentFingerprint = "v=34|external_primary=100",
                isDirty = false,
            )
        )
    }

    @Test
    fun testV045AndroidThumbnailDualLaneCacheAndKeys() {
        assertEquals(288, io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache.BAKED_SIZE_PX)
        assertEquals(480, io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache.COVER_SIZE_PX)

        val gridReq = io.github.nanodaovo.shioridcim.android.data.FastThumbRequest(
            mediaId = 9001L,
            contentUriString = "content://media/external/images/media/9001",
            filePath = "/sdcard/DCIM/Camera/IMG_9001.jpg",
            dateModifiedSec = 1765000000L,
            isVideo = false,
            targetPx = 288,
            isAlbumCover = false,
        )
        val coverReq = gridReq.copy(targetPx = 480, isAlbumCover = true)
        assertEquals("mtf_t_9001_1765000000", gridReq.memoryCacheKey())
        assertEquals("mtf_c_9001_1765000000", coverReq.memoryCacheKey())

        val tmpRoot = Files.createTempDirectory("shiori_v045_thumbs_").toFile()
        try {
            val gridFile = io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache.resolveCacheFile(
                tmpRoot, 9001L, 1765000000L, isAlbumCover = false,
            )
            val coverFile = io.github.nanodaovo.shioridcim.android.data.FastThumbDiskCache.resolveCacheFile(
                tmpRoot, 9001L, 1765000000L, isAlbumCover = true,
            )
            assertEquals(gridFile.parentFile?.name, coverFile.parentFile?.name)
            assertTrue(gridFile.name.endsWith("9001_1765000000.jpg"))
            assertTrue(coverFile.name.endsWith("9001_1765000000_cover.jpg"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    private fun createMiniMp4Bytes(): ByteArray {
        fun wrapBox(type: String, payload: ByteArray): ByteArray {
            val total = 8 + payload.size
            val out = ByteArray(total)
            out[0] = ((total ushr 24) and 0xFF).toByte()
            out[1] = ((total ushr 16) and 0xFF).toByte()
            out[2] = ((total ushr 8) and 0xFF).toByte()
            out[3] = (total and 0xFF).toByte()
            for (i in 0..3) out[4 + i] = type[i].code.toByte()
            payload.copyInto(out, destinationOffset = 8)
            return out
        }
        val mvhd = wrapBox("mvhd", ByteArray(24))
        val moov = wrapBox("moov", mvhd)
        val ftyp = wrapBox("ftyp", ByteArray(8))
        val mdat = wrapBox("mdat", ByteArray(32))
        return ftyp + mdat + moov
    }
}
