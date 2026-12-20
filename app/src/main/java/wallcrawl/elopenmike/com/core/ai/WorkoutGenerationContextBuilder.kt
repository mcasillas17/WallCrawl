package wallcrawl.elopenmike.com.core.ai

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import wallcrawl.elopenmike.com.core.database.dao.ConditionContextRead
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.DeloadRepository
import wallcrawl.elopenmike.com.core.database.repository.ProgramRepository
import wallcrawl.elopenmike.com.core.model.ConditionViolation
import wallcrawl.elopenmike.com.core.model.Difficulty
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.convertWeight
import wallcrawl.elopenmike.com.core.model.ConditionSupportCatalog
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.WorkoutPlanningIntent
import wallcrawl.elopenmike.com.core.model.ProgramReadState
import wallcrawl.elopenmike.com.core.model.ProgramHeader
import wallcrawl.elopenmike.com.core.model.ProgramException
import wallcrawl.elopenmike.com.core.model.ProgramFailure
import wallcrawl.elopenmike.com.core.model.ProgramPlanningInput
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.model.AutomaticEligibilityResult
import wallcrawl.elopenmike.com.core.model.CapabilityEvidenceSet
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence
import wallcrawl.elopenmike.com.core.model.UserRestPreference
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext

/**
 * Builds the intentionally bounded, structured context supplied to a workout planner.
 * Database and catalog details stop at this boundary so planner implementations stay replaceable.
 */
