package com.focuslock.presentation.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy700
import com.focuslock.presentation.ui.theme.Navy950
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val vpnPrepareLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            context.startService(android.content.Intent(context, com.focuslock.service.FilteringVpnService::class.java))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy950, Color(0xFF0F1A2E), Navy950)))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (pinChallengePending != null) {
            var challengePin by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("Confirm Current PIN", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = challengePin,
                        onValueChange = { challengePin = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Enter current PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Emerald500, unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedLabelColor = Emerald500, unfocusedLabelColor = Color(0xFF94A3B8), cursorColor = Emerald500
                        )
                    )
                    Row {
                        TextButton(onClick = { viewModel.confirmPinChallenge(challengePin) }) { Text("Confirm", color = Emerald500) }
                        TextButton(onClick = { viewModel.dismissPinChallenge() }) { Text("Cancel", color = Color(0xFF94A3B8)) }
                    }
                }
            }
        }

        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = Color.White)
        Text("Changes are only allowed during the Unlock Window. Weakening rules is delayed 24-48h.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
        if (message != null) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(message!!, color = Color(0xFFFCD34D), style = MaterialTheme.typography.bodyMedium)
            }
        }

        ProtectionStatusCard(
            activeRules = activeRules,
            onRecheck = { viewModel.refreshProtectionState() }
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Unlock Window", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Settings can be changed only inside this daily window. Weakening rules takes 24-48h (Phase 5).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Current window: ${settings.getUnlockWindowDisplay()}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Emerald500
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.updateUnlockWindow(20 * 60, 20 * 60 + 30) }) {
                        Text("8:00-8:30 PM", color = Emerald500)
                    }
                    TextButton(onClick = { viewModel.updateUnlockWindow(21 * 60, 21 * 60 + 30) }) {
                        Text("9:00-9:30 PM", color = Emerald500)
                    }
                    androidx.compose.material3.TextButton(onClick = { viewModel.updateNotifications(true) }) {
                        Text("On", color = Emerald500)
                    }
                    androidx.compose.material3.TextButton(onClick = { viewModel.updateNotifications(false) }) {
                        Text("Off", color = Color(0xFFFCA5A5))
                    }
                }
                Text("Custom time picker will be added with Phase 5 enforcement UI.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingToggleRow(
                title = "Adult Content Shield",
                description = "Always ON by design. DNS filtering + adult domain/keyword blocklist + SafeSearch-enforcing upstream DNS. (Content keyword inspection inside HTTPS pages is not possible without MITM; DNS/domain keyword filtering is enforced.)",
                checked = true,
                onCheckedChange = { /* Always ON by spec */ }
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Website & DNS Filtering", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Starts local VPN for DNS-level blocking (custom domains/keywords + adult shield). Works across browsers, including incognito.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = {
                    val prepare = android.net.VpnService.prepare(context)
                    if (prepare != null) {
                        vpnPrepareLauncher.launch(prepare)
                    } else {
                        context.startService(android.content.Intent(context, com.focuslock.service.FilteringVpnService::class.java))
                    }
                }) { Text("Enable VPN Filtering", color = Emerald500) }
                androidx.compose.material3.TextButton(onClick = {
                    context.startService(android.content.Intent(context, com.focuslock.service.FilteringVpnService::class.java).apply {
                        action = com.focuslock.service.FilteringVpnService.ACTION_STOP
                    })
                }) { Text("Disable VPN Filtering", color = Color(0xFFFCA5A5)) }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SettingToggleRow(
                title = "Notifications",
                description = "Rule activations, streak milestones, and weekly reports.",
                checked = settings.notificationsEnabled,
                onCheckedChange = { viewModel.updateNotifications(it) }
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Emergency Unlock", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Max 2 per month. Requires reason, 10-minute wait, logged. Phase 5 enforces this.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                Spacer(Modifier.height(8.dp))
                Text("Used this month: ${settings.emergencyUnlocksUsedThisMonth} / 2", color = Color.White)
                TextButton(onClick = onOpenEmergencyPreview) { Text("Preview Emergency Unlock Flow", color = Emerald500) }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Accountability Partner PIN", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Optional hashed PIN. Can be changed only during unlock window. (Challenge prompt enforcement can be added next.)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (settings.accountabilityPinHash == null) "Not configured" else "PIN configured (hashed)",
                    color = if (settings.accountabilityPinHash == null) Color(0xFF94A3B8) else Emerald500
                )
                Spacer(Modifier.height(8.dp))
                var pin by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                androidx.compose.material3.OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text("New PIN (4-8 digits)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Emerald500,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Emerald500,
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        cursorColor = Emerald500
                    )
                )
                Row {
                    TextButton(onClick = { viewModel.setPin(pin); pin = "" }) { Text("Save PIN", color = Emerald500) }
                    TextButton(onClick = { viewModel.clearPin() }) { Text("Clear PIN", color = Color(0xFFFCA5A5)) }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("UI Previews", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onOpenLockScreenPreview) { Text("Preview Lock Screen", color = Emerald500) }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("OEM Autostart (Xiaomi / Oppo / Vivo)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "If blocking stops after reboot: enable Autostart, disable battery optimization, allow background activity, and lock the app in recents. Xiaomi: Security > Autostart + Battery saver > No restrictions. Oppo/Vivo: App manager > Allow auto-launch/background activity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("About", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text("Focus Lock v1.0.3", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1))
                Text("Offline-first. No tracking. No accounts.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProtectionStatusCard(activeRules: Int, onRecheck: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(readProtectionStatus(context)) }

    // Re-check whenever the user returns from a system permission screen.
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

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text("Protection Check", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                "App blocking needs Accessibility + Display over apps + Location. If any item is \u2715, blocked apps will not lock.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8)
            )
            Spacer(Modifier.height(10.dp))

            ProtectionRow("Accessibility service", status.accessibility) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            ProtectionRow("Display over apps (overlay)", status.overlay) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            ProtectionRow("Precise location", status.fineLocation) {
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
            ProtectionRow("Background location (Allow all the time)", status.backgroundLocation) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            ProtectionRow("Battery optimization disabled", status.batteryExempt) {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Active rules now: $activeRules",
                    color = if (activeRules > 0) Emerald500 else Color(0xFFFCD34D),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRecheck) {
                    Text("Re-check", color = Emerald500, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (activeRules == 0) {
                Text(
                    "No rule is active right now. Open a rule that is inside its scheduled days/time, or use Re-check while you are at the saved place.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "If all items above are \u2713 but a blocked app still opens, disable and re-enable the Accessibility service, then reopen the app.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun ProtectionRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (ok) "\u2713" else "\u2715",
            color = if (ok) Emerald500 else Color(0xFFF87171),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = Color(0xFFE2E8F0),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (!ok) {
            TextButton(onClick = onFix) {
                Text("Fix", color = Emerald500, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private data class ProtectionStatus(
    val accessibility: Boolean,
    val overlay: Boolean,
    val fineLocation: Boolean,
    val backgroundLocation: Boolean,
    val batteryExempt: Boolean
)

private fun readProtectionStatus(context: android.content.Context): ProtectionStatus {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val power = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
    return ProtectionStatus(
        accessibility = PermissionUtils.isAccessibilityEnabled(context),
        overlay = Settings.canDrawOverlays(context),
        fineLocation = fine,
        backgroundLocation = PermissionUtils.hasBackgroundLocation(context),
        batteryExempt = power.isIgnoringBatteryOptimizations(context.packageName)
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Emerald500,
                uncheckedThumbColor = Color(0xFFCBD5E1),
                uncheckedTrackColor = Navy700
            )
        )
    }
}
