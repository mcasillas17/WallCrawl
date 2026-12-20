package wallcrawl.elopenmike.com.core.reminders

import java.time.DayOfWeek

/**
 * Local-only schedule for optional workout habit nudges.
 *
 * Disabled by default; never requires network access, an account, or exact alarms.
 */
data class WorkoutReminderSchedule(
    val enabled: Boolean = false,
    val daysOfWeek: Set<DayOfWeek> = DEFAULT_DAYS,
    val hour: Int = DEFAULT_HOUR,
    val minute: Int = DEFAULT_MINUTE
) {
    init {
        require(hour in 0..23) { "hour must be in 0..23, was $hour." }
        require(minute in 0..59) { "minute must be in 0..59, was $minute." }
    }

    val isEffectivelyActive: Boolean get() = enabled && daysOfWeek.isNotEmpty()

    companion object {
        val DEFAULT_DAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.FRIDAY
        )
        const val DEFAULT_HOUR: Int = 18
        const val DEFAULT_MINUTE: Int = 0
    }
}
