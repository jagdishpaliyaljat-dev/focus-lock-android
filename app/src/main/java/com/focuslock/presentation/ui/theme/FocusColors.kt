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
    /** Fixed editorial dark/light tokens for hero surfaces that stay dark in both modes. */
    val hero: Color get() = HeroInk
    val heroSurface: Color get() = HeroSurface
    val heroLine: Color get() = HeroLine
    val onHero: Color get() = OnHero
    val heroMuted: Color get() = HeroMuted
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
    canvas = Color(0xFF0E0F0C),
    canvasAlt = Color(0xFF161713),
    surface = Color(0xFF191B16),
    surfaceBright = Color(0xFF23251F),
    ink = Color(0xFFF3F0E7),
    inkSoft = Color(0xFFD6D3C7),
    muted = Color(0xFF9F9E92),
    mutedLight = Color(0xFF727166),
    line = Color(0xFF2B2D25),
    lineSoft = Color(0xFF21231C),
    accent = Volt,
    accentSoft = Color(0xFF263119),
    accentDeep = Color(0xFFD8F582),
    danger = Color(0xFFE47B63),
    dangerSoft = Color(0xFF39221D),
    warn = Color(0xFFE3B45C),
    warnSoft = Color(0xFF332917),
    isDark = true
)

val LocalFocusColors = staticCompositionLocalOf { LightFocusColors }

/** Convenient composable accessor for the active FocusLock palette. */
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
    val heroSurface: Color @Composable get() = LocalFocusColors.current.heroSurface
    val heroLine: Color @Composable get() = LocalFocusColors.current.heroLine
    val onHero: Color @Composable get() = LocalFocusColors.current.onHero
    val heroMuted: Color @Composable get() = LocalFocusColors.current.heroMuted
}
