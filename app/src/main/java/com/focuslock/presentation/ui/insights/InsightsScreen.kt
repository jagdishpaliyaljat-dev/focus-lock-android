package com.focuslock.presentation.ui.insights

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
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
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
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
                .padding(top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(10.dp))
            ScreenHeader(
                eyebrow = "Insights",
                title = "See what tries\nto pull you away.",
                subtitle = "Real numbers, quiet patterns, clearer focus decisions."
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

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "At a glance", index = "01")
            KpiGrid(uiState)

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "Block trend", index = "02")
            TrendCard(uiState = uiState)

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "What pulls you most", index = "03")
            TopTargetsCard(
                title = "Top apps",
                icon = Icons.Rounded.AppBlocking,
                items = uiState.topApps,
                emptyText = "No blocked apps in this period yet. When a rule blocks an app, it will appear here."
            )
            if (uiState.topDomains.isNotEmpty()) {
                TopTargetsCard(
                    title = "Top websites",
                    icon = Icons.Rounded.Public,
                    items = uiState.topDomains,
                    emptyText = "No blocked websites in this period yet."
                )
            }

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "Breakdown", index = "04")
            TypeBreakdownCard(
                types = uiState.typeBreakdown,
                total = totalRange.coerceAtLeast(uiState.blockedThisWeek)
            )

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "Behavior signals", index = "05")
            BehaviorGrid(uiState)

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "Recent activity", index = "06")
            RecentActivityCard(uiState.recentBlocks)

            Spacer(Modifier.height(6.dp))
            SectionHeading(title = "Focus timer", index = "07")
            PomodoroCard(uiState, viewModel)
        }
    }
}

@Composable
private fun RangeSelector(selected: Int, onSelect: (Int) -> Unit) {
    val options = listOf(7 to "7 days", 14 to "14 days", 30 to "30 days")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = P.surface,
        border = BorderStroke(1.dp, P.line),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (days, label) ->
                val active = selected == days
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) P.hero else Color.Transparent)
                        .clickable { onSelect(days) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = if (active) P.onHero else P.muted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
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
    InkCard(cornerRadius = 28.dp, contentPadding = 22.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Eyebrow("Last ${uiState.selectedRangeDays} days", color = P.heroMuted)
            DeltaPill(deltaPct = deltaPct, deltaDown = deltaDown)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$totalRange",
                style = MaterialTheme.typography.displayLarge
                    .tabular()
                    .copy(fontSize = 62.sp, lineHeight = 58.sp),
                color = P.onHero
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "blocked",
                style = MaterialTheme.typography.titleSmall,
                color = P.heroMuted,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroMiniStat("Streak", "${uiState.streakDays}d", Modifier.weight(1f))
            HeroMiniStat("Best", "${uiState.bestStreakDays}d", Modifier.weight(1f))
            HeroMiniStat("Saved", "${uiState.timeSavedMinutes}m", Modifier.weight(1f))
        }
    }
}

@Composable
private fun DeltaPill(deltaPct: Int?, deltaDown: Boolean) {
    val bg = if (deltaDown) P.accent.copy(alpha = 0.16f) else Color(0xFFFF8A80).copy(alpha = 0.16f)
    val fg = if (deltaDown) P.accent else Color(0xFFFFB4AB)
    val icon = if (deltaDown) Icons.Rounded.TrendingDown else Icons.Rounded.TrendingUp
    val text = when {
        deltaPct == null -> "NEW"
        deltaPct == 0 -> "STEADY"
        deltaPct > 0 -> "+$deltaPct%"
        else -> "$deltaPct%"
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (deltaPct != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular().copy(letterSpacing = 0.6.sp),
            color = fg
        )
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(P.heroSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
            color = P.heroMuted
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = P.onHero
        )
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
            KpiCard("Saved (est.)", "${uiState.timeSavedMinutes}", "min this range", Icons.Rounded.AccessTime, Modifier.weight(1f), accent = true)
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
    FocusCard(modifier = modifier, cornerRadius = 22.dp, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (accent) P.accentSoft else P.canvasAlt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (accent) P.accentDeep else P.ink,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = P.muted,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.tabular(),
            color = P.ink
        )
        Text(
            text = suffix,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted
        )
    }
}

