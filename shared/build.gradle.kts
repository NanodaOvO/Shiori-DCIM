// ==========================================
// :shared 共享模块构建配置
// 写在这里面的 Kotlin 代码会同时编译给 Windows 桌面端和 Android 手机端复用！
// ==========================================

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    // 统一使用本机已安装的 JDK 17 工具链
    jvmToolchain(17)

    // 目标平台 1：Android 手机端
    androidTarget()

    // 目标平台 2：JVM 桌面端（Windows）
    jvm()

    sourceSets {
        // 双端完全共享的代码与依赖（核心算法、MP4原位改写、共享UI）
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }

        // 单元测试代码（运行在 JVM 上，毫秒级跑完所有核心引擎测试）
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        // Android 专属实现（如读取/刷新 MediaStore、ExifInterface）
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.exifinterface)
            implementation(libs.androidx.core.ktx)
        }

        // Windows 桌面端专属实现
        jvmMain.dependencies {
            implementation(compose.desktop.common)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

android {
    namespace = "io.github.nanodaovo.shioridcim.shared"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
