package wallcrawl.elopenmike.com.core.exercise.visual

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlinx.coroutines.test.runTest
import wallcrawl.elopenmike.com.core.model.IllustrationVariant
import wallcrawl.elopenmike.com.core.exercise.workoutguide.WorkoutGuideCatalogSnapshot
import wallcrawl.elopenmike.com.core.exercise.workoutguide.WorkoutGuideCatalogSource
import wallcrawl.elopenmike.com.core.exercise.workoutguide.testCatalogAttribution

class WorkoutGuideVisualProviderTest {

    private val inclineFrames = (1..3).map { frame ->
        ExerciseVisual("workout-guide/assets/incline-dumbbell-press/frame-$frame.svg")
    }
    private val pullUpFrames = (1..3).map { frame ->
        ExerciseVisual("workout-guide/assets/pull-up/frame-$frame.svg")
    }
    private val snapshot = WorkoutGuideCatalogSnapshot(
        exercises = emptyList(),
        framesByExerciseId = mapOf(
            "incline-dumbbell-press" to inclineFrames,
            "pull-ups" to pullUpFrames
        ),
        catalogAttribution = testCatalogAttribution(frameCount = 6)
    )
    private val provider = WorkoutGuideVisualProvider(FixedSource(snapshot))

    @Test
    fun chosenVariantReturnsItsCompleteSequenceAndMissingVariantFallsBackAsAWhole() = runTest {
        val paths = (1..3).map { "exercise-illustrations/female/pull-ups/frame-$it.svg" }
        val index = """{"schemaVersion":1,"exercises":{"pull-ups":{"female":${org.json.JSONArray(paths)}}}}"""
        val variants = WorkoutGuideVisualProvider(FixedSource(snapshot), IllustrationCatalog { index })
        assertThat(variants.framesFor(" PULL-UPS ", IllustrationVariant.FEMALE).map { it.assetPath })
            .containsExactlyElementsIn(paths).inOrder()
        assertThat(variants.framesFor("pull-ups", IllustrationVariant.MALE)).isEqualTo(pullUpFrames)
        assertThat(variants.framesFor("unknown", IllustrationVariant.FEMALE)).isEmpty()
    }

    @Test
    fun framesFor_directCatalogId_returnsOrderedBundledFrames() {
        assertThat(provider.framesFor("incline-dumbbell-press").map { it.assetPath })
            .containsExactly(
                "workout-guide/assets/incline-dumbbell-press/frame-1.svg",
                "workout-guide/assets/incline-dumbbell-press/frame-2.svg",
                "workout-guide/assets/incline-dumbbell-press/frame-3.svg"
            )
            .inOrder()
    }

    @Test
    fun framesFor_wallCrawlAlias_mapsToPinnedUpstreamAssetId() {
        assertThat(provider.framesFor("pull-ups").map { it.assetPath })
            .containsExactly(
                "workout-guide/assets/pull-up/frame-1.svg",
                "workout-guide/assets/pull-up/frame-2.svg",
                "workout-guide/assets/pull-up/frame-3.svg"
            )
            .inOrder()
    }

    @Test
    fun framesFor_unknownOrBlankId_returnsNoFrames() {
        assertThat(provider.framesFor("unknown-exercise")).isEmpty()
        assertThat(provider.framesFor(" ")).isEmpty()
    }

    @Test fun motionRequiresACatalogEntryAndReplacesBothVariantAndFallbackSequences() = runTest {
        val ids = listOf("ab-wheel", "hack-squat", "seal-jack", "walking-lunge", "glute-bridge")
        assertThat(provider.framesFor("ab-wheel")).isEmpty()
        val motionProvider = WorkoutGuideVisualProvider(FixedSource(snapshot.copy(
            framesByExerciseId = ids.associateWith { inclineFrames }
        )))
        for (id in ids) {
            val originals = motionProvider.framesFor(" $id ")
            assertThat(originals).isEqualTo(motionProvider.framesFor(id, IllustrationVariant.MALE))
            for (variant in IllustrationVariant.entries) {
                val frames = motionProvider.framesFor(id, variant)
                assertThat(frames.size).isGreaterThan(3)
                assertThat(frames.first().motion?.poses).isEqualTo(frames.size)
                assertThat(frames.map { it.assetPath }).containsExactlyElementsIn(
                    (1..frames.size).map { "exercise-motion/${variant.assetDirectory}/$id/frame-$it.svg" }
                ).inOrder()
            }
        }
    }

    @Test fun motionReturnsSmoothlyOrAlternatesLegsThroughTheSeam() {
        val outAndBack = ExerciseMotion(5, 3000)
        assertThat(outAndBack.position(1500)).isEqualTo(4f)
        assertThat(outAndBack.position(750)).isEqualTo(outAndBack.position(2250))
        assertThat(outAndBack.position(2999)).isWithin(0.001f).of(0f)
        val walk = ExerciseMotion(16, 4400, continuous = true)
        assertThat(walk.position(2200)).isEqualTo(8f)
        assertThat(walk.position(4263)).isWithin(0.01f).of(15.5f)
        assertThat(walk.position(4400)).isEqualTo(0f)
    }

    private class FixedSource(
        private val snapshot: WorkoutGuideCatalogSnapshot
    ) : WorkoutGuideCatalogSource {
        override suspend fun snapshot(): WorkoutGuideCatalogSnapshot = snapshot
        override fun currentSnapshot(): WorkoutGuideCatalogSnapshot = snapshot
    }
}
