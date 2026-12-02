package io.github.nanodaovo.shioridcim.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.nanodaovo.shioridcim.core.domain.AppLanguage
import io.github.nanodaovo.shioridcim.core.domain.AppSettings
import io.github.nanodaovo.shioridcim.core.domain.ThemeMode
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopAppPaths
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopLaunchArgs
import io.github.nanodaovo.shioridcim.desktop.engine.DesktopLaunchIntent
import io.github.nanodaovo.shioridcim.desktop.engine.EngineCandidate
import io.github.nanodaovo.shioridcim.desktop.engine.EngineCatalog
import io.github.nanodaovo.shioridcim.desktop.engine.EngineId
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInspection
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstallProgress
import io.github.nanodaovo.shioridcim.desktop.engine.EngineInstaller
import io.github.nanodaovo.shioridcim.desktop.engine.EngineProbe
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSourceKind
import io.github.nanodaovo.shioridcim.desktop.engine.EngineSuiteReport
import io.github.nanodaovo.shioridcim.desktop.engine.LaunchTargetTab
import io.github.nanodaovo.shioridcim.desktop.engine.SettingsManager
import io.github.nanodaovo.shioridcim.desktop.engine.ShortcutLocation
import io.github.nanodaovo.shioridcim.desktop.engine.ShortcutTargetSpec
import io.github.nanodaovo.shioridcim.desktop.engine.SingleInstanceBridge
import io.github.nanodaovo.shioridcim.desktop.engine.ToolChainStatus
import io.github.nanodaovo.shioridcim.desktop.engine.WindowsContextMenuManager
import io.github.nanodaovo.shioridcim.desktop.engine.WindowsShortcutManager
import io.github.nanodaovo.shioridcim.desktop.ui.EngineManagerState
import io.github.nanodaovo.shioridcim.desktop.ui.EngineOnboardingDialog
import io.github.nanodaovo.shioridcim.desktop.ui.SettingsTab
import io.github.nanodaovo.shioridcim.desktop.ui.WindowsNativeFileDialog
import io.github.nanodaovo.shioridcim.desktop.ui.WindowsNativeWindow
import io.github.nanodaovo.shioridcim.desktop.ui.defaultSelectedOnboardingEngines
import io.github.nanodaovo.shioridcim.desktop.ui.engineStringsFor
import io.github.nanodaovo.shioridcim.desktop.ui.shouldShowEngineOnboarding
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.theme.ShioriDcimTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ============================================================================
 * M4.3 桌面端纯便携路径 + 零服务端引擎管理自动化测试与视觉预览验收
 * ============================================================================
 */
class DesktopM43EngineManagerTest {

