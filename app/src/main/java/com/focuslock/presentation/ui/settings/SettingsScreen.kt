package com.focuslock.presentation.ui.settings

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
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.focuslock.presentation.ui.components.InkCard
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P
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
                .padding(top = 14.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BrandMark()
            Spacer(Modifier.height(10.dp))
            Eyebrow("Settings")
            Text(
                text = "Control, protection,\nand calm.",
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            Text(
                text = "Everything important is arranged here. Changes stay protected by your unlock window.",
                style = MaterialTheme.typography.bodyMedium,
                color = P.muted
            )

            if (pinChallengePending != null) {
                var challengePin by remember { mutableStateOf("") }
                FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(42.dp).background(P.accentSoft, CircleShape),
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

            SectionHeading(title = "Premium protection", index = "01")
            FeatureActionCard(
                icon = Icons.Rounded.Shield,
                title = "Website & DNS filtering",
                description = "Local VPN blocks adult sites and selected domains across browsers, including incognito.",
                accent = true,
                primaryLabel = "Enable VPN",
                secondaryLabel = "Disable",
                onPrimary = {
                    val prepare = android.net.VpnService.prepare(context)
                    if (prepare != null) {
                        vpnPrepareLauncher.launch(prepare)
                    } else {
                        context.startService(Intent(context, com.focuslock.service.FilteringVpnService::class.java))
                    }
                },
                onSecondary = {
                    context.startService(
                        Intent(context, com.focuslock.service.FilteringVpnService::class.java).apply {
                            action = com.focuslock.service.FilteringVpnService.ACTION_STOP
                        }
                    )
                }
            )

            FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
                SettingToggleRow(
                    icon = Icons.Rounded.VpnKey,
                    title = "Adult content shield",
                    description = "Always on by design. DNS filtering + SafeSearch-enforcing protection.",
                    checked = true,
                    enabled = false,
                    onCheckedChange = { }
                )
                Hairline(modifier = Modifier.padding(horizontal = 18.dp))
                SettingToggleRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    description = "Rule activations, reminders, and important focus alerts.",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { viewModel.updateNotifications(it) }
                )
            }

            SectionHeading(title = "Schedule", index = "02")
            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeatureIcon(Icons.Rounded.Schedule)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Unlock window", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Text("Settings changes are allowed only in this daily window.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = P.accentSoft) {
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
                Text("Weakening rules is delayed by 24–48 hours.", style = MaterialTheme.typography.bodySmall, color = P.muted)
            }

            SectionHeading(title = "Security", index = "03")
            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeatureIcon(Icons.Rounded.Lock)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Emergency unlock", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Text("Max 2 per month. Reason + 10-minute wait. Always logged.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Used this month", style = MaterialTheme.typography.bodyMedium, color = P.inkSoft, modifier = Modifier.weight(1f))
                    Surface(shape = CircleShape, color = if (settings.emergencyUnlocksUsedThisMonth >= 2) P.dangerSoft else P.canvasAlt) {
                        Text(
                            "${settings.emergencyUnlocksUsedThisMonth} / 2",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (settings.emergencyUnlocksUsedThisMonth >= 2) P.danger else P.ink,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                FocusButton(text = "Preview emergency flow", onClick = onOpenEmergencyPreview, variant = FocusButtonVariant.Secondary)
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeatureIcon(Icons.Rounded.VpnKey)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accountability partner PIN", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Text("Optional hashed PIN. Change is allowed only in unlock window.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = if (settings.accountabilityPinHash == null) P.canvasAlt else P.accentSoft) {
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

            SectionHeading(title = "Tools & device", index = "04")
            FocusCard(cornerRadius = 24.dp, contentPadding = 0.dp) {
                SettingsActionRow(
                    icon = Icons.Rounded.Smartphone,
                    title = "Preview lock screen",
                    description = "See the blocking screen design and quote layout.",
                    onClick = onOpenLockScreenPreview
                )
            }

            FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    FeatureIcon(Icons.Rounded.Schedule)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OEM autostart & battery", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "If blocking stops after reboot, enable Autostart, disable battery optimization, allow background activity, and lock the app in recents. Xiaomi: Security > Autostart + Battery saver > No restrictions. Oppo/Vivo: App manager > Allow auto-launch/background activity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                    }
                }
            }

            InkCard {
                Eyebrow("About", color = P.heroMuted)
                Spacer(Modifier.height(8.dp))
                Text("Focus Lock", style = MaterialTheme.typography.headlineSmall, color = P.onHero)
                Spacer(Modifier.height(4.dp))
                Text("Version 1.0.10 • Premium focus protection", style = MaterialTheme.typography.bodyMedium, color = P.heroMuted)
                Spacer(Modifier.height(8.dp))
                Text("Offline-first. No tracking. No accounts.", style = MaterialTheme.typography.bodySmall, color = P.heroMuted)
            }
        }
    }
}

