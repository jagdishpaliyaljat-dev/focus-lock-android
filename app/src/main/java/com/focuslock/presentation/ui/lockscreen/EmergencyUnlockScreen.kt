package com.focuslock.presentation.ui.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy900
import com.focuslock.presentation.ui.theme.Navy950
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

    // Use VM state as source of truth where possible
    val started = state.started || localStarted
    val secondsLeft = if (state.started) state.secondsLeft else localSeconds

    LaunchedEffect(started, secondsLeft) {
        if (started && secondsLeft > 0) {
            delay(1000)
            if (state.started) viewModel.tick() else localSeconds = localSeconds - 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy950, Color(0xFF1A1010), Navy950)))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text("Emergency Unlock", style = MaterialTheme.typography.headlineLarge, color = Color.White)
        Text(
            "Use only when truly necessary. Max 2 per month. Reason is logged. 10-minute wait required.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFFCA5A5)
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Remaining this month: ${state.remaining} / 2", color = Color.White, style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = state.reason,
                    onValueChange = viewModel::updateReason,
                    label = { Text("Why do you need to unlock? (required)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Emerald500,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedLabelColor = Emerald500,
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Emerald500,
                        focusedContainerColor = Navy900,
                        unfocusedContainerColor = Navy900
                    )
                )
                if (state.error != null) {
                    Text(state.error!!, color = Color(0xFFF87171), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (!started) {
            FocusPrimaryButton(
                text = "Start 10-Minute Wait",
                onClick = { viewModel.start(); localStarted = true },
                enabled = state.reason.isNotBlank() && state.remaining > 0
            )
        } else {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("Wait timer", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    val min = secondsLeft / 60
                    val sec = secondsLeft % 60
                    Text(String.format("%02d:%02d", min, sec), style = MaterialTheme.typography.displayMedium, color = Emerald500)
                    Spacer(Modifier.height(8.dp))
                    Text("Use this time to reconsider. This unlock will be logged.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                }
            }

            FocusPrimaryButton(
                text = if (secondsLeft > 0) "Wait..." else "Confirm Emergency Unlock",
                onClick = { viewModel.confirm { onConfirm(state.reason) } },
                enabled = secondsLeft == 0 && !state.confirmed
            )
            if (state.confirmed) {
                Text("Emergency unlock granted and logged.", color = Emerald500)
            }
        }

        TextButton(onClick = onCancel) { Text("Cancel", color = Color(0xFF94A3B8)) }
    }
}
