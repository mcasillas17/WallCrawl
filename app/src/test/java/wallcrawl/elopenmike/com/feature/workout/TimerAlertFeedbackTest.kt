package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import org.junit.Test

class TimerAlertFeedbackTest {

    @Test
    fun synthesizeChimePcm_producesSmoothBoundedAudioWithSilentEdges() {
        val pcm = synthesizeChimePcm(
            listOf(
                ChimeNote(frequencyHz = 523.25, durationMillis = 80, silenceAfterMillis = 20, gain = 0.35),
                ChimeNote(frequencyHz = 1046.50, durationMillis = 120, gain = 0.4)
            ),
            sampleRate = 16_000
        )

        // (80 + 20 + 120) ms at 16 kHz = 3520 samples.
        assertThat(pcm.size).isEqualTo(3_520)
        // Fade-in starts at 0 and fade-out ends at 0 to prevent clicks/pops.
        assertThat(pcm.first().toInt()).isEqualTo(0)
        assertThat(pcm.last().toInt()).isEqualTo(0)
        // Gap between notes stays silent.
        val gapStart = (80 * 16_000) / 1_000
        val gapEnd = (100 * 16_000) / 1_000
        for (i in gapStart until gapEnd) {
            assertThat(pcm[i].toInt()).isEqualTo(0)
        }
        // Tone carries real non-zero amplitude without clipping.
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertThat(peak).isGreaterThan(5_000)
        assertThat(peak).isLessThan(Short.MAX_VALUE.toInt())
    }

    @Test
    fun synthesizeChimePcm_returnsEmptyForNoNotesOrInvalidSampleRate() {
        assertThat(synthesizeChimePcm(emptyList())).isEmpty()
        assertThat(synthesizeChimePcm(listOf(ChimeNote(440.0, 50)), sampleRate = 0)).isEmpty()
    }
}
