package com.focuslock.presentation.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val AlabasterStudioScheme = lightColorScheme(
    primary = EmeraldLight,
    onPrimary = SurfaceWhite,
    primaryContainer = EmeraldSoftLight,
    onPrimaryContainer = EmeraldDeepLight,
    secondary = Graphite,
    onSecondary = Ivory,
    secondaryContainer = IvoryAlt,
    onSecondaryContainer = Graphite,
    tertiary = OchreLight,
    onTertiary = SurfaceWhite,
    background = Ivory,
    onBackground = Graphite,
    surface = SurfaceWhite,
    onSurface = Graphite,
    surfaceVariant = IvoryAlt,
    onSurfaceVariant = GraphiteSoft,
    outline = HairlineLight,
    outlineVariant = HairlineSoftLight,
    error = CrimsonLight,
    onError = SurfaceWhite,
    errorContainer = CrimsonSoftLight,
    onErrorContainer = CrimsonLight,
    inverseSurface = Graphite,
    inverseOnSurface = Ivory,
    inversePrimary = EmeraldDark,
    scrim = Black
)

private val MatteCharcoalScheme = darkColorScheme(
    primary = EmeraldDark,
    onPrimary = OnEmeraldDark,
    primaryContainer = EmeraldSoftDark,
    onPrimaryContainer = EmeraldDeepDark,
    secondary = Chalk,
    onSecondary = Charcoal,
    secondaryContainer = CharcoalAlt,
    onSecondaryContainer = Chalk,
    tertiary = OchreDark,
    onTertiary = Charcoal,
    background = Charcoal,
    onBackground = Chalk,
    surface = CharcoalSurface,
    onSurface = Chalk,
    surfaceVariant = CharcoalAlt,
    onSurfaceVariant = ChalkSoft,
    outline = HairlineDark,
    outlineVariant = HairlineSoftDark,
    error = CrimsonDark,
    onError = Charcoal,
    errorContainer = CrimsonSoftDark,
    onErrorContainer = CrimsonDark,
    inverseSurface = Chalk,
    inverseOnSurface = Charcoal,
    inversePrimary = EmeraldLight,
    scrim = Black
)

/**
 * Alabaster Studio defaults strictly to crisp serene Light Mode across all screens
 * and overlays so the app maintains a cohesive architectural paper aesthetic.
 */
@Composable
fun FocusLockTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val focusColors = if (darkTheme) DarkFocusColors else LightFocusColors
    val colorScheme = if (darkTheme) MatteCharcoalScheme else AlabasterStudioScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            window.statusBarColor = focusColors.canvas.toArgb()
            window.navigationBarColor = focusColors.canvas.toArgb()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFocusColors provides focusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FocusLockTypography,
            content = content
        )
    }
}
