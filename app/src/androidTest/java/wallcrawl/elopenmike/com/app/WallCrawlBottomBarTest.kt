package wallcrawl.elopenmike.com.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ui.adaptive.ADAPTIVE_CONTENT_MAX_WIDTH
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

class WallCrawlBottomBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomBar_hasThreeLabelledDestinationsAndRoomForTouchTargets() {
        composeRule.setContent {
            WallCrawlTheme {
                WallCrawlBottomBar(
                    currentRoute = AppRoutes.TODAY,
                    onNavigate = {}
                )
            }
        }

        composeRule
            .onNodeWithTag(WALL_CRAWL_BOTTOM_BAR_TEST_TAG)
            .assertHeightIsAtLeast(80.dp)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        composeRule.onNodeWithText(resources.getString(R.string.nav_today)).assertIsSelected()
        composeRule.onNodeWithText(resources.getString(R.string.nav_progress)).assertExists()
        composeRule.onNodeWithText(resources.getString(R.string.nav_exercises)).assertExists()
        composeRule.onNodeWithText(resources.getString(R.string.nav_profile)).assertDoesNotExist()
    }

    @Test
    fun adaptiveScaffold_compactWidthRendersBottomBarWithoutNavigationRail() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        var profileOpened = false
        composeRule.setContent {
            SimulatedViewport(width = 390.dp, height = 800.dp) {
                WallCrawlTheme {
                    WallCrawlAdaptiveScaffold(
                        rootScreen = Screen.Today,
                        currentRoute = AppRoutes.TODAY,
                        navigationEnabled = true,
                        useReadableMaxWidth = true,
                        snackbarHostState = remember { SnackbarHostState() },
                        onNavigateRoot = {},
                        onOpenProfile = { profileOpened = true }
                    ) {
                        Box(Modifier.fillMaxSize().testTag("adaptive-content-pane"))
                    }
                }
            }
        }

        composeRule.onNodeWithTag(WALL_CRAWL_BOTTOM_BAR_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(WALL_CRAWL_NAV_RAIL_TEST_TAG).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.guided_profile_settings))
            .assertIsDisplayed()
            .performClick()
        assertThat(profileOpened).isTrue()
    }

    @Test
    fun adaptiveScaffold_mediumWidthRendersNavigationRailAndRespectsLock() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        var navigatedTo: Screen? = null
        var profileOpened = false
        var enabled by mutableStateOf(true)

        composeRule.setContent {
            SimulatedViewport(width = 680.dp, height = 400.dp) {
                WallCrawlTheme {
                    WallCrawlAdaptiveScaffold(
                        rootScreen = Screen.Today,
                        currentRoute = AppRoutes.TODAY,
                        navigationEnabled = enabled,
                        useReadableMaxWidth = true,
                        snackbarHostState = remember { SnackbarHostState() },
                        onNavigateRoot = { navigatedTo = it },
                        onOpenProfile = { profileOpened = true }
                    ) {
                        Box(Modifier.fillMaxSize().testTag("adaptive-content-pane"))
                    }
                }
            }
        }

        composeRule.onNodeWithTag(WALL_CRAWL_NAV_RAIL_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(WALL_CRAWL_BOTTOM_BAR_TEST_TAG).assertDoesNotExist()

        val inRail = hasAnyAncestor(hasTestTag(WALL_CRAWL_NAV_RAIL_TEST_TAG))
        composeRule.onNode(hasText(resources.getString(R.string.nav_today)) and inRail)
            .assertIsSelected()
            .assertIsEnabled()
        composeRule.onNode(hasText(resources.getString(R.string.nav_progress)) and inRail)
            .assertIsEnabled()
            .performClick()
        assertThat(navigatedTo).isEqualTo(Screen.Progress)

        composeRule.onNode(hasText(resources.getString(R.string.nav_profile)) and inRail)
            .assertIsEnabled()
            .performClick()
        assertThat(profileOpened).isTrue()

        composeRule.runOnIdle { enabled = false }
        composeRule.onNode(hasText(resources.getString(R.string.nav_exercises)) and inRail)
            .assertIsNotEnabled()
        composeRule.onNode(hasText(resources.getString(R.string.nav_profile)) and inRail)
            .assertIsNotEnabled()
    }

    @Test
    fun adaptiveScaffold_expandedWidthRendersNavigationRailAndConstrainsSingleColumnContent() {
        composeRule.setContent {
            SimulatedViewport(width = 1100.dp, height = 768.dp) {
                WallCrawlTheme {
                    WallCrawlAdaptiveScaffold(
                        rootScreen = Screen.Today,
                        currentRoute = AppRoutes.TODAY,
                        navigationEnabled = true,
                        useReadableMaxWidth = true,
                        snackbarHostState = remember { SnackbarHostState() },
                        onNavigateRoot = {},
                        onOpenProfile = {}
                    ) {
                        Box(Modifier.fillMaxSize().testTag("adaptive-content-pane"))
                    }
                }
            }
        }

        composeRule.onNodeWithTag(WALL_CRAWL_NAV_RAIL_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(WALL_CRAWL_BOTTOM_BAR_TEST_TAG).assertDoesNotExist()
        val railBounds = composeRule.onNodeWithTag(WALL_CRAWL_NAV_RAIL_TEST_TAG).getUnclippedBoundsInRoot()
        val contentBounds = composeRule.onNodeWithTag("adaptive-content-pane").getUnclippedBoundsInRoot()
        assertThat(contentBounds.width.value).isAtMost(ADAPTIVE_CONTENT_MAX_WIDTH.value + 1f)
        assertThat(contentBounds.left.value).isGreaterThan(railBounds.right.value)
    }

    /**
     * Scales density down when the physical test device is smaller than [width] × [height] so
     * tablet and landscape viewports stay fully inside the visible test window on portrait phones.
     */
    @Composable
    private fun SimulatedViewport(
        width: Dp,
        height: Dp,
        content: @Composable () -> Unit
    ) {
        val metrics = LocalResources.current.displayMetrics
        val baseDensity = LocalDensity.current
        val scaledDensity = minOf(
            baseDensity.density,
            (metrics.widthPixels * 0.95f) / width.value,
            (metrics.heightPixels * 0.85f) / height.value
        )
        CompositionLocalProvider(LocalDensity provides Density(scaledDensity, fontScale = 1f)) {
            Box(Modifier.requiredSize(width = width, height = height)) {
                content()
            }
        }
    }
}
