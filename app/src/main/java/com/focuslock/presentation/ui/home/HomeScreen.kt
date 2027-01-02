package com.focuslock.presentation.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.ConcentricAura
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.FocusSpacing
import com.focuslock.presentation.ui.components.GroupedSection
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.LargeProgressRing
import com.focuslock.presentation.ui.components.StatusPill
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.HomeViewModel
import com.focuslock.service.study.TapTimerEngine
import com.focuslock.service.study.TapTimerPhase
import com.focuslock.service.study.TapTimerState
import com.focuslock.util.PermissionUtils
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    onAddRule: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInsights: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityOn by remember {
        mutableStateOf(PermissionUtils.isAccessibilityEnabled(context))
    }
    var hasBgLocation by remember {
        mutableStateOf(PermissionUtils.hasBackgroundLocation(context))
    }
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(state.tapTimerState.phase, state.tapTimerState.activeStartedAtEpochMs) {
        while (state.tapTimerState.phase != TapTimerPhase.IDLE) {
            nowTickMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowTickMs = System.currentTimeMillis()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = PermissionUtils.isAccessibilityEnabled(context)
                hasBgLocation = PermissionUtils.hasBackgroundLocation(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val needsLocation = state.activeRules.any { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
    val needsAttention = !accessibilityOn || (needsLocation && !hasBgLocation)

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val dateLine = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH))
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = FocusSpacing.ScreenHorizontal)
                .padding(top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BrandMark()
                val liveAllowlist = state.activeRules.firstOrNull { rule ->
                    rule.ruleMode == com.focuslock.domain.model.RuleMode.ALLOWLIST &&
                        rule.schedule.isActiveNow() &&
                        (rule.triggerType == RuleTriggerType.SCHEDULE_ONLY || rule.id in state.locationActiveIds)
                }
                StatusPill(
                    text = when {
                        liveAllowlist != null -> "Study · ${liveAllowlist.blockedAppPackages.size} open"
                        state.isFocusActive -> "Focus on"
                        else -> "Standby"
                    },
                    active = state.isFocusActive
                )
            }

            // Editorial greeting
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                Text(
                    text = dateLine.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = P.muted
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.displayMedium,
                    color = P.ink
                )
            }

            // Primary Hero Card: Streak + live stats in one serene surface
            StreakSummaryCard(
                streakDays = state.streakDays,
                isFocusActive = state.isFocusActive,
                nextUnlockCountdown = state.nextUnlockCountdown,
                unlockWindowDisplay = state.settings.getUnlockWindowDisplay(),
                activeRuleCount = state.activeRuleCount,
                totalEnabledRules = state.activeRules.size
            )

            // Consolidated Deep Focus Sprint control (synced with Quick Settings Tile)
            DeepFocusCard(
                remainingMinutes = state.quickFocusRemainingMin,
                selectedMinutes = state.quickFocusMinutes,
                onStart = viewModel::startQuickFocus,
                onStop = viewModel::stopQuickFocus
            )

            // Study Pomodoro + Subject Tagging + Instant Study Presets
            StudyPomodoroCard(
                pomodoro = state.pomodoroState,
                examLockActive = state.examLockActive,
                onStartPomodoro = viewModel::startPomodoro,
                onStopPomodoro = viewModel::stopPomodoro,
                onExamHallPreset = viewModel::activateExamHallPreset,
                onNightSleepPreset = viewModel::activateNightSleepPreset,
                onOpenRules = onOpenRules
            )

            // Direct 1-tap stopwatch + automatic gap counter (synced with Student Launcher & Insights)
            TapTimerCard(
                tapTimer = state.tapTimerState,
                nowTickMs = nowTickMs,
                onToggle = viewModel::toggleTapTimer,
                onOpenTimeline = onOpenInsights
            )

            // Conditional alert — hidden completely when everything is healthy
            if (needsAttention) {
                FocusCard(
                    cornerRadius = 16.dp,
                    contentPadding = 14.dp,
                    containerColor = P.warnSoft,
                    borderColor = P.warn.copy(alpha = 0.25f),
                    onClick = onOpenSettings
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(P.warn.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = P.warn,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protection needs attention",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = P.ink
                            )
                            Text(
                                text = when {
                                    !accessibilityOn && needsLocation && !hasBgLocation -> "Enable Accessibility & background location"
                                    !accessibilityOn -> "Enable Accessibility to block apps"
                                    else -> "Allow background location for place rules"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = P.warn
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = P.warn,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Clean grouped rules preview with a single New CTA
            GroupedSection(
                title = "Your rules",
                trailing = {
                    CompactButton(
                        text = "New",
                        icon = Icons.Rounded.Add,
                        dark = true,
                        onClick = onAddRule
                    )
                }
            ) {
                if (state.activeRules.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No active rules yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = P.ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Create a place or schedule-only rule to quiet distractions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                    }
                } else {
                    val preview = state.activeRules.take(3)
                    preview.forEachIndexed { idx, rule ->
                        if (idx > 0) Hairline(modifier = Modifier.padding(start = 52.dp, end = 16.dp))
                        val isRuleLive = when (rule.triggerType) {
                            RuleTriggerType.SCHEDULE_ONLY -> rule.schedule.isActiveNow()
                            RuleTriggerType.LOCATION_OR_WIFI -> rule.id in state.locationActiveIds && rule.schedule.isActiveNow()
                        }
                        HomeRuleRow(
                            rule = rule,
                            isLive = isRuleLive || state.quickFocusRemainingMin > 0,
                            onClick = onOpenRules
                        )
                    }
                    if (state.activeRules.size > 3) {
                        Hairline(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenRules)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "View all ${state.activeRules.size} rules",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = P.accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakSummaryCard(
    streakDays: Int,
    isFocusActive: Boolean,
    nextUnlockCountdown: String,
    unlockWindowDisplay: String,
    activeRuleCount: Int,
    totalEnabledRules: Int
) {
    val progress by animateFloatAsState(
        targetValue = (streakDays.coerceAtMost(30) / 30f).coerceAtLeast(if (isFocusActive) 0.06f else 0f),
        animationSpec = tween(550),
        label = "streakProgress"
    )
    FocusCard(cornerRadius = 26.dp, contentPadding = 22.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // Preserved verbatim for CI emulator smoke test ("CURRENT STREAK").
                Eyebrow("Current streak")
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$streakDays",
                        style = MaterialTheme.typography.displayLarge.tabular().copy(
                            fontSize = 62.sp,
                            lineHeight = 62.sp
                        ),
                        color = P.ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (streakDays == 1) "day" else "days",
                        style = MaterialTheme.typography.titleMedium,
                        color = P.muted,
                        modifier = Modifier.padding(bottom = 11.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isFocusActive) {
                        "Shield active — stay with what matters."
                    } else {
                        "Calm, distraction-free consistency."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocusActive) P.accentDeep else P.muted
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.size(92.dp),
                contentAlignment = Alignment.Center
            ) {
                ConcentricAura(
                    color = P.line,
                    rings = 2,
                    baseRadiusFraction = 0.44f,
                    stepFraction = 0.14f,
                    strokeWidth = 0.75.dp
                )
                LargeProgressRing(
                    progress = progress,
                    size = 76.dp,
                    strokeWidth = 4.5.dp,
                    trackColor = P.line,
                    indicatorColor = if (isFocusActive) P.accent else P.accent.copy(alpha = 0.45f),
                    showOuterHalo = true
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isFocusActive) P.signal else P.mutedLight)
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Hairline()
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Next unlock", style = MaterialTheme.typography.bodySmall, color = P.muted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = nextUnlockCountdown,
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = P.ink
                )
                Text(
                    text = unlockWindowDisplay,
                    style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 11.5.sp),
                    color = P.mutedLight
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(46.dp)
                    .background(P.lineSoft)
                    .align(Alignment.CenterVertically)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Active now", style = MaterialTheme.typography.bodySmall, color = P.muted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$activeRuleCount / $totalEnabledRules",
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = if (activeRuleCount > 0) P.accent else P.ink
                )
                Text(
                    text = if (totalEnabledRules == 1) "enabled rule" else "enabled rules",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = P.mutedLight
                )
            }
        }
    }
}

@Composable
private fun DeepFocusCard(
    remainingMinutes: Int,
    selectedMinutes: Int,
    onStart: (Int) -> Unit,
    onStop: () -> Unit
) {
    val active = remainingMinutes > 0
    FocusCard(
        cornerRadius = 20.dp,
        contentPadding = 16.dp,
        containerColor = if (active) P.accentSoft else P.surface,
        borderColor = if (active) P.accent.copy(alpha = 0.3f) else P.line
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) P.accent else P.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = if (active) P.accentOn else P.accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (active) "Deep Focus · ${remainingMinutes}m left" else "Deep Focus",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = if (active) P.accentDeep else P.ink
                )
                Text(
                    text = if (active) {
                        "All rule apps blocked everywhere."
                    } else {
                        "Quick sprint — synced with Quick Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) P.accentDeep.copy(alpha = 0.8f) else P.muted
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(25, 50, 90).forEach { mins ->
                FocusChip(
                    text = "${mins}m",
                    selected = active && selectedMinutes == mins,
                    onClick = { onStart(mins) }
                )
            }
            if (active) {
                Spacer(Modifier.weight(1f))
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onStop),
                    shape = RoundedCornerShape(10.dp),
                    color = P.surface,
                    tonalElevation = 0.dp
                ) {
                    Text(
                        text = "Stop",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = P.danger,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeRuleRow(
    rule: Rule,
    isLive: Boolean,
    onClick: () -> Unit
) {
    val isScheduleOnly = rule.triggerType == RuleTriggerType.SCHEDULE_ONLY
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isLive) P.accentSoft else P.canvasAlt),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isScheduleOnly) Icons.Rounded.Schedule else Icons.Rounded.Place,
                contentDescription = null,
                tint = if (isLive) P.accent else P.muted,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rule.name,
                style = MaterialTheme.typography.titleMedium,
                color = P.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${rule.blockedAppPackages.size} apps · ${rule.schedule.getDisplayString()}",
                style = MaterialTheme.typography.bodySmall,
                color = P.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(
            text = if (isLive) "Live" else if (isScheduleOnly) "Schedule" else "Ready",
            active = isLive
        )
    }
}

