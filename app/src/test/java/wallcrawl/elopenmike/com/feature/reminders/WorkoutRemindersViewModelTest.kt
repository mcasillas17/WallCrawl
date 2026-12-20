package wallcrawl.elopenmike.com.feature.reminders

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.reminders.FakeWorkoutReminderNotifier
import wallcrawl.elopenmike.com.core.reminders.FakeWorkoutReminderPreferencesStore
import wallcrawl.elopenmike.com.core.reminders.FakeWorkoutReminderScheduler
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderCoordinator
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRemindersViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun deniedNotificationPermissionKeepsRemindersOffGracefully() = runTest {
        val store = FakeWorkoutReminderPreferencesStore()
        val scheduler = FakeWorkoutReminderScheduler()
        val notifier = FakeWorkoutReminderNotifier(allowed = false)
        val coordinator = WorkoutReminderCoordinator(store, scheduler, notifier)
        val vm = WorkoutRemindersViewModel(coordinator)
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

        vm.onNotificationPermissionResult(granted = false)
        advanceUntilIdle()

        assertThat(vm.uiState.value.schedule.enabled).isFalse()
        assertThat(vm.uiState.value.notificationsAllowed).isFalse()
        assertThat(vm.uiState.value.permissionDeniedNotice).isTrue()
        assertThat(scheduler.scheduledSchedules).isEmpty()

        // Once user enables notifications in Android settings and grants permission, it schedules.
        notifier.allowed = true
        vm.onNotificationPermissionResult(granted = true)
        advanceUntilIdle()

        assertThat(vm.uiState.value.schedule.enabled).isTrue()
        assertThat(vm.uiState.value.notificationsAllowed).isTrue()
        assertThat(vm.uiState.value.permissionDeniedNotice).isFalse()
        assertThat(scheduler.scheduledSchedules).hasSize(1)
        collector.cancel()
    }
}
