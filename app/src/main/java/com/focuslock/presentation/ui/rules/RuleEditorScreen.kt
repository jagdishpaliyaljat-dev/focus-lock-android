package com.focuslock.presentation.ui.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.WeekDay
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.components.GlassCard
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy800
import com.focuslock.presentation.ui.theme.Navy900
import com.focuslock.presentation.ui.theme.Navy950
import com.focuslock.presentation.viewmodel.RuleEditorViewModel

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

    LaunchedEffect(ruleId) { viewModel.load(ruleId) }
    LaunchedEffect(pickedApps) { if (pickedApps != null) viewModel.setBlockedApps(pickedApps) }
    LaunchedEffect(pickedLocation) { pickedLocation?.let { viewModel.setLocation(it.first, it.second, it.third) } }
    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy950, Color(0xFF0F1A2E), Navy950)))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = if (ruleId == null) "New Rule" else "Edit Rule",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rule Details", style = MaterialTheme.typography.titleMedium, color = Color.White)
                LabeledField("Rule name", state.name, viewModel::updateName, "e.g. Work, Library")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { LabeledField("Latitude", state.latitude, viewModel::updateLatitude, "0.0") }
                    Box(Modifier.weight(1f)) { LabeledField("Longitude", state.longitude, viewModel::updateLongitude, "0.0") }
                }
                LabeledField("Radius (30-2000m)", state.radiusMeters, viewModel::updateRadius, "200")
                LabeledField("WiFi SSID (optional backup trigger)", state.wifiSsid, viewModel::updateWifi, "Office_WiFi")
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Map, contentDescription = null, tint = Emerald500)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Location", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Text(
                    "Pick a place on the map and set radius (30m-2km). Small radii (30-40m) need GPS accuracy; WiFi backup helps indoors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                androidx.compose.material3.TextButton(onClick = {
                    onPickLocation(state.latitude.toDoubleOrNull() ?: 0.0, state.longitude.toDoubleOrNull() ?: 0.0, state.radiusMeters.toIntOrNull() ?: 200)
                }) {
                    Text("Pick on Map", color = Emerald500)
                }
                Text(
                    "Current: ${state.latitude}, ${state.longitude} • ${state.radiusMeters}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1)
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Blocked Apps", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Choose apps to block. Selected: ${state.blockedApps.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                androidx.compose.material3.TextButton(onClick = { onPickApps(state.blockedApps) }) {
                    Text("Select Apps", color = com.focuslock.presentation.ui.theme.Emerald500)
                }
                if (state.blockedApps.isNotEmpty()) {
                    Text(
                        state.blockedApps.take(5).joinToString(", ") + if (state.blockedApps.size > 5) " +${state.blockedApps.size - 5} more" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
                LabeledField(
                    "Manual package names (optional)",
                    state.blockedApps.joinToString(", "),
                    viewModel::updateApps,
                    "com.instagram.android, com.zhiliaoapp.musically"
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Blocked Websites (Phase 4)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Domain picker + keyword list will be added in Phase 4. Enter domains for now (comma separated).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                LabeledField(
                    "Domains",
                    state.blockedDomains.joinToString(", "),
                    viewModel::updateDomains,
                    "youtube.com, reddit.com"
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Schedule", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Use time window", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (state.scheduleEnabled) "Blocking only inside the window below."
                            else "Always active whenever you are at this place.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = state.scheduleEnabled,
                        onCheckedChange = viewModel::setScheduleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Emerald500,
                            uncheckedThumbColor = Color(0xFFCBD5E1),
                            uncheckedTrackColor = Navy800
                        )
                    )
                }
                Text("Active days (tap to toggle)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekDay.entries.take(4).forEach { day ->
                        DayChip(day = day, selected = day in state.selectedDays, onClick = { viewModel.toggleDay(day) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekDay.entries.drop(4).forEach { day ->
                        DayChip(day = day, selected = day in state.selectedDays, onClick = { viewModel.toggleDay(day) })
                    }
                }
                if (state.scheduleEnabled) {
                    Text(
                        "Time window: ${formatMinutes(state.startMinute)} - ${formatMinutes(state.endMinute)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Triple("All day", 0, 1439),
                            Triple("9-5", 9 * 60, 17 * 60),
                            Triple("Evening", 18 * 60, 23 * 60)
                        ).forEach { (label, start, end) ->
                            val selected = state.startMinute == start && state.endMinute == end
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setScheduleWindow(start, end) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald500.copy(alpha = 0.2f),
                                    selectedLabelColor = Emerald500,
                                    containerColor = Navy800,
                                    labelColor = Color(0xFF94A3B8)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    selectedBorderColor = Emerald500,
                                    borderColor = Color(0xFF334155)
                                )
                            )
                        }
                    }
                } else {
                    Text(
                        "Always active — no time restriction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Emerald500
                    )
                }
            }
        }

        if (state.error != null) {
            Text(state.error!!, color = Color(0xFFF87171), style = MaterialTheme.typography.bodyMedium)
        }

        FocusPrimaryButton(
            text = if (state.isSaving) "Saving..." else "Save Rule",
            onClick = viewModel::save,
            enabled = !state.isSaving
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LabeledField(label: String, value: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Emerald500,
            unfocusedBorderColor = Color(0xFF334155),
            focusedLabelColor = Emerald500,
            unfocusedLabelColor = Color(0xFF94A3B8),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Emerald500,
            focusedContainerColor = Navy900,
            unfocusedContainerColor = Navy900
        ),
        singleLine = true
    )
}

@Composable
private fun DayChip(day: WeekDay, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(day.displayName) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Emerald500.copy(alpha = 0.2f),
            selectedLabelColor = Emerald500,
            containerColor = Navy800,
            labelColor = Color(0xFF94A3B8)
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            selectedBorderColor = Emerald500,
            borderColor = Color(0xFF334155)
        )
    )
}

private fun formatMinutes(minuteOfDay: Int): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    return String.format("%02d:%02d", h, m)
}
