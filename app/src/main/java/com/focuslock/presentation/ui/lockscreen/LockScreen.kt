package com.focuslock.presentation.ui.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald400
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy950

@Composable
fun LockScreen(
    reason: String = "This app is blocked by your focus rule.",
    streakDays: Int = 0,
    nextUnlock: String = "20:00 - 20:30",
    onGoBack: () -> Unit = {},
    onEmergencyUnlock: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF070B16), Navy950, Color(0xFF0A1A14))))
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = Emerald500,
                modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(20.dp))
            Text("Focus Lock", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                reason,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCBD5E1),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("Your streak", style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
                    Spacer(Modifier.height(6.dp))
                    Text("$streakDays days", style = MaterialTheme.typography.headlineMedium, color = Emerald400, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "\"Discipline is choosing between what you want now and what you want most.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE2E8F0),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("Next unlock window: $nextUnlock", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
            Spacer(Modifier.height(24.dp))
            FocusPrimaryButton(text = "Go Back", onClick = onGoBack)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onEmergencyUnlock) {
                Text("Emergency Unlock", color = Color(0xFFFCA5A5))
            }
        }
    }
}
