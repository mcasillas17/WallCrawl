package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisual
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.exercise.visual.PlaybackFrame
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.IllustrationVariant
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.theme.CrimsonRedPrimary
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteBorder
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteSurface
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteSurfaceElevated
import wallcrawl.elopenmike.com.core.ui.theme.TextMuted
import wallcrawl.elopenmike.com.core.ui.theme.TextSecondary

/**
 * Renders provider-owned exercise visuals without exposing upstream asset paths to feature UI.
 * Authored motion interpolates outlines. Other sequences blend between registered poses.
 */
@Composable
fun ExerciseIllustration(
    exercise: Exercise?,
    visualProvider: ExerciseVisualProvider,
    modifier: Modifier = Modifier,
    height: Int = 180,
    thumbnail: Boolean = false,
    showFrameCounter: Boolean = true
) {
    val variant = LocalIllustrationVariant.current
    key(exercise?.id, visualProvider, variant, thumbnail) {
        ExerciseIllustrationContent(exercise, visualProvider, variant, modifier, height, thumbnail, showFrameCounter)
    }
}

@Composable
private fun ExerciseIllustrationContent(
    exercise: Exercise?,
    visualProvider: ExerciseVisualProvider,
    variant: IllustrationVariant,
    modifier: Modifier,
    height: Int,
    thumbnail: Boolean,
    showFrameCounter: Boolean
) {
    var useOriginals by remember { mutableStateOf(false) }
    var imageFailed by remember { mutableStateOf(false) }
    // Discard the previous painters before starting a fallback request, even for identical paths.
    val originals = useOriginals
    val frames by key(originals) {
        produceState<List<PlaybackFrame>>(emptyList()) {
            val id = exercise?.id ?: return@produceState
            val resolved = if (originals) visualProvider.framesFor(id) else visualProvider.framesFor(id, variant)
            value = if (thumbnail) {
                resolved.take(1).map { PlaybackFrame(it.copy(motion = null)) }
            } else {
                visualProvider.playbackFor(resolved)
            }
        }
    }
    var frameIndex by remember(frames) { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(GraphiteSurfaceElevated, GraphiteSurface)
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .border(1.dp, GraphiteBorder, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        val vocabulary = LocalExerciseVocabulary.current
        if (frames.isNotEmpty() && !imageFailed) {
            key(frames, originals) {
                ExerciseSequence(
                    frames = frames,
                    exerciseName = exercise?.let(vocabulary::exerciseName),
                    onFrame = { frameIndex = it },
                    onError = { if (originals) imageFailed = true else useOriginals = true }
                )
            }
        } else if (height <= 100 || thumbnail) {
            Icon(Icons.Default.FitnessCenter, stringResource(R.string.illustration_unavailable), tint = TextSecondary)
        } else {
            IllustrationPlaceholder(exercise = exercise)
        }

        if (!imageFailed && showFrameCounter && frames.isNotEmpty() && height > 100 && !thumbnail) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(GraphiteSurface.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
                    .border(1.dp, GraphiteBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val locale = LocalConfiguration.current.locales[0]
                Text(
                    text = stringResource(
                        R.string.illustration_frame_counter,
                        LocaleFormatting.formatCount(frameIndex + 1, locale),
                        LocaleFormatting.formatCount(frames.first().visual.motion?.poses ?: frames.size, locale)
                    ),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun ExerciseSequence(
    frames: List<PlaybackFrame>,
    exerciseName: String?,
    onFrame: (Int) -> Unit,
    onError: () -> Unit
) {
    val modifier = Modifier.fillMaxSize().padding(8.dp)
    val motion = frames.first().visual.motion
    if (motion != null) {
        MotionIllustration(frames, motion, exerciseName, modifier, onFrame, onError)
        return
    }

    if (frames.size == 1) {
        ExerciseFrame(frames.single().visual, exerciseName, modifier, onError = onError)
        return
    }

    // Keep all painters mounted. Starting the clock before decoding finishes can flash a blank pose.
    var ready by remember { mutableStateOf(emptySet<Int>()) }
    var current by remember { mutableIntStateOf(0) }
    var next by remember { mutableIntStateOf(0) }
    var blend by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ready.size == frames.size) {
        if (ready.size != frames.size) return@LaunchedEffect
        val scale = currentCoroutineContext()[MotionDurationScale]
        snapshotFlow { scale?.scaleFactor ?: 1f }.collectLatest { durationScale ->
            current = 0
            next = 0
            blend = 0f
            onFrame(0)
            if (durationScale == 0f) return@collectLatest
            var direction = 1
            while (currentCoroutineContext().isActive) {
                delay(FRAME_DURATION_MILLIS - BLEND_MILLIS)
                next = current + direction
                animate(0f, 1f, animationSpec = tween(BLEND_MILLIS)) { value, _ -> blend = value }
                current = next
                blend = 0f
                onFrame(current)
                if (current == 0 || current == frames.lastIndex) direction = -direction
            }
        }
    }

    val description = exerciseName?.let { stringResource(R.string.illustration_content_description, it) }
    Box(modifier.semantics { if (description != null) contentDescription = description }) {
        frames.forEachIndexed { index, pose ->
            ExerciseFrame(
                frame = pose.visual,
                exerciseName = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // ContentScale.Fit draws a square even when the card is wide or tall.
                    translationX = pose.x * size.minDimension
                    translationY = pose.y * size.minDimension
                    scaleX = pose.scale
                    scaleY = pose.scale
                    alpha = pose.opacity * when (index) {
                        current -> 1f - blend
                        next -> blend
                        else -> 0f
                    }
                },
                onSuccess = { ready = ready + index },
                onError = onError
            )
        }
    }
}

@Composable
internal fun ExerciseStill(exerciseId: String, visualProvider: ExerciseVisualProvider, modifier: Modifier) {
    val variant = LocalIllustrationVariant.current
    key(exerciseId, visualProvider, variant) {
        var frame by remember { mutableStateOf<ExerciseVisual?>(null) }
        var loading by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            frame = visualProvider.framesFor(exerciseId, variant).firstOrNull()
                ?: visualProvider.framesFor(exerciseId).firstOrNull()
            loading = false
        }
        if (loading) Spacer(modifier)
        frame?.let { current ->
            ExerciseFrame(current, LocalExerciseVocabulary.current.exerciseName(exerciseId), modifier) {
                frame = visualProvider.framesFor(exerciseId).firstOrNull()
                    ?.takeUnless { it.assetPath == current.assetPath }
            }
        }
    }
}

@Composable
private fun ExerciseFrame(
    frame: ExerciseVisual,
    exerciseName: String?,
    modifier: Modifier,
    onSuccess: () -> Unit = {},
    onError: () -> Unit
) {
    AsyncImage(
        model = "$ANDROID_ASSET_URI_PREFIX${frame.assetPath}",
        contentDescription = exerciseName?.let { stringResource(R.string.illustration_content_description, it) },
        modifier = modifier,
        contentScale = ContentScale.Fit,
        onSuccess = { onSuccess() },
        onError = { onError() }
    )
}

@Composable
private fun IllustrationPlaceholder(exercise: Exercise?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(Color(0x22E63946), RoundedCornerShape(28.dp))
                .border(1.dp, CrimsonRedPrimary.copy(alpha = 0.5f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.FitnessCenter,
                contentDescription = null,
                tint = CrimsonRedPrimary,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        val vocabulary = LocalExerciseVocabulary.current
        Text(
            text = exercise?.let(vocabulary::exerciseName)
                ?: stringResource(R.string.illustration_unavailable),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = when {
                exercise?.isCustom == true -> stringResource(R.string.custom_exercise_unreviewed_badge)
                exercise?.programming?.movementPattern != null -> stringResource(exercise.programming.movementPattern.labelRes)
                else -> stringResource(R.string.illustration_motion_preview)
            },
            fontSize = 11.sp,
            color = TextMuted
        )
    }
}

private const val ANDROID_ASSET_URI_PREFIX = "file:///android_asset/"
private const val FRAME_DURATION_MILLIS = 850L
private const val BLEND_MILLIS = 180
