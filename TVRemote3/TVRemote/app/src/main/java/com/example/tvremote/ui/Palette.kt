package com.example.tvremote.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colours for one theme. Contrast of text on cards is kept at or above 4.5:1 for readability. */
data class Palette(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val power: Color,
    val online: Color
)

val LightPalette = Palette(
    background = Color(0xFFE6E9F2),
    card = Color(0xFFF3F5FA),
    ink = Color(0xFF1C2030),
    muted = Color(0xFF5C6377),
    accent = Color(0xFF1565C0),
    power = Color(0xFFC62828),
    online = Color(0xFF2E7D32)
)

val DarkPalette = Palette(
    background = Color(0xFF14171F),
    card = Color(0xFF1F2430),
    ink = Color(0xFFEEF1F8),
    muted = Color(0xFFB0B7CA),
    accent = Color(0xFF64B5F6),
    power = Color(0xFFFF7B7B),
    online = Color(0xFF4CD964)
)

val LocalPalette = staticCompositionLocalOf { LightPalette }
