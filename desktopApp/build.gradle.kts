// ==========================================
// :desktopApp Windows 桌面端构建配置（M4.4：便携 Full / Lite 双发版）
// 运行命令：.\gradlew.bat :desktopApp:run
// 打包便携双版：.\gradlew.bat :desktopApp:packagePortableDual
// ==========================================

import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.File

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)
}

tasks.withType<Test>().configureEach {
    System.getProperty("mtf.dumpPreviewDir")?.let { systemProperty("mtf.dumpPreviewDir", it) }
}

dependencies {
    // 引入双端共享核心模块
    implementation(projects.shared)
    // 引入当前操作系统（Windows）对应的 Compose 桌面渲染引擎
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    // 调用 Windows 10/11 原生 DWM / uxtheme / COM (IFileOpenDialog / IShellLinkW) / HKCU API
    implementation(libs.jna)
    implementation(libs.jna.platform)

    // M4.2 PC <-> Android Ktor 联机客户端（USB adb forward + Wi-Fi 局域网）
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.serialization.kotlinx.json)

    // 桌面端引擎单元测试（含 Ktor 真实本地环回 Server <-> Client 端到端测试）
    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.core)
    testImplementation(libs.ktor.server.cio)
    testImplementation(libs.ktor.server.content.negotiation)
    testImplementation(libs.ktor.server.websockets)
}

val shioriReleaseVersion = "0.4.5"

compose.desktop {
    application {
        // 桌面程序启动入口函数所在类
        mainClass = "io.github.nanodaovo.shioridcim.desktop.MainKt"
        jvmArgs("-Dfile.encoding=UTF-8")

        // Windows 便携绿包（createDistributable）与原生分发元信息
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Shiori DCIM"
            // Compose Windows 分发插件要求 MAJOR >= 1；对外发版包名与界面统一展示 v0.4.5
            packageVersion = "1.0.5"
            description = "Shiori DCIM v$shioriReleaseVersion - Media Migration and Timestamp Workbench"
            vendor = "Shiori DCIM"

            // 显式声明 jlink 精简运行时所需模块（含 jdk.crypto.ec 保障 Ktor HTTPS 官方源下载与 CJK 编码）
            modules(
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.sql",
                "java.xml",
                "jdk.charsets",
                "jdk.crypto.ec",
                "jdk.crypto.cryptoki",
                "jdk.unsupported",
                "jdk.zipfs",
            )

            windows {
                iconFile.set(project.file("src/main/resources/icons/shiori_icon.ico"))
            }
        }
    }
}

// ============================================================================
// M4.4 便携绿色双发版自动化装配任务：
//   - packagePortableLite : 零预装引擎轻装绿包（首启触发按需引擎勾选引导）
//   - packagePortableFull : 内置 ExifTool/FFmpeg/ImageMagick/ADB 全量绿包（离线开箱即用）
//   - packagePortableDual : 一键同时产出 Lite + Full 目录与 .zip 压缩包
// ============================================================================

val distributableAppDir = layout.buildDirectory.dir("compose/binaries/main/app/Shiori DCIM")
val releasesDir = layout.buildDirectory.dir("releases")

val portableLiteStageDir = releasesDir.map { it.dir("Shiori-DCIM-v$shioriReleaseVersion-win64-portable-Lite") }
val portableFullStageDir = releasesDir.map { it.dir("Shiori-DCIM-v$shioriReleaseVersion-win64-portable-Full") }

fun resolveBundleToolsSourceDir(): File {
    val override = providers.gradleProperty("shiori.bundleToolsDir").orNull?.trim().orEmpty()
    if (override.isNotEmpty()) return File(override)
    val sibling = rootProject.projectDir.parentFile.resolve("Shiori DCIM FILE/tools")
    if (sibling.isDirectory) return sibling
    return rootProject.projectDir.resolve("tools")
}

