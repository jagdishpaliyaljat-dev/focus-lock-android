package com.focuslock.presentation.ui.rules

import com.focuslock.presentation.ui.theme.P
import android.content.Context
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.focuslock.presentation.ui.theme.P.canvas
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.inkSoft
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
import com.focuslock.presentation.viewmodel.RuleEditorViewModel
import kotlin.math.roundToInt

@Composable
fun RuleEditorScreen(
    ruleId: String?,
    pickedApps: List<String>? = null,
    pickedLocation: Triple<Double, Double, Int>? = null,
    onPickApps: (List<String>) -> Unit = {},
    onPickLocation: (lat: Double, lng: Double, radius: Int) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    viewModel: RuleEditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var domainInput by rememberSaveable(ruleId) { mutableStateOf("") }
    var packageInput by rememberSaveable(ruleId) { mutableStateOf("") }

    LaunchedEffect(ruleId) { viewModel.load(ruleId) }
    LaunchedEffect(pickedApps) { if (pickedApps != null) viewModel.setBlockedApps(pickedApps) }
    LaunchedEffect(pickedLocation) { pickedLocation?.let { viewModel.setLocation(it.first, it.second, it.third) } }
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    LaunchedEffect(state.id) {
        if (state.id != null) {
            domainInput = state.blockedDomains.joinToString(", ")
            packageInput = state.blockedApps.joinToString(", ")
        }
    }

    val appLabels = remember(state.blockedApps) {
        state.blockedApps.map { resolveAppLabel(context, it) }
    }
    val radius = state.radiusMeters.toFloatOrNull()?.coerceIn(30f, 2000f) ?: 200f
    val hasLocation = (state.latitude.toDoubleOrNull() ?: 0.0) != 0.0 ||
        (state.longitude.toDoubleOrNull() ?: 0.0) != 0.0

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
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Eyebrow(if (ruleId == null) "New place" else "Edit place")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (ruleId == null) "Set the boundary" else "Refine the boundary",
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
                SectionHeading(title = "The place", index = "01")
                Spacer(Modifier.height(10.dp))
                FocusCard(cornerRadius = 26.dp, contentPadding = 18.dp) {
                    FocusTextField(
                        value = state.name,
                        onValueChange = viewModel::updateName,
                        label = "Name this place",
                        placeholder = "Work, Library, Home…"
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(if (hasLocation) P.accentSoft else P.line, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = P.ink,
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
                                    "${"%.5f".format(state.latitude.toDoubleOrNull() ?: 0.0)}, ${"%.5f".format(state.longitude.toDoubleOrNull() ?: 0.0)}"
                                } else {
                                    "Pick a point on the map to begin."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                        CompactButton(
                            text = "Map",
                            onClick = {
                                onPickLocation(
                                    state.latitude.toDoubleOrNull() ?: 0.0,
                                    state.longitude.toDoubleOrNull() ?: 0.0,
                                    state.radiusMeters.toIntOrNull() ?: 200
                                )
                            },
                            icon = Icons.Rounded.Map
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
                            text = "${radius.roundToInt()} m",
                            style = MaterialTheme.typography.titleSmall,
                            color = P.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = radius,
                        onValueChange = { viewModel.updateRadius(it.roundToInt().toString()) },
                        valueRange = 30f..2000f,
                        colors = SliderDefaults.colors(
                            thumbColor = P.ink,
                            activeTrackColor = P.ink,
                            inactiveTrackColor = P.line,
                            activeTickColor = androidx.compose.ui.graphics.Color.Transparent,
                            inactiveTickColor = androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("30 m", style = MaterialTheme.typography.bodySmall, color = P.muted)
                        Spacer(Modifier.weight(1f))
                        Text("2 km", style = MaterialTheme.typography.bodySmall, color = P.muted)
                    }
                }

                Spacer(Modifier.height(26.dp))
                SectionHeading(title = "What to block", index = "02")
                Spacer(Modifier.height(10.dp))
                FocusCard(cornerRadius = 26.dp, contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(P.accentSoft, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = P.ink,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Apps",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            Text(
                                text = if (state.blockedApps.isEmpty()) {
                                    "Nothing selected yet"
                                } else {
                                    "${state.blockedApps.size} selected"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                        CompactButton(
                            text = if (state.blockedApps.isEmpty()) "Choose" else "Change",
                            onClick = { onPickApps(state.blockedApps) },
                            dark = state.blockedApps.isNotEmpty()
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
                        supportingText = "Separate multiple sites with commas."
                    )
                }

                Spacer(Modifier.height(26.dp))
                SectionHeading(title = "When it applies", index = "03")
                Spacer(Modifier.height(10.dp))
                FocusCard(cornerRadius = 26.dp, contentPadding = 18.dp) {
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
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Window",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = P.muted
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${formatMinutes(state.startMinute)} — ${formatMinutes(state.endMinute)}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = P.ink
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Triple("All day", 0, 1439),
                                    Triple("9 to 5", 9 * 60, 17 * 60),
                                    Triple("Evening", 18 * 60, 23 * 60)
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
                                text = "Quick presets keep things simple. Custom hours are coming next.",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }

                    if (!state.scheduleEnabled) {
                        Spacer(Modifier.height(14.dp))
                        Notice(
                            text = "This rule stays active every day, for as long as you're inside the radius.",
                            tone = NoticeTone.Warm
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Surface(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = P.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, P.line)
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
                                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal
                                        )
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    FocusTextField(
                                        value = state.longitude,
                                        onValueChange = viewModel::updateLongitude,
                                        label = "Longitude",
                                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal
                                        )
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
                                value = packageInput,
                                onValueChange = {
                                    packageInput = it
                                    viewModel.updateApps(it)
                                },
                                label = "Manual package names",
                                placeholder = "com.instagram.android, com.zhiliaoapp.musically",
                                singleLine = false,
                                minLines = 2,
                                supportingText = "Advanced. Typing here replaces the app picker selection."
                            )
                        }
                    }
                }

                if (state.error != null) {
                    Spacer(Modifier.height(16.dp))
                    Notice(text = state.error!!, tone = NoticeTone.Danger)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = P.canvas,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    FocusButton(
                        text = if (state.isSaving) "Saving…" else "Save this rule",
                        onClick = viewModel::save,
                        enabled = !state.isSaving
                    )
                }
            }
        }
    }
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
        color = if (selected) P.ink else P.surface,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, P.line)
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
    return String.format("%02d:%02d", h, m)
}
