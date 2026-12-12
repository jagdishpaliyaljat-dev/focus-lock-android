package com.focuslock.presentation.ui.insights

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AppBlocking
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import com.focuslock.domain.model.BlockType
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.viewmodel.InsightsUiState
import com.focuslock.presentation.viewmodel.InsightsViewModel
import com.focuslock.presentation.viewmodel.RecentBlockUi
import com.focuslock.presentation.viewmodel.TargetStat
import com.focuslock.presentation.viewmodel.TypeStat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun InsightsScreen(
    onBack: () -> Unit = {},
    viewModel: InsightsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val totalRange = uiState.dailyCounts.sumOf { it.second }
    val prevWeek = uiState.blockedPrevWeek
    val deltaPct = if (prevWeek > 0) ((uiState.blockedThisWeek - prevWeek) * 100 / prevWeek) else null
    val deltaDown = (deltaPct ?: 0) <= 0

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Eyebrow("Insights")
            Text(
                text = "See what tries\nto pull you away.",
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            Text(
                text = "Real numbers, clear patterns, better focus decisions.",
                style = MaterialTheme.typography.bodyMedium,
                color = P.muted
            )

            RangeSelector(
                selected = uiState.selectedRangeDays,
                onSelect = viewModel::selectRange
            )

            HeroSummaryCard(
                uiState = uiState,
                totalRange = totalRange,
                deltaPct = deltaPct,
                deltaDown = deltaDown
            )

            SectionHeading(title = "At a glance", index = "01")
            KpiGrid(uiState)

            SectionHeading(title = "Block trend", index = "02")
            TrendCard(uiState = uiState)

            SectionHeading(title = "What pulls you most", index = "03")
            TopTargetsCard(
                title = "Top apps",
                icon = Icons.Rounded.AppBlocking,
                items = uiState.topApps,
                emptyText = "No blocked apps in this period yet. When a rule blocks an app, it will show up here."
            )
            if (uiState.topDomains.isNotEmpty()) {
                TopTargetsCard(
                    title = "Top websites",
                    icon = Icons.Rounded.Public,
                    items = uiState.topDomains,
                    emptyText = "No blocked websites in this period yet."
                )
            }

            SectionHeading(title = "Breakdown", index = "04")
            TypeBreakdownCard(uiState.typeBreakdown, total = totalRange.coerceAtLeast(uiState.blockedThisWeek))

            SectionHeading(title = "Behavior signals", index = "05")
            BehaviorGrid(uiState)

            SectionHeading(title = "Recent activity", index = "06")
            RecentActivityCard(uiState.recentBlocks)

            SectionHeading(title = "Focus timer", index = "07")
            PomodoroCard(uiState, viewModel)
        }
    }
}

@Composable
private fun RangeSelector(selected: Int, onSelect: (Int) -> Unit) {
    val options = listOf(7 to "7 days", 14 to "14 days", 30 to "30 days")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (days, label) ->
            val active = selected == days
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) P.hero else P.surface)
                    .clickable { onSelect(days) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) P.onHero else P.muted,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun HeroSummaryCard(
    uiState: InsightsUiState,
    totalRange: Int,
    deltaPct: Int?,
    deltaDown: Boolean
) {
    InkCard {
        Eyebrow("Last ${uiState.selectedRangeDays} days", color = P.heroMuted)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "$totalRange",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 54.sp),
            color = P.onHero
        )
        Text(
            text = "distractions blocked",
            style = MaterialTheme.typography.bodyLarge,
            color = P.heroMuted
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DeltaPill(deltaPct = deltaPct, deltaDown = deltaDown)
            Text(
                text = "vs previous week",
                style = MaterialTheme.typography.labelSmall,
                color = P.heroMuted
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroMiniStat("Streak", "${uiState.streakDays}d", Modifier.weight(1f))
            HeroMiniStat("Best streak", "${uiState.bestStreakDays}d", Modifier.weight(1f))
            HeroMiniStat("Saved (est.)", "${uiState.timeSavedMinutes}m", Modifier.weight(1f))
        }
    }
}

@Composable
private fun DeltaPill(deltaPct: Int?, deltaDown: Boolean) {
    val bg = if (deltaDown) P.accent.copy(alpha = 0.18f) else Color(0xFFFF8A80).copy(alpha = 0.18f)
    val fg = if (deltaDown) P.accent else Color(0xFFFFB4AB)
    val icon = if (deltaDown) Icons.Rounded.TrendingDown else Icons.Rounded.TrendingUp
    val text = when {
        deltaPct == null -> "No prior data"
        deltaPct == 0 -> "No change"
        deltaPct > 0 -> "+$deltaPct%"
        else -> "$deltaPct%"
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (deltaPct != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        }
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(12.dp)
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), color = P.heroMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = P.onHero)
    }
}

