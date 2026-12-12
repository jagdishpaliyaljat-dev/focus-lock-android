package com.focuslock.presentation.ui.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.theme.P
import kotlinx.coroutines.delay

private data class Motivation(val quote: String, val author: String)

private val motivations = listOf(
    Motivation("Discipline is choosing between what you want now and what you want most.", "Abraham Lincoln"),
    Motivation("The secret of your future is hidden in your daily routine.", "Mike Murdock"),
    Motivation("Focus is the art of knowing what to ignore.", "James Clear"),
    Motivation("Small disciplines repeated every day lead to great achievements.", "John C. Maxwell"),
    Motivation("You don’t have to control your thoughts. You just have to stop letting them control you.", "Dan Millman"),
    Motivation("One hour of focused work can change the direction of your day.", "Focus Lock")
)

@Composable
fun LockScreen(
    reason: String = "This app is blocked by your focus rule.",
    streakDays: Int = 0,
    nextUnlock: String = "20:00 - 20:30",
    onGoBack: () -> Unit = {},
    onEmergencyUnlock: () -> Unit = {}
) {
    val infinite = rememberInfiniteTransition(label = "lockAmbient")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )
    val ringSweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringSweep"
    )

    var appeared by remember { mutableStateOf(false) }
    val contentAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(700),
        label = "contentAlpha"
    )
    val contentScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.96f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "contentScale"
    )
    LaunchedEffect(Unit) { appeared = true }

    var quoteIndex by remember { mutableIntStateOf((streakDays + nextUnlock.length) % motivations.size) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            quoteIndex = (quoteIndex + 1) % motivations.size
        }
    }

    val bg = P.hero
    val accent = P.accent
    val onDark = P.onHero
    val onDarkMuted = P.onHero.copy(alpha = 0.66f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        // Ambient animated background
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.width * (0.72f * pulse)
                ),
                radius = size.width * (0.72f * pulse),
                center = Offset(size.width * 0.5f, size.height * 0.24f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(onDark.copy(alpha = 0.05f), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.85f),
                    radius = size.width * 0.55f
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.15f, size.height * 0.85f)
            )
            // Slow rotating arc
            val arcRadius = size.width * 0.34f
            val center = Offset(size.width * 0.5f, size.height * 0.24f)
            drawCircle(
                color = onDark.copy(alpha = 0.08f),
                radius = arcRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = onDark.copy(alpha = 0.04f),
                radius = arcRadius * 1.45f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawArc(
                color = accent.copy(alpha = 0.55f),
                startAngle = ringSweep - 90f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                size = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = onDark.copy(alpha = 0.12f),
                startAngle = ringSweep + 130f,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = Offset(center.x - arcRadius * 1.45f, center.y - arcRadius * 1.45f),
                size = androidx.compose.ui.geometry.Size(arcRadius * 2.9f, arcRadius * 2.9f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 18.dp, bottom = 14.dp)
                .alpha(contentAlpha)
                .scale(contentScale),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Eyebrow("Focus Lock", color = onDark.copy(alpha = 0.45f))

            Spacer(Modifier.height(28.dp))

            // Animated lock emblem
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size((112 * pulse).dp)
                        .background(accent.copy(alpha = 0.10f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .background(accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = P.hero,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            Text(
                text = "THIS APP IS LOCKED",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                color = accent
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Not\nright now.",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 58.sp,
                    lineHeight = 56.sp
                ),
                color = onDark,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyLarge,
                color = onDarkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Spacer(Modifier.height(24.dp))

            // Quote card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = onDark.copy(alpha = 0.06f),
                border = androidx.compose.foundation.BorderStroke(1.dp, onDark.copy(alpha = 0.10f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(2.dp)
                                .background(accent, RoundedCornerShape(999.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "MOTIVATION",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                            color = onDark.copy(alpha = 0.45f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    AnimatedContent(
                        targetState = quoteIndex,
                        transitionSpec = {
                            (fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 4 }) togetherWith
                                (fadeOut(tween(250)) + slideOutVertically(tween(250)) { -it / 4 })
                        },
                        label = "quote"
                    ) { index ->
                        val item = motivations[index % motivations.size]
                        Column {
                            Text(
                                text = "“${item.quote}”",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 30.sp
                                ),
                                color = onDark.copy(alpha = 0.92f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "— ${item.author}",
                                style = MaterialTheme.typography.bodySmall,
                                color = accent.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LockStatCard(
                    label = "Your streak",
                    value = "$streakDays",
                    suffix = if (streakDays == 1) "day" else "days",
                    modifier = Modifier.weight(1f)
                )
                LockStatCard(
                    label = "Next unlock",
                    value = nextUnlock,
                    suffix = "",
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Schedule
                )
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = "Take a breath. Your focus is worth protecting.",
                style = MaterialTheme.typography.bodyMedium,
                color = onDark.copy(alpha = 0.52f),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            FocusButton(
                text = "Go back to focus",
                onClick = onGoBack,
                variant = FocusButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onEmergencyUnlock) {
                Text(
                    text = "Emergency unlock",
                    style = MaterialTheme.typography.labelLarge,
                    color = P.danger.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun LockStatCard(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val onDark = P.onHero
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = onDark.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, onDark.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                color = onDark.copy(alpha = 0.42f)
            )
            Spacer(Modifier.height(8.dp))
            if (icon != null && suffix.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = P.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        color = onDark,
                        maxLines = 1
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.headlineMedium,
                        color = P.accent
                    )
                    if (suffix.isNotBlank()) {
                        Text(
                            text = " $suffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = onDark.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
