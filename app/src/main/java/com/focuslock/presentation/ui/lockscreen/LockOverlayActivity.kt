package com.focuslock.presentation.ui.lockscreen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.focuslock.presentation.ui.theme.FocusLockTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class LockOverlayActivity : ComponentActivity() {

    private val reasonState = mutableStateOf("This app is blocked by your focus rule.")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        reasonState.value = intent.getStringExtra(EXTRA_REASON) ?: "This app is blocked by your focus rule."

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        setContent {
            FocusLockTheme {
                LockScreen(
                    reason = reasonState.value,
                    streakDays = 0,
                    nextUnlock = "See Settings",
                    onGoBack = { goHome() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reasonState.value = intent.getStringExtra(EXTRA_REASON) ?: "This app is blocked by your focus rule."
    }

    private fun goHome() {
        runCatching {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(home)
        }
        finish()
    }

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    }
}
