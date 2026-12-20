package wallcrawl.elopenmike.com.core.ui.components

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.Xml
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.PathParser
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseMotion
import wallcrawl.elopenmike.com.core.exercise.visual.PlaybackFrame

@Composable
internal fun MotionIllustration(
    frames: List<PlaybackFrame>,
    motion: ExerciseMotion,
    exerciseName: String?,
    modifier: Modifier,
    onFrame: (Int) -> Unit,
    onError: () -> Unit
) {
    val assets = LocalContext.current.assets
    val drawing by produceState<MotionDrawing?>(null, frames, assets) {
        try {
            value = withContext(Dispatchers.IO) { MotionDrawing(assets, frames) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onError()
        }
    }
    val ready = drawing ?: return
    var position by remember(ready) { mutableFloatStateOf(0f) }
    LaunchedEffect(ready) {
        val scale = currentCoroutineContext()[MotionDurationScale]
        snapshotFlow { scale?.scaleFactor ?: 1f }.collectLatest { factor ->
            position = 0f
            onFrame(0)
            if (factor <= 0f) return@collectLatest
            val start = withInfiniteAnimationFrameNanos { it }
            var previous = 0
            while (currentCoroutineContext().isActive) {
                val elapsed = withInfiniteAnimationFrameNanos { it - start }
                position = motion.position((elapsed / (1_000_000.0 * factor)).toLong())
                val nearest = position.roundToInt() % frames.size
                if (nearest != previous) {
                    previous = nearest
                    onFrame(nearest)
                }
            }
        }
    }
    val description = exerciseName?.let { stringResource(R.string.illustration_content_description, it) }
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        drawIntoCanvas { ready.draw(it.nativeCanvas, position, size.width, size.height) }
    }
}

/** Only the path subset emitted by tools/workout-guide/motion. Never read arbitrary SVGs here. */
private data class Outline(
    val nodes: Array<PathParser.PathDataNode>,
    val fill: Int?,
    val stroke: Int,
    val width: Float
)

private fun readPose(assets: AssetManager, path: String): List<Outline> = assets.open(path).use { stream ->
    val xml = Xml.newPullParser()
    xml.setInput(stream, "UTF-8")
    fun attribute(name: String) = requireNotNull(xml.getAttributeValue(null, name))
    buildList {
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG || xml.name != "path") continue
            add(Outline(
                PathParser.createNodesFromPathData(attribute("d")),
                attribute("fill").takeUnless { it == "none" }?.let(Color::parseColor),
                Color.parseColor(attribute("stroke")),
                attribute("stroke-width").toFloat()
            ))
        }
        require(isNotEmpty())
    }
}

/** One reusable set of drawing buffers per player, regardless of pose count. */
internal class MotionDrawing(assets: AssetManager, frames: List<PlaybackFrame>) {
    private val poses = frames.map { readPose(assets, it.visual.assetPath) }
    private val layers = poses.first().map { PathParser.deepCopyNodes(it.nodes) }
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        for (pose in poses) {
            require(pose.size == layers.size)
            pose.forEachIndexed { index, outline ->
                require(PathParser.canMorph(layers[index], outline.nodes))
            }
        }
    }

    fun draw(canvas: Canvas, position: Float, width: Float, height: Float) {
        val index = position.toInt()
        val from = poses[index]
        val to = poses[(index + 1) % poses.size]
        val side = minOf(width, height)
        val save = canvas.save()
        canvas.translate((width - side) / 2, (height - side) / 2)
        canvas.scale(side / 512f, side / 512f)
        for (i in layers.indices) {
            val outline = from[i]
            PathParser.interpolatePathDataNodes(layers[i], position - index, outline.nodes, to[i].nodes)
            path.rewind()
            PathParser.nodesToPath(layers[i], path)
            if (outline.fill != null) {
                fill.color = outline.fill
                canvas.drawPath(path, fill)
            }
            stroke.color = outline.stroke
            stroke.strokeWidth = outline.width
            canvas.drawPath(path, stroke)
        }
        canvas.restoreToCount(save)
    }
}
