package wallcrawl.elopenmike.com.core.reminders

import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WorkoutReminderCoordinator(
    private val preferencesStore: WorkoutReminderPreferencesStore,
    private val scheduler: WorkoutReminderScheduler,
    private val notifier: WorkoutReminderNotifier,
    private val nowProvider: () -> ZonedDateTime = ZonedDateTime::now
) {
    private val gate = Mutex()

    val schedule: Flow<WorkoutReminderSchedule> get() = preferencesStore.schedule

    fun areNotificationsAllowed(): Boolean = notifier.areNotificationsAllowed()

    suspend fun setEnabled(enabled: Boolean) {
        gate.withLock {
            val current = preferencesStore.getSchedule()
            val updatedDays = if (enabled && current.daysOfWeek.isEmpty()) {
                WorkoutReminderSchedule.DEFAULT_DAYS
            } else {
                current.daysOfWeek
            }
            val updated = current.copy(enabled = enabled, daysOfWeek = updatedDays)
            preferencesStore.saveSchedule(updated)
            applySchedule(updated, nowProvider())
        }
    }

    suspend fun toggleDay(day: DayOfWeek) {
        gate.withLock {
            val current = preferencesStore.getSchedule()
            val updatedDays = if (day in current.daysOfWeek) {
                current.daysOfWeek - day
            } else {
                current.daysOfWeek + day
            }
            val updated = current.copy(
                enabled = if (updatedDays.isEmpty()) false else current.enabled,
                daysOfWeek = updatedDays
            )
            preferencesStore.saveSchedule(updated)
            applySchedule(updated, nowProvider())
        }
    }

    suspend fun setTime(hour: Int, minute: Int) {
        require(hour in 0..23) { "hour must be in 0..23, was $hour." }
        require(minute in 0..59) { "minute must be in 0..59, was $minute." }
        gate.withLock {
            val current = preferencesStore.getSchedule()
            val updated = current.copy(hour = hour, minute = minute)
            preferencesStore.saveSchedule(updated)
            applySchedule(updated, nowProvider())
        }
    }

    suspend fun rescheduleFrom(now: ZonedDateTime = nowProvider()) {
        gate.withLock {
            val current = preferencesStore.getSchedule()
            applySchedule(current, now)
        }
    }

    fun cancelActiveReminderNotification() {
        notifier.cancelActiveReminder()
    }

    suspend fun clearAll() {
        gate.withLock {
            preferencesStore.clear()
            scheduler.cancel()
            notifier.cancelActiveReminder()
        }
    }

    private fun applySchedule(schedule: WorkoutReminderSchedule, now: ZonedDateTime) {
        if (schedule.isEffectivelyActive) {
            scheduler.scheduleNext(schedule, now)
        } else {
            scheduler.cancel()
            notifier.cancelActiveReminder()
        }
    }
}
