package wallcrawl.elopenmike.com.core.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

interface WorkoutReminderScheduler {
    fun scheduleNext(schedule: WorkoutReminderSchedule, now: ZonedDateTime = ZonedDateTime.now())
    fun cancel()
}

class WorkManagerWorkoutReminderScheduler(
    private val context: Context
) : WorkoutReminderScheduler {

    override fun scheduleNext(schedule: WorkoutReminderSchedule, now: ZonedDateTime) {
        val delayMillis = ReminderScheduleCalculator.delayUntilNextTriggerMillis(schedule, now)
        if (delayMillis == null) {
            cancel()
            return
        }
        val request = OneTimeWorkRequestBuilder<WorkoutReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(WORK_TAG)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }

    override fun cancel() {
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "wallcrawl_workout_reminder"
        const val WORK_TAG = "wallcrawl_workout_reminder_tag"
    }
}
