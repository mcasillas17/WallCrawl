package wallcrawl.elopenmike.com.core.exercise.visual

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Offsets are fractions of the fitted artwork's side, relative to its center. */
data class PlaybackFrame(
    val visual: ExerciseVisual,
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val opacity: Float = 1f
)

/** Only selects from the already resolved sequence. The index cannot introduce new asset paths. */
class ExercisePlayback(private val readManifest: () -> String) {
    private val mutex = Mutex()
    private var index: JSONObject? = null

    private suspend fun placements(): JSONObject = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            try {
                JSONObject(readManifest())
            } catch (_: IOException) {
                JSONObject()
            } catch (_: JSONException) {
                JSONObject()
            }
        }.also { index = it }
    }

    suspend fun prepare(frames: List<ExerciseVisual>): List<PlaybackFrame> {
        val unmodified = frames.map(::PlaybackFrame)
        if (frames.size != 3) return unmodified
        val directory = frames.first().assetPath.substringBeforeLast('/')
        if (frames.indices.any { frames[it].assetPath != "$directory/frame-${it + 1}.svg" }) return unmodified
        val entries = placements().optJSONArray(directory) ?: return unmodified
        if (entries.length() !in 1..frames.size) return unmodified

        return (0 until entries.length()).map { i ->
            val entry = entries.optJSONObject(i) ?: return unmodified
            val visual = frames.getOrNull(entry.optInt("frame", 0) - 1) ?: return unmodified
            val scale = entry.optDouble("scale", 1.0).toFloat()
            val x = entry.optDouble("x", 0.0).toFloat()
            val y = entry.optDouble("y", 0.0).toFloat()
            val opacity = entry.optDouble("opacity", 1.0).toFloat()
            if (scale !in 0.5f..1.5f || x !in -0.4f..0.4f || y !in -0.4f..0.4f ||
                opacity !in 0.25f..1f
            ) return unmodified
            PlaybackFrame(visual, scale, x, y, opacity)
        }.takeIf { poses -> poses.distinctBy { it.visual.assetPath }.size == poses.size } ?: unmodified
    }
}
