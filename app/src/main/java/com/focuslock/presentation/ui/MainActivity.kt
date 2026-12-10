package com.focuslock.presentation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.lockscreen.EmergencyUnlockScreen
import com.focuslock.presentation.ui.lockscreen.LockScreen
import com.focuslock.presentation.ui.navigation.MainNavHost
import com.focuslock.presentation.ui.onboarding.OnboardingScreen
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.viewmodel.OnboardingViewModel
import com.focuslock.service.BlockingForegroundService
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusLockTheme(darkTheme = true) {
                val onboardingViewModel: OnboardingViewModel = hiltViewModel()
                val onboardingDone by onboardingViewModel.isOnboardingDone.collectAsStateWithLifecycle()
                var previewLockScreen by remember { mutableStateOf(false) }
                var previewEmergency by remember { mutableStateOf(false) }

                when {
                    previewLockScreen -> LockScreen(
                        reason = "Preview: this app is blocked by your focus rule.",
                        streakDays = 3,
                        nextUnlock = "20:00 - 20:30",
                        onGoBack = { previewLockScreen = false },
                        onEmergencyUnlock = { previewLockScreen = false; previewEmergency = true }
                    )
                    previewEmergency -> EmergencyUnlockScreen(
                        remainingThisMonth = 2,
                        onCancel = { previewEmergency = false },
                        onConfirm = { /* Phase 5: log + unlock */ }
                    )
                    onboardingDone == null -> {
                        // Loading splash state (brief)
                    }
                    onboardingDone == false -> OnboardingScreen(
                        onFinished = { onboardingViewModel.completeOnboarding() }
                    )
                    else -> {
                        LaunchedEffect(Unit) {
                            BlockingForegroundService.start(this@MainActivity)
                        }
                        MainNavHost(
                            onOpenLockScreenPreview = { previewLockScreen = true },
                            onOpenEmergencyPreview = { previewEmergency = true }
                        )
                    }
                }
            }
        }
    }
}
