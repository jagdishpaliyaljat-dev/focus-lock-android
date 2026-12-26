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

    LaunchedEffect(state.started, state.confirmed) {
        while (state.started && !state.confirmed) {
            viewModel.tick()
            if (state.secondsLeft == 0) break
            delay(500L)
        }
    }

    val remaining = remainingThisMonth ?: state.remaining
    val warnTint = P.heroDanger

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
                text = "Max 1 per day and 2 per month. Type the commitment phrase and wait 10 minutes before unlocking.",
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
                            text = "$remaining / ${EmergencyUnlockViewModel.MAX_PER_MONTH}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = if (remaining > 0 && !state.usedToday) P.heroAccent else warnTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (state.usedToday) {
                        Text(
                            text = "Already used today (limit: 1/day).",
                            style = MaterialTheme.typography.bodySmall,
                            color = warnTint
                        )
                    }

                    Eyebrow("Reason (min 10 chars)", color = P.heroMuted)
                    BasicTextField(
                        value = state.reason,
                        onValueChange = viewModel::updateReason,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(P.hero.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.onHero),
                        cursorBrush = SolidColor(P.heroAccent),
                        minLines = 2,
                        maxLines = 4,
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

                    Eyebrow("Type exactly to confirm", color = P.heroMuted)
                    Text(
                        text = state.challengePhrase,
                        style = MaterialTheme.typography.bodySmall,
                        color = P.heroAccent
                    )
                    BasicTextField(
                        value = state.typedChallenge,
                        onValueChange = viewModel::updateTypedChallenge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(P.hero.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.onHero),
                        cursorBrush = SolidColor(P.heroAccent),
                        minLines = 1,
                        maxLines = 2,
                        decorationBox = { inner ->
                            Box {
                                if (state.typedChallenge.isEmpty()) {
                                    Text(
                                        text = "Type the phrase above exactly…",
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

            if (!state.started) {
                FocusButton(
                    text = "Start 10-minute wait",
                    onClick = { viewModel.start() },
                    enabled = state.reason.trim().length >= 10 &&
                        state.challengeMatches &&
                        remaining > 0 &&
                        !state.usedToday,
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
                        val min = state.secondsLeft / 60
                        val sec = state.secondsLeft % 60
                        Text(
                            text = String.format("%02d:%02d", min, sec),
                            style = MaterialTheme.typography.displayMedium
                                .tabular()
                                .copy(fontSize = 58.sp, letterSpacing = (-1).sp),
                            color = P.heroAccent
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
                    text = if (state.secondsLeft > 0) "Wait…" else "Confirm emergency unlock",
                    onClick = { viewModel.confirm { onConfirm(state.reason) } },
                    enabled = state.secondsLeft == 0 && !state.confirmed,
                    variant = FocusButtonVariant.Accent
                )

                if (state.confirmed) {
                    Text(
                        text = "Emergency unlock granted and logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.heroAccent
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
