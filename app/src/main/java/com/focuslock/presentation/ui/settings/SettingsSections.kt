package com.focuslock.presentation.ui.settings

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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.ProgressTrack
import com.focuslock.presentation.ui.components.StatusPill
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.receiver.DeviceAdminReceiver
import com.focuslock.service.FilteringVpnService
import com.focuslock.service.security.UninstallProtectionState
import com.focuslock.util.PermissionUtils

private data class HealthCheck(
    val title: String,
    val detail: String,
    val ok: Boolean,
    val icon: ImageVector,
    val onFix: () -> Unit
)

/**
 * Compact collapsible system-health strip. Starts collapsed when everything is healthy
 * and expanded when one or more permissions need attention.
 */
@Composable
fun SystemHealthCard(
    activeRules: Int,
    onRecheck: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableStateOf(0) }
    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { tick++ }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        tick++
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
            !PermissionUtils.hasBackgroundLocation(context)
        ) {
            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val checks = remember(tick) {
        val accessibility = PermissionUtils.isAccessibilityEnabled(context)
        val overlay = PermissionUtils.hasOverlayPermission(context)
        val usage = PermissionUtils.hasUsageAccess(context)
        val hasFine = PermissionUtils.hasFineLocation(context)
        val hasBg = PermissionUtils.hasBackgroundLocation(context)
        val gpsOn = PermissionUtils.isLocationServicesEnabled(context)
        val locationReady = hasFine && hasBg && gpsOn
        val locationSubtitle = when {
            !hasFine && PermissionUtils.hasOnlyCoarseLocation(context) -> "Enable Precise location for small zones"
            !hasFine -> "Grant Precise location access"
            !hasBg -> "Set location to \"Allow all the time\""
            !gpsOn -> "Turn on device Location (GPS)"
            else -> "Precise & background ready"
        }
        val battery = PermissionUtils.isBatteryOptimizationIgnored(context)
        val vpn = android.net.VpnService.prepare(context) == null
        listOf(
            HealthCheck("Accessibility", "Blocks apps, Reels/Shorts & tamper pages", accessibility, Icons.Rounded.AccessibilityNew) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            HealthCheck("Overlay", "Displays lock & mindful pause screens", overlay, Icons.Rounded.Layers) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            },
            HealthCheck("Usage access", "Enforces daily app time caps", usage, Icons.Rounded.Schedule) {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            HealthCheck("Location", locationSubtitle, locationReady, Icons.Rounded.LocationOn) {
                when {
                    !hasFine -> locationLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                    !hasBg -> runCatching {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        } else {
                            context.startActivity(PermissionUtils.appSettingsIntent(context))
                        }
                    }.onFailure { context.startActivity(PermissionUtils.appSettingsIntent(context)) }
                    !gpsOn -> runCatching { context.startActivity(PermissionUtils.locationSourceSettingsIntent()) }
                        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                }
            },
            HealthCheck("Battery unrestricted", "Prevents OS from killing protection", battery, Icons.Rounded.BatteryChargingFull) {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            },
            HealthCheck("DNS / VPN shield", "Filters adult & custom domains", vpn, Icons.Rounded.VpnKey) {
                val prepare = android.net.VpnService.prepare(context)
                if (prepare != null) context.startActivity(prepare)
                else FilteringVpnService.start(context)
            }
        )
    }

    val readyCount = checks.count { it.ok }
    val allReady = readyCount == checks.size
    var expanded by remember(allReady) { mutableStateOf(!allReady) }

    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (allReady) P.accentSoft else P.warnSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (allReady) P.accent else P.warn,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (allReady) "All systems ready" else "System setup",
                    style = MaterialTheme.typography.titleMedium,
                    color = P.ink
                )
                Text(
                    text = "$readyCount of ${checks.size} permissions · $activeRules live",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.muted
                )
            }
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Recheck",
                tint = P.muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        tick++
                        onRecheck()
                    }
                    .padding(6.dp)
                    .size(18.dp)
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = P.muted,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        ProgressTrack(
            progress = readyCount.toFloat() / checks.size.toFloat(),
            fillColor = if (allReady) P.accent else P.warn,
            height = 4.dp
        )

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                checks.forEachIndexed { idx, item ->
                    if (idx > 0) Hairline(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !item.ok, onClick = item.onFix),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.ok) Icons.Rounded.CheckCircle else item.icon,
                            contentDescription = null,
                            tint = if (item.ok) P.accent else P.warn,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, color = P.ink)
                            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = P.muted)
                        }
                        if (!item.ok) {
                            Spacer(Modifier.width(8.dp))
                            CompactButton(text = "Fix", onClick = item.onFix)
                        }
                    }
                }
            }
        }
    }
}

/** Compact card for Uninstall Protection (Device Admin + once-per-month 15-min pass). */
@Composable
fun UninstallProtectionCard(
    state: UninstallProtectionState,
    onEnable: () -> Unit,
    onRequestMonthlyUnlock: () -> Unit
) {
    val context = LocalContext.current
    val dpm = remember { context.getSystemService(DevicePolicyManager::class.java) }
    val adminComponent = remember { ComponentName(context, DeviceAdminReceiver::class.java) }
    val isAdminActive = runCatching { dpm?.isAdminActive(adminComponent) == true }.getOrDefault(false)
    val unlockWindowActive = state.isUnlockWindowActive()
    val canUseMonthly = state.canUseMonthlyUnlock()

    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Uninstall protection", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Text(
                    text = when {
                        unlockWindowActive -> "15-minute uninstall window open now."
                        state.enabled && isAdminActive -> "Locked — allowed once per month."
                        state.enabled -> "Protected. Enable Device Admin for full lock."
                        else -> "Allows uninstalling only once per month."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                text = when {
                    unlockWindowActive -> "Unlocked"
                    state.enabled -> "On"
                    else -> "Off"
                },
                active = state.enabled && !unlockWindowActive,
                warn = unlockWindowActive
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.enabled) {
                CompactButton(text = "Enable", onClick = onEnable, accent = true)
            }
            if (!isAdminActive && !unlockWindowActive) {
                CompactButton(
                    text = "Device admin",
                    onClick = {
                        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "Prevents uninstalling Focus Lock outside your monthly unlock pass."
                            )
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
            }
            if (state.enabled && !unlockWindowActive) {
                CompactButton(
                    text = if (canUseMonthly) "Monthly pass (1/1)" else "Used · ${state.nextAvailableLabel()}",
                    onClick = onRequestMonthlyUnlock,
                    enabled = canUseMonthly
                )
            }
        }
    }
}

/** Compact daily cap selector for distracting apps. */
@Composable
fun DailyLimitsCard(
    dailyLimits: Map<String, Int>,
    onSetLimit: (packageName: String, minutes: Int?) -> Unit
) {
    val popularApps = listOf(
        "Instagram" to "com.instagram.android",
        "YouTube" to "com.google.android.youtube",
        "Facebook" to "com.facebook.katana",
        "Snapchat" to "com.snapchat.android",
        "Reddit" to "com.reddit.frontpage"
    )
    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        popularApps.forEachIndexed { idx, (label, pkg) ->
            val currentCap = dailyLimits[pkg]
            if (idx > 0) Hairline(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = P.ink)
                    Text(
                        text = if (currentCap != null) "${currentCap}m / day" else "Unlimited",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (currentCap != null) P.accentDeep else P.mutedLight
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60).forEach { cap ->
                        FocusChip(
                            text = "${cap}m",
                            selected = currentCap == cap,
                            onClick = { onSetLimit(pkg, if (currentCap == cap) null else cap) }
                        )
                    }
                }
            }
        }
    }
}
