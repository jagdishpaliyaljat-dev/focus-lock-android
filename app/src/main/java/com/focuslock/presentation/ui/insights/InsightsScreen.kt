package com.focuslock.presentation.ui.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald400
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy950
import com.focuslock.presentation.viewmodel.InsightsViewModel
import kotlinx.coroutines.delay

@Composable
fun InsightsScreen(viewModel: InsightsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.pomodoroRunning) {
        while (state.pomodoroRunning) {
            delay(1000)
            viewModel.tickPomodoro()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy950, Color(0xFF0F1A2E), Navy950)))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Insights", style = MaterialTheme.typography.headlineLarge, color = Color.White)
        Text("Your focus progress, based on local block logs.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Time Saved", "${state.timeSavedMinutes}m", "Estimate (3m/block)", Modifier.weight(1f))
            StatCard("Blocked Today", "${state.blockedToday}", "Attempts blocked", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Current Streak", "${state.streakDays} days", "Consecutive active days", Modifier.weight(1f))
            StatCard("This Week", "${state.blockedThisWeek}", "Blocked attempts", Modifier.weight(1f))
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Blocked Attempts (last 14 days)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(12.dp))
                if (state.dailyCounts.isEmpty()) {
                    Text("No data yet. Start a focus session to see insights.", style = MaterialTheme.typography.bodySmall, color = Emerald400)
                } else {
                    BlockedChart(counts = state.dailyCounts)
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Weekly Report", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Blocked this week: ${state.blockedThisWeek}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                Text("Estimated time saved: ${state.timeSavedMinutes} minutes", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                Text("Streak: ${state.streakDays} days", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                Spacer(Modifier.height(4.dp))
                Text("Weekly report is generated locally from on-device logs.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Pomodoro Focus Mode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                val min = state.pomodoroSecondsLeft / 60
                val sec = state.pomodoroSecondsLeft % 60
                Text("${state.pomodoroMode}: ${String.format("%02d:%02d", min, sec)}", style = MaterialTheme.typography.headlineMedium, color = Emerald500)
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(onClick = viewModel::togglePomodoro) {
                        Text(if (state.pomodoroRunning) "Pause" else "Start", color = Emerald400)
                    }
                    TextButton(onClick = viewModel::resetPomodoro) {
                        Text("Reset", color = Color(0xFF94A3B8))
                    }
                }
                Text("Simple local Pomodoro timer (25/5).", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, note: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = Emerald400)
        }
    }
}

@Composable
private fun BlockedChart(counts: List<Pair<String, Int>>) {
    val max = (counts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Canvas(modifier = Modifier.fillMaxWidth().height(160.dp)) {
        val barSpace = size.width / counts.size
        val barWidth = barSpace * 0.6f
        counts.forEachIndexed { index, (_, count) ->
            val barHeight = (count.toFloat() / max) * (size.height - 20f)
            val left = index * barSpace + (barSpace - barWidth) / 2
            drawRect(
                color = Color(0xFF1F3A33),
                topLeft = Offset(left, 0f),
                size = Size(barWidth, size.height - 20f)
            )
            drawRect(
                brush = Brush.verticalGradient(listOf(Emerald400, Emerald500)),
                topLeft = Offset(left, size.height - 20f - barHeight),
                size = Size(barWidth, barHeight)
            )
        }
    }
    Text("Last ${counts.size} days", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
}
