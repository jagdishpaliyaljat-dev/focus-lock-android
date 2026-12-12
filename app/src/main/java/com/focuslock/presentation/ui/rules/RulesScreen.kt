package com.focuslock.presentation.ui.rules

import com.focuslock.presentation.ui.theme.P
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.Rule
import com.focuslock.presentation.ui.components.BrandMark
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.EmptyState
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.FocusCard
import com.focuslock.presentation.ui.components.FocusToggle
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.MetaRow
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.theme.P.canvasAlt
import com.focuslock.presentation.ui.theme.P.danger
import com.focuslock.presentation.ui.theme.P.dangerSoft
import com.focuslock.presentation.ui.theme.P.ink
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.lineSoft
import com.focuslock.presentation.ui.theme.P.muted
import com.focuslock.presentation.ui.theme.P.surface
import com.focuslock.presentation.ui.theme.P.accent
import com.focuslock.presentation.ui.theme.P.accentSoft
import com.focuslock.presentation.viewmodel.RulesViewModel

@Composable
fun RulesScreen(
    onAddRule: () -> Unit,
    onEditRule: (String) -> Unit,
    viewModel: RulesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<Rule?>(null) }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                BrandMark()
                Spacer(Modifier.height(30.dp))
                ScreenHeader(
                    eyebrow = "Automations",
                    title = "Your places.",
                    subtitle = "Focus follows you. Choose where the noise stops.",
                    trailing = {
                        CircleIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "New rule",
                            onClick = onAddRule,
                            container = P.ink,
                            content = P.accent,
                            border = false
                        )
                    }
                )
                Spacer(Modifier.height(20.dp))
            }

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Gathering your places…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.muted
                        )
                    }
                }
                state.rules.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        FocusCard(contentPadding = 26.dp) {
                            EmptyState(
                                icon = Icons.Rounded.Place,
                                title = "A quiet place\nto begin.",
                                description = "Add your first location and choose the apps that can wait until you leave.",
                                action = {
                                    CompactButton(
                                        text = "Create a rule",
                                        onClick = onAddRule,
                                        icon = Icons.Rounded.Add,
                                        dark = true
                                    )
                                }
                            )
                        }
                    }
                }
                else -> {
                    val activeCount = state.rules.count { it.isEnabled && it.schedule.isActiveNow() }
                    Text(
                        text = "${state.rules.size} ${if (state.rules.size == 1) "RULE" else "RULES"}  ·  $activeCount ACTIVE NOW",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        color = P.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.rules, key = { it.id }) { rule ->
                            RuleCard(
                                rule = rule,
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
            containerColor = P.surface,
            shape = RoundedCornerShape(28.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(P.dangerSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = P.danger,
                        modifier = Modifier.size(21.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Delete this place?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.ink
                )
            },
            text = {
                Text(
                    text = "\"${ruleToDelete.name}\" and its schedule will be removed. This can't be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRule(ruleToDelete.id)
                    pendingDelete = null
                }) {
                    Text("Delete", color = P.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Keep it", color = P.ink)
                }
            }
        )
    }
}

@Composable
private fun RuleCard(
    rule: Rule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val activeNow = rule.isEnabled && rule.schedule.isActiveNow()
    val statusText = when {
        !rule.isEnabled -> "Paused"
        activeNow -> "Active now"
        else -> "Scheduled"
    }
    val statusContainer = when {
        !rule.isEnabled -> P.lineSoft
        activeNow -> P.accent
        else -> P.accentSoft
    }
    val statusContent = if (!rule.isEnabled) P.muted else P.ink

    FocusCard(
        container = if (rule.isEnabled) P.surface else P.canvasAlt,
        borderColor = if (rule.isEnabled) P.line else P.lineSoft,
        cornerRadius = 26.dp,
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(if (rule.isEnabled) P.ink else P.line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Place,
                    contentDescription = null,
                    tint = if (rule.isEnabled) P.accent else P.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (rule.isEnabled) P.ink else P.muted,
                    maxLines = 1
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = rule.schedule.getDisplayString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted,
                    maxLines = 1
                )
            }
            Spacer(Modifier.size(8.dp))
            FocusToggle(
                checked = rule.isEnabled,
                onCheckedChange = onToggle
            )
        }
        Spacer(Modifier.height(14.dp))
        Hairline()
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetaRow(
                items = listOf(
                    "${rule.radiusMeters} m",
                    "${rule.blockedAppPackages.size} apps",
                    "${rule.blockedDomains.size} sites"
                ),
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = CircleShape,
                color = statusContainer
            ) {
                Text(
                    text = statusText.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                    color = statusContent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactButton(
                text = "Edit rule",
                onClick = onEdit,
                icon = Icons.Rounded.Edit
            )
            Spacer(Modifier.weight(1f))
            CircleIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete rule",
                onClick = onDelete,
                container = Color.Transparent,
                content = P.danger,
                border = false
            )
        }
    }
}
