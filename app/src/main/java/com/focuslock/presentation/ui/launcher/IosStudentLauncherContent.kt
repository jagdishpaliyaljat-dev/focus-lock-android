package com.focuslock.presentation.ui.launcher

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.StudentLauncherUiState
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.TapTimerEngine
import com.focuslock.service.study.TapTimerPhase

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosHomeContent(
    state: StudentLauncherUiState,
    palette: IosLauncherPalette,
    timeText: String,
    dateText: String,
    examDaysLeft: Long?,
    pomodoroCountdownText: String?,
    nowTickMs: Long = System.currentTimeMillis(),
    onClockClick: () -> Unit,
    onIslandClick: () -> Unit,
    onExamClick: () -> Unit,
    onGoalClick: () -> Unit,
    onStudyClick: () -> Unit,
    onTapTimerToggle: () -> Unit = {},
    onOpenTapTimeline: () -> Unit = {},
    onZenModeClick: () -> Unit = {},
    onPhoneClick: () -> Unit,
    onCameraClick: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onAppClick: (LauncherAppItem) -> Unit,
    onAppLongClick: (LauncherAppItem) -> Unit
) {
    val active = state.activeStatusLabel != null
    val islandLabel = when (state.pomodoroState.phase) {
        PomodoroPhase.STUDY -> "${state.pomodoroState.subject} · ${pomodoroCountdownText ?: ""}".trim()
        PomodoroPhase.BREAK -> "Break · ${pomodoroCountdownText ?: ""}".trim()
        PomodoroPhase.IDLE -> state.activeStatusLabel ?: "Focus Lock"
    }
    val islandTrailing = when {
        state.hiddenBlockedCount > 0 -> "${state.hiddenBlockedCount} hidden"
        state.streakDays > 0 -> "${state.streakDays}d"
        else -> null
    }
    val studyDockBadge = when (state.pomodoroState.phase) {
        PomodoroPhase.STUDY, PomodoroPhase.BREAK -> pomodoroCountdownText?.substringBefore(":")
        PomodoroPhase.IDLE -> if (state.quickFocusRemainingMin > 0) "${state.quickFocusRemainingMin}m" else null
    }
    val studyActive = state.pomodoroState.phase != PomodoroPhase.IDLE || state.quickFocusRemainingMin > 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    onDragEnd = {
                        if (totalDrag < -80f) onOpenDrawer()
                    }
                )
            }
    ) {
        // Subtle ambient iOS mesh glow orb behind glass widgets
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.TopEnd)
                .offset(x = 80.dp, y = (-20).dp)
                .background(
                    Brush.radialGradient(listOf(palette.bgGlow.copy(alpha = 0.65f), Color.Transparent)),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Dynamic Island live focus pill + discreet Customize trigger
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    DynamicIslandPill(
                        label = islandLabel,
                        active = active || studyActive,
                        palette = palette,
                        trailingText = islandTrailing,
                        onClick = onIslandClick
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Customize launcher",
                    tint = palette.muted,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings)
                        .padding(7.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            // 2. Clean iOS-style clock + date
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClockClick
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = palette.inkSecondary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayLarge.tabular().copy(
                        fontSize = 68.sp,
                        lineHeight = 70.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-2.4).sp
                    ),
                    color = palette.ink
                )
            }

            Spacer(Modifier.height(18.dp))

            // 3. 2-Column iOS Frosted Glass Study Widgets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosGlassCard(
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    cornerRadius = 24.dp,
                    contentPadding = 15.dp,
                    onClick = onExamClick
                ) {
                    Text(
                        text = "EXAM COUNTDOWN",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = palette.muted,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            examDaysLeft == null -> "Set"
                            examDaysLeft > 0L -> "$examDaysLeft"
                            examDaysLeft == 0L -> "Today"
                            else -> "Done"
                        },
                        style = MaterialTheme.typography.displaySmall.tabular().copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.ink,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            examDaysLeft == null -> "Tap to add exam"
                            examDaysLeft == 1L -> "day to ${state.prefs.examName.ifBlank { "Exam" }}"
                            examDaysLeft > 1L -> "days to ${state.prefs.examName.ifBlank { "Exam" }}"
                            else -> state.prefs.examName.ifBlank { "Exam" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val tapPhase = state.tapTimerState.phase
                val tapElapsedSec = TapTimerEngine.liveElapsedSeconds(state.tapTimerState, nowTickMs)
                val tapClockText = TapTimerEngine.formatClockHms(tapElapsedSec)
                val tapAccent = when (tapPhase) {
                    TapTimerPhase.RUNNING -> palette.accent
                    TapTimerPhase.GAP -> Color(0xFFD9822B)
                    TapTimerPhase.IDLE -> palette.muted
                }
                val tapCardShape = RoundedCornerShape(24.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tapCardShape)
                        .background(palette.glassFill)
                        .border(
                            BorderStroke(
                                if (tapPhase == TapTimerPhase.IDLE) 0.75.dp else 1.25.dp,
                                if (tapPhase == TapTimerPhase.IDLE) palette.glassBorder else tapAccent.copy(alpha = 0.55f)
                            ),
                            tapCardShape
                        )
                        .combinedClickable(
                            onClick = onTapTimerToggle,
                            onLongClick = onOpenTapTimeline
                        )
                        .padding(15.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (tapPhase != TapTimerPhase.IDLE) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tapAccent)
                                    )
                                }
                                Text(
                                    text = when (tapPhase) {
                                        TapTimerPhase.RUNNING -> "LIVE"
                                        TapTimerPhase.GAP -> "GAP"
                                        TapTimerPhase.IDLE -> "TODAY"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                    color = tapAccent,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "Timeline",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenTapTimeline)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = when (tapPhase) {
                                TapTimerPhase.RUNNING -> tapClockText
                                TapTimerPhase.GAP -> tapClockText
                                TapTimerPhase.IDLE -> StudentLauncherHelper.formatStudyTotal(state.todayStudyMinutes)
                            },
                            style = MaterialTheme.typography.displaySmall.tabular().copy(
                                fontSize = if (tapPhase != TapTimerPhase.IDLE && tapClockText.length > 5) 24.sp else 30.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (tapPhase == TapTimerPhase.GAP) tapAccent else palette.ink,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = when (tapPhase) {
                                TapTimerPhase.RUNNING -> "Tap to stop · gap starts"
                                TapTimerPhase.GAP -> "Tap to start next"
                                TapTimerPhase.IDLE -> if (state.streakDays > 0) {
                                    "${state.streakDays}d · Tap to start"
                                } else {
                                    "Tap to start timer"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = palette.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3b. One-Tap Zen Mode (2h complete block, no bypass, only calls)
            IosGlassCard(
                palette = palette,
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = 14.dp,
                onClick = onZenModeClick
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Zen Mode · 2h",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.ink
                        )
                        Text(
                            text = "Complete block · No bypass · Calls only",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = palette.accent
                    ) {
                        Text(
                            text = "START",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp
                            ),
                            color = if (palette.isDark) Color(0xFF061510) else Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 4. Dynamic 4-Column iOS Squircle App Grid (blocked apps vanish automatically & return on unlock)
            if (state.allowlistActive) {
                Text(
                    text = "ALLOWED FOR STUDY",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                    color = palette.accent,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = tween(220)),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.homeApps.isEmpty() && !state.isLoading) {
                    IosGlassCard(
                        palette = palette,
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = 18.dp,
                        onClick = onOpenDrawer
                    ) {
                        Text(
                            text = if (state.hiddenBlockedCount > 0) {
                                "Pinned apps are hidden while focusing"
                            } else {
                                "Pin your study apps here"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Tap Search or swipe up to open App Library.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                } else {
                    state.homeApps.chunked(4).forEach { rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowApps.forEach { app ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            onClick = { onAppClick(app) },
                                            onLongClick = { onAppLongClick(app) }
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    IosSquircleAppIcon(
                                        packageName = app.packageName,
                                        label = app.label,
                                        palette = palette,
                                        monochrome = state.prefs.monochromeIcons,
                                        size = 58.dp,
                                        cornerRadius = 16.dp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            repeat((4 - rowApps.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // 6. iOS Spotlight Search Pill
            IosSpotlightPill(
                text = if (state.hiddenBlockedCount > 0) "Search · ${state.hiddenBlockedCount} hidden" else "Search",
                icon = Icons.Rounded.Search,
                palette = palette,
                onClick = onOpenDrawer
            )

            Spacer(Modifier.height(14.dp))

            // 7. Frosted Glass Dock
            IosGlassDock(palette = palette) {
                IosDockActionIcon(
                    icon = Icons.Rounded.Phone,
                    contentDescription = "Phone",
                    palette = palette,
                    onClick = onPhoneClick
                )
                IosDockActionIcon(
                    icon = Icons.Rounded.CameraAlt,
                    contentDescription = "Camera",
                    palette = palette,
                    onClick = onCameraClick
                )
                IosDockActionIcon(
                    icon = Icons.Rounded.Timer,
                    contentDescription = "Study timer",
                    palette = palette,
                    highlighted = studyActive,
                    badgeText = studyDockBadge,
                    onClick = onStudyClick
                )
                IosDockActionIcon(
                    icon = Icons.Rounded.Apps,
                    contentDescription = "App Library",
                    palette = palette,
                    onClick = onOpenDrawer
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosAppLibraryContent(
    state: StudentLauncherUiState,
    palette: IosLauncherPalette,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onAppClick: (LauncherAppItem) -> Unit,
    onAppLongClick: (LauncherAppItem) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp)
    ) {
        // Spotlight header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(palette.glassFillStrong)
                    .border(BorderStroke(0.75.dp, palette.glassBorder), RoundedCornerShape(15.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "App Library",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.muted
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.ink),
                        cursorBrush = SolidColor(palette.accent),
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
                if (state.searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = palette.muted,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable { onQueryChange("") }
                    )
                }
            }

            Surface(
                onClick = {
                    keyboardController?.hide()
                    onClose()
                },
                shape = CircleShape,
                color = palette.glassFillStrong,
                border = BorderStroke(0.75.dp, palette.glassBorder)
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.ink,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.searchQuery.isBlank()) "ALL AVAILABLE APPS" else "RESULTS",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                color = palette.muted,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Customize",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.drawerApps, key = { it.packageName }) { app ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = {
                                keyboardController?.hide()
                                onAppClick(app)
                            },
                            onLongClick = { onAppLongClick(app) }
                        )
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IosSquircleAppIcon(
                        packageName = app.packageName,
                        label = app.label,
                        palette = palette,
                        monochrome = state.prefs.monochromeIcons,
                        size = 56.dp,
                        cornerRadius = 15.dp
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (app.isPinned) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (app.isBlocked) palette.muted else palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (state.drawerApps.isEmpty() && state.queryMatchedHidden) {
                item(span = { GridItemSpan(4) }, key = "hidden_notice") {
                    IosGlassCard(
                        palette = palette,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        cornerRadius = 22.dp,
                        contentPadding = 18.dp
                    ) {
                        Text(
                            text = "Hidden right now — unlocks by location or schedule.",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        state.unlockHint?.let { hint ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                    }
                }
            } else if (state.drawerApps.isEmpty() && !state.isLoading) {
                item(span = { GridItemSpan(4) }, key = "empty_state") {
                    Text(
                        text = "No matching apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 36.dp)
                    )
                }
            }

            if (state.hiddenBlockedCount > 0) {
                item(span = { GridItemSpan(4) }, key = "hidden_footer") {
                    val countWord = if (state.hiddenBlockedCount == 1) "1 app hidden" else "${state.hiddenBlockedCount} apps hidden"
                    val hintSuffix = state.unlockHint?.let { " · $it" }.orEmpty()
                    Surface(
                        shape = CircleShape,
                        color = palette.glassFill,
                        border = BorderStroke(0.75.dp, palette.glassBorder),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = "$countWord$hintSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStudyRing(
    progress: Float,
    trackColor: Color,
    accentColor: Color
) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = 2.5.dp.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = stroke)
        )
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset.Zero,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}
