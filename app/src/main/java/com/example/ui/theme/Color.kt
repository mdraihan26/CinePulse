package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian Cinema Dark Palette
val ObsidianBg = Color(0xFF090A0F)
val ObsidianSurface = Color(0xFF10121A)
val ObsidianSurfaceContainer = Color(0xFF161924)
val ObsidianSurfaceHigh = Color(0xFF1F2332)
val ObsidianOutline = Color(0xFF2B3044)

// Signature Accents
val CinemaCoral = Color(0xFFFF4D5A)
val CinemaCoralSoft = Color(0xFF3A161C)
val AmberGold = Color(0xFFFFB020)
val AmberGoldSoft = Color(0xFF332611)
val SkyBangla = Color(0xFF38BDF8)
val SkyBanglaSoft = Color(0xFF102A3A)
val EmeraldLive = Color(0xFF34D399)
val RoseAnime = Color(0xFFF472B6)

// Text Hierarchy
val TextPrimary = Color(0xFFF4F5F8)
val TextSecondary = Color(0xFF9EA6BC)
val TextTertiary = Color(0xFF6A738C)

fun parseHexColor(hex: String, fallback: Color = CinemaCoral): Color {
    return try {
        val clean = hex.removePrefix("#")
        val value = clean.toLong(16)
        when (clean.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
