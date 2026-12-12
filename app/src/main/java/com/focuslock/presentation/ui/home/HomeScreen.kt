package com.focuslock.presentation.ui.home

import com.focuslock.presentation.ui.theme.P
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.Rule
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.components.StatusPill
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.dangerSoft
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.inkSoft
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
import com.focuslock.presentation.viewmodel.HomeViewModel
import com.focuslock.util.PermissionUtils
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    onAddRule: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityOn by remember {
        mutableStateOf(PermissionUtils.isAccessibilityEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = PermissionUtils.isAccessibilityEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning."
            in 12..16 -> "Good afternoon."
            else -> "Good evening."
        }
    }
    val dateLine = remember {
        java.time.LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEE · d MMM", Locale.ENGLISH))
            .uppercase(Locale.ENGLISH)
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BrandMark()
                StatusPill(
                    text = if (state.isFocusActive) "Focus on" else "Ready",
                    active = state.isFocusActive
                )
            }

            Spacer(Modifier.height(36.dp))
            Eyebrow(dateLine)
            Spacer(Modifier.height(10.dp))
            Text(
                text = greeting,
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.isFocusActive) {
                    "Quiet mode is on. Keep the good work close."
                } else {
                    "A little less noise. A little more you."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = P.muted,
                modifier = Modifier.fillMaxWidth(0.82f)
            )

            Spacer(Modifier.height(26.dp))
            StreakHero(streakDays = state.streakDays)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickMetricCard(
                    title = "Next unlock",
                    value = state.nextUnlockCountdown,
                    caption = state.settings.getUnlockWindowDisplay(),
                    icon = Icons.Rounded.Schedule,
                    modifier = Modifier.weight(1f)
                )
                QuickMetricCard(
                    title = "Your rules",
                    value = "${state.activeRules.size}",
                    caption = if (state.activeRules.size == 1) "enabled place" else "enabled places",
                    icon = Icons.Rounded.Place,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))
            ProtectionStrip(
                accessibilityOn = accessibilityOn,
                hasRules = state.activeRules.isNotEmpty(),
                onClick = onOpenSettings
            )

            Spacer(Modifier.height(30.dp))
            SectionHeading(
                title = "Your places",
                action = {
                    CompactButton(
                        text = "New",
                        onClick = onAddRule,
                        icon = Icons.Rounded.Add,
                        dark = true
                    )
                }
            )
            Spacer(Modifier.height(12.dp))

            if (state.activeRules.isEmpty()) {
                FocusCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(P.accentSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Place,
                                contentDescription = null,
                                tint = P.ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No places yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = P.ink
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Add the first place where focus should take over.",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }
                }
            } else {
                RulesPreview(rules = state.activeRules.take(3), onOpenRules = onOpenRules)
            }

            Spacer(Modifier.height(18.dp))
            FocusButton(
                text = "Create a focus place",
                onClick = onAddRule,
                leadingIcon = Icons.Rounded.Add
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = "ON-DEVICE  ·  NO ACCOUNT  ·  NO TRACKING",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                color = P.muted.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StreakHero(streakDays: Int) {
    val progress = when {
        streakDays <= 0 -> 0f
        streakDays % 30 == 0 -> 1f
        else -> (streakDays % 30) / 30f
    }
    InkCard(cornerRadius = 32.dp, contentPadding = 20.dp) {
        Eyebrow("Current streak", color = P.canvas.copy(alpha = 0.55f))
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$streakDays",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp, lineHeight = 72.sp),
                        color = P.canvas
                    )
                    Text(
                        text = if (streakDays == 1) "day" else "days",
                        style = MaterialTheme.typography.titleSmall,
                        color = P.canvas.copy(alpha = 0.6f),
                        modifier = Modifier.padding(start = 9.dp, bottom = 10.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (streakDays <= 0) {
                        "Today can be day one. Start small."
                    } else {
                        "You've kept the noise out for $streakDays ${if (streakDays == 1) "day" else "days"} straight."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.canvas.copy(alpha = 0.64f),
                    modifier = Modifier.fillMaxWidth(0.95f)
                )
            }
            StreakRing(progress = progress)
        }
    }
}

@Composable
private fun StreakRing(progress: Float) {
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(900),
        label = "streakRing"
    )
    val trackColor = P.canvas.copy(alpha = 0.15f)
    val accentColor = P.accent
    Box(
        modifier = Modifier.size(88.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = P.accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "30D",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                color = P.canvas.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun QuickMetricCard(
    title: String,
    value: String,
    caption: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    FocusCard(
        modifier = modifier.height(139.dp),
        cornerRadius = 24.dp,
        contentPadding = 16.dp
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = P.ink,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.weight(1f))
        Eyebrow(title, color = P.muted)
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = P.ink,
            fontWeight = FontWeight.Normal
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            maxLines = 1
        )
    }
}

@Composable
private fun ProtectionStrip(
    accessibilityOn: Boolean,
    hasRules: Boolean,
    onClick: () -> Unit
) {
    val container = when {
        !accessibilityOn -> P.dangerSoft
        else -> P.accentSoft
    }
    val title = when {
        !accessibilityOn -> "Protection needs a tap"
        hasRules -> "Protection is on"
        else -> "Ready for your first rule"
    }
    val body = when {
        !accessibilityOn -> "Accessibility is off. Turn it on so blocked apps can't open."
        hasRules -> "App blocking is live. Your places are being watched quietly."
        else -> "Blocking works. Add a place to put it to work."
    }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        color = container,
        border = if (accessibilityOn) null else androidx.compose.foundation.BorderStroke(1.dp, P.line)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(P.ink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (accessibilityOn) P.accent else P.canvas,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = P.ink,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = P.ink.copy(alpha = 0.62f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = "Open settings",
                tint = P.ink.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
private fun RulesPreview(rules: List<Rule>, onOpenRules: () -> Unit) {
    FocusCard(cornerRadius = 26.dp, contentPadding = 0.dp) {
        rules.forEachIndexed { index, rule ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenRules)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Text(
                    text = (index + 1).toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall,
                    color = P.muted
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = P.ink,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = buildString {
                            append("${rule.radiusMeters} m")
                            if (rule.blockedAppPackages.isNotEmpty()) {
                                append("  ·  ${rule.blockedAppPackages.size} apps")
                            }
                            append("  ·  ${rule.schedule.getDisplayString()}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = P.muted,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(P.accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = P.ink,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            if (index != rules.lastIndex) {
                Hairline(modifier = Modifier.padding(horizontal = 18.dp))
            }
        }
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenRules)
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Manage all rules",
                style = MaterialTheme.typography.labelMedium,
                color = P.inkSoft,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = P.muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
