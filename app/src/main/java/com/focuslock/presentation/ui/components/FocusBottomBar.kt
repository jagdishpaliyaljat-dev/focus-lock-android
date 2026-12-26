package com.focuslock.presentation.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.DockBorder
import com.focuslock.presentation.ui.theme.DockSurface
import com.focuslock.presentation.ui.theme.P

data class FocusNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

/**
 * Signature floating Light Pill Dock for the Alabaster Studio redesign.
 *
 * A centered pure-white capsule with a crisp stone border and whisper-light
 * ambient shadow. The active destination expands smoothly into a solid Carbon
 * Black pill displaying both icon and label, while inactive tabs stay calm
 * icon-only controls.
 */
@Composable
fun FocusBottomBar(
    items: List<FocusNavItem>,
    selectedRoute: String?,
    onSelect: (FocusNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to P.canvas.copy(alpha = 0f),
                    0.38f to P.canvas.copy(alpha = 0.92f),
                    1f to P.canvas
                )
            )
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 14.dp, start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.07f)
                ),
            shape = CircleShape,
            color = if (P.isDark) P.surface else DockSurface,
            border = BorderStroke(1.dp, if (P.isDark) P.line else DockBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .height(56.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    DockPillItem(
                        item = item,
                        selected = item.route == selectedRoute,
                        onClick = { onSelect(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DockPillItem(
    item: FocusNavItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) P.ink else Color.Transparent,
        animationSpec = tween(200),
        label = "dockPillBg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) P.canvas else P.muted,
        animationSpec = tween(180),
        label = "dockTint"
    )

    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(pillBg)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            )
            .padding(horizontal = if (selected) 18.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = contentTint,
            modifier = Modifier.size(19.dp)
        )
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(180)) + expandHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                expandFrom = Alignment.Start
            ),
            exit = fadeOut(tween(120)) + shrinkHorizontally(
                animationSpec = tween(140),
                shrinkTowards = Alignment.Start
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(7.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.1.sp
                    ),
                    color = contentTint,
                    maxLines = 1
                )
            }
        }
    }
}
