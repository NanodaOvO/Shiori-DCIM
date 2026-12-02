// ==========================================
// 项目总配置文件：声明下载依赖的仓库地址以及包含的子模块
// ==========================================

rootProject.name = "ShioriDCIM"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// 本项目由 3 个核心模块组成：
// 1. :shared     -> Windows 与 Android 共享的核心引擎（MP4原位修补、文件名解析、时间兜底链、批处理计划、共享UI）
// 2. :desktopApp -> Windows 桌面端入口程序（负责重型 iOS 转换与大屏操作）
// 3. :androidApp -> 小米/安卓手机端 App（负责本地极速修改、媒体库刷新与 PC 联机执行端）
include(":shared")
include(":desktopApp")
include(":androidApp")
