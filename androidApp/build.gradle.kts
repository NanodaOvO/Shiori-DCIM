// ==========================================
// :androidApp 小米/安卓手机端构建配置（M4.4：正式签名 + R8 代码压缩 + 资源裁剪）
// 打包测试 APK 命令：.\gradlew.bat :androidApp:assembleDebug
// 打包正式瘦身 APK：.\gradlew.bat :androidApp:packageReleaseApk
// ==========================================

import java.io.File
import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val shioriReleaseVersion = "0.4.5"

// 优先从环境变量 / 工程外侧便携目录 `../Shiori DCIM FILE/keystore/signing.properties` 加载正式签名配置，绝不把密钥写进 Git 仓！
data class ReleaseSigningParams(
    val storeFile: File,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

fun resolveReleaseSigningParams(): ReleaseSigningParams? {
    val envStore = System.getenv("SHIORI_KEYSTORE_FILE")?.trim().orEmpty()
    val envStorePass = System.getenv("SHIORI_KEYSTORE_PASSWORD")?.trim().orEmpty()
    val envAlias = System.getenv("SHIORI_KEY_ALIAS")?.trim().orEmpty()
    val envKeyPass = System.getenv("SHIORI_KEY_PASSWORD")?.trim().orEmpty()
    if (envStore.isNotEmpty() && envStorePass.isNotEmpty() && envAlias.isNotEmpty() && envKeyPass.isNotEmpty()) {
        val f = File(envStore)
        if (f.isFile) return ReleaseSigningParams(f, envStorePass, envAlias, envKeyPass)
    }

    val propFile = rootProject.projectDir.parentFile.resolve("Shiori DCIM FILE/keystore/signing.properties")
    if (!propFile.isFile) return null
    val props = Properties()
    val raw = propFile.readText(Charsets.UTF_8).trimStart('\uFEFF')
    props.load(StringReader(raw))

    val sf = props.getProperty("storeFile")?.trim().orEmpty()
    val sp = props.getProperty("storePassword")?.trim().orEmpty()
    val ka = props.getProperty("keyAlias")?.trim().orEmpty()
    val kp = props.getProperty("keyPassword")?.trim().orEmpty()
    if (sf.isEmpty() || sp.isEmpty() || ka.isEmpty() || kp.isEmpty()) return null
    val resolvedFile = File(sf).let { if (it.isAbsolute) it else File(propFile.parentFile, sf) }
    return if (resolvedFile.isFile) ReleaseSigningParams(resolvedFile, sp, ka, kp) else null
}

val releaseSigningParams = resolveReleaseSigningParams()

android {
    namespace = "io.github.nanodaovo.shioridcim"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.nanodaovo.shioridcim"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 24
        versionName = shioriReleaseVersion
        // 仅保留本应用支持的 4 种语言资源（剔除 AndroidX/Material 自带的几十种未用语言字符串，显著瘦身）
        resourceConfigurations += listOf("en", "zh", "zh-rCN", "zh-rTW", "ja")
    }

    signingConfigs {
        if (releaseSigningParams != null) {
            create("release") {
                storeFile = releaseSigningParams.storeFile
                storePassword = releaseSigningParams.storePassword
                keyAlias = releaseSigningParams.keyAlias
                keyPassword = releaseSigningParams.keyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/INDEX.LIST",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/DEPENDENCIES",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/previous-compilation-data.bin",
                "DebugProbesKt.bin",
            )
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (releaseSigningParams != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // 引入双端共享核心模块（主题、Material Symbols 图标、MP4 原位修补引擎、批量算法、撤销模型）
    implementation(projects.shared)
    implementation(compose.material3)
    implementation(compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Coil 极速缩略图引擎（含视频首帧解码与 GIF 动图解码，支撑 3.5 万+ 大图库流畅滑动）
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coil.gif)

    // Jetpack Media3 ExoPlayer（内置纯净视频播放器，仅增加约 ~2 MB APK 体积）
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    // M4.2 Android 端 Ktor CIO 轻量联机服务端（USB adb forward + Wi-Fi 局域网遥控与直推）
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.serialization.kotlinx.json)

    testImplementation(libs.kotlin.test)
}

// 将构建完成的正式 R8 签名 APK 归档为规范版本名，便于统一发版
val packageReleaseApk by tasks.registering(Copy::class) {
    group = "distribution"
    description = "Assemble and archive signed R8-minified Android Release APK"
    dependsOn("assembleRelease")
    from(layout.buildDirectory.file("outputs/apk/release/androidApp-release.apk"))
    into(layout.buildDirectory.dir("releases"))
    rename { "Shiori-DCIM-v$shioriReleaseVersion-android-release.apk" }
}
