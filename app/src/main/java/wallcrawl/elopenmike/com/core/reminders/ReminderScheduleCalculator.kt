package wallcrawl.elopenmike.com.core.reminders

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Pure schedule calculator for local workout habit nudges.
 *
 * Handles week rollovers, DST transitions (via [ZonedDateTime.of]), and smart same-day
 * suppression when the user has already trained today or has an active workout in progress.
 */
object ReminderScheduleCalculator {

    private const val MIN_DELAY_MILLIS = 1_000L

    fun nextTriggerTime(
        schedule: WorkoutReminderSchedule,
        now: ZonedDateTime
    ): ZonedDateTime? {
        if (!schedule.isEffectivelyActive) return null
        val targetTime = LocalTime.of(schedule.hour, schedule.minute)
        val startDate = now.toLocalDate()
        for (dayOffset in 0L..7L) {
            val candidateDate = startDate.plusDays(dayOffset)
            if (candidateDate.dayOfWeek !in schedule.daysOfWeek) continue
            val candidate = ZonedDateTime.of(candidateDate, targetTime, now.zone)
            if (candidate.isAfter(now)) {
                return candidate
            }
        }
        return null
    }

    fun delayUntilNextTriggerMillis(
        schedule: WorkoutReminderSchedule,
        now: ZonedDateTime
    ): Long? {
        val next = nextTriggerTime(schedule, now) ?: return null
        return Duration.between(now, next).toMillis().coerceAtLeast(MIN_DELAY_MILLIS)
    }

    fun shouldSuppressNudgeToday(
        completedTimestamps: List<Long>,
        hasActiveSession: Boolean,
        now: ZonedDateTime
    ): Boolean {
        if (hasActiveSession) return true
        val today = now.toLocalDate()
        return completedTimestamps.any { timestamp ->
            Instant.ofEpochMilli(timestamp).atZone(now.zone).toLocalDate() == today
        }
    }
}
