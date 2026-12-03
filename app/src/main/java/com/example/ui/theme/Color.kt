package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Deep Midnight Navy Foundations
val NavyDeep = Color(0xFF060A14)
val NavyBase = Color(0xFF0B1221)
val NavySurface = Color(0xFF111A2E)
val NavyElevated = Color(0xFF17223B)
val NavyBorder = Color(0xFF233252)

// Electric Blue & Purple Accents
val ElectricBlue = Color(0xFF3B82F6)
val ElectricBlueBright = Color(0xFF60A5FA)
val IndigoPulse = Color(0xFF6366F1)
val VioletGlow = Color(0xFF8B5CF6)
val CyanSignal = Color(0xFF06B6D4)

// Semantic Status Colors
val EmeraldOnline = Color(0xFF10B981)
val AmberPending = Color(0xFFF59E0B)
val RoseAlert = Color(0xFFF43F5E)

// Typography Neutrals
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

object FriendMapGradients {
    val BluePurple = Brush.linearGradient(
        colors = listOf(ElectricBlue, IndigoPulse, VioletGlow)
    )

    val CyanBlue = Brush.linearGradient(
        colors = listOf(CyanSignal, ElectricBlue)
    )

    val CardGlow = Brush.linearGradient(
        colors = listOf(Color(0xFF1A2847), Color(0xFF131C33))
    )

    val HeroSurface = Brush.verticalGradient(
        colors = listOf(Color(0xFF141F3A), NavyBase)
    )
}
