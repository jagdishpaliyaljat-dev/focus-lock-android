package com.focuslock.presentation.ui.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.viewmodel.StudentLauncherViewModel
import com.focuslock.service.BlockingForegroundService
import dagger.hilt.android.AndroidEntryPoint

/**
 * Optional, ultra-minimal text-only Student Home Launcher (Olauncher / Niagara style).
 * Keeping this as a separate HOME Activity lets users opt in safely while keeping
 * [com.focuslock.presentation.ui.MainActivity] as the normal dashboard app icon.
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
            viewModel.refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                    onRequestDefaultLauncher = { requestDefaultLauncher() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing the hardware/gesture Home button always collapses back to the calm Home screen.
        drawerOpen = false
        viewModel.clearSearch()
        viewModel.refreshApps()
    }

    override fun onResume() {
        super.onResume()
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
