package com.focuslock.presentation.ui.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.StudyPresets
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.FocusTextField
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.StudentLauncherUiState
import com.focuslock.presentation.viewmodel.StudentLauncherViewModel
import com.focuslock.service.study.MockTestEngine
import com.focuslock.service.study.OfflineDownloadPolicy
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.TapTimerEngine
import com.focuslock.service.study.TapTimerPhase
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

@Composable
fun StudentLauncherScreen(
    viewModel: StudentLauncherViewModel,
    drawerOpen: Boolean,
    onSetDrawerOpen: (Boolean) -> Unit,
    onRequestDefaultLauncher: () -> Unit,
    onRequestVpnPermission: (onGranted: () -> Unit) -> Unit = { it() },
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    onDarkAppearanceChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedApp by remember { mutableStateOf<LauncherAppItem?>(null) }
    var showStudyDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showLauncherSettings by remember { mutableStateOf(false) }
    var showExamDialog by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var showMockTestDialog by remember { mutableStateOf(false) }
    var showZenConfirmDialog by remember { mutableStateOf(false) }
    var showTapTimelineDialog by remember { mutableStateOf(false) }

    val isIosStyle = StudentLauncherHelper.normalizeLauncherStyle(state.prefs.launcherStyle) ==
        StudentLauncherHelper.STYLE_IOS
    val iosPalette = iosPaletteFor(state.prefs.darkWallpaper)
    val effectiveDark = state.mockTestActive || (isIosStyle && state.prefs.darkWallpaper)

    LaunchedEffect(effectiveDark) {
        onDarkAppearanceChanged(effectiveDark)
    }

    LaunchedEffect(state.mockTestActive) {
        onKeepScreenOnChanged(state.mockTestActive)
    }

    val liveSecondTickActive = state.pomodoroState.phase != PomodoroPhase.IDLE ||
        state.mockTestActive ||
        state.tapTimerState.phase != TapTimerPhase.IDLE ||
        OfflineDownloadPolicy.isAllowanceWindowActive(state.offlineState, nowTick)

    // Tick every minute on minute boundaries (or every second while Pomodoro, Download Window,
    // Tap-Tap Timer/Gap, or Mock Test timer is active) so displays update live.
    LaunchedEffect(liveSecondTickActive) {
        while (true) {
            nowTick = System.currentTimeMillis()
            viewModel.onMinuteTick()
            val delayMs = if (liveSecondTickActive) {
                1_000L
            } else {
                val sec = LocalTime.now().second
                ((60 - sec) * 1000L).coerceIn(5_000L, 60_000L)
            }
            delay(delayMs)
        }
    }

    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val timeText = remember(nowTick, is24Hour) {
        val t = LocalTime.now()
        StudentLauncherHelper.formatClock(t.hour, t.minute, is24Hour)
    }
    val dateText = remember(nowTick) { LocalDate.now().format(dateFormatter) }
    val examDaysLeft = remember(state.prefs.examDateIso, nowTick) {
        StudentLauncherHelper.computeDaysUntilExam(state.prefs.examDateIso)
    }
    val examCountdownText = remember(state.prefs.examName, state.prefs.examDateIso, nowTick) {
        StudentLauncherHelper.formatExamCountdown(state.prefs.examName, state.prefs.examDateIso)
    }
    val pomodoroCountdownText = remember(state.pomodoroState, nowTick) {
        if (state.pomodoroState.phase == PomodoroPhase.IDLE) null
        else StudentLauncherHelper.formatPomodoroCountdown(state.pomodoroState.remainingSeconds(nowTick))
    }

    // Full-screen Exam Hall Mode / Zen Mode takes total priority over Home/Drawer.
    if (state.mockTestActive) {
        ExamHallOverlay(
            state = state.mockTestState,
            nowTickMs = nowTick,
            onEmergencyDial = { StudentLauncherHelper.openDialer(context) },
            onOpenCalculator = { StudentLauncherHelper.openCalculator(context) },
            onExitAttempt = { viewModel.recordMockExitAttempt() },
            onSubmitEarly = { viewModel.finishMockTest(recordMinutes = true) }
        )
        return
    }

    BackHandler(enabled = drawerOpen) {
        viewModel.clearSearch()
        onSetDrawerOpen(false)
    }

    val bgModifier = if (isIosStyle) {
        Modifier.background(iosWallpaperBrush(iosPalette))
    } else {
        Modifier.background(P.canvas)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(bgModifier)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = drawerOpen,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 10 }) togetherWith
                        fadeOut(tween(140))
                } else {
                    fadeIn(tween(160)) togetherWith
                        (fadeOut(tween(160)) + slideOutVertically(tween(190)) { it / 10 })
                }
            },
            label = "launcherMode"
        ) { isDrawer ->
            when {
                isIosStyle && !isDrawer -> IosHomeContent(
                    state = state,
                    palette = iosPalette,
                    timeText = timeText,
                    dateText = dateText,
                    examDaysLeft = examDaysLeft,
                    pomodoroCountdownText = pomodoroCountdownText,
                    nowTickMs = nowTick,
                    onClockClick = { StudentLauncherHelper.openClock(context) },
                    onIslandClick = {
                        if (state.pomodoroState.phase != PomodoroPhase.IDLE) showStudyDialog = true
                        else StudentLauncherHelper.openFocusLockApp(context)
                    },
                    onExamClick = { showExamDialog = true },
                    onGoalClick = { showGoalDialog = true },
                    onStudyClick = { showStudyDialog = true },
                    onTapTimerToggle = viewModel::toggleTapTimer,
                    onOpenTapTimeline = { showTapTimelineDialog = true },
                    onZenModeClick = { showZenConfirmDialog = true },
                    onPhoneClick = { StudentLauncherHelper.openDialer(context) },
                    onCameraClick = { StudentLauncherHelper.openCamera(context) },
                    onOpenDrawer = { onSetDrawerOpen(true) },
                    onOpenSettings = { showLauncherSettings = true },
                    onAppClick = { item ->
                        if (item.isBlocked) {
                            StudentLauncherHelper.openFocusLockApp(context)
                        } else {
                            StudentLauncherHelper.launchApp(context, item.packageName)
                        }
                    },
                    onAppLongClick = { selectedApp = it }
                )
                isIosStyle && isDrawer -> IosAppLibraryContent(
                    state = state,
                    palette = iosPalette,
                    onQueryChange = viewModel::updateSearch,
                    onClose = {
                        viewModel.clearSearch()
                        onSetDrawerOpen(false)
                    },
                    onOpenSettings = { showLauncherSettings = true },
                    onAppClick = { item ->
                        if (item.isBlocked) {
                            StudentLauncherHelper.openFocusLockApp(context)
                        } else {
                            val launched = StudentLauncherHelper.launchApp(context, item.packageName)
                            if (launched) {
                                viewModel.clearSearch()
                                onSetDrawerOpen(false)
                            }
                        }
                    },
                    onAppLongClick = { selectedApp = it }
                )
                !isDrawer -> MinimalHomeContent(
                    state = state,
                    timeText = timeText,
                    dateText = dateText,
                    examCountdownText = examCountdownText,
                    pomodoroCountdownText = pomodoroCountdownText,
                    nowTickMs = nowTick,
                    onClockClick = { StudentLauncherHelper.openClock(context) },
                    onGoalClick = { showGoalDialog = true },
                    onFocusBadgeClick = { StudentLauncherHelper.openFocusLockApp(context) },
                    onStudyClick = { showStudyDialog = true },
                    onTapTimerToggle = viewModel::toggleTapTimer,
                    onOpenTapTimeline = { showTapTimelineDialog = true },
                    onZenModeClick = { showZenConfirmDialog = true },
                    onPhoneClick = { StudentLauncherHelper.openDialer(context) },
                    onCameraClick = { StudentLauncherHelper.openCamera(context) },
                    onOpenDrawer = { onSetDrawerOpen(true) },
                    onAppClick = { item ->
                        if (item.isBlocked) {
                            StudentLauncherHelper.openFocusLockApp(context)
                        } else {
                            StudentLauncherHelper.launchApp(context, item.packageName)
                        }
                    },
                    onAppLongClick = { selectedApp = it }
                )
                else -> MinimalDrawerContent(
                    state = state,
                    onQueryChange = viewModel::updateSearch,
                    onClose = {
                        viewModel.clearSearch()
                        onSetDrawerOpen(false)
                    },
                    onOpenSettings = { showLauncherSettings = true },
                    onAppClick = { item ->
                        if (item.isBlocked) {
                            StudentLauncherHelper.openFocusLockApp(context)
                        } else {
                            val launched = StudentLauncherHelper.launchApp(context, item.packageName)
                            if (launched) {
                                viewModel.clearSearch()
                                onSetDrawerOpen(false)
                            }
                        }
                    },
                    onAppLongClick = { selectedApp = it }
                )
            }
        }
    }

    state.lastCompletedMockSummary?.let { summary ->
        MockTestSummaryDialog(
            summary = summary,
            onDismiss = viewModel::dismissMockSummary
        )
    }

    // Long-press app options
    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DialogActionRow(
                        text = if (app.isBlocked) "Blocked — open Focus Lock" else "Open app",
                        accent = !app.isBlocked
                    ) {
                        selectedApp = null
                        if (app.isBlocked) StudentLauncherHelper.openFocusLockApp(context)
                        else StudentLauncherHelper.launchApp(context, app.packageName)
                    }
                    if (!app.isBlocked) {
                        DialogActionRow(
                            text = if (app.isPinned) "Remove from Home" else "Pin to Home (max 6)"
                        ) {
                            viewModel.togglePin(app.packageName)
                            selectedApp = null
                        }
                    }
                    DialogActionRow(text = "App info") {
                        selectedApp = null
                        StudentLauncherHelper.openAppInfo(context, app.packageName)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedApp = null }) {
                    Text("Close", color = P.muted)
                }
            }
        )
    }

    // Aspirant Pomodoro Subject Timer modal (reuses PomodoroEngine + StudyPresets)
    if (showStudyDialog) {
        var selectedSubject by remember(state.pomodoroState.subject) {
            mutableStateOf(
                state.pomodoroState.subject.ifBlank { StudyPresets.STUDY_SUBJECTS.first() }
            )
        }
        val activePhase = state.pomodoroState.phase
        AlertDialog(
            onDismissRequest = { showStudyDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = when (activePhase) {
                        PomodoroPhase.STUDY -> "${state.pomodoroState.subject} · Study"
                        PomodoroPhase.BREAK -> "Short Break (No Reels)"
                        PomodoroPhase.IDLE -> "Start Study Session"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.ink
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activePhase != PomodoroPhase.IDLE) {
                        Text(
                            text = if (activePhase == PomodoroPhase.STUDY) {
                                "${pomodoroCountdownText ?: "00:00"} left. Distracting apps are hidden automatically."
                            } else {
                                "${pomodoroCountdownText ?: "00:00"} left. Apps unlocked for break — Reels/Shorts stay blocked."
                            },
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = P.muted
                        )
                    } else {
                        Text(
                            text = "Distracting apps vanish while you study and return automatically on break.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                        Eyebrow("Subject")
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudyPresets.STUDY_SUBJECTS.forEach { subject ->
                                FocusChip(
                                    text = subject,
                                    selected = selectedSubject == subject,
                                    onClick = { selectedSubject = subject }
                                )
                            }
                        }
                        Eyebrow("Cycle")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple("25 / 5", 25, 5),
                                Triple("50 / 10", 50, 10),
                                Triple("90 / 15", 90, 15)
                            ).forEach { (label, studyMin, breakMin) ->
                                FocusChip(
                                    text = label,
                                    selected = false,
                                    onClick = {
                                        viewModel.startPomodoro(selectedSubject, studyMin, breakMin)
                                        showStudyDialog = false
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (activePhase != PomodoroPhase.IDLE) {
                    TextButton(onClick = {
                        viewModel.stopPomodoro()
                        showStudyDialog = false
                    }) {
                        Text("End session", color = P.danger, fontWeight = FontWeight.SemiBold)
                    }
                } else if (state.quickFocusRemainingMin > 0) {
                    TextButton(onClick = {
                        viewModel.stopQuickFocus()
                        showStudyDialog = false
                    }) {
                        Text("End Quick Focus", color = P.danger, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    TextButton(onClick = {
                        showStudyDialog = false
                        StudentLauncherHelper.openFocusLockApp(context)
                    }) {
                        Text("Dashboard", color = P.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showStudyDialog = false }) {
                    Text("Close", color = P.muted)
                }
            }
        )
    }

    // Daily study goal editor
    if (showGoalDialog) {
        var goalText by remember(state.prefs.dailyStudyGoal) { mutableStateOf(state.prefs.dailyStudyGoal) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Today's focus goal", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                FocusTextField(
                    value = goalText,
                    onValueChange = { goalText = it.take(80) },
                    label = "One clear intention",
                    placeholder = "Finish Ch. 4 notes + 30 PYQs"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setDailyStudyGoal(goalText)
                    showGoalDialog = false
                }) {
                    Text("Save", color = P.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }

    // Exam countdown editor
    if (showExamDialog) {
        var examName by remember(state.prefs.examName) { mutableStateOf(state.prefs.examName) }
        var examDate by remember(state.prefs.examDateIso) { mutableStateOf(state.prefs.examDateIso) }
        AlertDialog(
            onDismissRequest = { showExamDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Exam countdown", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FocusTextField(
                        value = examName,
                        onValueChange = { examName = it.take(40) },
                        label = "Exam name",
                        placeholder = "JEE Main, NEET, UPSC, Finals…"
                    )
                    FocusTextField(
                        value = examDate,
                        onValueChange = { examDate = it.take(10) },
                        label = "Date (YYYY-MM-DD)",
                        placeholder = "2027-04-12",
                        supportingText = "Leave blank to hide countdown."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setExamGoal(examName, examDate)
                    showExamDialog = false
                }) {
                    Text("Save", color = P.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExamDialog = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }

    // Minimal launcher settings modal
    if (showLauncherSettings) {
        AlertDialog(
            onDismissRequest = { showLauncherSettings = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Student Launcher", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Eyebrow("Style")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusChip(
                            text = "iPhone / iOS",
                            selected = isIosStyle,
                            onClick = { viewModel.setLauncherStyle(StudentLauncherHelper.STYLE_IOS) }
                        )
                        FocusChip(
                            text = "Minimal Text",
                            selected = !isIosStyle,
                            onClick = { viewModel.setLauncherStyle(StudentLauncherHelper.STYLE_TEXT_MINIMAL) }
                        )
                    }
                    if (isIosStyle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dark OLED wallpaper", style = MaterialTheme.typography.titleSmall, color = P.ink)
                                Text("Midnight glass mode for night study", style = MaterialTheme.typography.bodySmall, color = P.muted)
                            }
                            Spacer(Modifier.width(8.dp))
                            FocusToggle(
                                checked = state.prefs.darkWallpaper,
                                onCheckedChange = viewModel::setDarkWallpaper
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Monochrome icons", style = MaterialTheme.typography.titleSmall, color = P.ink)
                                Text("iOS 18 calm tint reduces visual noise", style = MaterialTheme.typography.bodySmall, color = P.muted)
                            }
                            Spacer(Modifier.width(8.dp))
                            FocusToggle(
                                checked = state.prefs.monochromeIcons,
                                onCheckedChange = viewModel::setMonochromeIcons
                            )
                        }
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hide blocked apps",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            Text(
                                text = if (state.strictHideLocked) {
                                    "Locked ON while focus rules are active"
                                } else {
                                    "Apps vanish when blocked and return on unlock"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FocusToggle(
                            checked = state.strictHideLocked || state.prefs.hideBlockedInDrawer,
                            onCheckedChange = { newVal ->
                                if (!state.strictHideLocked || newVal) {
                                    viewModel.setHideBlockedInDrawer(newVal)
                                }
                            }
                        )
                    }
                    Hairline()
                    DialogActionRow(
                        text = "Tap-Tap Timer Timeline",
                        accent = state.tapTimerState.phase != TapTimerPhase.IDLE
                    ) {
                        showLauncherSettings = false
                        showTapTimelineDialog = true
                    }
                    DialogActionRow(
                        text = if (state.offlineState.zeroInternetEnabled) "Zero-Internet & Downloads (ON)" else "Zero-Internet & Downloads",
                        accent = state.offlineState.zeroInternetEnabled
                    ) {
                        showLauncherSettings = false
                        showOfflineDialog = true
                    }
                    DialogActionRow(text = "Mock Test / Exam Hall Mode", accent = true) {
                        showLauncherSettings = false
                        showMockTestDialog = true
                    }
                    DialogActionRow(text = "Refresh 25m location now", accent = true) {
                        viewModel.refreshLocationNow()
                        showLauncherSettings = false
                    }
                    DialogActionRow(text = "Edit today's focus goal") {
                        showLauncherSettings = false
                        showGoalDialog = true
                    }
                    DialogActionRow(text = "Set exam countdown") {
                        showLauncherSettings = false
                        showExamDialog = true
                    }
                    DialogActionRow(
                        text = if (state.isDefaultLauncher) "Default Home app (manage)" else "Set as default Home app",
                        accent = !state.isDefaultLauncher
                    ) {
                        showLauncherSettings = false
                        onRequestDefaultLauncher()
                    }
                    DialogActionRow(text = "Open Focus Lock dashboard") {
                        showLauncherSettings = false
                        StudentLauncherHelper.openFocusLockApp(context)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLauncherSettings = false }) {
                    Text("Done", color = P.ink, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Compact Zero-Internet / Offline Download Allowance dialog
    if (showOfflineDialog) {
        val todayKey = remember(nowTick) { OfflineDownloadPolicy.dayKey(nowTick) }
        val allowanceActive = OfflineDownloadPolicy.isAllowanceWindowActive(state.offlineState, nowTick)
        val windowLeftSec = OfflineDownloadPolicy.allowanceWindowRemainingSeconds(state.offlineState, nowTick)
        val dailyLeftSec = OfflineDownloadPolicy.remainingDailyAllowanceSeconds(state.offlineState, todayKey, nowTick)
        AlertDialog(
            onDismissRequest = { showOfflineDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Zero-Internet Mode", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Block all internet", style = MaterialTheme.typography.titleSmall, color = P.ink)
                            Text(
                                text = when {
                                    allowanceActive -> "Download window: ${OfflineDownloadPolicy.formatMinutesSeconds(windowLeftSec)} left"
                                    state.offlineBlockingNow -> "Offline active · Calls & SMS work"
                                    else -> "${OfflineDownloadPolicy.formatMinutesRounded(dailyLeftSec)} / ${state.offlineState.dailyAllowanceMinutes}m download left today"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = P.muted
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FocusToggle(
                            checked = state.offlineState.zeroInternetEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    onRequestVpnPermission { viewModel.setZeroInternetEnabled(true) }
                                } else {
                                    viewModel.setZeroInternetEnabled(false)
                                }
                            }
                        )
                    }
                    Eyebrow("Daily download cap")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OfflineDownloadPolicy.DAILY_ALLOWANCE_OPTIONS.forEach { mins ->
                            FocusChip(
                                text = "${mins}m",
                                selected = state.offlineState.dailyAllowanceMinutes == mins,
                                onClick = { viewModel.setOfflineDailyAllowanceMinutes(mins) }
                            )
                        }
                    }
                    if (allowanceActive) {
                        DialogActionRow(text = "Cut off internet now", accent = true) {
                            viewModel.stopOfflineDownloadWindow()
                        }
                    } else if (dailyLeftSec >= 30) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FocusChip(
                                text = "10m Download",
                                selected = false,
                                onClick = { viewModel.startOfflineDownloadWindow(10) }
                            )
                            FocusChip(
                                text = "20m Download",
                                selected = false,
                                onClick = { viewModel.startOfflineDownloadWindow(20) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOfflineDialog = false }) {
                    Text("Done", color = P.ink, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Compact Mock Test / Exam Hall launcher dialog
    if (showMockTestDialog) {
        var selectedPresetId by remember { mutableStateOf(MockTestEngine.PRESETS.first().id) }
        var forceOffline by remember { mutableStateOf(true) }
        var strictDnd by remember { mutableStateOf(true) }
        var allowCalc by remember { mutableStateOf(false) }
        val preset = MockTestEngine.PRESETS.firstOrNull { it.id == selectedPresetId }
            ?: MockTestEngine.PRESETS.first()
        AlertDialog(
            onDismissRequest = { showMockTestDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Exam Hall Mode", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Eyebrow("Paper preset")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MockTestEngine.PRESETS.forEach { p ->
                            FocusChip(
                                text = "${p.label} · ${p.subtitle}",
                                selected = selectedPresetId == p.id,
                                onClick = { selectedPresetId = p.id }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusChip(
                            text = if (forceOffline) "Offline: ON" else "Offline: OFF",
                            selected = forceOffline,
                            onClick = { forceOffline = !forceOffline }
                        )
                        FocusChip(
                            text = if (strictDnd) "DND: ON" else "DND: OFF",
                            selected = strictDnd,
                            onClick = { strictDnd = !strictDnd }
                        )
                        FocusChip(
                            text = if (allowCalc) "Calc: ON" else "Calc: OFF",
                            selected = allowCalc,
                            onClick = { allowCalc = !allowCalc }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showMockTestDialog = false
                    val start = {
                        viewModel.startMockTest(preset.label, preset.durationMinutes, forceOffline, strictDnd, allowCalc)
                    }
                    if (forceOffline) onRequestVpnPermission(start) else start()
                }) {
                    Text("Enter Exam Hall", color = P.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMockTestDialog = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }

    // Strict 2-hour Zen Mode confirmation dialog (3s countdown prevents accidental activation)
    if (showZenConfirmDialog) {
        var confirmCooldown by remember { mutableStateOf(3) }
        LaunchedEffect(Unit) {
            while (confirmCooldown > 0) {
                delay(1_000L)
                confirmCooldown -= 1
            }
        }
        AlertDialog(
            onDismissRequest = { showZenConfirmDialog = false },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Start 2-Hour Zen Mode?", style = MaterialTheme.typography.headlineSmall, color = P.ink)
            },
            text = {
                Text(
                    text = "All apps, Settings, and Internet will be completely blocked for 2 hours with NO bypass. Only phone calls remain available until the timer ends.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            },
            confirmButton = {
                TextButton(
                    enabled = confirmCooldown == 0,
                    onClick = {
                        showZenConfirmDialog = false
                        onRequestVpnPermission { viewModel.startZenMode2h() }
                    }
                ) {
                    Text(
                        text = if (confirmCooldown > 0) "Start 2h (${confirmCooldown}s)" else "Lock Phone (2h)",
                        color = if (confirmCooldown > 0) P.muted else P.danger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showZenConfirmDialog = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }

    // Full saved Tap-Tap Timer Timeline modal
    if (showTapTimelineDialog) {
        TapTimerTimelineDialog(
            state = state.tapTimerState,
            onToggle = viewModel::toggleTapTimer,
            onEndDay = viewModel::endTapTimerDay,
            onDeleteSegment = viewModel::deleteTapTimerSegment,
            onClearHistory = viewModel::clearTapTimerHistory,
            onDismiss = { showTapTimelineDialog = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalHomeContent(
    state: StudentLauncherUiState,
    timeText: String,
    dateText: String,
    examCountdownText: String?,
    pomodoroCountdownText: String?,
    nowTickMs: Long = System.currentTimeMillis(),
    onClockClick: () -> Unit,
    onGoalClick: () -> Unit,
    onFocusBadgeClick: () -> Unit,
    onStudyClick: () -> Unit,
    onTapTimerToggle: () -> Unit = {},
    onOpenTapTimeline: () -> Unit = {},
    onZenModeClick: () -> Unit = {},
    onPhoneClick: () -> Unit,
    onCameraClick: () -> Unit,
    onOpenDrawer: () -> Unit,
    onAppClick: (LauncherAppItem) -> Unit,
    onAppLongClick: (LauncherAppItem) -> Unit
) {
    val statusLabel = state.activeStatusLabel ?: "FOCUS LOCK"
    val statusActive = state.activeStatusLabel != null

    val studyActionLabel = when (state.pomodoroState.phase) {
        PomodoroPhase.STUDY -> pomodoroCountdownText ?: "Study"
        PomodoroPhase.BREAK -> "Break ${pomodoroCountdownText ?: ""}".trim()
        PomodoroPhase.IDLE -> if (state.quickFocusRemainingMin > 0) "${state.quickFocusRemainingMin}m left" else "Study"
    }
    val studyActionActive = state.pomodoroState.phase != PomodoroPhase.IDLE || state.quickFocusRemainingMin > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    onDragEnd = {
                        if (totalDrag < -90f) {
                            onOpenDrawer()
                        }
                    }
                )
            }
            .padding(horizontal = 28.dp)
            .padding(top = 18.dp, bottom = 22.dp)
    ) {
        // Top whisper bar: live context + streak / dashboard trigger
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(onClick = onFocusBadgeClick)
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (statusActive) P.accent else P.mutedLight)
                )
                Eyebrow(
                    text = statusLabel,
                    color = if (statusActive) P.accentDeep else P.muted
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (state.streakDays > 0) "${state.streakDays}d streak" else "Dashboard",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = P.muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onFocusBadgeClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(34.dp))

        // Crisp minimalist clock, date, exam countdown & today's study total
        Column(
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClockClick
            )
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displayLarge.tabular().copy(
                    fontSize = 64.sp,
                    lineHeight = 66.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-2.6).sp
                ),
                color = P.ink
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = P.muted
                )
                if (examCountdownText != null) {
                    Text(
                        text = examCountdownText,
                        style = MaterialTheme.typography.bodyMedium.tabular().copy(fontWeight = FontWeight.Medium),
                        color = P.accentDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state.todayStudyMinutes > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Today: ${StudentLauncherHelper.formatStudyTotal(state.todayStudyMinutes)} studied",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.accentDeep
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // One-tap 2h Zen Mode + Direct Tap-Tap Timer buttons
        val tapPhase = state.tapTimerState.phase
        val tapClock = TapTimerEngine.formatClockHms(
            TapTimerEngine.liveElapsedSeconds(state.tapTimerState, nowTickMs)
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusChip(
                text = when (tapPhase) {
                    TapTimerPhase.RUNNING -> "Live $tapClock"
                    TapTimerPhase.GAP -> "Gap $tapClock"
                    TapTimerPhase.IDLE -> "Tap Timer"
                },
                selected = tapPhase != TapTimerPhase.IDLE,
                onClick = onTapTimerToggle
            )
            FocusChip(
                text = "Timeline",
                selected = false,
                onClick = onOpenTapTimeline
            )
            FocusChip(
                text = "Zen · 2h",
                selected = true,
                onClick = onZenModeClick
            )
        }

        Spacer(Modifier.weight(1f))

        // Dynamic text-only pinned study apps list (blocked apps vanish automatically & return on unlock)
        if (state.allowlistActive) {
            Eyebrow(
                text = "ALLOWED FOR STUDY",
                color = P.accentDeep
            )
            Spacer(Modifier.height(12.dp))
        }

        Column(
            modifier = Modifier.animateContentSize(animationSpec = tween(220)),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (state.homeApps.isEmpty() && !state.isLoading) {
                Text(
                    text = if (state.hiddenBlockedCount > 0) {
                        "Pinned apps hidden right now — swipe up for study apps"
                    } else {
                        "Swipe up to pin study apps"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = P.mutedLight,
                    modifier = Modifier
                        .clickable(onClick = onOpenDrawer)
                        .padding(vertical = 10.dp)
                )
            } else {
                state.homeApps.forEach { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = { onAppClick(app) },
                                onLongClick = { onAppLongClick(app) }
                            )
                            .padding(vertical = 10.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 25.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = (-0.5).sp
                            ),
                            color = P.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Quiet bottom text bar (zero clutter, essential access always available)
        Hairline()
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            QuietActionText(text = "Phone", onClick = onPhoneClick)
            QuietActionText(text = "Camera", onClick = onCameraClick)
            QuietActionText(
                text = studyActionLabel,
                accent = studyActionActive,
                onClick = onStudyClick
            )
            QuietActionText(text = "Apps ↑", onClick = onOpenDrawer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalDrawerContent(
    state: StudentLauncherUiState,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onAppClick: (LauncherAppItem) -> Unit,
    onAppLongClick: (LauncherAppItem) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    val grouped = remember(state.drawerApps) {
        state.drawerApps.groupBy { item ->
            val first = item.label.firstOrNull()?.uppercaseChar() ?: '#'
            if (first.isLetter()) first.toString() else "#"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(top = 14.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuietActionText(text = "← Home", onClick = {
                keyboardController?.hide()
                onClose()
            })
            Spacer(Modifier.weight(1f))
            QuietActionText(text = "Customize", onClick = onOpenSettings)
        }

        Spacer(Modifier.height(14.dp))

        // Ultra-clean borderless search bar (press Enter to open first visible unblocked match)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(P.canvasAlt, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            if (state.searchQuery.isEmpty()) {
                Text(
                    text = "Search apps…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = P.mutedLight
                )
            }
            BasicTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = P.ink),
                cursorBrush = SolidColor(P.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        val firstMatch = state.drawerApps.firstOrNull { !it.isBlocked }
                        if (firstMatch != null) {
                            keyboardController?.hide()
                            onAppClick(firstMatch)
                        }
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
        ) {
            grouped.forEach { (letter, apps) ->
                item(key = "hdr_$letter") {
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.labelSmall,
                        color = P.accentDeep,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 2.dp)
                    )
                }
                items(apps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {
                                    keyboardController?.hide()
                                    onAppClick(app)
                                },
                                onLongClick = { onAppLongClick(app) }
                            )
                            .padding(vertical = 11.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = if (app.isBlocked) P.mutedLight else P.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        when {
                            app.isBlocked -> Text(
                                text = "locked",
                                style = MaterialTheme.typography.labelSmall,
                                color = P.mutedLight
                            )
                            app.isPinned -> Text(
                                text = "pinned",
                                style = MaterialTheme.typography.labelSmall,
                                color = P.accentDeep
                            )
                        }
                    }
                }
            }

            if (state.drawerApps.isEmpty() && state.queryMatchedHidden) {
                item(key = "hidden_search_notice") {
                    Spacer(Modifier.height(28.dp))
                    Text(
                        text = "Hidden right now — unlocks by location or schedule.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = P.inkSoft
                    )
                    state.unlockHint?.let { hint ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                    }
                }
            } else if (state.drawerApps.isEmpty() && !state.isLoading) {
                item(key = "empty_search") {
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = "No matching apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.muted
                    )
                }
            }

            if (state.hiddenBlockedCount > 0) {
                item(key = "hidden_footer") {
                    Spacer(Modifier.height(18.dp))
                    Hairline()
                    Spacer(Modifier.height(12.dp))
                    val countWord = if (state.hiddenBlockedCount == 1) "1 app hidden" else "${state.hiddenBlockedCount} apps hidden"
                    val hintSuffix = state.unlockHint?.let { " · $it" }.orEmpty()
                    Text(
                        text = "$countWord$hintSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = P.muted,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuietActionText(
    text: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.tabular().copy(
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium
        ),
        color = if (accent) P.accent else P.inkSoft,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
private fun DialogActionRow(
    text: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = if (accent) P.accent else P.ink,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp)
    )
}
