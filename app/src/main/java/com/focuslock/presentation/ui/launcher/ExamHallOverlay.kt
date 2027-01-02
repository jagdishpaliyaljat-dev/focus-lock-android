package com.focuslock.presentation.ui.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.MockTestCompletionSummary
import com.focuslock.service.study.MockTestEngine
import com.focuslock.service.study.MockTestState
import kotlinx.coroutines.delay

/**
 * Full-screen OLED desk-friendly Exam Hall Mode overlay shown while a Mock Test is running.
 * Blocks back navigation, displays a large tabular HH:MM:SS timer with smooth progress arc,
 * keeps emergency dialer / optional calculator one tap away, and requires a deliberate
 * 5-second cooldown before allowing an early exit.
 */
@Composable
fun ExamHallOverlay(
    state: MockTestState,
    nowTickMs: Long,
    onEmergencyDial: () -> Unit,
    onOpenCalculator: () -> Unit,
    onExitAttempt: () -> Unit,
    onSubmitEarly: () -> Unit
) {
    val bg = Color(0xFF06080B)
    val surface = Color(0xFF12161D)
    val ink = Color(0xFFF3F6FA)
    val muted = Color(0xFF8B95A5)
    val accent = Color(0xFF56C29E)
    val warn = Color(0xFFE8A44A)
    val danger = Color(0xFFF07A65)

    val isZenMode = state.noBypass
    val remainingSec = MockTestEngine.remainingSeconds(state, nowTickMs)
    val progress = MockTestEngine.progressFraction(state, nowTickMs)
    val countdownText = MockTestEngine.formatCountdownHms(remainingSec)
    val elapsedMins = MockTestEngine.elapsedMinutes(state, nowTickMs)

    var showBackNotice by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var exitCooldown by remember { mutableIntStateOf(5) }

    BackHandler {
        onExitAttempt()
        showBackNotice = true
    }

    LaunchedEffect(showBackNotice) {
        if (showBackNotice) {
            delay(2_600L)
            showBackNotice = false
        }
    }

    LaunchedEffect(showExitDialog) {
        if (showExitDialog) {
            exitCooldown = 5
            while (exitCooldown > 0) {
                delay(1_000L)
                exitCooldown -= 1
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top eyebrow badge
            Surface(
                shape = CircleShape,
                color = surface,
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Text(
                    text = if (isZenMode) "ZEN MODE · NO BYPASS" else "EXAM HALL MODE · ACTIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = if (isZenMode) "Zen Mode" else state.examLabel,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ink,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isZenMode) {
                    "Complete block · Only calls available · $elapsedMins min elapsed"
                } else {
                    "${StudentLauncherHelper.formatStudyTotal(state.durationMinutes)} paper · $elapsedMins min elapsed"
                },
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = muted
            )

            Spacer(Modifier.weight(1f))

            // Large Circular Exam Timer
            Box(
                modifier = Modifier.size(264.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    val diameter = size.minDimension - stroke
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)
                    drawArc(
                        color = Color.White.copy(alpha = 0.08f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = if (remainingSec <= 600) warn else accent,
                        startAngle = -90f,
                        sweepAngle = 360f * (1f - progress).coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.displayMedium.tabular().copy(
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.0).sp
                        ),
                        color = ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (remainingSec <= 600) "Final 10 minutes" else "Time remaining",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (remainingSec <= 600) warn else muted
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Status Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.forceOffline) {
                    ExamHallStatusChip(
                        icon = Icons.Rounded.CloudOff,
                        text = "Offline",
                        tint = accent,
                        bg = surface
                    )
                }
                if (state.strictDnd) {
                    ExamHallStatusChip(
                        icon = Icons.Rounded.NotificationsOff,
                        text = "DND On",
                        tint = accent,
                        bg = surface
                    )
                }
                if (state.exitAttempts > 0) {
                    ExamHallStatusChip(
                        icon = null,
                        text = "${state.exitAttempts} exit ${if (state.exitAttempts == 1) "try" else "tries"}",
                        tint = warn,
                        bg = surface
                    )
                }
            }

            if (showBackNotice) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isZenMode) {
                        "Zen Mode cannot be bypassed. Only phone calls are available."
                    } else {
                        "Stay seated — use Submit Paper below if you must finish early."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = warn,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(22.dp))

            // Essential Desk Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onEmergencyDial,
                    shape = RoundedCornerShape(16.dp),
                    color = surface,
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 13.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isZenMode) "Phone Calls" else "Emergency",
                            style = MaterialTheme.typography.labelLarge,
                            color = ink
                        )
                    }
                }
                if (!isZenMode && state.allowCalculator) {
                    Surface(
                        onClick = onOpenCalculator,
                        shape = RoundedCornerShape(16.dp),
                        color = surface,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Calculator",
                                style = MaterialTheme.typography.labelLarge,
                                color = ink
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (isZenMode) {
                Text(
                    text = "Locked until timer ends · No bypass",
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                // Deliberate exit trigger (Exam Hall only — never shown in Zen Mode)
                TextButton(
                    onClick = {
                        onExitAttempt()
                        showExitDialog = true
                    }
                ) {
                    Text(
                        text = "Submit & Leave Exam Hall",
                        style = MaterialTheme.typography.labelLarge,
                        color = danger.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }

    if (!isZenMode && showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = Color(0xFF171C24),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Leave Exam Hall early?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ink
                )
            },
            text = {
                Text(
                    text = "You still have $countdownText left. Exiting now will log $elapsedMins minutes as your mock session and record this exit attempt.",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = muted
                )
            },
            confirmButton = {
                TextButton(
                    enabled = exitCooldown == 0,
                    onClick = {
                        showExitDialog = false
                        onSubmitEarly()
                    }
                ) {
                    Text(
                        text = if (exitCooldown > 0) "Submit (${exitCooldown}s)" else "Submit & Exit",
                        color = if (exitCooldown > 0) muted else danger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("Keep Writing", color = accent, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
fun MockTestSummaryDialog(
    summary: MockTestCompletionSummary,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (summary.completedNaturally) "Paper Complete" else "Mock Session Logged",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = summary.examLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Time seated: ${StudentLauncherHelper.formatStudyTotal(summary.minutesSeated)}",
                    style = MaterialTheme.typography.bodyMedium.tabular()
                )
                Text(
                    text = if (summary.exitAttempts == 0) {
                        "Focus discipline: 0 exit attempts."
                    } else {
                        "Exit attempts recorded: ${summary.exitAttempts}"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun ExamHallStatusChip(
    icon: ImageVector?,
    text: String,
    tint: Color,
    bg: Color
) {
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                color = tint
            )
        }
    }
}
