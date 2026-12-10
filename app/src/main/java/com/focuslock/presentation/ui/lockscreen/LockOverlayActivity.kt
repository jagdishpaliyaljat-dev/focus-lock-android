package com.focuslock.presentation.ui.lockscreen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.focuslock.presentation.ui.theme.FocusLockTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class LockOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val reason = intent.getStringExtra(EXTRA_REASON) ?: "This app is blocked by your focus rule."
        val blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE)

        setContent {
            FocusLockTheme(darkTheme = true) {
                var showEmergency by remember { mutableStateOf(false) }
                if (showEmergency) {
                    EmergencyUnlockScreen(
                        remainingThisMonth = 2, // Phase 5: real count from repository
                        onCancel = { showEmergency = false },
                        onConfirm = {
                            // Phase 5: log emergency unlock, temporarily allow package, enforce limit/wait.
                            goHome()
                        }
                    )
                } else {
                    LockScreen(
                        reason = reason,
                        streakDays = 0, // Phase 6
                        nextUnlock = "See Settings",
                        onGoBack = { goHome() },
                        onEmergencyUnlock = { showEmergency = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Keep latest block reason; simplest is to recreate.
        setIntent(intent)
        recreate()
    }

    @Deprecated("Back should not dismiss lock")
    override fun onBackPressed() {
        goHome()
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    }
}
