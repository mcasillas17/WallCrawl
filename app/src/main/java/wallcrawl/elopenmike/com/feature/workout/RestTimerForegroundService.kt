package wallcrawl.elopenmike.com.feature.workout

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.MainActivity
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.locale.AppLanguage
import wallcrawl.elopenmike.com.core.locale.AppLanguageController
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences

/**
 * Lightweight opt-in foreground service that keeps an active rest countdown visible in
 * the notification shade / lock screen and posts a completion alert if the rest finishes
 * while the user switched apps or locked the screen.
 *
 * Uses [RestTimerCoordinator]'s monotonic [ElapsedRealtimeClock] deadline as its single
 * source of truth; it never invents or persists deadlines across process death.
 */
class RestTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var deadlineJob: Job? = null
    private var isInForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? WallCrawlApplication
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val coordinator = app.container.restTimerCoordinator
        val prefs = app.container.workoutTimerPreferencesRepository.preferences.value

        when (intent?.action) {
            ACTION_ADD_THIRTY -> {
                coordinator.addThirtySeconds()
                handleRunningOrStop(app, coordinator, prefs)
            }
            ACTION_SKIP -> {
                coordinator.skip()
                stopServiceCleanly()
            }
            ACTION_CANCEL -> {
                coordinator.cancel()
                stopServiceCleanly()
            }
            else -> {
                handleRunningOrStop(app, coordinator, prefs)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopServiceCleanly()
    }

    override fun onDestroy() {
        deadlineJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleRunningOrStop(
        app: WallCrawlApplication,
        coordinator: RestTimerCoordinator,
        prefs: WorkoutTimerPreferences
    ) {
        val localized = localizedContext(this)
        ensureChannels(localized)

        val snapshot = coordinator.snapshot.value
        if (!prefs.restNotificationEnabled ||
            !snapshot.isRunning ||
            !NotificationPermissionHelper.canPostNotifications(this)
        ) {
            // If started via startForegroundService while racing a stop/expiry, promote
            // briefly before stopping so Android never raises ForegroundServiceDidNotStartInTime.
            if (!isInForeground) {
                promoteToForeground(buildOngoingNotification(localized, snapshot))
            }
            stopServiceCleanly()
            return
        }

        // Clear any stale completion banner when a fresh or extended rest starts.
        runCatching { NotificationManagerCompat.from(this).cancel(COMPLETE_NOTIFICATION_ID) }
        promoteToForeground(buildOngoingNotification(localized, snapshot))
        scheduleDeadlineWatcher(app, coordinator)
    }

    private fun scheduleDeadlineWatcher(
        app: WallCrawlApplication,
        coordinator: RestTimerCoordinator
    ) {
        deadlineJob?.cancel()
        deadlineJob = serviceScope.launch {
            while (true) {
                val remainingMillis = coordinator.currentRemainingMillis()
                if (remainingMillis <= 0L) break
                delay(remainingMillis.coerceAtMost(MAX_WAIT_SLICE_MILLIS))
                if (!coordinator.snapshot.value.isRunning) {
                    stopServiceCleanly()
                    return@launch
                }
            }

            val expirySequence = coordinator.refresh()
            val snapshot = coordinator.snapshot.value
            val currentPrefs = app.container.workoutTimerPreferencesRepository.preferences.value
            val interactive = isScreenInteractive()
            val inForegroundAndAwake = app.isAppInForeground && interactive

            if (expirySequence != null && !inForegroundAndAwake && currentPrefs.restNotificationEnabled) {
                if (coordinator.claimNaturalExpiryAlert(expirySequence)) {
                    postCompletionAlert(app, snapshot, currentPrefs)
                }
            }
            stopServiceCleanly()
        }
    }

    private fun postCompletionAlert(
        app: WallCrawlApplication,
        snapshot: RestTimerSnapshot,
        prefs: WorkoutTimerPreferences
    ) {
        if (!NotificationPermissionHelper.canPostNotifications(this)) return
        val localized = localizedContext(this)
        ensureChannels(localized)

        val exerciseName = snapshot.context?.exerciseName.orEmpty()
        val body = if (exerciseName.isNotBlank()) {
            localized.getString(R.string.rest_notification_complete_body, exerciseName)
        } else {
            localized.getString(R.string.rest_notification_complete_body_fallback)
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(localized.getString(R.string.rest_notification_complete_title))
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openWorkoutPendingIntent())
            // Channel handles sound when audioAlerts is opted in; silence channel otherwise.
            .setSilent(!prefs.audioAlerts)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(this).notify(COMPLETE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; in-app timer remains unaffected.
        }
        if (prefs.hapticAlerts) {
            app.container.timerAlertFeedback.onRestCompleted(prefs.copy(audioAlerts = false))
        }
    }

    private fun buildOngoingNotification(
        localized: Context,
        snapshot: RestTimerSnapshot
    ): Notification {
        val exerciseName = snapshot.context?.exerciseName.orEmpty()
        val title = if (exerciseName.isNotBlank()) {
            localized.getString(R.string.rest_notification_ongoing_title, exerciseName)
        } else {
            localized.getString(R.string.rest_notification_ongoing_title_fallback)
        }
        val endWallTimeMillis = System.currentTimeMillis() + snapshot.remainingMillis.coerceAtLeast(0L)

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(title)
            .setContentText(localized.getString(R.string.rest_notification_ongoing_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(endWallTimeMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openWorkoutPendingIntent())
            .addAction(
                0,
                localized.getString(R.string.rest_add_thirty),
                serviceActionPendingIntent(ACTION_ADD_THIRTY, REQUEST_CODE_ADD_THIRTY)
            )
            .addAction(
                0,
                localized.getString(R.string.rest_skip),
                serviceActionPendingIntent(ACTION_SKIP, REQUEST_CODE_SKIP)
            )
            .addAction(
                0,
                localized.getString(R.string.rest_notification_action_dismiss),
                serviceActionPendingIntent(ACTION_CANCEL, REQUEST_CODE_CANCEL)
            )
            .build()
    }

    private fun openWorkoutPendingIntent(): PendingIntent {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, RestTimerForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun promoteToForeground(notification: Notification) {
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, foregroundType)
            isInForeground = true
        }
    }

    private fun stopServiceCleanly() {
        deadlineJob?.cancel()
        deadlineJob = null
        if (isInForeground) {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            isInForeground = false
        }
        stopSelf()
    }

    private fun isScreenInteractive(): Boolean = runCatching {
        getSystemService(PowerManager::class.java)?.isInteractive ?: true
    }.getOrDefault(true)

    private fun ensureChannels(localized: Context) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            localized.getString(R.string.rest_notification_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = localized.getString(R.string.rest_notification_channel_ongoing_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val complete = NotificationChannel(
            CHANNEL_COMPLETE,
            localized.getString(R.string.rest_notification_channel_complete_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = localized.getString(R.string.rest_notification_channel_complete_description)
            enableVibration(false) // Handled cleanly via TimerAlertFeedback when hapticAlerts is on.
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(ongoing)
        manager.createNotificationChannel(complete)
    }

    // Both shipped languages (EN and ES) are bundled offline; there are no Play Core locale splits.
    @SuppressLint("AppBundleLocaleChanges")
    private fun localizedContext(base: Context): Context {
        val tag = AppLanguageController.current().takeIf { it != AppLanguage.SYSTEM }?.languageTag
            ?: return base
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        }
        return base.createConfigurationContext(config)
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "wallcrawl.elopenmike.com.action.REST_TIMER_START_OR_UPDATE"
        const val ACTION_ADD_THIRTY = "wallcrawl.elopenmike.com.action.REST_TIMER_ADD_THIRTY"
        const val ACTION_SKIP = "wallcrawl.elopenmike.com.action.REST_TIMER_SKIP"
        const val ACTION_CANCEL = "wallcrawl.elopenmike.com.action.REST_TIMER_CANCEL"

        const val CHANNEL_ONGOING = "rest_timer_ongoing"
        const val CHANNEL_COMPLETE = "rest_timer_complete"

        const val ONGOING_NOTIFICATION_ID = 4101
        const val COMPLETE_NOTIFICATION_ID = 4102

        private const val REQUEST_CODE_OPEN_APP = 4110
        private const val REQUEST_CODE_ADD_THIRTY = 4111
        private const val REQUEST_CODE_SKIP = 4112
        private const val REQUEST_CODE_CANCEL = 4113

        // Re-check periodically so any +30s extension made outside the service is noticed cleanly.
        private const val MAX_WAIT_SLICE_MILLIS = 15_000L
    }
}