class WorkoutGenerationContextBuilder(
    private val userProfileRepository: UserProfileRepository,
    private val workoutRepository: WorkoutRepository,
    private val exerciseCatalog: ExerciseCatalog,
    private val exerciseFilter: ExerciseFilter,
    private val historyAnalyzer: WorkoutHistoryAnalyzer,
    private val plannerFeatureFlags: PlannerFeatureFlags = PlannerFeatureFlags(),
    private val reviewedEligibilityPolicy: ExerciseEligibilityPolicy = ExerciseEligibilityPolicy(),
    private val capabilityEvidencePolicy: CapabilityEvidencePolicy = CapabilityEvidencePolicy(),
    private val adaptationStatePolicy: AdaptationStatePolicy = AdaptationStatePolicy(),
    private val trainingProgramStateProvider: TrainingProgramStateProvider? = null,
    /**
     * Commit of the bundled catalog, when a snapshot has already been loaded.
     *
     * Supplied rather than read here so this builder keeps depending on the catalog
     * interface instead of the asset store behind it, and so a test controls the recorded
     * identity. An unavailable snapshot records absence; it never blocks generation.
     */
    private val catalogVersion: () -> String? = { null },
    private val nowTimestamp: () -> Long = System::currentTimeMillis,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val deloadRepository: DeloadRepository? = null,
    private val programRepository: ProgramRepository? = null,
    private val conditionSupport: suspend () -> ConditionSupportCatalog = {
        ConditionSupportCatalog("unavailable", emptyMap())
    }
) {
    /**
     * Reuses Today’s clock and Room invalidation, not polling queries. A day/zone change
     * switches the bounded range. Within a date, only changed rows or a future completion
     * becoming nonfuture can alter evidence. Unchanged minute ticks do no reconstruction.
     * Each Room read also remains a freshness signal when the practice dates are equal:
     * other consumed history projections may have changed, even outside this date range.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSchedulingEvidence(clock: Flow<Long>): Flow<TrainingFrequencyRecencyEvidence> {
        if (!plannerFeatureFlags.reviewedCapabilityEligibility) return emptyFlow()
        val policy = TrainingFrequencyRecencyPolicy()
        return clock.map { timestamp ->
            val zone = zoneId()
            Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate() to zone
        }.distinctUntilChanged().flatMapLatest { (date, zone) ->
            combine(
                workoutRepository.observeCompletedSessionProbeInRange(
                    date.minusDays(TrainingFrequencyRecencyEvidence.LOOKBACK_DATES - 1)
                        .atStartOfDay(zone).toInstant().toEpochMilli(),
                    date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                ).withIndex(),
                exerciseCatalog.getAllExercises(),
                clock
            ) { read, exercises, timestamp ->
                val completedByNow = read.value.filter { (it.completedAtTimestamp ?: Long.MAX_VALUE) <= timestamp }
                require(completedByNow.size <= TrainingFrequencyRecencyPolicy.MAX_SESSIONS) {
                    "Scheduling history exceeds its reconstruction bound."
                }
                Triple(
                    read.index to completedByNow,
                    exercises,
                    Instant.ofEpochMilli(timestamp)
                )
            }.distinctUntilChanged { previous, next ->
                previous.first == next.first && previous.second == next.second
            }.map { (read, exercises, now) -> policy.derive(read.second, exercises, now, zone) }
        }
    }

    suspend fun build(
        intent: WorkoutPlanningIntent = WorkoutPlanningIntent.ORDINARY,
        regenerationIndex: Int? = null,
        sessionOverrides: TodaySessionOverrides = TodaySessionOverrides.NONE
    ): WorkoutGenerationContext = buildContext(intent, regenerationIndex, null, null, sessionOverrides)

    /** Caller owns gate → Room transaction. These reads replace every gate-taking bootstrap read. */
    internal suspend fun buildInTransaction(
        intent: WorkoutPlanningIntent,
        regenerationIndex: Int?,
        read: ConditionContextRead,
        support: ConditionSupportCatalog,
        sessionOverrides: TodaySessionOverrides = TodaySessionOverrides.NONE
    ): WorkoutGenerationContext = buildContext(intent, regenerationIndex, read, support, sessionOverrides)

    private suspend fun buildContext(
        intent: WorkoutPlanningIntent,
        regenerationIndex: Int?,
        transactionRead: ConditionContextRead?,
        transactionSupport: ConditionSupportCatalog?,
        sessionOverrides: TodaySessionOverrides
    ): WorkoutGenerationContext {
        val now = Instant.ofEpochMilli(transactionRead?.history?.asOfTimestamp ?: nowTimestamp())
        val zone = transactionRead?.history?.zoneId ?: zoneId()
        val initialProfile = transactionRead?.profile ?: userProfileRepository.getProfileOnce()
        val needsConditionRead = transactionRead != null || initialProfile.activeConditions.isNotEmpty() ||
            workoutRepository.hasPendingConditionReassessment(initialProfile.id)
        var support = transactionSupport ?: if (needsConditionRead) conditionSupport() else null
        var conditionRead = transactionRead ?: support?.let { workoutRepository.getConditionContext(initialProfile.id, it, now.toEpochMilli(), zone, intent == WorkoutPlanningIntent.PROGRAM) }
        val initialProgram = if (intent == WorkoutPlanningIntent.PROGRAM && conditionRead == null) programRepository?.get(initialProfile.id) else null
        // A program projection can observe a selection made after the bootstrap profile read.
        if (conditionRead == null && !initialProgram?.profile?.activeConditions.isNullOrEmpty()) {
            support = conditionSupport()
            conditionRead = workoutRepository.getConditionContext(initialProfile.id, support, now.toEpochMilli(), zone, true)
        }
        val projection = if (intent == WorkoutPlanningIntent.PROGRAM) {
            when (val state = conditionRead?.program ?: initialProgram) {
                is ProgramReadState.Supported -> state
                is ProgramReadState.Unsupported -> throw ProgramException(ProgramFailure.UNSUPPORTED_POLICY)
                is ProgramReadState.Empty, null -> throw ProgramException(ProgramFailure.MISSING_OR_NOT_ACTIVE)
            }
        } else null
        // Program configuration and the live constraints must come from one coherent read.
        val profile = if (projection != null) projection.profile
            ?: throw ProgramException(ProgramFailure.PROFILE_UNAVAILABLE) else conditionRead?.profile ?: initialProfile
        check(profile.unresolvedTrainingConstraintsRaw == null) {
            "Unresolved training constraints prevent workout planning."
        }
        val programHeader = conditionRead?.programHeader ?: projection?.header ?: programRepository?.getHeader(profile.id) ?: ProgramHeader.absent(profile.id)
        val programInput = projection?.let {
            val progress = MultiWeekProgramPolicy.reconstruct(it.enrollment, it.sessions)
            if (progress != it.progress) throw ProgramException(ProgramFailure.INVALID_PROGRESS)
            val position = progress.nextPosition ?: throw ProgramException(ProgramFailure.MISSING_OR_NOT_ACTIVE)
            ProgramPlanningInput(it.enrollment, it.sessions.toList(), position, MultiWeekProgramPolicy.objective(position))
        }
        val recentCompletedSessions = workoutRepository.getRecentCompletedSessions(
            limit = MAX_RECENT_SESSIONS
        )
        val allExercises = exerciseCatalog.getAllExercises().first()
        val completedWorkoutCount = workoutRepository.observeCompletedWorkoutCount().first()
        val exerciseHistory = historyAnalyzer.exerciseHistory(
            sessions = recentCompletedSessions,
            targetWeightUnit = profile.preferredUnit
        )
        val progressionHistory = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            workoutRepository.getRecentSessions(ProgressionEngine.MAX_SESSIONS).also(ProgressionEngine::requireBounded)
        } else emptyList()
        val recentRecommendationRecords = if (progressionHistory.isNotEmpty()) {
            val ids = progressionHistory.map { it.id }
            val records = workoutRepository.getRecommendationRecords(ids)
            require(records.size <= ids.size && records.map { it.sessionId }.distinct().size == records.size &&
                records.all { it.sessionId in ids }
            ) { "Historical recommendation records are duplicated or outside the requested batch." }
            records.associateBy { it.sessionId }
        } else emptyMap()
        val deloadPreferences = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            deloadRepository?.get()
        } else null
        val acceptedDeload = deloadPreferences?.let(DeloadOfferPolicy::accepted) != null
        // Composed only on the reviewed path, so the legacy path reads no extra history.
        val trainingProgramState = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            trainingProgramStateProvider?.stateAt(profile, now, zone, acceptedDeload)
        } else {
            null
        }
        val priorUserRestPreferences =
            if (plannerFeatureFlags.reviewedCapabilityEligibility) {
                priorUserRestPreferences(recentCompletedSessions)
            } else {
                emptyMap()
            }
        val capabilityEvidence = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            capabilityEvidencePolicy.derive(
                sessions = recentCompletedSessions,
                exercises = allExercises
            )
        } else {
            CapabilityEvidenceSet.empty()
        }
        val automaticEligibilityResult = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            val exercisesById = allExercises.associateBy { it.id }
            reviewedEligibilityPolicy.evaluate(
                exercises = allExercises,
                profile = profile,
                // Both branches use the same policy, so the value cannot diverge when no
                // provider is supplied.
                adaptationState = trainingProgramState?.adaptationState
                    ?: adaptationStatePolicy.derive(profile, acceptedDeload),
                demonstratedProgressionFamilies = exerciseHistory.keys.mapNotNullTo(linkedSetOf()) {
                    exerciseId ->
                    exercisesById[exerciseId]
                        ?.acceptedMetadata()
                        ?.progressionFamily
                }
            )
        } else {
            null
        }
        val allowedExercises = when (automaticEligibilityResult) {
            is AutomaticEligibilityResult.Candidates -> automaticEligibilityResult.exercises
            is AutomaticEligibilityResult.NoCandidates -> emptyList()
            null -> exerciseFilter.filterCandidates(
                allExercises = if (profile.demandRestrictions.active) allExercises.filter {
                    ConditionPlanningPolicy().ordinaryEligible(it, profile, reviewed = false)
                } else allExercises,
                profile = profile
            )
        }
        val schedulingEvidence = if (plannerFeatureFlags.reviewedCapabilityEligibility) {
            val policy = TrainingFrequencyRecencyPolicy()
            policy.derive(
                workoutRepository.getCompletedSessionsInRange(
                    policy.windowStart(now, zone), Math.addExact(now.toEpochMilli(), 1)
                ),
                allExercises, now, zone
            )
        } else null

        val conditionPlanning = if (support != null && conditionRead != null) {
            ConditionPlanningPolicy().resolve(profile, allowedExercises, allExercises.associateBy { it.id }, support, conditionRead.history)
        } else if (!profile.demandRestrictions.recognizesReports) {
            ConditionPlanningResult.Blocked(listOf(ConditionViolation("legacy-condition-report", emptySet())))
        } else ConditionPlanningResult.NotApplicable
        val conditionCandidates = when (conditionPlanning) {
            is ConditionPlanningResult.Ready -> allowedExercises.filter { it.id in conditionPlanning.ordinaryRules }
            is ConditionPlanningResult.Blocked -> emptyList()
            ConditionPlanningResult.NotApplicable -> allowedExercises
        }.let { pool ->
            // Starter workouts only: until the user personalizes, plan beginner exercises only.
            // Warm-up and cooldown candidates travel separately in phaseExercises.
            if (profile.personalizationCompleted) pool
            else pool.filter { it.programming?.difficulty == Difficulty.BEGINNER }
        }

        val context = WorkoutGenerationContext(
            userProfile = profile,
            fitnessGoals = programInput?.enrollment?.configuration?.goals?.toSet() ?: profile.goals,
            fitnessGoal = programInput?.enrollment?.configuration?.primaryGoal ?: profile.primaryGoal,
            experienceLevel = profile.experienceLevel,
            availableEquipment = profile.availableEquipment,
            preferredWorkoutDurationMinutes = sessionOverrides.durationMinutes ?: profile.preferredDurationMinutes,
            trainingFrequencyDaysPerWeek = programInput?.enrollment?.configuration?.sessionsPerWeek ?: profile.daysPerWeek,
            musclePriorities = profile.musclePriorities,
            recentWorkoutHistory = recentCompletedSessions,
            progressionHistory = progressionHistory,
            recentRecommendationRecords = recentRecommendationRecords,
            historyAsOfTimestamp = now.toEpochMilli(),
            deloadPreferences = deloadPreferences,
            completedWorkoutCount = completedWorkoutCount,
            exerciseHistory = exerciseHistory,
            recentlyTrainedMuscles = historyAnalyzer.recentlyTrainedMuscles(
                sessions = recentCompletedSessions,
                nowTimestamp = now.toEpochMilli(),
                exercisesById = allExercises.associateBy { it.id }
            ),
            excludedExerciseIds = profile.planningExclusions,
            allowedExercises = conditionCandidates,
            automaticEligibilityResult = automaticEligibilityResult,
            capabilityEvidence = capabilityEvidence,
            schedulingEvidence = schedulingEvidence,
            trainingProgramState = trainingProgramState,
            priorUserRestPreferences = priorUserRestPreferences,
            preferredUnits = profile.preferredUnit,
            catalogVersion = catalogVersion(),
            reviewPolicyVersion = allExercises.acceptedReviewPolicyVersion(),
            regenerationIndex = regenerationIndex,
            planningIntent = intent,
            programHeader = programHeader,
            programInput = programInput,
            conditionPlanning = conditionPlanning,
            conditionHistory = conditionRead?.history?.takeIf { profile.activeConditions.isNotEmpty() || it.pending.isNotEmpty() },
            conditionSupport = support,
            phaseExercises = allExercises.filter(WorkoutPhasePolicy::isCatalogCandidate),
            sessionOverrides = sessionOverrides
        ).also { it.validatedProgramSession() }
        if (trainingProgramState == null || recentCompletedSessions.size < MAX_RECENT_SESSIONS) return context
        val missingWeights = conditionCandidates.filter {
            it.type == ExerciseType.WEIGHT_REPS && context.guidedLoadSource(it.id, it.type) == null
        }.map { it.id }
        if (missingWeights.isEmpty()) return context
        val previous = workoutRepository.getLatestWorkingSets(missingWeights, context.historyAsOfTimestamp)
        return context.copy(rememberedWorkingWeights = previous.mapValues { (_, performance) ->
            convertWeight(requireNotNull(performance.sets.single().completedWeight), performance.weightUnit, context.preferredUnits)
        })
    }

    private fun priorUserRestPreferences(
        sessions: List<WorkoutSession>
    ): Map<String, UserRestPreference> {
        val preferences = linkedMapOf<String, UserRestPreference>()
        var examinedPrescriptions = 0
        for (session in sessions) {
            for (exercise in session.exercises) {
                if (exercise.isLegacyMobility) continue
                if (examinedPrescriptions == MAX_PRIOR_REST_PRESCRIPTIONS) {
                    return preferences
                }
                examinedPrescriptions += 1
                val preference = exercise.prescription.userRestPreferenceOrNull() ?: continue
                preferences.putIfAbsent(exercise.exerciseId, preference)
            }
        }
        return preferences
    }

    private companion object {
        const val MAX_RECENT_SESSIONS = 8
        const val MAX_PRIOR_REST_PRESCRIPTIONS = 512
    }
}
