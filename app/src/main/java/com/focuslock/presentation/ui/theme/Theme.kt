package com.focuslock.presentation.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val QuietPaperColors = lightColorScheme(
    primary = Ink,
    onPrimary = Bone,
    primaryContainer = Volt,
    onPrimaryContainer = Ink,
    secondary = Moss,
    onSecondary = Bone,
    secondaryContainer = VoltSoft,
    onSecondaryContainer = Moss,
    tertiary = Clay,
    onTertiary = Paper,
    background = Bone,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = BoneDeep,
    onSurfaceVariant = InkSoft,
    outline = Line,
    outlineVariant = LineSoft,
    error = Clay,
    onError = Paper,
    errorContainer = ClaySoft,
    onErrorContainer = Clay,
    inverseSurface = Ink,
    inverseOnSurface = Bone,
    inversePrimary = Volt,
    scrim = Black
)

private val QuietInkColors = darkColorScheme(
    primary = Volt,
    onPrimary = Ink,
    primaryContainer = Moss,
    onPrimaryContainer = VoltSoft,
    secondary = VoltSoft,
    onSecondary = Ink,
    secondaryContainer = Navy900,
    onSecondaryContainer = Bone,
    tertiary = ClaySoft,
    onTertiary = Ink,
    background = DarkFocusColors.canvas,
    onBackground = DarkFocusColors.ink,
    surface = DarkFocusColors.surface,
    onSurface = DarkFocusColors.ink,
    surfaceVariant = DarkFocusColors.canvasAlt,
    onSurfaceVariant = DarkFocusColors.inkSoft,
    outline = DarkFocusColors.line,
    outlineVariant = DarkFocusColors.lineSoft,
    error = DarkFocusColors.danger,
    onError = Ink,
    inverseSurface = Bone,
    inverseOnSurface = Ink,
    inversePrimary = Moss
)

@Composable
fun FocusLockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val focusColors = if (darkTheme) DarkFocusColors else LightFocusColors
    val colorScheme = if (darkTheme) QuietInkColors else QuietPaperColors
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
