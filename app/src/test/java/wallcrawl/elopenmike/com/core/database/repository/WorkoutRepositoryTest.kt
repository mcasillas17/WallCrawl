package wallcrawl.elopenmike.com.core.database.repository

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import wallcrawl.elopenmike.com.core.database.dao.WorkoutSessionDao
import wallcrawl.elopenmike.com.core.database.dao.WorkoutSetDao
import wallcrawl.elopenmike.com.core.database.entity.WorkoutRecommendationRecordEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.relation.WorkoutSessionWithExercisesAndSets
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput

class WorkoutRepositoryTest {
    @Test
    fun unreadableRecommendationHistoryIsAnErrorNotAnEmptySuccessfulBatch() = runTest {
        val corrupt = WorkoutRecommendationRecordEntity(
            sessionId = "session", validatorVersion = "WHOLE_PROGRAM_V2",
            durationEstimatorVersion = "DURATION_ESTIMATOR_V1", outcome = "VALID",
            reviewedPathEnabled = true, catalogVersion = null, reviewPolicyVersion = 2,
            trainingPolicyVersion = null, ledgerPolicyVersion = null, programStatePolicyVersion = null,
            adaptationState = null, weekStartEpochDay = null, timeZoneId = null,
            profileRevision = 0, contextIdentity = "context", reasonCodes = "",
            doseAccounting = "malformed", recordedAtTimestamp = 1
        )
        val repository = OfflineWorkoutRepository(
            EmptyWorkoutSessionDao(records = listOf(corrupt)), RecordingWorkoutSetDao()
        )
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.getRecommendationRecords(listOf("session")) }
        }
    }

    @Test
    fun observedRangeRetainsTheAscendingSentinelForTheConsumersNowBound() = runTest {
        val now = 10_000L
        val limit = wallcrawl.elopenmike.com.core.ai.TrainingFrequencyRecencyPolicy.MAX_SESSIONS
        val rows = (0 until limit + 10).map { index ->
            WorkoutSessionWithExercisesAndSets(
                WorkoutSessionEntity(
                    id = "session-$index", name = "Test", startedAtTimestamp = 1,
                    completedAtTimestamp = if (index < limit) now else now + index - limit + 1,
                    targetDurationMinutes = 30, actualDurationMinutes = 1,
                    status = SessionStatus.COMPLETED, focusMusclesJson = "", notes = ""
                ), emptyList()
            )
        }
        val repository = OfflineWorkoutRepository(EmptyWorkoutSessionDao(rows.reversed()), RecordingWorkoutSetDao())
        val probe = repository.observeCompletedSessionProbeInRange(1, now + 100).first()
        assertThat(probe).hasSize(limit + 1)
        assertThat(probe.last().completedAtTimestamp).isEqualTo(now + 1)
        assertThat(repository.getCompletedSessionsInRange(1, now + 1)).hasSize(limit)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.getCompletedSessionsInRange(1, now + 2) }
        }
    }

    private lateinit var setDao: RecordingWorkoutSetDao
    private lateinit var repository: OfflineWorkoutRepository

    @Before
    fun setUp() {
        setDao = RecordingWorkoutSetDao()
        repository = OfflineWorkoutRepository(
            sessionDao = EmptyWorkoutSessionDao(),
            setDao = setDao
        )
    }

    @Test
    fun logSetCompletion_completedSetWithoutPositiveReps_isRejectedBeforePersistence() = runTest {
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(reps = 0)
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_negativeOrNonFiniteWeight_isRejectedBeforePersistence() = runTest {
        listOf(-0.1, Double.NaN, Double.POSITIVE_INFINITY).forEach { invalidWeight ->
            assertIllegalArgument {
                repository.logSetCompletion(
                    setId = "set-id",
                    performance = SetPerformanceInput(
                        reps = 8,
                        weight = invalidWeight,
                        isCompleted = false
                    )
                )
            }
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_implausiblyLargeValuesAreRejectedBeforePersistence() = runTest {
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(reps = 1_001)
            )
        }
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(weight = 100_001.0)
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_completingWeightRepsSetWithoutAPositiveLoad_isRejectedBeforePersistence() = runTest {
        // With no fabricated default weight (Task 2), a completed weight-and-reps set
        // could otherwise silently persist with no load recorded at all. Completion must
        // require a user-entered positive load.
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(weight = null)
            )
        }
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(weight = 0.0)
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_incompletePartialEdit_isPersisted() = runTest {
        repository.logSetCompletion(
            setId = "set-id",
            performance = SetPerformanceInput(reps = null, weight = null, isCompleted = false)
        )

        assertThat(setDao.completionUpdates).containsExactly(
            SetCompletionUpdate(setId = "set-id", isCompleted = false)
        )
    }

    @Test
    fun logSetCompletion_unknownSetId_isRejected() = runTest {
        setDao.affectedRows = 0

        try {
            repository.logSetCompletion(
                setId = "missing-set",
                performance = completedWeightReps()
            )
            fail("Expected an unknown set to be rejected")
        } catch (exception: IllegalStateException) {
            assertThat(exception.message).contains("missing-set")
        }
    }

    @Test
    fun logSetCompletion_moreThanOneUpdatedRow_isRejected() = runTest {
        // The guarded update targets exactly one primary key; anything else means the
        // write did not do what the domain believes it did.
        setDao.affectedRows = 2

        try {
            repository.logSetCompletion(setId = "set-id", performance = completedWeightReps())
            fail("Expected a multi-row update to be rejected")
        } catch (exception: IllegalStateException) {
            assertThat(exception.message).contains("set-id")
        }
    }

    @Test
    fun logSetCompletion_durationRejectsRepetitionsBeforePersistence() = runTest {
        setDao.exerciseType = ExerciseType.DURATION

        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "duration-set",
                performance = SetPerformanceInput(
                    reps = 10,
                    durationSeconds = 45,
                    completedAtTimestamp = COMPLETED_AT,
                    isCompleted = true
                )
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_completedDistanceSetRequiresDistanceOrDuration() = runTest {
        setDao.exerciseType = ExerciseType.DISTANCE_DURATION

        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "distance-set",
                performance = SetPerformanceInput(
                    completedAtTimestamp = COMPLETED_AT,
                    isCompleted = true
                )
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_assistedSetPersistsAssistanceInsteadOfLoad() = runTest {
        setDao.exerciseType = ExerciseType.ASSISTED_BODYWEIGHT

        repository.logSetCompletion(
            setId = "assisted-set",
            performance = SetPerformanceInput(
                reps = 8,
                assistanceWeight = 30.0,
                completedAtTimestamp = COMPLETED_AT,
                isCompleted = true
            )
        )

        assertThat(setDao.completionUpdates.single().assistanceWeight).isEqualTo(30.0)
        assertThat(setDao.completionUpdates.single().weight).isNull()
    }

    @Test
    fun logSetCompletion_completedSet_persistsEveryTypedOutcomeFieldInOneUpdate() = runTest {
        repository.logSetCompletion(
            setId = "set-id",
            performance = completedWeightReps().copy(
                rpe = 8f,
                rir = 2,
                feltManageable = true
            )
        )

        assertThat(setDao.completionUpdates).containsExactly(
            SetCompletionUpdate(
                setId = "set-id",
                reps = 10,
                weight = 40.0,
                isCompleted = true,
                rpe = 8f,
                rir = 2,
                feltManageable = true,
                completedAtTimestamp = COMPLETED_AT
            )
        )
    }

    @Test
    fun logSetCompletion_missingEffortFeedback_staysNull() = runTest {
        repository.logSetCompletion(setId = "set-id", performance = completedWeightReps())

        val update = setDao.completionUpdates.single()
        assertThat(update.rpe).isNull()
        assertThat(update.rir).isNull()
        assertThat(update.feltManageable).isNull()
        assertThat(update.stopReason).isNull()
        assertThat(update.stoppedAtTimestamp).isNull()
    }

    @Test
    fun logSetCompletion_effortFeedbackOutsideItsScale_isRejectedBeforePersistence() = runTest {
        listOf(10.5f, -0.5f, Float.NaN).forEach { invalidRpe ->
            val message = assertIllegalArgument {
                repository.logSetCompletion(
                    setId = "set-id",
                    performance = completedWeightReps().copy(rpe = invalidRpe)
                )
            }
            assertThat(message).contains("rpe")
        }
        assertThat(
            assertIllegalArgument {
                repository.logSetCompletion(
                    setId = "set-id",
                    performance = completedWeightReps().copy(rir = 11)
                )
            }
        ).contains("rir")

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_completedSetWithoutAPositiveTimestamp_isRejectedBeforePersistence() = runTest {
        assertThat(
            assertIllegalArgument {
                repository.logSetCompletion(
                    setId = "set-id",
                    performance = completedWeightReps().copy(completedAtTimestamp = null)
                )
            }
        ).contains("completedAtTimestamp")

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_clearingCompletion_atomicallyClearsFeedbackAndTimestamps() = runTest {
        setDao.persistedCompletion = true

        repository.logSetCompletion(
            setId = "set-id",
            performance = SetPerformanceInput(reps = 10, weight = 40.0, isCompleted = false)
        )

        assertThat(setDao.completionUpdates).containsExactly(
            SetCompletionUpdate(setId = "set-id", reps = 10, weight = 40.0, isCompleted = false)
        )
    }

    @Test
    fun logSetCompletion_skippedSet_persistsTypedReasonWithoutCompletion() = runTest {
        // A stopped set records no load at all and must not be held to the completed-set
        // invariants; it stays distinguishable from a set that was never started.
        repository.logSetCompletion(
            setId = "set-id",
            performance = SetPerformanceInput(
                stopReason = SetStopReason.PAIN_STOP,
                stoppedAtTimestamp = STOPPED_AT,
                isCompleted = false
            )
        )

        assertThat(setDao.completionUpdates).containsExactly(
            SetCompletionUpdate(
                setId = "set-id",
                isCompleted = false,
                stopReason = SetStopReason.PAIN_STOP,
                stoppedAtTimestamp = STOPPED_AT
            )
        )
    }

    @Test
    fun logSetCompletion_stoppedSet_stillEnforcesTypeSpecificFields() = runTest {
        assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = SetPerformanceInput(
                    assistanceWeight = 20.0,
                    stopReason = SetStopReason.EQUIPMENT_UNAVAILABLE,
                    stoppedAtTimestamp = STOPPED_AT,
                    isCompleted = false
                )
            )
        }

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_contradictoryCompletionAndStopReason_isRejectedBeforePersistence() = runTest {
        assertThat(
            assertIllegalArgument {
                repository.logSetCompletion(
                    setId = "set-id",
                    performance = completedWeightReps().copy(
                        stopReason = SetStopReason.USER_SKIPPED,
                        stoppedAtTimestamp = STOPPED_AT
                    )
                )
            }
        ).contains("stopReason")

        assertThat(setDao.completionUpdates).isEmpty()
    }

    @Test
    fun logSetCompletion_rejectionMessages_nameFieldsWithoutEchoingEnteredValues() = runTest {
        val message = assertIllegalArgument {
            repository.logSetCompletion(
                setId = "set-id",
                performance = completedWeightReps(reps = 4_242)
            )
        }

        assertThat(message).contains("reps")
        assertThat(message).doesNotContain("4242")
        assertThat(message).doesNotContain("4,242")
    }

    @Test
    fun completeWorkout_unknownSession_isRejected() = runTest {
        try {
            repository.completeWorkout(sessionId = "missing", actualDurationMinutes = 30)
            fail("Expected an unknown session to be rejected")
        } catch (exception: wallcrawl.elopenmike.com.core.model.ProgramException) {
            assertThat(exception.failure).isEqualTo(wallcrawl.elopenmike.com.core.model.ProgramFailure.MISSING_OR_NOT_ACTIVE)
        }
    }

    @Test
    fun completeWorkout_nonPositiveDuration_isRejected() = runTest {
        assertIllegalArgument {
            repository.completeWorkout(sessionId = "session-id", actualDurationMinutes = 0)
        }
    }

    @Test
    fun addWarmupSets_insertsWarmupsBeforeWorkSetsAndRenumbersCleanly() = runTest {
        val added = repository.addWarmupSets(
            workoutExerciseId = "exercise",
            warmupSets = listOf(
                wallcrawl.elopenmike.com.core.ai.WarmupSetSpec(targetWeight = 20.0, targetReps = 6),
                wallcrawl.elopenmike.com.core.ai.WarmupSetSpec(targetWeight = 30.0, targetReps = 4)
            )
        )

        assertThat(added).isTrue()
        val stored = setDao.getSetsForExercise("exercise").sortedBy { it.setNumber }
        assertThat(stored.map { it.type }).containsExactly(
            SetType.WARMUP, SetType.WARMUP, SetType.NORMAL, SetType.NORMAL
        ).inOrder()
        assertThat(stored.map { it.setNumber }).containsExactly(1, 2, 3, 4).inOrder()
        assertThat(stored.take(2).map { it.targetWeight }).containsExactly(20.0, 30.0).inOrder()
        assertThat(stored.take(2).map { it.targetReps }).containsExactly(6, 4).inOrder()

        // Duplicate warm-up insertion is refused once warm-ups exist.
        assertThat(
            repository.addWarmupSets(
                workoutExerciseId = "exercise",
                warmupSets = listOf(wallcrawl.elopenmike.com.core.ai.WarmupSetSpec(25.0, 5))
            )
        ).isFalse()

        // Removing unlogged warm-ups restores sequential work-set numbering.
        assertThat(repository.removeUnloggedWarmupSets("exercise")).isTrue()
        val afterRemove = setDao.getSetsForExercise("exercise").sortedBy { it.setNumber }
        assertThat(afterRemove.map { it.type }).containsExactly(SetType.NORMAL, SetType.NORMAL).inOrder()
        assertThat(afterRemove.map { it.setNumber }).containsExactly(1, 2).inOrder()
    }

    @Test
    fun addWarmupSets_rejectsBlankExerciseIdOrOutOfRangeCounts() = runTest {
        assertIllegalArgument {
            repository.addWarmupSets(
                workoutExerciseId = " ",
                warmupSets = listOf(wallcrawl.elopenmike.com.core.ai.WarmupSetSpec(20.0, 6))
            )
        }
        assertIllegalArgument {
            repository.addWarmupSets(workoutExerciseId = "exercise", warmupSets = emptyList())
        }
        assertIllegalArgument {
            repository.addWarmupSets(
                workoutExerciseId = "exercise",
                warmupSets = List(3) { wallcrawl.elopenmike.com.core.ai.WarmupSetSpec(20.0, 6) }
            )
        }
    }

    private fun completedWeightReps(
        reps: Int? = 10,
        weight: Double? = 40.0
    ) = SetPerformanceInput(
        reps = reps,
        weight = weight,
        completedAtTimestamp = COMPLETED_AT,
        isCompleted = true
    )

    private suspend fun assertIllegalArgument(block: suspend () -> Unit): String {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (exception: IllegalArgumentException) {
            return exception.message.orEmpty()
        }
        error("unreachable")
    }

    private companion object {
        const val COMPLETED_AT = 1_777_777L
        const val STOPPED_AT = 1_888_888L
    }
}

private data class SetCompletionUpdate(
    val setId: String,
    val reps: Int? = null,
    val weight: Double? = null,
    val isCompleted: Boolean,
    val assistanceWeight: Double? = null,
    val durationSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val rpe: Float? = null,
    val rir: Int? = null,
    val feltManageable: Boolean? = null,
    val completedAtTimestamp: Long? = null,
    val stoppedAtTimestamp: Long? = null,
    val stopReason: SetStopReason? = null
)

private class RecordingWorkoutSetDao : WorkoutSetDao {
    override suspend fun getOutcomeConditionContext(setId: String): String? = null
    override suspend fun getOutcomeExercise(setId: String): wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity? = error("Not used")
    override suspend fun getOutcomeProfile(profileId: String): wallcrawl.elopenmike.com.core.database.entity.UserProfileEntity? = error("Not used")
    override suspend fun advanceOutcomeProfileRevision(profileId: String, expectedRevision: Long): Int = error("Not used")
    override suspend fun replaceOutcomeMarker(marker: wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity) = error("Not used")

    val completionUpdates = mutableListOf<SetCompletionUpdate>()
    var affectedRows: Int = 1
    var exerciseType: ExerciseType = ExerciseType.WEIGHT_REPS
    var persistedCompletion: Boolean = false
    private val storedSets = mutableListOf(
        WorkoutSetEntity(
            id = "work-1", workoutExerciseId = "exercise", setNumber = 1,
            exerciseType = ExerciseType.WEIGHT_REPS, targetReps = 10, completedReps = null,
            targetWeight = 40.0, completedWeight = null, isCompleted = false,
            rpe = null, rir = null, type = SetType.NORMAL
        ),
        WorkoutSetEntity(
            id = "work-2", workoutExerciseId = "exercise", setNumber = 2,
            exerciseType = ExerciseType.WEIGHT_REPS, targetReps = 10, completedReps = null,
            targetWeight = 40.0, completedWeight = null, isCompleted = false,
            rpe = null, rir = null, type = SetType.NORMAL
        )
    )

    override suspend fun insertSets(sets: List<WorkoutSetEntity>) {
        sets.forEach { incoming ->
            storedSets.removeAll { it.id == incoming.id }
            storedSets += incoming
        }
    }
    override suspend fun insertOrUpdateSet(set: WorkoutSetEntity) = Unit
    override suspend fun getSetById(setId: String): WorkoutSetEntity? = WorkoutSetEntity(
        id = setId,
        workoutExerciseId = "exercise",
        setNumber = 1,
        exerciseType = exerciseType,
        targetReps = 10,
        completedReps = null,
        targetWeight = 20.0,
        completedWeight = null,
        isCompleted = persistedCompletion,
        rpe = null,
        rir = null,
        type = SetType.NORMAL
    )

    override suspend fun updateSetOutcome(
        setId: String,
        reps: Int?,
        weight: Double?,
        assistanceWeight: Double?,
        durationSeconds: Int?,
        distanceMeters: Double?,
        rpe: Float?,
        rir: Int?,
        feltManageable: Boolean?,
        completedAtTimestamp: Long?,
        stoppedAtTimestamp: Long?,
        stopReason: SetStopReason?,
        isCompleted: Boolean,
        requiredStatus: SessionStatus
    ): Int {
        completionUpdates += SetCompletionUpdate(
            setId = setId,
            reps = reps,
            weight = weight,
            isCompleted = isCompleted,
            assistanceWeight = assistanceWeight,
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters,
            rpe = rpe,
            rir = rir,
            feltManageable = feltManageable,
            completedAtTimestamp = completedAtTimestamp,
            stoppedAtTimestamp = stoppedAtTimestamp,
            stopReason = stopReason
        )
        return affectedRows
    }

    override suspend fun getSetsForExercise(workoutExerciseId: String): List<WorkoutSetEntity> =
        storedSets.filter { it.workoutExerciseId == workoutExerciseId }.sortedBy { it.setNumber }

    override suspend fun getActiveExerciseById(
        workoutExerciseId: String,
        requiredStatus: SessionStatus
    ): wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity? =
        if (workoutExerciseId == "exercise") {
            wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity(
                id = "exercise", sessionId = "session", exerciseId = "barbell-bench-press",
                orderIndex = 0, exerciseType = exerciseType, targetSets = 2,
                targetRepMin = 8, targetRepMax = 10, targetWeight = 40.0,
                restSeconds = 90, notes = ""
            )
        } else null

    override suspend fun updateSetNumber(setId: String, setNumber: Int): Int {
        val index = storedSets.indexOfFirst { it.id == setId }
        if (index < 0) return 0
        storedSets[index] = storedSets[index].copy(setNumber = setNumber)
        return 1
    }

    override suspend fun deleteSetsByIds(setIds: List<String>): Int {
        val before = storedSets.size
        storedSets.removeAll { it.id in setIds }
        return before - storedSets.size
    }
}

private class EmptyWorkoutSessionDao(
    private val rangeRows: List<WorkoutSessionWithExercisesAndSets> = emptyList(),
    private val records: List<WorkoutRecommendationRecordEntity> = emptyList()
) : WorkoutSessionDao {
    override suspend fun updateWorkoutExercise(exercise: wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity) = Unit
    override suspend fun deleteSetsByIds(setIds: List<String>): Int = 0
    override suspend fun shiftExerciseOrderIndicesAfter(sessionId: String, afterOrderIndex: Int) = Unit
    override suspend fun shiftSetNumbersFrom(workoutExerciseId: String, fromSetNumber: Int) = Unit
    override suspend fun selectLatestWorkingSets(exerciseIds: List<String>, asOf: Long):
        List<wallcrawl.elopenmike.com.core.database.dao.WorkingSetRow> = emptyList()
    override suspend fun updateSessionNotesIfActive(sessionId: String, notes: String, requiredStatus: SessionStatus): Int = 0
    override suspend fun updateExerciseNotesIfActive(workoutExerciseId: String, notes: String, requiredStatus: SessionStatus): Int = 0
    override suspend fun conditionOutcomeProbe(exerciseIds: List<String>, start: Long, limit: Int): List<wallcrawl.elopenmike.com.core.database.dao.ConditionOutcomeRow> = error("Not used")
    override fun observeConditionPendingProbe(profileId: String, limit: Int) = kotlinx.coroutines.flow.flow {
        emit(conditionPendingProbe(profileId, limit))
    }

    override suspend fun conditionPendingProbe(profileId: String, limit: Int): List<wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity> = error("Not used")

    override suspend fun selectCitedPerformanceIds(sessionId: String, sourceIds: List<String>, sourceExercisePairs: List<String>):
        List<wallcrawl.elopenmike.com.core.database.dao.PreviousPerformanceIds> =
        error("This fake does not model cited performance.")
    override suspend fun selectHistoricalExercises(exerciseIds: List<String>):
        List<wallcrawl.elopenmike.com.core.database.dao.HistoricalExerciseRow> =
        error("This fake does not model exercise projections.")
    override suspend fun selectHistoricalSetCounts(exerciseIds: List<String>):
        List<wallcrawl.elopenmike.com.core.database.dao.HistoricalSetCount> =
        error("This fake does not model eligible set counts.")
    override suspend fun selectEligibleHistoricalSets(exerciseIds: List<String>): List<WorkoutSetEntity> =
        error("This fake does not model previous performance sets.")
    override suspend fun selectAnalyticsRangeSize(startEpochMillis: Long, endEpochMillisExclusive: Long):
        wallcrawl.elopenmike.com.core.database.dao.AnalyticsRangeSize = error("This fake does not model analytics.")
    override suspend fun selectAnalyticsComparableSetIds(
        startEpochMillis: Long, endEpochMillisExclusive: Long, exerciseId: String
    ): List<String> = error("This fake does not model analytics.")
    override suspend fun selectAnalyticsRecommendationRecords(
        startEpochMillis: Long, endEpochMillisExclusive: Long, exerciseId: String
    ): List<WorkoutRecommendationRecordEntity> = error("This fake does not model analytics.")
    override suspend fun selectAnalyticsExerciseIds(limit: Int): List<String> =
        error("This fake does not model analytics.")
    override suspend fun selectChartExerciseIds(asOf: Long): List<String> =
        error("This fake does not model chart history.")
    override suspend fun selectChartSessionIds(exerciseId: String, asOf: Long): List<String> =
        error("This fake does not model chart history.")
    override suspend fun selectChartWorkingSets(exerciseId: String, sessionIds: List<String>, asOf: Long):
        List<wallcrawl.elopenmike.com.core.database.dao.ChartWorkingSet> = error("This fake does not model chart history.")
    override suspend fun selectPreviousPerformanceIds(sessionId: String):
        List<wallcrawl.elopenmike.com.core.database.dao.PreviousPerformanceIds> =
        error("This fake does not model previous performance.")
    override suspend fun selectHistoryPage(limit: Int, offset: Long): List<wallcrawl.elopenmike.com.core.model.WorkoutHistoryEntry> =
        error("This fake does not model paged history.")
    override suspend fun selectHistorySizes(sessionIds: List<String>):
        List<wallcrawl.elopenmike.com.core.database.dao.HistorySessionSize> =
        emptyList()
    override suspend fun selectHistorySessions(sessionIds: List<String>): List<WorkoutSessionWithExercisesAndSets> =
        emptyList()
    override suspend fun selectPersonalRecordBaselines(sessionId: String):
        List<wallcrawl.elopenmike.com.core.database.dao.PersonalRecordBaselineRow> =
        error("This fake does not model record aggregation.")

    override suspend fun getRecentSessions(limit: Int): List<WorkoutSessionWithExercisesAndSets> =
        rangeRows.sortedWith(compareByDescending<WorkoutSessionWithExercisesAndSets> { it.session.startedAtTimestamp }
            .thenBy { it.session.id }).take(limit)
    override suspend fun getRecommendationRecords(sessionIds: List<String>): List<WorkoutRecommendationRecordEntity> =
        records.filter { it.sessionId in sessionIds }
    override suspend fun getDeloadPreferences(profileId: String): wallcrawl.elopenmike.com.core.database.entity.DeloadPreferencesEntity? = null
    override suspend fun upsertDeloadPreferences(preferences: wallcrawl.elopenmike.com.core.database.entity.DeloadPreferencesEntity) = Unit
    override suspend fun getCompletedTimestamps(status: SessionStatus): List<Long> = emptyList()
    override suspend fun selectCompletedSessionsInRange(
        startEpochMillis: Long, endEpochMillisExclusive: Long, status: SessionStatus, limit: Int
    ): List<WorkoutSessionWithExercisesAndSets> = rangeRows.filter {
        it.session.completedAtTimestamp?.let { time -> time >= startEpochMillis && time < endEpochMillisExclusive } == true
    }.sortedWith(compareBy<WorkoutSessionWithExercisesAndSets> { it.session.completedAtTimestamp }
        .thenBy { it.session.id }).take(limit)
    override fun observeCompletedSessionsInRange(startEpochMillis: Long, endEpochMillisExclusive: Long, limit: Int):
        Flow<List<WorkoutSessionWithExercisesAndSets>> = kotlinx.coroutines.flow.flow {
            emit(selectCompletedSessionsInRange(startEpochMillis, endEpochMillisExclusive, SessionStatus.COMPLETED, limit))
        }
    override fun observeSessionWithDetails(
        sessionId: String
    ): Flow<WorkoutSessionWithExercisesAndSets?> = flowOf(null)

    override suspend fun getSessionWithDetails(
        sessionId: String
    ): WorkoutSessionWithExercisesAndSets? = null

    override fun observeActiveSession(
        status: SessionStatus
    ): Flow<WorkoutSessionWithExercisesAndSets?> = flowOf(null)

    override suspend fun getActiveSession(
        status: SessionStatus
    ): WorkoutSessionWithExercisesAndSets? = null

    override fun observeRecentCompletedSessions(
        limit: Int,
        status: SessionStatus
    ): Flow<List<WorkoutSessionWithExercisesAndSets>> = flowOf(emptyList())

    override fun observeCompletedSessionCount(status: SessionStatus): Flow<Int> = flowOf(0)

    override fun observeCompletedSessionCountInRange(
        startTimestamp: Long,
        endTimestampExclusive: Long,
        status: SessionStatus
    ): Flow<Int> = flowOf(0)

    override suspend fun getProfileRevision(profileId: String): Long? = null

    override suspend fun getRecentCompletedSessions(
        limit: Int,
        status: SessionStatus
    ): List<WorkoutSessionWithExercisesAndSets> = emptyList()

    override fun observeAllSessions(): Flow<List<WorkoutSessionWithExercisesAndSets>> =
        flowOf(emptyList())

    override suspend fun getLifecycleSessionStatus(sessionId: String): String? = null
    override suspend fun getProgramEnrollment(profileId: String): wallcrawl.elopenmike.com.core.database.entity.ProgramEnrollmentEntity? = null
    override suspend fun getProgramAssociation(sessionId: String): wallcrawl.elopenmike.com.core.database.entity.ProgramSessionAssociationEntity? = null
    override suspend fun hasUnboundProgramRecommendations(): Boolean = false
    override suspend fun selectProgramSlots(programId: String): List<wallcrawl.elopenmike.com.core.database.dao.ProgramSlotRow> = emptyList()
    override suspend fun programIdExists(programId: String): Boolean = false
    override suspend fun getProgramProfile(profileId: String): wallcrawl.elopenmike.com.core.database.entity.UserProfileEntity? = null
    override suspend fun hasProgramActiveWorkout(): Boolean = false
    override suspend fun upsertProgramEnrollment(enrollment: wallcrawl.elopenmike.com.core.database.entity.ProgramEnrollmentEntity) = Unit
    override suspend fun insertProgramAssociation(association: wallcrawl.elopenmike.com.core.database.entity.ProgramSessionAssociationEntity) = Unit
    override suspend fun updateSessionRow(session: WorkoutSessionEntity) = Unit
    override suspend fun completeSessionRow(sessionId: String, completedStatus: SessionStatus, requiredStatus: SessionStatus, completedAt: Long, actualDuration: Int): Int = 0
    override suspend fun deleteActiveSessionRow(sessionId: String, requiredStatus: SessionStatus): Int = 0

    override suspend fun insertSession(session: WorkoutSessionEntity) = Unit
    override suspend fun insertWorkoutExercises(
        exercises: List<wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity>
    ) = Unit

    override suspend fun insertWorkoutSets(sets: List<WorkoutSetEntity>) = Unit

    override suspend fun insertRecommendationRecord(
        record: WorkoutRecommendationRecordEntity
    ) = Unit

    override suspend fun getRecommendationRecord(
        sessionId: String
    ): WorkoutRecommendationRecordEntity? = null
    override suspend fun updateSession(session: WorkoutSessionEntity) = Unit

    override suspend fun completeSessionIfActive(
        sessionId: String,
        completedStatus: SessionStatus,
        requiredStatus: SessionStatus,
        completedAt: Long,
        actualDuration: Int
    ): Int = 0

    override suspend fun deleteActiveSession(
        sessionId: String,
        requiredStatus: SessionStatus
    ): Int = 0
}
