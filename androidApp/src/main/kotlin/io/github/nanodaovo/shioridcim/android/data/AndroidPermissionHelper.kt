package io.github.nanodaovo.shioridcim.android.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * ============================================================================
 * Android 11~16 存储与媒体位置权限状态检测与系统设置跳转助手
 * ============================================================================
 */
data class AndroidPermissionState(
    /** 是否已授予「所有文件访问权限」(Android 11+ MANAGE_EXTERNAL_STORAGE，原地修改 MP4 & mtime 必需) */
    val hasAllFilesAccess: Boolean,
    /** 是否具备基础相册读取能力（全盘权限或标准照片/视频读取权限任一满足即可浏览相册与选图） */
    val hasReadMediaAccess: Boolean,
    /** 是否具备读取原图真实 GPS 权限 (ACCESS_MEDIA_LOCATION) */
    val hasMediaLocationAccess: Boolean,
    /** 是否具备前台服务进度通知权限 (Android 13+ POST_NOTIFICATIONS) */
    val hasNotificationPermission: Boolean,
) {
    /** 是否处于只读浏览降级模式（可流畅看图与给 Telegram 选图，但暂不能原地修改文件） */
    val isReadOnlyMode: Boolean
        get() = hasReadMediaAccess && !hasAllFilesAccess
}

object AndroidPermissionHelper {

    fun checkState(context: Context): AndroidPermissionState {
        val allFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        val readMedia = if (allFiles) {
            true
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) ||
                isGranted(context, Manifest.permission.READ_MEDIA_VIDEO) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        } else {
            isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val mediaLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isGranted(context, Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            true
        }

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        return AndroidPermissionState(
            hasAllFilesAccess = allFiles,
            hasReadMediaAccess = readMedia,
            hasMediaLocationAccess = mediaLoc,
            hasNotificationPermission = notifications,
        )
    }

    /** 构造“一键直达本应用「所有文件访问权限」开关页”的 Intent */
    fun createAllFilesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            if (appIntent.resolveActivity(context.packageManager) != null) {
                appIntent
            } else {
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        }
    }

    /** 构造运行时标准读取权限列表（用于只读降级体验或补充 GPS/通知权限） */
    fun runtimeReadAndAuxPermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.READ_MEDIA_IMAGES
            list += Manifest.permission.READ_MEDIA_VIDEO
            list += Manifest.permission.POST_NOTIFICATIONS
        } else {
            list += Manifest.permission.READ_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                list += Manifest.permission.WRITE_EXTERNAL_STORAGE
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list += Manifest.permission.ACCESS_MEDIA_LOCATION
        }
        return list.toTypedArray()
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
