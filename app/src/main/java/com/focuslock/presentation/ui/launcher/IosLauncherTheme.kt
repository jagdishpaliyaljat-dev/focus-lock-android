package com.focuslock.presentation.ui.launcher

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.presentation.ui.theme.tabular

/**
 * Self-contained iOS 18 style visual tokens scoped strictly to StudentLauncherActivity.
 * Keeps the main Focus Lock app's Alabaster Studio theme completely untouched.
 */
data class IosLauncherPalette(
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val bgGlow: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorder: Color,
    val dockFill: Color,
    val dockBorder: Color,
    val ink: Color,
    val inkSecondary: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val islandFill: Color,
    val islandInk: Color,
    val squircleFallbackBg: Color,
    val danger: Color
)

val IosLightMistPalette = IosLauncherPalette(
    isDark = false,
    bgTop = Color(0xFFF3F5F9),
    bgMid = Color(0xFFE9EFF5),
    bgBottom = Color(0xFFF5F1EC),
    bgGlow = Color(0xFFD5E6E0),
    glassFill = Color.White.copy(alpha = 0.68f),
    glassFillStrong = Color.White.copy(alpha = 0.84f),
    glassBorder = Color.White.copy(alpha = 0.90f),
    dockFill = Color.White.copy(alpha = 0.58f),
    dockBorder = Color.White.copy(alpha = 0.82f),
    ink = Color(0xFF101216),
    inkSecondary = Color(0xFF3E434D),
    muted = Color(0xFF6B7280),
    accent = Color(0xFF0E5A46),
    accentSoft = Color(0xFF0E5A46).copy(alpha = 0.12f),
    islandFill = Color(0xFF0D0E10),
    islandInk = Color(0xFFF9FAFB),
    squircleFallbackBg = Color.White.copy(alpha = 0.88f),
    danger = Color(0xFFC2412D)
)

val IosMidnightOledPalette = IosLauncherPalette(
    isDark = true,
    bgTop = Color(0xFF050608),
    bgMid = Color(0xFF0D1118),
    bgBottom = Color(0xFF080A0F),
    bgGlow = Color(0xFF0F2922),
    glassFill = Color(0xFF181C24).copy(alpha = 0.76f),
    glassFillStrong = Color(0xFF202530).copy(alpha = 0.88f),
    glassBorder = Color.White.copy(alpha = 0.10f),
    dockFill = Color(0xFF1C2029).copy(alpha = 0.72f),
    dockBorder = Color.White.copy(alpha = 0.12f),
    ink = Color(0xFFF4F6F9),
    inkSecondary = Color(0xFFC2C8D4),
    muted = Color(0xFF8891A1),
    accent = Color(0xFF56C29E),
    accentSoft = Color(0xFF56C29E).copy(alpha = 0.16f),
    islandFill = Color(0xFF000000),
    islandInk = Color(0xFFF4F6F9),
    squircleFallbackBg = Color(0xFF1F242E),
    danger = Color(0xFFF07A65)
)

fun iosPaletteFor(darkWallpaper: Boolean): IosLauncherPalette =
    if (darkWallpaper) IosMidnightOledPalette else IosLightMistPalette

/** Calming monochrome/desaturated ColorFilter for iOS 18 Tinted Focus icons. */
internal fun iosMonochromeIconFilter(isDark: Boolean): ColorFilter {
    val matrix = ColorMatrix().apply { setToSaturation(0f) }
    // Subtle contrast soften so monochrome icons feel cohesive rather than harsh B&W.
    val contrast = if (isDark) 0.92f else 0.96f
    val shift = if (isDark) 12f else 6f
    val tint = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, shift,
            0f, contrast, 0f, 0f, shift,
            0f, 0f, contrast, 0f, shift,
            0f, 0f, 0f, 1f, 0f
        )
    )
    matrix.timesAssign(tint)
    return ColorFilter.colorMatrix(matrix)
}

@Composable
fun iosWallpaperBrush(palette: IosLauncherPalette): Brush =
    Brush.verticalGradient(
        colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
    )

@Composable
fun IosGlassCard(
    palette: IosLauncherPalette,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseMod = modifier
        .shadow(
            elevation = if (palette.isDark) 0.dp else 10.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.06f),
            spotColor = Color.Black.copy(alpha = 0.08f)
        )
        .clip(shape)
        .background(palette.glassFill)
        .border(BorderStroke(0.75.dp, palette.glassBorder), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(
        modifier = baseMod.padding(contentPadding),
        content = content
    )
}

@Composable
fun DynamicIslandPill(
    label: String,
    active: Boolean,
    palette: IosLauncherPalette,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.islandFill,
        border = if (palette.isDark) BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)) else null,
        shadowElevation = if (palette.isDark) 0.dp else 8.dp
    ) {
        Row(
            modifier = Modifier
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                .height(36.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) Color(0xFF34C759) else Color(0xFF6B7280))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabular().copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = palette.islandInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!trailingText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(palette.islandInk.copy(alpha = 0.35f))
                )
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.Normal),
                    color = palette.islandInk.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun IosSquircleAppIcon(
    packageName: String,
    label: String,
    palette: IosLauncherPalette,
    monochrome: Boolean,
    size: Dp = 60.dp,
    cornerRadius: Dp = 16.dp,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(LauncherIconCache.getCached(packageName)) }

    LaunchedEffect(packageName) {
        if (bitmap == null) {
            bitmap = LauncherIconCache.load(context, packageName)
        }
    }

    val colorFilter = remember(monochrome, palette.isDark) {
        if (monochrome) iosMonochromeIconFilter(palette.isDark) else null
    }
    val shape = RoundedCornerShape(cornerRadius)

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iosIconScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (palette.isDark) 0.dp else 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.12f)
            )
            .clip(shape)
            .background(palette.squircleFallbackBg)
            .border(BorderStroke(0.5.dp, palette.glassBorder), shape)
            .let {
                if (onClick != null) {
                    it.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else it
            },
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier.size(size)
            )
        } else {
            Text(
                text = label.take(1).uppercase(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ink
            )
        }
    }
}

@Composable
fun IosDockActionIcon(
    icon: ImageVector,
    contentDescription: String,
    palette: IosLauncherPalette,
    highlighted: Boolean = false,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dockPress"
    )
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (highlighted) palette.accent else palette.glassFillStrong)
            .border(
                BorderStroke(
                    0.75.dp,
                    if (highlighted) palette.accent else palette.glassBorder
                ),
                shape
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.Bold),
                color = if (highlighted) Color.White else palette.ink,
                maxLines = 1
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (highlighted) Color.White else palette.ink,
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
fun IosGlassDock(
    palette: IosLauncherPalette,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (palette.isDark) 0.dp else 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.10f)
            )
            .clip(shape)
            .background(palette.dockFill)
            .border(BorderStroke(0.75.dp, palette.dockBorder), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun IosSpotlightPill(
    text: String,
    icon: ImageVector,
    palette: IosLauncherPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.glassFill,
        border = BorderStroke(0.75.dp, palette.glassBorder),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(1.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.inkSecondary
            )
        }
    }
}