@Composable
private fun FeatureActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    accent: Boolean = false,
    primaryLabel: String,
    secondaryLabel: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit
) {
    FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (accent) P.ink else P.canvasAlt),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (accent) P.accent else P.ink, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = P.ink)
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = P.muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton(text = primaryLabel, onClick = onPrimary, dark = true)
            CompactButton(text = secondaryLabel, onClick = onSecondary)
        }
    }
}

@Composable
private fun FeatureIcon(icon: ImageVector) {
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(P.canvasAlt),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(P.canvasAlt),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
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
    icon: ImageVector,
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
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(P.canvasAlt),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = P.ink, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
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

    val items = listOf(
        ProtectionItem("Accessibility", "Blocks apps/sites instantly", status.accessibility, Icons.Rounded.Shield) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        },
        ProtectionItem("Display over apps", "Shows protection prompts", status.overlay, Icons.Rounded.Smartphone) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        },
        ProtectionItem("Usage access", "Detects blocked app launches", status.usageAccess, Icons.Rounded.Schedule) {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        },
        ProtectionItem("Location", "Turns rules on at your place", status.location, Icons.Rounded.LocationOn) {
            locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        ProtectionItem("Battery unrestricted", "Keeps protection alive", status.batteryUnrestricted, Icons.Rounded.Refresh) {
            try { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            catch (_: Exception) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        },
        ProtectionItem("VPN / DNS filter", "Blocks websites & adult content", status.vpnPrepared, Icons.Rounded.VpnKey) {
            val prepare = android.net.VpnService.prepare(context)
            if (prepare != null) context.startActivity(prepare)
            else context.startService(Intent(context, com.focuslock.service.FilteringVpnService::class.java))
        }
    )
    val readyCount = items.count { it.ok }
    val total = items.size
    val allReady = readyCount == total

    InkCard {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (allReady) P.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (allReady) P.accent else Color(0xFFFFD7A6),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow("Protection status", color = P.heroMuted)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (allReady) "All systems ready" else "Setup needed",
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.onHero
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (allReady) "Your focus shield is fully armed." else "${total - readyCount} item${if (total - readyCount == 1) "" else "s"} need attention for full protection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.heroMuted
                )
            }
            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.08f), modifier = Modifier.clickable {
                status = readProtectionStatus(context)
                onRecheck()
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Recheck", tint = P.onHero, modifier = Modifier.padding(10.dp).size(18.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusMetricPill("$readyCount/$total ready", allReady)
            StatusMetricPill("$activeRules active rule${if (activeRules == 1) "" else "s"}", activeRules > 0)
        }

        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item ->
                PremiumProtectionRow(item)
            }
        }
    }
}

private data class ProtectionItem(
    val title: String,
    val subtitle: String,
    val ok: Boolean,
    val icon: ImageVector,
    val onFix: () -> Unit
)

@Composable
private fun StatusMetricPill(text: String, positive: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (positive) P.accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (positive) P.accent else P.heroMuted,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PremiumProtectionRow(item: ProtectionItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                .background(if (item.ok) P.accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(item.icon, contentDescription = null, tint = if (item.ok) P.accent else P.heroMuted, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = P.onHero, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = P.heroMuted, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        if (item.ok) {
            Surface(shape = CircleShape, color = P.accent.copy(alpha = 0.14f)) {
                Text("Ready", style = MaterialTheme.typography.labelSmall, color = P.accent, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontWeight = FontWeight.SemiBold)
            }
        } else {
            Surface(shape = CircleShape, color = Color(0xFFFFB4AB).copy(alpha = 0.16f), modifier = Modifier.clickable(onClick = item.onFix)) {
                Text("Fix now", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD7A6), modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontWeight = FontWeight.SemiBold)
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
