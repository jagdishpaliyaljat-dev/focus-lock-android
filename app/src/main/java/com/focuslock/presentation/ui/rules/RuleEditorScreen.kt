package com.focuslock.presentation.ui.rules

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.domain.model.WeekDay
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.FocusTextField
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.components.SectionHeading
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.RuleEditorViewModel

@Composable
fun RuleEditorScreen(
    ruleId: String?,
    pickedApps: List<String>? = null,
    pickedLocation: Triple<Double, Double, Int>? = null,
    onPickedAppsConsumed: () -> Unit = {},
    onPickedLocationConsumed: () -> Unit = {},
    onPickApps: (List<String>) -> Unit = {},
    onPickLocation: (lat: Double, lng: Double, radius: Int) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    viewModel: RuleEditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var pickingStartTime by remember { mutableStateOf(false) }
    var pickingEndTime by remember { mutableStateOf(false) }
    var domainInput by rememberSaveable(ruleId) { mutableStateOf("") }
    var keywordInput by rememberSaveable(ruleId) { mutableStateOf("") }
    var packageInput by rememberSaveable(ruleId) { mutableStateOf("") }
    var resumeTick by remember { mutableStateOf(0) }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(ruleId) { viewModel.load(ruleId) }
    LaunchedEffect(pickedApps) {
        if (pickedApps != null) {
            viewModel.setBlockedApps(pickedApps)
            packageInput = pickedApps.joinToString(", ")
            onPickedAppsConsumed()
        }
    }
    LaunchedEffect(pickedLocation) {
        pickedLocation?.let {
            viewModel.setLocation(it.first, it.second, it.third)
            onPickedLocationConsumed()
        }
    }
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    LaunchedEffect(state.id) {
        if (state.id != null) {
            domainInput = state.blockedDomains.joinToString(", ")
            keywordInput = state.blockedKeywords.joinToString(", ")
            packageInput = state.blockedApps.joinToString(", ")
        }
    }

    val labelCache = remember { mutableMapOf<String, String>() }
    val appLabels = remember(state.blockedApps) {
        state.blockedApps.map { pkg -> labelCache.getOrPut(pkg) { resolveAppLabel(context, pkg) } }
    }
    val hasLocation = (state.latitude.toDoubleOrNull() ?: 0.0) != 0.0 ||
        (state.longitude.toDoubleOrNull() ?: 0.0) != 0.0
    val locationWarning = remember(resumeTick) {
        when {
            !com.focuslock.util.PermissionUtils.isLocationServicesEnabled(context) ->
                "Device Location (GPS) is OFF — turn it on for place rules to work."
            com.focuslock.util.PermissionUtils.hasOnlyCoarseLocation(context) ->
                "Only Approximate location is granted — enable Precise location in Settings for 25m zones."
            !com.focuslock.util.PermissionUtils.hasFineLocation(context) ->
                "Precise location permission is missing — grant it on the map or in Settings."
            !com.focuslock.util.PermissionUtils.hasBackgroundLocation(context) ->
                "Set location permission to \"Allow all the time\" in Settings so rules trigger in the background."
            else -> null
        }
    }

    FocusBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Eyebrow(if (ruleId == null) "New rule" else "Edit rule")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (ruleId == null) "Create boundary" else "Refine boundary",
                        style = MaterialTheme.typography.headlineSmall,
                        color = P.ink
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 24.dp)
            ) {
                if (state.strengthenOnlyMode) {
                    Notice(
                        text = "Strengthen-only mode: you can add apps, websites, keywords, Wi-Fi, increase radius, add days, or extend time anytime. Removing or reducing is allowed during ${state.unlockWindowLabel}.",
                        tone = NoticeTone.Warm
                    )
                    Spacer(Modifier.height(14.dp))
                }
                SectionHeading(title = "Trigger")
                Spacer(Modifier.height(8.dp))
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    FocusTextField(
                        value = state.name,
                        onValueChange = viewModel::updateName,
                        label = "Rule name",
                        placeholder = "Work, Library, Sleep Focus…"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Where does it apply?",
                        style = MaterialTheme.typography.labelMedium,
                        color = P.inkSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    com.focuslock.presentation.ui.components.SegmentedBar(
                        options = listOf(
                            RuleTriggerType.LOCATION_OR_WIFI to "Place / Wi-Fi",
                            RuleTriggerType.SCHEDULE_ONLY to "Anywhere"
                        ),
                        selected = state.triggerType,
                        onSelect = viewModel::updateTriggerType
                    )
                    if (state.triggerType == RuleTriggerType.LOCATION_OR_WIFI) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(
                                        color = if (hasLocation) P.accentSoft else P.canvasAlt,
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = if (hasLocation) P.accentDeep else P.muted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasLocation) "Location set" else "No location yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = P.ink
                                )
                                Text(
                                    text = if (hasLocation) {
                                        String.format(java.util.Locale.US, "%.5f, %.5f", state.latitude.toDoubleOrNull() ?: 0.0, state.longitude.toDoubleOrNull() ?: 0.0)
                                    } else {
                                        "Pick a point on the map."
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = P.muted
                                )
                            }
                            CompactButton(
                                text = "Map",
                                onClick = {
                                    onPickLocation(
                                        state.latitude.toDoubleOrNull() ?: 0.0,
                                        state.longitude.toDoubleOrNull() ?: 0.0,
                                        state.radiusMeters.toIntOrNull() ?: 15
                                    )
                                },
                                icon = Icons.Rounded.Map,
                                dark = !hasLocation
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Hairline()
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Radius",
                                style = MaterialTheme.typography.bodyMedium,
                                color = P.inkSoft,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${state.radiusMeters} m",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                color = P.ink,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(10, 15, 25, 50, 100, 200, 500).forEach { option ->
                                FocusChip(
                                    text = "${option}m",
                                    selected = state.radiusMeters == option.toString(),
                                    onClick = { viewModel.updateRadius(option.toString()) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Small zones (10–25m, incl. 15m) use a 100m wake-up geofence plus high-accuracy GPS verification. Add Wi-Fi below for instant indoor backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.muted
                        )
                        if (locationWarning != null) {
                            Spacer(Modifier.height(10.dp))
                            Notice(text = locationWarning, tone = NoticeTone.Warm)
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Active everywhere during the schedule below — ideal for sleep or study windows with zero GPS battery drain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.accentDeep
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                val isAllowlist = state.ruleMode == com.focuslock.domain.model.RuleMode.ALLOWLIST
                SectionHeading(title = if (isAllowlist) "Allowed apps (Study Room)" else "What to block")
                Spacer(Modifier.height(10.dp))
                FocusCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                    Text(
                        text = "Rule mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = P.inkSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    com.focuslock.presentation.ui.components.SegmentedBar(
                        options = listOf(
                            com.focuslock.domain.model.RuleMode.BLOCKLIST to "Block selected",
                            com.focuslock.domain.model.RuleMode.ALLOWLIST to "Allow only"
                        ),
                        selected = state.ruleMode,
                        onSelect = viewModel::updateRuleMode
                    )
                    if (isAllowlist) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Study Room mode: ONLY the apps below open. Every other app stays locked. Phone, Emergency calls, Keyboard & safe Settings always stay accessible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.accentDeep
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Hairline()
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(P.accentSoft, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = P.accentDeep,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAllowlist) "Allowed apps" else "Blocked apps",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            Text(
                                text = if (state.blockedApps.isEmpty()) {
                                    if (isAllowlist) "Only phone & essential apps open" else "Nothing selected yet"
                                } else {
                                    if (isAllowlist) "${state.blockedApps.size} allowed" else "${state.blockedApps.size} blocked"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = P.muted
                            )
                        }
                        CompactButton(
                            text = if (state.blockedApps.isEmpty()) "Choose" else "Change",
                            onClick = { onPickApps(state.blockedApps) },
                            accent = state.blockedApps.isNotEmpty()
                        )
                    }
                    if (appLabels.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = appLabels.take(4).joinToString("  ·  ") +
                                if (appLabels.size > 4) "  +${appLabels.size - 4}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = P.inkSoft,
                            maxLines = 2
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "One-tap categories",
                        style = MaterialTheme.typography.labelSmall,
                        color = P.muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.focuslock.domain.model.AppCategories.ALL.forEach { category ->
                            val allIncluded = category.packages.all { it in state.blockedApps }
                            FocusChip(
                                text = category.label,
                                selected = allIncluded,
                                onClick = { viewModel.addAppCategory(category.packages) }
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Hairline()
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = P.inkSoft,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Websites",
                            style = MaterialTheme.typography.titleSmall,
                            color = P.ink
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    FocusTextField(
                        value = domainInput,
                        onValueChange = {
                            domainInput = it
                            viewModel.updateDomains(it)
                        },
                        placeholder = "youtube.com, reddit.com",
                        supportingText = "Separate multiple domains with commas."
                    )
                }

                Spacer(Modifier.height(24.dp))
                SectionHeading(title = "When it applies", index = "03")
                Spacer(Modifier.height(10.dp))
                FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use a time window",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (state.scheduleEnabled) {
                                    "Only on selected days and hours."
                                } else {
                                    "Always active while you're here."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                        FocusToggle(
                            checked = state.scheduleEnabled,
                            onCheckedChange = viewModel::setScheduleEnabled
                        )
                    }

                    AnimatedVisibility(
                        visible = state.scheduleEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = "DAYS",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                color = P.muted
                            )
                            Spacer(Modifier.height(9.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WeekDay.entries.forEach { day ->
                                    DayChip(
                                        day = day,
                                        selected = day in state.selectedDays,
                                        onClick = { viewModel.toggleDay(day) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Eyebrow("Lock time window")
                                if (state.startMinute > state.endMinute) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = P.accentSoft
                                    ) {
                                        Text(
                                            text = "OVERNIGHT",
                                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                            color = P.accentDeep,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TimePickerTile(
                                    label = "Start",
                                    time = formatMinutes(state.startMinute),
                                    onClick = { pickingStartTime = true },
                                    modifier = Modifier.weight(1f)
                                )
                                TimePickerTile(
                                    label = "End",
                                    time = formatMinutes(state.endMinute),
                                    onClick = { pickingEndTime = true },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    Triple("All day", 0, 1439),
                                    Triple("9 to 5", 9 * 60, 17 * 60),
                                    Triple("Evening", 18 * 60, 23 * 60),
                                    Triple("Night", 22 * 60, 6 * 60)
                                ).forEach { (label, start, end) ->
                                    FocusChip(
                                        text = label,
                                        selected = state.startMinute == start && state.endMinute == end,
                                        onClick = { viewModel.setScheduleWindow(start, end) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Locked only at this place during these hours. Outside this window or at another place, this rule stays off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }

                    if (!state.scheduleEnabled) {
                        Spacer(Modifier.height(14.dp))
                        Notice(
                            text = "Active every day for as long as you're inside the radius.",
                            tone = NoticeTone.Warm
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Surface(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = P.surface,
                    border = BorderStroke(1.dp, P.line),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "More controls",
                            style = MaterialTheme.typography.labelMedium,
                            color = P.inkSoft,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = P.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showAdvanced,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        FocusCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    FocusTextField(
                                        value = state.latitude,
                                        onValueChange = viewModel::updateLatitude,
                                        label = "Latitude",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    FocusTextField(
                                        value = state.longitude,
                                        onValueChange = viewModel::updateLongitude,
                                        label = "Longitude",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            FocusTextField(
                                value = state.wifiSsid,
                                onValueChange = viewModel::updateWifi,
                                label = "Wi-Fi backup",
                                placeholder = "Office_WiFi",
                                supportingText = "Optional. Helps indoors when GPS is weak."
                            )
                            Spacer(Modifier.height(14.dp))
                            FocusTextField(
                                value = keywordInput,
                                onValueChange = {
                                    keywordInput = it
                                    viewModel.updateKeywords(it)
                                },
                                label = "Blocked URL keywords",
                                placeholder = "reels, shorts, betting, casino",
                                singleLine = false,
                                minLines = 2,
                                supportingText = "Optional. Local VPN blocks any domain containing these keywords."
                            )
                            Spacer(Modifier.height(14.dp))
                            FocusTextField(
                                value = packageInput,
                                onValueChange = {
                                    packageInput = it
                                    viewModel.updateApps(it)
                                },
                                label = "Manual package names",
                                placeholder = "com.instagram.android, com.zhiliaoapp.musically",
                                singleLine = false,
                                minLines = 2,
                                supportingText = "Advanced. Replaces the app picker selection."
                            )
                        }
                    }
                }

                if (state.pendingNotice != null) {
                    Spacer(Modifier.height(16.dp))
                    Notice(text = state.pendingNotice!!, tone = NoticeTone.Warm)
                }

                if (state.error != null) {
                    Spacer(Modifier.height(16.dp))
                    Notice(text = state.error!!, tone = NoticeTone.Danger)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(P.canvas)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Hairline()
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    FocusButton(
                        text = if (state.isSaving) "Saving…" else "Save this rule",
                        onClick = viewModel::save,
                        enabled = !state.isSaving
                    )
                }
            }
        }
    }

    if (pickingStartTime) {
        TimePickerDialog(
            title = "Start time",
            initialMinuteOfDay = state.startMinute,
            onDismiss = { pickingStartTime = false },
            onConfirm = { minute ->
                viewModel.setStartMinute(minute)
                pickingStartTime = false
            }
        )
    }

    if (pickingEndTime) {
        TimePickerDialog(
            title = "End time",
            initialMinuteOfDay = state.endMinute,
            onDismiss = { pickingEndTime = false },
            onConfirm = { minute ->
                viewModel.setEndMinute(minute)
                pickingEndTime = false
            }
        )
    }
}

@Composable
private fun TimePickerTile(
    label: String,
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = P.canvasAlt,
        border = BorderStroke(1.dp, P.line),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = P.muted,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Eyebrow(label, color = P.muted)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = time,
                style = MaterialTheme.typography.headlineSmall.tabular(),
                color = P.ink
            )
        }
    }
}

@Composable
private fun TimePickerDialog(
    title: String,
    initialMinuteOfDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val context = LocalContext.current
    val use24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val pickerState = rememberTimePickerState(
        initialHour = (initialMinuteOfDay / 60).coerceIn(0, 23),
        initialMinute = (initialMinuteOfDay % 60).coerceIn(0, 59),
        is24Hour = use24Hour
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.surface,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = P.ink
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) {
                Text("Set time", color = P.ink, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = P.muted)
            }
        }
    )
}

@Composable
private fun DayChip(
    day: WeekDay,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) P.hero else P.surface,
        border = BorderStroke(1.dp, if (selected) P.heroLine else P.line),
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = day.displayName.take(2),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) P.accent else P.muted,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

private fun resolveAppLabel(context: Context, packageName: String): String {
    return runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() })
}

private fun formatMinutes(minuteOfDay: Int): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    return String.format(java.util.Locale.US, "%02d:%02d", h, m)
}
