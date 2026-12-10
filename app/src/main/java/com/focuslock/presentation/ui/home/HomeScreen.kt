package com.focuslock.presentation.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald400
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Emerald700
import com.focuslock.presentation.ui.theme.Navy700
import com.focuslock.presentation.ui.theme.Navy950
import com.focuslock.presentation.viewmodel.HomeViewModel
import com.focuslock.util.PermissionUtils

@Composable
fun HomeScreen(
    onAddRule: () -> Unit,
    onOpenRules: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Navy950, Color(0xFF0F1A2E), Navy950)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Focus Lock",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White
            )
            Text(
                text = if (state.isFocusActive) "Focus is active. Distractions are blocked." else "Ready when you are.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Current Streak", style = MaterialTheme.typography.titleMedium, color = Color(0xFFCBD5E1))
                    Spacer(Modifier.height(16.dp))
                    StreakRing(streakDays = state.streakDays)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${state.streakDays} days",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Emerald400,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Consecutive days with blocked attempts logged",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(modifier = Modifier.weight(1f)) {
                    Column {
                        Text("Status", style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(
                                        if (state.isFocusActive) Emerald500 else Color(0xFF64748B),
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (state.isFocusActive) "Active" else "Inactive",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${state.activeRules.size} rule(s) enabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                GlassCard(modifier = Modifier.weight(1f)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Next Unlock", style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.nextUnlockCountdown,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.settings.getUnlockWindowDisplay(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    val context = LocalContext.current
                    val accessibilityOn = PermissionUtils.isAccessibilityEnabled(context)
                    Text("Protection Status", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Accessibility (app blocking): ${if (accessibilityOn) "ON" else "OFF - enable in Settings"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (accessibilityOn) Emerald400 else Color(0xFFFCA5A5)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "VPN / Location / Device Admin: configured in later phases / onboarding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenRules) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Emerald400)
                        Spacer(Modifier.size(8.dp))
                        Text("Active Location Rules", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (state.activeRules.isEmpty()) {
                        Text(
                            "No active rules. Tap + to create your first rule.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8)
                        )
                    } else {
                        state.activeRules.take(3).forEach { rule ->
                            Text(
                                text = "• ${rule.name} (${rule.radiusMeters}m)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                        if (state.activeRules.size > 3) {
                            Text(
                                text = "+${state.activeRules.size - 3} more",
                                style = MaterialTheme.typography.bodySmall,
                                color = Emerald400,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(72.dp))
        }

        FloatingActionButton(
            onClick = onAddRule,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            containerColor = Emerald500,
            contentColor = Navy950
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add rule")
        }
    }
}

@Composable
private fun StreakRing(streakDays: Int, modifier: Modifier = Modifier) {
    val progressTarget = ((streakDays % 30) / 30f).coerceIn(0f, 1f).let { if (streakDays > 0 && it == 0f) 1f else it }
    val progress by animateFloatAsState(targetValue = progressTarget, animationSpec = tween(800), label = "streak")
    Box(modifier = modifier.size(140.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val diameter = size.minDimension - stroke
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            drawArc(
                color = Navy700,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(Emerald700, Emerald500, Emerald400, Emerald700)),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "🔥",
            style = MaterialTheme.typography.headlineMedium
        )
    }
}
