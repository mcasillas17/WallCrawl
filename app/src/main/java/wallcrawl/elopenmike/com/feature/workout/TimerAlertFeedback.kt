package wallcrawl.elopenmike.com.feature.workout

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences

/**
 * Tactile (haptic) and audio cue dispatcher for gym-floor hold and rest timers.
 *
 * Every cue checks [WorkoutTimerPreferences] before producing output so alerts remain
 * strictly opt-in.
 */
interface TimerAlertFeedback {
    fun onPrepTick(preferences: WorkoutTimerPreferences)
    fun onHoldStarted(preferences: WorkoutTimerPreferences)
    fun onSideSwitch(preferences: WorkoutTimerPreferences)
    fun onHoldCompleted(preferences: WorkoutTimerPreferences)
    fun onRestCompleted(preferences: WorkoutTimerPreferences)
}

object NoOpTimerAlertFeedback : TimerAlertFeedback {
    override fun onPrepTick(preferences: WorkoutTimerPreferences) = Unit
    override fun onHoldStarted(preferences: WorkoutTimerPreferences) = Unit
    override fun onSideSwitch(preferences: WorkoutTimerPreferences) = Unit
    override fun onHoldCompleted(preferences: WorkoutTimerPreferences) = Unit
    override fun onRestCompleted(preferences: WorkoutTimerPreferences) = Unit
}

internal data class ChimeNote(
    val frequencyHz: Double,
    val durationMillis: Int,
    val silenceAfterMillis: Int = 0,
    val gain: Double = 0.35
)

/**
 * Synthesizes a smooth, click-free 16-bit PCM sine chime with a short raised-cosine
 * fade-in and fade-out. Pure Kotlin so it needs no bundled audio files or dependencies.
 */
