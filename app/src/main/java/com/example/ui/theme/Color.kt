package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Midnight Slate & Arcade Gold Palette
val SlateBackground = Color(0xFF0E1422)
val SlateSurface = Color(0xFF161F33)
val SlateSurfaceElevated = Color(0xFF1E2942)
val SlateSurfaceHigh = Color(0xFF283554)
val BoardFrameColor = Color(0xFF1A243B)
val BoardGridEmpty = Color(0xFF121A2C)
val BoardGridLine = Color(0xFF25324F)

val ArcadeGold = Color(0xFFF5B731)
val ArcadeGoldSoft = Color(0x33F5B731)
val ArcadeCyan = Color(0xFF22D3EE)
val ArcadeCyanSoft = Color(0x3322D3EE)
val ArcadeCoral = Color(0xFFFF6B6B)
val ArcadeEmerald = Color(0xFF2CE69B)

val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

// Light palette fallback
val LightBackground = Color(0xFFF4F6FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE6ECF7)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)

// Jewel Block Color Triplets (base, highlight, shadow)
data class JewelPalette(
    val base: Color,
    val highlight: Color,
    val shadow: Color
)

val JewelAmber = JewelPalette(
    base = Color(0xFFF59E0B),
    highlight = Color(0xFFFCD34D),
    shadow = Color(0xFFB45309)
)

val JewelCyan = JewelPalette(
    base = Color(0xFF06B6D4),
    highlight = Color(0xFF67E8F9),
    shadow = Color(0xFF0E7490)
)

val JewelCoral = JewelPalette(
    base = Color(0xFFF43F5E),
    highlight = Color(0xFFFDA4AF),
    shadow = Color(0xFFBE123C)
)

val JewelEmerald = JewelPalette(
    base = Color(0xFF10B981),
    highlight = Color(0xFF6EE7B7),
    shadow = Color(0xFF047857)
)

val JewelViolet = JewelPalette(
    base = Color(0xFF8B5CF6),
    highlight = Color(0xFFC4B5FD),
    shadow = Color(0xFF5B21B6)
)

val JewelSky = JewelPalette(
    base = Color(0xFF3B82F6),
    highlight = Color(0xFF93C5FD),
    shadow = Color(0xFF1D4ED8)
)

val JewelOrange = JewelPalette(
    base = Color(0xFFFB7185),
    highlight = Color(0xFFFECDD3),
    shadow = Color(0xFFBE123C)
)
