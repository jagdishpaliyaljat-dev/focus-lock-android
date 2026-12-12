package com.focuslock.presentation.ui.lockscreen

import com.focuslock.presentation.ui.theme.P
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.dangerSoft
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.mutedLight
import com.focuslock.presentation.ui.theme.P.accent

@Composable
fun LockScreen(
    reason: String = "This app is blocked by your focus rule.",
    streakDays: Int = 0,
    nextUnlock: String = "20:00 - 20:30",
    onGoBack: () -> Unit = {},
    onEmergencyUnlock: () -> Unit = {}
) {
    val bg = P.ink
    val accentGlow = P.accent.copy(alpha = 0.18f)
    val canvasFaint = P.canvas.copy(alpha = 0.08f)
    val canvasFainter = P.canvas.copy(alpha = 0.05f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentGlow, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.28f),
                    radius = size.width * 0.7f
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.5f, size.height * 0.28f)
            )
            drawCircle(
                color = canvasFaint,
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.5f, size.height * 0.28f),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = canvasFainter,
                radius = size.width * 0.52f,
                center = Offset(size.width * 0.5f, size.height * 0.28f),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Eyebrow("Focus Lock", color = P.canvas.copy(alpha = 0.45f))

            Spacer(Modifier.weight(0.16f))

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(P.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = P.hero,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = "Not\nright now.",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 58.sp,
                    lineHeight = 56.sp
                ),
                color = P.canvas,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyLarge,
                color = P.canvas.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(28.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = P.canvas.copy(alpha = 0.07f),
                border = androidx.compose.foundation.BorderStroke(1.dp, P.canvas.copy(alpha = 0.1f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "YOUR STREAK",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                        color = P.canvas.copy(alpha = 0.45f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$streakDays",
                            style = MaterialTheme.typography.displayMedium,
                            color = P.accent
                        )
                        Text(
                            text = if (streakDays == 1) " day" else " days",
                            style = MaterialTheme.typography.titleMedium,
                            color = P.canvas.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(P.canvas.copy(alpha = 0.1f))
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "“Discipline is choosing between what you want now and what you want most.”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.canvas.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(P.accent, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Next unlock window  ·  $nextUnlock",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.canvas.copy(alpha = 0.52f)
                )
            }

            Spacer(Modifier.weight(0.2f))

            FocusButton(
                text = "Go back",
                onClick = onGoBack,
                variant = FocusButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onEmergencyUnlock) {
                Text(
                    text = "Emergency unlock",
                    style = MaterialTheme.typography.labelLarge,
                    color = P.dangerSoft.copy(alpha = 0.85f)
                )
            }
        }
    }
}