    @Test
    fun testPortablePathsResolutionAndZeroCDriveTemp() {
        // 1. 显式覆盖模式
        val custom = DesktopAppPaths.resolveDataRoot(
            explicitDirOverride = "D:\\CustomShioriData",
            jpackageAppPath = "E:\\Apps\\Shiori DCIM\\Shiori DCIM.exe",
        )
        assertEquals(DesktopAppPaths.DataRootMode.CUSTOM_OVERRIDE, custom.mode)
        assertEquals(File("D:\\CustomShioriData").absolutePath, custom.rootDir.absolutePath)

        // 2. 打包便携模式：<Shiori DCIM.exe 同级目录>\data
        val packaged = DesktopAppPaths.resolveDataRoot(
            explicitDirOverride = null,
            jpackageAppPath = "E:\\Portable\\Shiori DCIM\\Shiori DCIM.exe",
        )
        assertEquals(DesktopAppPaths.DataRootMode.PORTABLE_PACKAGED, packaged.mode)
        assertEquals(File("E:\\Portable\\Shiori DCIM\\data").absolutePath, packaged.rootDir.absolutePath)
        assertEquals(File("E:\\Portable\\Shiori DCIM").absolutePath, packaged.appExecutableDir?.absolutePath)

        // 3. 开发态默认旁路目录：<workspaceParent>\Shiori DCIM FILE（与源码仓同级，绝不污染 C 盘）
        val dev = DesktopAppPaths.resolveDataRoot(
            explicitDirOverride = null,
            jpackageAppPath = null,
            projectRoot = File("D:\\workplace\\MediaTimeFixer"),
        )
        assertEquals(DesktopAppPaths.DataRootMode.DEV_WORKSPACE, dev.mode)
        assertEquals(File("D:\\workplace\\Shiori DCIM FILE").absolutePath, dev.rootDir.absolutePath)

        // 4. 验证便携临时文件落盘于 dataRoot/tmp 而非系统 C:\Users\...\Temp
        val tmpRoot = Files.createTempDirectory("shiori_portable_test_").toFile()
        val prevProp = System.getProperty("shiori.dataDir")
        try {
            System.setProperty("shiori.dataDir", tmpRoot.absolutePath)
            val portableTmp = DesktopAppPaths.createPortableTempFile("exif_", ".txt")
            assertTrue(portableTmp.canonicalPath.startsWith(File(tmpRoot, "tmp").canonicalPath))
            portableTmp.delete()
        } finally {
            if (prevProp == null) System.clearProperty("shiori.dataDir") else System.setProperty("shiori.dataDir", prevProp)
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun testEngineCatalogMirrorAndVersionComparison() {
        // 1. 镜像前缀规范化与防重复拼接
        val ghUrl = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip"
        assertEquals(ghUrl, EngineCatalog.applyMirrorPrefix(ghUrl, ""))
        assertEquals(
            "https://gh-proxy.com/$ghUrl",
            EngineCatalog.applyMirrorPrefix(ghUrl, "https://gh-proxy.com"),
        )
        assertEquals(
            "https://gh-proxy.com/$ghUrl",
            EngineCatalog.applyMirrorPrefix(ghUrl, "https://gh-proxy.com/"),
        )
        // 非 GitHub 官方源不套 GitHub 镜像前缀
        val googleUrl = "https://dl.google.com/android/repository/platform-tools-latest-windows.zip"
        assertEquals(googleUrl, EngineCatalog.applyMirrorPrefix(googleUrl, "https://gh-proxy.com/"))

        // 2. 四引擎真实版本文本解析
        assertEquals("13.64", EngineProbe.parseVersionOutput(EngineId.EXIFTOOL, "13.64\n"))
        assertEquals(
            "9.1",
            EngineProbe.parseVersionOutput(EngineId.FFMPEG, "ffmpeg version 9.1-full_build-www.gyan.dev Copyright (c) 2000-2026"),
        )
        assertEquals(
            "7.1.1",
            EngineProbe.parseVersionOutput(EngineId.FFMPEG, "ffmpeg version n7.1.1-12-g12345"),
        )
        assertEquals(
            "7.1.2-36",
            EngineProbe.parseVersionOutput(EngineId.IMAGEMAGICK, "Version: ImageMagick 7.1.2-36 Q16-HDRI x64 dcec873 https://imagemagick.org"),
        )
        assertEquals(
            "35.0.2",
            EngineProbe.parseVersionOutput(
                EngineId.ADB,
                "Android Debug Bridge version 1.0.41\nVersion 35.0.2-12147458\nInstalled as D:\\adb.exe",
            ),
        )

        // 3. 语义化版本比较
        assertTrue(EngineProbe.compareVersions("7.1.2-36", "7.1.2-5") > 0)
        assertTrue(EngineProbe.compareVersions("13.64", "13.9") > 0)
        assertTrue(EngineProbe.compareVersions("9.1", "7.1.1") > 0)
        assertTrue(EngineProbe.compareVersions("35.0.2", "34.0.5") > 0)
        assertEquals(0, EngineProbe.compareVersions("7.1.0", "7.1"))

        // 4. 「电脑上也有新版 → 一键改用」检测逻辑
        val managedOld = EngineCandidate("D:\\data\\tools\\ffmpeg\\ffmpeg.exe", EngineSourceKind.MANAGED_PORTABLE, "7.0.2")
        val sysNew = EngineCandidate("C:\\WinGet\\ffmpeg.exe", EngineSourceKind.SYSTEM, "9.1")
        val sysOld = EngineCandidate("C:\\Old\\ffmpeg.exe", EngineSourceKind.SYSTEM, "6.1.1")
        val newer = EngineProbe.findNewerSystemCandidate(managedOld, listOf(managedOld, sysOld, sysNew))
        assertNotNull(newer)
        assertEquals("9.1", newer.version)
        assertEquals(sysNew.path, newer.path)

        // 若用户已主动指认自定义路径或本就用系统最新版，不再重复打扰
        val customActive = managedOld.copy(source = EngineSourceKind.CUSTOM_OVERRIDE)
        assertNull(EngineProbe.findNewerSystemCandidate(customActive, listOf(customActive, sysNew)))
        assertNull(EngineProbe.findNewerSystemCandidate(sysNew, listOf(sysNew, sysOld)))
    }

    @Test
    fun testOfflineZipAssemblyZipSlipGuardAndRemoval() = runBlocking {
        val tmpRoot = Files.createTempDirectory("shiori_zip_install_").toFile()
        val dataRoot = File(tmpRoot, "portable_data").apply { mkdirs() }
        try {
            // 1. ExifTool 离线 zip：自动将 exiftool(-k).exe 改名为 exiftool.exe 并保留 exiftool_files/
            val etZip = createZip(
                File(tmpRoot, "exiftool.zip"),
                mapOf(
                    "exiftool-13.64_64/exiftool(-k).exe" to "MZ_FAKE_EXIFTOOL".toByteArray(),
                    "exiftool-13.64_64/exiftool_files/perl532.dll" to "FAKE_PERL_DLL".toByteArray(),
                    "exiftool-13.64_64/README.txt" to "readme".toByteArray(),
                ),
            )
            val etRes = EngineInstaller.installFromLocalZip(EngineId.EXIFTOOL, etZip, dataRoot, runSmokeTest = false)
            assertTrue(etRes.success, etRes.message)
            assertTrue(File(dataRoot, "tools/exiftool/exiftool.exe").isFile)
            assertTrue(File(dataRoot, "tools/exiftool/exiftool_files/perl532.dll").isFile)

            // 2. ADB 离线 zip：完整保留 adb.exe + 双 DLL
            val adbZip = createZip(
                File(tmpRoot, "platform-tools.zip"),
                mapOf(
                    "platform-tools/adb.exe" to "MZ_FAKE_ADB".toByteArray(),
                    "platform-tools/AdbWinApi.dll" to "DLL1".toByteArray(),
                    "platform-tools/AdbWinUsbApi.dll" to "DLL2".toByteArray(),
                ),
            )
            val adbRes = EngineInstaller.installFromLocalZip(EngineId.ADB, adbZip, dataRoot, runSmokeTest = false)
            assertTrue(adbRes.success, adbRes.message)
            assertTrue(File(dataRoot, "tools/adb/adb.exe").isFile)
            assertTrue(File(dataRoot, "tools/adb/AdbWinApi.dll").isFile)
            assertTrue(File(dataRoot, "tools/adb/AdbWinUsbApi.dll").isFile)

            // 3. ImageMagick 离线 zip：保留 magick.exe + dll/xml/modules，跳过 www/ 网页文档
            val imZip = createZip(
                File(tmpRoot, "imagemagick.zip"),
                mapOf(
                    "ImageMagick-7.1.2-portable/magick.exe" to "MZ_FAKE_MAGICK".toByteArray(),
                    "ImageMagick-7.1.2-portable/CORE_RL_MagickCore_.dll" to "CORE_DLL".toByteArray(),
                    "ImageMagick-7.1.2-portable/delegates.xml" to "<delegates/>".toByteArray(),
                    "ImageMagick-7.1.2-portable/modules/coders/IM_MOD_RL_heic_.dll" to "HEIC_DLL".toByteArray(),
                    "ImageMagick-7.1.2-portable/www/index.html" to "<html/>".toByteArray(),
                ),
            )
            val imRes = EngineInstaller.installFromLocalZip(EngineId.IMAGEMAGICK, imZip, dataRoot, runSmokeTest = false)
            assertTrue(imRes.success, imRes.message)
            assertTrue(File(dataRoot, "tools/imagemagick/magick.exe").isFile)
            assertTrue(File(dataRoot, "tools/imagemagick/CORE_RL_MagickCore_.dll").isFile)
            assertTrue(File(dataRoot, "tools/imagemagick/delegates.xml").isFile)
            assertTrue(File(dataRoot, "tools/imagemagick/modules/coders/IM_MOD_RL_heic_.dll").isFile)
            assertFalse(File(dataRoot, "tools/imagemagick/www/index.html").exists())

            // 4. Zip-Slip 路径穿越恶意压缩包必须被安全拦截
            val evilZip = createZip(
                File(tmpRoot, "evil.zip"),
                mapOf("../../escaped_evil.txt" to "pwned".toByteArray()),
            )
            val evilRes = EngineInstaller.installFromLocalZip(EngineId.FFMPEG, evilZip, dataRoot, runSmokeTest = false)
            assertFalse(evilRes.success)
            assertTrue(evilRes.message.contains("Zip-Slip"))
            assertFalse(File(dataRoot, "escaped_evil.txt").exists())

            // 5. 优先级校验：单引擎手动指认 > 便携托管目录
            val customExe = File(tmpRoot, "my_custom_adb.exe").apply { writeText("CUSTOM") }
            val settingsWithOverride = AppSettings(
                engineOverrides = mapOf(EngineId.ADB.id to customExe.absolutePath),
                engineMirrorPrefix = "https://gh-proxy.com/",
                engineOnboardingDone = true,
            )
            val settingsFile = File(dataRoot, "settings.json")
            val mgr = SettingsManager(settingsFile)
            mgr.save(settingsWithOverride)
            val reloaded = mgr.load()
            assertEquals(customExe.absolutePath, reloaded.engineOverrides[EngineId.ADB.id])
            assertEquals("https://gh-proxy.com/", reloaded.engineMirrorPrefix)
            assertTrue(reloaded.engineOnboardingDone)

            val candidates = EngineProbe.collectCandidates(
                engine = EngineId.ADB,
                settings = reloaded,
                projectRoot = tmpRoot,
                dataRootDir = dataRoot,
                includeSystemScan = false,
            )
            assertEquals(EngineSourceKind.CUSTOM_OVERRIDE, candidates.first().source)
            assertEquals(EngineSourceKind.MANAGED_PORTABLE, candidates[1].source)

            // 6. 移除托管引擎仅删 tools/<engine>，不影响用户自定义程序
            assertTrue(EngineInstaller.removeManagedEngine(EngineId.ADB, dataRoot))
            assertFalse(File(dataRoot, "tools/adb").exists())
            assertTrue(customExe.exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun testFourLanguageEngineStringsAndSettingsPreviewRender() {
        for (lang in AppLanguage.entries) {
            val es = engineStringsFor(lang)
            assertTrue(es.portableDataTitle.isNotBlank(), "portableDataTitle blank for $lang")
            assertTrue(es.engineSectionTitle.isNotBlank(), "engineSectionTitle blank for $lang")
            assertTrue(es.downloadBtn.isNotBlank(), "downloadBtn blank for $lang")
            assertTrue(es.importZipBtn.isNotBlank(), "importZipBtn blank for $lang")
            assertTrue(es.useMyProgramBtn.isNotBlank(), "useMyProgramBtn blank for $lang")
            assertTrue(es.switchToNewerBtn.isNotBlank(), "switchToNewerBtn blank for $lang")
            for (engine in EngineId.entries) {
                assertTrue(es.engineCapability(engine).isNotBlank())
                assertTrue(es.engineScopeTags(engine).isNotBlank())
            }
        }

        // 渲染一张包含便携目录看板 + 四种典型状态引擎卡片的设置页视觉验收图
        val dumpDir = (System.getProperty("mtf.dumpPreviewDir") ?: System.getenv("MTF_DUMP_PREVIEW_DIR"))
            ?.takeIf { it.isNotBlank() }?.let { File(it) }
        dumpDir?.mkdirs()

        val mockRoot = DesktopAppPaths.ResolvedDataRoot(
            rootDir = File("D:\\workplace\\Shiori DCIM FILE"),
            mode = DesktopAppPaths.DataRootMode.DEV_WORKSPACE,
        )
        val mockReport = EngineSuiteReport(
            dataRoot = mockRoot,
            inspections = mapOf(
                EngineId.EXIFTOOL to EngineInspection(
                    engine = EngineId.EXIFTOOL,
                    active = EngineCandidate("D:\\workplace\\Shiori DCIM FILE\\tools\\exiftool\\exiftool.exe", EngineSourceKind.MANAGED_PORTABLE, "13.64"),
                    managedDirBytes = 12_800_000L,
                ),
                EngineId.FFMPEG to EngineInspection(
                    engine = EngineId.FFMPEG,
                    active = EngineCandidate("D:\\workplace\\Shiori DCIM FILE\\tools\\ffmpeg\\ffmpeg.exe", EngineSourceKind.MANAGED_PORTABLE, "7.0.2"),
                    newerSystemCandidate = EngineCandidate("C:\\WinGet\\ffmpeg-9.1\\bin\\ffmpeg.exe", EngineSourceKind.SYSTEM, "9.1"),
                    managedDirBytes = 138_400_000L,
                ),
                EngineId.IMAGEMAGICK to EngineInspection(
                    engine = EngineId.IMAGEMAGICK,
                    active = null,
                ),
                EngineId.ADB to EngineInspection(
                    engine = EngineId.ADB,
                    active = null,
                ),
            ),
        )
        val mockState = EngineManagerState().apply {
            suiteReport = mockReport
            activeProgress[EngineId.IMAGEMAGICK] = EngineInstallProgress.Downloading(
                engine = EngineId.IMAGEMAGICK,
                bytesRead = 17_600_000L,
                totalBytes = 41_900_000L,
                url = "https://imagemagick.org/archive/binaries/ImageMagick-7.1.2-portable-Q16-HDRI-x64.zip",
            )
            highlightedEngine = EngineId.ADB
        }
        val darkSettings = AppSettings(themeMode = ThemeMode.DARK)

        val scene = ImageComposeScene(width = 1120, height = 1680, density = Density(1f)) {
            ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            SettingsTab(
                                settings = darkSettings,
                                toolChain = mockReport.toToolChainStatus(),
                                engineState = mockState,
                                contextMenuRegistered = true,
                                contextMenuNotice = true to "已启用右键菜单（HKCU 免管理员） · Shiori DCIM.exe",
                                desktopShortcutExists = true,
                                startMenuShortcutExists = false,
                                shortcutNotice = true to "已创建快捷方式 · C:\\Users\\Demo\\Desktop\\Shiori DCIM.lnk",
                                onUpdateSettings = {},
                                onRedetectTools = {},
                            )
                        }
                    }
                }
            }
        }
        val img = scene.render()
        assertEquals(1120, img.width)
        if (dumpDir != null) {
            img.encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
                File(dumpDir, "preview_settings_engines.png").writeBytes(it)
            }
        }
        scene.close()
    }