@Composable
private fun KpiGrid(uiState: InsightsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("Today", "${uiState.blockedToday}", "blocks", Icons.Rounded.Bolt, Modifier.weight(1f))
            KpiCard("This week", "${uiState.blockedThisWeek}", "blocks", Icons.Rounded.CalendarMonth, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("This month", "${uiState.blockedThisMonth}", "blocks", Icons.Rounded.CalendarMonth, Modifier.weight(1f))
            KpiCard("Saved (est.)", "${uiState.timeSavedMinutes}", "minutes this range", Icons.Rounded.AccessTime, Modifier.weight(1f), accent = true)
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    suffix: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    FocusCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (accent) P.accentSoft else P.hero.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (accent) P.accentDeep else P.ink, modifier = Modifier.size(16.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = P.muted)
        }
        Spacer(Modifier.height(12.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = P.ink)
        Text(suffix, style = MaterialTheme.typography.bodySmall, color = P.muted)
    }
}

@Composable
private fun TrendCard(uiState: InsightsUiState) {
    val counts = uiState.dailyCounts
    val maxCount = max(counts.maxOfOrNull { it.second } ?: 0, 1)
    val peakIndex = counts.indices.maxByOrNull { counts[it].second } ?: -1

    FocusCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column {
                Text("Daily blocks", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Avg ${uiState.avgPerDay}/day · peak ${uiState.bestDayCount} on ${uiState.bestDayLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(P.canvasAlt)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("${uiState.activeDays} active days", style = MaterialTheme.typography.labelSmall, color = P.inkSoft)
            }
        }
        Spacer(Modifier.height(18.dp))

        if (counts.isEmpty() || counts.all { it.second == 0 }) {
            EmptyState("No blocks in this period. Once Focus Lock blocks a distraction, your trend will appear here.")
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                horizontalArrangement = Arrangement.spacedBy(if (counts.size > 14) 4.dp else 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                counts.forEachIndexed { index, (day, count) ->
                    val barHeight = if (count == 0) 6.dp else (24 + (count.toFloat() / maxCount * 110)).dp
                    val isPeak = index == peakIndex && count > 0
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (count > 0) {
                            Text(
                                "$count",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (isPeak) P.ink else P.mutedLight,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                        } else {
                            Spacer(Modifier.height(16.dp))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(barHeight)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(
                                    when {
                                        isPeak -> P.hero
                                        count > 0 -> P.accent
                                        else -> P.line
                                    }
                                )
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            day,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = P.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopTargetsCard(
    title: String,
    icon: ImageVector,
    items: List<TargetStat>,
    emptyText: String
) {
    FocusCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = P.ink)
        }
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            EmptyState(emptyText)
        } else {
            val max = max(items.maxOfOrNull { it.count } ?: 1, 1)
            items.forEachIndexed { index, item ->
                TargetRow(rank = index + 1, label = item.label, count = item.count, max = max, packageName = item.packageName)
                if (index != items.lastIndex) Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TargetRow(rank: Int, label: String, count: Int, max: Int, packageName: String? = null) {
    val context = LocalContext.current
    val iconBitmap = remember(packageName) {
        if (packageName.isNullOrBlank()) return@remember null
        runCatching {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$rank",
                style = MaterialTheme.typography.labelSmall,
                color = P.mutedLight,
                modifier = Modifier.width(20.dp)
            )
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                )
                Spacer(Modifier.width(10.dp))
            } else if (packageName != null) {
                Box(
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(P.canvasAlt),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label.take(1).uppercase(), style = MaterialTheme.typography.labelSmall, color = P.inkSoft)
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = P.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Text("$count", style = MaterialTheme.typography.titleSmall, color = P.ink)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(P.canvasAlt)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((count.toFloat() / max).coerceIn(0.06f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (rank == 1) P.hero else P.accent)
            )
        }
    }
}

@Composable
private fun TypeBreakdownCard(types: List<TypeStat>, total: Int) {
    FocusCard {
        Text("Block types", style = MaterialTheme.typography.titleMedium, color = P.ink)
        Spacer(Modifier.height(4.dp))
        Text("Where your rules are working hardest.", style = MaterialTheme.typography.bodySmall, color = P.muted)
        Spacer(Modifier.height(14.dp))
        if (types.isEmpty()) {
            EmptyState("No block type data yet.")
        } else {
            val sum = max(types.sumOf { it.count }, 1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(P.canvasAlt)
            ) {
                types.forEachIndexed { index, item ->
                    val fraction = item.count.toFloat() / sum
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(fraction)
                                .fillMaxHeight()
                                .background(typeColor(item.type, index))
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            types.take(4).forEach { item ->
                val pct = (item.count * 100 / sum)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(typeColor(item.type, types.indexOf(item))))
                    Spacer(Modifier.width(10.dp))
                    Text(item.label, style = MaterialTheme.typography.bodySmall, color = P.inkSoft, modifier = Modifier.weight(1f))
                    Text("${item.count}", style = MaterialTheme.typography.labelLarge, color = P.ink)
                    Spacer(Modifier.width(8.dp))
                    Text("$pct%", style = MaterialTheme.typography.labelSmall, color = P.muted)
                }
            }
            if (total == 0) {
                Spacer(Modifier.height(4.dp))
                Text("Counts will appear as blocks happen.", style = MaterialTheme.typography.labelSmall, color = P.mutedLight)
            }
        }
    }
}

@Composable
private fun typeColor(type: BlockType, index: Int): Color {
    return when (type) {
        BlockType.APP_LAUNCH -> P.hero
        BlockType.WEBSITE_ACCESS -> P.accent
        BlockType.ADULT_CONTENT -> Color(0xFFB86A5B)
        BlockType.SETTINGS_ACCESS -> Color(0xFF6B7C93)
        BlockType.PERMISSION_DISABLED -> Color(0xFF9A8B6A)
        BlockType.TIME_CHANGE_DETECTED -> Color(0xFF7A8C7A)
        BlockType.SAFE_MODE_DETECTED -> Color(0xFF8B7A7A)
        else -> if (index % 2 == 0) P.hero else P.accent
    }
}

@Composable
private fun BehaviorGrid(uiState: InsightsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SignalCard("Peak hour", uiState.peakHourLabel, "Most blocks happen", Modifier.weight(1f))
            SignalCard("Most blocked", uiState.mostBlockedLabel, "Top distraction", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SignalCard("Best day", uiState.bestDayLabel, "${uiState.bestDayCount} blocks", Modifier.weight(1f))
            SignalCard("Active days", "${uiState.activeDays}/${uiState.selectedRangeDays}", "Days with blocks", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SignalCard(label: String, value: String, note: String, modifier: Modifier = Modifier) {
    FocusCard(modifier = modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = P.muted)
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = P.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(note, style = MaterialTheme.typography.bodySmall, color = P.muted)
    }
}

@Composable
private fun RecentActivityCard(items: List<RecentBlockUi>) {
    FocusCard {
        Text("Latest blocks", style = MaterialTheme.typography.titleMedium, color = P.ink)
        Spacer(Modifier.height(4.dp))
        Text("Recent attempts your shield stopped.", style = MaterialTheme.typography.bodySmall, color = P.muted)
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            EmptyState("No recent activity yet. When a rule blocks something, it will show up here.")
        } else {
            items.forEachIndexed { index, item ->
                RecentRow(item)
                if (index != items.lastIndex) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(P.lineSoft))
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun RecentRow(item: RecentBlockUi) {
    val time = rememberTime(item.timestamp)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(P.accent)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = P.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(item.typeLabel, style = MaterialTheme.typography.labelSmall, color = P.inkSoft)
            Spacer(Modifier.height(2.dp))
            Text(time, style = MaterialTheme.typography.labelSmall, color = P.mutedLight)
        }
    }
}

@Composable
private fun rememberTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = (now - timestamp).coerceAtLeast(0L)
    val mins = diff / 60000
    return when {
        mins < 1 -> "now"
        mins < 60 -> "${mins}m ago"
        mins < 24 * 60 -> "${mins / 60}h ago"
        else -> SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(timestamp))
    }
}

@Composable
private fun PomodoroCard(uiState: InsightsUiState, viewModel: InsightsViewModel) {
    FocusCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow("Pomodoro")
                Spacer(Modifier.height(6.dp))
                Text("Focus timer", style = MaterialTheme.typography.titleLarge, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (uiState.pomodoroMode == "Focus") "A quiet 25-minute block." else "Take a short reset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
            Surface(shape = CircleShape, color = P.canvasAlt) {
                Text(
                    text = uiState.pomodoroMode.uppercase(),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = P.inkSoft
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = formatTime(uiState.pomodoroSecondsLeft),
            style = MaterialTheme.typography.displaySmall,
            color = P.ink
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusButton(
                text = if (uiState.pomodoroRunning) "Pause" else "Start",
                onClick = { if (uiState.pomodoroRunning) viewModel.pausePomodoro() else viewModel.startPomodoro() },
                modifier = Modifier.weight(1f),
                showArrow = false,
                leadingIcon = if (uiState.pomodoroRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
            )
            FocusButton(
                text = "Reset",
                onClick = { viewModel.resetPomodoro() },
                modifier = Modifier.weight(1f),
                variant = FocusButtonVariant.Secondary,
                showArrow = false,
                leadingIcon = Icons.Rounded.RestartAlt
            )
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(P.canvasAlt)
            .padding(14.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = P.muted)
    }
}

private fun formatTime(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
