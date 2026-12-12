package com.focuslock.presentation.ui.insights

import com.focuslock.presentation.ui.theme.P
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.components.LargeProgressRing
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.lineSoft
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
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

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 28.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(30.dp))
            ScreenHeader(
                eyebrow = "Patterns",
                title = "Insights.",
                subtitle = "A quiet record of the attention you kept for yourself."
            )
            Spacer(Modifier.height(22.dp))

            InkCard(cornerRadius = 32.dp, contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Eyebrow("This week", color = P.canvas.copy(alpha = 0.55f))
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${state.blockedThisWeek}",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp, lineHeight = 64.sp),
                                color = P.canvas
                            )
                            Text(
                                text = if (state.blockedThisWeek == 1) "block" else "blocks",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.canvas.copy(alpha = 0.55f),
                                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = if (state.blockedThisWeek == 0) {
                                "A clean slate. Your first rule will start the story."
                            } else {
                                "Distractions kept out this week."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = P.canvas.copy(alpha = 0.58f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(P.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "↗",
                            style = MaterialTheme.typography.titleLarge,
                            color = P.ink
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                if (state.dailyCounts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(P.canvas.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No blocked attempts logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.canvas.copy(alpha = 0.45f)
                        )
                    }
                } else {
                    ActivityChart(counts = state.dailyCounts)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "14 DAYS AGO",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = P.canvas.copy(alpha = 0.34f)
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "TODAY",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = P.accent
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatSaved(state.timeSavedMinutes)} reclaimed in total",
                        style = MaterialTheme.typography.bodySmall,
                        color = P.canvas.copy(alpha = 0.58f),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "LOCAL ONLY",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = P.canvas.copy(alpha = 0.34f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniStat(
                        label = "Today",
                        value = "${state.blockedToday}",
                        caption = "blocks",
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider()
                    MiniStat(
                        label = "Streak",
                        value = "${state.streakDays}",
                        caption = if (state.streakDays == 1) "day" else "days",
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider()
                    MiniStat(
                        label = "Reclaimed",
                        value = formatSaved(state.timeSavedMinutes),
                        caption = "all time",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            SectionHeading(title = "Focus timer")
            Spacer(Modifier.height(10.dp))
            FocusCard(cornerRadius = 28.dp, contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalSeconds = if (state.pomodoroMode == "Focus") 25 * 60 else 5 * 60
                    val progress = 1f - (state.pomodoroSecondsLeft.toFloat() / totalSeconds)
                    LargeProgressRing(
                        progress = progress,
                        modifier = Modifier.size(112.dp),
                        trackColor = P.lineSoft,
                        ringColor = P.ink,
                        strokeWidth = 5.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(
                                    "%02d:%02d",
                                    state.pomodoroSecondsLeft / 60,
                                    state.pomodoroSecondsLeft % 60
                                ),
                                style = MaterialTheme.typography.headlineSmall,
                                color = P.ink
                            )
                            Text(
                                text = state.pomodoroMode.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                                color = P.muted
                            )
                        }
                    }
                    Spacer(Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .background(P.accentSoft, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (state.pomodoroMode == "Focus") "DEEP WORK" else "SHORT BREAK",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = P.ink
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = if (state.pomodoroRunning) "Stay with it." else "One quiet block at a time.",
                            style = MaterialTheme.typography.headlineSmall,
                            color = P.ink
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "25 minutes on, 5 minutes off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactButton(
                                text = if (state.pomodoroRunning) "Pause" else "Start",
                                onClick = viewModel::togglePomodoro,
                                dark = true,
                                icon = if (state.pomodoroRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                            )
                            CircleIconButton(
                                icon = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset timer",
                                onClick = viewModel::resetPomodoro,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Time reclaimed is an estimate of 3 minutes per blocked attempt. Everything is calculated on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = P.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun ActivityChart(counts: List<Pair<String, Int>>) {
    val max = (counts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        counts.forEachIndexed { index, (_, count) ->
            val fraction = count.toFloat() / max
            val barHeight = (8 + (fraction * 88)).dp
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (index == counts.lastIndex) P.accent
                            else P.canvas.copy(alpha = 0.12f)
                        )
                )
            }
        }
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Eyebrow(label, color = P.muted)
        Spacer(Modifier.height(7.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = P.ink,
            maxLines = 1
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            maxLines = 1
        )
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(46.dp)
            .background(P.line)
    )
}

private fun formatSaved(minutes: Int): String {
    return if (minutes >= 60) {
        val hours = minutes / 60
        val remaining = minutes % 60
        if (remaining == 0) "${hours}h" else "${hours}h ${remaining}m"
    } else {
        "${minutes}m"
    }
}
