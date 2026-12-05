package com.salahlock.app.theme

import androidx.compose.ui.graphics.Color

// ── Niyyah palette (CLAUDE.md — Master Spec v1.0) ────────────────────────────

// Brand accents
val EmeraldPrimary = Color(0xFF2F7A5F)
val EmeraldSecondary = Color(0xFF4D9274)
val GoldAccent = Color(0xFFD4A84F)
val Navy = Color(0xFF245443)
val DeepNavy = Color(0xFF153E34)
val Sage = Color(0xFFACBDAA)
val MutedSage = Color(0xFF7D927C)
val WarmStoneLight = Color(0xFFCEC0BB)
val WarmStone = Color(0xFF8C7D76)

// Elevated dark surface (spec: Elevated #232E31)
val ElevatedSurface = Color(0xFF192320)

// Light Theme
val LightBackground = Color(0xFFF7F6F3)
val LightBackgroundSecondary = Color(0xFFF2F0EC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFCFBF9)
val LightSurfaceVariant = Color(0xFFF2F0EC)
val LightTextPrimary = Color(0xFF111111)
val LightTextSecondary = Color(0xFF666666)
val LightTextMuted = Color(0xFF8C8C8C)
val LightDivider = Color(0xFFE7E2DA)

// Dark Theme
val DarkBackground = Color(0xFF080D0C)
val DarkBackgroundSecondary = Color(0xFF111A17)
val DarkSurface = Color(0xFF192320)
val DarkSurfaceVariant = Color(0xFF202B25)
val DarkTextPrimary = Color(0xFFF4F6F3)
val DarkTextSecondary = Color(0xFF9AA8A1)
val DarkTextMuted = Color(0xFF738078)
val DarkDivider = Color(0xFF34433D)
val DarkEmeraldContainer = Color(0xFF203D30)

// AMOLED Theme
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0A0A)
val AmoledSurfaceVariant = Color(0xFF111111)
val AmoledEmeraldContainer = Color(0xFF0B2A22)

// Status Colors (spec: Success/Warning/Error/Information)
val RustDanger = Color(0xFFE5484D)
val RustLight  = Color(0xFFFAD4D6)
val SuccessGreen = Color(0xFF0F8F6A)
val SuccessLight = Color(0xFFD3E9E1)
val WarningAmber = Color(0xFFF5A524)
val InfoBlue = Color(0xFF2F6FEB)

// Reading Card surfaces (no glassmorphism on reading screens)
val ReadingLight = LightSurface
val ReadingDark = DarkSurface
val ReadingAmoled = AmoledSurface

// ── Stitch V2 tokens (design/stitch-v2) ─────────────────────────────────────
// Light ("Premium Spiritual Editorial"): navy primary, emerald secondary
val StitchLightSurface = Color(0xFFFCF9F8)     // cards sit on #F7F6F3 canvas
val StitchLightTextSecondary = Color(0xFF45474E)
val StitchLightOutline = Color(0xFF75777E)
// Dark ("Niyyah Dark"): emerald primary, luminance layering
val StitchDarkPrimaryBright = Color(0xFF61DCAC) // accents/countdowns on dark
val StitchDarkOnPrimary = Color(0xFF003827)
val StitchNavyChip = Color(0xFF203D30)          // active chip container (dark)
val StitchGold = Color(0xFFEEC064)              // tertiary in both modes

// Theme helper aliases — used in MaterialTheme color scheme assignments only
val EmeraldDim = EmeraldPrimary.copy(alpha = 0.2f)
val EmeraldSurface = EmeraldPrimary.copy(alpha = 0.1f)
val GoldLight = GoldAccent.copy(alpha = 0.4f)
val GoldDim = GoldAccent.copy(alpha = 0.8f)

// Figma 2026 botanical system — shared by Home, Quran, Hadith and Adhkar.
val BotanicalLightBackground = Color(0xFFF3F5F0)
val BotanicalLightSurface = Color(0xFFFFFFFF)
val BotanicalLightSurfaceSoft = Color(0xFFE8EEE6)
val BotanicalLightHero = Color(0xFFDFE9DD)
val BotanicalLightPrimary = Color(0xFF245443)
val BotanicalLightPrimaryContainer = Color(0xFFD9EACF)
val BotanicalLightText = Color(0xFF15241E)
val BotanicalLightMuted = Color(0xFF53625A)
val BotanicalLightOutline = Color(0xFFD5DED6)

val BotanicalDarkBackground = Color(0xFF080D0C)
val BotanicalDarkSurface = Color(0xFF192320)
val BotanicalDarkSurfaceSoft = Color(0xFF202B25)
val BotanicalDarkHero = Color(0xFF203D30)
val BotanicalDarkPrimary = Color(0xFFC3E8AC)
val BotanicalDarkOnPrimary = Color(0xFF153E34)
val BotanicalDarkText = Color(0xFFF4F6F3)
val BotanicalDarkMuted = Color(0xFF9AA8A1)
val BotanicalDarkOutline = Color(0xFF34433D)
