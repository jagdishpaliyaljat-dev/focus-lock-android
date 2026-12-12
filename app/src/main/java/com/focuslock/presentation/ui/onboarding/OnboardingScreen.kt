package com.focuslock.presentation.ui.onboarding

import com.focuslock.presentation.ui.theme.P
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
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
    ) { }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val pages = remember {
        listOf(
            PermissionPage(
                title = "Location access",
                description = "Used for geofencing so Focus Lock can activate rules when you enter a chosen place. We use low-power geofencing, not continuous GPS polling.",
                actionLabel = "Grant location",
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
                description = "Needed to detect which app is in the foreground and show the lock screen when a blocked app opens. Focus Lock does not read your content.",
                actionLabel = "Open accessibility settings",
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            ),
            PermissionPage(
                title = "Usage access",
                description = "Supports reliable foreground detection and on-device insights. Your data stays on this device.",
                actionLabel = "Open usage access",
                action = { ctx -> ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            ),
            PermissionPage(
                title = "Display over apps",
                description = "Lets Focus Lock show the full-screen lock when a blocked app or website is opened.",
                actionLabel = "Open overlay permission",
                action = { ctx ->
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                    ctx.startActivity(intent)
                }
            ),
            PermissionPage(
                title = "VPN service",
                description = "Enables local DNS-level website blocking across browsers. Traffic is filtered on-device — no VPN server, no tracking.",
                actionLabel = "Requested when you enable filtering",
                action = { }
            ),
            PermissionPage(
                title = "Device admin",
                description = "Optional but recommended. Prevents uninstalling Focus Lock during active protection. You can disable it during the unlock window.",
                actionLabel = "Enable device admin",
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
                description = "Exempt Focus Lock so geofencing and blocking keep working in the background. Especially important on Xiaomi, Oppo, and Vivo devices.",
                actionLabel = "Open battery settings",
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
                actionLabel = "Grant notifications",
                action = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        )
    }

    val page = pages[pageIndex.intValue]
    val progress = (pageIndex.intValue + 1).toFloat() / pages.size

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 14.dp, bottom = 16.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(36.dp))

            Eyebrow("Welcome")
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Make room\nfor focus.",
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            Spacer(Modifier.height(10.dp))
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
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                    color = P.muted
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = P.ink
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(P.line, RoundedCornerShape(999.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .background(P.ink, RoundedCornerShape(999.dp))
                )
            }

            Spacer(Modifier.height(22.dp))

            FocusCard(cornerRadius = 28.dp, contentPadding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(P.accentSoft, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${pageIndex.intValue + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            color = P.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Eyebrow("Permission")
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = P.ink
                )
                Spacer(Modifier.height(10.dp))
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

            Spacer(Modifier.height(24.dp))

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
            } else {
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "You can change permissions later in Android Settings. Some permissions open system screens because Android requires manual approval.",
                style = MaterialTheme.typography.bodySmall,
                color = P.muted.copy(alpha = 0.8f)
            )
        }
    }
}
