package wallcrawl.elopenmike.com.core.exercise.visual

import wallcrawl.elopenmike.com.core.model.IllustrationVariant

/** A full cycle includes the return. Walking loops through alternating legs instead of reversing. */
data class ExerciseMotion(val poses: Int, val cycleMillis: Int, val continuous: Boolean = false) {
    fun position(elapsedMillis: Long): Float {
        val phase = (elapsedMillis % cycleMillis).toFloat() / cycleMillis
        if (continuous) return poses * phase
        val t = if (phase < 0.5f) phase * 2 else (1 - phase) * 2
        return (poses - 1) * t * t * (3 - 2 * t)
    }
}

internal fun motionFrames(
    id: String,
    variant: IllustrationVariant,
    source: ExerciseVisual
): List<ExerciseVisual>? {
    val motion = catalogMotion(id) ?: return null
    return listOf(source.copy(assetPath = "exercise-motion/${variant.assetDirectory}/$id.svg", motion = motion))
}
