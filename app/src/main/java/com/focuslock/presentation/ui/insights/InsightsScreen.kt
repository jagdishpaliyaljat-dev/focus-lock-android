package com.focuslock.presentation.ui.insights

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusSpacing
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SegmentedBar
import com.focuslock.presentation.ui.launcher.TapTimerTimelineContent
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.InsightsUiState
import com.focuslock.presentation.viewmodel.InsightsViewModel
import com.focuslock.presentation.viewmodel.RecentBlockUi
import com.focuslock.presentation.viewmodel.TargetStat
import com.focuslock.service.study.TapTimerPhase
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.max

private enum class DetailTab { APPS, WEBSITES, RECENT }

@Composable
fun InsightsScreen(
    onBack: () -> Unit = {},
    viewModel: InsightsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var detailTab by remember { mutableStateOf(DetailTab.APPS) }

    val totalRange = remember(uiState.dailyCounts) { uiState.dailyCounts.sumOf { it.second } }
    val prevWeek = uiState.blockedPrevWeek
    val deltaPct = if (prevWeek > 0) ((uiState.blockedThisWeek - prevWeek) * 100 / prevWeek) else null
    val deltaDown = (deltaPct ?: 0) <= 0
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(uiState.tapTimerState.phase, uiState.tapTimerState.activeStartedAtEpochMs) {
        while (uiState.tapTimerState.phase != TapTimerPhase.IDLE) {
            nowTickMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowTickMs = System.currentTimeMillis()
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FocusSpacing.ScreenHorizontal)
                .padding(top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            BrandMark()
            val shareContext = androidx.compose.ui.platform.LocalContext.current
            ScreenHeader(
                eyebrow = "Analytics",
                title = "Insights",
                subtitle = "Clear patterns, less guesswork.",
                trailing = {
                    com.focuslock.presentation.ui.components.CompactButton(
                        text = "Share report",
                        accent = true,
                        onClick = {
                            val report = viewModel.buildWeeklyReport()
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Focus Lock Weekly Study Report")
                                putExtra(android.content.Intent.EXTRA_TEXT, report)
                            }
                            runCatching {
                                shareContext.startActivity(
                                    android.content.Intent.createChooser(sendIntent, "Share Weekly Report")
                                )
                            }
                        }
                    )
                }
            )

            SegmentedBar(
                options = listOf(7 to "7 days", 14 to "14 days", 30 to "30 days"),
                selected = uiState.selectedRangeDays,
                onSelect = viewModel::selectRange
            )

            // 1. Calm summary hero + 3-metric strip inside one refined card
            SummaryCard(
                uiState = uiState,
                totalRange = totalRange,
                deltaPct = deltaPct,
                deltaDown = deltaDown
            )

            // 1b. Study sessions by subject (last 7 days)
            if (uiState.studyBySubject.isNotEmpty()) {
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Eyebrow("Study by subject (7d)")
                        Text(
                            text = "${uiState.studyMinutesWeek / 60}h ${uiState.studyMinutesWeek % 60}m",
                            style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
                            color = P.accentDeep
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    val maxMins = uiState.studyBySubject.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                    uiState.studyBySubject.take(6).forEachIndexed { idx, (subject, mins) ->
                        if (idx > 0) Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = subject,
                                style = MaterialTheme.typography.bodySmall,
                                color = P.inkSoft,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${mins / 60}h ${mins % 60}m",
                                style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                                color = P.ink
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        ProgressTrack(
                            progress = mins.toFloat() / maxMins.toFloat(),
                            fillColor = P.accent,
                            height = 5.dp
                        )
                    }
                }
            }

            // 1c. Tap-Tap Timer & full chronological Session + Gap timeline
            TapTimerTimelineContent(
                state = uiState.tapTimerState,
                nowTickMs = nowTickMs,
                onToggle = viewModel::toggleTapTimer,
                onEndDay = viewModel::endTapTimerDay,
                onDeleteSegment = viewModel::deleteTapTimerSegment,
                onClearHistory = viewModel::clearTapTimerHistory,
                showHeaderTitle = true
            )

            // 2. Minimal bar trend chart
            TrendCard(uiState = uiState)

            // 3. Breakdown progress bars (only shown when data exists)
            if (uiState.typeBreakdown.isNotEmpty()) {
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Eyebrow("By type")
                    Spacer(Modifier.height(12.dp))
                    val denom = totalRange.coerceAtLeast(uiState.typeBreakdown.sumOf { it.count }).coerceAtLeast(1)
                    uiState.typeBreakdown.take(5).forEachIndexed { idx, stat ->
                        if (idx > 0) Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stat.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = P.inkSoft,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${stat.count}",
                                style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                                color = P.ink
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        ProgressTrack(
                            progress = stat.count.toFloat() / denom.toFloat(),
                            fillColor = P.accent,
                            height = 5.dp
                        )
                    }
                }
            }

            // 4. Unified tabbed list: Top Apps / Websites / Recent Activity
            FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                SegmentedBar(
                    options = listOf(
                        DetailTab.APPS to "Apps",
                        DetailTab.WEBSITES to "Web",
                        DetailTab.RECENT to "Recent"
                    ),
                    selected = detailTab,
                    onSelect = { detailTab = it }
                )
                Spacer(Modifier.height(14.dp))
                when (detailTab) {
                    DetailTab.APPS -> TargetList(
                        items = uiState.topApps,
                        emptyText = "No blocked apps in this period yet."
                    )
                    DetailTab.WEBSITES -> TargetList(
                        items = uiState.topDomains,
                        emptyText = "No blocked websites in this period yet."
                    )
                    DetailTab.RECENT -> RecentList(
                        items = uiState.recentBlocks,
                        emptyText = "No recent focus events yet."
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    uiState: InsightsUiState,
    totalRange: Int,
    deltaPct: Int?,
    deltaDown: Boolean
) {
    FocusCard(cornerRadius = 22.dp, contentPadding = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Eyebrow("Blocked in ${uiState.selectedRangeDays}d")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$totalRange",
                    style = MaterialTheme.typography.displayLarge.tabular().copy(
                        fontSize = 58.sp,
                        lineHeight = 60.sp
                    ),
                    color = P.ink
                )
                Text(
                    text = if (uiState.timeSavedMinutes > 0) {
                        "~${uiState.timeSavedMinutes} min reclaimed"
                    } else {
                        "Today: ${uiState.blockedToday} blocks"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.muted
                )
            }
            if (deltaPct != null) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (deltaDown) P.accentSoft else P.warnSoft,
                    border = androidx.compose.foundation.BorderStroke(
                        0.75.dp,
                        if (deltaDown) P.accent.copy(alpha = 0.14f) else P.warn.copy(alpha = 0.16f)
                    ),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (deltaDown) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = if (deltaDown) P.accentDeep else P.warn,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${kotlin.math.abs(deltaPct)}% wk",
                            style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
                            color = if (deltaDown) P.accentDeep else P.warn
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Hairline()
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MiniMetric("Streak", "${uiState.streakDays}d", Modifier.weight(1f))
            MiniMetric("Avg / day", "${uiState.avgPerDay}", Modifier.weight(1f))
            MiniMetric("Peak hour", uiState.peakHourLabel, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = P.muted)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = P.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrendCard(uiState: InsightsUiState) {
    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow("Daily trend", modifier = Modifier.weight(1f))
            Text(
                text = "Best: ${uiState.bestDayLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = P.muted
            )
        }
        Spacer(Modifier.height(14.dp))
        val series = uiState.dailyCounts
        val maxVal = max(1, series.maxOfOrNull { it.second } ?: 1)
        if (series.isEmpty()) {
            Text(
                text = "No daily data yet.",
                style = MaterialTheme.typography.bodySmall,
                color = P.muted
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(114.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (series.size > 14) 3.dp else 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    series.forEach { (_, count) ->
                        val fraction = (count.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (series.size > 14) 0.9f else 0.56f)
                                    .fillMaxHeight(fraction.coerceAtLeast(if (count > 0) 0.08f else 0.025f))
                                    .clip(RoundedCornerShape(topStart = 99.dp, topEnd = 99.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(if (count > 0) P.accent else P.line)
                            )
                        }
                    }
                }
                Hairline()
                if (series.size <= 10) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        series.forEach { (label, _) ->
                            Text(
                                text = label.take(2),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.2.sp),
                                color = P.mutedLight,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetList(items: List<TargetStat>, emptyText: String) {
    if (items.isEmpty()) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        return
    }
    val maxCount = max(1, items.maxOf { it.count })
    items.take(6).forEachIndexed { idx, item ->
        if (idx > 0) Hairline(modifier = Modifier.padding(vertical = 10.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = P.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${item.count}",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = P.accentDeep
                )
            }
            Spacer(Modifier.height(5.dp))
            ProgressTrack(
                progress = item.count.toFloat() / maxCount.toFloat(),
                fillColor = P.accent,
                height = 4.dp
            )
        }
    }
}

@Composable
private fun RecentList(items: List<RecentBlockUi>, emptyText: String) {
    if (items.isEmpty()) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        return
    }
    val fmt = remember { SimpleDateFormat("d MMM · HH:mm", Locale.ENGLISH) }
    items.take(10).forEachIndexed { idx, item ->
        if (idx > 0) Hairline(modifier = Modifier.padding(vertical = 10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = P.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.typeLabel} · ${fmt.format(Date(item.timestamp))}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
