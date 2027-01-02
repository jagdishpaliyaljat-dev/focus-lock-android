package com.focuslock.presentation.ui.settings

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val vpnRunning by FilteringVpnService.isRunning.collectAsStateWithLifecycle()

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            FilteringVpnService.start(context)
        }
        tick++
    }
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
            runCatching { backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val checks = remember(tick, vpnRunning) {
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
        val vpnPrepared = runCatching { android.net.VpnService.prepare(context) == null }.getOrDefault(false)
        val vpnActive = vpnPrepared && vpnRunning
        val vpnSubtitle = when {
            vpnActive -> "Active · filtering adult & custom domains"
            vpnPrepared -> "Permission granted · tap Fix to start"
            else -> "Filters adult & custom domains"
        }
        listOf(
            HealthCheck("Accessibility", "Blocks apps, Reels/Shorts & tamper pages", accessibility, Icons.Rounded.AccessibilityNew) {
                PermissionUtils.safeStartActivity(
                    context,
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                    Intent(Settings.ACTION_SETTINGS)
                )
            },
            HealthCheck("Overlay", "Displays lock & mindful pause screens", overlay, Icons.Rounded.Layers) {
                PermissionUtils.safeStartActivity(
                    context,
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    PermissionUtils.appSettingsIntent(context)
                )
            },
            HealthCheck("Usage access", "Enforces daily app time caps", usage, Icons.Rounded.Schedule) {
                PermissionUtils.safeStartActivity(
                    context,
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                    Intent(Settings.ACTION_SETTINGS)
                )
            },
            HealthCheck("Location", locationSubtitle, locationReady, Icons.Rounded.LocationOn) {
                when {
                    !hasFine -> runCatching {
                        locationLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }.onFailure { PermissionUtils.safeStartActivity(context, PermissionUtils.appSettingsIntent(context)) }
                    !hasBg -> runCatching {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        } else {
                            PermissionUtils.safeStartActivity(context, PermissionUtils.appSettingsIntent(context))
                        }
                    }.onFailure { PermissionUtils.safeStartActivity(context, PermissionUtils.appSettingsIntent(context)) }
                    !gpsOn -> PermissionUtils.safeStartActivity(
                        context,
                        PermissionUtils.locationSourceSettingsIntent(),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                }
            },
            HealthCheck("Battery unrestricted", "Prevents OS from killing protection", battery, Icons.Rounded.BatteryChargingFull) {
                PermissionUtils.openBatteryOptimizationSettings(context)
            },
            HealthCheck("DNS / VPN shield", vpnSubtitle, vpnActive, Icons.Rounded.VpnKey) {
                val prepare = runCatching { android.net.VpnService.prepare(context) }.getOrNull()
                if (prepare != null) {
                    runCatching { vpnPrepareLauncher.launch(prepare) }
                } else {
                    FilteringVpnService.start(context)
                    tick++
                }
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

/**
 * Compact card for Uninstall Protection enforcing a user-selected fixed weekly day
 * (e.g. Sunday, Monday) and single time window, plus the monthly 1/1 uninstall pass.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun UninstallProtectionCard(
    state: UninstallProtectionState,
    statusMessage: String? = null,
    onEnable: () -> Unit,
    onUpdateSchedule: (dayOfWeek: Int, startMinute: Int, endMinute: Int) -> Unit,
    onRequestMonthlyUnlock: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dpm = remember { context.getSystemService(DevicePolicyManager::class.java) }
    val adminComponent = remember { ComponentName(context, DeviceAdminReceiver::class.java) }
    var nowEpochMs by remember { mutableStateOf(System.currentTimeMillis()) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            nowEpochMs = System.currentTimeMillis()
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) nowEpochMs = System.currentTimeMillis()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isAdminActive = remember(nowEpochMs) {
        runCatching { dpm?.isAdminActive(adminComponent) == true }.getOrDefault(false)
    }

    val unlockWindowActive = state.isUnlockWindowActive(nowEpochMs)
    val inFixedWindow = state.isInFixedDayAndTime(nowEpochMs)
    val canUseMonthly = state.canUseMonthlyUnlock(nowEpochMs)
    val canRequestNow = inFixedWindow && canUseMonthly
    val canEditSchedule = state.canEditWindowNow(nowEpochMs)

    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Uninstall protection", style = MaterialTheme.typography.titleMedium, color = P.ink)
                Text(
                    text = when {
                        unlockWindowActive -> "15-minute uninstall pass is open now."
                        state.enabled && inFixedWindow && canUseMonthly -> "Uninstall window is open right now."
                        state.enabled -> "Allowed only on ${state.allowedScheduleLabel()}."
                        else -> "Pick a fixed day & time window before enabling."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unlockWindowActive || (state.enabled && inFixedWindow)) P.accentDeep else P.muted
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                text = when {
                    unlockWindowActive -> "Unlocked"
                    state.enabled && inFixedWindow -> "Window open"
                    state.enabled -> "Locked"
                    else -> "Off"
                },
                active = state.enabled && !unlockWindowActive,
                warn = unlockWindowActive || (state.enabled && inFixedWindow)
            )
        }

        Spacer(Modifier.height(14.dp))
        Hairline()
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fixed day",
                style = MaterialTheme.typography.labelMedium,
                color = P.inkSoft,
                modifier = Modifier.weight(1f)
            )
            if (!canEditSchedule) {
                Text(
                    text = "Locked until window",
                    style = MaterialTheme.typography.bodySmall,
                    color = P.mutedLight
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            com.focuslock.service.security.SecurityStateStore.ORDERED_DAYS.forEach { day ->
                val selected = state.allowedDayOfWeek == day
                val bg = when {
                    selected && canEditSchedule -> P.accentSoft
                    selected -> P.canvasAlt
                    else -> P.canvasAlt.copy(alpha = if (canEditSchedule) 0.7f else 0.35f)
                }
                val fg = when {
                    selected && canEditSchedule -> P.accentDeep
                    selected -> P.inkSoft
                    canEditSchedule -> P.muted
                    else -> P.mutedLight
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .clickable(enabled = canEditSchedule) {
                            onUpdateSchedule(day, state.windowStartMinute, state.windowEndMinute)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = com.focuslock.service.security.SecurityStateStore.dayShortLabel(day).take(2),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(P.canvasAlt.copy(alpha = if (canEditSchedule) 0.85f else 0.45f))
                    .clickable(enabled = canEditSchedule) { pickingStart = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("Start", style = MaterialTheme.typography.bodySmall, color = P.muted)
                Text(
                    text = com.focuslock.service.security.SecurityStateStore.formatMinute(state.windowStartMinute),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = if (canEditSchedule) P.ink else P.muted
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(P.canvasAlt.copy(alpha = if (canEditSchedule) 0.85f else 0.45f))
                    .clickable(enabled = canEditSchedule) { pickingEnd = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("End", style = MaterialTheme.typography.bodySmall, color = P.muted)
                Text(
                    text = com.focuslock.service.security.SecurityStateStore.formatMinute(state.windowEndMinute),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = if (canEditSchedule) P.ink else P.muted
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!state.enabled) {
                CompactButton(text = "Enable lock", onClick = onEnable, accent = true)
            }
            if (!isAdminActive && !unlockWindowActive) {
                CompactButton(
                    text = "Device admin",
                    onClick = {
                        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "Prevents uninstalling Focus Lock outside your fixed weekly day & time window."
                            )
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
            }
            if (state.enabled && !unlockWindowActive) {
                val label = when {
                    !canUseMonthly -> "Used · ${state.nextAvailableLabel()}"
                    inFixedWindow -> "Unlock uninstall (15m)"
                    else -> "Next: ${state.nextWindowLabel()}"
                }
                CompactButton(
                    text = label,
                    onClick = onRequestMonthlyUnlock,
                    enabled = canRequestNow,
                    accent = canRequestNow
                )
            }
        }
        if (statusMessage != null) {
            Spacer(Modifier.height(10.dp))
            com.focuslock.presentation.ui.components.Notice(
                text = statusMessage,
                tone = if (statusMessage.startsWith("Uninstall unlocked") || statusMessage.startsWith("Uninstall window set")) {
                    com.focuslock.presentation.ui.components.NoticeTone.Neutral
                } else {
                    com.focuslock.presentation.ui.components.NoticeTone.Warm
                }
            )
        }
    }

    if (pickingStart) {
        val pickerState = androidx.compose.material3.rememberTimePickerState(
            initialHour = state.windowStartMinute / 60,
            initialMinute = state.windowStartMinute % 60,
            is24Hour = true
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickingStart = false },
            containerColor = P.surfaceElevated,
            title = { Text("Uninstall start time", style = MaterialTheme.typography.headlineSmall, color = P.ink) },
            text = { androidx.compose.material3.TimePicker(state = pickerState) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val minute = pickerState.hour * 60 + pickerState.minute
                    onUpdateSchedule(state.allowedDayOfWeek, minute, state.windowEndMinute)
                    pickingStart = false
                }) { Text("Save", color = P.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pickingStart = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }

    if (pickingEnd) {
        val pickerState = androidx.compose.material3.rememberTimePickerState(
            initialHour = state.windowEndMinute / 60,
            initialMinute = state.windowEndMinute % 60,
            is24Hour = true
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickingEnd = false },
            containerColor = P.surfaceElevated,
            title = { Text("Uninstall end time", style = MaterialTheme.typography.headlineSmall, color = P.ink) },
            text = { androidx.compose.material3.TimePicker(state = pickerState) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val minute = pickerState.hour * 60 + pickerState.minute
                    onUpdateSchedule(state.allowedDayOfWeek, state.windowStartMinute, minute)
                    pickingEnd = false
                }) { Text("Save", color = P.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pickingEnd = false }) {
                    Text("Cancel", color = P.muted)
                }
            }
        )
    }
}

private val POPULAR_LIMIT_APPS = listOf(
    "Instagram" to "com.instagram.android",
    "YouTube" to "com.google.android.youtube",
    "Facebook" to "com.facebook.katana",
    "Snapchat" to "com.snapchat.android",
    "Reddit" to "com.reddit.frontpage"
)

/** Compact daily time cap and launch-count quota selector for distracting apps. */
@Composable
fun DailyLimitsCard(
    dailyLimits: Map<String, Int>,
    onSetLimit: (packageName: String, minutes: Int?) -> Unit,
    dailyLaunchLimits: Map<String, Int> = emptyMap(),
    onSetLaunchLimit: (packageName: String, launches: Int?) -> Unit = { _, _ -> }
) {
    FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
        POPULAR_LIMIT_APPS.forEachIndexed { idx, (label, pkg) ->
            val currentCap = dailyLimits[pkg]
            val currentOpens = dailyLaunchLimits[pkg]
            if (idx > 0) Hairline(modifier = Modifier.padding(vertical = 10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleSmall, color = P.ink)
                        val timeText = if (currentCap != null) "${currentCap}m/day" else "Unlimited"
                        val openText = if (currentOpens != null) " · ${currentOpens} opens" else ""
                        Text(
                            text = "$timeText$openText",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = if (currentCap != null || currentOpens != null) P.accentDeep else P.mutedLight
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Opens:", style = MaterialTheme.typography.bodySmall, color = P.mutedLight)
                    listOf(3, 5, 10).forEach { opens ->
                        FocusChip(
                            text = "${opens}x",
                            selected = currentOpens == opens,
                            onClick = { onSetLaunchLimit(pkg, if (currentOpens == opens) null else opens) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Collapsible selector letting users choose individual Mobile Settings features to block
 * (e.g. Developer options, Private DNS, Date & time, Reset options, Hotspot, Guest mode).
 * The main Settings homepage and Battery Optimization always stay accessible.
 */
@Composable
fun BlockedSettingsFeaturesCard(
    blockedFeatureIds: Set<String>,
    onlyDuringFocus: Boolean,
    examLockActive: Boolean,
    onToggleFeature: (String, Boolean) -> Unit,
    onApplyPreset: () -> Unit,
    onClearAll: () -> Unit,
    onSetOnlyDuringFocus: (Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val features = com.focuslock.service.security.BlockableSettingsFeature.entries
    val selectedCount = blockedFeatureIds.size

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
                    .background(if (selectedCount > 0) P.accentSoft else P.canvasAlt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (selectedCount > 0) P.accent else P.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Block Mobile Settings features",
                    style = MaterialTheme.typography.titleMedium,
                    color = P.ink
                )
                Text(
                    text = when {
                        selectedCount == 0 -> "Select features to lock (Developer, DNS, Reset…)"
                        onlyDuringFocus -> "$selectedCount of ${features.size} blocked · During focus"
                        else -> "$selectedCount of ${features.size} blocked · Always"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = if (selectedCount > 0) P.accentDeep else P.muted
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = P.muted
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Hairline()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusChip(
                        text = "Always",
                        selected = !onlyDuringFocus,
                        onClick = { onSetOnlyDuringFocus(false) }
                    )
                    FocusChip(
                        text = "During Focus",
                        selected = onlyDuringFocus,
                        onClick = { onSetOnlyDuringFocus(true) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactButton(
                        text = "Anti-bypass preset",
                        accent = true,
                        onClick = onApplyPreset
                    )
                    if (selectedCount > 0 && !examLockActive) {
                        CompactButton(
                            text = "Clear all",
                            onClick = onClearAll
                        )
                    }
                }
                Text(
                    text = if (examLockActive) {
                        "Hard Exam Lock active — selected Settings blocks cannot be turned off."
                    } else {
                        "Settings homepage and Battery Optimization always stay open."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (examLockActive) P.warn else P.mutedLight
                )
                features.forEachIndexed { idx, feature ->
                    val checked = feature.id in blockedFeatureIds
                    if (idx > 0) Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!examLockActive || !checked) {
                                    onToggleFeature(feature.id, !checked)
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = feature.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (checked) P.ink else P.inkSoft
                            )
                            Text(
                                text = feature.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        com.focuslock.presentation.ui.components.FocusToggle(
                            checked = checked,
                            onCheckedChange = { newVal ->
                                if (!examLockActive || newVal) {
                                    onToggleFeature(feature.id, newVal)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