    @Test
    fun testM432TimestampRenameLaunchArgsAndSingleInstanceBridge() {
        // 1. 校验四语「时间戳修复」更名对齐移动端 & 右键菜单四语文案完整
        assertEquals("时间戳修复", stringsFor(AppLanguage.ZH_CN).navBatchRepair)
        assertEquals("時間戳修復", stringsFor(AppLanguage.ZH_TW).navBatchRepair)
        assertEquals("Timestamps", stringsFor(AppLanguage.EN).navBatchRepair)
        assertEquals("日時修復", stringsFor(AppLanguage.JA).navBatchRepair)
        for (lang in AppLanguage.entries) {
            val es = engineStringsFor(lang)
            assertTrue(es.contextMenuTitle.isNotBlank(), "contextMenuTitle blank for $lang")
            assertTrue(es.contextMenuPlacementMoreOptions.isNotBlank(), "moreOptions blank for $lang")
            assertTrue(es.contextMenuPlacementTopLevelPlanned.isNotBlank(), "topLevelPlanned blank for $lang")
        }

        // 2. 校验右键菜单入参解析（含 --tab ios/repair/exif、驱动器根目录尾部引号清理、裸路径自动推断）
        val tmpDir = Files.createTempDirectory("shiori_m432_").toFile()
        val sampleFile = File(tmpDir, "IMG_001.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            val iosIntent = DesktopLaunchArgs.parse(arrayOf("--tab", "ios", tmpDir.absolutePath))
            assertNotNull(iosIntent)
            assertEquals(LaunchTargetTab.IOS_MIGRATION, iosIntent.targetTab)
            assertEquals(listOf(tmpDir.absolutePath), iosIntent.paths)

            val repairIntent = DesktopLaunchArgs.parse(arrayOf("--tab=repair", "D:\\\""))
            assertNotNull(repairIntent)
            assertEquals(LaunchTargetTab.TIMESTAMP_REPAIR, repairIntent.targetTab)
            assertEquals(listOf("D:\\"), repairIntent.paths)

            val bareFileIntent = DesktopLaunchArgs.parse(arrayOf(sampleFile.absolutePath))
            assertNotNull(bareFileIntent)
            assertEquals(LaunchTargetTab.EXIF_EDITOR, bareFileIntent.targetTab)

            val bareDirIntent = DesktopLaunchArgs.parse(arrayOf(tmpDir.absolutePath))
            assertNotNull(bareDirIntent)
            assertEquals(LaunchTargetTab.TIMESTAMP_REPAIR, bareDirIntent.targetTab)

            // 3. 校验右键命令拼接、主项诗织 .ico 提取与次级菜单 3 枚矢量多分辨率 .ico 生成
            val cmd = WindowsContextMenuManager.buildShellCommand("\"E:\\Shiori DCIM\\Shiori DCIM.exe\"", "repair", "%1")
            assertEquals("\"E:\\Shiori DCIM\\Shiori DCIM.exe\" --tab repair \"%1\"", cmd)
            val ico = WindowsContextMenuManager.ensurePortableIconFile(tmpDir)
            assertNotNull(ico)
            assertTrue(ico.isFile && ico.length() > 1000L)
            val subIcons = WindowsContextMenuManager.ensureSubmenuVectorIcons(tmpDir)
            assertEquals(setOf("ios", "repair", "exif"), subIcons.keys)
            subIcons.values.forEach { f ->
                assertTrue(f.isFile && f.length() > 300L, "Submenu icon missing or too small: ${f.name}")
                val bytes = f.readBytes()
                // 验证 ICO 文件头（00 00 01 00 03 00 = 3 帧多分辨率图标）
                assertEquals(0, bytes[0].toInt())
                assertEquals(1, bytes[2].toInt())
                assertEquals(3, bytes[4].toInt())
            }

            // 4. 真实回环单实例唤醒验证（含锁文件创建与退出清理）
            val lockFile = File(tmpDir, "instance.lock")
            val latch = java.util.concurrent.CountDownLatch(1)
            var received: DesktopLaunchIntent? = null
            val listener = SingleInstanceBridge.Listener(lockFile) { intent ->
                received = intent
                latch.countDown()
            }
            val port = listener.start()
            assertNotNull(port)
            assertTrue(lockFile.exists())
            try {
                val sent = DesktopLaunchIntent(
                    targetTab = LaunchTargetTab.EXIF_EDITOR,
                    paths = listOf(sampleFile.absolutePath),
                )
                assertTrue(SingleInstanceBridge.tryForwardToRunningInstance(sent, lockFile))
                assertTrue(latch.await(3, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals(LaunchTargetTab.EXIF_EDITOR, received?.targetTab)
                assertEquals(listOf(sampleFile.absolutePath), received?.paths)
            } finally {
                listener.stop()
            }
            assertFalse(lockFile.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testM433Win11NativeFileDialogDarkModeAndShortcutsComRoundTrip() {
        // 1. 校验四语快捷方式文案完整
        for (lang in AppLanguage.entries) {
            val es = engineStringsFor(lang)
            assertTrue(es.shortcutsTitle.isNotBlank(), "shortcutsTitle blank for $lang")
            assertTrue(es.desktopShortcutLabel.isNotBlank(), "desktopShortcutLabel blank for $lang")
            assertTrue(es.startMenuShortcutLabel.isNotBlank(), "startMenuShortcutLabel blank for $lang")
            assertTrue(es.shortcutStatusCreated.isNotBlank(), "shortcutStatusCreated blank for $lang")
            assertTrue(es.shortcutStatusNotCreated.isNotBlank(), "shortcutStatusNotCreated blank for $lang")
        }

        if (!WindowsNativeWindow.isWindows()) return

        // 2. 验证 Win10 1903+ / Win11 进程级暗黑模式声明（uxtheme SetPreferredAppMode + FlushMenuThemes）
        assertTrue(WindowsNativeWindow.applyProcessDarkMode(ThemeMode.DARK))
        assertTrue(WindowsNativeWindow.applyProcessDarkMode(ThemeMode.LIGHT))
        assertTrue(WindowsNativeWindow.applyProcessDarkMode(ThemeMode.SYSTEM))

        // 3. 验证原生 COM IFileOpenDialog 无模态真实配置回读（文件夹、单文件含中文过滤、多文件）
        val tmpDir = Files.createTempDirectory("shiori_m433_").toFile()
        val unicodeSubDir = File(tmpDir, "诗织测试目录").apply { mkdirs() }
        try {
            val folderOpts = WindowsNativeFileDialog.selfCheckConfiguration(
                title = "选择文件夹（M4.3.3 测试）",
                pickFolders = true,
                multiSelect = false,
                initialDir = unicodeSubDir,
                filters = emptyList(),
            ).getOrThrow()
            assertTrue((folderOpts and WindowsNativeFileDialog.FOS_PICKFOLDERS) != 0)
            assertTrue((folderOpts and WindowsNativeFileDialog.FOS_NOCHANGEDIR) != 0)

            val singleFileOpts = WindowsNativeFileDialog.selfCheckConfiguration(
                title = "选择可执行文件 (ffmpeg.exe)",
                pickFolders = false,
                multiSelect = false,
                initialDir = unicodeSubDir,
                filters = listOf(
                    WindowsNativeFileDialog.FileFilterSpec("ffmpeg.exe (ffmpeg.exe)", "ffmpeg.exe"),
                    WindowsNativeFileDialog.FileFilterSpec("Windows 可执行文件 (*.exe)", "*.exe"),
                ),
            ).getOrThrow()
            assertTrue((singleFileOpts and WindowsNativeFileDialog.FOS_FILEMUSTEXIST) != 0)
            assertEquals(0, singleFileOpts and WindowsNativeFileDialog.FOS_PICKFOLDERS)
            assertEquals(0, singleFileOpts and WindowsNativeFileDialog.FOS_ALLOWMULTISELECT)

            val multiFileOpts = WindowsNativeFileDialog.selfCheckConfiguration(
                title = "批量选择媒体文件",
                pickFolders = false,
                multiSelect = true,
                initialDir = unicodeSubDir,
                filters = listOf(
                    WindowsNativeFileDialog.FileFilterSpec("媒体文件", "*.jpg;*.heic;*.mp4"),
                    WindowsNativeFileDialog.FileFilterSpec("所有文件 (*.*)", "*.*"),
                ),
            ).getOrThrow()
            assertTrue((multiFileOpts and WindowsNativeFileDialog.FOS_ALLOWMULTISELECT) != 0)
            assertTrue((multiFileOpts and WindowsNativeFileDialog.FOS_FILEMUSTEXIST) != 0)

            // 4. 验证 KnownFolders 动态解析（桌面 & 开始菜单 Programs，绝不硬编码 C:\Users）
            val desktopDir = WindowsShortcutManager.resolveLocationDir(ShortcutLocation.DESKTOP)
            val startMenuDir = WindowsShortcutManager.resolveLocationDir(ShortcutLocation.START_MENU)
            assertNotNull(desktopDir)
            assertNotNull(startMenuDir)
            assertTrue(
                startMenuDir.absolutePath.endsWith("Start Menu\\Programs", ignoreCase = true),
                "Unexpected Start Menu Programs path: ${startMenuDir.absolutePath}",
            )

            // 5. 在隔离临时目录中真实通过 COM IShellLinkW + IPersistFile 创建 .lnk 并读取回验（不碰真实桌面！）
            val fakeTarget = File(unicodeSubDir, "Shiori DCIM.exe").apply { writeBytes(byteArrayOf(0x4D, 0x5A)) }
            val fakeIcon = WindowsContextMenuManager.ensurePortableIconFile(tmpDir)
            assertNotNull(fakeIcon)
            val testLnk = File(unicodeSubDir, WindowsShortcutManager.SHORTCUT_FILE_NAME)
            val spec = ShortcutTargetSpec(
                targetPath = fakeTarget.canonicalPath,
                arguments = "--tab repair",
                workingDir = unicodeSubDir.canonicalPath,
                iconPath = fakeIcon.canonicalPath,
                iconIndex = 0,
            )
            val opRes = WindowsShortcutManager.createShortcutAtFile(testLnk, spec)
            assertTrue(opRes.success, opRes.message)
            assertTrue(testLnk.isFile && testLnk.length() > 100L)

            val inspected = WindowsShortcutManager.inspectShortcut(testLnk)
            assertNotNull(inspected)
            assertEquals(fakeTarget.canonicalPath, File(inspected.targetPath).canonicalPath)
            assertEquals("--tab repair", inspected.arguments)
            assertEquals(unicodeSubDir.canonicalPath, File(inspected.workingDir).canonicalPath)
            assertEquals(fakeIcon.canonicalPath, File(inspected.iconPath).canonicalPath)
            assertEquals(0, inspected.iconIndex)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testM44LiteOnboardingDecisionBundledDiscoveryAndPreviewRender() {
        // 1. 校验四语首启引擎引导文案完整 & 桌面默认主题改为跟随系统（ThemeMode.SYSTEM）
        assertEquals(ThemeMode.SYSTEM, AppSettings().themeMode)
        val scaled55 = WindowsNativeWindow.loadNavLogoBitmap(targetPx = 55)
        assertNotNull(scaled55)
        assertEquals(55, scaled55.width)
        assertEquals(55, scaled55.height)
        for (lang in AppLanguage.entries) {
            val es = engineStringsFor(lang)
            assertTrue(es.onboardingTitle.isNotBlank(), "onboardingTitle blank for $lang")
            assertTrue(es.onboardingSubtitle.isNotBlank(), "onboardingSubtitle blank for $lang")
            assertTrue(es.onboardingSkipBtn.isNotBlank(), "onboardingSkipBtn blank for $lang")
            assertTrue(es.onboardingInstallSelectedBtn.isNotBlank(), "onboardingInstallSelectedBtn blank for $lang")
            assertTrue(es.onboardingWizardBtn.isNotBlank(), "onboardingWizardBtn blank for $lang")
        }

        val mockRoot = DesktopAppPaths.ResolvedDataRoot(
            rootDir = File("E:\\Portable\\Shiori DCIM\\data"),
            mode = DesktopAppPaths.DataRootMode.PORTABLE_PACKAGED,
            appExecutableDir = File("E:\\Portable\\Shiori DCIM"),
        )

        // 2. Lite 首次启动（缺引擎 + onboardingDone=false）→ 必须弹出，且默认预勾推荐的 ExifTool & FFmpeg
        val liteReport = EngineSuiteReport(
            dataRoot = mockRoot,
            inspections = mapOf(
                EngineId.EXIFTOOL to EngineInspection(EngineId.EXIFTOOL, active = null),
                EngineId.FFMPEG to EngineInspection(EngineId.FFMPEG, active = null),
                EngineId.IMAGEMAGICK to EngineInspection(EngineId.IMAGEMAGICK, active = null),
                EngineId.ADB to EngineInspection(
                    EngineId.ADB,
                    active = EngineCandidate("C:\\Android\\adb.exe", EngineSourceKind.SYSTEM, "35.0.2"),
                ),
            ),
        )
        assertTrue(shouldShowEngineOnboarding(AppSettings(engineOnboardingDone = false), liteReport))
        assertFalse(shouldShowEngineOnboarding(AppSettings(engineOnboardingDone = true), liteReport))
        assertEquals(setOf(EngineId.EXIFTOOL, EngineId.FFMPEG), defaultSelectedOnboardingEngines(liteReport))

        // 3. Full 全量版（内置 4 引擎全部就绪）→ 静默跳过，绝不弹窗打扰
        val fullReport = EngineSuiteReport(
            dataRoot = mockRoot,
            inspections = EngineId.entries.associateWith { id ->
                EngineInspection(
                    engine = id,
                    active = EngineCandidate("E:\\Portable\\Shiori DCIM\\tools\\${id.id}\\${id.primaryExeName}", EngineSourceKind.BUNDLED, "1.0"),
                )
            },
        )
        assertFalse(shouldShowEngineOnboarding(AppSettings(engineOnboardingDone = false), fullReport))
        assertTrue(defaultSelectedOnboardingEngines(fullReport).isEmpty())

        // 4. 校验打包态 Full 版 `<exeDir>\tools\` 识别优先级（MANAGED_PORTABLE > BUNDLED）
        val tmpRoot = Files.createTempDirectory("shiori_m44_full_").toFile()
        val prevAppPath = System.getProperty("jpackage.app-path")
        val prevDataDir = System.getProperty("shiori.dataDir")
        try {
            val fakeAppDir = File(tmpRoot, "Shiori DCIM").apply { mkdirs() }
            val fakeExe = File(fakeAppDir, "Shiori DCIM.exe").apply { writeBytes(byteArrayOf(0x4D, 0x5A)) }
            val bundledAdb = File(fakeAppDir, "tools/adb/adb.exe").apply {
                parentFile.mkdirs()
                writeBytes(byteArrayOf(0x4D, 0x5A))
            }
            System.clearProperty("shiori.dataDir")
            System.setProperty("jpackage.app-path", fakeExe.absolutePath)

            val resolved = DesktopAppPaths.resolveDataRoot()
            assertEquals(DesktopAppPaths.DataRootMode.PORTABLE_PACKAGED, resolved.mode)
            assertEquals(File(fakeAppDir, "data").canonicalPath, resolved.rootDir.canonicalPath)

            val bundledCandidates = EngineProbe.collectCandidates(
                engine = EngineId.ADB,
                settings = AppSettings(),
                projectRoot = tmpRoot,
                dataRootDir = resolved.rootDir,
                includeSystemScan = false,
            )
            assertEquals(1, bundledCandidates.size)
            assertEquals(EngineSourceKind.BUNDLED, bundledCandidates.first().source)
            assertEquals(bundledAdb.canonicalPath, bundledCandidates.first().path)

            // 当用户后续在 data/tools/adb 下载新版，MANAGED_PORTABLE 自动优先于 BUNDLED
            val managedAdb = File(resolved.rootDir, "tools/adb/adb.exe").apply {
                parentFile.mkdirs()
                writeBytes(byteArrayOf(0x4D, 0x5A))
            }
            val overrideCandidates = EngineProbe.collectCandidates(
                engine = EngineId.ADB,
                settings = AppSettings(),
                projectRoot = tmpRoot,
                dataRootDir = resolved.rootDir,
                includeSystemScan = false,
            )
            assertEquals(EngineSourceKind.MANAGED_PORTABLE, overrideCandidates.first().source)
            assertEquals(managedAdb.canonicalPath, overrideCandidates.first().path)
            assertEquals(EngineSourceKind.BUNDLED, overrideCandidates[1].source)
        } finally {
            if (prevAppPath == null) System.clearProperty("jpackage.app-path") else System.setProperty("jpackage.app-path", prevAppPath)
            if (prevDataDir == null) System.clearProperty("shiori.dataDir") else System.setProperty("shiori.dataDir", prevDataDir)
            tmpRoot.deleteRecursively()
        }

        // 5. 渲染 Lite 首启引擎勾选引导弹窗深色目视验收图
        val dumpDir = (System.getProperty("mtf.dumpPreviewDir") ?: System.getenv("MTF_DUMP_PREVIEW_DIR"))
            ?.takeIf { it.isNotBlank() }?.let { File(it) }
        dumpDir?.mkdirs()

        val darkSettings = AppSettings(themeMode = ThemeMode.DARK)
        val scene = ImageComposeScene(width = 820, height = 760, density = Density(1f)) {
            ShioriDcimTheme(themeMode = ThemeMode.DARK, seedColorHex = darkSettings.seedColorHex) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.ZH_CN)) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        EngineOnboardingDialog(
                            settings = darkSettings,
                            report = liteReport,
                            onSkip = {},
                            onInstallSelected = { _, _ -> },
                        )
                    }
                }
            }
        }
        val img = scene.render()
        assertEquals(820, img.width)
        if (dumpDir != null) {
            img.encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
                File(dumpDir, "preview_lite_onboarding.png").writeBytes(it)
            }
            // 输出 1.25x DPI 下 44dp 诗织头像抗锯齿对比图（左：旧版默认双线性；右：新版面积平均降采样）
            val avatarScene = ImageComposeScene(width = 240, height = 100, density = Density(1.25f)) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    val rawBmp = WindowsNativeWindow.loadNavLogoBitmap(targetPx = 0)
                    val aaBmp = WindowsNativeWindow.loadNavLogoBitmap(targetPx = 55)
                    if (rawBmp != null) {
                        androidx.compose.material3.Surface(
                            modifier = Modifier.size(44.dp),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFCBD5E1)),
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = rawBmp,
                                contentDescription = "old",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    if (aaBmp != null) {
                        androidx.compose.material3.Surface(
                            modifier = Modifier.size(44.dp),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFCBD5E1)),
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = aaBmp,
                                contentDescription = "new",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            avatarScene.render().encodeToData(EncodedImageFormat.PNG)?.bytes?.let {
                File(dumpDir, "preview_avatar_antialias_compare.png").writeBytes(it)
            }
            avatarScene.close()
        }
        scene.close()
    }

    @Test
    fun testV045DesktopThumbnailProgressiveAreaScalingAndExifAutoOrient() {
        // 1. 高频黑白棋盘格（1600x1200 -> 180x135）：验证多步折半 + 面积平均消除锯齿，输出平滑中灰（~128）而非纯黑/纯白混叠
        val checker = java.awt.image.BufferedImage(1600, 1200, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 1200) {
            for (x in 0 until 1600) {
                val c = if (((x + y) and 1) == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
                checker.setRGB(x, y, c)
            }
        }
        val scaled = io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.scaleHighQuality(checker, 180, 135)
        assertEquals(180, scaled.width)
        assertEquals(135, scaled.height)
        val centerRgb = scaled.getRGB(90, 67)
        val centerR = (centerRgb ushr 16) and 0xFF
        assertTrue(centerR in 118..138, "Expected smooth area-averaged mid-gray ~128, got $centerR")

        // 2. 纯 Kotlin JPEG APP1/TIFF EXIF Orientation 解析（验证 Little-Endian II 与 Big-Endian MM 双端序）
        fun buildSyntheticJpegWithOrientation(orientation: Int, littleEndian: Boolean): ByteArray {
            fun put16(buf: ByteArray, off: Int, v: Int) {
                if (littleEndian) {
                    buf[off] = (v and 0xFF).toByte()
                    buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
                } else {
                    buf[off] = ((v ushr 8) and 0xFF).toByte()
                    buf[off + 1] = (v and 0xFF).toByte()
                }
            }
            fun put32(buf: ByteArray, off: Int, v: Int) {
                if (littleEndian) {
                    buf[off] = (v and 0xFF).toByte()
                    buf[off + 1] = ((v ushr 8) and 0xFF).toByte()
                    buf[off + 2] = ((v ushr 16) and 0xFF).toByte()
                    buf[off + 3] = ((v ushr 24) and 0xFF).toByte()
                } else {
                    buf[off] = ((v ushr 24) and 0xFF).toByte()
                    buf[off + 1] = ((v ushr 16) and 0xFF).toByte()
                    buf[off + 2] = ((v ushr 8) and 0xFF).toByte()
                    buf[off + 3] = (v and 0xFF).toByte()
                }
            }
            // TIFF header (8B) + IFD count (2B) + 1 entry (12B) = 22B
            val tiff = ByteArray(22)
            if (littleEndian) {
                tiff[0] = 0x49; tiff[1] = 0x49
            } else {
                tiff[0] = 0x4D; tiff[1] = 0x4D
            }
            put16(tiff, 2, 42)
            put32(tiff, 4, 8)
            put16(tiff, 8, 1) // 1 IFD entry
            put16(tiff, 10, 0x0112) // Tag Orientation
            put16(tiff, 12, 3) // SHORT
            put32(tiff, 14, 1) // count = 1
            put16(tiff, 18, orientation)

            val payload = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00) + tiff
            val segLen = payload.size + 2
            return byteArrayOf(
                0xFF.toByte(), 0xD8.toByte(),
                0xFF.toByte(), 0xE1.toByte(),
                ((segLen ushr 8) and 0xFF).toByte(), (segLen and 0xFF).toByte(),
            ) + payload + byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0xFF.toByte(), 0xD9.toByte())
        }

        for (orient in listOf(1, 3, 6, 8)) {
            val ii = buildSyntheticJpegWithOrientation(orient, littleEndian = true)
            val mm = buildSyntheticJpegWithOrientation(orient, littleEndian = false)
            assertEquals(orient, io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.parseJpegExifOrientationBytes(ii))
            assertEquals(orient, io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.parseJpegExifOrientationBytes(mm))
        }

        // 3. 验证正交旋转摆正（120x80 左上角亮红点）
        val rect = java.awt.image.BufferedImage(120, 80, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        rect.setRGB(0, 0, 0xFFFF0000.toInt())
        val rot90 = io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.applyExifOrientation(rect, 6)
        assertEquals(80, rot90.width)
        assertEquals(120, rot90.height)
        assertEquals(0xFFFF0000.toInt(), rot90.getRGB(79, 0))

        val rot270 = io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.applyExifOrientation(rect, 8)
        assertEquals(80, rot270.width)
        assertEquals(120, rot270.height)
        assertEquals(0xFFFF0000.toInt(), rot270.getRGB(0, 119))

        val rot180 = io.github.nanodaovo.shioridcim.desktop.engine.DesktopThumbnailCache.applyExifOrientation(rect, 3)
        assertEquals(120, rot180.width)
        assertEquals(80, rot180.height)
        assertEquals(0xFFFF0000.toInt(), rot180.getRGB(119, 79))
    }

    private fun createZip(target: File, entries: Map<String, ByteArray>): File {
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return target
    }
}
