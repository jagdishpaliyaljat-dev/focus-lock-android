package com.focuslock.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focuslock.presentation.ui.theme.GlassBorder
import com.focuslock.presentation.ui.theme.GlassHighlight
import com.focuslock.presentation.ui.theme.GlassOverlay
import com.focuslock.presentation.ui.theme.Navy800
import com.focuslock.presentation.ui.theme.Navy900

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val containerBrush = Brush.linearGradient(
        colors = listOf(
            Navy800.copy(alpha = 0.85f),
            Navy900.copy(alpha = 0.95f)
        )
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(GlassBorder, GlassHighlight)
    )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderBrush),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Box(
                modifier = Modifier
                    .background(containerBrush)
                    .padding(20.dp),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderBrush),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Box(
                modifier = Modifier
                    .background(containerBrush)
                    .padding(20.dp),
                content = content
            )
        }
    }
}
