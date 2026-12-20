package wallcrawl.elopenmike.com.core.reminders

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class ReminderScheduleCalculatorTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun disabledOrEmptyDaysReturnsNull() {
        val now = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, utc) // Monday
        assertThat(
            ReminderScheduleCalculator.nextTriggerTime(
                WorkoutReminderSchedule(enabled = false, daysOfWeek = setOf(DayOfWeek.MONDAY)),
                now
            )
        ).isNull()
        assertThat(
            ReminderScheduleCalculator.nextTriggerTime(
                WorkoutReminderSchedule(enabled = true, daysOfWeek = emptySet()),
                now
            )
        ).isNull()
    }

    @Test
    fun sameDayFutureTimeTriggersTodayAndPassedTimeAdvancesToNextSelectedDay() {
        val schedule = WorkoutReminderSchedule(
            enabled = true,
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            hour = 18,
            minute = 30
        )

        val mondayMorning = ZonedDateTime.of(2026, 12, 14, 9, 0, 0, 0, utc)
        assertThat(ReminderScheduleCalculator.nextTriggerTime(schedule, mondayMorning))
            .isEqualTo(ZonedDateTime.of(2026, 12, 14, 18, 30, 0, 0, utc))

        val mondayEveningExact = ZonedDateTime.of(2026, 12, 14, 18, 30, 0, 0, utc)
        assertThat(ReminderScheduleCalculator.nextTriggerTime(schedule, mondayEveningExact))
            .isEqualTo(ZonedDateTime.of(2026, 12, 16, 18, 30, 0, 0, utc)) // Wednesday

        val fridayLate = ZonedDateTime.of(2026, 12, 18, 22, 0, 0, 0, utc)
        assertThat(ReminderScheduleCalculator.nextTriggerTime(schedule, fridayLate))
            .isEqualTo(ZonedDateTime.of(2026, 12, 21, 18, 30, 0, 0, utc)) // Next Monday
    }

    @Test
    fun handlesDstSpringForwardWithoutNegativeDelay() {
        val la = ZoneId.of("America/Los_Angeles")
        // 2026-03-08 is US DST spring forward (02:00 jumps to 03:00).
        val beforeSpringForward = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, la)
        val schedule = WorkoutReminderSchedule(
            enabled = true,
            daysOfWeek = setOf(DayOfWeek.SUNDAY),
            hour = 2,
            minute = 30
        )

        val next = ReminderScheduleCalculator.nextTriggerTime(schedule, beforeSpringForward)
        val delay = ReminderScheduleCalculator.delayUntilNextTriggerMillis(schedule, beforeSpringForward)
        assertThat(next).isNotNull()
        assertThat(next!!.isAfter(beforeSpringForward)).isTrue()
        assertThat(delay).isGreaterThan(0L)
    }

    @Test
    fun suppressesNudgeWhenActiveSessionExistsOrWorkoutCompletedToday() {
        val la = ZoneId.of("America/Los_Angeles")
        val now = ZonedDateTime.of(2026, 12, 16, 18, 0, 0, 0, la)
        val yesterdayNight = ZonedDateTime.of(2026, 12, 15, 23, 30, 0, 0, la).toInstant().toEpochMilli()
        val thisMorning = ZonedDateTime.of(2026, 12, 16, 7, 15, 0, 0, la).toInstant().toEpochMilli()

        assertThat(
            ReminderScheduleCalculator.shouldSuppressNudgeToday(
                completedTimestamps = listOf(yesterdayNight),
                hasActiveSession = false,
                now = now
            )
        ).isFalse()

        assertThat(
            ReminderScheduleCalculator.shouldSuppressNudgeToday(
                completedTimestamps = listOf(yesterdayNight, thisMorning),
                hasActiveSession = false,
                now = now
            )
        ).isTrue()

        assertThat(
            ReminderScheduleCalculator.shouldSuppressNudgeToday(
                completedTimestamps = emptyList(),
                hasActiveSession = true,
                now = now
            )
        ).isTrue()
    }
}
