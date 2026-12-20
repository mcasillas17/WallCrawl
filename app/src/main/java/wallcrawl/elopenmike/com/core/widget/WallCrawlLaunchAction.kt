package wallcrawl.elopenmike.com.core.widget

import android.content.Context
import android.content.Intent
import wallcrawl.elopenmike.com.MainActivity

/**
 * Typed internal launch requests delivered from the Glance home screen widget and local workout
 * reminder notifications into [MainActivity].
 *
 * Strictly parses only explicit, bounded WallCrawl extras and ignores arbitrary intents.
 */
sealed interface AppLaunchRequest {
    data object None : AppLaunchRequest
    data object StartTodayWorkout : AppLaunchRequest
    data class ResumeWorkout(val sessionId: String) : AppLaunchRequest
}

object WallCrawlLaunchAction {
    const val EXTRA_LAUNCH_ACTION = "wallcrawl.elopenmike.com.extra.LAUNCH_ACTION"
    const val EXTRA_SESSION_ID = "wallcrawl.elopenmike.com.extra.SESSION_ID"

    const val ACTION_START_TODAY = "start_today_workout"
    const val ACTION_RESUME_WORKOUT = "resume_workout"

    private const val MAX_SESSION_ID_LENGTH = 200

    fun openAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

    fun startTodayWorkoutIntent(context: Context): Intent =
        openAppIntent(context).apply {
            putExtra(EXTRA_LAUNCH_ACTION, ACTION_START_TODAY)
        }

    fun resumeWorkoutIntent(context: Context, sessionId: String): Intent =
        openAppIntent(context).apply {
            putExtra(EXTRA_LAUNCH_ACTION, ACTION_RESUME_WORKOUT)
            putExtra(EXTRA_SESSION_ID, sessionId)
        }

    fun parse(intent: Intent?): AppLaunchRequest {
        if (intent == null) return AppLaunchRequest.None
        return when (intent.getStringExtra(EXTRA_LAUNCH_ACTION)) {
            ACTION_START_TODAY -> AppLaunchRequest.StartTodayWorkout
            ACTION_RESUME_WORKOUT -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                if (isValidSessionId(sessionId)) {
                    AppLaunchRequest.ResumeWorkout(requireNotNull(sessionId))
                } else {
                    AppLaunchRequest.None
                }
            }

            else -> AppLaunchRequest.None
        }
    }

    internal fun parseRaw(action: String?, sessionId: String?): AppLaunchRequest = when (action) {
        ACTION_START_TODAY -> AppLaunchRequest.StartTodayWorkout
        ACTION_RESUME_WORKOUT -> {
            if (isValidSessionId(sessionId)) {
                AppLaunchRequest.ResumeWorkout(requireNotNull(sessionId))
            } else {
                AppLaunchRequest.None
            }
        }

        else -> AppLaunchRequest.None
    }

    private fun isValidSessionId(sessionId: String?): Boolean =
        !sessionId.isNullOrBlank() &&
            sessionId.length <= MAX_SESSION_ID_LENGTH &&
            sessionId.none(Char::isISOControl)
}