@Composable
private fun TrendCard(uiState: InsightsUiState) {
    val counts = uiState.dailyCounts
    val maxCount = max(counts.maxOfOrNull { it.second } ?: 0, 1)
    val peakIndex = counts.indices.maxByOrNull { counts[it].second } ?: -1

    FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Daily blocks", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Avg ${uiState.avgPerDay}/day · peak ${uiState.bestDayCount} (${uiState.bestDayLabel})",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.muted
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = P.canvasAlt) {
                Text(
                    text = "${uiState.activeDays} active",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = P.inkSoft,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        if (counts.isEmpty() || counts.all { it.second == 0 }) {
            InsightsEmptyBox("No blocks in this period. Once Focus Lock blocks a distraction, your trend will appear here.")
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp),
                horizontalArrangement = Arrangement.spacedBy(if (counts.size > 14) 3.dp else 7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                counts.forEachIndexed { index, (day, count) ->
                    val barHeight = if (count == 0) 6.dp else (22 + (count.toFloat() / maxCount * 106)).dp
                    val isPeak = index == peakIndex && count > 0
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (count > 0) {
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 9.sp),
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
                            text = day,
                            style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 9.sp),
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
    FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = P.ink)
        }
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            InsightsEmptyBox(emptyText)
        } else {
            val max = max(items.maxOfOrNull { it.count } ?: 1, 1)
            items.forEachIndexed { index, item ->
                TargetRow(
                    rank = index + 1,
                    label = item.label,
                    count = item.count,
                    max = max,
                    packageName = item.packageName
                )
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
                text = "$rank",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = P.mutedLight,
                modifier = Modifier.width(20.dp)
            )
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(10.dp))
            } else if (packageName != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(P.canvasAlt),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label.take(1).uppercase(), style = MaterialTheme.typography.labelSmall, color = P.inkSoft)
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = P.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall.tabular(),
                color = P.ink,
                fontWeight = FontWeight.SemiBold
            )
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
    FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
        Text("Block types", style = MaterialTheme.typography.titleMedium, color = P.ink)
        Spacer(Modifier.height(3.dp))
        Text("Where your rules are working hardest.", style = MaterialTheme.typography.bodySmall, color = P.muted)
        Spacer(Modifier.height(14.dp))
        if (types.isEmpty()) {
            InsightsEmptyBox("No block type data yet.")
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
            types.take(4).forEachIndexed { index, item ->
                val pct = item.count * 100 / sum
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(typeColor(item.type, index))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = P.inkSoft,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${item.count}",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = P.ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = P.muted,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
            if (total == 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Counts will appear as blocks happen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = P.mutedLight
                )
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
    FocusCard(modifier = modifier, cornerRadius = 22.dp, contentPadding = 16.dp) {
        Eyebrow(label, color = P.muted)
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = P.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = P.muted
        )
    }
}

@Composable
private fun RecentActivityCard(items: List<RecentBlockUi>) {
    FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
        Text("Latest blocks", style = MaterialTheme.typography.titleMedium, color = P.ink)
        Spacer(Modifier.height(3.dp))
        Text("Recent attempts your shield stopped.", style = MaterialTheme.typography.bodySmall, color = P.muted)
        Spacer(Modifier.height(14.dp))
        if (items.isEmpty()) {
            InsightsEmptyBox("No recent activity yet. When a rule blocks something, it will show up here.")
        } else {
            items.forEachIndexed { index, item ->
                RecentRow(item)
                if (index != items.lastIndex) {
                    Spacer(Modifier.height(10.dp))
                    Hairline()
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
                .padding(top = 6.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(P.accent)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = P.ink,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = P.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(item.typeLabel, style = MaterialTheme.typography.labelSmall, color = P.inkSoft)
            Spacer(Modifier.height(2.dp))
            Text(time, style = MaterialTheme.typography.labelSmall.tabular(), color = P.mutedLight)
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
    InkCard(cornerRadius = 28.dp, contentPadding = 22.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow("Pomodoro", color = P.heroMuted)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (uiState.pomodoroMode == "Focus") "Deep focus block" else "Short reset",
                    style = MaterialTheme.typography.titleLarge,
                    color = P.onHero
                )
            }
            Surface(shape = CircleShape, color = P.heroSurface, border = BorderStroke(1.dp, P.heroLine)) {
                Text(
                    text = uiState.pomodoroMode.uppercase(),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = P.accent
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = formatTime(uiState.pomodoroSecondsLeft),
            style = MaterialTheme.typography.displayLarge
                .tabular()
                .copy(fontSize = 62.sp, lineHeight = 58.sp),
            color = P.onHero
        )
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusButton(
                text = if (uiState.pomodoroRunning) "Pause" else "Start",
                onClick = { if (uiState.pomodoroRunning) viewModel.pausePomodoro() else viewModel.startPomodoro() },
                modifier = Modifier.weight(1f),
                variant = FocusButtonVariant.Accent,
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
private fun InsightsEmptyBox(text: String) {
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
