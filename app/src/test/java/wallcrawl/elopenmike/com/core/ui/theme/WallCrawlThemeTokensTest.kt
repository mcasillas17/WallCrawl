package wallcrawl.elopenmike.com.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.math.pow
import org.junit.Test

/**
 * Verifies WCAG AA contrast ratios, distinct Material 3 chromatic/elevation roles, and
 * typography token invariants across both Dark and Light WallCrawl themes.
 */
class WallCrawlThemeTokensTest {

    @Test
    fun darkTheme_everyForegroundAndContainerPairMeetsWcagAa() {
        assertThemeAccessibility("Dark", DarkColorScheme, DarkWallCrawlExtendedColors)
    }

    @Test
    fun lightTheme_everyForegroundAndContainerPairMeetsWcagAa() {
        assertThemeAccessibility("Light", LightColorScheme, LightWallCrawlExtendedColors)
    }

    @Test
    fun bothThemes_defineDistinctPrimarySecondaryAndTertiaryRoles() {
        listOf("Dark" to DarkColorScheme, "Light" to LightColorScheme).forEach { (name, scheme) ->
            assertWithMessage("$name primary must differ from tertiary")
                .that(scheme.tertiary).isNotEqualTo(scheme.primary)
            assertWithMessage("$name secondary must differ from tertiary")
                .that(scheme.tertiary).isNotEqualTo(scheme.secondary)
            assertWithMessage("$name primary must differ from secondary")
                .that(scheme.primary).isNotEqualTo(scheme.secondary)
        }
    }

    @Test
    fun darkTheme_tonalSurfaceLadderStepsMonotonicallyUpward() {
        val ladder = listOf(
            DarkColorScheme.surfaceContainerLowest,
            DarkColorScheme.surface,
            DarkColorScheme.surfaceContainerLow,
            DarkColorScheme.surfaceContainer,
            DarkColorScheme.surfaceContainerHigh,
            DarkColorScheme.surfaceContainerHighest
        )
        assertThat(ladder.distinct()).hasSize(ladder.size)
        val luminances = ladder.map(::relativeLuminance)
        for (i in 0 until luminances.lastIndex) {
            assertWithMessage("Dark surface step $i should be darker than step ${i + 1}")
                .that(luminances[i]).isLessThan(luminances[i + 1])
        }
    }

    @Test
    fun lightTheme_tonalSurfaceLadderStepsMonotonicallyDownward() {
        val ladder = listOf(
            LightColorScheme.surfaceContainerLowest,
            LightColorScheme.surfaceContainerLow,
            LightColorScheme.surfaceContainer,
            LightColorScheme.surfaceContainerHigh,
            LightColorScheme.surfaceContainerHighest
        )
        assertThat(ladder.distinct()).hasSize(ladder.size)
        val luminances = ladder.map(::relativeLuminance)
        for (i in 0 until luminances.lastIndex) {
            assertWithMessage("Light surface step $i should be lighter than step ${i + 1}")
                .that(luminances[i]).isGreaterThan(luminances[i + 1])
        }
    }

    @Test
    fun typographyLeavesColorUnspecifiedAndSupportsTabularNumerals() {
        val styles = listOf(
            WallCrawlTypography.displayLarge,
            WallCrawlTypography.displayMedium,
            WallCrawlTypography.displaySmall,
            WallCrawlTypography.headlineLarge,
            WallCrawlTypography.headlineMedium,
            WallCrawlTypography.headlineSmall,
            WallCrawlTypography.titleLarge,
            WallCrawlTypography.titleMedium,
            WallCrawlTypography.titleSmall,
            WallCrawlTypography.bodyLarge,
            WallCrawlTypography.bodyMedium,
            WallCrawlTypography.bodySmall,
            WallCrawlTypography.labelLarge,
            WallCrawlTypography.labelMedium,
            WallCrawlTypography.labelSmall
        )
        styles.forEach { style ->
            assertThat(style.color).isEqualTo(Color.Unspecified)
        }
        assertThat(WallCrawlTypography.displayLarge.fontFamily).isEqualTo(WallCrawlDisplayFont)
        assertThat(WallCrawlTypography.titleLarge.tabularNumbers().fontFeatureSettings).isEqualTo("tnum")
    }

    private fun assertThemeAccessibility(
        name: String,
        scheme: ColorScheme,
        extended: WallCrawlExtendedColors
    ) {
        val surfaces = listOf(
            "background" to scheme.background,
            "surface" to scheme.surface,
            "surfaceContainerLowest" to scheme.surfaceContainerLowest,
            "surfaceContainerLow" to scheme.surfaceContainerLow,
            "surfaceContainer" to scheme.surfaceContainer,
            "surfaceContainerHigh" to scheme.surfaceContainerHigh,
            "surfaceContainerHighest" to scheme.surfaceContainerHighest
        )
        val foregrounds = listOf(
            "onSurface" to scheme.onSurface,
            "onSurfaceVariant" to scheme.onSurfaceVariant,
            "mutedText" to extended.mutedText,
            "primary" to scheme.primary,
            "secondary" to scheme.secondary,
            "tertiary" to scheme.tertiary,
            "error" to scheme.error,
            "accentText" to extended.accentText,
            "success" to extended.success,
            "warning" to extended.warning
        )
        foregrounds.forEach { (fgName, fg) ->
            surfaces.forEach { (bgName, bg) ->
                assertWithMessage("$name: $fgName on $bgName must meet WCAG AA (4.5:1)")
                    .that(contrastRatio(fg, bg)).isAtLeast(WCAG_AA_TEXT)
            }
        }

        val pairedContainers = listOf(
            "onPrimary on primary" to (scheme.onPrimary to scheme.primary),
            "onPrimaryContainer on primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
            "onSecondary on secondary" to (scheme.onSecondary to scheme.secondary),
            "onSecondaryContainer on secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
            "onTertiary on tertiary" to (scheme.onTertiary to scheme.tertiary),
            "onTertiaryContainer on tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
            "onError on error" to (scheme.onError to scheme.error),
            "onErrorContainer on errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
            "inverseOnSurface on inverseSurface" to (scheme.inverseOnSurface to scheme.inverseSurface),
            "inversePrimary on inverseSurface" to (scheme.inversePrimary to scheme.inverseSurface),
            "onBrandCta on brandCta" to (extended.onBrandCta to extended.brandCta),
            "onSuccess on success" to (extended.onSuccess to extended.success),
            "onSuccessContainer on successContainer" to (extended.onSuccessContainer to extended.successContainer),
            "onWarning on warning" to (extended.onWarning to extended.warning),
            "onWarningContainer on warningContainer" to (extended.onWarningContainer to extended.warningContainer)
        )
        pairedContainers.forEach { (label, pair) ->
            assertWithMessage("$name: $label must meet WCAG AA (4.5:1)")
                .that(contrastRatio(pair.first, pair.second)).isAtLeast(WCAG_AA_TEXT)
        }

        surfaces.filterNot { it.first == "surfaceContainerHighest" }.forEach { (bgName, bg) ->
            assertWithMessage("$name: outline on $bgName must meet WCAG AA non-text (3.0:1)")
                .that(contrastRatio(scheme.outline, bg)).isAtLeast(WCAG_AA_NON_TEXT)
        }
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val v = channel.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    private companion object {
        const val WCAG_AA_TEXT = 4.5
        const val WCAG_AA_NON_TEXT = 3.0
    }
}
