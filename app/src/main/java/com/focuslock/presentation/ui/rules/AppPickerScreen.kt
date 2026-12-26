package com.focuslock.presentation.ui.rules

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.domain.model.AppInfo
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.EmptyState
import com.focuslock.presentation.ui.components.FocusBackground
import com.focuslock.presentation.ui.components.ScreenHeader
import com.focuslock.presentation.ui.components.SearchField
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.presentation.viewmodel.AppPickerViewModel

@Composable
fun AppPickerScreen(
    initialSelection: List<String>,
    onDone: (List<String>) -> Unit,
    onBack: () -> Unit,
    viewModel: AppPickerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialSelection) { viewModel.load(initialSelection) }

    FocusBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack
                )
                Spacer(Modifier.weight(1f))
                CompactButton(
                    text = "Done (${state.selectedPackages.size})",
                    onClick = { onDone(state.selectedPackages.toList().sorted()) },
                    dark = true
                )
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                ScreenHeader(
                    eyebrow = "App blocking",
                    title = "What can wait?",
                    subtitle = "Choose apps that stay locked while this rule is active."
                )
                Spacer(Modifier.height(16.dp))
                SearchField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    placeholder = "Search apps or package names",
                    trailing = if (state.query.isNotEmpty()) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = P.muted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { viewModel.updateQuery("") }
                            )
                        }
                    } else null
                )
                Spacer(Modifier.height(12.dp))
            }

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = P.ink,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Reading installed apps…",
                                style = MaterialTheme.typography.bodySmall,
                                color = P.muted
                            )
                        }
                    }
                }
                state.filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = "Nothing here.",
                            description = if (state.query.isBlank()) {
                                "No launchable apps were found on this device."
                            } else {
                                "No app matches \"${state.query}\". Try another name."
                            }
                        )
                    }
                }
                else -> {
                    Text(
                        text = "${state.filtered.size} APPS  ·  ${state.selectedPackages.size} SELECTED",
                        style = MaterialTheme.typography.labelSmall.tabular().copy(letterSpacing = 1.2.sp),
                        color = P.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.filtered, key = { it.packageName }) { app ->
                            AppRow(
                                app = app,
                                selected = app.packageName in state.selectedPackages,
                                onClick = { viewModel.togglePackage(app.packageName) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) P.accentSoft else P.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) P.accentDeep.copy(alpha = 0.22f) else P.lineSoft
        ),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = if (selected) P.hero else P.canvasAlt,
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app.label.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) P.accent else P.ink,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = P.ink,
                    maxLines = 1
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                modifier = Modifier.size(24.dp),
                shape = CircleShape,
                color = if (selected) P.hero else Color.Transparent,
                border = if (selected) null else BorderStroke(1.5.dp, P.line),
                tonalElevation = 0.dp
            ) {
                if (selected) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = P.accent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
