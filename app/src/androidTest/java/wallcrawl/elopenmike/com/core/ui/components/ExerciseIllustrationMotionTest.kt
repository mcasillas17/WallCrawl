package wallcrawl.elopenmike.com.core.ui.components

import android.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.model.IllustrationVariant
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

class ExerciseIllustrationMotionTest {
    private val motion = object : MotionDurationScale {
        override var scaleFactor by mutableFloatStateOf(0f)
    }
    @get:Rule val compose = createComposeRule(motion)

    @Test fun compactWorkoutIllustrationRespectsMotionChanges() = checkMotion(88)

    @Test fun expandedWorkoutIllustrationRespectsMotionChanges() = checkMotion(210)

    @Test fun bothProfilesUseOnlyTheOriginalIndexedFrames() = runBlocking<Unit> {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val provider = app.container.exerciseVisualProvider
        assertThat(app.assets.list("exercise-motion").orEmpty().toList()).isEmpty()
        for (variant in IllustrationVariant.entries) {
            val base = "exercise-illustrations/${variant.assetDirectory}"
            val exercises = requireNotNull(app.assets.list(base))
            assertThat(exercises.size).isEqualTo(331)
            for (id in exercises) {
                assertThat(app.container.exerciseCatalog.getExerciseById(id)).isNotNull()
                val frames = provider.framesFor(id, variant)
                val paths = (1..3).map { "$base/$id/frame-$it.svg" }
                assertThat(frames.map { it.assetPath }).containsExactlyElementsIn(paths).inOrder()
                val played = provider.playbackFor(frames)
                assertThat(played).isNotEmpty()
                for (pose in played) assertThat(pose.visual).isIn(frames)
                if (id == "bear-plank") assertThat(played.single().visual).isEqualTo(frames.last())
            }
        }
    }

    @Test fun heldPoseKeepsItsLocalizedFrameLabelWithoutCycling() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val exercise = runBlocking {
            app.container.exerciseCatalog.getExerciseById("supine-wall-supported-piriformis-stretch")!!
        }
        motion.scaleFactor = 1f
        compose.setContent {
            WallCrawlTheme {
                ExerciseIllustration(exercise, app.container.exerciseVisualProvider, height = 210)
            }
        }
        val counter = app.getString(R.string.illustration_frame_counter, "1", "1")
        compose.waitUntil(15_000) { compose.onAllNodesWithText(counter).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText(counter).assertExists()
        compose.onNodeWithContentDescription(
            app.getString(R.string.illustration_content_description, exercise.name)
        ).assertExists()
    }

    private fun checkMotion(height: Int) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val exercise = runBlocking { app.container.exerciseCatalog.getExerciseById("incline-dumbbell-press")!! }
        compose.setContent {
            WallCrawlTheme {
                val modifier = if (height == 88) Modifier.width(88.dp) else Modifier
                ExerciseIllustration(exercise, app.container.exerciseVisualProvider, modifier, height)
            }
        }
        val description = app.getString(R.string.illustration_content_description, exercise.name)
        val images = compose.onAllNodesWithContentDescription(description)
        fun sampleArtwork(): List<Int> {
            if (images.fetchSemanticsNodes().isEmpty()) return emptyList()
            val pixels = images[0].captureToImage().asAndroidBitmap()
            // Sample the square canvas, clear of the counter. A single row may only
            // cross stationary equipment, even when the lifter's arms are moving.
            val side = minOf(pixels.width, pixels.height)
            val left = (pixels.width - side) / 2
            val top = (pixels.height - side) / 2
            val step = maxOf(1, side / 96)
            return buildList {
                for (y in side / 8 until side * 7 / 8 step step) {
                    for (x in side / 8 until side * 7 / 8 step step) {
                        add(Color.red(pixels.getPixel(left + x, top + y)))
                    }
                }
            }
        }
        fun hasArtwork(row: List<Int>) = row.isNotEmpty() && row.max() - row.min() > 16
        compose.waitUntil(15_000) { hasArtwork(sampleArtwork()) }
        val still = sampleArtwork()
        compose.mainClock.advanceTimeBy(1_100)
        assertThat(sampleArtwork()).isEqualTo(still)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { motion.scaleFactor = 1f }
        // The description appears after all painters load. Stop the test clock
        // inside the 180 ms blend following the 670 ms hold, then on pose two.
        // Device draw latency must not advance the clock past either sample.
        compose.mainClock.advanceTimeBy(784)
        compose.waitUntil(8_000) { sampleArtwork().let { hasArtwork(it) && it != still } }
        val transition = sampleArtwork()
        compose.mainClock.advanceTimeBy(200)
        compose.waitUntil(8_000) { sampleArtwork().let { hasArtwork(it) && it != transition } }
        val second = sampleArtwork()
        assertThat(hasArtwork(transition)).isTrue()
        assertThat(hasArtwork(second)).isTrue()
        assertThat(second).isNotEqualTo(still)
        assertThat(transition).isNotEqualTo(still)
        assertThat(transition).isNotEqualTo(second)
        if (height == 210) {
            compose.onNodeWithText(app.getString(R.string.illustration_frame_counter, "2", "3")).assertExists()
        }
        compose.runOnIdle { motion.scaleFactor = 0f }
        compose.mainClock.advanceTimeBy(64)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(8_000) { sampleArtwork() == still }
        compose.mainClock.advanceTimeBy(1_100)
        assertThat(sampleArtwork()).isEqualTo(still)
        if (height == 210) {
            compose.onNodeWithText(app.getString(R.string.illustration_frame_counter, "1", "3")).assertExists()
        }
    }
}
