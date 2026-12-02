# ============================================================================
# Shiori DCIM Android Release R8 / ProGuard 保护规则（M4.4）
#
# 目标：在开启 R8 全量代码混淆压缩（isMinifyEnabled = true）与资源裁剪（isShrinkResources = true）
#       的同时，100% 保护 Kotlinx Serialization、Ktor CIO 联机服务端、Coil 图库解码、
#       Media3 ExoPlayer 视频播放与 ExifInterface 反射/序列化入口。
# ============================================================================

# 保留行号与源文件属性，确保任何线上崩溃日志可读可定位
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# ---------- 1. Kotlinx Serialization（AppSettings / AndroidUserPrefs / Undo / Bridge DTO） ----------
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 保护所有 io.github.nanodaovo.shioridcim 下标注 @Serializable 的类及其生成的 $$serializer 与 Companion
-keep,includedescriptorclasses class io.github.nanodaovo.shioridcim.**$$serializer { *; }
-keepclassmembers class io.github.nanodaovo.shioridcim.** {
    *** Companion;
    public static ** valueOf(java.lang.String);
    public static **[] values();
}
-keepclasseswithmembers class io.github.nanodaovo.shioridcim.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class io.github.nanodaovo.shioridcim.** { *; }

# ---------- 2. Ktor 3.0.3 CIO Server + WebSockets + ContentNegotiation ----------
-keep class io.ktor.** { *; }
-keep class kotlinx.io.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.io.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.management.**
-dontwarn sun.misc.**
-dontwarn java.awt.**
-dontwarn javax.naming.**

# ---------- 3. Kotlin Coroutines & AtomicFU ----------
-dontwarn kotlinx.coroutines.debug.**
-dontwarn kotlinx.atomicfu.**

# ---------- 4. Jetpack Media3 ExoPlayer & Coil 2.7 (Video / GIF) ----------
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class coil.decode.** { *; }
-keep class coil.fetch.** { *; }
-dontwarn coil.**

# ---------- 5. AndroidX ExifInterface & 本应用 Activity / Service 入口 ----------
-keep class androidx.exifinterface.** { *; }
-keep class io.github.nanodaovo.shioridcim.android.ShioriDcimApplication { *; }
-keep class io.github.nanodaovo.shioridcim.android.MainActivity { *; }
-keep class io.github.nanodaovo.shioridcim.android.MediaPickerActivity { *; }
-keep class io.github.nanodaovo.shioridcim.android.engine.BatchRepairForegroundService { *; }
-keep class io.github.nanodaovo.shioridcim.android.engine.PhoneBridgeService { *; }
