package com.focuslock.presentation.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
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
                .padding(top = 14.dp, bottom = 36.dp)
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

            Spacer(Modifier.height(30.dp))
            Eyebrow(dateLine)
            Spacer(Modifier.height(8.dp))
            Text(
                text = greeting,
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.isFocusActive) {
                    "Quiet mode is active. Stay with what matters."
                } else {
                    "A little less noise. A little more clarity."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = P.muted,
                modifier = Modifier.fillMaxWidth(0.88f)
            )

            Spacer(Modifier.height(22.dp))
            StreakHero(
                streakDays = state.streakDays,
                isFocusActive = state.isFocusActive
            )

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

            Spacer(Modifier.height(28.dp))
            SectionHeading(
                title = "Your places",
                index = "01",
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
                FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(P.accentSoft, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Place,
                                contentDescription = null,
                                tint = P.accentDeep,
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
                                text = "Add your first place where focus takes over.",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }
                }
            } else {
                RulesPreview(
                    rules = state.activeRules.take(3),
                    onOpenRules = onOpenRules
                )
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
                color = P.muted.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StreakHero(
    streakDays: Int,
    isFocusActive: Boolean
) {
    val progress = when {
        streakDays <= 0 -> 0f
        streakDays % 30 == 0 -> 1f
        else -> (streakDays % 30) / 30f
    }
    InkCard(cornerRadius = 28.dp, contentPadding = 22.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Eyebrow("Current streak", color = P.heroMuted)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(if (isFocusActive) P.accent else P.heroMuted, CircleShape)
                )
                Text(
                    text = if (isFocusActive) "PROTECTED" else "STANDBY",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = if (isFocusActive) P.accent else P.heroMuted
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$streakDays",
                        style = MaterialTheme.typography.displayLarge
                            .tabular()
                            .copy(fontSize = 72.sp, lineHeight = 68.sp),
                        color = P.onHero
                    )
                    Text(
                        text = if (streakDays == 1) "day" else "days",
                        style = MaterialTheme.typography.titleSmall,
                        color = P.heroMuted,
                        modifier = Modifier.padding(start = 9.dp, bottom = 10.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (streakDays <= 0) {
                        "Today can be day one. Start small."
                    } else {
                        "Noise kept out for $streakDays ${if (streakDays == 1) "day" else "days"} straight."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.heroMuted,
                    modifier = Modifier.fillMaxWidth(0.95f)
                )
            }
            Spacer(Modifier.width(12.dp))
            StreakRing(progress = progress)
        }
    }
}

@Composable
private fun StreakRing(progress: Float) {
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(850),
        label = "streakRing"
    )
    val trackColor = P.onHero.copy(alpha = 0.14f)
    val accentColor = P.accent
    Box(
        modifier = Modifier.size(86.dp),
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
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "30D",
                style = MaterialTheme.typography.labelSmall.tabular().copy(letterSpacing = 0.8.sp),
                color = P.heroMuted
            )
        }
    }
}

@Composable
private fun QuickMetricCard(
    title: String,
    value: String,
    caption: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    FocusCard(
        modifier = modifier.height(136.dp),
        cornerRadius = 24.dp,
        contentPadding = 16.dp
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(P.canvasAlt, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = P.ink,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Eyebrow(title, color = P.muted)
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = P.ink,
            maxLines = 1
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall.tabular(),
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
    val container = if (!accessibilityOn) P.dangerSoft else P.accentSoft
    val borderColor = if (!accessibilityOn) P.danger.copy(alpha = 0.25f) else P.accentDeep.copy(alpha = 0.14f)
    val title = when {
        !accessibilityOn -> "Protection needs a tap"
        hasRules -> "Protection is active"
        else -> "Ready for your first rule"
    }
    val body = when {
        !accessibilityOn -> "Accessibility is off. Enable it so blocked apps stay locked."
        hasRules -> "App blocking is live and watching your places quietly."
        else -> "Blocking is ready. Add a place to put it to work."
    }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = container,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(P.hero, RoundedCornerShape(13.dp))
                    .border(1.dp, P.heroLine, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (accessibilityOn) P.accent else P.onHero,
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
                    color = P.inkSoft
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = "Open settings",
                tint = P.inkSoft
            )
        }
    }
}

@Composable
private fun RulesPreview(rules: List<Rule>, onOpenRules: () -> Unit) {
    FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
        rules.forEachIndexed { index, rule ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenRules)
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Text(
                    text = (index + 1).toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = P.mutedLight
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = P.ink,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append("${rule.radiusMeters} m")
                            if (rule.blockedAppPackages.isNotEmpty()) {
                                append("  ·  ${rule.blockedAppPackages.size} apps")
                            }
                            append("  ·  ${rule.schedule.getDisplayString()}")
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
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
                        tint = P.hero,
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
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Manage all rules",
                style = MaterialTheme.typography.labelMedium,
                color = P.inkSoft,
                fontWeight = FontWeight.SemiBold,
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
