package wallcrawl.elopenmike.com.core.reminders

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class WorkoutReminderCoordinatorTest {

    private val fixedNow = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, ZoneId.of("UTC"))

    @Test
    fun enablingSchedulesWorkAndDisablingCancelsWorkAndNotification() = runTest {
        val store = FakeWorkoutReminderPreferencesStore()
        val scheduler = FakeWorkoutReminderScheduler()
        val notifier = FakeWorkoutReminderNotifier(allowed = true)
        val coordinator = WorkoutReminderCoordinator(store, scheduler, notifier) { fixedNow }

        coordinator.setEnabled(true)
        assertThat(store.getSchedule().enabled).isTrue()
        assertThat(scheduler.scheduledSchedules).hasSize(1)

        coordinator.setTime(7, 45)
        assertThat(store.getSchedule().hour).isEqualTo(7)
        assertThat(store.getSchedule().minute).isEqualTo(45)
        assertThat(scheduler.scheduledSchedules).hasSize(2)

        coordinator.setEnabled(false)
        assertThat(store.getSchedule().enabled).isFalse()
        assertThat(scheduler.cancelCount).isEqualTo(1)
        assertThat(notifier.cancelCount).isEqualTo(1)
    }

    @Test
    fun removingLastDayAutomaticallyDisablesAndCancelsWork() = runTest {
        val store = FakeWorkoutReminderPreferencesStore(
            WorkoutReminderSchedule(
                enabled = true,
                daysOfWeek = setOf(DayOfWeek.MONDAY),
                hour = 18,
                minute = 0
            )
        )
        val scheduler = FakeWorkoutReminderScheduler()
        val notifier = FakeWorkoutReminderNotifier(allowed = true)
        val coordinator = WorkoutReminderCoordinator(store, scheduler, notifier) { fixedNow }

        coordinator.toggleDay(DayOfWeek.MONDAY)
        assertThat(store.getSchedule().daysOfWeek).isEmpty()
        assertThat(store.getSchedule().enabled).isFalse()
        assertThat(scheduler.cancelCount).isEqualTo(1)
    }

    @Test
    fun clearAllResetsPreferencesCancelsWorkAndDismissesNotification() = runTest {
        val store = FakeWorkoutReminderPreferencesStore(
            WorkoutReminderSchedule(enabled = true, daysOfWeek = setOf(DayOfWeek.TUESDAY), hour = 9, minute = 15)
        )
        val scheduler = FakeWorkoutReminderScheduler()
        val notifier = FakeWorkoutReminderNotifier(allowed = true)
        val coordinator = WorkoutReminderCoordinator(store, scheduler, notifier) { fixedNow }

        coordinator.clearAll()
        assertThat(store.getSchedule()).isEqualTo(WorkoutReminderSchedule())
        assertThat(scheduler.cancelCount).isEqualTo(1)
        assertThat(notifier.cancelCount).isEqualTo(1)
    }
}

internal class FakeWorkoutReminderPreferencesStore(
    initial: WorkoutReminderSchedule = WorkoutReminderSchedule()
) : WorkoutReminderPreferencesStore {
    private val state = MutableStateFlow(initial)
    override val schedule: Flow<WorkoutReminderSchedule> = state
    override suspend fun getSchedule(): WorkoutReminderSchedule = state.value
    override suspend fun saveSchedule(schedule: WorkoutReminderSchedule) { state.value = schedule }
    override suspend fun clear() { state.value = WorkoutReminderSchedule() }
}

internal class FakeWorkoutReminderScheduler : WorkoutReminderScheduler {
    val scheduledSchedules = mutableListOf<WorkoutReminderSchedule>()
    var cancelCount = 0

    override fun scheduleNext(schedule: WorkoutReminderSchedule, now: ZonedDateTime) {
        scheduledSchedules += schedule
    }

    override fun cancel() {
        cancelCount++
    }
}

internal class FakeWorkoutReminderNotifier(
    var allowed: Boolean = true
) : WorkoutReminderNotifier {
    var shownCount = 0
    var cancelCount = 0

    override fun areNotificationsAllowed(): Boolean = allowed

    override fun showReminderIfPermitted(): Boolean {
        if (!allowed) return false
        shownCount++
        return true
    }

    override fun cancelActiveReminder() {
        cancelCount++
    }
}