internal fun synthesizeChimePcm(
    notes: List<ChimeNote>,
    sampleRate: Int = DEFAULT_SAMPLE_RATE
): ShortArray {
    if (notes.isEmpty() || sampleRate <= 0) return ShortArray(0)
    val totalSamples = notes.sumOf { note ->
        ((note.durationMillis.coerceAtLeast(0) + note.silenceAfterMillis.coerceAtLeast(0)) * sampleRate) / 1_000
    }
    if (totalSamples <= 0) return ShortArray(0)

    val pcm = ShortArray(totalSamples)
    var offset = 0
    val fadeSamplesMax = (sampleRate * 10) / 1_000 // 10 ms raised-cosine envelope

    for (note in notes) {
        val toneSamples = (note.durationMillis.coerceAtLeast(0) * sampleRate) / 1_000
        val silenceSamples = (note.silenceAfterMillis.coerceAtLeast(0) * sampleRate) / 1_000
        val fadeSamples = minOf(fadeSamplesMax, toneSamples / 2)
        val clampedGain = note.gain.coerceIn(0.0, 0.9)

        for (i in 0 until toneSamples) {
            val envelope = when {
                fadeSamples > 0 && i < fadeSamples ->
                    0.5 * (1.0 - cos(PI * i / fadeSamples))
                fadeSamples > 0 && i >= toneSamples - fadeSamples ->
                    0.5 * (1.0 - cos(PI * (toneSamples - 1 - i) / fadeSamples))
                else -> 1.0
            }
            val sample = sin(2.0 * PI * note.frequencyHz * i / sampleRate) * clampedGain * envelope
            val scaled = (sample * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            if (offset + i < pcm.size) {
                pcm[offset + i] = scaled.toShort()
            }
        }
        offset += toneSamples + silenceSamples
    }
    return pcm
}

private const val DEFAULT_SAMPLE_RATE = 16_000

/**
 * Offline Android implementation using [VibrationEffect] (API 26+) and lightweight
 * synthesized [AudioTrack] chimes. Every platform call is guarded so hardware limits,
 * silent mode, or Android 17 audio restrictions never crash or interrupt a workout.
 */
class AndroidTimerAlertFeedback(context: Context) : TimerAlertFeedback {
    private val appContext = context.applicationContext
    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wallcrawl-timer-audio").apply { isDaemon = true }
    }

    override fun onPrepTick(preferences: WorkoutTimerPreferences) {
        if (preferences.hapticAlerts) {
            vibrateOneShot(durationMillis = 35L, amplitude = 90)
        }
        if (preferences.audioAlerts) {
            playChime(PREP_TICK_NOTES)
        }
    }

    override fun onHoldStarted(preferences: WorkoutTimerPreferences) {
        if (preferences.hapticAlerts) {
            vibrateOneShot(durationMillis = 90L, amplitude = 180)
        }
        if (preferences.audioAlerts) {
            playChime(HOLD_START_NOTES)
        }
    }

    override fun onSideSwitch(preferences: WorkoutTimerPreferences) {
        if (preferences.hapticAlerts) {
            vibrateWaveform(
                timings = longArrayOf(0L, 80L, 90L, 80L),
                amplitudes = intArrayOf(0, 210, 0, 210)
            )
        }
        if (preferences.audioAlerts) {
            playChime(SIDE_SWITCH_NOTES)
        }
    }

    override fun onHoldCompleted(preferences: WorkoutTimerPreferences) {
        if (preferences.hapticAlerts) {
            vibrateWaveform(
                timings = longArrayOf(0L, 120L, 90L, 180L),
                amplitudes = intArrayOf(0, 220, 0, 255)
            )
        }
        if (preferences.audioAlerts) {
            playChime(COMPLETION_NOTES)
        }
    }

    override fun onRestCompleted(preferences: WorkoutTimerPreferences) {
        if (preferences.hapticAlerts) {
            vibrateWaveform(
                timings = longArrayOf(0L, 120L, 90L, 180L),
                amplitudes = intArrayOf(0, 220, 0, 255)
            )
        }
        if (preferences.audioAlerts) {
            playChime(COMPLETION_NOTES)
        }
    }

    private fun vibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        }
    }.getOrNull()

    private fun vibrateOneShot(durationMillis: Long, amplitude: Int) {
        runCatching {
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val resolvedAmplitude = if (vibrator.hasAmplitudeControl()) {
                amplitude.coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            dispatchVibration(vibrator, VibrationEffect.createOneShot(durationMillis, resolvedAmplitude))
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray) {
        runCatching {
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            dispatchVibration(vibrator, effect)
        }
    }

    private fun dispatchVibration(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_NOTIFICATION)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            vibrator.vibrate(effect)
        }
    }

    private fun playChime(notes: List<ChimeNote>) {
        audioExecutor.execute {
            runCatching {
                val audioManager = appContext.getSystemService(AudioManager::class.java)
                if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) return@runCatching

                val pcm = synthesizeChimePcm(notes, DEFAULT_SAMPLE_RATE)
                if (pcm.isEmpty()) return@runCatching
                val bufferBytes = pcm.size * Short.SIZE_BYTES
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(DEFAULT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                try {
                    if (track.state != AudioTrack.STATE_INITIALIZED) return@runCatching
                    val written = track.write(pcm, 0, pcm.size)
                    if (written <= 0) return@runCatching
                    track.play()
                    val durationMillis = (pcm.size * 1_000L) / DEFAULT_SAMPLE_RATE
                    Thread.sleep(durationMillis + 40L)
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    private companion object {
        val PREP_TICK_NOTES = listOf(ChimeNote(frequencyHz = 523.25, durationMillis = 55, gain = 0.25))
        val HOLD_START_NOTES = listOf(ChimeNote(frequencyHz = 659.25, durationMillis = 110, gain = 0.35))
        val SIDE_SWITCH_NOTES = listOf(
            ChimeNote(frequencyHz = 587.33, durationMillis = 80, silenceAfterMillis = 35, gain = 0.35),
            ChimeNote(frequencyHz = 783.99, durationMillis = 110, gain = 0.38)
        )
        val COMPLETION_NOTES = listOf(
            ChimeNote(frequencyHz = 523.25, durationMillis = 90, silenceAfterMillis = 40, gain = 0.35),
            ChimeNote(frequencyHz = 1046.50, durationMillis = 160, gain = 0.42)
        )
    }
}
