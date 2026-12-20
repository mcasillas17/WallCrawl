package wallcrawl.elopenmike.com.core.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.widget.WallCrawlLaunchAction

interface WorkoutReminderNotifier {
    fun areNotificationsAllowed(): Boolean
    fun showReminderIfPermitted(): Boolean
    fun cancelActiveReminder()
}

class AndroidWorkoutReminderNotifier(
    private val context: Context
) : WorkoutReminderNotifier {

    private val appContext = context.applicationContext

    override fun areNotificationsAllowed(): Boolean {
        val hasRuntimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return hasRuntimePermission &&
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    override fun showReminderIfPermitted(): Boolean {
        if (!areNotificationsAllowed()) return false
        ensureChannel()
        val intent = WallCrawlLaunchAction.startTodayWorkoutIntent(appContext)
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(appContext.getString(R.string.reminder_notification_title))
            .setContentText(appContext.getString(R.string.reminder_notification_body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelActiveReminder() {
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannel() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = appContext.getString(R.string.reminder_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "wallcrawl_workout_reminders"
        const val NOTIFICATION_ID = 4107
        private const val REQUEST_CODE = 4107
    }
}
