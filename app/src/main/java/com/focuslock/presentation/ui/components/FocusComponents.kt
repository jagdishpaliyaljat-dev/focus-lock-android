package com.focuslock.presentation.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.FrauncesFamily
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular

/** Shared spacing & radius tokens for the Alabaster Studio design system. */
object FocusSpacing {
    val ScreenHorizontal: Dp = 22.dp
    val SectionGap: Dp = 26.dp
    val CardGap: Dp = 12.dp
    val CardRadius: Dp = 22.dp
    val RowHorizontal: Dp = 18.dp
    val RowVertical: Dp = 14.dp
}

/** Crisp alabaster studio background canvas. */
@Composable
fun FocusBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(P.canvas)
    ) {
        content()
    }
}

/** Delicate architectural concentric hairline rings motif for hero & sanctuary surfaces. */
@Composable
fun ConcentricAura(
    modifier: Modifier = Modifier,
    color: Color = P.line,
    rings: Int = 3,
    baseRadiusFraction: Float = 0.24f,
    stepFraction: Float = 0.14f,
    strokeWidth: Dp = 0.75.dp
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxDim = minOf(size.width, size.height)
        val strokePx = strokeWidth.toPx()
        for (i in 0 until rings) {
            val radius = maxDim * (baseRadiusFraction + i * stepFraction)
            val alpha = (1f - i * 0.24f).coerceAtLeast(0.18f)
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = radius,
                center = center,
                style = Stroke(width = strokePx)
            )
        }
    }
}

/** Minimal architectural Focus Lock wordmark — hairline ring emblem + Fraunces wordmark. */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    dark: Boolean = false
) {
    val fg = if (dark) P.onHero else P.ink
    val accent = if (dark) P.heroAccent else P.accent
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(1.5.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Text(
            text = "Focus Lock",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = FrauncesFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 17.sp,
                letterSpacing = (-0.3).sp
            ),
            color = fg
        )
    }
}

/** Refined hairline-bordered capsule status badge with crisp indicator dot. */
@Composable
fun StatusPill(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    warn: Boolean = false,
    danger: Boolean = false
) {
    val bg = when {
        danger -> P.dangerSoft
        warn -> P.warnSoft
        active -> P.accentSoft
        else -> P.surface
    }
    val fg = when {
        danger -> P.danger
        warn -> P.warn
        active -> P.accentDeep
        else -> P.muted
    }
    val border = when {
        danger -> P.danger.copy(alpha = 0.16f)
        warn -> P.warn.copy(alpha = 0.16f)
        active -> P.accent.copy(alpha = 0.14f)
        else -> P.line
    }
    val dot = when {
        danger -> P.danger
        warn -> P.warn
        active -> P.signal
        else -> P.mutedLight
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(0.75.dp, border),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.15.sp
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

/** Quiet spaced uppercase section eyebrow. */
@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = P.muted
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Editorial screen header featuring Fraunces display title and optional trailing action. */
@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow.isNotBlank()) {
                Eyebrow(eyebrow)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = P.ink
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = P.muted
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Minimal section heading aligned with the editorial grid. */
@Composable
fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    index: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = P.muted,
            modifier = Modifier.weight(1f)
        )
        if (action != null) {
            action()
        }
    }
}

enum class FocusButtonVariant { Primary, Secondary, Accent, Quiet }

@Composable
fun FocusButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: FocusButtonVariant = FocusButtonVariant.Primary,
    icon: ImageVector? = null,
    showArrow: Boolean = false
) {
    val container = when (variant) {
        FocusButtonVariant.Primary -> P.ink
        FocusButtonVariant.Accent -> P.accent
        FocusButtonVariant.Secondary -> P.canvasAlt
        FocusButtonVariant.Quiet -> Color.Transparent
    }
    val content = when (variant) {
        FocusButtonVariant.Primary -> P.canvas
        FocusButtonVariant.Accent -> P.accentOn
        FocusButtonVariant.Secondary -> P.ink
        FocusButtonVariant.Quiet -> P.inkSoft
    }
    val border = if (variant == FocusButtonVariant.Quiet) {
        BorderStroke(0.75.dp, P.line)
    } else null

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(16.dp),
        border = border,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = P.canvasAlt,
            disabledContentColor = P.mutedLight
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
        if (showArrow) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dark: Boolean = false,
    accent: Boolean = false,
    enabled: Boolean = true
) {
    val bg = when {
        !enabled -> P.canvasAlt
        accent -> P.accent
        dark -> P.ink
        else -> P.surface
    }
    val fg = when {
        !enabled -> P.mutedLight
        accent -> P.accentOn
        dark -> P.canvas
        else -> P.ink
    }
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = bg,
        border = if (!dark && !accent && enabled) BorderStroke(0.75.dp, P.line) else null,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = P.surface,
    content: Color = P.ink,
    border: Boolean = true,
    size: Dp = 40.dp
) {
    Surface(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = container,
        border = if (border) BorderStroke(0.75.dp, P.line) else null,
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Architectural crisp flat card — pure white, razor-thin 0.75.dp hairline, zero elevation. */
@Composable
fun FocusCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusSpacing.CardRadius,
    contentPadding: Dp = 18.dp,
    containerColor: Color = P.surface,
    borderColor: Color = P.line,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clickModifier = if (onClick != null) {
        Modifier.clip(RoundedCornerShape(cornerRadius)).clickable(onClick = onClick)
    } else Modifier
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/** Serene light sanctuary card used on Lock Screen and Mindful Pause overlays. */
@Composable
fun InkCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FocusSpacing.CardRadius,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = P.heroSurface,
        border = BorderStroke(0.75.dp, P.heroLine),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/** Grouped inset architectural card with spaced uppercase label above it. */
@Composable
fun GroupedSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = P.muted,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) trailing()
        }
        FocusCard(cornerRadius = FocusSpacing.CardRadius, contentPadding = 0.dp, content = content)
    }
}

