package com.focuslock.presentation.ui.lockscreen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.EmergencyUnlockViewModel
import kotlinx.coroutines.delay

@Composable
fun EmergencyUnlockScreen(
    remainingThisMonth: Int? = null,
    onCancel: () -> Unit = {},
    onConfirm: (reason: String) -> Unit = {},
    viewModel: EmergencyUnlockViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var localSeconds by remember { mutableIntStateOf(600) }
    var localStarted by remember { mutableStateOf(false) }

    val started = state.started || localStarted
    val secondsLeft = if (state.started) state.secondsLeft else localSeconds

    LaunchedEffect(started, secondsLeft) {
        if (started && secondsLeft > 0) {
            delay(1000)
            if (state.started) viewModel.tick() else localSeconds -= 1
        }
    }

    val remaining = remainingThisMonth ?: state.remaining
    val warnTint = Color(0xFFFFB4AB)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(P.hero)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Eyebrow("Emergency unlock", color = P.heroMuted)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(warnTint.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = warnTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Use only when\nit truly matters.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = P.onHero
                )
            }

            Text(
                text = "Max 2 per month. Your reason is logged. A 10-minute wait gives you time to reconsider.",
                style = MaterialTheme.typography.bodyMedium,
                color = P.heroMuted
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = P.heroSurface,
                border = BorderStroke(1.dp, P.heroLine)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Remaining this month",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.heroMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$remaining / 2",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = if (remaining > 0) P.accent else warnTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Eyebrow("Reason", color = P.heroMuted)
                    BasicTextField(
                        value = state.reason,
                        onValueChange = viewModel::updateReason,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(P.hero.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.onHero),
                        cursorBrush = SolidColor(P.accent),
                        minLines = 3,
                        maxLines = 5,
                        decorationBox = { inner ->
                            Box {
                                if (state.reason.isEmpty()) {
                                    Text(
                                        text = "Why do you need to unlock?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = P.heroMuted.copy(alpha = 0.55f)
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    if (state.error != null) {
                        Text(
                            text = state.error!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = warnTint
                        )
                    }
                }
            }

            if (!started) {
                FocusButton(
                    text = "Start 10-minute wait",
                    onClick = {
                        viewModel.start()
                        localStarted = true
                    },
                    enabled = state.reason.isNotBlank() && remaining > 0,
                    variant = FocusButtonVariant.Accent
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = P.heroSurface,
                    border = BorderStroke(1.dp, P.heroLine)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Eyebrow("Wait timer", color = P.heroMuted)
                        Spacer(Modifier.height(10.dp))
                        val min = secondsLeft / 60
                        val sec = secondsLeft % 60
                        Text(
                            text = String.format("%02d:%02d", min, sec),
                            style = MaterialTheme.typography.displayMedium
                                .tabular()
                                .copy(fontSize = 58.sp, letterSpacing = (-1).sp),
                            color = P.accent
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Use this time to reconsider. This unlock will be logged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.heroMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                FocusButton(
                    text = if (secondsLeft > 0) "Wait…" else "Confirm emergency unlock",
                    onClick = { viewModel.confirm { onConfirm(state.reason) } },
                    enabled = secondsLeft == 0 && !state.confirmed,
                    variant = FocusButtonVariant.Accent
                )

                if (state.confirmed) {
                    Text(
                        text = "Emergency unlock granted and logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.accent
                    )
                }
            }

            TextButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Cancel", color = P.heroMuted)
            }
        }
    }
}
