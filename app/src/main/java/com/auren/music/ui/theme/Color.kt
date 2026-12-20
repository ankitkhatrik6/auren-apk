package com.auren.music.ui.theme

import androidx.compose.ui.graphics.Color

// OLED-first dark graphite foundation
val AurenBgOled = Color(0xFF000000)
val AurenBackground = Color(0xFF080808)
val AurenBackgroundSecondary = Color(0xFF101010)
val AurenSurface = Color(0xFF101010)
val AurenSurfaceElevated = Color(0xFF171717)
val AurenCard = Color(0xFF161618)
val AurenCardHover = Color(0xFF202024)

// Liquid Glass specular hairlines & translucent graphite
val AurenGlassFill = Color(0xBF141416)
val AurenGlassFillElevated = Color(0xD61A1A1D)
val AurenGlassFillSubtle = Color(0x8A121214)
val AurenGlassHighlight = Color(0x26FFFFFF)
val AurenGlassBorder = Color(0x18FFFFFF)
val AurenDivider = Color(0x14FFFFFF)
val AurenBorder = Color(0x1AFFFFFF)

// Editorial monochrome text ramp
val AurenTextPrimary = Color(0xFFF5F3F0)
val AurenTextSecondary = Color(0xFFA09B99)
val AurenTextMuted = Color(0xFF686463)

// Idle fallback accent: calm brushed silver (when no track has ever played)
val AurenSilverAccent = Color(0xFFC8C4C2)
val AurenSilverVibrant = Color(0xFFE0DCDA)
val AurenSilverMuted = Color(0xFF8C8886)
val AurenSilverDeep = Color(0xFF1F1F22)

// Semantic status tokens (restrained & readable on dark OLED)
val AurenError = Color(0xFFE06C75)
val AurenSuccess = Color(0xFF78B899)
val AurenWarning = Color(0xFFD9A664)
val AurenCrimson = AurenSilverAccent // legacy alias kept for compile compatibility
val AurenDeepBurgundy = AurenSilverDeep
val AurenBrightCrimson = AurenSilverVibrant
val AurenRose = AurenSilverAccent
