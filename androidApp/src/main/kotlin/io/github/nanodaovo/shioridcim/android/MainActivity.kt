package io.github.nanodaovo.shioridcim.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.nanodaovo.shioridcim.android.data.AndroidGalleryViewModel
import io.github.nanodaovo.shioridcim.android.data.AndroidPermissionHelper
import io.github.nanodaovo.shioridcim.android.ui.AndroidMainShell
import io.github.nanodaovo.shioridcim.android.ui.LocalAndroidStrings
import io.github.nanodaovo.shioridcim.android.ui.androidStringsFor
import io.github.nanodaovo.shioridcim.ui.i18n.LocalStrings
import io.github.nanodaovo.shioridcim.ui.i18n.stringsFor
import io.github.nanodaovo.shioridcim.ui.theme.ShioriDcimTheme
import io.github.nanodaovo.shioridcim.ui.theme.isEffectiveDarkTheme

/**
 * ============================================================================
 * Shiori DCIM Android 独立版主入口 Activity（M3.1）
 *
 * 亮点：
 * 1. 全局启用 `enableEdgeToEdge()` 并随深浅主题实时同步状态栏/手势导航条图标深浅色；
 * 2. 在 `onResume` 自动重检权限，用户从系统设置打开「所有文件访问」切回后秒速解锁无需重启；
 * 3. 状态托管在 `AndroidGalleryViewModel`，旋转屏幕/折叠屏展开零重载、不丢选图状态！
 * ============================================================================
 */
class MainActivity : ComponentActivity() {

    private val galleryViewModel: AndroidGalleryViewModel by viewModels()

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        galleryViewModel.refreshPermissionsAndLoad(forceReload = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val prefs by galleryViewModel.prefs.collectAsState()
            val isDark = isEffectiveDarkTheme(prefs.themeMode)

            // 随主题模式实时刷新顶部状态栏与底部小白条文字/图标亮暗色
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }

            val sharedStrings = remember(prefs.language) { stringsFor(prefs.language) }
            val androidStrings = remember(prefs.language) { androidStringsFor(prefs.language) }

            ShioriDcimTheme(
                themeMode = prefs.themeMode,
                seedColorHex = prefs.seedColorHex,
            ) {
                CompositionLocalProvider(
                    LocalStrings provides sharedStrings,
                    LocalAndroidStrings provides androidStrings,
                ) {
                    AndroidMainShell(
                        viewModel = galleryViewModel,
                        onRequestAllFilesAccess = {
                            runCatching {
                                startActivity(AndroidPermissionHelper.createAllFilesSettingsIntent(this))
                            }
                        },
                        onRequestRuntimePermissions = {
                            runtimePermLauncher.launch(AndroidPermissionHelper.runtimeReadAndAuxPermissions())
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 前台恢复：重检权限，并按 ContentObserver 标脏或 <3ms 轻量 MediaStore 指纹变动无感静默同步图库
        galleryViewModel.onHostResumed()
    }

    override fun onPause() {
        super.onPause()
        galleryViewModel.onHostPaused()
    }
}
