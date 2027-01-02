package com.focuslock.presentation.ui.settings

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.BuildConfig
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.FocusSpacing
import com.focuslock.presentation.ui.components.FocusTextField
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.GroupedSection
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.MinimalRow
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.StatusPill
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.SettingsViewModel
import com.focuslock.service.FilteringVpnService
import com.focuslock.util.PermissionUtils

@Composable
fun SettingsScreen(
    onOpenLockScreenPreview: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val pinChallengePending by viewModel.pinChallengePending.collectAsStateWithLifecycle()
    val activeRules by viewModel.activeRuleCount.collectAsStateWithLifecycle()
    val uninstallState by viewModel.uninstallProtection.collectAsStateWithLifecycle()
    val focusPrefs by viewModel.focusModePrefs.collectAsStateWithLifecycle()
    val vpnRunning by FilteringVpnService.isRunning.collectAsStateWithLifecycle()
    val vpnError by FilteringVpnService.lastError.collectAsStateWithLifecycle()
    val launcherPrefs by viewModel.studentLauncherPrefs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDefaultHome by remember {
        mutableStateOf(com.focuslock.presentation.ui.launcher.StudentLauncherHelper.isDefaultLauncher(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultHome = com.focuslock.presentation.ui.launcher.StudentLauncherHelper.isDefaultLauncher(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val homeRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultHome = com.focuslock.presentation.ui.launcher.StudentLauncherHelper.isDefaultLauncher(context)
        if (!isDefaultHome) {
            com.focuslock.presentation.ui.launcher.StudentLauncherHelper.openDefaultLauncherSettings(context)
        }
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            FilteringVpnService.start(context)
        }
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FocusSpacing.ScreenHorizontal)
                .padding(top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            BrandMark()
            ScreenHeader(
                eyebrow = "Preferences",
                title = "Settings",
                subtitle = "Calm controls, protected by your unlock window."
            )

            if (pinChallengePending != null) {
                var challengePin by remember { mutableStateOf("") }
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp, borderColor = P.accent.copy(alpha = 0.4f)) {
                    Text("Confirm current PIN", style = MaterialTheme.typography.titleMedium, color = P.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("Required before this protected change.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                    Spacer(Modifier.height(12.dp))
                    FocusTextField(
                        value = challengePin,
                        onValueChange = { challengePin = it.filter { c -> c.isDigit() }.take(8) },
                        label = "Current PIN",
                        placeholder = "Enter PIN"
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactButton(text = "Confirm", onClick = { viewModel.confirmPinChallenge(challengePin) }, accent = true)
                        CompactButton(text = "Cancel", onClick = { viewModel.dismissPinChallenge() })
                    }
                }
            }

            message?.let { msg ->
                Notice(text = msg, tone = NoticeTone.Warm)
            }

            vpnError?.let { err ->
                Notice(text = err, tone = NoticeTone.Danger)
            }

            // 1. System Health (auto-collapses when all ready)
            SystemHealthCard(
                activeRules = activeRules,
                onRecheck = { viewModel.refreshProtectionState() }
            )

            // 1b. Student Launcher (optional text-only Home mode)
            GroupedSection(title = "Student Launcher") {
                MinimalRow(
                    title = "iOS / Student Home mode",
                    subtitle = if (isDefaultHome) "Active default Home app · dynamic hiding" else "iPhone-style glass Home or Minimal Text",
                    icon = Icons.Rounded.Home,
                    iconTint = P.accent,
                    iconBg = P.accentSoft,
                    onClick = { com.focuslock.presentation.ui.launcher.StudentLauncherHelper.openLauncherPreview(context) },
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactButton(
                                text = "Open",
                                onClick = { com.focuslock.presentation.ui.launcher.StudentLauncherHelper.openLauncherPreview(context) }
                            )
                            if (isDefaultHome) {
                                StatusPill(text = "Default", active = true)
                            } else {
                                CompactButton(
                                    text = "Set",
                                    accent = true,
                                    onClick = {
                                        val intent = com.focuslock.presentation.ui.launcher.StudentLauncherHelper.createDefaultLauncherIntent(context)
                                        if (intent != null) {
                                            runCatching { homeRoleLauncher.launch(intent) }
                                                .onFailure {
                                                    com.focuslock.presentation.ui.launcher.StudentLauncherHelper.openDefaultLauncherSettings(context)
                                                }
                                        } else {
                                            com.focuslock.presentation.ui.launcher.StudentLauncherHelper.openDefaultLauncherSettings(context)
                                        }
                                    }
                                )
                            }
                        }
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Hide blocked apps in drawer",
                    subtitle = "Keeps distracting apps out of sight while focusing",
                    icon = Icons.Rounded.VisibilityOff,
                    trailing = {
                        FocusToggle(
                            checked = launcherPrefs.hideBlockedInDrawer,
                            onCheckedChange = viewModel::setLauncherHideBlocked
                        )
                    }
                )
            }

            // 2. Shields & Filtering
            GroupedSection(title = "Shields & Filtering") {
                MinimalRow(
                    title = "Website & DNS filter",
                    subtitle = if (vpnRunning) {
                        "Active · filtering adult sites, domains & keywords"
                    } else {
                        "Off · tap On to filter browsers on-device"
                    },
                    icon = Icons.Rounded.VpnKey,
                    iconTint = P.accent,
                    iconBg = P.accentSoft,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactButton(
                                text = if (vpnRunning) "Active" else "On",
                                accent = true,
                                onClick = {
                                    FilteringVpnService.clearError()
                                    val prepare = runCatching { android.net.VpnService.prepare(context) }.getOrNull()
                                    if (prepare != null) {
                                        runCatching { vpnPrepareLauncher.launch(prepare) }
                                    } else {
                                        FilteringVpnService.start(context)
                                    }
                                }
                            )
                            CompactButton(
                                text = "Off",
                                onClick = {
                                    FilteringVpnService.clearError()
                                    FilteringVpnService.stop(context)
                                }
                            )
                        }
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Adult content shield",
                    subtitle = "Always on · SafeSearch enforced",
                    icon = Icons.Rounded.Shield,
                    iconTint = P.accent,
                    iconBg = P.accentSoft,
                    trailing = { StatusPill(text = "Always on", active = true) }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Block Reels & Shorts",
                    subtitle = "YouTube Shorts, IG Reels/Explore & FB Reels",
                    icon = Icons.Rounded.PlayArrow,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.shortFormBlockerEnabled,
                            onCheckedChange = viewModel::setShortFormBlockerEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Notification Shield",
                    subtitle = "Mute blocked apps during focus sessions",
                    icon = Icons.Rounded.Notifications,
                    onClick = {
                        PermissionUtils.safeStartActivity(
                            context,
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                            Intent(Settings.ACTION_SETTINGS)
                        )
                    },
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.notificationShieldEnabled,
                            onCheckedChange = viewModel::setNotificationShieldEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Mindful breathing pause",
                    subtitle = "10-second pause before opening limited apps",
                    icon = Icons.Rounded.SelfImprovement,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.mindfulPauseEnabled,
                            onCheckedChange = viewModel::setMindfulPauseEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Focus alerts",
                    subtitle = "Permission warnings & milestone updates",
                    icon = Icons.Rounded.Notifications,
                    trailing = {
                        FocusToggle(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = viewModel::updateNotifications
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "YouTube Study-Only",
                    subtitle = "Hide Shorts, Home feed & Comments; keep search/playlists",
                    icon = Icons.Rounded.PlayArrow,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.youtubeStudyOnlyEnabled,
                            onCheckedChange = viewModel::setYoutubeStudyOnlyEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Store install lock",
                    subtitle = "Block Play Store & Galaxy Store during study/focus",
                    icon = Icons.Rounded.Lock,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.storeLockEnabled,
                            onCheckedChange = viewModel::setStoreLockEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "VPN & Private DNS shield",
                    subtitle = "Block competing VPNs, Tor & chrome://flags",
                    icon = Icons.Rounded.Shield,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.vpnBypassGuardEnabled,
                            onCheckedChange = viewModel::setVpnBypassGuardEnabled
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Auto DND Sync",
                    subtitle = "Priority DND during focus/study (calls & alarms stay ON)",
                    icon = Icons.Rounded.Notifications,
                    onClick = { com.focuslock.util.DndHelper.openDndAccessSettings(context) },
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.autoDndEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !com.focuslock.util.DndHelper.hasDndAccess(context)) {
                                    com.focuslock.util.DndHelper.openDndAccessSettings(context)
                                }
                                viewModel.setAutoDndEnabled(enabled)
                            }
                        )
                    }
                )
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Bedtime Shield",
                    subtitle = "Strict lock ${com.focuslock.service.security.SecurityStateStore.formatMinute(focusPrefs.bedtimeStartMinute)}–${com.focuslock.service.security.SecurityStateStore.formatMinute(focusPrefs.bedtimeEndMinute)} every night",
                    icon = Icons.Rounded.Schedule,
                    trailing = {
                        FocusToggle(
                            checked = focusPrefs.bedtimeShieldEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setBedtimeShield(enabled, focusPrefs.bedtimeStartMinute, focusPrefs.bedtimeEndMinute)
                            }
                        )
                    }
                )
            }

            // 2a. Selective Mobile Settings Feature Blocker
            BlockedSettingsFeaturesCard(
                blockedFeatureIds = focusPrefs.blockedSettingsFeatures,
                onlyDuringFocus = focusPrefs.settingsFeaturesOnlyDuringFocus,
                examLockActive = focusPrefs.isExamLockActive(),
                onToggleFeature = viewModel::toggleBlockedSettingsFeature,
                onApplyPreset = viewModel::applySettingsAntiBypassPreset,
                onClearAll = viewModel::clearBlockedSettingsFeatures,
                onSetOnlyDuringFocus = viewModel::setSettingsFeaturesOnlyDuringFocus
            )

            // 2b. Study Website Allowlist
            var allowlistInput by remember(focusPrefs.allowedWebsites) {
                mutableStateOf(focusPrefs.allowedWebsites.sorted().joinToString(", "))
            }
            FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Study Website Allowlist", style = MaterialTheme.typography.titleMedium, color = P.ink)
                        Text(
                            text = if (focusPrefs.websiteAllowlistEnabled) {
                                "ON · only listed study domains open"
                            } else {
                                "OFF · block everything except study sites when ON"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                    }
                    FocusToggle(
                        checked = focusPrefs.websiteAllowlistEnabled,
                        onCheckedChange = viewModel::setWebsiteAllowlistEnabled
                    )
                }
                Spacer(Modifier.height(10.dp))
                FocusTextField(
                    value = allowlistInput,
                    onValueChange = { allowlistInput = it },
                    placeholder = "ncert.nic.in, khanacademy.org, pw.live"
                )
                Spacer(Modifier.height(8.dp))
                CompactButton(
                    text = "Save allowlist",
                    accent = true,
                    onClick = { viewModel.setAllowedWebsites(allowlistInput) }
                )
            }

            // 3. Daily App Limits & Launch Quotas
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DAILY APP LIMITS & OPENS",
                        style = MaterialTheme.typography.labelSmall,
                        color = P.muted,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Uses Usage Access",
                        style = MaterialTheme.typography.bodySmall,
                        color = P.mutedLight
                    )
                }
                DailyLimitsCard(
                    dailyLimits = focusPrefs.dailyLimits,
                    onSetLimit = viewModel::setDailyLimit,
                    dailyLaunchLimits = focusPrefs.dailyLaunchLimits,
                    onSetLaunchLimit = viewModel::setDailyLaunchLimit
                )
            }

            // 4. Unlock Window & Security
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "SECURITY & ACCESS",
                    style = MaterialTheme.typography.labelSmall,
                    color = P.muted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                val unlockWindowMessage by viewModel.unlockWindowMessage.collectAsStateWithLifecycle()
                val uninstallMessage by viewModel.uninstallMessage.collectAsStateWithLifecycle()
                var clockTick by remember { mutableStateOf(0) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    while (true) {
                        kotlinx.coroutines.delay(15_000L)
                        clockTick++
                    }
                }
                val isDailyWindowOpen = remember(settings, clockTick) { settings.isInUnlockWindow() }
                var pickingUnlockStart by remember { mutableStateOf(false) }
                var pickingUnlockEnd by remember { mutableStateOf(false) }

                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily unlock window", style = MaterialTheme.typography.titleMedium, color = P.ink)
                            Text("Changes allowed only in this window.", style = MaterialTheme.typography.bodySmall, color = P.muted)
                        }
                        StatusPill(
                            text = if (isDailyWindowOpen) "Open now" else "Locked",
                            active = isDailyWindowOpen
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    Modifier
                                        .background(P.canvasAlt.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                )
                                .clickable { pickingUnlockStart = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Start", style = MaterialTheme.typography.bodySmall, color = P.muted)
                            Text(
                                text = com.focuslock.service.security.SecurityStateStore.formatMinute(settings.unlockWindowStartMinuteOfDay),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = P.ink
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(P.canvasAlt.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { pickingUnlockEnd = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("End", style = MaterialTheme.typography.bodySmall, color = P.muted)
                            Text(
                                text = com.focuslock.service.security.SecurityStateStore.formatMinute(settings.unlockWindowEndMinuteOfDay),
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = P.ink
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusChip(
                            text = "20:00–20:30",
                            selected = settings.unlockWindowStartMinuteOfDay == 20 * 60 && settings.unlockWindowEndMinuteOfDay == 20 * 60 + 30,
                            onClick = { viewModel.updateUnlockWindow(20 * 60, 20 * 60 + 30) }
                        )
                        FocusChip(
                            text = "21:00–21:30",
                            selected = settings.unlockWindowStartMinuteOfDay == 21 * 60 && settings.unlockWindowEndMinuteOfDay == 21 * 60 + 30,
                            onClick = { viewModel.updateUnlockWindow(21 * 60, 21 * 60 + 30) }
                        )
                    }
                    unlockWindowMessage?.let { uwMsg ->
                        Spacer(Modifier.height(10.dp))
                        Notice(text = uwMsg, tone = if (uwMsg.startsWith("Unlock window updated")) NoticeTone.Neutral else NoticeTone.Warm)
                    }
                }

                if (pickingUnlockStart) {
                    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                    val pickerState = androidx.compose.material3.rememberTimePickerState(
                        initialHour = settings.unlockWindowStartMinuteOfDay / 60,
                        initialMinute = settings.unlockWindowStartMinuteOfDay % 60,
                        is24Hour = true
                    )
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { pickingUnlockStart = false },
                        containerColor = P.surfaceElevated,
                        title = { Text("Unlock start time", style = MaterialTheme.typography.headlineSmall, color = P.ink) },
                        text = {
                            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                            androidx.compose.material3.TimePicker(state = pickerState)
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                val min = pickerState.hour * 60 + pickerState.minute
                                viewModel.updateUnlockWindow(min, settings.unlockWindowEndMinuteOfDay)
                                pickingUnlockStart = false
                            }) { Text("Save", color = P.accent) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { pickingUnlockStart = false }) {
                                Text("Cancel", color = P.muted)
                            }
                        }
                    )
                }

                if (pickingUnlockEnd) {
                    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                    val pickerState = androidx.compose.material3.rememberTimePickerState(
                        initialHour = settings.unlockWindowEndMinuteOfDay / 60,
                        initialMinute = settings.unlockWindowEndMinuteOfDay % 60,
                        is24Hour = true
                    )
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { pickingUnlockEnd = false },
                        containerColor = P.surfaceElevated,
                        title = { Text("Unlock end time", style = MaterialTheme.typography.headlineSmall, color = P.ink) },
                        text = {
                            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                            androidx.compose.material3.TimePicker(state = pickerState)
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                val min = pickerState.hour * 60 + pickerState.minute
                                viewModel.updateUnlockWindow(settings.unlockWindowStartMinuteOfDay, min)
                                pickingUnlockEnd = false
                            }) { Text("Save", color = P.accent) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { pickingUnlockEnd = false }) {
                                Text("Cancel", color = P.muted)
                            }
                        }
                    )
                }

                var showCommitmentDialog by remember { mutableStateOf(false) }
                var commitmentTyped by remember { mutableStateOf("") }
                var commitmentError by remember { mutableStateOf<String?>(null) }

                UninstallProtectionCard(
                    state = uninstallState,
                    statusMessage = uninstallMessage,
                    onEnable = viewModel::enableUninstallProtection,
                    onUpdateSchedule = viewModel::updateUninstallSchedule,
                    onRequestMonthlyUnlock = {
                        commitmentTyped = ""
                        commitmentError = null
                        showCommitmentDialog = true
                    }
                )

                if (showCommitmentDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showCommitmentDialog = false },
                        containerColor = P.surfaceElevated,
                        title = {
                            Text("Commitment check", style = MaterialTheme.typography.headlineSmall, color = P.ink)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Type the exact phrase below (pasting is blocked) to confirm:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = P.muted
                                )
                                Text(
                                    text = com.focuslock.service.security.PolicyGuard.COMMITMENT_PHRASE,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = P.accentDeep
                                )
                                FocusTextField(
                                    value = commitmentTyped,
                                    onValueChange = { incoming ->
                                        // Block bulk paste: allow only incremental typing or deletions.
                                        if (incoming.length - commitmentTyped.length <= 2) {
                                            commitmentTyped = incoming
                                            commitmentError = null
                                        } else {
                                            commitmentError = "Pasting is disabled. Type it manually."
                                        }
                                    },
                                    placeholder = "Type phrase here…"
                                )
                                commitmentError?.let { err ->
                                    Text(text = err, style = MaterialTheme.typography.bodySmall, color = P.danger)
                                }
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                enabled = com.focuslock.service.security.PolicyGuard.isCommitmentMatch(commitmentTyped),
                                onClick = {
                                    showCommitmentDialog = false
                                    viewModel.requestMonthlyUninstallUnlock(context)
                                }
                            ) { Text("Confirm", color = P.accent) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { showCommitmentDialog = false }) {
                                Text("Stay focused", color = P.muted)
                            }
                        }
                    )
                }

                // Hard Exam Lock (strictly extendable 7d / 15d / 30d lock)
                val examLockActive = focusPrefs.isExamLockActive()
                val examDateLabel = remember(focusPrefs.examLockUntilEpochMs) {
                    if (focusPrefs.examLockUntilEpochMs > 0L) {
                        java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH)
                            .format(java.util.Date(focusPrefs.examLockUntilEpochMs))
                    } else ""
                }
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hard Exam Lock", style = MaterialTheme.typography.titleMedium, color = P.ink)
                            Text(
                                text = if (examLockActive) {
                                    "STRICT LOCKED until $examDateLabel (extend only)"
                                } else {
                                    "Locks uninstall, unlock window & PIN until target date"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (examLockActive) P.danger else P.muted
                            )
                        }
                        if (examLockActive) {
                            StatusPill(text = "Locked", active = true)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 15, 30).forEach { days ->
                            FocusChip(
                                text = if (examLockActive) "+${days}d" else "${days}d lock",
                                selected = false,
                                onClick = { viewModel.startExamLock(days) }
                            )
                        }
                    }
                }

                var pinInput by remember { mutableStateOf("") }
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Accountability PIN", style = MaterialTheme.typography.titleMedium, color = P.ink)
                            Text(
                                text = if (settings.accountabilityPinHash != null) "PIN enabled (hashed)" else "Optional extra lock for settings changes",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FocusTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                        label = "",
                        placeholder = "Set 4–8 digit PIN"
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactButton(
                            text = "Save PIN",
                            accent = true,
                            onClick = {
                                viewModel.setPin(pinInput)
                                pinInput = ""
                            }
                        )
                        if (settings.accountabilityPinHash != null) {
                            CompactButton(text = "Clear PIN", onClick = viewModel::clearPin)
                        }
                    }
                }
            }

            // 5. Previews & About
            var savedCrashReport by remember {
                mutableStateOf(com.focuslock.util.CrashReporter.readLastCrash(context))
            }
            var showCrashDialog by remember { mutableStateOf(false) }

            GroupedSection(title = "Tools & About") {
                MinimalRow(
                    title = "Preview lock screen",
                    subtitle = "See how a blocked app looks",
                    icon = Icons.Rounded.Lock,
                    showChevron = true,
                    onClick = onOpenLockScreenPreview
                )
                if (savedCrashReport != null) {
                    Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                    MinimalRow(
                        title = "Last crash report",
                        subtitle = "Tap to view or copy error details",
                        icon = Icons.Rounded.WarningAmber,
                        iconTint = P.danger,
                        iconBg = P.dangerSoft,
                        showChevron = true,
                        onClick = { showCrashDialog = true }
                    )
                }
                Hairline(modifier = Modifier.padding(start = 62.dp, end = 16.dp))
                MinimalRow(
                    title = "Version",
                    icon = Icons.Rounded.Schedule,
                    trailing = {
                        Text(
                            text = BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = P.muted
                        )
                    }
                )
            }

            if (showCrashDialog) {
                savedCrashReport?.let { report ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showCrashDialog = false },
                        containerColor = P.surfaceElevated,
                        title = {
                            Text(
                                text = "Last crash report",
                                style = MaterialTheme.typography.headlineSmall,
                                color = P.ink
                            )
                        },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                Text(
                                    text = report.take(2500),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    ),
                                    color = P.inkSoft
                                )
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                val copied = com.focuslock.util.CrashReporter.copyToClipboard(context, report)
                                android.widget.Toast.makeText(
                                    context,
                                    if (copied) "Crash report copied" else "Could not copy crash report",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                showCrashDialog = false
                            }) { Text("Copy report", color = P.accent) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                com.focuslock.util.CrashReporter.clearLastCrash(context)
                                savedCrashReport = null
                                showCrashDialog = false
                            }) { Text("Clear", color = P.muted) }
                        }
                    )
                }
            }
        }
    }
}
