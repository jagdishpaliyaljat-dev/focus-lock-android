package com.focuslock.presentation.ui.onboarding

import android.Manifest
import android.app.Activity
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusSpacing
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.receiver.DeviceAdminReceiver as AdminReceiver
import com.focuslock.service.FilteringVpnService
import com.focuslock.util.PermissionUtils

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

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        // Android 11+ silently denies background location if requested together with fine location.
        // Request it as a separate step right after fine location is granted.
        if (fineGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !PermissionUtils.hasBackgroundLocation(context)
        ) {
            runCatching { backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            FilteringVpnService.start(context)
        }
    }

    val pages = remember {
        listOf(
            PermissionPage(
                title = "Location access",
                description = "Activates rules when you enter a chosen place. Choose Precise and then \"Allow all the time\" for reliable 25m zones.",
                actionLabel = "Grant location",
                icon = Icons.Rounded.LocationOn,
                action = { ctx ->
                    if (PermissionUtils.hasFineLocation(ctx) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        !PermissionUtils.hasBackgroundLocation(ctx)
                    ) {
                        runCatching { backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
                    } else {
                        runCatching {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                }
            ),
            PermissionPage(
                title = "Accessibility service",
                description = "Detects the foreground app and blocks distractions when a rule is active. Never reads private content.",
                actionLabel = "Open accessibility settings",
                icon = Icons.Rounded.AccessibilityNew,
                action = { ctx ->
                    PermissionUtils.safeStartActivity(
                        ctx,
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                }
            ),
            PermissionPage(
                title = "Usage access",
                description = "Enforces daily app time caps and on-device focus insights. Data stays strictly on this phone.",
                actionLabel = "Open usage access",
                icon = Icons.Rounded.Schedule,
                action = { ctx ->
                    PermissionUtils.safeStartActivity(
                        ctx,
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                }
            ),
            PermissionPage(
                title = "Display over apps",
                description = "Allows Focus Lock to show the mindful pause and lock screens when needed.",
                actionLabel = "Open overlay permission",
                icon = Icons.Rounded.Layers,
                action = { ctx ->
                    PermissionUtils.safeStartActivity(
                        ctx,
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")),
                        PermissionUtils.appSettingsIntent(ctx)
                    )
                }
            ),
            PermissionPage(
                title = "VPN service",
                description = "Enables local DNS-level website blocking across browsers. Filtered on-device — no external VPN server.",
                actionLabel = "Enable DNS / VPN shield",
                icon = Icons.Rounded.VpnKey,
                action = { ctx ->
                    val prepare = runCatching { android.net.VpnService.prepare(ctx) }.getOrNull()
                    if (prepare != null) {
                        runCatching { vpnPrepareLauncher.launch(prepare) }
                    } else {
                        FilteringVpnService.start(ctx)
                    }
                }
            ),
            PermissionPage(
                title = "Device admin",
                description = "Optional but recommended. Prevents uninstalling Focus Lock outside your monthly pass.",
                actionLabel = "Enable device admin",
                icon = Icons.Rounded.Shield,
                action = { ctx ->
                    val component = ComponentName(ctx, AdminReceiver::class.java)
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Focus Lock uses Device Admin to prevent uninstall during active focus sessions.")
                    }
                    PermissionUtils.safeStartActivity(ctx, intent, PermissionUtils.appSettingsIntent(ctx))
                }
            ),
            PermissionPage(
                title = "Battery optimization",
                description = "Exempt Focus Lock so geofencing and blocking stay alive in the background.",
                actionLabel = "Allow unrestricted battery",
                icon = Icons.Rounded.BatteryChargingFull,
                action = { ctx ->
                    PermissionUtils.openBatteryOptimizationSettings(ctx)
                }
            ),
            PermissionPage(
                title = "Notifications",
                description = "Alerts for rule activations, streak milestones, and protection status.",
                actionLabel = "Grant notifications",
                icon = Icons.Rounded.Notifications,
                action = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    }
                }
            )
        )
    }

    val page = pages[pageIndex.intValue]
    val targetProgress = (pageIndex.intValue + 1).toFloat() / pages.size
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(300),
        label = "onboardingProgress"
    )

    FocusBackground {
        com.focuslock.presentation.ui.components.ConcentricAura(
            color = P.line,
            rings = 3,
            baseRadiusFraction = 0.28f,
            stepFraction = 0.14f,
            strokeWidth = 0.75.dp
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = FocusSpacing.ScreenHorizontal)
                .padding(top = 16.dp, bottom = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                BrandMark()
                Spacer(Modifier.height(30.dp))

                Eyebrow("Setup")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Make room for focus.",
                    style = MaterialTheme.typography.displayMedium,
                    color = P.ink
                )
                Spacer(Modifier.height(10.dp))
                // Exact text asserted by scripts/emulator-smoke-test.sh
                Text(
                    text = "A few permissions help Focus Lock work reliably. Everything stays on your device.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = P.muted
                )

                Spacer(Modifier.height(26.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STEP ${pageIndex.intValue + 1} OF ${pages.size}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = P.muted
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${(targetProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = P.accentDeep
                    )
                }
                Spacer(Modifier.height(8.dp))
                ProgressTrack(progress = animatedProgress, fillColor = P.accent, height = 3.dp)

                Spacer(Modifier.height(22.dp))
                FocusCard(cornerRadius = 24.dp, contentPadding = 22.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(P.accentSoft),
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
                        variant = FocusButtonVariant.Secondary
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Exact button labels asserted by scripts/emulator-smoke-test.sh
                FocusButton(
                    text = if (pageIndex.intValue == pages.lastIndex) "Get started" else "Continue",
                    onClick = {
                        if (pageIndex.intValue < pages.lastIndex) {
                            pageIndex.intValue += 1
                        } else {
                            onFinished()
                        }
                    },
                    variant = FocusButtonVariant.Accent
                )
                if (pageIndex.intValue > 0) {
                    TextButton(
                        onClick = { pageIndex.intValue -= 1 },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Back", color = P.muted)
                    }
                }
            }
        }
    }
}
