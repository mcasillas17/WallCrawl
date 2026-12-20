package wallcrawl.elopenmike.com.feature.workout

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences

/**
 * Checks optional notification permission without ever making it mandatory for workouts.
 */
object NotificationPermissionHelper {
    fun requiresRuntimePermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasNotificationPermission(context: Context): Boolean {
        if (!requiresRuntimePermission()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canPostNotifications(context: Context): Boolean =
        hasNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/**
 * Synchronizes the optional background rest-timer foreground service with the in-memory
 * [RestTimerCoordinator].
 */
interface RestTimerNotificationBridge {
    fun syncRunningRest(snapshot: RestTimerSnapshot, preferences: WorkoutTimerPreferences)
    fun stop()
}

object NoOpRestTimerNotificationBridge : RestTimerNotificationBridge {
    override fun syncRunningRest(snapshot: RestTimerSnapshot, preferences: WorkoutTimerPreferences) = Unit
    override fun stop() = Unit
}

class AndroidRestTimerNotificationBridge(context: Context) : RestTimerNotificationBridge {
    private val appContext = context.applicationContext

    override fun syncRunningRest(snapshot: RestTimerSnapshot, preferences: WorkoutTimerPreferences) {
        if (!preferences.restNotificationEnabled ||
            !snapshot.isRunning ||
            !NotificationPermissionHelper.canPostNotifications(appContext)
        ) {
            stop()
            return
        }

        val intent = Intent(appContext, RestTimerForegroundService::class.java).apply {
            action = RestTimerForegroundService.ACTION_START_OR_UPDATE
        }
        // Guard against OS background-start restrictions: denying or restricting the
        // foreground service must never crash or interfere with the in-app workout timer.
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    override fun stop() {
        runCatching {
            appContext.stopService(Intent(appContext, RestTimerForegroundService::class.java))
        }
        runCatching {
            NotificationManagerCompat.from(appContext)
                .cancel(RestTimerForegroundService.ONGOING_NOTIFICATION_ID)
        }
    }
}
