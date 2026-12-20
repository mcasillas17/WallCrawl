package wallcrawl.elopenmike.com.feature.workout

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.ai.RecommendationSnapshot
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetOutcomeRules
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

/**
 * In-memory stand-in for [WorkoutRepository] that applies set outcomes to its session
 * exactly as the real repository does, so ViewModel tests observe the same state
 * transitions the app does -- including the same rejections.
 */
internal class FakeRepository(initialSession: WorkoutSession?) : WorkoutRepository {
    override suspend fun hasPendingConditionReassessment(profileId: String) = false

    private val session = MutableStateFlow<WorkoutSession?>(initialSession)
    var failSummaryReads = false

    fun publishSession(value: WorkoutSession?) {
        session.value = value
    }

    var completeCalls: Int = 0
        private set
    var cancelCalls: Int = 0
        private set
    var failSetUpdates: Boolean = false
    var failNoteUpdates: Boolean = false
    var completedSessions: List<WorkoutSession> = emptyList()

    /**
     * When true a write is accepted and recorded but is not published to the observed
     * session, reproducing Room's real behaviour: the update commits before the
     * invalidation-driven query re-emits, so the UI briefly still shows the old row.
     */
    var deferPublishing: Boolean = false
    val persistedInputs = mutableListOf<SetPerformanceInput>()

    val lastPersistedWeight: Double? get() = persistedInputs.lastOrNull()?.weight
    val lastPersistedReps: Int? get() = persistedInputs.lastOrNull()?.reps

    override fun observeActiveSession(): Flow<WorkoutSession?> = session
    override suspend fun getActiveSessionOnce(): WorkoutSession? = session.value
    override suspend fun getSessionById(sessionId: String): WorkoutSession? = session.value
    override fun observeSession(sessionId: String): Flow<WorkoutSession?> = session
    override fun observeCompletedSessions(limit: Int): Flow<List<WorkoutSession>> =
        flowOf(completedSessions.take(limit))

    override fun observeCompletedWorkoutCount(): Flow<Int> = flowOf(0)
    override fun observeCompletedWorkoutCountInRange(startTimestamp: Long, endTimestampExclusive: Long): Flow<Int> = flowOf(0)

    override suspend fun getRecentCompletedSessions(limit: Int): List<WorkoutSession> = emptyList()
    override suspend fun getRecentSessions(limit: Int): List<WorkoutSession> = emptyList()
    override suspend fun getRecommendationRecords(sessionIds: List<String>): List<wallcrawl.elopenmike.com.core.model.RecommendationRecord> = emptyList()
    override suspend fun getCompletedSessionsInRange(startTimestamp: Long, endTimestampExclusive: Long): List<WorkoutSession> = emptyList()

    override suspend fun startWorkoutFromGenerated(
        generated: GeneratedWorkout,
        displayName: String,
        displayRationale: String,
        userProfile: UserProfile,
        recommendation: RecommendationSnapshot?
    ): WorkoutSession = error("Not used")

    override suspend fun startWorkoutFromTemplate(
        template: WorkoutTemplate,
        userProfile: UserProfile
    ): WorkoutSession = error("Not used")

    override suspend fun logSetCompletion(setId: String, performance: SetPerformanceInput) {
        if (failSetUpdates) error("Session is already complete")
        // Mirrors OfflineWorkoutRepository's guards so this fake rejects exactly what
        // production rejects: the typed outcome invariants plus type-specific completion rules.
        SetOutcomeRules.requireValidOutcome(performance)
        val targetType = session.value
            ?.exercises
            ?.firstNotNullOfOrNull { ex -> ex.sets.firstOrNull { it.id == setId }?.exerciseType }
            ?: wallcrawl.elopenmike.com.core.model.ExerciseType.WEIGHT_REPS
        if (performance.isCompleted) {
            when (targetType) {
                wallcrawl.elopenmike.com.core.model.ExerciseType.WEIGHT_REPS -> require(
                    (performance.reps ?: 0) > 0 && (performance.weight ?: 0.0) > 0.0
                ) {
                    "A completed weight and repetition set must have a positive load."
                }
                wallcrawl.elopenmike.com.core.model.ExerciseType.DURATION -> require(
                    (performance.durationSeconds ?: 0) > 0
                ) {
                    "A completed duration set must have a positive duration."
                }
                wallcrawl.elopenmike.com.core.model.ExerciseType.BODYWEIGHT_REPS,
                wallcrawl.elopenmike.com.core.model.ExerciseType.ASSISTED_BODYWEIGHT -> require(
                    (performance.reps ?: 0) > 0
                ) {
                    "A completed rep set must have positive reps."
                }
                wallcrawl.elopenmike.com.core.model.ExerciseType.DISTANCE_DURATION -> require(
                    (performance.distanceMeters ?: 0.0) > 0.0 || (performance.durationSeconds ?: 0) > 0
                ) {
                    "A completed distance/duration set must have a positive distance or duration."
                }
            }
        }
        persistedInputs += performance
        if (deferPublishing) return

        val current = session.value ?: return
        session.value = current.copy(
            exercises = current.exercises.map { exercise ->
                exercise.copy(
                    sets = exercise.sets.map { set ->
                        if (set.id != setId) {
                            set
                        } else {
                            set.copy(
                                completedReps = performance.reps,
                                completedWeight = performance.weight,
                                completedAssistanceWeight = performance.assistanceWeight,
                                completedDurationSeconds = performance.durationSeconds,
                                completedDistanceMeters = performance.distanceMeters,
                                rpe = performance.rpe,
                                rir = performance.rir,
                                feltManageable = performance.feltManageable,
                                completedAtTimestamp = performance.completedAtTimestamp,
                                stoppedAtTimestamp = performance.stoppedAtTimestamp,
                                stopReason = performance.stopReason,
                                isCompleted = performance.isCompleted
                            )
                        }
                    }
                )
            }
        )
    }

