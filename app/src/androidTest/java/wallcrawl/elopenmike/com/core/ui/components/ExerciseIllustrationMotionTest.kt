package wallcrawl.elopenmike.com.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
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

    @Test fun sealJackInterpolatesAndReturnsToItsFirstPoseWithReducedMotion() =
        checkMotion(210, "seal-jack", 9)

    @Test fun bundledMotionDrawsDistinctIntermediatePosesIncludingTheWalkingLoopSeam() = runBlocking<Unit> {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val provider = app.container.exerciseVisualProvider
        fun files(variant: String) = app.assets.list("exercise-motion/$variant")!!.toSet()
        val assets = files("male")
        assertThat(assets).hasSize(302)
        assertThat(files("female")).isEqualTo(assets)
        val first = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val middle = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val last = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        for (name in assets) {
            val id = name.removeSuffix(".svg")
            assertThat(app.container.exerciseCatalog.getExerciseById(id)).isNotNull()
            for (variant in IllustrationVariant.entries) {
                val frames = provider.playbackFor(provider.framesFor(id, variant))
                val file = frames.single().visual
                assertThat(file.assetPath).isEqualTo("exercise-motion/${variant.assetDirectory}/$name")
                val motion = requireNotNull(file.motion)
                val drawing = MotionDrawing(app.assets, frames)
                fun render(image: Bitmap, position: Float) {
                    image.eraseColor(Color.TRANSPARENT)
                    drawing.draw(Canvas(image), position, 160f, 160f)
                }
                val index = if (motion.continuous) motion.poses - 1 else motion.poses / 2
                render(first, index.toFloat())
                render(middle, index + 0.5f)
                render(last, ((index + 1) % motion.poses).toFloat())
                check(!first.sameAs(last) && !middle.sameAs(first) && !middle.sameAs(last)) {
                    "Duplicate pose in ${file.assetPath} near index $index"
                }
            }
        }
        listOf(first, middle, last).forEach { it.recycle() }
    }

    @Test fun lightAndDarkThumbnailsMatchTheFirstPoseWithoutDecodingTheSequence() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val provider = app.container.exerciseVisualProvider
        val id = "bodyweight-squat"
        assertThat(app.container.exerciseCatalog.getExerciseById(id)).isNotNull()
        val frames = provider.playbackFor(provider.framesFor(id, IllustrationVariant.FEMALE))
        val thumbnail = MotionDrawing(app.assets, frames, animate = false)
        val full = MotionDrawing(app.assets, frames)
        fun render(drawing: MotionDrawing, light: Boolean) =
            Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).also {
                drawing.draw(Canvas(it), 0f, 160f, 160f, lightTheme = light)
            }
        val dark = render(thumbnail, false)
        val light = render(thumbnail, true)
        val firstDark = render(full, false)
        val firstLight = render(full, true)
        assertThat(dark.sameAs(firstDark)).isTrue()
        assertThat(light.sameAs(firstLight)).isTrue()
        assertThat(dark.sameAs(light)).isFalse()
        listOf(dark, light, firstDark, firstLight).forEach { it.recycle() }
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

    private fun checkMotion(height: Int, id: String = "incline-dumbbell-press", poses: Int = 7) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication
        val exercise = runBlocking { app.container.exerciseCatalog.getExerciseById(id)!! }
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
        // The sequence loads on a background thread. The test clock controls the motion.
        compose.mainClock.advanceTimeBy(640)
        compose.waitUntil(8_000) {
            compose.mainClock.advanceTimeBy(32)
            sampleArtwork().let { hasArtwork(it) && it != still }
        }
        compose.mainClock.advanceTimeBy(48)
        val transition = sampleArtwork()
        compose.mainClock.advanceTimeBy(200)
        val second = sampleArtwork()
        assertThat(hasArtwork(transition)).isTrue()
        assertThat(hasArtwork(second)).isTrue()
        assertThat(second).isNotEqualTo(still)
        assertThat(transition).isNotEqualTo(still)
        assertThat(transition).isNotEqualTo(second)
        compose.runOnIdle { motion.scaleFactor = 0f }
        compose.mainClock.advanceTimeBy(64)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(8_000) { sampleArtwork() == still }
        compose.mainClock.advanceTimeBy(1_100)
        assertThat(sampleArtwork()).isEqualTo(still)
        if (height == 210) {
            compose.onNodeWithText(app.getString(R.string.illustration_frame_counter, "1", poses.toString())).assertExists()
        }
    }
}
