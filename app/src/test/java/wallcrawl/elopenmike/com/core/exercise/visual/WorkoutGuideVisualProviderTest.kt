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
        ExerciseVisual("workout-guide/assets/fixture-press/frame-$frame.svg")
    }
    private val pullUpFrames = (1..3).map { frame ->
        ExerciseVisual("workout-guide/assets/pull-up/frame-$frame.svg")
    }
    private val snapshot = WorkoutGuideCatalogSnapshot(
        exercises = emptyList(),
        framesByExerciseId = mapOf(
            "fixture-press" to inclineFrames,
            "fixture-pulls" to pullUpFrames
        ),
        catalogAttribution = testCatalogAttribution(frameCount = 6)
    )
    private val provider = WorkoutGuideVisualProvider(FixedSource(snapshot))

    @Test
    fun chosenVariantReturnsItsCompleteSequenceAndMissingVariantFallsBackAsAWhole() = runTest {
        val paths = (1..3).map { "exercise-illustrations/female/fixture-pulls/frame-$it.svg" }
        val index = """{"schemaVersion":1,"exercises":{"fixture-pulls":{"female":${org.json.JSONArray(paths)}}}}"""
        val variants = WorkoutGuideVisualProvider(FixedSource(snapshot), IllustrationCatalog { index })
        assertThat(variants.framesFor(" FIXTURE-PULLS ", IllustrationVariant.FEMALE).map { it.assetPath })
            .containsExactlyElementsIn(paths).inOrder()
        assertThat(variants.framesFor("fixture-pulls", IllustrationVariant.MALE)).isEqualTo(pullUpFrames)
        assertThat(variants.framesFor("unknown", IllustrationVariant.FEMALE)).isEmpty()
    }

    @Test
    fun framesFor_directCatalogId_returnsOrderedBundledFrames() {
        assertThat(provider.framesFor("fixture-press").map { it.assetPath })
            .containsExactly(
                "workout-guide/assets/fixture-press/frame-1.svg",
                "workout-guide/assets/fixture-press/frame-2.svg",
                "workout-guide/assets/fixture-press/frame-3.svg"
            )
            .inOrder()
    }

    @Test
    fun framesFor_differentCatalogSlug_mapsToPinnedUpstreamAssetId() {
        assertThat(provider.framesFor("fixture-pulls").map { it.assetPath })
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
                val file = frames.single()
                assertThat(file.motion!!.poses).isGreaterThan(3)
                assertThat(file.assetPath).isEqualTo("exercise-motion/${variant.assetDirectory}/$id.svg")
            }
        }
    }

    @Test fun bearPlankUsesTheStationaryPoseForBothVariantsAndFallback() = runTest {
        val id = "bear-plank"
        val originals = (1..3).map { ExerciseVisual("workout-guide/assets/$id/frame-$it.svg") }
        val source = FixedSource(snapshot.copy(framesByExerciseId = mapOf(id to originals)))
        val fallback = WorkoutGuideVisualProvider(source)
        assertThat(fallback.framesFor(id).single()).isEqualTo(originals.last())
        for (variant in listOf(IllustrationVariant.MALE, IllustrationVariant.FEMALE)) {
            val key = variant.name.lowercase()
            val paths = (1..3).map { "exercise-illustrations/$key/$id/frame-$it.svg" }
            val index = """{"schemaVersion":1,"exercises":{"$id":{"$key":${org.json.JSONArray(paths)}}}}"""
            val holds = WorkoutGuideVisualProvider(source, IllustrationCatalog { index })
            assertThat(holds.framesFor(id, variant).single().assetPath).isEqualTo(paths.last())
            assertThat(fallback.framesFor(id, variant).single()).isEqualTo(originals.last())
        }
    }

    @Test fun holdsKeepOneVariantPoseWithoutAMotionClock() = runTest {
        val paths = (1..3).map { "exercise-illustrations/female/plank/frame-$it.svg" }
        val index = """{"schemaVersion":1,"exercises":{"plank":{"female":${org.json.JSONArray(paths)}}}}"""
        val holds = WorkoutGuideVisualProvider(
            FixedSource(snapshot.copy(framesByExerciseId = mapOf("plank" to inclineFrames))),
            IllustrationCatalog { index }
        )
        val pose = holds.framesFor("plank", IllustrationVariant.FEMALE).single()
        assertThat(pose.assetPath).isEqualTo(paths.first())
        assertThat(pose.motion).isNull()
        assertThat(holds.framesFor("plank").single()).isEqualTo(inclineFrames.first())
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
