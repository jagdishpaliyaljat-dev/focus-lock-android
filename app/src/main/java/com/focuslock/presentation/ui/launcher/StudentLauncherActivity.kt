package com.focuslock.presentation.ui.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.viewmodel.StudentLauncherViewModel
import com.focuslock.service.BlockingForegroundService
import dagger.hilt.android.AndroidEntryPoint

/**
 * Optional Student Home Launcher defaulting to the calm iPhone / iOS 18 style
 * (with a one-tap Minimal Text switcher inside Customize).
 * Keeping this as a separate HOME Activity keeps [com.focuslock.presentation.ui.MainActivity]
 * as the normal dashboard app icon.
 */
@AndroidEntryPoint
class StudentLauncherActivity : ComponentActivity() {

    private val viewModel: StudentLauncherViewModel by viewModels()
    private var drawerOpen by mutableStateOf(false)

    private val defaultLauncherResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.refreshApps()
        if (result.resultCode != Activity.RESULT_OK && !StudentLauncherHelper.isDefaultLauncher(this)) {
            StudentLauncherHelper.openDefaultLauncherSettings(this)
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.data?.schemeSpecificPart?.let { LauncherIconCache.evict(it) }
            viewModel.refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        BlockingForegroundService.start(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        setContent {
            FocusLockTheme {
                StudentLauncherScreen(
                    viewModel = viewModel,
                    drawerOpen = drawerOpen,
                    onSetDrawerOpen = { drawerOpen = it },
                    onRequestDefaultLauncher = { requestDefaultLauncher() },
                    onDarkAppearanceChanged = { isDark -> applySystemBarContrast(isDark) }
                )
            }
        }
    }

    private fun applySystemBarContrast(isDarkWallpaper: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDarkWallpaper
            isAppearanceLightNavigationBars = !isDarkWallpaper
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing the hardware/gesture Home button always collapses back to the calm Home screen.
        drawerOpen = false
        viewModel.clearSearch()
        viewModel.onMinuteTick()
        viewModel.refreshApps()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onMinuteTick()
        viewModel.refreshApps()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    private fun requestDefaultLauncher() {
        if (StudentLauncherHelper.isDefaultLauncher(this)) {
            StudentLauncherHelper.openDefaultLauncherSettings(this)
            return
        }
        val intent = StudentLauncherHelper.createDefaultLauncherIntent(this)
        if (intent != null) {
            runCatching { defaultLauncherResult.launch(intent) }
                .onFailure { StudentLauncherHelper.openDefaultLauncherSettings(this) }
        } else {
            StudentLauncherHelper.openDefaultLauncherSettings(this)
        }
    }
}
