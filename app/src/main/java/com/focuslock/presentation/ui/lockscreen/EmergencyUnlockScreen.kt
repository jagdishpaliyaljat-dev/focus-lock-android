package com.focuslock.presentation.ui.lockscreen

import com.focuslock.presentation.ui.theme.P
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.dangerSoft
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.mutedLight
import com.focuslock.presentation.ui.theme.P.accent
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
            if (state.started) viewModel.tick() else localSeconds = localSeconds - 1
        }
    }

    val remaining = remainingThisMonth ?: state.remaining

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(P.ink)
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
            Eyebrow("Emergency unlock", color = P.canvas.copy(alpha = 0.45f))
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(P.dangerSoft.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = P.dangerSoft,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Use only when\nit truly matters.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = P.canvas
                )
            }

            Text(
                text = "Max 2 per month. Your reason is logged. A 10-minute wait gives you time to reconsider.",
                style = MaterialTheme.typography.bodyMedium,
                color = P.canvas.copy(alpha = 0.6f)
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = P.canvas.copy(alpha = 0.06f),
                border = androidx.compose.foundation.BorderStroke(1.dp, P.canvas.copy(alpha = 0.1f))
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Remaining this month",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.canvas.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$remaining / 2",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (remaining > 0) P.accent else P.dangerSoft,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "REASON",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        color = P.canvas.copy(alpha = 0.45f)
                    )
                    androidx.compose.foundation.text.BasicTextField(
                        value = state.reason,
                        onValueChange = viewModel::updateReason,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(P.canvas.copy(alpha = 0.05f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.canvas),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(P.accent),
                        minLines = 3,
                        maxLines = 5,
                        decorationBox = { inner ->
                            Box {
                                if (state.reason.isEmpty()) {
                                    Text(
                                        "Why do you need to unlock?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = P.canvas.copy(alpha = 0.28f)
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
                            color = P.dangerSoft
                        )
                    }
                }
            }

            if (!started) {
                FocusButton(
                    text = "Start 10-minute wait",
                    onClick = { viewModel.start(); localStarted = true },
                    enabled = state.reason.isNotBlank() && state.remaining > 0,
                    variant = FocusButtonVariant.Secondary
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = P.canvas.copy(alpha = 0.06f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, P.canvas.copy(alpha = 0.1f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Eyebrow("Wait timer", color = P.canvas.copy(alpha = 0.45f))
                        Spacer(Modifier.height(10.dp))
                        val min = secondsLeft / 60
                        val sec = secondsLeft % 60
                        Text(
                            text = String.format("%02d:%02d", min, sec),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 56.sp,
                                letterSpacing = (-1).sp
                            ),
                            color = P.accent
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Use this time to reconsider. This unlock will be logged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.canvas.copy(alpha = 0.52f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                FocusButton(
                    text = if (secondsLeft > 0) "Wait…" else "Confirm emergency unlock",
                    onClick = { viewModel.confirm { onConfirm(state.reason) } },
                    enabled = secondsLeft == 0 && !state.confirmed,
                    variant = FocusButtonVariant.Secondary
                )

                if (state.confirmed) {
                    Text(
                        text = "Emergency unlock granted and logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.accent
                    )
                }
            }

            TextButton(onClick = onCancel) {
                Text("Cancel", color = P.canvas.copy(alpha = 0.55f))
            }
        }
    }
}
