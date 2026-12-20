package wallcrawl.elopenmike.com.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import wallcrawl.elopenmike.com.core.ai.MultiWeekProgramPolicy
import wallcrawl.elopenmike.com.core.database.repository.*
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.database.entity.UserProfileEntity
import wallcrawl.elopenmike.com.core.database.entity.DeloadPreferencesEntity
import wallcrawl.elopenmike.com.core.database.repository.toDeloadPreferences
import wallcrawl.elopenmike.com.core.database.repository.toEntity
import wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus
import wallcrawl.elopenmike.com.core.model.DeloadPreferences
import wallcrawl.elopenmike.com.core.ai.DeloadOfferPolicy
import wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutRecommendationRecordEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateExerciseEntity
import wallcrawl.elopenmike.com.core.database.relation.WorkoutSessionWithExercisesAndSets
import wallcrawl.elopenmike.com.core.database.relation.toWorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.progress.ProgressCalculator
import wallcrawl.elopenmike.com.core.database.relation.WorkoutTemplateWithExercises
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetStopReason
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE id = :id LIMIT 1")
    fun observeProfile(id: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfile(id: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: UserProfileEntity)

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = 'IN_PROGRESS'")
    suspend fun activeWorkoutCount(): Int

    @Transaction
    suspend fun insertOrUpdateWithNextRevision(profile: UserProfileEntity): UserProfileEntity {
        val previous = getProfile(profile.id)
        if (previous != null) {
            check(previous.trainingConstraintsJson == profile.trainingConstraintsJson ||
                decodeTrainingConstraints(previous.trainingConstraintsJson).second == null) {
                "Unresolved training constraints require review before replacement."
            }
            check((previous.activeConditionsJson == profile.activeConditionsJson &&
                previous.reportedConditionsJson == profile.reportedConditionsJson) || activeWorkoutCount() == 0) {
                "Active conditions cannot change during a workout."
            }
        }
        check(previous == null || previous.revision < Long.MAX_VALUE) { "Profile revision is exhausted." }
        val nextRevision = (previous?.revision ?: -1L) + 1L
        return profile.copy(revision = nextRevision).also { revisedProfile ->
            insertOrUpdate(revisedProfile)
        }
    }
}

@Dao
interface WorkoutSessionDao : CompletedWorkoutHistoryDao, WorkoutHistoryDao, ConditionHistoryDao {
    @Transaction
    suspend fun readWorkoutSummary(sessionId: String, calculator: ProgressCalculator): WorkoutSummary? {
        val session = getBoundedHistorySessions(listOf(sessionId)).singleOrNull()?.toWorkoutSession()
            ?: return null
        if (session.status != SessionStatus.COMPLETED) return null
        validateProgramBinding(getRecommendationRecord(sessionId), getProgramAssociation(sessionId))
        return calculator.summarize(session, getPersonalRecordBaselines(sessionId))
    }

    @Transaction
    suspend fun completeWorkoutAndReadSummary(
        sessionId: String, completedAt: Long, actualDuration: Int, calculator: ProgressCalculator
    ): WorkoutSummary {
        readWorkoutSummary(sessionId, calculator)?.let { return it }
        if (!isLifecycleSessionActive(sessionId)) {
            throw ProgramException(ProgramFailure.MISSING_OR_NOT_ACTIVE)
        }
        check(completeSessionIfActive(sessionId, completedAt = completedAt, actualDuration = actualDuration) == 1) {
            "Workout session '$sessionId' was not found or is not in progress."
        }
        return checkNotNull(readWorkoutSummary(sessionId, calculator)) {
            "Completed workout session '$sessionId' could not be read back."
        }
    }