/** Clean consistent row with soft icon tile, Plus Jakarta Sans title, subtitle, and trailing slot. */
@Composable
fun MinimalRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = P.inkSoft,
    iconBg: Color = P.canvasAlt,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickableMod)
            .padding(horizontal = FocusSpacing.RowHorizontal, vertical = FocusSpacing.RowVertical),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = P.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = P.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = P.mutedLight,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/** Crisp pill toggle switch using Botanical Sage-Spruce when active. */
@Composable
fun FocusToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled && checked -> P.accent.copy(alpha = 0.4f)
            !enabled -> P.canvasAlt
            checked -> P.accent
            else -> P.line
        },
        animationSpec = tween(160),
        label = "toggleTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toggleThumb"
    )
    Box(
        modifier = modifier
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .padding(start = thumbOffset, top = 2.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/** Sleek pill segmented bar for 2–4 mutually exclusive options. */
@Composable
fun <T> SegmentedBar(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(P.canvasAlt)
            .border(0.75.dp, P.line, CircleShape)
            .padding(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                val bg by animateColorAsState(
                    targetValue = if (isSelected) P.surface else Color.Transparent,
                    animationSpec = tween(150),
                    label = "segBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) P.ink else P.muted,
                    animationSpec = tween(150),
                    label = "segFg"
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .clickable { onSelect(value) },
                    shape = CircleShape,
                    color = bg,
                    border = if (isSelected) BorderStroke(0.75.dp, P.line) else null,
                    tonalElevation = 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FocusChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(if (selected) P.ink else P.surface, tween(140), label = "chipBg")
    val fg by animateColorAsState(if (selected) P.canvas else P.inkSoft, tween(140), label = "chipFg")
    val border = if (selected) null else BorderStroke(0.75.dp, P.line)
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = bg,
        border = border,
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = fg,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            maxLines = 1
        )
    }
}

@Composable
fun SelectionPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FocusChip(text = text, selected = selected, onClick = onClick, modifier = modifier)
}

@Composable
fun FocusTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    modifier: Modifier = Modifier,
    placeholder: String = "",
    supportingText: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = P.inkSoft
            )
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.ink),
            cursorBrush = SolidColor(P.accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(P.surface)
                .border(0.75.dp, P.line, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 13.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.mutedLight
                        )
                    }
                    inner()
                }
            }
        )
        if (!supportingText.isNullOrBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = P.muted
            )
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "Search…",
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(P.surface)
            .border(0.75.dp, P.line, CircleShape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = P.muted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(9.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = P.ink),
            cursorBrush = SolidColor(P.accent),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = P.mutedLight
                        )
                    }
                    inner()
                }
            }
        )
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.75.dp,
        color = P.lineSoft
    )
}

enum class NoticeTone { Neutral, Warm, Danger }

@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
    tone: NoticeTone = NoticeTone.Neutral
) {
    val bg = when (tone) {
        NoticeTone.Neutral -> P.accentSoft
        NoticeTone.Warm -> P.warnSoft
        NoticeTone.Danger -> P.dangerSoft
    }
    val fg = when (tone) {
        NoticeTone.Neutral -> P.accentDeep
        NoticeTone.Warm -> P.warn
        NoticeTone.Danger -> P.danger
    }
    val border = when (tone) {
        NoticeTone.Neutral -> P.accent.copy(alpha = 0.14f)
        NoticeTone.Warm -> P.warn.copy(alpha = 0.16f)
        NoticeTone.Danger -> P.danger.copy(alpha = 0.16f)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(0.75.dp, border),
        tonalElevation = 0.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = fg,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(P.accentSoft)
                .border(0.75.dp, P.accent.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = P.accent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = P.ink,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun ProgressTrack(
    progress: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = P.canvasAlt,
    fillColor: Color = P.accent,
    height: Dp = 4.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(CircleShape)
                    .background(fillColor)
            )
        }
    }
}

@Composable
fun MetaRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = P.muted,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.Medium),
            color = P.ink
        )
    }
}

/** Fine architectural circular progress ring with optional delicate outer halo. */
@Composable
fun LargeProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 172.dp,
    strokeWidth: Dp = 5.dp,
    trackColor: Color = P.line,
    indicatorColor: Color = P.accent,
    showOuterHalo: Boolean = true,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            if (showOuterHalo) {
                drawCircle(
                    color = trackColor.copy(alpha = 0.55f),
                    radius = this.size.minDimension / 2f,
                    style = Stroke(width = 0.75.dp.toPx())
                )
            }
            val haloGap = if (showOuterHalo) 11.dp.toPx() else 0f
            val strokePx = strokeWidth.toPx()
            val inset = haloGap + strokePx / 2f
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            val sweep = progress.coerceIn(0f, 1f) * 360f
            if (sweep > 0f) {
                drawArc(
                    color = indicatorColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}
