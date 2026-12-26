package com.focuslock.presentation.ui.lockscreen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.ConcentricAura
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.theme.FrauncesFamily
import com.focuslock.presentation.ui.theme.FocusLockTheme
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.service.blocking.MindfulPauseManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * Serene Alabaster Studio light breathing pause shown before entering a daily-limited
 * app so users break automatic muscle-memory opening habits.
 */
@AndroidEntryPoint
class MindfulPauseActivity : ComponentActivity() {

    @Inject lateinit var mindfulPauseManager: MindfulPauseManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        val pauseSeconds = intent.getIntExtra(EXTRA_SECONDS, 10).coerceIn(5, 30)
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(targetPackage, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(targetPackage)

        setContent {
            FocusLockTheme {
                var secondsLeft by remember { mutableIntStateOf(pauseSeconds) }
                LaunchedEffect(secondsLeft) {
                    if (secondsLeft > 0) {
                        delay(1_000L)
                        secondsLeft -= 1
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(P.hero)
                ) {
                    ConcentricAura(
                        color = P.heroLine,
                        rings = 4,
                        baseRadiusFraction = 0.22f,
                        stepFraction = 0.14f,
                        strokeWidth = 0.75.dp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 26.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Eyebrow("Mindful pause", color = P.heroMuted)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Take a breath before\nopening $appLabel.",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = FrauncesFamily,
                                fontStyle = FontStyle.Normal
                            ),
                            color = P.onHero,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Do you genuinely need this right now, or is it just habit?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.heroMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(34.dp))
                        Surface(
                            modifier = Modifier.size(144.dp),
                            shape = CircleShape,
                            color = P.heroSurface,
                            border = BorderStroke(0.75.dp, P.heroLine)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (secondsLeft > 0) "$secondsLeft" else "Ready",
                                    style = MaterialTheme.typography.displayLarge
                                        .tabular()
                                        .copy(
                                            fontSize = if (secondsLeft > 0) 56.sp else 28.sp,
                                            lineHeight = if (secondsLeft > 0) 56.sp else 32.sp
                                        ),
                                    color = P.heroAccent
                                )
                            }
                        }
                        Spacer(Modifier.height(38.dp))
                        FocusButton(
                            text = "Close & stay focused",
                            onClick = { goHome() },
                            variant = FocusButtonVariant.Primary
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                if (targetPackage.isNotBlank()) {
                                    mindfulPauseManager.grantGracePass(targetPackage)
                                }
                                finish()
                            },
                            enabled = secondsLeft == 0
                        ) {
                            Text(
                                text = if (secondsLeft > 0) "Wait ${secondsLeft}s to continue" else "Continue for 5 minutes",
                                color = if (secondsLeft == 0) P.accentDeep else P.mutedLight
                            )
                        }
                    }
                }
            }
        }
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
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_SECONDS = "extra_seconds"
    }
}
