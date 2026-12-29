package com.focuslock.presentation.ui.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.data.local.entities.PendingRuleChangeEntity
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.EmptyState
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusSpacing
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SegmentedBar
import com.focuslock.presentation.ui.components.StatusPill
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.RulesViewModel

private enum class RuleFilter { ALL, ACTIVE, PAUSED }

@Composable
fun RulesScreen(
    onAddRule: () -> Unit,
    onEditRule: (String) -> Unit,
    viewModel: RulesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingDelete by remember { mutableStateOf<Rule?>(null) }
    var filter by remember { mutableStateOf(RuleFilter.ALL) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMs = System.currentTimeMillis()
                viewModel.refreshLocation(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasLocationRules = state.rules.any { it.isEnabled && it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
    androidx.compose.runtime.LaunchedEffect(hasLocationRules, state.lastFixUpdatedWallMs) {
        if (!hasLocationRules) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(5_000L)
        }
    }
    val gpsAcc = state.lastFixAccuracyMeters
    val gpsSource = com.focuslock.service.location.LocationStateRefresher
        .shortProviderLabel(state.lastFixProvider)
        .takeIf { it.isNotEmpty() } ?: "GPS"
    val gpsStatusText = when {
        !state.gpsEnabled -> "Device Location (GPS) is OFF"
        state.isRefreshingLocation && gpsAcc != null ->
            "Refining $gpsSource… ${com.focuslock.service.location.LocationStateRefresher.formatAccuracyMeters(gpsAcc)}"
        state.isRefreshingLocation -> "Refining live GPS fix…"
        gpsAcc != null && state.lastFixUpdatedWallMs > 0L -> {
            val ageSec = ((nowMs - state.lastFixUpdatedWallMs).coerceAtLeast(0L) / 1000L)
            val ageLabel = when {
                ageSec < 5L -> "just now"
                ageSec < 60L -> "${ageSec}s ago"
                else -> "${ageSec / 60L}m ago"
            }
            "$gpsSource ${com.focuslock.service.location.LocationStateRefresher.formatAccuracyMeters(gpsAcc)} · $ageLabel"
        }
        else -> "Waiting for GPS fix"
    }

    val filteredRules = remember(state.rules, state.locationActiveIds, filter) {
        when (filter) {
            RuleFilter.ALL -> state.rules
            RuleFilter.ACTIVE -> state.rules.filter {
                it.isEnabled && (it.triggerType == RuleTriggerType.SCHEDULE_ONLY || it.id in state.locationActiveIds) && it.schedule.isActiveNow()
            }
            RuleFilter.PAUSED -> state.rules.filter { !it.isEnabled }
        }
    }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = FocusSpacing.ScreenHorizontal)
            ) {
                Spacer(Modifier.height(14.dp))
                BrandMark()
                Spacer(Modifier.height(20.dp))
                ScreenHeader(
                    eyebrow = "Automations",
                    title = "Rules",
                    subtitle = "Places and schedules that quiet distractions.",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (hasLocationRules) {
                                CircleIconButton(
                                    icon = Icons.Rounded.MyLocation,
                                    contentDescription = "Refresh GPS",
                                    onClick = { viewModel.refreshLocation(force = true) },
                                    container = if (state.isRefreshingLocation) P.accentSoft else P.surface,
                                    content = if (state.isRefreshingLocation) P.accentDeep else P.ink
                                )
                            }
                            CircleIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "New rule",
                                onClick = onAddRule,
                                container = P.ink,
                                content = P.canvas,
                                border = false
                            )
                        }
                    }
                )
                if (hasLocationRules) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = gpsStatusText,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = when {
                            !state.gpsEnabled -> P.danger
                            gpsAcc != null && gpsAcc <= 10f -> P.accentDeep
                            else -> P.muted
                        }
                    )
                }
                message?.let { msg ->
                    Spacer(Modifier.height(12.dp))
                    Notice(text = msg, tone = NoticeTone.Warm)
                }
                if (state.rules.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    SegmentedBar(
                        options = listOf(
                            RuleFilter.ALL to "All (${state.rules.size})",
                            RuleFilter.ACTIVE to "Live",
                            RuleFilter.PAUSED to "Paused"
                        ),
                        selected = filter,
                        onSelect = { filter = it }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.focuslock.presentation.ui.components.FocusChip(
                        text = "+ Night Sleep Shield",
                        selected = state.rules.any { it.name == "Night Sleep Shield" },
                        onClick = viewModel::addNightSleepPreset
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Loading rules…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.muted
                        )
                    }
                }
                state.rules.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = FocusSpacing.ScreenHorizontal, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        FocusCard(cornerRadius = 22.dp, contentPadding = 24.dp) {
                            EmptyState(
                                icon = Icons.Rounded.Place,
                                title = "No rules yet",
                                description = "Add a place or a schedule-only focus window to block distracting apps and websites.",
                                action = {
                                    CompactButton(
                                        text = "Create rule",
                                        onClick = onAddRule,
                                        icon = Icons.Rounded.Add,
                                        accent = true
                                    )
                                }
                            )
                        }
                    }
                }
                filteredRules.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = FocusSpacing.ScreenHorizontal),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (filter == RuleFilter.ACTIVE) "No rules are active right now." else "No paused rules.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.muted
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = FocusSpacing.ScreenHorizontal,
                            end = FocusSpacing.ScreenHorizontal,
                            bottom = 108.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredRules, key = { it.id }) { rule ->
                            RuleCard(
                                rule = rule,
                                atLocation = rule.id in state.locationActiveIds,
                                distanceMeters = state.ruleDistancesMeters[rule.id],
                                fixAccuracyMeters = state.lastFixAccuracyMeters,
                                pendingChange = state.pendingChangesByRuleId[rule.id],
                                onCancelPending = { viewModel.cancelPendingChange(rule.id) },
                                onToggle = { viewModel.toggleRule(rule.id, it) },
                                onEdit = { onEditRule(rule.id) },
                                onDelete = { pendingDelete = rule }
                            )
                        }
                    }
                }
            }
        }
    }

    val ruleToDelete = pendingDelete
    if (ruleToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = P.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(P.dangerSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = P.danger,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            title = {
                Text(
                    text = if (ruleToDelete.isEnabled) "Schedule deletion?" else "Delete rule?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.ink
                )
            },
            text = {
                Text(
                    text = if (ruleToDelete.isEnabled) {
                        "\"${ruleToDelete.name}\" will remain active for 24 hours before removal to protect your focus."
                    } else {
                        "\"${ruleToDelete.name}\" and its schedule will be removed permanently."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRule(ruleToDelete.id)
                    pendingDelete = null
                }) {
                    Text(
                        if (ruleToDelete.isEnabled) "Schedule delete" else "Delete",
                        color = P.danger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = P.ink)
                }
            }
        )
    }
}

