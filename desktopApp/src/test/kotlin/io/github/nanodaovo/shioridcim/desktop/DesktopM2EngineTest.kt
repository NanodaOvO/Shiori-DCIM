package io.github.nanodaovo.shioridcim.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.BridgeAlbumDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeConstants
import io.github.nanodaovo.shioridcim.core.domain.BridgeDeviceInfo
import io.github.nanodaovo.shioridcim.core.domain.BridgeJobStatusResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaItemDto
import io.github.nanodaovo.shioridcim.core.domain.BridgeMediaPageResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgePushResultResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeRemoteRepairRequest
import io.github.nanodaovo.shioridcim.core.domain.BridgeRepairAcceptedResponse
import io.github.nanodaovo.shioridcim.core.domain.BridgeRepairTarget
import io.github.nanodaovo.shioridcim.core.domain.BridgeWsEvent
import io.github.nanodaovo.shioridcim.core.domain.ExifTagCatalog
import io.github.nanodaovo.shioridcim.core.domain.ExifTagCategory
import io.github.nanodaovo.shioridcim.core.domain.GeoLocation
import io.github.nanodaovo.shioridcim.core.domain.LocalDateTimeParts
import io.github.nanodaovo.shioridcim.core.domain.MediaAnomaly
import io.github.nanodaovo.shioridcim.core.domain.MediaKind
import io.github.nanodaovo.shioridcim.core.domain.SingleFileEditPatch
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.core.domain.TimeSource
import io.github.nanodaovo.shioridcim.core.domain.UndoFileSnapshot
import io.github.nanodaovo.shioridcim.core.engine.motionphoto.MotionPhotoSpec
import io.github.nanodaovo.shioridcim.core.engine.mp4.FileRandomAccessByteStore
import io.github.nanodaovo.shioridcim.core.engine.mp4.Mp4BoxPatcher
import io.github.nanodaovo.shioridcim.core.engine.repair.BatchRepairPlanner
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopExifEditorEngine
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopMediaScanner
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopMetadataWriter
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopSortMode
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache
import io.github.nanodaovo.shioridcim.desktop.engine.ExternalTools
import io.github.nanodaovo.shioridcim.desktop.engine.IosMigrationEngine
import io.github.nanodaovo.shioridcim.desktop.engine.LocalMapPickerServer
import io.github.nanodaovo.shioridcim.desktop.engine.PhoneBridgeClient
import io.github.nanodaovo.shioridcim.desktop.engine.SettingsManager
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.UndoHistoryManager
import io.github.nanodaovo.shioridcim.desktop.ui.BatchRepairTab
import io.github.nanodaovo.shioridcim.desktop.ui.BatchRepairTabState
import io.github.nanodaovo.shioridcim.desktop.ui.DesktopUiHelpers
import io.github.nanodaovo.shioridcim.desktop.ui.ExifEditorTab
import io.github.nanodaovo.shioridcim.desktop.ui.ExifEditorTabState
import io.github.nanodaovo.shioridcim.desktop.ui.IosMigrationTab
import io.github.nanodaovo.shioridcim.desktop.ui.IosMigrationTabState
import io.github.nanodaovo.shioridcim.desktop.ui.PhoneBridgeTab
import io.github.nanodaovo.shioridcim.desktop.ui.PhoneBridgeTabState
import io.github.nanodaovo.shioridcim.desktop.ui.WindowsNativeWindow
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.theme.ShioriDcimTheme
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation as ServerContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets as ServerWebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.jvm.javaio.copyTo
import io.ktor.websocket.Frame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.net.URLDecoder
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * ============================================================================
 * M2 / M2.2 Windows 桌面端核心引擎全自包含集成单元测试
 *
 * 运行命令：.\gradlew.bat :desktopApp:test
 * 特点：在临时目录自动合成迷你合法 MP4 与实况文件对，完全不依赖本机隐私测试样本目录，
 * 任何电脑拉取代码都能 100% 跑通全部 5 项测试！
 * ============================================================================
 */
class DesktopM2EngineTest {

    /** 构造一个合法的迷你 MP4 字节流（可指定初始 mvhd 创建时间，0 表示时间丢失） */
    private fun createSyntheticMp4Bytes(initialUtcEpochSec: Long? = null): ByteArray {
        val mvhdBody = ByteArray(24) // version(1)+flags(3)+creation(4)+mod(4)+rest(12)
        if (initialUtcEpochSec != null) {
            val mp4Sec = initialUtcEpochSec + Mp4BoxPatcher.EPOCH_OFFSET_1904_TO_1970_SECONDS
            // creation_time @ offset 4, modification_time @ offset 8
            for (pos in listOf(4, 8)) {
                mvhdBody[pos] = ((mp4Sec ushr 24) and 0xFF).toByte()
                mvhdBody[pos + 1] = ((mp4Sec ushr 16) and 0xFF).toByte()
                mvhdBody[pos + 2] = ((mp4Sec ushr 8) and 0xFF).toByte()
                mvhdBody[pos + 3] = (mp4Sec and 0xFF).toByte()
            }
        }
        val mvhd = wrapBox("mvhd", mvhdBody)
        val moov = wrapBox("moov", mvhd)
        val ftyp = wrapBox("ftyp", ByteArray(8))
        val mdat = wrapBox("mdat", ByteArray(32))
        return ftyp + mdat + moov
    }

    private fun wrapBox(type: String, payload: ByteArray): ByteArray {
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

    @Test
    fun testMotionPhotoSpecAndDateInputHelper() {
        val args = MotionPhotoSpec.buildExifToolXmpArgs(123456L)
        assertTrue(args.any { it.contains("MicroVideoOffset=123456") })
        assertTrue(args.any { it.contains("Length=123456") })
        assertEquals("MVIMG_IMG_4369.jpg", MotionPhotoSpec.buildMotionPhotoFileName("IMG_4369"))
        assertEquals("MVIMG_IMG_4369.jpg", MotionPhotoSpec.buildMotionPhotoFileName("MVIMG_IMG_4369"))

        val parsedFull = DesktopUiHelpers.parseUserDateTimeInput("2024-10-01 09:30:00")
        assertEquals("2024-10-01 09:30:00", parsedFull?.toDisplayString())
        val parsedDateOnly = DesktopUiHelpers.parseUserDateTimeInput("2024-10-01")
        assertEquals("2024-10-01 12:00:00", parsedDateOnly?.toDisplayString())
    }

    @Test
    fun testScannerAndIosLivePhotoPairing_SelfContained() = runBlocking {
        val tmpDir = Files.createTempDirectory("mtf_m2_scan_test_").toFile()
        try {
            val noExternalTools = ToolChainStatus()

            // 1. 创建一个丢失内嵌拍摄时间的标准日期/时间格式 MP4 -> 体检必须标出 MISSING_CAPTURE_TIME
            val brokenMp4 = File(tmpDir, "2026_10_28_10_30_36_IMG_4449.mp4")
            brokenMp4.writeBytes(createSyntheticMp4Bytes(initialUtcEpochSec = null))

            val scanned = DesktopMediaScanner.scanDirectory(tmpDir, noExternalTools)
            assertEquals(1, scanned.size)
            assertTrue(MediaAnomaly.MISSING_CAPTURE_TIME in scanned.first().anomalies)

            // 2. 创建一对模拟“无 EXIF 网图实况”（JPG + 有 mvhd 的 MOV）-> 自动配对且 BUG-001 5 级兜底从 MOV mvhd 推回历史时间！
            val liveDir = File(tmpDir, "live").apply { mkdirs() }
            val liveJpg = File(liveDir, "2026_10_24_12_00_55_IMG_4369.JPG").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())) }
            val expectedLocal = LocalDateTimeParts(2026, 10, 24, 12, 0, 55)
            val liveMov = File(liveDir, "2026_10_24_12_00_55_IMG_4369.MOV").apply {
                writeBytes(createSyntheticMp4Bytes(initialUtcEpochSec = expectedLocal.toUtcEpochSeconds(8 * 60)))
            }

