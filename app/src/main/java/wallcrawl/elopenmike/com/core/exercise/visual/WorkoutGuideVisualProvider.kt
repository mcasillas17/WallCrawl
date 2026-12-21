package wallcrawl.elopenmike.com.core.exercise.visual

import java.util.Locale
import wallcrawl.elopenmike.com.core.model.WallStretchIdentity
import wallcrawl.elopenmike.com.core.exercise.workoutguide.WorkoutGuideCatalogSource
import wallcrawl.elopenmike.com.core.model.IllustrationVariant

/**
 * Resolves WallCrawl exercise IDs to the pinned Workout Guide catalog bundled in assets.
 * Raw upstream paths remain confined to this integration boundary.
 */
class WorkoutGuideVisualProvider(
    private val source: WorkoutGuideCatalogSource,
    private val illustrations: IllustrationCatalog? = null,
    private val playback: ExercisePlayback? = null
) : ExerciseVisualProvider {

    override suspend fun playbackFor(frames: List<ExerciseVisual>): List<PlaybackFrame> =
        playback?.prepare(frames) ?: super.playbackFor(frames)

    private fun catalogFrames(id: String): List<ExerciseVisual> =
        source.currentSnapshot()
            ?.framesByExerciseId
            ?.get(id)
            .orEmpty()

    // The first two Bear Plank poses show steps in a crawl. The third is the hold.
    private fun heldPose(id: String, frames: List<ExerciseVisual>): List<ExerciseVisual> =
        if (id == "bear-plank" && frames.size == 3) listOf(frames[2]) else frames.take(1)

    override fun framesFor(exerciseId: String): List<ExerciseVisual> {
        val id = WallStretchIdentity.forLookup(exerciseId.trim().lowercase(Locale.ROOT))
        val originals = catalogFrames(id)
        if (originals.isEmpty()) return originals
        if (isHeldIllustration(id)) return heldPose(id, originals)
        return motionFrames(id, IllustrationVariant.MALE, originals.first()) ?: originals
    }

    override suspend fun framesFor(exerciseId: String, variant: IllustrationVariant): List<ExerciseVisual> {
        val id = WallStretchIdentity.forLookup(exerciseId.trim().lowercase(Locale.ROOT))
        val originals = catalogFrames(id)
        if (originals.isEmpty()) return emptyList()
        motionFrames(id, variant, originals.first())?.let { return it }
        val paths = illustrations?.framesFor(id, variant).orEmpty()
        // A whole sequence falls back together, so an incomplete variant never alternates people.
        val resolved = if (paths.size == 3) paths.mapIndexed { index, path ->
            originals.getOrElse(index) { originals.first() }.copy(assetPath = path)
        } else originals
        return if (isHeldIllustration(id)) heldPose(id, resolved) else resolved
    }
}
