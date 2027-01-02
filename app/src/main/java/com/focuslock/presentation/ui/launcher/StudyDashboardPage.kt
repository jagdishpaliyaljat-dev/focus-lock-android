package com.focuslock.presentation.ui.launcher

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.StudentLauncherUiState
import com.focuslock.service.study.MockTestEngine
import com.focuslock.service.study.OfflineDownloadPolicy
import com.focuslock.service.study.PomodoroPhase

/**
 * Swipe-Right "Study Dashboard" page (page 0 of StudentLauncherScreen HorizontalPager).
 * Consolidates daily study progress, subject breakdown, Zero-Internet / Offline Download
 * Allowance controls, and one-tap Mock Test / Exam Hall Mode launcher.
 */
@Composable
fun StudyDashboardPage(
    state: StudentLauncherUiState,
    isIosStyle: Boolean,
    palette: IosLauncherPalette,
    dateText: String,
    examDaysLeft: Long?,
    nowTickMs: Long,
    pomodoroCountdownText: String?,
    onGoHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudyDialog: () -> Unit,
    onOpenGoalDialog: () -> Unit,
    onOpenExamDialog: () -> Unit,
    onToggleZeroInternet: (Boolean) -> Unit,
    onSelectDailyAllowanceMin: (Int) -> Unit,
    onStartDownloadWindow: (Int) -> Unit,
    onStopDownloadWindow: () -> Unit,
    onStartMockTest: (label: String, durationMin: Int, forceOffline: Boolean, strictDnd: Boolean, allowCalc: Boolean) -> Unit,
    onOpenMainDashboard: () -> Unit
) {
    val ink = if (isIosStyle) palette.ink else P.ink
    val inkSoft = if (isIosStyle) palette.inkSecondary else P.inkSoft
    val muted = if (isIosStyle) palette.muted else P.muted
    val accent = if (isIosStyle) palette.accent else P.accent
    val accentSoft = if (isIosStyle) palette.accentSoft else P.accent.copy(alpha = 0.12f)
    val danger = if (isIosStyle) palette.danger else P.danger

    val cardFill = if (isIosStyle) palette.glassFill else P.surfaceElevated
    val cardBorder = if (isIosStyle) palette.glassBorder else P.ink.copy(alpha = 0.08f)

    val todayKey = remember(nowTickMs) { OfflineDownloadPolicy.dayKey(nowTickMs) }
    val allowanceActive = OfflineDownloadPolicy.isAllowanceWindowActive(state.offlineState, nowTickMs)
    val allowanceWindowLeftSec = OfflineDownloadPolicy.allowanceWindowRemainingSeconds(state.offlineState, nowTickMs)
    val dailyRemainingSec = OfflineDownloadPolicy.remainingDailyAllowanceSeconds(state.offlineState, todayKey, nowTickMs)
    val dailyTotalSec = state.offlineState.dailyAllowanceMinutes * 60
    val dailyRemainingFraction = if (dailyTotalSec > 0) (dailyRemainingSec.toFloat() / dailyTotalSec).coerceIn(0f, 1f) else 0f

    var selectedMockPresetId by remember { mutableStateOf(MockTestEngine.PRESETS.first().id) }
    var customDurationMin by remember { mutableIntStateOf(90) }
    var mockForceOffline by remember { mutableStateOf(true) }
    var mockStrictDnd by remember { mutableStateOf(true) }
    var mockAllowCalc by remember { mutableStateOf(false) }

    val selectedPreset = MockTestEngine.PRESETS.firstOrNull { it.id == selectedMockPresetId }
    val mockDuration = selectedPreset?.durationMinutes ?: customDurationMin
    val mockLabel = selectedPreset?.label ?: "Custom Mock"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateText.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                    color = muted
                )
                Text(
                    text = "Study Dashboard",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = ink
                )
            }
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Customize launcher",
                tint = muted,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSettings)
                    .padding(7.dp)
            )
            Spacer(Modifier.width(4.dp))
            Surface(
                onClick = onGoHome,
                shape = CircleShape,
                color = cardFill,
                border = BorderStroke(0.75.dp, cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ink
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = inkSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 1. Today's Study Summary Card
        DashboardCard(fill = cardFill, border = cardBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "TODAY'S FOCUS",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = muted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = StudentLauncherHelper.formatStudyTotal(state.todayStudyMinutes),
                        style = MaterialTheme.typography.displaySmall.tabular().copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ink
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    StatBadge(
                        text = if (state.streakDays > 0) "${state.streakDays}d streak" else "Start streak",
                        bg = accentSoft,
                        fg = accent
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            examDaysLeft == null -> "Set exam date"
                            examDaysLeft > 0L -> "$examDaysLeft days left"
                            examDaysLeft == 0L -> "Exam today"
                            else -> "Exam done"
                        },
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = muted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenExamDialog)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (state.todayStudyMinutes / 240f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = accent,
                trackColor = ink.copy(alpha = 0.08f),
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenGoalDialog)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.prefs.dailyStudyGoal.ifBlank { "Tap to set today's study target" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (state.prefs.dailyStudyGoal.isBlank()) FontWeight.Normal else FontWeight.Medium
                    ),
                    color = if (state.prefs.dailyStudyGoal.isBlank()) muted else inkSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "4h target",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = muted
                )
            }
        }

        // 2. Zero-Internet / Offline Download Allowance Card
        DashboardCard(
            fill = cardFill,
            border = cardBorder,
            modifier = Modifier.animateContentSize(tween(200))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (allowanceActive) Icons.Rounded.Download else Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = if (state.offlineBlockingNow) danger else accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Zero-Internet Mode",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ink
                    )
                    Text(
                        text = when {
                            allowanceActive -> "Download window · ${OfflineDownloadPolicy.formatMinutesSeconds(allowanceWindowLeftSec)} left"
                            state.offlineBlockingNow -> "All internet blocked · Calls & SMS work"
                            state.offlineState.zeroInternetEnabled -> "Armed · waiting for VPN"
                            else -> "Block all internet except Download Allowance"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = when {
                            allowanceActive -> accent
                            state.offlineBlockingNow -> danger
                            else -> muted
                        }
                    )
                }
                Switch(
                    checked = state.offlineState.zeroInternetEnabled,
                    onCheckedChange = onToggleZeroInternet,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            // Daily Download Allowance Meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DOWNLOAD ALLOWANCE",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                    color = muted
                )
                Text(
                    text = "${OfflineDownloadPolicy.formatMinutesRounded(dailyRemainingSec)} / ${state.offlineState.dailyAllowanceMinutes}m left",
                    style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
                    color = if (dailyRemainingSec < 60) danger else ink
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { dailyRemainingFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = if (dailyRemainingSec < 60) danger else accent,
                trackColor = ink.copy(alpha = 0.08f),
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.height(10.dp))

            if (allowanceActive) {
                Surface(
                    onClick = onStopDownloadWindow,
                    shape = RoundedCornerShape(14.dp),
                    color = danger.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cut Off Internet Now (Bank Remaining)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = danger,
                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 14.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardPillButton(
                        text = "10m Download",
                        enabled = dailyRemainingSec >= 30,
                        bg = accentSoft,
                        fg = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onStartDownloadWindow(10) }
                    )
                    DashboardPillButton(
                        text = "20m Download",
                        enabled = dailyRemainingSec >= 30,
                        bg = accentSoft,
                        fg = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onStartDownloadWindow(20) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Daily cap:",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                    OfflineDownloadPolicy.DAILY_ALLOWANCE_OPTIONS.forEach { optionMin ->
                        val selected = state.offlineState.dailyAllowanceMinutes == optionMin
                        DashboardChip(
                            text = "${optionMin}m",
                            selected = selected,
                            accent = accent,
                            ink = inkSoft,
                            track = ink.copy(alpha = 0.06f),
                            onClick = { onSelectDailyAllowanceMin(optionMin) }
                        )
                    }
                }
            }
        }

        // 3. Mock Test / Exam Hall Mode Card
        DashboardCard(fill = cardFill, border = cardBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Assignment,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mock Test / Exam Hall Mode",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ink
                    )
                    Text(
                        text = "Full lockdown, live paper timer & OLED desk view",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MockTestEngine.PRESETS.forEach { preset ->
                    DashboardChip(
                        text = "${preset.label} · ${preset.subtitle}",
                        selected = selectedMockPresetId == preset.id,
                        accent = accent,
                        ink = inkSoft,
                        track = ink.copy(alpha = 0.06f),
                        onClick = { selectedMockPresetId = preset.id }
                    )
                }
                DashboardChip(
                    text = "Custom · ${customDurationMin}m",
                    selected = selectedMockPresetId == "custom",
                    accent = accent,
                    ink = inkSoft,
                    track = ink.copy(alpha = 0.06f),
                    onClick = { selectedMockPresetId = "custom" }
                )
            }

            if (selectedMockPresetId == "custom") {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 90, 150, 240).forEach { mins ->
                        DashboardChip(
                            text = "${mins}m",
                            selected = customDurationMin == mins,
                            accent = accent,
                            ink = inkSoft,
                            track = ink.copy(alpha = 0.06f),
                            onClick = { customDurationMin = mins }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DashboardChip(
                    text = if (mockForceOffline) "Offline: ON" else "Offline: OFF",
                    selected = mockForceOffline,
                    accent = accent,
                    ink = inkSoft,
                    track = ink.copy(alpha = 0.06f),
                    onClick = { mockForceOffline = !mockForceOffline }
                )
                DashboardChip(
                    text = if (mockStrictDnd) "DND: ON" else "DND: OFF",
                    selected = mockStrictDnd,
                    accent = accent,
                    ink = inkSoft,
                    track = ink.copy(alpha = 0.06f),
                    onClick = { mockStrictDnd = !mockStrictDnd }
                )
                DashboardChip(
                    text = if (mockAllowCalc) "Calc: ON" else "Calc: OFF",
                    selected = mockAllowCalc,
                    accent = accent,
                    ink = inkSoft,
                    track = ink.copy(alpha = 0.06f),
                    onClick = { mockAllowCalc = !mockAllowCalc }
                )
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                onClick = {
                    onStartMockTest(mockLabel, mockDuration, mockForceOffline, mockStrictDnd, mockAllowCalc)
                },
                shape = RoundedCornerShape(14.dp),
                color = accent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Enter Exam Hall · $mockLabel (${StudentLauncherHelper.formatStudyTotal(mockDuration)})",
                        style = MaterialTheme.typography.labelLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Active Focus / Pomodoro Quick Card
        DashboardCard(fill = cardFill, border = cardBorder, onClick = onOpenStudyDialog) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (state.pomodoroState.phase) {
                            PomodoroPhase.STUDY -> "${state.pomodoroState.subject} · Studying"
                            PomodoroPhase.BREAK -> "Short Break (No Reels)"
                            PomodoroPhase.IDLE -> "Pomodoro Subject Timer"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ink
                    )
                    Text(
                        text = when (state.pomodoroState.phase) {
                            PomodoroPhase.STUDY, PomodoroPhase.BREAK -> "${pomodoroCountdownText ?: "00:00"} remaining · Tap to manage"
                            PomodoroPhase.IDLE -> "Tap to pick subject & start 25/5, 50/10 or 90/15"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = muted
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = muted
                )
            }
        }

        // 5. Today's Subject Breakdown
        DashboardCard(fill = cardFill, border = cardBorder) {
            Text(
                text = "SUBJECT BREAKDOWN TODAY",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                color = muted
            )
            Spacer(Modifier.height(10.dp))
            if (state.todaySubjectBreakdown.isEmpty()) {
                Text(
                    text = "No completed sessions yet today. Finish a Pomodoro or Mock Test to log time automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            } else {
                val maxMins = state.todaySubjectBreakdown.maxOf { it.second }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.todaySubjectBreakdown.take(5).forEach { (subject, mins) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = subject,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = StudentLauncherHelper.formatStudyTotal(mins),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = inkSoft
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (mins.toFloat() / maxMins).coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = accent,
                                trackColor = ink.copy(alpha = 0.08f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        // Footer shortcut into full Focus Lock app
        Surface(
            onClick = onOpenMainDashboard,
            shape = RoundedCornerShape(16.dp),
            color = cardFill,
            border = BorderStroke(0.75.dp, cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.hiddenBlockedCount > 0) {
                        "Open Focus Lock Rules (${state.hiddenBlockedCount} apps hidden)"
                    } else {
                        "Open Focus Lock Rules & Insights"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = inkSoft,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DashboardCard(
    fill: Color,
    border: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = fill,
        border = BorderStroke(0.75.dp, border),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun StatBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
            color = fg
        )
    }
}

@Composable
private fun DashboardChip(
    text: String,
    selected: Boolean,
    accent: Color,
    ink: Color,
    track: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent else track
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) Color.White else ink,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun DashboardPillButton(
    text: String,
    enabled: Boolean,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) bg else bg.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) fg else fg.copy(alpha = 0.45f),
                maxLines = 1
            )
        }
    }
}
