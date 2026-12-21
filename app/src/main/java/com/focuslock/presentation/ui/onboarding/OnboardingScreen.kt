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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.receiver.DeviceAdminReceiver as AdminReceiver

data class PermissionPage(
    val title: String,
    val description: String,
    val actionLabel: String,
    val icon: ImageVector,
    val action: (Context) -> Unit
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val pageIndex = remember { mutableIntStateOf(0) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val pages = remember {
        listOf(
            PermissionPage(
                title = "Location access",
                description = "Activates rules when you enter a chosen place. Uses low-power geofencing, not continuous GPS polling.",
                actionLabel = "Grant location",
                icon = Icons.Rounded.LocationOn,
                action = {
                    val perms = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        perms.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                    locationLauncher.launch(perms.toTypedArray())
                }
            ),
            PermissionPage(
                title = "Accessibility service",
                description = "Detects the foreground app and shows the lock screen when a blocked app opens. Never reads your content.",
                actionLabel = "Open accessibility settings",
                icon = Icons.Rounded.AccessibilityNew,
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            ),
            PermissionPage(
                title = "Usage access",
                description = "Supports reliable foreground detection and on-device focus insights. Data stays strictly on this phone.",
                actionLabel = "Open usage access",
                icon = Icons.Rounded.Schedule,
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            ),
            PermissionPage(
                title = "Display over apps",
                description = "Allows Focus Lock to show the full-screen lock when a blocked app or website is opened.",
                actionLabel = "Open overlay permission",
                icon = Icons.Rounded.Layers,
                action = { ctx ->
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    ctx.startActivity(intent)
                }
            ),
            PermissionPage(
                title = "VPN service",
                description = "Enables local DNS-level website blocking across browsers. Filtered on-device — no external VPN server.",
                actionLabel = "Requested when you enable filtering",
                icon = Icons.Rounded.VpnKey,
                action = { }
            ),
            PermissionPage(
                title = "Device admin",
                description = "Optional but recommended. Prevents uninstalling Focus Lock during active protection. Removable in your unlock window.",
                actionLabel = "Enable device admin",
                icon = Icons.Rounded.Shield,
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
                title = "Battery optimization",
                description = "Exempt Focus Lock so geofencing and blocking stay alive in the background (Xiaomi, Oppo, Vivo).",
                actionLabel = "Open battery settings",
                icon = Icons.Rounded.BatteryChargingFull,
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
                description = "Alerts for rule activations, streak milestones, and weekly focus summaries.",
                actionLabel = "Grant notifications",
                icon = Icons.Rounded.Notifications,
                action = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        )
    }

    val page = pages[pageIndex.intValue]
    val targetProgress = (pageIndex.intValue + 1).toFloat() / pages.size
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(320),
        label = "onboardingProgress"
    )

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 14.dp, bottom = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                BrandMark()
                Spacer(Modifier.height(30.dp))

                Eyebrow("Setup")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Make room\nfor focus.",
                    style = MaterialTheme.typography.displaySmall,
                    color = P.ink
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "A few permissions help Focus Lock work reliably. Everything stays on your device.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = P.muted
                )

                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STEP ${pageIndex.intValue + 1} OF ${pages.size}",
                        style = MaterialTheme.typography.labelSmall.tabular().copy(letterSpacing = 1.2.sp),
                        color = P.muted
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${(targetProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = P.ink
                    )
                }
                Spacer(Modifier.height(8.dp))
                ProgressTrack(progress = animatedProgress, fillColor = P.ink)

                Spacer(Modifier.height(20.dp))
                FocusCard(cornerRadius = 26.dp, contentPadding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(P.hero, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = P.accent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Eyebrow("Permission ${pageIndex.intValue + 1}")
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = P.ink
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = P.muted
                    )
                    Spacer(Modifier.height(18.dp))
                    FocusButton(
                        text = page.actionLabel,
                        onClick = { page.action(context) },
                        variant = FocusButtonVariant.Secondary,
                        showArrow = false
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "You can change these later in Android Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted.copy(alpha = 0.8f)
                )
            }

            Spacer(Modifier.height(12.dp))
            FocusButton(
                text = if (pageIndex.intValue == pages.lastIndex) "Get started" else "Continue",
                onClick = {
                    if (pageIndex.intValue == pages.lastIndex) onFinished()
                    else pageIndex.intValue++
                }
            )
            if (pageIndex.intValue < pages.lastIndex) {
                TextButton(
                    onClick = { pageIndex.intValue++ },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Skip for now", color = P.muted)
                }
            }
        }
    }
}