@Composable
private fun StudyPomodoroCard(
    pomodoro: com.focuslock.service.study.PomodoroState,
    examLockActive: Boolean,
    onStartPomodoro: (subject: String, studyMinutes: Int, breakMinutes: Int) -> Unit,
    onStopPomodoro: () -> Unit,
    onExamHallPreset: () -> Unit,
    onNightSleepPreset: () -> Unit,
    onOpenRules: () -> Unit
) {
    var selectedSubject by remember(pomodoro.subject) { mutableStateOf(pomodoro.subject) }
    var nowEpoch by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(pomodoro.phase, pomodoro.phaseEndsAtEpochMs) {
        while (pomodoro.phase != com.focuslock.service.study.PomodoroPhase.IDLE) {
            nowEpoch = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
    }

    val isActive = pomodoro.phase != com.focuslock.service.study.PomodoroPhase.IDLE &&
        nowEpoch < pomodoro.phaseEndsAtEpochMs
    val remSec = if (isActive) pomodoro.remainingSeconds(nowEpoch) else 0
    val remFormatted = String.format(Locale.US, "%02d:%02d", remSec / 60, remSec % 60)

    FocusCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow(if (examLockActive) "Study mode · Exam Lock ON" else "Study Pomodoro & Presets")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        isActive && pomodoro.phase == com.focuslock.service.study.PomodoroPhase.STUDY ->
                            "${pomodoro.subject} · $remFormatted"
                        isActive && pomodoro.phase == com.focuslock.service.study.PomodoroPhase.BREAK ->
                            "No-Reel Break · $remFormatted"
                        else -> "Pick a subject & cycle"
                    },
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = P.ink
                )
            }
            if (isActive) {
                CompactButton(text = "Stop", onClick = onStopPomodoro)
            }
        }

        if (!isActive) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.focuslock.domain.model.StudyPresets.STUDY_SUBJECTS.take(4).forEach { subject ->
                    FocusChip(
                        text = subject,
                        selected = selectedSubject == subject,
                        onClick = { selectedSubject = subject }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactButton(
                    text = "25 / 5m",
                    accent = true,
                    onClick = { onStartPomodoro(selectedSubject, 25, 5) }
                )
                CompactButton(
                    text = "50 / 10m",
                    dark = true,
                    onClick = { onStartPomodoro(selectedSubject, 50, 10) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Hairline()
        Spacer(Modifier.height(10.dp))
        Text(
            text = "INSTANT PRESETS",
            style = MaterialTheme.typography.labelSmall,
            color = P.muted
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FocusChip(text = "Exam Hall 90m", selected = false, onClick = onExamHallPreset)
            FocusChip(text = "Night Sleep", selected = false, onClick = onNightSleepPreset)
            FocusChip(text = "Library 15m", selected = false, onClick = onOpenRules)
        }
    }
}

@Composable
private fun TapTimerCard(
    tapTimer: TapTimerState,
    nowTickMs: Long,
    onToggle: () -> Unit,
    onOpenTimeline: () -> Unit
) {
    val elapsedSec = TapTimerEngine.liveElapsedSeconds(tapTimer, nowTickMs)
    val clock = TapTimerEngine.formatClockHms(elapsedSec)
    val isRunning = tapTimer.phase == TapTimerPhase.RUNNING
    val isGap = tapTimer.phase == TapTimerPhase.GAP

    FocusCard(
        cornerRadius = 22.dp,
        contentPadding = 16.dp,
        containerColor = when {
            isRunning -> P.accentSoft
            isGap -> P.warnSoft
            else -> P.surfaceElevated
        },
        borderColor = when {
            isRunning -> P.accent.copy(alpha = 0.35f)
            isGap -> P.warn.copy(alpha = 0.35f)
            else -> P.line
        },
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow(
                    when {
                        isRunning -> "Tap timer · LIVE"
                        isGap -> "Tap timer · GAP counting"
                        else -> "Tap-Tap Timer"
                    }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        isRunning -> clock
                        isGap -> "Gap $clock"
                        else -> "Tap to start instantly"
                    },
                    style = MaterialTheme.typography.titleLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
                    color = when {
                        isRunning -> P.accentDeep
                        isGap -> P.warn
                        else -> P.ink
                    }
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        isRunning -> "Tap card to stop & start gap counter"
                        isGap -> "Tap card to start next session"
                        else -> "Auto-tracks focus sessions & gaps"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactButton(
                    text = if (isRunning) "Stop" else "Start",
                    icon = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    accent = !isRunning,
                    dark = isRunning,
                    onClick = onToggle
                )
                FocusChip(
                    text = "Timeline",
                    selected = false,
                    onClick = onOpenTimeline
                )
            }
        }
    }
}