@Composable
private fun RuleCard(
    rule: Rule,
    atLocation: Boolean,
    distanceMeters: Float?,
    fixAccuracyMeters: Float?,
    pendingChange: PendingRuleChangeEntity?,
    onCancelPending: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isScheduleOnly = rule.triggerType == RuleTriggerType.SCHEDULE_ONLY
    val inTimeWindow = rule.schedule.isActiveNow()
    val activeNow = rule.isEnabled && (isScheduleOnly || atLocation) && inTimeWindow

    val statusText = when {
        !rule.isEnabled -> "Paused"
        activeNow -> "Live"
        pendingChange != null -> "Pending"
        atLocation -> "Outside time"
        isScheduleOnly -> "Scheduled"
        else -> "Waiting"
    }

    val triggerIcon = when {
        isScheduleOnly -> Icons.Rounded.Schedule
        !rule.wifiSsid.isNullOrBlank() -> Icons.Rounded.Wifi
        else -> Icons.Rounded.Place
    }

    val isAllowlist = rule.ruleMode == com.focuslock.domain.model.RuleMode.ALLOWLIST
    val summaryParts = buildList {
        add(if (isAllowlist) "Only ${rule.blockedAppPackages.size} allowed" else "${rule.blockedAppPackages.size} blocked")
        val siteCount = rule.blockedDomains.size + rule.blockedKeywords.size
        if (siteCount > 0) add("$siteCount web")
        if (isScheduleOnly) {
            add("Anywhere")
        } else {
            add("${rule.radiusMeters}m")
            if (rule.isEnabled && distanceMeters != null) {
                val distLabel = if (distanceMeters >= 1000f) {
                    String.format(java.util.Locale.US, "%.1fkm away", distanceMeters / 1000f)
                } else {
                    "${distanceMeters.toInt()}m away"
                }
                val accLabel = fixAccuracyMeters?.takeIf { it > 0f }?.let { " (±${it.toInt()}m)" }.orEmpty()
                add("$distLabel$accLabel")
            }
        }
    }.joinToString(" · ")

    FocusCard(
        cornerRadius = 20.dp,
        contentPadding = 16.dp,
        borderColor = if (activeNow) P.accent.copy(alpha = 0.35f) else P.line
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (activeNow) P.accentSoft else P.canvasAlt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = triggerIcon,
                    contentDescription = null,
                    tint = if (activeNow) P.accent else P.inkSoft,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = P.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summaryParts,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = P.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            FocusToggle(checked = rule.isEnabled, onCheckedChange = onToggle)
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusPill(
                text = statusText,
                active = activeNow,
                warn = pendingChange != null && !activeNow
            )
            Text(
                text = rule.schedule.getDisplayString(),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = P.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (pendingChange != null) {
            val hoursLeft = ((pendingChange.applyAfter - System.currentTimeMillis()).coerceAtLeast(0L) / 3_600_000L)
            val actionWord = when (pendingChange.changeType) {
                "DISABLE" -> "Disable"
                "DELETE" -> "Delete"
                else -> "Change"
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = P.warnSoft,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$actionWord pending · ~${hoursLeft}h remaining",
                        style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.Medium),
                        color = P.warn,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = P.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCancelPending)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Hairline()
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = P.inkSoft, modifier = Modifier.size(16.dp))
                Text("Edit", style = MaterialTheme.typography.labelMedium, color = P.inkSoft)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = P.danger, modifier = Modifier.size(16.dp))
                Text("Delete", style = MaterialTheme.typography.labelMedium, color = P.danger)
            }
        }
    }
}
