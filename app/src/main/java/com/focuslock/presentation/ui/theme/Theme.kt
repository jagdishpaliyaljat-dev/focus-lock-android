package com.focuslock.presentation.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val FocusLockDarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Navy950,
    primaryContainer = Emerald700,
    onPrimaryContainer = Emerald300,
    secondary = Emerald400,
    onSecondary = Navy950,
    secondaryContainer = Navy800,
    onSecondaryContainer = Emerald300,
    tertiary = Emerald300,
    onTertiary = Navy950,
    background = Navy950,
    onBackground = White,
    surface = Navy900,
    onSurface = White,
    surfaceVariant = Navy800,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Navy700,
    outlineVariant = Navy800,
    error = ErrorRed,
    onError = White,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA),
    inverseSurface = White,
    inverseOnSurface = Navy950,
    inversePrimary = Emerald600,
    scrim = Black
)

// Light scheme kept for completeness but app defaults to dark premium look.
private val FocusLockLightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Emerald500,
    onSecondary = White,
    background = Color(0xFFF8FAFC),
    onBackground = Navy950,
    surface = White,
    onSurface = Navy950,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Navy700,
    outline = Color(0xFFCBD5E1),
    error = ErrorRed,
    onError = White
)

@Composable
fun FocusLockTheme(
    darkTheme: Boolean = true, // Premium dark-first design
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FocusLockDarkColorScheme else FocusLockLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusLockTypography,
        content = content
    )
}
