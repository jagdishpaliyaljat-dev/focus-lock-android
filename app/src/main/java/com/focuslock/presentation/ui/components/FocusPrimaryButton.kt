package com.focuslock.presentation.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Compatibility wrapper for the shared editorial button. */
@Composable
fun FocusPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    FocusButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled
    )
}
