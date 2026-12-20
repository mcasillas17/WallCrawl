package wallcrawl.elopenmike.com.core.preferences

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WorkoutTimerPreferencesTest {

    @Test
    fun defaults_areAllOptInFalse() {
        val repo = InMemoryWorkoutTimerPreferencesRepository()
        val prefs = repo.preferences.value

        assertThat(prefs.keepScreenAwake).isFalse()
        assertThat(prefs.hapticAlerts).isFalse()
        assertThat(prefs.audioAlerts).isFalse()
        assertThat(prefs.restNotificationEnabled).isFalse()
    }

    @Test
    fun eachToggleUpdatesIndependently() {
        val repo = InMemoryWorkoutTimerPreferencesRepository()

        repo.setKeepScreenAwake(true)
        assertThat(repo.preferences.value).isEqualTo(
            WorkoutTimerPreferences(keepScreenAwake = true)
        )

        repo.setHapticAlerts(true)
        repo.setAudioAlerts(true)
        repo.setRestNotificationEnabled(true)
        assertThat(repo.preferences.value).isEqualTo(
            WorkoutTimerPreferences(
                keepScreenAwake = true,
                hapticAlerts = true,
                audioAlerts = true,
                restNotificationEnabled = true
            )
        )

        repo.setAudioAlerts(false)
        assertThat(repo.preferences.value.audioAlerts).isFalse()
        assertThat(repo.preferences.value.hapticAlerts).isTrue()
    }
}
