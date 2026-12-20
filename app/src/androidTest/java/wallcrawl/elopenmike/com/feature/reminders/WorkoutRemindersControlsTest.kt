package wallcrawl.elopenmike.com.feature.reminders

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderCoordinator
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderNotifier
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderPreferencesStore
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderSchedule
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderScheduler
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class WorkoutRemindersControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rendersReminderControlsAndHandlesToggleWhenPermitted() {
        val store = TestReminderStore()
        val scheduler = TestReminderScheduler()
        val notifier = TestReminderNotifier(allowed = true)
        val coordinator = WorkoutReminderCoordinator(store, scheduler, notifier)
        val viewModel = WorkoutRemindersViewModel(coordinator)

        composeRule.setContent {
            WallCrawlTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    WorkoutRemindersSection(viewModel = viewModel)
                }
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.reminders_toggle_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(REMINDERS_TIME_BUTTON_TEST_TAG).assertIsDisplayed()

        composeRule.onNodeWithTag(REMINDERS_TOGGLE_TEST_TAG).performClick()
        composeRule.waitUntil(5_000) { viewModel.uiState.value.schedule.enabled }
        assertThat(scheduler.scheduledCount).isEqualTo(1)

        composeRule.onNodeWithTag(REMINDERS_TOGGLE_TEST_TAG).performClick()
        composeRule.waitUntil(5_000) { !viewModel.uiState.value.schedule.enabled }
        assertThat(scheduler.cancelCount).isEqualTo(1)
    }

    private class TestReminderStore : WorkoutReminderPreferencesStore {
        private val state = MutableStateFlow(WorkoutReminderSchedule())
        override val schedule: Flow<WorkoutReminderSchedule> = state
        override suspend fun getSchedule() = state.value
        override suspend fun saveSchedule(schedule: WorkoutReminderSchedule) { state.value = schedule }
        override suspend fun clear() { state.value = WorkoutReminderSchedule() }
    }

    private class TestReminderScheduler : WorkoutReminderScheduler {
        var scheduledCount = 0
        var cancelCount = 0
        override fun scheduleNext(schedule: WorkoutReminderSchedule, now: ZonedDateTime) {
            scheduledCount++
        }
        override fun cancel() {
            cancelCount++
        }
    }

    private class TestReminderNotifier(private val allowed: Boolean) : WorkoutReminderNotifier {
        override fun areNotificationsAllowed() = allowed
        override fun showReminderIfPermitted() = allowed
        override fun cancelActiveReminder() = Unit
    }
}
