package com.focuslock.presentation.ui.onboarding

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy950
import com.focuslock.receiver.DeviceAdminReceiver as AdminReceiver

data class PermissionPage(
    val title: String,
    val description: String,
    val actionLabel: String,
    val action: (Context) -> Unit
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val pageIndex = remember { mutableIntStateOf(0) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* user responded; we show next */ }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val pages = remember {
        listOf(
            PermissionPage(
                title = "Location Access",
                description = "Used for geofencing so Focus Lock can activate rules when you enter a chosen place. We use low-power geofencing (no continuous GPS polling). Background location is needed for automatic triggers.",
                actionLabel = "Grant Location",
                action = {
                    val perms = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Background location must be granted separately on Android 10+; request fine first.
                        // We still request here; system may direct to settings.
                        perms.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                    locationLauncher.launch(perms.toTypedArray())
                }
            ),
            PermissionPage(
                title = "Accessibility Service",
                description = "Needed to detect which app is in the foreground and show the Lock Screen overlay when a blocked app is opened. Focus Lock does not read your content.",
                actionLabel = "Open Accessibility Settings",
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            ),
            PermissionPage(
                title = "Usage Access",
                description = "Needed for app usage insights and reliable foreground detection support. Data stays on your device.",
                actionLabel = "Open Usage Access",
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            ),
            PermissionPage(
                title = "Display Over Apps",
                description = "Needed to show the full-screen Lock Screen when a blocked app or website is opened.",
                actionLabel = "Open Overlay Permission",
                action = { ctx ->
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    ctx.startActivity(intent)
                }
            ),
            PermissionPage(
                title = "VPN Service",
                description = "Needed for local DNS-level website blocking across all browsers. Traffic is filtered locally on-device; no VPN server and no tracking.",
                actionLabel = "VPN will be requested when enabled",
                action = { /* VPN consent is requested at activation time via VpnService.prepare() */ }
            ),
            PermissionPage(
                title = "Device Admin",
                description = "Optional but recommended: prevents uninstalling Focus Lock during active protection. You can disable it during the Unlock Window (Phase 5).",
                actionLabel = "Enable Device Admin",
                action = { ctx ->
                    val component = ComponentName(ctx, AdminReceiver::class.java)
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Focus Lock uses Device Admin to prevent uninstall during active focus sessions.")
                    }
                    ctx.startActivity(intent)
                }
            ),
            PermissionPage(
                title = "Battery Optimization",
                description = "Exempt Focus Lock so geofencing and blocking services keep working in the background. Especially important on Xiaomi/Oppo/Vivo devices.",
                actionLabel = "Open Battery Settings",
                action = { ctx ->
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    } catch (_: Exception) {
                        ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            ),
            PermissionPage(
                title = "Notifications",
                description = "Get alerts for rule activation, streak milestones, and weekly reports.",
                actionLabel = "Grant Notifications",
                action = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        )
    }

    val page = pages[pageIndex.intValue]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy950, Color(0xFF0F1A2E), Navy950)))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text("Welcome to Focus Lock", style = MaterialTheme.typography.headlineLarge, color = Color.White)
        Text("Block distractions. Build focus. Offline-first, no tracking.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
        Text("Step ${pageIndex.intValue + 1} of ${pages.size}", style = MaterialTheme.typography.labelLarge, color = Emerald500)

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text(page.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(10.dp))
                Text(page.description, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { page.action(context) }) {
                    Text(page.actionLabel, color = Emerald500)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        FocusPrimaryButton(
            text = if (pageIndex.intValue == pages.lastIndex) "Get Started" else "Next",
            onClick = {
                if (pageIndex.intValue == pages.lastIndex) onFinished()
                else pageIndex.intValue++
            }
        )

        if (pageIndex.intValue < pages.lastIndex) {
            TextButton(onClick = { pageIndex.intValue++ }, modifier = Modifier.fillMaxWidth()) {
                Text("Skip this permission", color = Color(0xFF94A3B8))
            }
        }

        Text(
            "You can change permissions later in Android Settings. Some permissions open Settings screens because Android requires manual grant.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF64748B)
        )
    }
}
