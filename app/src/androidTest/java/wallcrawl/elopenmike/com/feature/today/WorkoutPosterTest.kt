package wallcrawl.elopenmike.com.feature.today

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

class WorkoutPosterTest {
    @get:Rule val compose = createComposeRule()

    @Test fun spanishUpperBodyTitleClearsSubtitleAndArtOnNarrowScreens() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = (context.applicationContext as WallCrawlApplication).container
        // Artwork is read from the loaded exercise catalog, just as it is after planning.
        runBlocking { checkNotNull(container.exerciseCatalog.getExerciseById("push-up")) }
        val config = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag("es-MX")))
            screenWidthDp = 320
        }
        val spanish = context.createConfigurationContext(config)
        val scale = mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides spanish, LocalResources provides spanish.resources,
                LocalConfiguration provides config, LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)
            ) {
                WallCrawlTheme {
                    Surface {
                        // 320 dp screen minus the two 20 dp page margins.
                        Box(Modifier.width(280.dp)) {
                            WorkoutPoster(WorkoutTitleSpec(WorkoutSplit.UPPER_BODY, WorkoutEmphasis.POWER_AND_HYPERTROPHY),
                                "push-up", container.exerciseVisualProvider)
                        }
                    }
                }
            }
        }
        val art = hasContentDescription("Demostración de", substring = true)
        compose.waitUntil(5_000) { compose.onAllNodes(art).fetchSemanticsNodes().isNotEmpty() }
        for (fontScale in listOf(1f, 1.5f, 2f)) {
            compose.runOnIdle { scale.floatValue = fontScale }
            val title = compose.onNodeWithText("TREN SUPERIOR", useUnmergedTree = true)
            val subtitle = compose.onNodeWithText("Potencia e hipertrofia", useUnmergedTree = true)
            val figure = compose.onNode(art).getUnclippedBoundsInRoot()
            assertThat(title.getUnclippedBoundsInRoot().bottom).isLessThan(subtitle.getUnclippedBoundsInRoot().top)
            for (label in listOf(title, subtitle)) {
                val bounds = label.getUnclippedBoundsInRoot()
                assertThat(bounds.right <= figure.left || bounds.bottom <= figure.top).isTrue()
                val layouts = mutableListOf<TextLayoutResult>()
                label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val result = layouts.single()
                assertThat(result.hasVisualOverflow).isFalse()
            }
        }
    }
}
