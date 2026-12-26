package com.focuslock.presentation.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * "Minimal Warm Paper" palette.
 *
 * Soft warm ivory in light mode, calm matte charcoal in dark mode,
 * razor-thin stone hairlines, and serene forest emerald reserved strictly
 * for active focus states, primary indicators, and selected chips.
 */

// Light mode — Warm Ivory & Stone
val Ivory = Color(0xFFF6F5F1)
val IvoryAlt = Color(0xFFECEAE3)
val SurfaceWhite = Color(0xFFFFFFFF)
val Graphite = Color(0xFF141614)
val GraphiteSoft = Color(0xFF3F433E)
val StoneMuted = Color(0xFF747872)
val StoneLight = Color(0xFFA5A8A1)
val HairlineLight = Color(0xFFE3E0D7)
val HairlineSoftLight = Color(0xFFEEECE6)

// Calm Forest Emerald accent
val EmeraldLight = Color(0xFF1B7F56)
val EmeraldSoftLight = Color(0xFFE7F4EE)
val EmeraldDeepLight = Color(0xFF135D3E)
val EmeraldDark = Color(0xFF4ADE80)
val EmeraldSoftDark = Color(0xFF172B21)
val EmeraldDeepDark = Color(0xFF86EFAC)
val OnEmeraldDark = Color(0xFF0B1A12)

// Semantic status tones
val CrimsonLight = Color(0xFFC23B2B)
val CrimsonSoftLight = Color(0xFFFBEAE7)
val CrimsonDark = Color(0xFFF87171)
val CrimsonSoftDark = Color(0xFF331B19)

val OchreLight = Color(0xFFB46910)
val OchreSoftLight = Color(0xFFFAF0E0)
val OchreDark = Color(0xFFFBBF24)
val OchreSoftDark = Color(0xFF2F2413)

// Dark mode — Matte Charcoal
val Charcoal = Color(0xFF111211)
val CharcoalAlt = Color(0xFF191A18)
val CharcoalSurface = Color(0xFF181A18)
val CharcoalElevated = Color(0xFF202220)
val Chalk = Color(0xFFF1F0EC)
val ChalkSoft = Color(0xFFCFCFC8)
val ChalkMuted = Color(0xFF8E928C)
val ChalkMutedLight = Color(0xFF5E625C)
val HairlineDark = Color(0xFF282B28)
val HairlineSoftDark = Color(0xFF202320)

// Full-screen sanctuary overlay tokens (dark-first in both modes for calm blocks)
val SanctuaryBg = Color(0xFF0F1210)
val SanctuarySurface = Color(0xFF171B18)
val SanctuaryLine = Color(0xFF262B27)
val OnSanctuary = Color(0xFFF1F0EC)
val SanctuaryMuted = Color(0xFF9EA49D)

// Legacy aliases kept for backwards compatibility with any external references.
val Bone = Ivory
val BoneDeep = IvoryAlt
val Paper = SurfaceWhite
val PaperBright = SurfaceWhite
val Ink = Graphite
val InkSoft = GraphiteSoft
val Muted = StoneMuted
val MutedLight = StoneLight
val Line = HairlineLight
val LineSoft = HairlineSoftLight
val Volt = EmeraldLight
val VoltSoft = EmeraldSoftLight
val VoltDeep = EmeraldDeepLight
val Moss = EmeraldDeepLight
val Clay = CrimsonLight
val ClaySoft = CrimsonSoftLight
val Amber = OchreLight
val AmberSoft = OchreSoftLight
val HeroInk = SanctuaryBg
val HeroSurface = SanctuarySurface
val HeroLine = SanctuaryLine
val OnHero = OnSanctuary
val HeroMuted = SanctuaryMuted
val Navy950 = Graphite
val Navy900 = SanctuarySurface
val Navy800 = SanctuaryLine
val Navy700 = HairlineLight
val Navy600 = StoneMuted
val Emerald300 = EmeraldSoftLight
val Emerald400 = EmeraldLight
val Emerald500 = EmeraldDeepLight
val Emerald600 = EmeraldDeepLight
val Emerald700 = EmeraldDeepLight
val White = SurfaceWhite
val Black = Color(0xFF000000)
val ErrorRed = CrimsonLight
val WarningAmber = OchreLight
val SuccessGreen = EmeraldLight
val GlassOverlay = Color(0x14FFFFFF)
val GlassBorder = HairlineLight
val GlassHighlight = Color(0x0AFFFFFF)
