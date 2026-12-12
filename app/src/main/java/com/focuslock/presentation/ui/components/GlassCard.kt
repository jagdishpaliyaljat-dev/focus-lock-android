package com.focuslock.presentation.ui.components

import com.focuslock.presentation.ui.theme.P
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focuslock.presentation.ui.theme.P.line
import com.focuslock.presentation.ui.theme.P.surface

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = P.surface,
            border = BorderStroke(1.dp, P.line)
        ) {
            Box(modifier = Modifier.padding(20.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = P.surface,
            border = BorderStroke(1.dp, P.line)
        ) {
            Box(modifier = Modifier.padding(20.dp), content = content)
        }
    }
}