fun buildPortableReadmeText(isFull: Boolean): String = buildString {
    val edition = if (isFull) "Full (All-in-One Offline Edition)" else "Lite (On-Demand Edition)"
    appendLine("============================================================")
    appendLine("Shiori DCIM v$shioriReleaseVersion — Windows Portable $edition")
    appendLine("============================================================")
    appendLine()
    appendLine("[中文说明]")
    appendLine("1. 纯便携零 C 盘污染：双击 Shiori DCIM.exe 即可运行。")
    appendLine("   所有设置、时光机快照、缩略图缓存、临时文件与按需下载的引擎均透明存放在同级 .\\data\\ 目录中，绝不污染 C 盘。")
    if (isFull) {
        appendLine("2. Full 全量版说明：已内置 ExifTool / FFmpeg / ImageMagick / ADB 于 .\\tools\\ 目录，完全离线开箱即用。")
        appendLine("   后续如需升级单个引擎，可在「设置 → 引擎管理」在线更新（将写入 .\\data\\tools\\ 覆盖内置版，移除即回退内置版）。")
    } else {
        appendLine("2. Lite 轻装版说明：首次启动将弹出「按需安装运行引擎」勾选引导，可直连官方源（支持 GitHub 镜像前缀与系统代理）")
        appendLine("   按需下载至 .\\data\\tools\\，也可随时在「设置 → 引擎管理」离线导入 .zip 或指认本机已有程序。")
    }
    appendLine("3. 彻底卸载（零残留）：若曾在「设置」里开启过右键菜单或桌面/开始菜单快捷方式，先将对应开关关闭，再直接删除本文件夹即可。")
    appendLine()
    appendLine("[English]")
    appendLine("1. 100% Portable (Zero C: Drive Writes): Launch Shiori DCIM.exe directly.")
    appendLine("   Settings, Time Machine snapshots, thumbnail cache, temp files, and managed engines are stored transparently inside .\\data\\.")
    if (isFull) {
        appendLine("2. Full Edition: Pre-bundles ExifTool, FFmpeg, ImageMagick, and ADB under .\\tools\\ for offline out-of-the-box use.")
    } else {
        appendLine("2. Lite Edition: Prompts on first launch to download only the engines you need from official upstream releases, import .zip archives, or use existing binaries on your PC.")
    }
    appendLine("3. Clean Removal: Turn off optional Context Menu / Shortcut switches in Settings (if enabled), then delete this folder.")
}

val preparePortableLite by tasks.registering(Sync::class) {
    group = "distribution"
    description = "Assemble portable green Lite edition folder (no pre-bundled engines)"
    dependsOn("createDistributable")
    from(distributableAppDir)
    into(portableLiteStageDir.map { it.dir("Shiori DCIM") })
    doLast {
        val appOut = portableLiteStageDir.get().dir("Shiori DCIM").asFile
        File(appOut, "data").mkdirs()
        File(appOut, "README_PORTABLE.txt").writeText(buildPortableReadmeText(isFull = false), Charsets.UTF_8)
    }
}

val packagePortableLite by tasks.registering(Zip::class) {
    group = "distribution"
    description = "Package Windows portable green Lite edition .zip"
    dependsOn(preparePortableLite)
    isZip64 = true
    archiveFileName.set("Shiori-DCIM-v$shioriReleaseVersion-win64-portable-Lite.zip")
    destinationDirectory.set(releasesDir)
    from(portableLiteStageDir)
}

val preparePortableFull by tasks.registering(Sync::class) {
    group = "distribution"
    description = "Assemble portable green Full edition folder (with bundled ExifTool/FFmpeg/ImageMagick/ADB)"
    dependsOn("createDistributable")
    from(distributableAppDir)
    into(portableFullStageDir.map { it.dir("Shiori DCIM") })
    doFirst {
        val toolsSrc = resolveBundleToolsSourceDir()
        val required = listOf(
            "exiftool/exiftool.exe",
            "ffmpeg/ffmpeg.exe",
            "imagemagick/magick.exe",
            "adb/adb.exe",
        )
        val missing = required.filter { !File(toolsSrc, it).isFile }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing bundled engines under ${toolsSrc.absolutePath}: ${missing.joinToString(", ")}. " +
                    "Pass -Pshiori.bundleToolsDir=<path> to specify a complete tools directory.",
            )
        }
    }
    doLast {
        val toolsSrc = resolveBundleToolsSourceDir()
        val appOut = portableFullStageDir.get().dir("Shiori DCIM").asFile
        val toolsDst = File(appOut, "tools")
        project.copy {
            from(toolsSrc)
            into(toolsDst)
            include("exiftool/**", "ffmpeg/**", "imagemagick/**", "adb/**")
        }
        File(appOut, "data").mkdirs()
        File(appOut, "README_PORTABLE.txt").writeText(buildPortableReadmeText(isFull = true), Charsets.UTF_8)
    }
}

val packagePortableFull by tasks.registering(Zip::class) {
    group = "distribution"
    description = "Package Windows portable green Full edition .zip"
    dependsOn(preparePortableFull)
    isZip64 = true
    archiveFileName.set("Shiori-DCIM-v$shioriReleaseVersion-win64-portable-Full.zip")
    destinationDirectory.set(releasesDir)
    from(portableFullStageDir)
}

val packagePortableDual by tasks.registering {
    group = "distribution"
    description = "Build both Windows portable green Lite and Full editions (.zip + unpacked folders)"
    dependsOn(packagePortableLite, packagePortableFull)
}
