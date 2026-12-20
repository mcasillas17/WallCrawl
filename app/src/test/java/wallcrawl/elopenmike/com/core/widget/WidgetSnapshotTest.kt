package wallcrawl.elopenmike.com.core.widget

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class WidgetSnapshotTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun returnsNeedsOnboardingWhenProfileMissingOrUnfinished() {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        assertThat(
            WidgetSnapshotReader.computeWidgetState(
                profile = null,
                thisWeekSessions = emptyList(),
                completedTimestamps = emptyList(),
                activeSession = null,
                now = now,
                zoneId = utc
            )
        ).isEqualTo(WallCrawlWidgetState.NeedsOnboarding)

        assertThat(
            WidgetSnapshotReader.computeWidgetState(
                profile = UserProfile(onboardingCompleted = false),
                thisWeekSessions = emptyList(),
                completedTimestamps = emptyList(),
                activeSession = null,
                now = now,
                zoneId = utc
            )
        ).isEqualTo(WallCrawlWidgetState.NeedsOnboarding)
    }

    @Test
    fun computesWeeklyProgressStreakWithPreviousWeekGraceAndExcludesNonTrainingOnlySessions() {
        // Wednesday 2026-12-16 (ISO week starts Monday 2026-12-14).
        val now = Instant.parse("2026-12-16T12:00:00Z")
        val lastWeek = Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()
        val twoWeeksAgo = Instant.parse("2026-12-03T18:00:00Z").toEpochMilli()
        val thisWeekWarmupOnly = WorkoutSession(
            id = "warmup-only",
            name = "Mobility",
            startedAtTimestamp = Instant.parse("2026-12-15T10:00:00Z").toEpochMilli(),
            completedAtTimestamp = Instant.parse("2026-12-15T10:10:00Z").toEpochMilli(),
            status = SessionStatus.COMPLETED,
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-m",
                    sessionId = "warmup-only",
                    exerciseId = "stretch",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 60,
                        purpose = PrescriptionPurpose.WARMUP
                    )
                )
            )
        )

        val state = WidgetSnapshotReader.computeWidgetState(
            profile = UserProfile(onboardingCompleted = true, daysPerWeek = 4),
            thisWeekSessions = listOf(thisWeekWarmupOnly),
            completedTimestamps = listOf(lastWeek, twoWeeksAgo),
            activeSession = null,
            now = now,
            zoneId = utc
        )

        assertThat(state).isEqualTo(
            WallCrawlWidgetState.Ready(
                completedThisWeek = 0,
                weeklyGoal = 4,
                currentStreakWeeks = 2,
                activeSessionId = null,
                activeSessionName = null,
                activeCompletedSets = 0,
                activeTotalSets = 0
            )
        )
    }

    @Test
    fun surfacesActiveWorkoutDetailsAndWeeklyCompletions() {
        val now = Instant.parse("2026-12-16T18:00:00Z")
        val mondayCompleted = Instant.parse("2026-12-14T18:00:00Z").toEpochMilli()
        val completedThisWeek = WorkoutSession(
            id = "done-1",
            name = "Upper A",
            startedAtTimestamp = mondayCompleted - 1_800_000L,
            completedAtTimestamp = mondayCompleted,
            status = SessionStatus.COMPLETED
        )
        val active = WorkoutSession(
            id = "active-9",
            name = "Lower B",
            startedAtTimestamp = now.toEpochMilli() - 600_000L,
            status = SessionStatus.IN_PROGRESS,
            exercises = listOf(
                WorkoutExercise(
                    id = "e1",
                    sessionId = "active-9",
                    exerciseId = "barbell-squat",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(5, 8)
                    ),
                    sets = listOf(
                        WorkoutSet(id = "1", workoutExerciseId = "e1", setNumber = 1, isCompleted = true),
                        WorkoutSet(id = "2", workoutExerciseId = "e1", setNumber = 2, isCompleted = true),
                        WorkoutSet(id = "3", workoutExerciseId = "e1", setNumber = 3, isCompleted = false)
                    )
                )
            )
        )

        val state = WidgetSnapshotReader.computeWidgetState(
            profile = UserProfile(onboardingCompleted = true, daysPerWeek = 3),
            thisWeekSessions = listOf(completedThisWeek),
            completedTimestamps = listOf(mondayCompleted),
            activeSession = active,
            now = now,
            zoneId = utc
        ) as WallCrawlWidgetState.Ready

        assertThat(state.completedThisWeek).isEqualTo(1)
        assertThat(state.weeklyGoal).isEqualTo(3)
        assertThat(state.currentStreakWeeks).isEqualTo(1)
        assertThat(state.hasActiveWorkout).isTrue()
        assertThat(state.activeSessionId).isEqualTo("active-9")
        assertThat(state.activeSessionName).isEqualTo("Lower B")
        assertThat(state.activeCompletedSets).isEqualTo(2)
        assertThat(state.activeTotalSets).isEqualTo(3)
    }

    @Test
    fun launchActionParserAcceptsValidActionsAndRejectsMalformedOrUnknownExtras() {
        assertThat(WallCrawlLaunchAction.parseRaw(WallCrawlLaunchAction.ACTION_START_TODAY, null))
            .isEqualTo(AppLaunchRequest.StartTodayWorkout)
        assertThat(WallCrawlLaunchAction.parseRaw(WallCrawlLaunchAction.ACTION_RESUME_WORKOUT, "sess-123"))
            .isEqualTo(AppLaunchRequest.ResumeWorkout("sess-123"))
        assertThat(WallCrawlLaunchAction.parseRaw(WallCrawlLaunchAction.ACTION_RESUME_WORKOUT, "   "))
            .isEqualTo(AppLaunchRequest.None)
        assertThat(WallCrawlLaunchAction.parseRaw(WallCrawlLaunchAction.ACTION_RESUME_WORKOUT, "bad\nid"))
            .isEqualTo(AppLaunchRequest.None)
        assertThat(WallCrawlLaunchAction.parseRaw(WallCrawlLaunchAction.ACTION_RESUME_WORKOUT, "x".repeat(201)))
            .isEqualTo(AppLaunchRequest.None)
        assertThat(WallCrawlLaunchAction.parseRaw("arbitrary_external_action", "sess-123"))
            .isEqualTo(AppLaunchRequest.None)
    }
}
