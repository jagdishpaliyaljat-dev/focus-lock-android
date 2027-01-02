package com.focuslock.presentation.ui.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.service.study.TapTimerDaySummary
import com.focuslock.service.study.TapTimerEngine
import com.focuslock.service.study.TapTimerPhase
import com.focuslock.service.study.TapTimerSegmentType
import com.focuslock.service.study.TapTimerState
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timelineDayFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/**
 * Reusable Tap-Tap Timer + Full Chronological Timeline view (both Sessions and Gaps).
 * Used directly inside InsightsScreen and wrapped in a modal dialog inside StudentLauncherScreen.
 */
@Composable
fun TapTimerTimelineContent(
    state: TapTimerState,
    nowTickMs: Long,
    onToggle: () -> Unit,
    onEndDay: () -> Unit,
    onDeleteSegment: (String) -> Unit,
    onClearHistory: () -> Unit,
    showHeaderTitle: Boolean = true,
    modifier: Modifier = Modifier
) {
    val today = remember(nowTickMs) { LocalDate.now() }
    val daySummaries = remember(state.segments) { TapTimerEngine.groupSegmentsByDay(state.segments) }
    var selectedDate by remember(daySummaries.firstOrNull()?.date) {
        mutableStateOf(daySummaries.firstOrNull()?.date ?: today)
    }
    var showClearConfirm by remember { mutableStateOf(false) }

    val activeSummary: TapTimerDaySummary? = remember(daySummaries, selectedDate) {
        daySummaries.firstOrNull { it.date == selectedDate } ?: daySummaries.firstOrNull()
    }

    val liveSeconds = TapTimerEngine.liveElapsedSeconds(state, nowTickMs)
    val liveClock = TapTimerEngine.formatClockHms(liveSeconds)
    val phaseAccent = when (state.phase) {
        TapTimerPhase.RUNNING -> P.accent
        TapTimerPhase.GAP -> P.warn
        TapTimerPhase.IDLE -> P.muted
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeaderTitle) {
            Eyebrow("Tap-Tap Timer & Timeline")
        }

        // 1. Live Timer / Gap Toggle Hero
        FocusCard(
            cornerRadius = 20.dp,
            contentPadding = 14.dp,
            containerColor = when (state.phase) {
                TapTimerPhase.RUNNING -> P.accentSoft
                TapTimerPhase.GAP -> P.warnSoft
                TapTimerPhase.IDLE -> P.surfaceElevated
            },
            borderColor = when (state.phase) {
                TapTimerPhase.RUNNING -> P.accent.copy(alpha = 0.28f)
                TapTimerPhase.GAP -> P.warn.copy(alpha = 0.30f)
                TapTimerPhase.IDLE -> P.ink.copy(alpha = 0.08f)
            },
            onClick = onToggle
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(phaseAccent)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (state.phase) {
                            TapTimerPhase.RUNNING -> "SESSION RUNNING"
                            TapTimerPhase.GAP -> "GAP RUNNING"
                            TapTimerPhase.IDLE -> "TAP TIMER READY"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = phaseAccent
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (state.phase) {
                            TapTimerPhase.RUNNING -> liveClock
                            TapTimerPhase.GAP -> "Gap · $liveClock"
                            TapTimerPhase.IDLE -> "00:00"
                        },
                        style = MaterialTheme.typography.headlineSmall.tabular().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = P.ink
                    )
                    Text(
                        text = when (state.phase) {
                            TapTimerPhase.RUNNING -> "Tap to stop & start gap counter"
                            TapTimerPhase.GAP -> "Tap to close gap & start next"
                            TapTimerPhase.IDLE -> "Tap once to start immediately"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = P.muted
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = when (state.phase) {
                        TapTimerPhase.RUNNING -> P.danger
                        TapTimerPhase.GAP -> P.accent
                        TapTimerPhase.IDLE -> P.accent
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (state.phase == TapTimerPhase.RUNNING) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when (state.phase) {
                                TapTimerPhase.RUNNING -> "Stop"
                                TapTimerPhase.GAP -> "Start"
                                TapTimerPhase.IDLE -> "Start"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 2. Day Selector Chips
        if (daySummaries.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                daySummaries.take(14).forEach { summary ->
                    val label = when (summary.date) {
                        today -> "Today"
                        today.minusDays(1) -> "Yesterday"
                        else -> summary.date.format(timelineDayFormatter)
                    }
                    FocusChip(
                        text = label,
                        selected = activeSummary?.date == summary.date,
                        onClick = { selectedDate = summary.date }
                    )
                }
            }
        }

        // 3. Daily Totals Strip
        if (activeSummary != null) {
            FocusCard(cornerRadius = 18.dp, contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TimelineStatCell(
                        label = "Focus (${activeSummary.sessionCount})",
                        value = TapTimerEngine.formatDuration(activeSummary.totalSessionSec),
                        color = P.accentDeep,
                        modifier = Modifier.weight(1f)
                    )
                    TimelineStatCell(
                        label = "Gap (${activeSummary.gapCount})",
                        value = TapTimerEngine.formatDuration(activeSummary.totalGapSec),
                        color = P.warn,
                        modifier = Modifier.weight(1f)
                    )
                    TimelineStatCell(
                        label = "Best Focus",
                        value = TapTimerEngine.formatDuration(activeSummary.longestSessionSec),
                        color = P.ink,
                        modifier = Modifier.weight(1f)
                    )
                    TimelineStatCell(
                        label = "Max Gap",
                        value = TapTimerEngine.formatDuration(activeSummary.longestGapSec),
                        color = P.inkSoft,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Full Chronological Vertical Timeline
        if (activeSummary == null || activeSummary.segments.isEmpty()) {
            FocusCard(cornerRadius = 18.dp, contentPadding = 16.dp) {
                Text(
                    text = "No timeline recorded yet",
                    style = MaterialTheme.typography.titleSmall,
                    color = P.ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap the timer once to start, tap again to close it & start counting the gap. Every session and gap saves here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
        } else {
            // Compute per-type sequential index (oldest = #1) while displaying newest first.
            val totalSessions = activeSummary.segments.count { it.type == TapTimerSegmentType.SESSION }
            val totalGaps = activeSummary.segments.count { it.type == TapTimerSegmentType.GAP }
            var sessionRank = totalSessions
            var gapRank = totalGaps

            FocusCard(cornerRadius = 20.dp, contentPadding = 14.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    activeSummary.segments.forEachIndexed { idx, seg ->
                        val isSession = seg.type == TapTimerSegmentType.SESSION
                        val title = if (isSession) {
                            "Session #${sessionRank--}"
                        } else {
                            "Gap #${gapRank--}"
                        }
                        val dotColor = if (isSession) P.accent else P.warn
                        val isLast = idx == activeSummary.segments.lastIndex

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Timeline node + vertical connector
                            Column(
                                modifier = Modifier.width(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Spacer(Modifier.height(5.dp))
                                if (isSession) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, dotColor, CircleShape)
                                    )
                                }
                                if (!isLast) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .height(34.dp)
                                            .background(P.ink.copy(alpha = 0.12f))
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSession) P.ink else P.warn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = TapTimerEngine.formatDuration(seg.durationSeconds),
                                        style = MaterialTheme.typography.labelMedium.tabular().copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isSession) P.accentDeep else P.warn
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete entry",
                                        tint = P.mutedLight,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteSegment(seg.id) }
                                            .padding(3.dp)
                                    )
                                }
                                Text(
                                    text = TapTimerEngine.formatTimeRange(seg.startEpochMs, seg.endEpochMs),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = P.muted
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Controls Footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.phase != TapTimerPhase.IDLE) {
                CompactButton(
                    text = "End Day (stop gap)",
                    accent = true,
                    onClick = onEndDay
                )
            }
            if (state.segments.isNotEmpty()) {
                CompactButton(
                    text = "Clear history",
                    onClick = { showClearConfirm = true }
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear full timeline?", style = MaterialTheme.typography.headlineSmall, color = P.ink) },
            text = {
                Text(
                    "All saved Tap-Tap Timer sessions and gaps will be removed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearHistory()
                }) {
                    Text("Clear", color = P.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }
}

@Composable
fun TapTimerTimelineDialog(
    state: TapTimerState,
    onToggle: () -> Unit,
    onEndDay: () -> Unit,
    onDeleteSegment: (String) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var localTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.phase) {
        while (state.phase != TapTimerPhase.IDLE) {
            localTick = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = P.canvas,
            border = BorderStroke(0.75.dp, P.ink.copy(alpha = 0.08f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Timer Timeline",
                        style = MaterialTheme.typography.headlineSmall,
                        color = P.ink,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = P.muted, fontWeight = FontWeight.SemiBold)
                    }
                }
                Hairline()
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    TapTimerTimelineContent(
                        state = state,
                        nowTickMs = localTick,
                        onToggle = onToggle,
                        onEndDay = onEndDay,
                        onDeleteSegment = onDeleteSegment,
                        onClearHistory = onClearHistory,
                        showHeaderTitle = false
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineStatCell(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = P.muted,
            maxLines = 1
        )
    }
}