            val analysis = IosMigrationEngine.analyzeDirectory(liveDir, noExternalTools)
            assertEquals(1, analysis.tasks.size)
            val task = analysis.tasks.first()
            assertEquals(IosMigrationEngine.MigrationTaskType.LIVE_PHOTO, task.type)
            assertNotNull(task.resolvedTime)
            assertEquals(TimeSource.VIDEO_MP4_MVHD, task.resolvedTime!!.source)
            assertEquals("2026-10-24 12:00:55", task.resolvedTime!!.localTime.toDisplayString())
            assertEquals("MVIMG_2026_10_24_12_00_55_IMG_4369.jpg", task.outputFileName)

            // 3. 测试散选拖入 2 个文件（analyzeFiles / scanFiles）也能直接自动配对，且扫描器自动打上 isLivePhotoComponent = true！
            val looseScan = DesktopMediaScanner.scanFiles(listOf(liveJpg, liveMov), noExternalTools)
            assertEquals(2, looseScan.size)
            assertTrue(looseScan.all { it.isLivePhotoComponent }, "批量修复扫描器应识别出实况照片对组件以便默认忽略")
            val looseAnalysis = IosMigrationEngine.analyzeFiles(listOf(liveJpg, liveMov), noExternalTools)
            assertEquals(1, looseAnalysis.tasks.size)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testBatchWriteAndTimeMachineUndoRoundTrip() = runBlocking {
        val tempDir = Files.createTempDirectory("mtf_m2_undo_test_").toFile()
        val undoJson = File(tempDir, "undo_test.json")
        try {
            val workCopy = File(tempDir, "2026_10_28_10_30_36_IMG_4449.MP4")
            workCopy.writeBytes(createSyntheticMp4Bytes(initialUtcEpochSec = null))

            val originalMtime = LocalDateTimeParts(2025, 1, 1, 8, 0, 0)
            ExternalTools.setFileTimestamps(workCopy, originalMtime)

            val noTools = ToolChainStatus()
            val scanned = DesktopMediaScanner.scanDirectory(tempDir, noTools)
            assertEquals(1, scanned.size)

            val plans = BatchRepairPlanner.planByFilename(scanned)
            assertTrue(plans.first().willModify)
            val expectedNewTime = plans.first().newTime!!

            val execSummary = DesktopMetadataWriter.executeRepairPlan(
                plans = plans,
                operationTitle = "单元测试-文件名反推",
                directoryPath = tempDir.absolutePath,
                toolChain = noTools,
                fastMp4InPlaceOnly = true,
            )
            assertEquals(1, execSummary.successCount)
            assertNotNull(execSummary.undoRecord)

            // 验证磁盘视频已被成功原位修改为文件名对应时间
            FileRandomAccessByteStore(workCopy, readOnly = true).use { store ->
                val info = Mp4BoxPatcher.inspect(store)
                assertEquals(expectedNewTime.toUtcEpochSeconds(), info.mvhdCreationUtcEpochSeconds)
            }

            // 保存时光机记录 -> 重新加载 -> 执行一键还原
            val undoMgr = UndoHistoryManager(storageFile = undoJson)
            undoMgr.appendRecord(execSummary.undoRecord!!)
            val loaded = undoMgr.loadHistory()
            assertEquals(1, loaded.size)

            val (restoredOk, failed) = undoMgr.restoreBatch(loaded.first().batchId, noTools)
            assertEquals(1, restoredOk)
            assertEquals(0, failed)
            assertTrue(undoMgr.loadHistory().first().restored)

            // 验证 mtime 已被精准还原为修改前的 2025-01-01 08:00:00，且原本无时间的 MP4 容器 mvhd 也已彻底清零（修复 BUG-007）！
            val afterUndoMtime = LocalDateTimeParts.fromUtcEpochSeconds(workCopy.lastModified() / 1_000L)
            assertEquals(originalMtime.toDisplayString(), afterUndoMtime.toDisplayString())
            FileRandomAccessByteStore(workCopy, readOnly = true).use { store ->
                val undoInfo = Mp4BoxPatcher.inspect(store)
                assertEquals(null, undoInfo.mvhdCreationUtcEpochSeconds, "时光机回滚原本无内嵌时间的视频后，mvhd 必须彻底归零！")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testLocalMapPickerServer_Gcj02AndWgs84Callback() {
        var receivedLoc: GeoLocation? = null
        var receivedProvider: String? = null
        val server = LocalMapPickerServer { wgs84, provider ->
            receivedLoc = wgs84
            receivedProvider = provider
        }
        try {
            val port = server.ensureStarted()
            assertTrue(port > 0)

            // 1. 模拟高德地图（GCJ-02）回传坐标 -> 服务端应自动反算回标准 WGS-84
            val conn1 = URL("http://127.0.0.1:$port/api/pick").openConnection() as HttpURLConnection
            conn1.requestMethod = "POST"
            conn1.doOutput = true
            conn1.setRequestProperty("Content-Type", "application/json")
            conn1.outputStream.use {
                it.write("""{"lat":31.2397,"lng":121.4900,"coordType":"GCJ02","provider":"高德地图"}""".toByteArray())
            }
            assertEquals(200, conn1.responseCode)
            assertNotNull(receivedLoc)
            assertEquals("高德地图", receivedProvider)
            assertTrue(receivedLoc!!.longitude < 121.488)

            // 2. 模拟 Google Maps（WGS-84）回传坐标 -> 应原样保留不偏移
            val conn2 = URL("http://127.0.0.1:$port/api/pick").openConnection() as HttpURLConnection
            conn2.requestMethod = "POST"
            conn2.doOutput = true
            conn2.setRequestProperty("Content-Type", "application/json")
            conn2.outputStream.use {
                it.write("""{"lat":35.65858,"lng":139.74543,"coordType":"WGS84","provider":"Google Maps"}""".toByteArray())
            }
            assertEquals(200, conn2.responseCode)
            assertEquals(35.65858, receivedLoc!!.latitude, 1e-5)
            assertEquals(139.74543, receivedLoc!!.longitude, 1e-5)
            assertEquals("Google Maps", receivedProvider)
        } finally {
            server.stop()
        }
    }

    @Test
    fun testSettingsPersistenceAndFourLanguages() {
        val tmpSettings = Files.createTempFile("mtf_settings_", ".json").toFile()
        try {
            val mgr = SettingsManager(tmpSettings)
            val custom = AppSettings(
                language = AppLanguage.JA,
                themeMode = ThemeMode.DARK,
                seedColorHex = "#0F9D8A",
                defaultTzOffsetMinutes = 540,
                iosSplitRatio = 0.65f,
                batchSplitRatio = 0.70f,
                exifSplitRatio = 0.72f,
                terminalHeightDp = 140f,
            )
            mgr.save(custom)
            assertEquals(custom, mgr.load())
        } finally {
            tmpSettings.delete()
        }

        // 校验简体中文 / 繁體中文 / English / 日本語 4 套词典均完整非空（含保留字体项、4 页面悬停简介且使用客观表述）
        AppLanguage.entries.forEach { lang ->
            val st = stringsFor(lang)
            assertTrue(st.navBatchRepair.isNotBlank() && st.navSettings.isNotBlank())
            assertTrue(st.navExifEditor.isNotBlank() && st.navExifEditorTooltipBody.isNotBlank())
            assertTrue(st.navBatchRepairTooltipBody.isNotBlank() && st.navIosMigrationTooltipBody.isNotBlank())
            assertTrue(st.navTimeMachineTooltipBody.isNotBlank())
            assertTrue(st.fontChoiceLabel.isNotBlank() && st.fontSystemDefault.isNotBlank())
            assertTrue(
                st.strategyTimeSync.isNotBlank() &&
                    st.timeSyncStrategyDesc.isNotBlank() &&
                    st.timeSyncCaptureToMtime.isNotBlank() &&
                    st.timeSyncMtimeToCapture.isNotBlank() &&
                    st.timeSyncOnlyFillMissingSwitch.isNotBlank()
            )
            assertTrue(
                st.openInExplorerBtn.isNotBlank() &&
                    st.openInExifBtn.isNotBlank() &&
                    st.sortCaptureDesc.isNotBlank() &&
                    st.ignoreMotionPhotoSwitch.isNotBlank() &&
                    st.exifTimezoneLabel.isNotBlank() &&
                    st.exifOrientationLabel.isNotBlank() &&
                    st.exifCollapseIccNoiseSwitch.isNotBlank() &&
                    st.iosConfigPanelTitle.isNotBlank() &&
                    st.iosEnableLivePhotoSwitch.isNotBlank() &&
                    st.iosEnableMovToMp4Switch.isNotBlank() &&
                    st.iosEnableHeicToJpgSwitch.isNotBlank() &&
                    st.iosSwitchRuleHint.isNotBlank() &&
                    st.iosAllDisabledHint.isNotBlank() &&
                    st.iosPhoneTargetDirLabel.isNotBlank() &&
                    st.undoClearConfirmTitle.isNotBlank()
            )
            // 验证双端统一的 YYYY-MM-DD HH:mm:ss 日期占位符与四语旋转方向本地化
            assertTrue(st.startTimeLabel.contains("YYYY-MM-DD HH:mm:ss"))
            assertTrue(st.endTimeLabel.contains("YYYY-MM-DD HH:mm:ss"))
            assertTrue(st.exifQuickTimeLabel.contains("YYYY-MM-DD HH:mm:ss"))
            ExifTagCatalog.ORIENTATION_OPTIONS.forEach { (code, _) ->
                val localized = ExifTagCatalog.orientationLabel(code, lang)
                assertTrue(localized.isNotBlank() && !localized.startsWith("#"), "方向 $code 缺少 $lang 本地化")
            }
            assertTrue(!st.renderBackendRestartHint.contains("125%"))
            assertTrue(!st.navIosMigrationTooltipTitle.contains("小米") && !st.navIosMigrationTooltipTitle.contains("Xiaomi"))
            assertTrue(!st.navIosMigrationTooltipBody.contains("小米") && !st.navIosMigrationTooltipBody.contains("Xiaomi"))
        }
        assertEquals("去iOS化", stringsFor(AppLanguage.ZH_CN).navIosMigration)
        assertEquals("去iOS化", stringsFor(AppLanguage.ZH_TW).navIosMigration)
        assertEquals("iConvert", stringsFor(AppLanguage.EN).navIosMigration)
        assertEquals("脱iOS化", stringsFor(AppLanguage.JA).navIosMigration)

        // 验证老版本配置含已移除的 fontChoice=NOTO_SANS 字段时能兼容无痛读取，并保留字体默认项
        val legacyFile = Files.createTempFile("mtf_legacy_settings_", ".json").toFile()
        try {
            legacyFile.writeText("""{"language":"ZH_CN","themeMode":"DARK","fontChoice":"NOTO_SANS"}""")
            val loaded = SettingsManager(legacyFile).load()
            assertEquals(ThemeMode.DARK, loaded.themeMode)
            assertEquals(AppSettings.FONT_SYSTEM_DEFAULT, loaded.fontFamilyId)
        } finally {
            legacyFile.delete()
        }
    }

    @Test
    fun testM23ColorMathTimezonesAndDropUri() {
        // 1. 测试可视化取色器 HSL <-> Color <-> Hex 精确互转
        val original = io.github.nanodaovo.shioridcim.ui.theme.parseHexColorOrDefault("#1867C0")
        val hsl = io.github.nanodaovo.shioridcim.ui.theme.ColorMath.colorToHsl(original)
        val restored = io.github.nanodaovo.shioridcim.ui.theme.ColorMath.hslToColor(hsl.hue, hsl.saturation, hsl.lightness)
        assertEquals("#1867c0", io.github.nanodaovo.shioridcim.ui.theme.ColorMath.colorToHex(restored).lowercase())

        // 2. 测试全球全部 38 个标准时区目录及 4 语本地化
        assertEquals(38, io.github.nanodaovo.shioridcim.core.domain.TimezoneCatalog.ALL.size)
        val bj = io.github.nanodaovo.shioridcim.core.domain.TimezoneCatalog.findByOffset(480)
        assertEquals("UTC+08:00", bj.offsetLabel)
        assertTrue(bj.regionsFor(AppLanguage.EN).contains("Beijing"))
        assertTrue(bj.regionsFor(AppLanguage.JA).contains("シンガポール"))
        assertEquals("UTC+05:30", io.github.nanodaovo.shioridcim.core.domain.TimezoneCatalog.findByOffset(330).offsetLabel)

        // 3. 验证 5 枚 Google 官方 Material Symbols (Rounded) 矢量图标均可正常解析构建（与导航顺位一致）
        listOf(
            io.github.nanodaovo.shioridcim.ui.icons.AppIcons.ResetImage,
            io.github.nanodaovo.shioridcim.ui.icons.AppIcons.EditSquare,
            io.github.nanodaovo.shioridcim.ui.icons.AppIcons.InstantMix,
            io.github.nanodaovo.shioridcim.ui.icons.AppIcons.History,
            io.github.nanodaovo.shioridcim.ui.icons.AppIcons.Settings,
        ).forEach { icon ->
            assertTrue(icon.root.size > 0, "矢量图标 ${icon.name} 解析节点不应为空")
        }

        // 4. 测试含中文与空格的拖拽 URI 解码（修复 BUG-003）
        val tmpDir = Files.createTempDirectory("mtf_中文 目录_").toFile()
        try {
            val f = File(tmpDir, "测试 视频 (1).mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val uriStr = f.toURI().toString()
            val parsed = io.github.nanodaovo.shioridcim.desktop.ui.parseDroppedFileUri(uriStr)
            assertNotNull(parsed)
            assertEquals(f.canonicalPath, parsed.canonicalPath)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testM24ExifEditorCatalogArgsAndUndoRoundTrip() = runBlocking {
        // 1. 验证标签分类器与只读保护规则
        assertEquals(ExifTagCategory.TIME, ExifTagCatalog.classify("ExifIFD", "DateTimeOriginal"))
        assertEquals(ExifTagCategory.LOCATION, ExifTagCatalog.classify("GPS", "GPSLatitude"))
        assertEquals(ExifTagCategory.CAMERA, ExifTagCatalog.classify("IFD0", "Model"))
        assertEquals(ExifTagCategory.AUTHOR, ExifTagCatalog.classify("IFD0", "Artist"))
        assertEquals(ExifTagCategory.VIDEO, ExifTagCatalog.classify("QuickTime", "CompressorName"))
        assertTrue(ExifTagCatalog.isWritable("IFD0", "Model"))
        assertTrue(!ExifTagCatalog.isWritable("File", "FileSize"))
        assertTrue(!ExifTagCatalog.isWritable("Composite", "GPSPosition"))
        assertTrue(!ExifTagCatalog.isWritable("XMP-GCamera", "MotionPhoto"))
        assertEquals("EXIF", ExifTagCatalog.normalizeWritableGroup("ExifIFD"))

        // 2. 验证 ExifTool JSON 解析（含重复 IFD0/IFD1 键去重、GPS 解析、动态照片警示与一键隐私脱敏）
        val sampleJson = """
            [{
              "SourceFile": "D:/sample/MVIMG_test.jpg",
              "File:ImageWidth": 4032,
              "File:ImageHeight": 3024,
              "IFD0:Make": "Apple",
              "IFD0:Model": "iPhone 16 Pro",
              "IFD0:Orientation": "Horizontal (normal)",
              "IFD1:Orientation": "Horizontal (normal)",
              "ExifIFD:DateTimeOriginal": "2026:10:24 12:00:55",
              "GPS:GPSLatitude": "31.230400 N",
              "GPS:GPSLongitude": "121.473700 E",
              "XMP-GCamera:MotionPhoto": 1
            }]
        """.trimIndent()
        val parsedDump = DesktopExifEditorEngine.parseExifToolDumpJson(
            jsonText = sampleJson,
            file = File("D:/sample/MVIMG_test.jpg"),
            kind = MediaKind.IMAGE,
            fileSizeBytes = 1024_000L,
            fileModifiedTime = LocalDateTimeParts(2026, 10, 24, 12, 0, 55),
        )
        assertNotNull(parsedDump)
        assertTrue(parsedDump.isMotionPhotoWarning, "动态照片必须触发安全警告")
        assertEquals(4032, parsedDump.widthPx)
        assertEquals(3024, parsedDump.heightPx)
        assertEquals("2026-10-24 12:00:55", parsedDump.embeddedCaptureTime?.toDisplayString())
        assertNotNull(parsedDump.location)
        assertEquals(31.2304, parsedDump.location!!.latitude, 1e-4)
        assertEquals(121.4737, parsedDump.location!!.longitude, 1e-4)
        // 所有 qualifiedKey 必须 100% 唯一，防止 LazyColumn key 冲突
        assertEquals(parsedDump.tags.size, parsedDump.tags.map { it.qualifiedKey }.toSet().size)
        // 一键隐私脱敏：应清除品牌、型号与 GPS，但严禁触碰拍摄时间
        val scrubMap = DesktopExifEditorEngine.collectPrivacyScrubTags(parsedDump)
        assertTrue("EXIF:Make" in scrubMap && scrubMap["EXIF:Make"] == "")
        assertTrue("EXIF:Model" in scrubMap && scrubMap["EXIF:Model"] == "")
        assertTrue("EXIF:DateTimeOriginal" !in scrubMap)

        // 3. 验证 ExifTool 写入参数构建（图片精修 + 清 GPS；视频双写 GPS + QuickTimeUTC）
        val imgArgs = DesktopExifEditorEngine.buildExifToolWriteArgs(
            file = File("D:/test.jpg"),
            kind = MediaKind.IMAGE,
            patch = SingleFileEditPatch(
                tagChanges = mapOf("EXIF:Model" to "Sony A7M4", "EXIF:Artist" to ""),
                clearLocation = true,
                quickCaptureTime = LocalDateTimeParts(2025, 5, 1, 18, 30, 0),
                tzOffsetMinutes = 480,
            ),
        )
        assertTrue("-overwrite_original" in imgArgs)
        assertTrue("-EXIF:DateTimeOriginal=2025:05:01 18:30:00" in imgArgs)
        assertTrue("-GPS:all=" in imgArgs)
        assertTrue("-EXIF:Model=Sony A7M4" in imgArgs)
        assertTrue("-EXIF:Artist=" in imgArgs)

        val vidArgs = DesktopExifEditorEngine.buildExifToolWriteArgs(
            file = File("D:/clip.mp4"),
            kind = MediaKind.VIDEO,
            patch = SingleFileEditPatch(
                newLocation = GeoLocation(35.6586, 139.7454),
                quickCaptureTime = LocalDateTimeParts(2025, 5, 1, 18, 30, 0),
                tzOffsetMinutes = 540,
            ),
        )
        assertTrue("-api" in vidArgs && "QuickTimeUTC" in vidArgs)
        assertTrue(vidArgs.any { it.startsWith("-UserData:GPSCoordinates=+35.6586+139.7454") })
        assertTrue(vidArgs.any { it.startsWith("-Keys:GPSCoordinates=+35.6586+139.7454") })

        // 4. 验证时光机自定义标签还原参数生成（修改过的还原原值、新增的传空值删除、清除的 GPS 重新写回）
        val restoreArgs = DesktopExifEditorEngine.buildUndoRestoreArgs(
            file = File("D:/test.jpg"),
            snap = UndoFileSnapshot(
                filePath = "D:/test.jpg",
                fileName = "test.jpg",
                kind = MediaKind.IMAGE,
                originalCaptureTime = LocalDateTimeParts(2024, 1, 1, 10, 0, 0),
                originalFileModifiedTime = LocalDateTimeParts(2024, 1, 1, 10, 0, 0),
                originalLocation = GeoLocation(31.2304, 121.4737),
                appliedNewTime = LocalDateTimeParts(2025, 5, 1, 18, 30, 0),
                appliedNewLocation = null,
                originalRawTags = mapOf("EXIF:Model" to "iPhone 16 Pro", "EXIF:UserComment" to ""),
                appliedRawTags = mapOf("EXIF:Model" to "Sony A7M4", "EXIF:UserComment" to "Hello"),
            ),
        )
        assertTrue("-EXIF:DateTimeOriginal=2024:01:01 10:00:00" in restoreArgs)
        assertTrue("-EXIF:Model=iPhone 16 Pro" in restoreArgs)
        assertTrue("-EXIF:UserComment=" in restoreArgs)
        assertTrue(restoreArgs.any { it.startsWith("-EXIF:GPSLatitude=31.2304") })

        // 5. 端到端纯 Kotlin MP4 降级读取 + 精修写盘 + 时光机一键还原闭环测试
        val tempDir = Files.createTempDirectory("mtf_m24_exif_test_").toFile()
        val undoJson = File(tempDir, "undo_m24.json")
        try {
            val origDt = LocalDateTimeParts(2024, 6, 15, 9, 0, 0)
            val newDt = LocalDateTimeParts(2026, 11, 30, 20, 15, 30)
            val mp4 = File(tempDir, "clip_m24.mp4").apply {
                writeBytes(createSyntheticMp4Bytes(initialUtcEpochSec = origDt.toUtcEpochSeconds(480)))
            }
            ExternalTools.setFileTimestamps(mp4, origDt, 480)

            val noTools = ToolChainStatus()
            val dump = DesktopExifEditorEngine.inspectFile(mp4, noTools, 480)
            assertEquals("2024-06-15 09:00:00", dump.embeddedCaptureTime?.toDisplayString())

            val applyRes = DesktopExifEditorEngine.applyEdits(
                file = mp4,
                dump = dump,
                patch = SingleFileEditPatch(quickCaptureTime = newDt, syncFileTimestamps = true, tzOffsetMinutes = 480),
                toolChain = noTools,
            )
            assertTrue(applyRes.success, applyRes.message)
            assertNotNull(applyRes.undoRecord)

            // 磁盘 mvhd 与 mtime 均已更新为新时间
            val afterEditDump = DesktopExifEditorEngine.inspectFile(mp4, noTools, 480)
            assertEquals("2026-11-30 20:15:30", afterEditDump.embeddedCaptureTime?.toDisplayString())

            // 通过时光机一键还原
            val undoMgr = UndoHistoryManager(storageFile = undoJson)
            undoMgr.appendRecord(applyRes.undoRecord!!)
            val (ok, fail) = undoMgr.restoreBatch(applyRes.undoRecord!!.batchId, noTools)
            assertEquals(1, ok)
            assertEquals(0, fail)

            val afterRestoreDump = DesktopExifEditorEngine.inspectFile(mp4, noTools, 480)
            assertEquals("2024-06-15 09:00:00", afterRestoreDump.embeddedCaptureTime?.toDisplayString())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testM332DesktopPrivacyScrubMakerNotesAndGpsUtcTimestampSync() {
        // 1. 验证包含苹果 HostComputer / MakerNotes(ContentIdentifier/PhotoIdentifier) / GPS 定位误差的样本一键脱敏无漏网
        val appleJson = """
            [{
              "SourceFile": "D:/sample/seoul_iphone16pro.jpg",
              "IFD0:Make": "Apple",
              "IFD0:Model": "iPhone 16 Pro",
              "IFD0:HostComputer": "iPhone 16 Pro",
              "ExifIFD:DateTimeOriginal": "2026:08:26 14:48:20",
              "ExifIFD:UserComment": "private note",
              "GPS:GPSDateStamp": "2026:08:26",
              "GPS:GPSTimeStamp": "05:48:20",
              "GPS:GPSHPositioningError": "4.77 m",
              "GPS:GPSDestBearing": "196.4",
              "MakerNotes:ContentIdentifier": "612B729E-90D2-4F8B-8687-7CFCD23930C3",
              "MakerNotes:PhotoIdentifier": "B4A1C882-2011-4E91-9D31-000011112222"
            }]
        """.trimIndent()
        val dump = DesktopExifEditorEngine.parseExifToolDumpJson(
            jsonText = appleJson,
            file = File("D:/sample/seoul_iphone16pro.jpg"),
            kind = MediaKind.IMAGE,
            fileSizeBytes = 2_000_000L,
            fileModifiedTime = LocalDateTimeParts(2026, 8, 26, 14, 48, 20),
        )
        assertNotNull(dump)
        val scrub = DesktopExifEditorEngine.collectPrivacyScrubTags(dump)
        assertTrue("EXIF:HostComputer" in scrub && scrub["EXIF:HostComputer"] == "")
        assertTrue("EXIF:UserComment" in scrub && scrub["EXIF:UserComment"] == "")
        assertTrue("GPS:GPSHPositioningError" in scrub && scrub["GPS:GPSHPositioningError"] == "")
        assertTrue("GPS:GPSDestBearing" in scrub && scrub["GPS:GPSDestBearing"] == "")
        assertTrue("MakerNotes:all" in scrub && scrub["MakerNotes:all"] == "")
        assertTrue(scrub.keys.none { it.startsWith("MakerNotes:") && it != "MakerNotes:all" })
        assertTrue("EXIF:DateTimeOriginal" !in scrub)

        // 2. 验证修改照片拍摄时间时，自动将已存在的 GPSDateStamp / GPSTimeStamp 换算为纯 UTC 同步写回
        val syncArgs = DesktopExifEditorEngine.buildExifToolWriteArgs(
            file = File("D:/sample/seoul_iphone16pro.jpg"),
            kind = MediaKind.IMAGE,
            patch = SingleFileEditPatch(
                quickCaptureTime = LocalDateTimeParts(2026, 8, 26, 14, 48, 20),
                tzOffsetMinutes = 9 * 60,
            ),
            syncExistingGpsTimestamp = true,
        )
        assertTrue("-EXIF:GPSDateStamp=2026:08:26" in syncArgs)
        assertTrue("-EXIF:GPSTimeStamp=05:48:20" in syncArgs)

        // 清除 GPS 时不得重新写入 GPSDateStamp
        val clearArgs = DesktopExifEditorEngine.buildExifToolWriteArgs(
            file = File("D:/sample/seoul_iphone16pro.jpg"),
            kind = MediaKind.IMAGE,
            patch = SingleFileEditPatch(
                quickCaptureTime = LocalDateTimeParts(2026, 8, 26, 14, 48, 20),
                tzOffsetMinutes = 9 * 60,
                clearLocation = true,
            ),
            syncExistingGpsTimestamp = true,
        )
        assertTrue("-GPS:all=" in clearArgs)
        assertTrue(clearArgs.none { it.startsWith("-EXIF:GPSDateStamp=") })
    }

    @Test
    fun testM41DesktopOverhaulSortMotionProtectionExifTzOrientationIccThumbAndRecursiveIos() = runBlocking {
        // 1. 验证 EXIF 单文件时区偏移、方向归一、ICC 噪音折叠与中文枚举语义翻译
        val sampleJson = """
            [{
              "SourceFile": "D:/sample/tokyo.jpg",
              "IFD0:Orientation": "Rotate 90 CW",
              "ExifIFD:DateTimeOriginal": "2026:08:26 14:48:20",
              "ExifIFD:OffsetTimeOriginal": "+09:00",
              "ExifIFD:Flash": "Off, Did not fire",
              "ICC_Profile:ProfileDescription": "Display P3",
              "ICC_Profile:RedMatrixColumn": "0.51512 0.2412 -0.00105"
            }]
        """.trimIndent()
        val dump = DesktopExifEditorEngine.parseExifToolDumpJson(
            jsonText = sampleJson,
            file = File("D:/sample/tokyo.jpg"),
            kind = MediaKind.IMAGE,
            fileSizeBytes = 1_500_000L,
            fileModifiedTime = LocalDateTimeParts(2026, 8, 26, 14, 48, 20),
        )
        assertNotNull(dump)
        assertEquals(540, dump.captureTzOffsetMinutes)
        assertEquals("6", dump.orientationCode)
        assertTrue(!ExifTagCatalog.isNoisyIccSubTag("ICC_Profile", "ProfileDescription"))
        assertTrue(ExifTagCatalog.isNoisyIccSubTag("ICC_Profile", "RedMatrixColumn"))
        assertEquals("关闭，未闪光 (16)", ExifTagCatalog.formatDisplayValueZh("Flash", "Off, Did not fire"))
        assertEquals("顺时针 90° (6)", ExifTagCatalog.formatDisplayValueZh("Orientation", "Rotate 90 CW"))

        // 2. 验证桌面端 5 模式排序与动态照片识别 + iOS 递归子目录扫描（跳过 MediaTimeFixer_Output）
        val tmpDir = Files.createTempDirectory("mtf_m41_desktop_test_").toFile()
        try {
            val motionJpg = File(tmpDir, "MVIMG_20250101_120000.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            }
            val normalMp4 = File(tmpDir, "A_clip.mp4").apply {
                writeBytes(createSyntheticMp4Bytes(LocalDateTimeParts(2026, 5, 1, 10, 0, 0).toUtcEpochSeconds(480)))
            }
            ExternalTools.setFileTimestamps(motionJpg, LocalDateTimeParts(2024, 1, 1, 10, 0, 0), 480)
            ExternalTools.setFileTimestamps(normalMp4, LocalDateTimeParts(2025, 1, 1, 10, 0, 0), 480)

            val scanned = DesktopMediaScanner.scanDirectory(tmpDir, ToolChainStatus())
            assertEquals(2, scanned.size)
            assertTrue(scanned.first { it.fileName == motionJpg.name }.isMotionPhoto)
            assertEquals(
                listOf(normalMp4.name, motionJpg.name),
                DesktopMediaScanner.sortItems(scanned, DesktopSortMode.CAPTURE_DESC).map { it.fileName },
            )
            assertEquals(
                listOf(motionJpg.name, normalMp4.name),
                DesktopMediaScanner.sortItems(scanned, DesktopSortMode.MODIFIED_ASC).map { it.fileName },
            )

            // 递归扫描按月子目录 + 自动排除 Shiori_DCIM_Output 与旧版 MediaTimeFixer_Output
            val monthDir = File(tmpDir, "202608__").apply { mkdirs() }
            File(monthDir, "IMG_1001.MOV").writeBytes(createSyntheticMp4Bytes(null))
            val outDirNew = File(tmpDir, "Shiori_DCIM_Output").apply { mkdirs() }
            File(outDirNew, "IMG_8888.MOV").writeBytes(createSyntheticMp4Bytes(null))
            val outDirLegacy = File(tmpDir, "MediaTimeFixer_Output").apply { mkdirs() }
            File(outDirLegacy, "IMG_9999.MOV").writeBytes(createSyntheticMp4Bytes(null))

            val flatRes = IosMigrationEngine.analyzeDirectory(tmpDir, ToolChainStatus(), recursive = false)
            assertEquals(0, flatRes.tasks.size)
            val recRes = IosMigrationEngine.analyzeDirectory(tmpDir, ToolChainStatus(), recursive = true)
            assertEquals(1, recRes.tasks.size)
            assertEquals("IMG_1001.MOV", recRes.tasks.first().primaryFile.name)

            // M4.1.1：校验去iOS化三开关（实况→动态 / MOV→MP4 / HEIC→JPG）互不干扰且关闭后绝不处理也不复制
            val iosRuleDir = File(tmpDir, "ios_rules").apply { mkdirs() }
            File(iosRuleDir, "IMG_0001.HEIC").writeBytes(byteArrayOf(0x00, 0x01))
            File(iosRuleDir, "IMG_0001.MOV").writeBytes(createSyntheticMp4Bytes(null))
            File(iosRuleDir, "IMG_0002.MOV").writeBytes(createSyntheticMp4Bytes(null))
            File(iosRuleDir, "IMG_0003.HEIC").writeBytes(byteArrayOf(0x00, 0x02))

            val allEnabled = IosMigrationEngine.analyzeDirectory(iosRuleDir, ToolChainStatus())
            assertEquals(3, allEnabled.tasks.size)
            assertEquals(1, allEnabled.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.LIVE_PHOTO })
            assertEquals(1, allEnabled.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.MOV_TO_MP4 })
            assertEquals(1, allEnabled.tasks.count { it.type == IosMigrationEngine.MigrationTaskType.HEIC_PHOTO })

            // 关闭 MOV→MP4 与 HEIC→JPG 时，已配对实况照不受影响，单张 MOV/HEIC 被完全跳过
            val onlyLive = IosMigrationEngine.analyzeDirectory(
                iosRuleDir,
                ToolChainStatus(),
                options = IosMigrationEngine.MigrationOptions(
                    enableLivePhotoToMotion = true,
                    enableMovToMp4 = false,
                    enableHeicToJpg = false,
                ),
            )
            assertEquals(1, onlyLive.tasks.size)
            assertEquals(IosMigrationEngine.MigrationTaskType.LIVE_PHOTO, onlyLive.tasks.first().type)

            // 全关执行时既不转换也不复制任何文件
            val outCheckDir = File(tmpDir, "ios_disabled_out")
            val (producedDisabled, failDisabled) = IosMigrationEngine.executeTasks(
                tasks = allEnabled.tasks,
                outputDir = outCheckDir,
                toolChain = ToolChainStatus(),
                options = IosMigrationEngine.MigrationOptions(
                    enableLivePhotoToMotion = false,
                    enableMovToMp4 = false,
                    enableHeicToJpg = false,
                ),
            )
            assertEquals(0, producedDisabled.size)
            assertEquals(0, failDisabled)
            assertTrue(!outCheckDir.exists() || outCheckDir.listFiles().isNullOrEmpty())

            // 3. 验证桌面缩略图持久缓存分片、统计与清空
            val cacheRoot = File(tmpDir, "thumb_cache")
            val key = DesktopThumbnailCache.buildCacheKey(motionJpg, 180)
            val cachedFile = DesktopThumbnailCache.resolveDiskCacheFile(cacheRoot, key)
            cachedFile.parentFile?.mkdirs()
            cachedFile.writeBytes(ByteArray(256) { 0x11 })
            val stats = DesktopThumbnailCache.computeDiskStats(cacheRoot)
            assertEquals(1, stats.fileCount)
            assertEquals(256L, stats.totalBytes)
            DesktopThumbnailCache.clearAll(cacheRoot)
            assertEquals(0, DesktopThumbnailCache.computeDiskStats(cacheRoot).fileCount)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testLayoutPrefsMigrationAndStandardPaneRendering() {
        // 1. 验证旧版 settings.json（v2 或缺失 layoutPrefsVersion）一次性平滑迁移至标准黄金比例，且 v3 后保留用户自定义拖拽值
        val tmpSettings = Files.createTempFile("mtf_layout_mig_", ".json").toFile()
        try {
            tmpSettings.writeText(
                """{"language":"ZH_CN","themeMode":"DARK","batchSplitRatio":0.757,"exifSplitRatio":0.720,"layoutPrefsVersion":2}""",
                Charsets.UTF_8,
            )
            val mgr = SettingsManager(tmpSettings)
            val migrated = mgr.load()
            assertEquals(AppSettings.DEFAULT_BATCH_SPLIT_RATIO, migrated.batchSplitRatio)
            assertEquals(AppSettings.DEFAULT_EXIF_SPLIT_RATIO, migrated.exifSplitRatio)
            assertEquals(AppSettings.CURRENT_LAYOUT_PREFS_VERSION, migrated.layoutPrefsVersion)

            val customAfterV3 = migrated.copy(batchSplitRatio = 0.70f, exifSplitRatio = 0.55f)
            mgr.save(customAfterV3)
            val reloaded = mgr.load()
            assertEquals(0.70f, reloaded.batchSplitRatio)
            assertEquals(0.55f, reloaded.exifSplitRatio)
        } finally {
            tmpSettings.delete()
        }

        // 2. 真实无头渲染 1280x840 桌面工作区（BatchRepairTab & ExifEditorTab），验证默认比例渲染成功且支持导出视觉检查图
        val dumpDir = (System.getProperty("mtf.dumpPreviewDir") ?: System.getenv("MTF_DUMP_PREVIEW_DIR"))
            ?.takeIf { it.isNotBlank() }?.let { File(it) }
        dumpDir?.mkdirs()

        val darkSettings = AppSettings(themeMode = ThemeMode.DARK)
        val tmpUndoFile = Files.createTempFile("mtf_undo_render_", ".json").toFile()
        try {
            val undoMgr = UndoHistoryManager(tmpUndoFile)
            val batchScene = ImageComposeScene(width = 1280, height = 840, density = Density(1f)) {
                ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                    CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Surface(modifier = Modifier.fillMaxHeight().width(88.dp), color = MaterialTheme.colorScheme.surface) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        val logo = WindowsNativeWindow.loadNavLogoBitmap()
                                        Surface(
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.Black,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                                        ) {
                                            if (logo != null) {
                                                Image(
                                                    bitmap = logo,
                                                    contentDescription = "Shiori DCIM",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    BatchRepairTab(
                                        state = BatchRepairTabState(),
                                        settings = darkSettings,
                                        toolChain = ToolChainStatus(),
                                        undoManager = undoMgr,
                                        splitRatio = AppSettings.DEFAULT_BATCH_SPLIT_RATIO,
                                        terminalHeightDp = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP,
                                        incomingDrop = null,
                                        externalRefreshToken = 0L,
                                        openShortcutToken = 0L,
                                        onSplitRatioChange = {},
                                        onTerminalHeightChange = {},
                                        onCommitLayoutPrefs = {},
                                        onDropConsumed = {},
                                        onUndoHistoryChanged = {},
                                        onOpenInExifEditor = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val batchImg = batchScene.render()
            assertEquals(1280, batchImg.width)
            if (dumpDir != null) {
                batchImg.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(dumpDir, "preview_batch.png").writeBytes(it) }
            }
            batchScene.close()

            val exifScene = ImageComposeScene(width = 1280, height = 840, density = Density(1f)) {
                ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                    CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Surface(modifier = Modifier.fillMaxHeight().width(88.dp), color = MaterialTheme.colorScheme.surface) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        val logo = WindowsNativeWindow.loadNavLogoBitmap()
                                        Surface(
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.Black,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                                        ) {
                                            if (logo != null) {
                                                Image(
                                                    bitmap = logo,
                                                    contentDescription = "Shiori DCIM",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    ExifEditorTab(
                                        state = ExifEditorTabState(),
                                        settings = darkSettings,
                                        toolChain = ToolChainStatus(),
                                        undoManager = undoMgr,
                                        splitRatio = AppSettings.DEFAULT_EXIF_SPLIT_RATIO,
                                        terminalHeightDp = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP,
                                        incomingDrop = null,
                                        incomingExternalFile = null,
                                        externalRefreshToken = 0L,
                                        openShortcutToken = 0L,
                                        saveShortcutToken = 0L,
                                        onSplitRatioChange = {},
                                        onTerminalHeightChange = {},
                                        onCommitLayoutPrefs = {},
                                        onDropConsumed = {},
                                        onExternalFileConsumed = {},
                                        onUndoHistoryChanged = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val exifImg = exifScene.render()
            assertEquals(1280, exifImg.width)
            if (dumpDir != null) {
                exifImg.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(dumpDir, "preview_exif.png").writeBytes(it) }
            }
            exifScene.close()

            val iosStatePreview = IosMigrationTabState().apply {
                val sampleTask = IosMigrationEngine.MigrationTaskItem(
                    id = "live_sample",
                    type = IosMigrationEngine.MigrationTaskType.LIVE_PHOTO,
                    primaryFile = File("IMG_3917.JPG"),
                    companionVideoFile = File("IMG_3917.MOV"),
                    pairMethod = "同名配对",
                    resolvedTime = null,
                    outputFileName = "MVIMG_IMG_3917.jpg",
                )
                analysis = IosMigrationEngine.MigrationAnalysis(listOf(sampleTask), 0, 0)
                selectedIds = setOf(sampleTask.id)
            }
            val iosScene = ImageComposeScene(width = 1280, height = 840, density = Density(1f)) {
                ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                    CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Surface(modifier = Modifier.fillMaxHeight().width(88.dp), color = MaterialTheme.colorScheme.surface) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        val logo = WindowsNativeWindow.loadNavLogoBitmap()
                                        Surface(
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.Black,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                                        ) {
                                            if (logo != null) {
                                                Image(
                                                    bitmap = logo,
                                                    contentDescription = "Shiori DCIM",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    IosMigrationTab(
                                        state = iosStatePreview,
                                        settings = darkSettings,
                                        toolChain = ToolChainStatus(),
                                        splitRatio = AppSettings.DEFAULT_IOS_SPLIT_RATIO,
                                        terminalHeightDp = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP,
                                        incomingDrop = null,
                                        openShortcutToken = 0L,
                                        onSplitRatioChange = {},
                                        onTerminalHeightChange = {},
                                        onCommitLayoutPrefs = {},
                                        onDropConsumed = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val iosImg = iosScene.render()
            assertEquals(1280, iosImg.width)
            if (dumpDir != null) {
                iosImg.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(dumpDir, "preview_ios.png").writeBytes(it) }
            }
            iosScene.close()

            val bridgeStatePreview = PhoneBridgeTabState().apply {
                isConnected = true
                deviceInfo = BridgeDeviceInfo(
                    deviceName = "Xiaomi 15 Pro",
                    androidRelease = "15",
                    sdkInt = 35,
                    appVersion = "0.4.2",
                    hasAllFilesAccess = true,
                    totalMediaCount = 12840,
                    albumCount = 24,
                    defaultTzOffsetMinutes = 480,
                    serverPort = BridgeConstants.DEFAULT_PORT,
                )
                albums = listOf(
                    BridgeAlbumDto(
                        bucketId = 101L,
                        displayName = "相机",
                        realName = "Camera",
                        relativePath = "DCIM/Camera/",
                        itemCount = 8420,
                        coverMediaId = 1L,
                        coverDateModifiedSec = 1760000000L,
                        latestTimestampMs = 1760000000000L,
                        isPinned = true,
                    )
                )
                assertEquals(40, pageLimit)
                mediaItems = (1..14).map { idx ->
                    val isVid = idx % 3 == 0
                    val day = idx.toString().padStart(2, '0')
                    val name = if (isVid) "VID_202510${day}_091500.mp4" else "IMG_202510${day}_142030.jpg"
                    BridgeMediaItemDto(
                        id = 1000L + idx,
                        filePath = "/sdcard/DCIM/Camera/$name",
                        displayName = name,
                        relativePath = "DCIM/Camera/",
                        bucketId = 101L,
                        bucketDisplayName = "相机",
                        mimeType = if (isVid) "video/mp4" else "image/jpeg",
                        isVideo = isVid,
                        isMotionPhoto = idx == 1,
                        sizeBytes = if (isVid) 68_500_000L else 4_200_000L,
                        dateTakenMs = if (idx <= 2) 0L else 1760000000000L + idx * 86_400_000L,
                        dateModifiedSec = 1760000000L + idx * 86_400L,
                        isFavorite = idx == 1 || idx == 4,
                    )
                }
                totalMediaInQuery = 1012
                selectedMediaIds = setOf(1001L, 1002L)
            }
            val bridgeScene = ImageComposeScene(width = 1280, height = 840, density = Density(1f)) {
                ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                    CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Surface(modifier = Modifier.fillMaxHeight().width(88.dp), color = MaterialTheme.colorScheme.surface) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        val logo = WindowsNativeWindow.loadNavLogoBitmap()
                                        Surface(
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.Black,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                                        ) {
                                            if (logo != null) {
                                                Image(
                                                    bitmap = logo,
                                                    contentDescription = "Shiori DCIM",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    PhoneBridgeTab(
                                        state = bridgeStatePreview,
                                        settings = darkSettings,
                                        toolChain = ToolChainStatus(adbPath = "adb"),
                                        splitRatio = AppSettings.DEFAULT_BRIDGE_SPLIT_RATIO,
                                        terminalHeightDp = AppSettings.DEFAULT_TERMINAL_HEIGHT_DP,
                                        incomingDrop = null,
                                        openShortcutToken = 0L,
                                        onSplitRatioChange = {},
                                        onTerminalHeightChange = {},
                                        onCommitLayoutPrefs = {},
                                        onDropConsumed = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val bridgeImg = bridgeScene.render()
            assertEquals(1280, bridgeImg.width)
            if (dumpDir != null) {
                bridgeImg.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(dumpDir, "preview_bridge.png").writeBytes(it) }
            }
            bridgeScene.close()
        } finally {
            tmpUndoFile.delete()
        }
    }

    @Test
    fun testKtorBridgeClientServerEndToEnd() = runBlocking {
        // 1. 验证四语本地化完整覆盖 M4.2 手机联机文案与 M4.2.3 Shiori DCIM 品牌及图标资源
        for (lang in AppLanguage.entries) {
            val st = stringsFor(lang)
            assertTrue(st.appTitle.startsWith("Shiori DCIM"), "appTitle should start with Shiori DCIM for $lang")
            assertFalse(st.navPhoneBridgeTooltipBody.contains("MediaTimeFixer"), "residual old name in tooltip for $lang")
            assertFalse(st.bridgeNotConnectedHint.contains("MediaTimeFixer"), "residual old name in hint for $lang")
            assertTrue(st.navPhoneBridge.isNotBlank(), "navPhoneBridge blank for $lang")
            assertTrue(st.bridgeConnectUsbBtn.isNotBlank(), "bridgeConnectUsbBtn blank for $lang")
            assertTrue(st.bridgePushExecuteBtn.isNotBlank(), "bridgePushExecuteBtn blank for $lang")
            assertTrue(st.bridgeExecuteRemoteBtn.isNotBlank(), "bridgeExecuteRemoteBtn blank for $lang")
        }
        val tw = stringsFor(AppLanguage.ZH_TW)
        assertEquals("手機連線", tw.navPhoneBridge)
        assertEquals("連接埠", tw.bridgePortLabel)

        val navLogo = WindowsNativeWindow.loadNavLogoBitmap()
        assertNotNull(navLogo, "Shiori nav logo resource should load")
        assertEquals(256, navLogo.width)
        assertEquals(256, navLogo.height)
        val appIconPainter = WindowsNativeWindow.createAppIconPainter()
        assertEquals(256f, appIconPainter.intrinsicSize.width)
        assertEquals(256f, appIconPainter.intrinsicSize.height)
        assertEquals("/sdcard/DCIM/Shiori_DCIM_Output", IosMigrationTabState().phoneTargetDir)
        assertEquals("/sdcard/DCIM/Shiori_DCIM_Output", PhoneBridgeTabState().pushTargetDir)

        // 2. 启动真实本地 Ktor CIO 服务端，验证鉴权、图库分页、流式保时间戳直推、远程批量修复与 WebSocket 事件流
        val expectedPin = "246810"
        val port = ServerSocket(0).use { it.localPort }
        val tmpRoot = Files.createTempDirectory("mtf_bridge_e2e_").toFile()
        val serverSaveDir = File(tmpRoot, "phone_sdcard").apply { mkdirs() }
        val testJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val wsFlow = MutableSharedFlow<BridgeWsEvent>(extraBufferCapacity = 32)
        var lastJob = BridgeJobStatusResponse()
        val receivedRepairTargets = mutableListOf<BridgeRepairTarget>()

        val server = embeddedServer(ServerCIO, host = "127.0.0.1", port = port) {
            install(ServerContentNegotiation) { json(testJson) }
            install(ServerWebSockets)
            routing {
                get("/api/v1/info") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@get
                    }
                    call.respond(
                        BridgeDeviceInfo(
                            deviceName = "Pixel Test",
                            androidRelease = "15",
                            sdkInt = 35,
                            appVersion = "0.4.2",
                            hasAllFilesAccess = true,
                            totalMediaCount = 2,
                            albumCount = 1,
                            defaultTzOffsetMinutes = 480,
                            serverPort = port,
                        )
                    )
                }

                get("/api/v1/albums") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@get
                    }
                    call.respond(
                        listOf(
                            BridgeAlbumDto(
                                bucketId = 42L,
                                displayName = "Camera",
                                realName = "Camera",
                                relativePath = "DCIM/Camera/",
                                itemCount = 2,
                                coverMediaId = 10L,
                                coverDateModifiedSec = 1750000000L,
                                latestTimestampMs = 1750000000000L,
                                isPinned = true,
                            )
                        )
                    )
                }

                get("/api/v1/media") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@get
                    }
                    call.respond(
                        BridgeMediaPageResponse(
                            totalCount = 1,
                            offset = 0,
                            limit = 100,
                            items = listOf(
                                BridgeMediaItemDto(
                                    id = 10L,
                                    filePath = "/sdcard/DCIM/Camera/IMG_20250501_102030.jpg",
                                    displayName = "IMG_20250501_102030.jpg",
                                    relativePath = "DCIM/Camera/",
                                    bucketId = 42L,
                                    bucketDisplayName = "Camera",
                                    mimeType = "image/jpeg",
                                    isVideo = false,
                                    sizeBytes = 1024L,
                                    dateTakenMs = 0L,
                                    dateModifiedSec = 1750000000L,
                                )
                            ),
                        )
                    )
                }

                post("/api/v1/push/upload") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@post
                    }
                    val fileName = URLDecoder.decode(call.request.headers[BridgeConstants.HEADER_FILE_NAME] ?: "upload.bin", "UTF-8")
                    val mtimeMs = call.request.headers[BridgeConstants.HEADER_MTIME_MS]?.toLongOrNull() ?: 0L
                    val dest = File(serverSaveDir, fileName)
                    val written = FileOutputStream(dest).use { fos ->
                        call.receiveChannel().copyTo(fos)
                    }
                    if (mtimeMs > 0L) dest.setLastModified(mtimeMs)
                    call.respond(
                        BridgePushResultResponse(
                            success = true,
                            savedPath = dest.absolutePath,
                            fileName = fileName,
                            bytesWritten = written,
                            appliedMtimeMs = dest.lastModified(),
                            message = "OK",
                        )
                    )
                }

                post("/api/v1/repair/batch") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@post
                    }
                    val req = call.receive<BridgeRemoteRepairRequest>()
                    receivedRepairTargets.addAll(req.targets)
                    lastJob = BridgeJobStatusResponse(
                        jobId = "job_e2e_1",
                        operationTitle = req.operationTitle,
                        isRunning = false,
                        done = req.targets.size,
                        total = req.targets.size,
                        successCount = req.targets.size,
                        summaryText = "OK ${req.targets.size}",
                    )
                    call.respond(BridgeRepairAcceptedResponse(jobId = "job_e2e_1", acceptedCount = req.targets.size))
                    wsFlow.tryEmit(
                        BridgeWsEvent(
                            type = BridgeConstants.WS_EVENT_JOB_COMPLETED,
                            jobId = "job_e2e_1",
                            done = req.targets.size,
                            total = req.targets.size,
                            successCount = req.targets.size,
                            message = "OK ${req.targets.size}",
                        )
                    )
                }

                get("/api/v1/jobs/status") {
                    if (call.request.headers[BridgeConstants.HEADER_TOKEN] != expectedPin) {
                        call.respond(HttpStatusCode.Unauthorized, "Bad PIN")
                        return@get
                    }
                    call.respond(lastJob)
                }

                webSocket("/ws/events") {
                    if (call.request.queryParameters["token"] != expectedPin) {
                        return@webSocket
                    }
                    send(Frame.Text(testJson.encodeToString(BridgeWsEvent(type = BridgeConstants.WS_EVENT_HELLO, message = "ready"))))
                    wsFlow.collect { ev ->
                        send(Frame.Text(testJson.encodeToString(ev)))
                    }
                }
            }
        }

        server.start(wait = false)
        val badClient = PhoneBridgeClient("127.0.0.1", port, token = "000000")
        val okClient = PhoneBridgeClient("127.0.0.1", port, token = expectedPin)
        try {
            // 2a. 错误 PIN 必须被 401 拒绝
            assertFailsWith<IllegalStateException> {
                badClient.fetchDeviceInfo()
            }

            // 2b. 正确 PIN 拉取设备信息、相册与分页媒体
            val info = okClient.fetchDeviceInfo()
            assertEquals("Pixel Test", info.deviceName)
            assertEquals(true, info.hasAllFilesAccess)

            val albums = okClient.fetchAlbums()
            assertEquals(1, albums.size)
            assertEquals("Camera", albums.first().displayName)

            val page = okClient.fetchMediaPage()
            assertEquals(1, page.items.size)

            // 2c. 用共享批量修复引擎从手机 DTO 推导文件名时间，并通过 Bridge 下发远程修复 + 校验 WebSocket 实时完结事件
            val mediaModel = page.items.first().toMediaFileItem(480)
            val planned = BatchRepairPlanner.planByFilename(listOf(mediaModel), tzOffsetMinutes = 480)
            assertEquals(1, planned.size)
            assertEquals("2025-05-01 10:20:30", planned.first().newTime?.toDisplayString())

            val wsHello = CompletableDeferred<BridgeWsEvent>()
            val wsDone = CompletableDeferred<BridgeWsEvent>()
            val wsJob = okClient.launchEventStream(
                scope = this,
                onEvent = { ev ->
                    if (ev.type == BridgeConstants.WS_EVENT_HELLO) wsHello.complete(ev)
                    if (ev.type == BridgeConstants.WS_EVENT_JOB_COMPLETED) wsDone.complete(ev)
                },
            )
            withTimeout(5_000) { wsHello.await() }

            val accepted = okClient.submitRemoteRepair(
                BridgeRemoteRepairRequest(
                    operationTitle = "[PC] Filename",
                    tzOffsetMinutes = 480,
                    targets = listOf(
                        BridgeRepairTarget(
                            mediaId = page.items.first().id,
                            filePath = page.items.first().filePath,
                            isVideo = false,
                            newTime = planned.first().newTime,
                        )
                    ),
                )
            )
            assertEquals("job_e2e_1", accepted.jobId)
            assertEquals(1, receivedRepairTargets.size)
            assertEquals("2025-05-01 10:20:30", receivedRepairTargets.first().newTime?.toDisplayString())

            val doneEvent = withTimeout(5_000) { wsDone.await() }
            assertEquals(1, doneEvent.successCount)
            assertEquals(1, okClient.fetchJobStatus().successCount)
            wsJob.cancel()

            // 2d. 流式保时间戳直推 256 KB 样本文件，验证字节 100% 一致且远端 mtime 精确锁定！
            val srcPayload = ByteArray(256 * 1024) { (it % 251).toByte() }
            val srcFile = File(tmpRoot, "IMG_20240815_203040.jpg")
            srcFile.writeBytes(srcPayload)
            val exactMtimeMs = 1_723_725_040_000L // 2024-08-15 20:30:40 +08:00 (整秒)
            srcFile.setLastModified(exactMtimeMs)

            var lastProgressBytes = 0L
            val pushRes = okClient.pushFileStreaming(
                localFile = srcFile,
                targetRemoteDir = "/sdcard/DCIM/Shiori_DCIM_Output",
                tzOffsetMinutes = 480,
                onBytesSent = { sent, _ -> lastProgressBytes = sent },
            )
            assertTrue(pushRes.success)
            assertEquals(srcPayload.size.toLong(), pushRes.bytesWritten)
            assertEquals(srcPayload.size.toLong(), lastProgressBytes)
            assertEquals(exactMtimeMs, pushRes.appliedMtimeMs)
            val landedFile = File(pushRes.savedPath)
            assertTrue(landedFile.exists())
            assertTrue(srcPayload.contentEquals(landedFile.readBytes()))
            assertEquals(exactMtimeMs, landedFile.lastModified())
        } finally {
            badClient.close()
            okClient.close()
            server.stop(200, 500)
            tmpRoot.deleteRecursively()
        }
    }
}
