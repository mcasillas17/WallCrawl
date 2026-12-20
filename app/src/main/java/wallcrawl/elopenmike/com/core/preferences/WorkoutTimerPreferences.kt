package wallcrawl.elopenmike.com.core.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Device-local gym-floor timer preferences.
 *
 * Every alert, notification, and screen-awake behaviour is strictly opt-in so workouts,
 * set logging, and visual timers behave conservatively until the user chooses otherwise.
 * Like app language, these settings belong to this device rather than the exported training
 * archive, and Android backup rules already exclude SharedPreferences.
 */
data class WorkoutTimerPreferences(
    val keepScreenAwake: Boolean = false,
    val hapticAlerts: Boolean = false,
    val audioAlerts: Boolean = false,
    val restNotificationEnabled: Boolean = false
)

interface WorkoutTimerPreferencesRepository {
    val preferences: StateFlow<WorkoutTimerPreferences>
    fun setKeepScreenAwake(enabled: Boolean)
    fun setHapticAlerts(enabled: Boolean)
    fun setAudioAlerts(enabled: Boolean)
    fun setRestNotificationEnabled(enabled: Boolean)
}

/** Deterministic in-memory implementation used by tests and previews. */
class InMemoryWorkoutTimerPreferencesRepository(
    initial: WorkoutTimerPreferences = WorkoutTimerPreferences()
) : WorkoutTimerPreferencesRepository {
    private val _preferences = MutableStateFlow(initial)
    override val preferences: StateFlow<WorkoutTimerPreferences> = _preferences.asStateFlow()

    override fun setKeepScreenAwake(enabled: Boolean) {
        _preferences.update { it.copy(keepScreenAwake = enabled) }
    }

    override fun setHapticAlerts(enabled: Boolean) {
        _preferences.update { it.copy(hapticAlerts = enabled) }
    }

    override fun setAudioAlerts(enabled: Boolean) {
        _preferences.update { it.copy(audioAlerts = enabled) }
    }

    override fun setRestNotificationEnabled(enabled: Boolean) {
        _preferences.update { it.copy(restNotificationEnabled = enabled) }
    }
}

/** Device-local SharedPreferences store excluded from Android cloud backup and D2D transfer. */
class SharedPreferencesWorkoutTimerPreferencesRepository(
    private val prefs: SharedPreferences
) : WorkoutTimerPreferencesRepository {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _preferences = MutableStateFlow(read())
    override val preferences: StateFlow<WorkoutTimerPreferences> = _preferences.asStateFlow()

    override fun setKeepScreenAwake(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled) }
        _preferences.update { it.copy(keepScreenAwake = enabled) }
    }

    override fun setHapticAlerts(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HAPTIC_ALERTS, enabled) }
        _preferences.update { it.copy(hapticAlerts = enabled) }
    }

    override fun setAudioAlerts(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUDIO_ALERTS, enabled) }
        _preferences.update { it.copy(audioAlerts = enabled) }
    }

    override fun setRestNotificationEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_REST_NOTIFICATION_ENABLED, enabled) }
        _preferences.update { it.copy(restNotificationEnabled = enabled) }
    }

    private fun read(): WorkoutTimerPreferences = WorkoutTimerPreferences(
        keepScreenAwake = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false),
        hapticAlerts = prefs.getBoolean(KEY_HAPTIC_ALERTS, false),
        audioAlerts = prefs.getBoolean(KEY_AUDIO_ALERTS, false),
        restNotificationEnabled = prefs.getBoolean(KEY_REST_NOTIFICATION_ENABLED, false)
    )

    companion object {
        const val PREFS_NAME = "workout_timer_preferences"
        private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake"
        private const val KEY_HAPTIC_ALERTS = "haptic_alerts"
        private const val KEY_AUDIO_ALERTS = "audio_alerts"
        private const val KEY_REST_NOTIFICATION_ENABLED = "rest_notification_enabled"
    }
}
