package com.focuslock.presentation.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class FocusColors(
    val canvas: Color,
    val canvasAlt: Color,
    val surface: Color,
    val surfaceBright: Color,
    val ink: Color,
    val inkSoft: Color,
    val muted: Color,
    val mutedLight: Color,
    val line: Color,
    val lineSoft: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentDeep: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val isDark: Boolean
) {
    /** Fixed brand dark/light used for hero surfaces that stay dark in both modes. */
    val hero: Color get() = Color(0xFF171812)
    val onHero: Color get() = Color(0xFFF2EFE6)
    val heroMuted: Color get() = Color(0xFFB8B6AA)
}

val LightFocusColors = FocusColors(
    canvas = Bone,
    canvasAlt = BoneDeep,
    surface = Paper,
    surfaceBright = PaperBright,
    ink = Ink,
    inkSoft = InkSoft,
    muted = Muted,
    mutedLight = MutedLight,
    line = Line,
    lineSoft = LineSoft,
    accent = Volt,
    accentSoft = VoltSoft,
    accentDeep = VoltDeep,
    danger = Clay,
    dangerSoft = ClaySoft,
    warn = Amber,
    warnSoft = AmberSoft,
    isDark = false
)

val DarkFocusColors = FocusColors(
    canvas = Color(0xFF121311),
    canvasAlt = Color(0xFF1A1B18),
    surface = Color(0xFF1C1D19),
    surfaceBright = Color(0xFF242522),
    ink = Color(0xFFF2EFE6),
    inkSoft = Color(0xFFD8D5C9),
    muted = Color(0xFFA7A69A),
    mutedLight = Color(0xFF7F7E74),
    line = Color(0xFF333430),
    lineSoft = Color(0xFF2A2B27),
    accent = Color(0xFFCCF36B),
    accentSoft = Color(0xFF2A3320),
    accentDeep = Color(0xFFD8F28A),
    danger = Color(0xFFE07A62),
    dangerSoft = Color(0xFF3A2521),
    warn = Color(0xFFE0B15A),
    warnSoft = Color(0xFF332A18),
    isDark = true
)

val LocalFocusColors = staticCompositionLocalOf { LightFocusColors }

/** Convenient access from composables. */
object P {
    val canvas: Color @Composable get() = LocalFocusColors.current.canvas
    val canvasAlt: Color @Composable get() = LocalFocusColors.current.canvasAlt
    val surface: Color @Composable get() = LocalFocusColors.current.surface
    val surfaceBright: Color @Composable get() = LocalFocusColors.current.surfaceBright
    val ink: Color @Composable get() = LocalFocusColors.current.ink
    val inkSoft: Color @Composable get() = LocalFocusColors.current.inkSoft
    val muted: Color @Composable get() = LocalFocusColors.current.muted
    val mutedLight: Color @Composable get() = LocalFocusColors.current.mutedLight
    val line: Color @Composable get() = LocalFocusColors.current.line
    val lineSoft: Color @Composable get() = LocalFocusColors.current.lineSoft
    val accent: Color @Composable get() = LocalFocusColors.current.accent
    val accentSoft: Color @Composable get() = LocalFocusColors.current.accentSoft
    val accentDeep: Color @Composable get() = LocalFocusColors.current.accentDeep
    val danger: Color @Composable get() = LocalFocusColors.current.danger
    val dangerSoft: Color @Composable get() = LocalFocusColors.current.dangerSoft
    val warn: Color @Composable get() = LocalFocusColors.current.warn
    val warnSoft: Color @Composable get() = LocalFocusColors.current.warnSoft
    val isDark: Boolean @Composable get() = LocalFocusColors.current.isDark
    val hero: Color @Composable get() = LocalFocusColors.current.hero
    val onHero: Color @Composable get() = LocalFocusColors.current.onHero
    val heroMuted: Color @Composable get() = LocalFocusColors.current.heroMuted
}
