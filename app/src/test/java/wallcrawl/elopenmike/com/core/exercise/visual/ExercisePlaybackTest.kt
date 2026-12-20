package wallcrawl.elopenmike.com.core.exercise.visual

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Test

class ExercisePlaybackTest {
    private fun frames(directory: String) = (1..3).map { ExerciseVisual("$directory/frame-$it.svg") }

    @Test
    fun everyBundledPlacementResolvesToTheExpectedLocalArtwork() = runTest {
        val loader = javaClass.classLoader!!
        val text = loader.getResource("exercise-playback.json")!!.readText()
        val index = JSONObject(text)
        val playback = ExercisePlayback { text }
        for (directory in index.keys()) {
            val source = frames(directory)
            source.forEach { assertThat(loader.getResource(it.assetPath)).isNotNull() }
            val entries = index.getJSONArray(directory)
            val expected = (0 until entries.length()).map { i ->
                val entry = entries.getJSONObject(i)
                PlaybackFrame(
                    source[entry.getInt("frame") - 1],
                    entry.optDouble("scale", 1.0).toFloat(),
                    entry.optDouble("x", 0.0).toFloat(),
                    entry.optDouble("y", 0.0).toFloat(),
                    entry.optDouble("opacity", 1.0).toFloat()
                )
            }
            assertThat(playback.prepare(source)).isEqualTo(expected)
        }
    }

    @Test
    fun correctionsAreSpecificToTheResolvedVariantAndLeaveTheSourceOrderIntact() = runTest {
        val playback = ExercisePlayback { javaClass.classLoader!!.getResource("exercise-playback.json")!!.readText() }
        val female = frames("exercise-illustrations/female/decline-sit-up")
        val male = frames("exercise-illustrations/male/decline-sit-up")
        assertThat(playback.prepare(female).map { it.visual }).isEqualTo(listOf(female[1], female[0], female[2]))
        assertThat(playback.prepare(male).map { it.visual }).isEqualTo(male)
        assertThat(playback.prepare(frames("workout-guide/assets/pallof-press")).map { it.visual.assetPath })
            .containsExactly("workout-guide/assets/pallof-press/frame-1.svg", "workout-guide/assets/pallof-press/frame-3.svg")
            .inOrder()
        assertThat(playback.prepare(frames("exercise-illustrations/female/dead-hang"))).hasSize(1)
    }

    @Test
    fun missingInvalidOrMismatchedCorrectionsPreserveTheCompleteResolvedSequence() = runTest {
        val frames = frames("example")
        val expected = frames.map(::PlaybackFrame)
        assertThat(ExercisePlayback { throw IOException() }.prepare(frames)).isEqualTo(expected)
        for (text in listOf(
            "bad", "{}", """{"example":[{"frame":4}]}""",
            """{"example":[{"frame":1},{"frame":1}]}""",
            """{"example":[{"frame":2,"scale":0}]}""",
            """{"example":[{"frame":1},{"frame":2,"x":4}]}"""
        )) {
            assertThat(ExercisePlayback { text }.prepare(frames)).isEqualTo(expected)
        }
        val mixed = frames.take(2) + ExerciseVisual("other/frame-3.svg")
        val playback = ExercisePlayback { """{"example":[{"frame":2}]}""" }
        assertThat(playback.prepare(mixed)).isEqualTo(mixed.map(::PlaybackFrame))
        assertThat(playback.prepare(frames.take(1))).isEqualTo(expected.take(1))
    }
}
