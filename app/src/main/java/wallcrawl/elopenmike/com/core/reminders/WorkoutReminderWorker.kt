package wallcrawl.elopenmike.com.core.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.ZonedDateTime
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.model.UserProfile

/**
 * Local-only worker that posts an optional workout habit nudge when scheduled and reschedules
 * the next occurrence. Never touches the network and gracefully skips if notifications are
 * denied, onboarding is incomplete, or the user already worked out today.
 */
class WorkoutReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? WallCrawlApplication)?.container
            ?: return Result.success()

        val coordinator = container.workoutReminderCoordinator
        val schedule = container.workoutReminderPreferencesStore.getSchedule()
        if (!schedule.isEffectivelyActive) {
            return Result.success()
        }

        val now = ZonedDateTime.now()
        try {
            val profile = container.database.userProfileDao()
                .getProfile(UserProfile.DEFAULT_PROFILE_ID)
            if (profile?.onboardingCompleted == true) {
                val hasActiveSession = container.database.workoutSessionDao()
                    .getActiveSession() != null
                val todayStartMillis = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
                val tomorrowStartMillis = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
                val completedToday = container.database.completedWorkoutHistoryDao()
                    .getCompletedTimestamps()
                    .filter { it in todayStartMillis until tomorrowStartMillis }

                val shouldSuppress = ReminderScheduleCalculator.shouldSuppressNudgeToday(
                    completedTimestamps = completedToday,
                    hasActiveSession = hasActiveSession,
                    now = now
                )
                if (!shouldSuppress) {
                    container.workoutReminderNotifier.showReminderIfPermitted()
                }
            }
        } finally {
            // Advance by 1 minute when computing the next occurrence so a slightly early or
            // same-minute wake never schedules a duplicate nudge for the same minute.
            coordinator.rescheduleFrom(now.plusMinutes(1))
        }

        return Result.success()
    }
}
