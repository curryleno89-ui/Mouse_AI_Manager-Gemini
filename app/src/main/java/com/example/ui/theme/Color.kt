package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep Scientific Slate-Indigo Dark Palette (Figma Round 01 Design System)
val SlateBg = Color(0xFF090E1A)               // bg/app
val SlateSurface = Color(0xFF0F172A)          // surface/primary
val SlateSurfaceContainer = Color(0xFF162033) // surface/secondary
val SurfaceElevated = Color(0xFF202B42)       // surface/elevated
val SlateSurfaceVariant = SurfaceElevated     // alias for M3 surfaceVariant / high container
val BorderSubtle = Color(0xFF29364D)          // border/subtle
val SlateBorder = BorderSubtle                // backward-compatible alias

// Brand & Accent Tokens
val AccentPrimary = Color(0xFF818CF8)         // accent/primary
val AccentContainer = Color(0xFF2B3163)       // accent/container
val OnAccent = Color(0xFF0B1020)              // on-accent
val IndigoPrimary = Color(0xFF6366F1)         // legacy saturated indigo preserved for compatibility
val IndigoLight = Color(0xFFA5B4FC)
val IndigoContainer = AccentContainer

// Semantic Status & Container Tokens
val EmeraldAccent = Color(0xFF10B981)         // status/success
val SuccessContainer = Color(0xFF0E2F2B)      // success/container
val EmeraldContainer = SuccessContainer

val AmberAccent = Color(0xFFF59E0B)           // status/warning
val WarningContainer = Color(0xFF33270F)      // warning/container
val AmberContainer = WarningContainer

val RoseError = Color(0xFFF43F5E)             // status/danger
val DangerContainer = Color(0xFF3A1A2A)       // danger/container
val RoseContainer = DangerContainer

// Domain Accents
val FemalePink = Color(0xFFEC4899)
val MaleBlue = Color(0xFF38BDF8)
val VioletAccent = Color(0xFFA855F7)

// Text Tokens
val TextPrimary = Color(0xFFF8FAFC)           // text/primary
val TextSecondary = Color(0xFF94A3B8)         // text/secondary
val TextMuted = Color(0xFF64748B)
