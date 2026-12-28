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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.lockscreen.LockScreen
import com.focuslock.presentation.ui.navigation.MainNavHost
import com.focuslock.presentation.ui.onboarding.OnboardingScreen
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.viewmodel.OnboardingViewModel
import com.focuslock.service.BlockingForegroundService
import com.focuslock.util.CrashReporter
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
                var pendingCrashReport by remember { mutableStateOf(CrashReporter.readLastCrash(this@MainActivity)) }

                when {
                    previewLockScreen -> LockScreen(
                        reason = "Preview: this app is blocked by your focus rule.",
                        streakDays = 3,
                        nextUnlock = "20:00–20:30",
                        onGoBack = { previewLockScreen = false }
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
                            onOpenLockScreenPreview = { previewLockScreen = true }
                        )
                    }
                }

                pendingCrashReport?.let { report ->
                    AlertDialog(
                        onDismissRequest = { pendingCrashReport = null },
                        containerColor = P.surfaceElevated,
                        title = {
                            Text(
                                text = "Previous crash captured",
                                style = MaterialTheme.typography.headlineSmall,
                                color = P.ink
                            )
                        },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                Text(
                                    text = "Tap Copy report and share it so this bug can be fixed exactly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = P.muted
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = report.take(2500),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    ),
                                    color = P.inkSoft
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val copied = CrashReporter.copyToClipboard(this@MainActivity, report)
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    if (copied) "Crash report copied" else "Could not copy crash report",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                pendingCrashReport = null
                            }) {
                                Text("Copy report", color = P.accent)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                CrashReporter.clearLastCrash(this@MainActivity)
                                pendingCrashReport = null
                            }) {
                                Text("Clear", color = P.muted)
                            }
                        }
                    )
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
        com.focuslock.presentation.ui.components.ConcentricAura(
            color = P.line,
            rings = 3,
            baseRadiusFraction = 0.24f,
            stepFraction = 0.14f,
            strokeWidth = 0.75.dp
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp),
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
                        .size(72.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(P.surface)
                        .border(0.75.dp, P.line, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "fl",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 36.sp,
                            lineHeight = 36.sp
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
                ProgressTrack(progress = progress, fillColor = P.ink, height = 3.dp)
                Spacer(Modifier.height(12.dp))
                Eyebrow("Preparing your focus space")
            }
        }
    }
}
