package com.focuslock.presentation.ui.settings

import com.focuslock.presentation.ui.theme.P
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusButtonVariant
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.FocusTextField
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.danger
import com.focuslock.presentation.ui.theme.P.dangerSoft
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.inkSoft
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.lineSoft
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
import com.focuslock.presentation.viewmodel.SettingsViewModel
import com.focuslock.util.PermissionUtils

@Composable
fun SettingsScreen(
    onOpenLockScreenPreview: () -> Unit,
    onOpenEmergencyPreview: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val pinChallengePending by viewModel.pinChallengePending.collectAsStateWithLifecycle()
    val activeRules by viewModel.activeRuleCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            context.startService(Intent(context, com.focuslock.service.FilteringVpnService::class.java))
        }
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(18.dp))
            ScreenHeader(
                eyebrow = "Control",
                title = "Settings.",
                subtitle = "Keep protection honest. Changes follow your unlock window."
            )

            if (pinChallengePending != null) {
                var challengePin by remember { mutableStateOf("") }
                FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(P.accentSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Confirm current PIN", style = MaterialTheme.typography.titleMedium, color = P.ink)
                            Text("Required before this protected change.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FocusTextField(
                        value = challengePin,
                        onValueChange = { challengePin = it.filter { c -> c.isDigit() }.take(8) },
                        label = "Current PIN",
                        placeholder = "Enter your PIN"
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactButton(text = "Confirm", onClick = { viewModel.confirmPinChallenge(challengePin) }, dark = true)
                        CompactButton(text = "Cancel", onClick = { viewModel.dismissPinChallenge() })
                    }
                }
            }

            if (message != null) {
                Notice(text = message!!, tone = NoticeTone.Warm)
            }

            ProtectionStatusCard(
                activeRules = activeRules,
                onRecheck = { viewModel.refreshProtectionState() }
            )

            SectionHeading(title = "Schedule")
            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Text("Unlock window", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Settings can be changed only inside this daily window. Weakening rules is delayed by 24–48 hours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = P.accentSoft
                ) {
                    Text(
                        text = settings.getUnlockWindowDisplay(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = P.ink,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FocusChip(
                        text = "8:00–8:30 PM",
                        selected = settings.unlockWindowStartMinuteOfDay == 20 * 60 && settings.unlockWindowEndMinuteOfDay == 20 * 60 + 30,
                        onClick = { viewModel.updateUnlockWindow(20 * 60, 20 * 60 + 30) }
                    )
                    FocusChip(
                        text = "9:00–9:30 PM",
                        selected = settings.unlockWindowStartMinuteOfDay == 21 * 60 && settings.unlockWindowEndMinuteOfDay == 21 * 60 + 30,
                        onClick = { viewModel.updateUnlockWindow(21 * 60, 21 * 60 + 30) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Custom time picker will be added with enforcement UI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted.copy(alpha = 0.8f)
                )
            }

            SectionHeading(title = "Protection")
            FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
                SettingToggleRow(
                    title = "Adult content shield",
                    description = "Always on by design. DNS filtering, domain/keyword blocking, and SafeSearch-enforcing upstream DNS.",
                    checked = true,
                    enabled = false,
                    onCheckedChange = { }
                )
                Hairline(modifier = Modifier.padding(horizontal = 18.dp))
                SettingToggleRow(
                    title = "Notifications",
                    description = "Rule activations, streak milestones, and weekly reports.",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { viewModel.updateNotifications(it) }
                )
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(P.ink, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = P.accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Website & DNS filtering", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Local VPN for DNS-level blocking across browsers, including incognito.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactButton(
                        text = "Enable VPN",
                        onClick = {
                            val prepare = android.net.VpnService.prepare(context)
                            if (prepare != null) {
                                vpnPrepareLauncher.launch(prepare)
                            } else {
                                context.startService(Intent(context, com.focuslock.service.FilteringVpnService::class.java))
                            }
                        },
                        dark = true
                    )
                    CompactButton(
                        text = "Disable",
                        onClick = {
                            context.startService(
                                Intent(context, com.focuslock.service.FilteringVpnService::class.java).apply {
                                    action = com.focuslock.service.FilteringVpnService.ACTION_STOP
                                }
                            )
                        }
                    )
                }
            }

            SectionHeading(title = "Security")
            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Text("Emergency unlock", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Max 2 per month. Requires a reason, a 10-minute wait, and is always logged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Used this month", style = MaterialTheme.typography.bodyMedium, color = P.inkSoft, modifier = Modifier.weight(1f))
                    Text(
                        "${settings.emergencyUnlocksUsedThisMonth} / 2",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (settings.emergencyUnlocksUsedThisMonth >= 2) P.danger else P.ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(10.dp))
                CompactButton(text = "Preview emergency flow", onClick = onOpenEmergencyPreview)
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Text("Accountability partner PIN", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Optional hashed PIN. Can be changed only during the unlock window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (settings.accountabilityPinHash == null) P.lineSoft else P.accentSoft
                ) {
                    Text(
                        text = if (settings.accountabilityPinHash == null) "No PIN configured" else "PIN configured (hashed)",
                        style = MaterialTheme.typography.labelMedium,
                        color = P.ink,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                var pin by remember { mutableStateOf("") }
                FocusTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = "New PIN",
                    placeholder = "4–8 digits"
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactButton(text = "Save PIN", onClick = { viewModel.setPin(pin); pin = "" }, dark = true)
                    CompactButton(text = "Clear PIN", onClick = { viewModel.clearPin() })
                }
            }

            SectionHeading(title = "Tools")
            FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
                SettingsActionRow(
                    title = "Preview lock screen",
                    description = "See the blocking screen as it appears.",
                    onClick = onOpenLockScreenPreview
                )
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Text("OEM autostart", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "If blocking stops after reboot, enable Autostart, disable battery optimization, allow background activity, and lock the app in recents. Xiaomi: Security > Autostart + Battery saver > No restrictions. Oppo/Vivo: App manager > Allow auto-launch/background activity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Eyebrow("About")
                Spacer(Modifier.height(8.dp))
                Text("Focus Lock", style = MaterialTheme.typography.headlineSmall, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text("Version 1.0.3", style = MaterialTheme.typography.bodyMedium, color = P.inkSoft)
                Spacer(Modifier.height(4.dp))
                Text("Offline-first. No tracking. No accounts.", style = MaterialTheme.typography.bodySmall, color = P.muted)
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = P.ink)
            Spacer(Modifier.height(3.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = P.muted)
        }
        Spacer(Modifier.width(14.dp))
        FocusToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = P.ink)
            Spacer(Modifier.height(3.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = P.muted)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = P.muted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ProtectionStatusCard(activeRules: Int, onRecheck: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(readProtectionStatus(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = readProtectionStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { status = readProtectionStatus(context) }

    val issues = listOf(
        status.accessibility,
        status.overlay,
        status.usageAccess,
        status.location
    ).count { !it }

    FocusCard(cornerRadius = 26.dp, contentPadding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(if (issues == 0) P.ink else P.dangerSoft, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (issues == 0) P.accent else P.danger,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Protection check", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Text(
                    if (issues == 0) "Everything needed for blocking is ready." else "$issues item${if (issues == 1) "" else "s"} need attention.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
            CircleIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Recheck",
                onClick = {
                    status = readProtectionStatus(context)
                    onRecheck()
                },
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        Hairline()
        Spacer(Modifier.height(6.dp))

        ProtectionRow("Accessibility service", status.accessibility) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        ProtectionRow("Display over apps", status.overlay) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
        ProtectionRow("Usage access", status.usageAccess) {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        ProtectionRow("Location permission", status.location) {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
        ProtectionRow("Battery unrestricted", status.batteryUnrestricted) {
            try {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        ProtectionRow("VPN / DNS filtering", status.vpnPrepared) {
            val prepare = android.net.VpnService.prepare(context)
            if (prepare != null) {
                context.startActivity(prepare)
            } else {
                context.startService(Intent(context, com.focuslock.service.FilteringVpnService::class.java))
            }
        }

        Spacer(Modifier.height(8.dp))
        Hairline()
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Active rules: $activeRules  ·  Blocking engine: ${if (status.accessibility) "ready" else "waiting for Accessibility"}",
            style = MaterialTheme.typography.bodySmall,
            color = P.muted
        )
    }
}

@Composable
private fun ProtectionRow(
    label: String,
    ok: Boolean,
    onFix: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(if (ok) P.ink else P.danger, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = P.ink,
            modifier = Modifier.weight(1f)
        )
        if (ok) {
            Text(
                text = "Ready",
                style = MaterialTheme.typography.labelMedium,
                color = P.muted
            )
        } else {
            TextButton(onClick = onFix) {
                Text("Fix", color = P.danger, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private data class ProtectionStatus(
    val accessibility: Boolean,
    val overlay: Boolean,
    val usageAccess: Boolean,
    val location: Boolean,
    val batteryUnrestricted: Boolean,
    val vpnPrepared: Boolean
)

private fun readProtectionStatus(context: android.content.Context): ProtectionStatus {
    val pm = context.getSystemService(PowerManager::class.java)
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    return ProtectionStatus(
        accessibility = PermissionUtils.isAccessibilityEnabled(context),
        overlay = Settings.canDrawOverlays(context),
        usageAccess = PermissionUtils.isUsageAccessGranted(context),
        location = fine || coarse,
        batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true,
        vpnPrepared = android.net.VpnService.prepare(context) == null
    )
}
