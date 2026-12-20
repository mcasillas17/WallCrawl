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
    val motion = when (id) {
        "ab-wheel" -> ExerciseMotion(7, 3600)
        "hack-squat" -> ExerciseMotion(5, 3200)
        "seal-jack" -> ExerciseMotion(9, 1500)
        "walking-lunge" -> ExerciseMotion(16, 4400, continuous = true)
        "glute-bridge" -> ExerciseMotion(5, 3000)
        "seated-anchored-band-ankle-dorsiflexion",
        "seated-anchored-band-ankle-inversion",
        "seated-anchored-band-ankle-eversion",
        "standing-band-external-rotation-at-side-zero-to-forty-five" -> ExerciseMotion(5, 3200)
        else -> return null
    }
    return (1..motion.poses).map { index ->
        source.copy(assetPath = "exercise-motion/${variant.assetDirectory}/$id/frame-$index.svg", motion = motion)
    }
}
