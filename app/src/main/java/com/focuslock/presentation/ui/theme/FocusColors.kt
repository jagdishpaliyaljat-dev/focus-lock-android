package com.focuslock.presentation.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class FocusColors(
    val canvas: Color,
    val canvasAlt: Color,
    val surface: Color,
    val surfaceBright: Color,
    val surfaceElevated: Color,
    val ink: Color,
    val inkSoft: Color,
    val muted: Color,
    val mutedLight: Color,
    val line: Color,
    val lineSoft: Color,
    val accent: Color,
    val accentOn: Color,
    val accentSoft: Color,
    val accentDeep: Color,
    val signal: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val isDark: Boolean
) {
    /** Serene Alabaster light sanctuary tokens used for lock screen and mindful pause overlays. */
    val hero: Color get() = SanctuaryBg
    val heroSurface: Color get() = SanctuarySurface
    val heroLine: Color get() = SanctuaryLine
    val onHero: Color get() = OnSanctuary
    val heroMuted: Color get() = SanctuaryMuted
    val heroAccent: Color get() = EmeraldLight
    val heroDanger: Color get() = CrimsonLight
}

val LightFocusColors = FocusColors(
    canvas = Ivory,
    canvasAlt = IvoryAlt,
    surface = SurfaceWhite,
    surfaceBright = SurfaceWhite,
    surfaceElevated = SurfaceWhite,
    ink = Graphite,
    inkSoft = GraphiteSoft,
    muted = StoneMuted,
    mutedLight = StoneLight,
    line = HairlineLight,
    lineSoft = HairlineSoftLight,
    accent = EmeraldLight,
    accentOn = SurfaceWhite,
    accentSoft = EmeraldSoftLight,
    accentDeep = EmeraldDeepLight,
    signal = SignalGreen,
    danger = CrimsonLight,
    dangerSoft = CrimsonSoftLight,
    warn = OchreLight,
    warnSoft = OchreSoftLight,
    isDark = false
)

val DarkFocusColors = FocusColors(
    canvas = Charcoal,
    canvasAlt = CharcoalAlt,
    surface = CharcoalSurface,
    surfaceBright = CharcoalElevated,
    surfaceElevated = CharcoalElevated,
    ink = Chalk,
    inkSoft = ChalkSoft,
    muted = ChalkMuted,
    mutedLight = ChalkMutedLight,
    line = HairlineDark,
    lineSoft = HairlineSoftDark,
    accent = EmeraldDark,
    accentOn = OnEmeraldDark,
    accentSoft = EmeraldSoftDark,
    accentDeep = EmeraldDeepDark,
    signal = EmeraldDark,
    danger = CrimsonDark,
    dangerSoft = CrimsonSoftDark,
    warn = OchreDark,
    warnSoft = OchreSoftDark,
    isDark = true
)

val LocalFocusColors = staticCompositionLocalOf { LightFocusColors }

/** Convenient composable accessor for the active Focus Lock palette. */
object P {
    val canvas: Color @Composable get() = LocalFocusColors.current.canvas
    val canvasAlt: Color @Composable get() = LocalFocusColors.current.canvasAlt
    val surface: Color @Composable get() = LocalFocusColors.current.surface
    val surfaceBright: Color @Composable get() = LocalFocusColors.current.surfaceBright
    val surfaceElevated: Color @Composable get() = LocalFocusColors.current.surfaceElevated
    val ink: Color @Composable get() = LocalFocusColors.current.ink
    val inkSoft: Color @Composable get() = LocalFocusColors.current.inkSoft
    val muted: Color @Composable get() = LocalFocusColors.current.muted
    val mutedLight: Color @Composable get() = LocalFocusColors.current.mutedLight
    val line: Color @Composable get() = LocalFocusColors.current.line
    val lineSoft: Color @Composable get() = LocalFocusColors.current.lineSoft
    val accent: Color @Composable get() = LocalFocusColors.current.accent
    val accentOn: Color @Composable get() = LocalFocusColors.current.accentOn
    val accentSoft: Color @Composable get() = LocalFocusColors.current.accentSoft
    val accentDeep: Color @Composable get() = LocalFocusColors.current.accentDeep
    val signal: Color @Composable get() = LocalFocusColors.current.signal
    val danger: Color @Composable get() = LocalFocusColors.current.danger
    val dangerSoft: Color @Composable get() = LocalFocusColors.current.dangerSoft
    val warn: Color @Composable get() = LocalFocusColors.current.warn
    val warnSoft: Color @Composable get() = LocalFocusColors.current.warnSoft
    val isDark: Boolean @Composable get() = LocalFocusColors.current.isDark
    val hero: Color @Composable get() = LocalFocusColors.current.hero
    val heroSurface: Color @Composable get() = LocalFocusColors.current.heroSurface
    val heroLine: Color @Composable get() = LocalFocusColors.current.heroLine
    val onHero: Color @Composable get() = LocalFocusColors.current.onHero
    val heroMuted: Color @Composable get() = LocalFocusColors.current.heroMuted
    val heroAccent: Color @Composable get() = LocalFocusColors.current.heroAccent
    val heroDanger: Color @Composable get() = LocalFocusColors.current.heroDanger
}
