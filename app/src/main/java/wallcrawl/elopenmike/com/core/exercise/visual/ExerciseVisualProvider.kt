package wallcrawl.elopenmike.com.core.exercise.visual

import wallcrawl.elopenmike.com.core.model.ExerciseAttribution
import wallcrawl.elopenmike.com.core.model.IllustrationVariant

data class ExerciseVisual(
    val assetPath: String,
    val widthPx: Int = 512,
    val heightPx: Int = 512,
    val attribution: ExerciseAttribution? = null,
    val motion: ExerciseMotion? = null
)

interface ExerciseVisualProvider {
    fun framesFor(exerciseId: String): List<ExerciseVisual>

    suspend fun framesFor(exerciseId: String, variant: IllustrationVariant): List<ExerciseVisual> =
        framesFor(exerciseId)

    suspend fun playbackFor(frames: List<ExerciseVisual>): List<PlaybackFrame> =
        frames.map(::PlaybackFrame)
}