    @Query("SELECT status FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getLifecycleSessionStatus(sessionId: String): String?

    suspend fun isLifecycleSessionActive(sessionId: String): Boolean {
        val status = getLifecycleSessionStatus(sessionId) ?: return false
        if (SessionStatus.entries.none { it.name == status }) throw ProgramException(ProgramFailure.INVALID_PROGRESS)
        return status == SessionStatus.IN_PROGRESS.name
    }

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSessionWithDetails(sessionId: String): Flow<WorkoutSessionWithExercisesAndSets?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionWithDetails(sessionId: String): WorkoutSessionWithExercisesAndSets?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :status ORDER BY startedAtTimestamp DESC LIMIT 1")
    fun observeActiveSession(status: SessionStatus = SessionStatus.IN_PROGRESS): Flow<WorkoutSessionWithExercisesAndSets?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :status ORDER BY startedAtTimestamp DESC LIMIT 1")
    suspend fun getActiveSession(status: SessionStatus = SessionStatus.IN_PROGRESS): WorkoutSessionWithExercisesAndSets?

    @Query("SELECT revision FROM user_profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileRevision(profileId: String): Long?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :status ORDER BY completedAtTimestamp DESC LIMIT :limit")
    fun observeRecentCompletedSessions(
        limit: Int,
        status: SessionStatus = SessionStatus.COMPLETED
    ): Flow<List<WorkoutSessionWithExercisesAndSets>>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = :status AND $COUNTS_AS_TRAINING_SESSION")
    fun observeCompletedSessionCount(
        status: SessionStatus = SessionStatus.COMPLETED
    ): Flow<Int>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = :status AND completedAtTimestamp >= :startTimestamp AND completedAtTimestamp < :endTimestampExclusive AND $COUNTS_AS_TRAINING_SESSION")
    fun observeCompletedSessionCountInRange(
        startTimestamp: Long,
        endTimestampExclusive: Long,
        status: SessionStatus = SessionStatus.COMPLETED
    ): Flow<Int>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = :status ORDER BY completedAtTimestamp DESC LIMIT :limit")
    suspend fun getRecentCompletedSessions(
        limit: Int,
        status: SessionStatus = SessionStatus.COMPLETED
    ): List<WorkoutSessionWithExercisesAndSets>

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY startedAtTimestamp DESC, id ASC LIMIT :limit")
    suspend fun getRecentSessions(limit: Int): List<WorkoutSessionWithExercisesAndSets>

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY startedAtTimestamp DESC")
    fun observeAllSessions(): Flow<List<WorkoutSessionWithExercisesAndSets>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: WorkoutSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercises(exercises: List<WorkoutExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutSets(sets: List<WorkoutSetEntity>)

    @Transaction
    suspend fun insertWorkout(
        session: WorkoutSessionEntity,
        exercises: List<WorkoutExerciseEntity>,
        sets: List<WorkoutSetEntity>
    ) {
        insertSession(session)
        insertWorkoutExercises(exercises)
        insertWorkoutSets(sets)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecommendationRecord(record: WorkoutRecommendationRecordEntity)

    @Query("SELECT * FROM workout_recommendation_records WHERE sessionId = :sessionId")
    suspend fun getRecommendationRecord(sessionId: String): WorkoutRecommendationRecordEntity?

    @Query("SELECT * FROM workout_recommendation_records WHERE sessionId IN (:sessionIds) ORDER BY sessionId ASC")
    suspend fun getRecommendationRecords(sessionIds: List<String>): List<WorkoutRecommendationRecordEntity>

    @Query("SELECT * FROM deload_preferences WHERE profileId = :profileId")
    suspend fun getDeloadPreferences(profileId: String): DeloadPreferencesEntity?

    @Upsert
    suspend fun upsertDeloadPreferences(preferences: DeloadPreferencesEntity)

    /**
     * Starts a workout, or changes nothing at all.
     *
     * [recommendation] is written here rather than afterwards so a started session and the
     * provenance of the plan it came from land together. Anything that refuses the start —
     * a profile edited underneath it, an already-active session, or a failed insert — leaves
     * neither a session nor a record, so there is never a partial active session and never a
     * session whose recommendation evidence was silently lost.
     */
    @Transaction
    suspend fun insertWorkoutUnlessActive(
        session: WorkoutSessionEntity,
        exercises: List<WorkoutExerciseEntity>,
        sets: List<WorkoutSetEntity>,
        expectedProfileId: String,
        expectedProfileRevision: Long,
        recommendation: WorkoutRecommendationRecordEntity? = null,
        expectedDeloadDecisionRevision: Long? = null,
        acceptedDeloadOfferId: String? = null,
        expectedProgramHeader: ProgramHeader? = null,
        programSession: ProgramSessionSnapshot? = null,
        conditionCheck: (suspend WorkoutSessionDao.(UserProfile) -> SessionConditionContext?)? = null
    ): WorkoutSessionWithExercisesAndSets {
        if (getProfileRevision(expectedProfileId) != expectedProfileRevision) {
            throw ConditionStartRefused("stale-profile")
        }
        val existingActiveSession = getActiveSession()
        if (existingActiveSession != null) return existingActiveSession
        check(getProgramProfile(expectedProfileId)?.trainingConstraintsJson
            ?.let { decodeTrainingConstraints(it).second == null } == true) {
            "Unresolved training constraints prevent a new workout."
        }
        val profile = getProgramProfile(expectedProfileId)?.toUserProfile()
            ?: throw ConditionStartRefused("missing-profile")
        val pending = conditionPendingProbe(expectedProfileId, 1)
        if (pending.isNotEmpty()) throw ConditionStartRefused(pending.map {
            ConditionViolation("pending-reassessment", setOf(it.conditionId), setOf(it.exerciseId))
        })
        if (!profile.demandRestrictions.recognizesReports) throw ConditionStartRefused("legacy-condition-report")
        if (conditionCheck == null && (profile.activeConditions.isNotEmpty() || profile.demandRestrictions.active ||
                session.conditionContextJson != null || exercises.any { it.purpose == PrescriptionPurpose.SUPPORTIVE.name })) {
            throw ConditionStartRefused("missing-condition-context", profile.activeConditions.map { it.conditionId }.toSet())
        }
        val checkedContext = conditionCheck?.invoke(this, profile)
        if (profile.activeConditions.isNotEmpty() && checkedContext == null ||
            checkedContext != null && checkedContext.selectedConditions != profile.activeConditions ||
            exercises.any { it.purpose == PrescriptionPurpose.SUPPORTIVE.name } && profile.activeConditions.isEmpty()) {
            throw ConditionStartRefused("missing-condition-context")
        }
        if (session.origin == WorkoutOrigin.PLANNER && (checkedContext != null || profile.demandRestrictions.active) && recommendation == null)
            throw ConditionStartRefused("missing-condition-context")
        val checkedSession = session.copy(conditionContextJson = checkedContext?.let(ConditionContextCodec::encodeSession))
        val contextDigest = checkedContext?.canonicalDigest
        require(recommendation?.conditionContextDigest == null || recommendation.conditionContextDigest == contextDigest) {
            "Recommendation condition context does not match the frozen session."
        }
        require(recommendation == null || (recommendation.conditionContextDigest == null) == (contextDigest == null)) {
            "Recommendation and session must agree on condition context."
        }

        val header = if (session.origin == WorkoutOrigin.PLANNER) readProgramHeader(expectedProfileId) else null
        if (header != null && expectedProgramHeader != header &&
            (expectedProgramHeader != null || header.programId != null)) {
            throw ProgramException(ProgramFailure.STALE_STATE)
        }
        val association = programSession?.let { ProgramAssociation(session.id, expectedProfileId, it) }
        require((recommendation?.programAssociationDigest != null) == (association != null)) {
            "Program membership requires a bound recommendation and association."
        }
        val enrollmentUpdate = association?.let {
            require(session.status == SessionStatus.IN_PROGRESS && session.origin == WorkoutOrigin.PLANNER)
            require(recommendation?.programAssociationDigest == MultiWeekProgramPolicy.associationDigest(it))
            val enrollment = getProgramEnrollment(expectedProfileId)?.toProgramEnrollment()
                ?: throw ProgramException(ProgramFailure.STALE_STATE)
            val slots = getProgramSlots(enrollment.programId).map { row -> row.toSlot() }
            val progress = MultiWeekProgramPolicy.reconstruct(enrollment, slots)
            val expectedSnapshot = MultiWeekProgramPolicy.snapshot(enrollment,
                progress.nextPosition ?: throw ProgramException(ProgramFailure.INVALID_ACTION))
            if (it.snapshot != expectedSnapshot) throw ProgramException(ProgramFailure.STALE_STATE)
            MultiWeekProgramPolicy.transition(getProgramProfile(expectedProfileId)?.toUserProfile(), enrollment, slots,
                ProgramAction.START_SESSION, ProgramExpectation(expectedProfileId, expectedProfileRevision, enrollment.programId, enrollment.revision),
                session.startedAtTimestamp)
        }

        // Null is legacy revision zero, never permission to skip the freshness check.
        // Manual templates have no recommendation and neither read nor consume a choice.
        val preferences = if (recommendation != null) {
            (getDeloadPreferences(expectedProfileId)?.toDeloadPreferences()
                ?: DeloadPreferences(expectedProfileId)).also {
                check(it.revision == (expectedDeloadDecisionRevision ?: 0L)) {
                    "The deload decision changed while the workout was being started."
                }
                check(DeloadOfferPolicy.accepted(it)?.offer?.id == acceptedDeloadOfferId) {
                    "The accepted deload offer does not match the recommendation."
                }
            }
        } else null

        insertWorkout(checkedSession, exercises, sets)
        recommendation?.let { record ->
            check(record.sessionId == session.id) {
                "A recommendation record must belong to the session it is written with."
            }
            insertRecommendationRecord(record)
        }
        association?.let { insertProgramAssociation(it.toEntity()) }
        enrollmentUpdate?.let { upsertProgramEnrollment(it.toEntity()) }
        preferences?.let { current ->
            DeloadOfferPolicy.accepted(current)?.let { accepted ->
                check(current.revision < Long.MAX_VALUE) { "Deload revision is exhausted." }
                upsertDeloadPreferences(current.copy(
                    revision = current.revision + 1,
                    choice = accepted.copy(status = DeloadChoiceStatus.CONSUMED,
                        decidedAtEpochMillis = session.startedAtTimestamp, sessionId = session.id)
                ).toEntity())
            }
        }
        return checkNotNull(getSessionWithDetails(session.id)) {
            "Inserted workout session '${session.id}' could not be read back."
        }
    }

    @Update
    suspend fun updateSessionRow(session: WorkoutSessionEntity)

    @Transaction
    suspend fun updateSession(session: WorkoutSessionEntity) {
        require(getProgramAssociation(session.id) == null && getRecommendationRecord(session.id)?.programAssociationDigest == null) {
            "Program sessions must use the atomic lifecycle operations."
        }
        updateSessionRow(session)
    }

    @Query("UPDATE workout_sessions SET notes = :notes WHERE id = :sessionId AND status = :requiredStatus")
    suspend fun updateSessionNotesIfActive(
        sessionId: String,
        notes: String,
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS
    ): Int

    @Query(
        """
        UPDATE workout_exercises
        SET notes = :notes
        WHERE id = :workoutExerciseId
          AND EXISTS (
              SELECT 1
              FROM workout_sessions
              WHERE workout_sessions.id = workout_exercises.sessionId
                AND workout_sessions.status = :requiredStatus
          )
        """
    )
    suspend fun updateExerciseNotesIfActive(
        workoutExerciseId: String,
        notes: String,
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS
    ): Int

    @Query("UPDATE workout_sessions SET status = :completedStatus, completedAtTimestamp = :completedAt, actualDurationMinutes = :actualDuration WHERE id = :sessionId AND status = :requiredStatus")
    suspend fun completeSessionRow(
        sessionId: String, completedStatus: SessionStatus, requiredStatus: SessionStatus,
        completedAt: Long, actualDuration: Int
    ): Int

    @Transaction
    suspend fun completeSessionIfActive(
        sessionId: String,
        completedStatus: SessionStatus = SessionStatus.COMPLETED,
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS,
        completedAt: Long = System.currentTimeMillis(),
        actualDuration: Int
    ): Int {
        require(completedStatus == SessionStatus.COMPLETED && requiredStatus == SessionStatus.IN_PROGRESS)
        if (!isLifecycleSessionActive(sessionId)) return 0
        transitionAssociatedSession(sessionId, true, completedAt)
        return completeSessionRow(sessionId, completedStatus, requiredStatus, completedAt, actualDuration)
    }

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId AND status = :requiredStatus")
    suspend fun deleteActiveSessionRow(sessionId: String, requiredStatus: SessionStatus): Int

    @Transaction
    suspend fun deleteActiveSession(
        sessionId: String,
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS
    ): Int {
        require(requiredStatus == SessionStatus.IN_PROGRESS)
        if (!isLifecycleSessionActive(sessionId)) return 0
        transitionAssociatedSession(sessionId, false, System.currentTimeMillis())
        return deleteActiveSessionRow(sessionId, requiredStatus)
    }

    suspend fun transitionAssociatedSession(sessionId: String, finish: Boolean, at: Long) {
        val association = getProgramAssociation(sessionId)
        validateProgramBinding(getRecommendationRecord(sessionId), association)
        association ?: return
        val row = getProgramEnrollment(association.profileId) ?: throw ProgramException(ProgramFailure.INVALID_IDENTITY)
        row.validateRaw()
        if (row.programId != association.programId || row.profileId != association.profileId ||
            row.status != ProgramStatus.ACTIVE.name || association.enrollmentRevision != row.revision - 1) {
            throw ProgramException(ProgramFailure.INVALID_PROGRESS)
        }
        val profile = getProgramProfile(row.profileId)?.toUserProfile()
        val expected = ProgramExpectation(row.profileId, profile?.revision ?: 0, row.programId, row.revision)
        if (!row.supported() || !association.supported()) {
            if (finish) throw ProgramException(ProgramFailure.UNSUPPORTED_POLICY)
            MultiWeekProgramPolicy.checkExpected(profile, row.header(), expected)
            val active = validateOpaqueProgramSlots(row.profileId, row.programId).filter { it.sessionStatus == SessionStatus.IN_PROGRESS.name }
            if (active.singleOrNull()?.association?.sessionId != sessionId) throw ProgramException(ProgramFailure.INVALID_PROGRESS)
            if (at !in 0..4_102_444_800_000L) throw ProgramException(ProgramFailure.INVALID_IDENTITY)
            upsertProgramEnrollment(row.copy(revision = MultiWeekProgramPolicy.nextRevision(row.revision), updatedAtTimestamp = at))
        } else {
            val update = MultiWeekProgramPolicy.transition(profile, row.toProgramEnrollment(),
                getProgramSlots(row.programId).map { it.toSlot() },
                if (finish) ProgramAction.FINISH_SESSION else ProgramAction.CANCEL_SESSION, expected, at, sessionId = sessionId)
            upsertProgramEnrollment(update.toEntity())
        }
    }

    @Update
    suspend fun updateWorkoutExercise(exercise: WorkoutExerciseEntity)

    @Query("DELETE FROM workout_sets WHERE id IN (:setIds)")
    suspend fun deleteSetsByIds(setIds: List<String>): Int

    @Query("UPDATE workout_exercises SET orderIndex = orderIndex + 1 WHERE sessionId = :sessionId AND orderIndex > :afterOrderIndex")
    suspend fun shiftExerciseOrderIndicesAfter(sessionId: String, afterOrderIndex: Int)

    @Query("UPDATE workout_sets SET setNumber = setNumber + 1 WHERE workoutExerciseId = :workoutExerciseId AND setNumber >= :fromSetNumber")
    suspend fun shiftSetNumbersFrom(workoutExerciseId: String, fromSetNumber: Int)

    /**
     * Atomically applies a validated in-session exercise substitution to ONLY open sets.
     *
     * When zero sets on the target exercise have been resolved, the row is replaced in place
     * while preserving original planned identity and targets in `substitutionJson`. When one
     * or more sets have already been completed or stopped, those resolved sets remain untouched
     * on the original row and a new exercise row is inserted immediately after it holding only
     * the replacement open sets.
     */
    @Transaction
    suspend fun substituteExerciseInSession(
        sessionId: String,
        workoutExerciseId: String,
        expectedOpenSetIds: List<String>,
        expectedProfileId: String,
        expectedProfileRevision: Long,
        substituteExerciseId: String,
        substitutePrescription: ExercisePrescription,
        substituteNotes: String,
        reasonCodes: List<String>,
        substitutedAtTimestamp: Long
    ): SubstitutionApplyResult {
        if (getProfileRevision(expectedProfileId) != expectedProfileRevision) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Profile revision changed before applying substitution."
            )
        }
        val sessionRow = getSessionWithDetails(sessionId)
            ?: throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' was not found."
            )
        if (sessionRow.session.status != SessionStatus.IN_PROGRESS) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' is no longer in progress."
            )
        }
        val session = sessionRow.toWorkoutSession()
        val targetIndex = session.exercises.indexOfFirst { it.id == workoutExerciseId }
        if (targetIndex < 0) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout exercise '$workoutExerciseId' was not found in session '$sessionId'."
            )
        }
        val existing = session.exercises[targetIndex]
        if (existing.prescription.purpose != PrescriptionPurpose.ORDINARY || existing.isLegacyMobility) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION,
                "Only ordinary training exercises can be substituted in-session."
            )
        }
        val currentOpenSets = existing.sets.filter { !it.isResolved }
        val currentResolvedSets = existing.sets.filter { it.isResolved }
        if (currentOpenSets.isEmpty() || currentOpenSets.map { it.id } != expectedOpenSetIds) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Open sets changed before applying substitution."
            )
        }
        if (substituteExerciseId == existing.exerciseId) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.CONFLICT,
                "Substitute exercise must differ from the current exercise."
            )
        }
        if (substitutePrescription.purpose != PrescriptionPurpose.ORDINARY) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.CONFLICT,
                "Substitute prescription must be an ordinary exercise prescription."
            )
        }
        val netTotalSets = session.totalSetsCount - currentOpenSets.size + substitutePrescription.targetSets
        if (netTotalSets > wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_TOTAL_SETS) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.LIMIT_REACHED,
                "Substituting this exercise would exceed the session set limit."
            )
        }
        val warmupOnly = currentOpenSets.all { it.type == SetType.WARMUP }
        val replacementSetType = if (warmupOnly) SetType.WARMUP else SetType.NORMAL

        val activeWorkoutExerciseId: String
        val activeExerciseIndex: Int
        if (currentResolvedSets.isEmpty()) {
            val originalPlannedId = existing.substitution?.plannedExerciseId ?: existing.exerciseId
            val originalPlannedPrescription = existing.substitution?.plannedPrescription ?: existing.prescription
            val originalReplacedId = existing.substitution?.replacedWorkoutExerciseId
            val provenance = if (substituteExerciseId == originalPlannedId && originalReplacedId == null) {
                null
            } else {
                ExerciseSubstitutionProvenance(
                    plannedExerciseId = originalPlannedId,
                    plannedPrescription = originalPlannedPrescription,
                    policyVersion = SubstitutionPolicyVersion.REVIEWED_SUBSTITUTION_V1.name,
                    reasonCodes = reasonCodes,
                    replacedWorkoutExerciseId = originalReplacedId,
                    substitutedAtTimestamp = substitutedAtTimestamp
                )
            }
            deleteSetsByIds(currentOpenSets.map { it.id })
            updateWorkoutExercise(
                WorkoutExerciseEntity(
                    id = existing.id,
                    sessionId = session.id,
                    exerciseId = substituteExerciseId,
                    orderIndex = existing.orderIndex,
                    exerciseType = substitutePrescription.exerciseType,
                    targetSets = substitutePrescription.targetSets,
                    targetRepMin = substitutePrescription.repRange?.min,
                    targetRepMax = substitutePrescription.repRange?.max,
                    targetWeight = substitutePrescription.targetWeight,
                    targetAssistanceWeight = substitutePrescription.targetAssistanceWeight,
                    targetDurationSeconds = substitutePrescription.targetDurationSeconds,
                    targetDistanceMeters = substitutePrescription.targetDistanceMeters,
                    restSeconds = substitutePrescription.restSeconds,
                    notes = substituteNotes,
                    effortMinRir = substitutePrescription.effortTarget?.minRir,
                    effortMaxRir = substitutePrescription.effortTarget?.maxRir,
                    restClass = substitutePrescription.restClass,
                    restTargetSource = substitutePrescription.restTargetSource,
                    purpose = substitutePrescription.purpose.name,
                    targetHoldSeconds = substitutePrescription.holdSeconds,
                    substitutionJson = provenance?.let(ExerciseSubstitutionCodec::encode)
                )
            )
            insertWorkoutSets(
                buildReplacementSetEntities(
                    workoutExerciseId = existing.id,
                    prescription = substitutePrescription,
                    setType = replacementSetType
                )
            )
            activeWorkoutExerciseId = existing.id
            activeExerciseIndex = targetIndex
        } else {
            if (session.exercises.size + 1 > wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_EXERCISES_PER_SESSION) {
                throw LiveWorkoutEditException(
                    LiveWorkoutEditFailure.LIMIT_REACHED,
                    "Session has reached the maximum number of exercises."
                )
            }
            deleteSetsByIds(currentOpenSets.map { it.id })
            shiftExerciseOrderIndicesAfter(session.id, existing.orderIndex)
            val newExerciseId = java.util.UUID.randomUUID().toString()
            val provenance = ExerciseSubstitutionProvenance(
                plannedExerciseId = existing.exerciseId,
                plannedPrescription = existing.prescription,
                policyVersion = SubstitutionPolicyVersion.REVIEWED_SUBSTITUTION_V1.name,
                reasonCodes = reasonCodes,
                replacedWorkoutExerciseId = existing.id,
                substitutedAtTimestamp = substitutedAtTimestamp
            )
            insertWorkoutExercises(
                listOf(
                    WorkoutExerciseEntity(
                        id = newExerciseId,
                        sessionId = session.id,
                        exerciseId = substituteExerciseId,
                        orderIndex = existing.orderIndex + 1,
                        exerciseType = substitutePrescription.exerciseType,
                        targetSets = substitutePrescription.targetSets,
                        targetRepMin = substitutePrescription.repRange?.min,
                        targetRepMax = substitutePrescription.repRange?.max,
                        targetWeight = substitutePrescription.targetWeight,
                        targetAssistanceWeight = substitutePrescription.targetAssistanceWeight,
                        targetDurationSeconds = substitutePrescription.targetDurationSeconds,
                        targetDistanceMeters = substitutePrescription.targetDistanceMeters,
                        restSeconds = substitutePrescription.restSeconds,
                        notes = substituteNotes,
                        effortMinRir = substitutePrescription.effortTarget?.minRir,
                        effortMaxRir = substitutePrescription.effortTarget?.maxRir,
                        restClass = substitutePrescription.restClass,
                        restTargetSource = substitutePrescription.restTargetSource,
                        purpose = substitutePrescription.purpose.name,
                        targetHoldSeconds = substitutePrescription.holdSeconds,
                        substitutionJson = ExerciseSubstitutionCodec.encode(provenance)
                    )
                )
            )
            insertWorkoutSets(
                buildReplacementSetEntities(
                    workoutExerciseId = newExerciseId,
                    prescription = substitutePrescription,
                    setType = replacementSetType
                )
            )
            activeWorkoutExerciseId = newExerciseId
            activeExerciseIndex = targetIndex + 1
        }
        val updated = checkNotNull(getSessionWithDetails(sessionId)) {
            "Substituted workout session '$sessionId' could not be read back."
        }.toWorkoutSession()
        return SubstitutionApplyResult(
            session = updated,
            activeWorkoutExerciseId = activeWorkoutExerciseId,
            activeExerciseIndex = activeExerciseIndex
        )
    }

    /**
     * Atomically adds a working set or quick warm-up set to an ordinary exercise in an
     * in-progress session without altering planned target sets or resolved history.
     */
    @Transaction
    suspend fun addSetToActiveExercise(
        sessionId: String,
        workoutExerciseId: String,
        setType: SetType
    ): LiveSetAddedResult {
        require(setType == SetType.NORMAL || setType == SetType.WARMUP) {
            "Live set additions support NORMAL and WARMUP set types only."
        }
        val sessionRow = getSessionWithDetails(sessionId)
            ?: throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' was not found."
            )
        if (sessionRow.session.status != SessionStatus.IN_PROGRESS) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' is no longer in progress."
            )
        }
        val session = sessionRow.toWorkoutSession()
        val exercise = session.exercises.firstOrNull { it.id == workoutExerciseId }
            ?: throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout exercise '$workoutExerciseId' was not found in session '$sessionId'."
            )
        if (exercise.prescription.purpose != PrescriptionPurpose.ORDINARY ||
            exercise.isLegacyMobility ||
            session.conditionContext != null
        ) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION,
                "Cannot add live sets to this exercise."
            )
        }
        if (exercise.sets.size >= wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_SETS_PER_EXERCISE ||
            session.totalSetsCount >= wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_TOTAL_SETS
        ) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.LIMIT_REACHED,
                "Exercise or session has reached the maximum set limit."
            )
        }
        val newSetId = java.util.UUID.randomUUID().toString()
        val prescription = exercise.prescription
        val setNumber = if (setType == SetType.WARMUP && exercise.sets.none { it.isResolved }) {
            val insertAt = exercise.sets.count { it.type == SetType.WARMUP } + 1
            shiftSetNumbersFrom(exercise.id, insertAt)
            insertAt
        } else {
            (exercise.sets.maxOfOrNull { it.setNumber } ?: 0) + 1
        }
        val newSet = WorkoutSetEntity(
            id = newSetId,
            workoutExerciseId = exercise.id,
            setNumber = setNumber,
            exerciseType = prescription.exerciseType,
            targetReps = if (setType == SetType.WARMUP) prescription.repRange?.min else prescription.repRange?.max,
            completedReps = null,
            targetWeight = if (setType == SetType.WARMUP) null else prescription.targetWeight,
            completedWeight = null,
            targetAssistanceWeight = if (setType == SetType.WARMUP) null else prescription.targetAssistanceWeight,
            completedAssistanceWeight = null,
            targetDurationSeconds = prescription.targetDurationSeconds,
            completedDurationSeconds = null,
            targetDistanceMeters = prescription.targetDistanceMeters,
            completedDistanceMeters = null,
            isCompleted = false,
            rpe = null,
            rir = null,
            type = setType
        )
        insertWorkoutSets(listOf(newSet))
        val updated = checkNotNull(getSessionWithDetails(sessionId)) {
            "Updated workout session '$sessionId' could not be read back."
        }.toWorkoutSession()
        return LiveSetAddedResult(session = updated, addedSetId = newSetId)
    }

    /**
     * Atomically appends an exercise to an active manual/template session.
     */
    @Transaction
    suspend fun appendExerciseToActiveSession(
        sessionId: String,
        exerciseId: String,
        prescription: ExercisePrescription,
        notes: String
    ): LiveExerciseAppendedResult {
        require(prescription.purpose == PrescriptionPurpose.ORDINARY) {
            "Appended exercises must have ordinary purpose."
        }
        val sessionRow = getSessionWithDetails(sessionId)
            ?: throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' was not found."
            )
        if (sessionRow.session.status != SessionStatus.IN_PROGRESS) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.STALE_SESSION,
                "Workout session '$sessionId' is no longer in progress."
            )
        }
        val session = sessionRow.toWorkoutSession()
        if (session.origin != WorkoutOrigin.CUSTOM_TEMPLATE || session.conditionContext != null) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION,
                "Exercises can only be appended in manual template sessions without active conditions."
            )
        }
        if (session.exercises.size >= wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_EXERCISES_PER_SESSION ||
            session.totalSetsCount + prescription.targetSets > wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_TOTAL_SETS
        ) {
            throw LiveWorkoutEditException(
                LiveWorkoutEditFailure.LIMIT_REACHED,
                "Session has reached the maximum exercise or set limit."
            )
        }
        val nextOrderIndex = (session.exercises.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val newExerciseId = java.util.UUID.randomUUID().toString()
        insertWorkoutExercises(
            listOf(
                WorkoutExerciseEntity(
                    id = newExerciseId,
                    sessionId = session.id,
                    exerciseId = exerciseId,
                    orderIndex = nextOrderIndex,
                    exerciseType = prescription.exerciseType,
                    targetSets = prescription.targetSets,
                    targetRepMin = prescription.repRange?.min,
                    targetRepMax = prescription.repRange?.max,
                    targetWeight = prescription.targetWeight,
                    targetAssistanceWeight = prescription.targetAssistanceWeight,
                    targetDurationSeconds = prescription.targetDurationSeconds,
                    targetDistanceMeters = prescription.targetDistanceMeters,
                    restSeconds = prescription.restSeconds,
                    notes = notes,
                    effortMinRir = prescription.effortTarget?.minRir,
                    effortMaxRir = prescription.effortTarget?.maxRir,
                    restClass = prescription.restClass,
                    restTargetSource = prescription.restTargetSource,
                    purpose = prescription.purpose.name,
                    targetHoldSeconds = prescription.holdSeconds
                )
            )
        )
        insertWorkoutSets(
            buildReplacementSetEntities(
                workoutExerciseId = newExerciseId,
                prescription = prescription,
                setType = SetType.NORMAL
            )
        )
        val updated = checkNotNull(getSessionWithDetails(sessionId)) {
            "Updated workout session '$sessionId' could not be read back."
        }.toWorkoutSession()
        val index = updated.exercises.indexOfFirst { it.id == newExerciseId }
        return LiveExerciseAppendedResult(
            session = updated,
            addedWorkoutExerciseId = newExerciseId,
            exerciseIndex = index
        )
    }

    private fun buildReplacementSetEntities(
        workoutExerciseId: String,
        prescription: ExercisePrescription,
        setType: SetType
    ): List<WorkoutSetEntity> = (1..prescription.targetSets).map { setNum ->
        WorkoutSetEntity(
            id = java.util.UUID.randomUUID().toString(),
            workoutExerciseId = workoutExerciseId,
            setNumber = setNum,
            exerciseType = prescription.exerciseType,
            targetReps = if (setType == SetType.WARMUP) prescription.repRange?.min else prescription.repRange?.max,
            completedReps = null,
            targetWeight = if (setType == SetType.WARMUP) null else prescription.targetWeight,
            completedWeight = null,
            targetAssistanceWeight = if (setType == SetType.WARMUP) null else prescription.targetAssistanceWeight,
            completedAssistanceWeight = null,
            targetDurationSeconds = prescription.targetDurationSeconds,
            completedDurationSeconds = null,
            targetDistanceMeters = prescription.targetDistanceMeters,
            completedDistanceMeters = null,
            isCompleted = false,
            rpe = null,
            rir = null,
            type = setType
        )
    }

}

