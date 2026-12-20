package wallcrawl.elopenmike.com.core.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import wallcrawl.elopenmike.com.core.model.ThemePreference

/**
 * Semantic color roles outside Material 3's standard [androidx.compose.material3.ColorScheme].
 * Every foreground/background pair is verified to meet WCAG AA (>= 4.5:1) in both themes.
 */
@Immutable
data class WallCrawlExtendedColors(
    val brandCta: Color,
    val onBrandCta: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val accentText: Color,
    val mutedText: Color,
    val isDark: Boolean
)

internal val DarkWallCrawlExtendedColors = WallCrawlExtendedColors(
    brandCta = SpiderRedPrimary,
    onBrandCta = TextWhite,
    success = SuccessGreenDark,
    onSuccess = OnSuccessDark,
    successContainer = SuccessContainerDark,
    onSuccessContainer = OnSuccessContainerDark,
    warning = WarningAmberDark,
    onWarning = OnWarningDark,
    warningContainer = WarningContainerDark,
    onWarningContainer = OnWarningContainerDark,
    accentText = SpiderRedVibrant,
    mutedText = TextMutedDark,
    isDark = true
)

internal val LightWallCrawlExtendedColors = WallCrawlExtendedColors(
    brandCta = SpiderRedPrimary,
    onBrandCta = TextWhite,
    success = SuccessGreenDeep,
    onSuccess = TextWhite,
    successContainer = SuccessContainerLight,
    onSuccessContainer = OnSuccessContainerLight,
    warning = WarningAmberLight,
    onWarning = TextWhite,
    warningContainer = WarningContainerLight,
    onWarningContainer = OnWarningContainerLight,
    accentText = SpiderRedLightMode,
    mutedText = LightTextMutedAccessible,
    isDark = false
)

val LocalWallCrawlColors = staticCompositionLocalOf { DarkWallCrawlExtendedColors }

object WallCrawlTheme {
    val extendedColors: WallCrawlExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalWallCrawlColors.current
}

internal val DarkColorScheme = darkColorScheme(
    primary = SpiderRedVibrant,
    onPrimary = ObsidianBlack,
    primaryContainer = SpiderRedDeep,
    onPrimaryContainer = TextWhite,
    inversePrimary = SpiderRedLightMode,
    secondary = SpiderBlueElectric,
    onSecondary = ObsidianBlack,
    secondaryContainer = SpiderBlueDarkContainer,
    onSecondaryContainer = SpiderBlueOnDarkContainer,
    tertiary = AthleticGoldDark,
    onTertiary = ObsidianBlack,
    tertiaryContainer = AthleticGoldDarkContainer,
    onTertiaryContainer = AthleticGoldOnDarkContainer,
    error = ErrorDark,
    onError = ObsidianBlack,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = GraphiteSurface,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianLowest,
    surfaceContainerLow = GraphiteSurfaceLow,
    surfaceContainer = GraphiteSurfaceElevated,
    surfaceContainerHigh = GraphiteSurfaceHigh,
    surfaceContainerHighest = GraphiteSurfaceHighest,
    inverseSurface = TextPrimary,
    inverseOnSurface = LightTextPrimary,
    outline = GraphiteOutline,
    outlineVariant = GraphiteDivider
)

internal val LightColorScheme = lightColorScheme(
    primary = SpiderRedLightMode,
    onPrimary = TextWhite,
    primaryContainer = SpiderRedLightContainer,
    onPrimaryContainer = SpiderRedDeep,
    inversePrimary = SpiderRedVibrant,
    secondary = LightSpiderBluePrimary,
    onSecondary = TextWhite,
    secondaryContainer = LightSpiderBlueContainer,
    onSecondaryContainer = LightSpiderBlueOnContainer,
    tertiary = AthleticGoldLight,
    onTertiary = TextWhite,
    tertiaryContainer = AthleticGoldLightContainer,
    onTertiaryContainer = AthleticGoldOnLightContainer,
    error = ErrorLight,
    onError = TextWhite,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceCard,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceCard,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = GraphiteSurfaceElevated,
    inverseOnSurface = TextPrimary,
    outline = LightOutline,
    outlineVariant = LightDivider
)

@Composable
fun WallCrawlTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (isDark) DarkWallCrawlExtendedColors else LightWallCrawlExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        val activity = view.context as? Activity
        DisposableEffect(isDark) {
            val window = activity?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
            onDispose {}
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WallCrawlTypography
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalWallCrawlColors provides extendedColors,
            content = content
        )
    }
}
