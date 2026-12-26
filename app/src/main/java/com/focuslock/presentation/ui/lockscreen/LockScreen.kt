package com.focuslock.presentation.ui.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.ConcentricAura
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.theme.FrauncesFamily
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import kotlinx.coroutines.delay

private data class Motivation(val quote: String, val author: String)

private val motivations = listOf(
    Motivation("Discipline is choosing between what you want now and what you want most.", "Abraham Lincoln"),
    Motivation("The secret of your future is hidden in your daily routine.", "Mike Murdock"),
    Motivation("Focus is the art of knowing what to ignore.", "James Clear"),
    Motivation("Small disciplines repeated every day lead to great achievements.", "John C. Maxwell"),
    Motivation("One hour of focused work can change the direction of your day.", "Focus Lock")
)

/**
 * Serene Alabaster Studio light lock sanctuary. Zero dark clutter, delicate breathing
 * concentric hairline rings, Fraunces editorial typography, and NO emergency bypass.
 */
@Composable
fun LockScreen(
    reason: String = "This app is blocked by your focus rule.",
    streakDays: Int = 0,
    nextUnlock: String = "20:00 - 20:30",
    onGoBack: () -> Unit = {}
) {
    val infinite = rememberInfiniteTransition(label = "lockPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2800, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "pulse"
    )
    var quoteIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(6500L)
            quoteIndex = (quoteIndex + 1) % motivations.size
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(P.hero)
    ) {
        ConcentricAura(
            color = P.heroLine,
            rings = 4,
            baseRadiusFraction = 0.24f,
            stepFraction = 0.14f,
            strokeWidth = 0.75.dp
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = P.accentSoft,
                border = BorderStroke(0.75.dp, P.accent.copy(alpha = 0.14f)),
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(P.signal)
                    )
                    Eyebrow("Focus active", color = P.accentDeep)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .background(P.accentSoft.copy(alpha = 0.75f))
                        .border(0.75.dp, P.accent.copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(P.heroSurface)
                            .border(0.75.dp, P.heroLine, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = P.heroAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "Stay with what\nmatters.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 34.sp,
                        lineHeight = 38.sp
                    ),
                    color = P.onHero,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.heroMuted,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))
                InkCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("STREAK", style = MaterialTheme.typography.labelSmall, color = P.heroMuted)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "${streakDays}d",
                                style = MaterialTheme.typography.headlineSmall.tabular().copy(fontFamily = FrauncesFamily),
                                color = P.heroAccent
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 0.75.dp, height = 40.dp)
                                .background(P.heroLine)
                                .align(Alignment.CenterVertically)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("NEXT UNLOCK", style = MaterialTheme.typography.labelSmall, color = P.heroMuted)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = nextUnlock,
                                style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                                color = P.onHero
                            )
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))
                AnimatedContent(
                    targetState = motivations[quoteIndex],
                    transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) },
                    label = "quote"
                ) { item ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "“${item.quote}”",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FrauncesFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = 16.sp,
                                lineHeight = 23.sp
                            ),
                            color = P.inkSoft,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.author.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = P.mutedLight
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FocusButton(
                    text = "Go back to focus",
                    onClick = onGoBack,
                    variant = FocusButtonVariant.Primary
                )
            }
        }
    }
}
