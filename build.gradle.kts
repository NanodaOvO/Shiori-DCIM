// ==========================================
// 根工程 build.gradle.kts
// 这里只声明各插件（apply false），具体启用交给各个子模块自己决定
// 注意：本项目已通过 gradle/libs.versions.toml 配好 Kotlin，
// 如果 IntelliJ IDEA 顶部弹出“配置 Kotlin (Configure Kotlin)”提示，请直接点忽略/关闭，切勿点击！
// ==========================================

plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
}
