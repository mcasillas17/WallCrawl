package wallcrawl.elopenmike.com.core.reminders

import android.content.Context
import androidx.core.content.edit
import java.time.DayOfWeek
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Device-local persistence for workout reminder settings.
 *
 * Stored in SharedPreferences (excluded from Android backups and device transfer) and never
 * written to portable JSON archives, because notification permissions are device-local.
 */
interface WorkoutReminderPreferencesStore {
    val schedule: Flow<WorkoutReminderSchedule>
    suspend fun getSchedule(): WorkoutReminderSchedule
    suspend fun saveSchedule(schedule: WorkoutReminderSchedule)
    suspend fun clear()
}

class SharedPrefsWorkoutReminderPreferencesStore(
    context: Context
) : WorkoutReminderPreferencesStore {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scheduleState = MutableStateFlow(readFromPrefs())

    override val schedule: Flow<WorkoutReminderSchedule> = scheduleState.asStateFlow()

    override suspend fun getSchedule(): WorkoutReminderSchedule = scheduleState.value

    override suspend fun saveSchedule(schedule: WorkoutReminderSchedule) {
        prefs.edit {
            putBoolean(KEY_ENABLED, schedule.enabled)
            putStringSet(KEY_DAYS, schedule.daysOfWeek.mapTo(mutableSetOf()) { it.name })
            putInt(KEY_HOUR, schedule.hour)
            putInt(KEY_MINUTE, schedule.minute)
        }
        scheduleState.value = schedule
    }

    override suspend fun clear() {
        prefs.edit { clear() }
        scheduleState.value = WorkoutReminderSchedule()
    }

    private fun readFromPrefs(): WorkoutReminderSchedule {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val savedDays = prefs.getStringSet(KEY_DAYS, null)
        val days = if (savedDays == null) {
            WorkoutReminderSchedule.DEFAULT_DAYS
        } else {
            savedDays.mapNotNullTo(mutableSetOf()) { name ->
                DayOfWeek.entries.firstOrNull { it.name == name }
            }
        }
        val hour = prefs.getInt(KEY_HOUR, WorkoutReminderSchedule.DEFAULT_HOUR).coerceIn(0, 23)
        val minute = prefs.getInt(KEY_MINUTE, WorkoutReminderSchedule.DEFAULT_MINUTE).coerceIn(0, 59)
        return WorkoutReminderSchedule(
            enabled = enabled,
            daysOfWeek = days,
            hour = hour,
            minute = minute
        )
    }

    companion object {
        const val PREFS_NAME = "workout_reminders_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_DAYS = "days_of_week"
        private const val KEY_HOUR = "hour"
        private const val KEY_MINUTE = "minute"
    }
}