    override suspend fun addWarmupSets(
        workoutExerciseId: String,
        warmupSets: List<wallcrawl.elopenmike.com.core.ai.WarmupSetSpec>
    ): Boolean {
        if (failSetUpdates) error("Session is already complete")
        val current = session.value ?: return false
        val target = current.exercises.firstOrNull { it.id == workoutExerciseId } ?: return false
        if (warmupSets.isEmpty() || warmupSets.size > 2 ||
            target.sets.any { it.type == wallcrawl.elopenmike.com.core.model.SetType.WARMUP || it.isResolved }
        ) return false
        val inserted = warmupSets.mapIndexed { index, spec ->
            wallcrawl.elopenmike.com.core.model.WorkoutSet(
                id = "warmup-$workoutExerciseId-${index + 1}",
                workoutExerciseId = workoutExerciseId,
                setNumber = index + 1,
                exerciseType = wallcrawl.elopenmike.com.core.model.ExerciseType.WEIGHT_REPS,
                targetReps = spec.targetReps,
                targetWeight = spec.targetWeight,
                type = wallcrawl.elopenmike.com.core.model.SetType.WARMUP
            )
        }
        val shifted = target.sets.mapIndexed { index, set -> set.copy(setNumber = inserted.size + index + 1) }
        session.value = current.copy(
            exercises = current.exercises.map { ex ->
                if (ex.id == workoutExerciseId) ex.copy(sets = inserted + shifted) else ex
            }
        )
        return true
    }

    override suspend fun removeUnloggedWarmupSets(workoutExerciseId: String): Boolean {
        if (failSetUpdates) error("Session is already complete")
        val current = session.value ?: return false
        val target = current.exercises.firstOrNull { it.id == workoutExerciseId } ?: return false
        val remaining = target.sets.filterNot {
            it.type == wallcrawl.elopenmike.com.core.model.SetType.WARMUP && !it.isResolved
        }
        if (remaining.size == target.sets.size) return false
        val renumbered = remaining.mapIndexed { index, set -> set.copy(setNumber = index + 1) }
        session.value = current.copy(
            exercises = current.exercises.map { ex ->
                if (ex.id == workoutExerciseId) ex.copy(sets = renumbered) else ex
            }
        )
        return true
    }

    override suspend fun updateSessionNotes(sessionId: String, notes: String) {
        if (failNoteUpdates) error("Note update failed")
        val current = session.value ?: error("No session")
        check(current.id == sessionId && current.status == SessionStatus.IN_PROGRESS) {
            "Session is not in progress"
        }
        session.value = current.copy(notes = notes.trim())
    }

    override suspend fun updateExerciseNotes(workoutExerciseId: String, notes: String) {
        if (failNoteUpdates) error("Note update failed")
        val current = session.value ?: error("No session")
        check(current.status == SessionStatus.IN_PROGRESS) { "Session is not in progress" }
        check(current.exercises.any { it.id == workoutExerciseId }) { "Exercise not found" }
        session.value = current.copy(
            exercises = current.exercises.map { ex ->
                if (ex.id == workoutExerciseId) ex.copy(notes = notes.trim()) else ex
            }
        )
    }

    override suspend fun completeWorkout(
        sessionId: String,
        actualDurationMinutes: Int
    ): WorkoutSummary {
        completeCalls += 1
        val completed = requireNotNull(session.value).copy(
            status = SessionStatus.COMPLETED,
            completedAtTimestamp = 5_000L,
            actualDurationMinutes = actualDurationMinutes
        )
        session.value = completed
        return completed.toSummary()
    }

    override suspend fun getWorkoutSummary(sessionId: String): WorkoutSummary? {
        check(!failSummaryReads) { "Summary read failed" }
        val current = session.value ?: return null
        if (current.status != SessionStatus.COMPLETED) return null
        return current.toSummary()
    }

    override suspend fun cancelWorkout(sessionId: String) {
        cancelCalls += 1
    }

    private fun WorkoutSession.toSummary() = WorkoutSummary(
        sessionId = id,
        workoutName = name,
        durationMinutes = actualDurationMinutes,
        totalSetsCompleted = completedSetsCount,
        totalVolume = totalVolume,
        unit = weightUnit,
        completedAtTimestamp = completedAtTimestamp ?: startedAtTimestamp
    )
}
