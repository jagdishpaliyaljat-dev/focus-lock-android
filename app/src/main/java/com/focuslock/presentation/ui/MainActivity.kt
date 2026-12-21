package com.focuslock.presentation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.lockscreen.EmergencyUnlockScreen
import com.focuslock.presentation.ui.lockscreen.LockScreen
import com.focuslock.presentation.ui.navigation.MainNavHost
import com.focuslock.presentation.ui.onboarding.OnboardingScreen
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.viewmodel.OnboardingViewModel
import com.focuslock.service.BlockingForegroundService
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusLockTheme {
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
                        onEmergencyUnlock = {
                            previewLockScreen = false
                            previewEmergency = true
                        }
                    )
                    previewEmergency -> EmergencyUnlockScreen(
                        remainingThisMonth = 2,
                        onCancel = { previewEmergency = false },
                        onConfirm = { /* Phase 5: log + unlock */ }
                    )
                    onboardingDone == null -> FocusSplash()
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

@Composable
private fun FocusSplash() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val progress by animateFloatAsState(
        targetValue = if (shown) 0.78f else 0.12f,
        animationSpec = tween(550),
        label = "splashProgress"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(420),
        label = "splashAlpha"
    )

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            BrandMark()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .alpha(contentAlpha),
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(P.hero)
                        .border(1.dp, P.heroLine, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "fl",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 34.sp,
                            lineHeight = 34.sp
                        ),
                        color = P.accent,
                        letterSpacing = (-1.4).sp
                    )
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "A quieter\nphone.",
                    style = MaterialTheme.typography.displayMedium,
                    color = P.ink,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Make room for what matters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                ProgressTrack(progress = progress, fillColor = P.ink)
                Spacer(Modifier.height(12.dp))
                Eyebrow("Preparing your focus space")
            }
        }
    }
}