@Dao
interface WorkoutExerciseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<WorkoutExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: WorkoutExerciseEntity)

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sessionId ORDER BY orderIndex ASC")
    suspend fun getExercisesForSession(sessionId: String): List<WorkoutExerciseEntity>
}

@Dao
interface WorkoutSetDao {
    @Query("SELECT w.conditionContextJson FROM workout_sessions w JOIN workout_exercises e ON e.sessionId = w.id JOIN workout_sets s ON s.workoutExerciseId = e.id WHERE s.id = :setId")
    suspend fun getOutcomeConditionContext(setId: String): String?

    @Query("SELECT e.* FROM workout_exercises e JOIN workout_sets s ON s.workoutExerciseId = e.id WHERE s.id = :setId")
    suspend fun getOutcomeExercise(setId: String): WorkoutExerciseEntity?

    @Query("SELECT * FROM user_profiles WHERE id = :profileId")
    suspend fun getOutcomeProfile(profileId: String): UserProfileEntity?

    @Query("UPDATE user_profiles SET revision = revision + 1 WHERE id = :profileId AND revision = :expectedRevision")
    suspend fun advanceOutcomeProfileRevision(profileId: String, expectedRevision: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceOutcomeMarker(marker: wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity)

    @Transaction
    suspend fun recordOutcomeAndConditionStops(setId: String, performance: SetPerformanceInput): Int {
        validateSetPerformance(performance)
        val previous = getSetById(setId) ?: return 0
        validatePerformanceForType(previous.exerciseType, performance)
        val changed = updateSetOutcome(setId, performance.reps, performance.weight, performance.assistanceWeight,
            performance.durationSeconds, performance.distanceMeters, performance.rpe, performance.rir,
            performance.feltManageable, performance.completedAtTimestamp, performance.stoppedAtTimestamp,
            performance.stopReason, performance.isCompleted)
        val newPain = performance.stopReason == SetStopReason.PAIN_STOP &&
            (previous.stopReason != SetStopReason.PAIN_STOP || previous.stoppedAtTimestamp != performance.stoppedAtTimestamp)
        if (changed != 1 || !newPain) return changed
        val encoded = getOutcomeConditionContext(setId) ?: return changed
        val context = try { ConditionContextCodec.decodeSession(encoded) } catch (error: IllegalArgumentException) {
            throw IllegalStateException("Cannot record a conditional pain stop with unreadable session context.", error)
        }
        val exercise = checkNotNull(getOutcomeExercise(setId)) { "Stopped exercise disappeared." }
        val selectedIds = context.selectedConditions.map { it.conditionId }.toSet()
        val rules = context.appliedRules.filter { it.exerciseIdentity.exerciseId == exercise.exerciseId && it.purpose.name == exercise.purpose }
        check(previous.exerciseType == exercise.exerciseType && context.policyVersion == 1 && selectedIds.isNotEmpty() && rules.map { it.reference.conditionId }.toSet() == selectedIds &&
            rules.all { it.reference.policyVersion == 1 && it.exerciseIdentity.exerciseType == exercise.exerciseType }) {
            "Cannot record a conditional pain stop without applicable frozen provenance."
        }
        val profile = checkNotNull(getOutcomeProfile(UserProfile.DEFAULT_PROFILE_ID)) { "Condition profile is missing." }
        profile.toUserProfile()
        check(profile.revision in 0 until Long.MAX_VALUE) { "Profile revision is exhausted." }
        rules.map { it.reference.conditionId }.distinct().forEach { conditionId ->
            // The transaction establishes event order, including distinct stops at equal milliseconds.
            replaceOutcomeMarker(wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity(
                profile.id, conditionId, exercise.exerciseId, java.util.UUID.randomUUID().toString(), context.canonicalDigest,
                1, requireNotNull(performance.stoppedAtTimestamp), setId))
        }
        check(advanceOutcomeProfileRevision(profile.id, profile.revision) == 1) { "Condition profile changed." }
        return changed
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateSet(set: WorkoutSetEntity)

    @Query("SELECT * FROM workout_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetById(setId: String): WorkoutSetEntity?

    /**
     * Writes one set's complete typed outcome in a single guarded statement.
     *
     * Every performance, feedback, timestamp, and stop-reason column is written together,
     * so no partial write can leave a row claiming completion without its timestamp, or
     * keep completion-only feedback after completion was cleared. The EXISTS clause keeps
     * the pre-existing rule that only a set belonging to an in-progress session can
     * change, which is what makes completed history immutable. All values are bound
     * parameters; nothing is ever interpolated into the statement.
     */
    @Query(
        """
        UPDATE workout_sets
        SET completedReps = :reps,
            completedWeight = :weight,
            completedAssistanceWeight = :assistanceWeight,
            completedDurationSeconds = :durationSeconds,
            completedDistanceMeters = :distanceMeters,
            rpe = :rpe,
            rir = :rir,
            feltManageable = :feltManageable,
            completedAtTimestamp = :completedAtTimestamp,
            stoppedAtTimestamp = :stoppedAtTimestamp,
            stopReason = :stopReason,
            isCompleted = :isCompleted
        WHERE id = :setId
          AND EXISTS (
              SELECT 1
              FROM workout_exercises
              INNER JOIN workout_sessions
                  ON workout_sessions.id = workout_exercises.sessionId
              WHERE workout_exercises.id = workout_sets.workoutExerciseId
                AND workout_sessions.status = :requiredStatus
          )
        """
    )
    suspend fun updateSetOutcome(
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
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS
    ): Int

    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId = :workoutExerciseId ORDER BY setNumber ASC")
    suspend fun getSetsForExercise(workoutExerciseId: String): List<WorkoutSetEntity>

    @Query(
        """
        SELECT e.* FROM workout_exercises e
        INNER JOIN workout_sessions s ON s.id = e.sessionId
        WHERE e.id = :workoutExerciseId AND s.status = :requiredStatus
        LIMIT 1
        """
    )
    suspend fun getActiveExerciseById(
        workoutExerciseId: String,
        requiredStatus: SessionStatus = SessionStatus.IN_PROGRESS
    ): WorkoutExerciseEntity?

    @Query("UPDATE workout_sets SET setNumber = :setNumber WHERE id = :setId")
    suspend fun updateSetNumber(setId: String, setNumber: Int): Int

    @Query("DELETE FROM workout_sets WHERE id IN (:setIds)")
    suspend fun deleteSetsByIds(setIds: List<String>): Int

    @Transaction
    suspend fun insertWarmupSetsForExercise(
        workoutExerciseId: String,
        warmupSets: List<WorkoutSetEntity>
    ): Boolean {
        if (warmupSets.isEmpty() || warmupSets.size > 2) return false
        val exercise = getActiveExerciseById(workoutExerciseId) ?: return false
        if (exercise.exerciseType != ExerciseType.WEIGHT_REPS ||
            exercise.purpose != PrescriptionPurpose.ORDINARY.name ||
            exercise.legacyRole != "MAIN"
        ) return false
        val existing = getSetsForExercise(workoutExerciseId)
        if (existing.isEmpty() ||
            existing.any { it.type == SetType.WARMUP || it.isCompleted || it.stopReason != null } ||
            existing.size + warmupSets.size > wallcrawl.elopenmike.com.core.backup.LocalDataArchiveLimits.MAX_SETS_PER_EXERCISE
        ) return false
        require(warmupSets.all {
            it.workoutExerciseId == workoutExerciseId &&
                it.type == SetType.WARMUP &&
                it.exerciseType == ExerciseType.WEIGHT_REPS &&
                !it.isCompleted &&
                it.stopReason == null &&
                it.completedAtTimestamp == null &&
                it.stoppedAtTimestamp == null &&
                it.rpe == null &&
                it.rir == null &&
                it.feltManageable == null &&
                (it.targetWeight?.let { w -> w.isFinite() && w > 0.0 && w <= ExercisePrescription.MAX_WEIGHT } == true) &&
                (it.targetReps?.let { r -> r in 1..ExercisePrescription.MAX_TARGET_REPS } == true)
        }) { "Warm-up sets must be unresolved positive WEIGHT_REPS WARMUP sets." }
        val shift = warmupSets.size
        // Shift descending so setNumber never transiently collides.
        for (index in existing.lastIndex downTo 0) {
            updateSetNumber(existing[index].id, shift + index + 1)
        }
        val numberedWarmups = warmupSets.mapIndexed { index, set -> set.copy(setNumber = index + 1) }
        insertSets(numberedWarmups)
        return true
    }

    @Transaction
    suspend fun deleteUnloggedWarmupSetsForExercise(workoutExerciseId: String): Boolean {
        val exercise = getActiveExerciseById(workoutExerciseId) ?: return false
        if (exercise.purpose != PrescriptionPurpose.ORDINARY.name || exercise.legacyRole != "MAIN") {
            return false
        }
        val existing = getSetsForExercise(workoutExerciseId)
        val removable = existing.filter {
            it.type == SetType.WARMUP && !it.isCompleted && it.stopReason == null
        }
        if (removable.isEmpty()) return false
        val removableIds = removable.mapTo(mutableSetOf()) { it.id }
        deleteSetsByIds(removableIds.toList())
        val remaining = existing.filterNot { it.id in removableIds }
        remaining.forEachIndexed { index, set ->
            updateSetNumber(set.id, index + 1)
        }
        return true
    }
}

@Dao
interface WorkoutTemplateDao {
    @Transaction
    @Query("SELECT * FROM workout_templates ORDER BY updatedAtTimestamp DESC, name COLLATE NOCASE ASC")
    fun observeTemplatesWithExercises(): Flow<List<WorkoutTemplateWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_templates WHERE id = :templateId LIMIT 1")
    fun observeTemplateWithExercises(templateId: String): Flow<WorkoutTemplateWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_templates WHERE id = :templateId LIMIT 1")
    suspend fun getTemplateWithExercises(templateId: String): WorkoutTemplateWithExercises?

    @Query(
        "SELECT * FROM workout_template_exercises " +
            "WHERE templateId = :templateId ORDER BY orderIndex ASC"
    )
    suspend fun getExercisesForTemplate(templateId: String): List<WorkoutTemplateExerciseEntity>

    @Upsert
    suspend fun upsertTemplate(template: WorkoutTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplateExercises(exercises: List<WorkoutTemplateExerciseEntity>)

    @Query("DELETE FROM workout_template_exercises WHERE templateId = :templateId")
    suspend fun deleteExercisesForTemplate(templateId: String)

    @Query("DELETE FROM workout_templates WHERE id = :templateId")
    suspend fun deleteTemplateById(templateId: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM workout_templates WHERE id = :templateId)")
    suspend fun templateExists(templateId: String): Boolean

    @Transaction
    suspend fun replaceTemplate(
        template: WorkoutTemplateEntity,
        exercises: List<WorkoutTemplateExerciseEntity>
    ) {
        upsertTemplate(template)
        deleteExercisesForTemplate(template.id)
        if (exercises.isNotEmpty()) insertTemplateExercises(exercises)
    }
}
