package wallcrawl.elopenmike.com.core.ui.theme

import androidx.compose.ui.graphics.Color

// ==========================================
// Spider-Man Inspired Athletic Palette
// ==========================================

// 1. Signature Spider Scarlet Red (Primary Action & Branding)
val SpiderRedPrimary = Color(0xFFDE2045)
val SpiderRedVibrant = Color(0xFFFF6C87)
val SpiderRedLightMode = Color(0xFFC21738)
val SpiderRedDeep = Color(0xFF602334)
val SpiderRedLightContainer = Color(0xFFFCE4E9)
val SpiderRedGlow = Color(0x33DE2045)

// Aliases for compatibility
val CrimsonRedPrimary = SpiderRedPrimary
val CrimsonRedLight = SpiderRedVibrant
val CrimsonRedDark = SpiderRedDeep
val CrimsonRedGlow = SpiderRedGlow

// 2. Iconic Spider Royal Web Blue & Electric Cyan (Secondary & Accents)
val SpiderBluePrimary = Color(0xFF0066FF)
val SpiderBlueElectric = Color(0xFF38BDF8)
val SpiderBlueDark = Color(0xFF0D1B33)
val SpiderBlueDarkContainer = Color(0xFF13324A)
val SpiderBlueOnDarkContainer = Color(0xFFD9F1FF)
val SpiderBlueGlow = Color(0x2E0066FF)

// Aliases for compatibility
val WebBlueAccent = SpiderBlueElectric
val WebBlueGlow = SpiderBlueGlow

// 3. Competition Gold / Athletic Amber (Tertiary — distinct from Scarlet & Web Blue)
val AthleticGoldDark = Color(0xFFF5B731)
val AthleticGoldDarkContainer = Color(0xFF42320E)
val AthleticGoldOnDarkContainer = Color(0xFFFDE6A8)
val AthleticGoldLight = Color(0xFF895600)
val AthleticGoldLightContainer = Color(0xFFFEF0C7)
val AthleticGoldOnLightContainer = Color(0xFF3E2600)

// 4. Symbiote Obsidian & Dark Suit Graphite (Stepped Tonal Surface Ladder)
val ObsidianLowest = Color(0xFF0C0D0F)
val ObsidianBlack = Color(0xFF101113)
val DarkGraphiteBackground = Color(0xFF151618)
val GraphiteSurface = Color(0xFF17181B)
val GraphiteSurfaceLow = Color(0xFF1A1B1F)
val GraphiteSurfaceElevated = Color(0xFF202125)
val GraphiteSurfaceHigh = Color(0xFF28292F)
val GraphiteSurfaceHighest = Color(0xFF32343B)
val GraphiteOutline = Color(0xFF74767F)
val GraphiteBorder = Color(0xFF47494F)
val GraphiteDivider = Color(0xFF313238)

// 5. Functional State Colors (Semantic Error, Success & Warning)
val ErrorDark = Color(0xFFFF897D)
val ErrorContainerDark = Color(0xFF631B1B)
val OnErrorContainerDark = Color(0xFFFFDAD6)
val ErrorLight = Color(0xFFBA1A1A)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF5C0F0F)

val SuccessGreen = Color(0xFF10B981)
val SuccessGreenDark = Color(0xFF34D399)
val OnSuccessDark = Color(0xFF0B291E)
val SuccessContainerDark = Color(0xFF11382A)
val OnSuccessContainerDark = Color(0xFFA7F3D0)

/**
 * Darker success green for filled controls and for success text on light surfaces:
 * white on [SuccessGreen] only reaches about 2.2:1, which is below WCAG AA.
 */
val SuccessGreenDeep = Color(0xFF07704F)
val SuccessContainerLight = Color(0xFFD8F5E9)
val OnSuccessContainerLight = Color(0xFF054732)

val WarningAmber = Color(0xFFF59E0B)
val WarningAmberDark = Color(0xFFFBBF24)
val OnWarningDark = Color(0xFF2B1E02)
val WarningContainerDark = Color(0xFF422E06)
val OnWarningContainerDark = Color(0xFFFDE68A)
val WarningAmberLight = Color(0xFF8D5300)
val WarningContainerLight = Color(0xFFFEF3C7)
val OnWarningContainerLight = Color(0xFF4A2B00)

// 6. Web Silver & Typography Colors
val TextWhite = Color(0xFFFFFFFF)
val TextWebSilver = Color(0xFFDEDCDF)
val TextPrimary = Color(0xFFF5F4F2)
val TextSecondary = Color(0xFFB7B6BB)
val TextMutedDark = Color(0xFF9EA1AB)
val TextMuted = Color(0xFF64748B)
val TextDisabled = Color(0xFF54545C)

// ==========================================
// Light Theme Palette (Clean Athletic Daylight)
// ==========================================
val LightBackground = Color(0xFFF8F7F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceCard = Color(0xFFF5F4F2)
val LightSurfaceContainer = Color(0xFFEFEEEC)
val LightSurfaceContainerHigh = Color(0xFFE8E7E4)
val LightSurfaceContainerHighest = Color(0xFFE2E1DE)
val LightOutline = Color(0xFF737278)
val LightBorder = Color(0xFF9B9A9F)
val LightDivider = Color(0xFFDEDCDF)

val LightTextPrimary = Color(0xFF1B1B1F)
val LightTextSecondary = Color(0xFF54545C)
val LightTextMutedAccessible = Color(0xFF5E5F68)
val LightTextMuted = Color(0xFF64748B)
val LightTextDisabled = Color(0xFFB7B6BB)

val LightSpiderBluePrimary = Color(0xFF126494)
val LightSpiderBlueContainer = Color(0xFFDCEEFB)
val LightSpiderBlueOnContainer = Color(0xFF0A3652)
val LightSpiderBlueGlow = Color(0x1A126494)
