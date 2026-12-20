package wallcrawl.elopenmike.com.core.widget

import androidx.room.withTransaction
import java.time.Instant
import java.time.ZoneId
import wallcrawl.elopenmike.com.core.database.WallCrawlDatabase
import wallcrawl.elopenmike.com.core.database.relation.toWorkoutSession
import wallcrawl.elopenmike.com.core.database.repository.toUserProfile
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.trainingActivity
import wallcrawl.elopenmike.com.core.progress.ProgressCalculator

/**
 * Offline state displayed by the WallCrawl home screen widget.
 */
sealed interface WallCrawlWidgetState {
    data object NeedsOnboarding : WallCrawlWidgetState

    data class Ready(
        val completedThisWeek: Int,
        val weeklyGoal: Int,
        val currentStreakWeeks: Int,
        val activeSessionId: String?,
        val activeSessionName: String?,
        val activeCompletedSets: Int,
        val activeTotalSets: Int
    ) : WallCrawlWidgetState {
        val hasActiveWorkout: Boolean get() = activeSessionId != null
    }
}

/**
 * Reads weekly progress, current streak, and active workout status directly from Room using the
 * exact same [TrainingWeek] and [ProgressCalculator] rules as Today and Progress.
 */
class WidgetSnapshotReader(
    private val database: WallCrawlDatabase,
    private val progressCalculator: ProgressCalculator = ProgressCalculator(),
    private val now: () -> Instant = Instant::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault
) {
    suspend fun readSnapshot(): WallCrawlWidgetState = database.withTransaction {
        val instant = now()
        val zone = zoneId()
        val profile = database.userProfileDao()
            .getProfile(UserProfile.DEFAULT_PROFILE_ID)
            ?.toUserProfile()
            ?: return@withTransaction WallCrawlWidgetState.NeedsOnboarding

        if (!profile.onboardingCompleted) {
            return@withTransaction WallCrawlWidgetState.NeedsOnboarding
        }

        val currentWeek = TrainingWeek.containing(instant, zone)
        val historyDao = database.completedWorkoutHistoryDao()
        val thisWeekSessions = historyDao.getCompletedSessionsInRange(
            startEpochMillis = currentWeek.startEpochMillis,
            endEpochMillisExclusive = currentWeek.endEpochMillisExclusive
        ).map { it.toWorkoutSession() }
        val completedTimestamps = historyDao.getCompletedTimestamps()
        val activeSession = database.workoutSessionDao().getActiveSession()?.toWorkoutSession()

        computeWidgetState(
            profile = profile,
            thisWeekSessions = thisWeekSessions,
            completedTimestamps = completedTimestamps,
            activeSession = activeSession,
            now = instant,
            zoneId = zone,
            progressCalculator = progressCalculator
        )
    }

    companion object {
        fun computeWidgetState(
            profile: UserProfile?,
            thisWeekSessions: List<WorkoutSession>,
            completedTimestamps: List<Long>,
            activeSession: WorkoutSession?,
            now: Instant,
            zoneId: ZoneId,
            progressCalculator: ProgressCalculator = ProgressCalculator()
        ): WallCrawlWidgetState {
            if (profile == null || !profile.onboardingCompleted) {
                return WallCrawlWidgetState.NeedsOnboarding
            }
            val currentWeek = TrainingWeek.containing(now, zoneId)
            val completedThisWeek = thisWeekSessions
                .filter { it.status == SessionStatus.COMPLETED && it.completedAtTimestamp != null }
                .mapNotNull { it.trainingActivity() }
                .count { currentWeek.contains(requireNotNull(it.completedAtTimestamp)) }

            val streakWeeks = progressCalculator.calculateStreakWeeks(
                completedTimestamps = completedTimestamps,
                currentWeek = currentWeek,
                zoneId = zoneId
            )

            val active = activeSession?.takeIf { it.status == SessionStatus.IN_PROGRESS }
            return WallCrawlWidgetState.Ready(
                completedThisWeek = completedThisWeek,
                weeklyGoal = profile.daysPerWeek.coerceIn(1, 7),
                currentStreakWeeks = streakWeeks,
                activeSessionId = active?.id,
                activeSessionName = active?.name?.trim()?.ifBlank { null },
                activeCompletedSets = active?.completedSetsCount ?: 0,
                activeTotalSets = active?.totalSetsCount ?: 0
            )
        }
    }
}
