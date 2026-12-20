package wallcrawl.elopenmike.com.core.ai

import kotlin.math.abs
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.ConditionPrescriptionDecision
import wallcrawl.elopenmike.com.core.model.EligibilityPreference
import wallcrawl.elopenmike.com.core.model.EligibilityReason
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.GeneratedExercise
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.ProgressionDecision
import wallcrawl.elopenmike.com.core.model.ProgressionReason
import wallcrawl.elopenmike.com.core.model.SessionProgramConstraints
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidate
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidatesResult
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionEmptyReason
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.SupportRequirement
import wallcrawl.elopenmike.com.core.model.TrainingProgramStatePolicyVersion
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutPlanningIntent
import wallcrawl.elopenmike.com.core.model.WorkoutRationaleSpec
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import wallcrawl.elopenmike.com.core.model.convertWeight

/**
 * Pure, deterministic policy for validated in-session exercise substitutions.
 *
 * ## Contract
 * - Generates candidates **only** from accepted reviewed `approvedSubstitutions` graph edges
 *   whose targets independently pass [acceptedMetadata], equipment, constraint, capability,
 *   type/shape, and condition rules. Legacy `alternativeExerciseIds` are never read.
 * - Accounts for weekly dose under `ORDINARY_PRIMARY_ONLY_V2`: prior completed work in the
 *   week plus already-completed work in this session plus open work on other exercises in
 *   this session. Completed sets on the current exercise remain credited to the current
 *   exercise; only its open sets are replaced. Never sums legacy `fatigueScore` or infers
 *   recovery from recency.
 * - Enforces remaining-duration allowance deterministically from [WorkoutDurationEstimator]
 *   assumptions (never wall-clock elapsed time) so replay produces identical candidates and
 *   structured reasons.
 * - Revalidates every candidate through [ProgramValidator] before surfacing or applying it.
 */
class InSessionSubstitutionPolicy(
    private val programValidator: ProgramValidator,
    private val defaults: StateBasedTrainingPolicyDefaults = StateBasedTrainingPolicyDefaults.V2,
    private val capabilityPreferenceRankingPolicy: CapabilityPreferenceRankingPolicy =
        CapabilityPreferenceRankingPolicy()
) {
    private val prescriptionFactory = DefaultExercisePrescriptionFactory(StateBasedTrainingPolicy(defaults))

    suspend fun evaluate(
        session: WorkoutSession,
        workoutExerciseId: String,
        allExercises: List<Exercise>,
        context: WorkoutGenerationContext
    ): SubstitutionCandidatesResult {
        if (session.status != SessionStatus.IN_PROGRESS) {
            return SubstitutionCandidatesResult.StaleSession(SubstitutionStaleReason.SESSION_NOT_ACTIVE)
        }
        val currentExercise = session.exercises.firstOrNull { it.id == workoutExerciseId }
            ?: return SubstitutionCandidatesResult.StaleSession(SubstitutionStaleReason.EXERCISE_NOT_FOUND)
        if (currentExercise.prescription.purpose != PrescriptionPurpose.ORDINARY || currentExercise.isLegacyMobility) {
            return SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.UNSUPPORTED_EXERCISE_PURPOSE)
        }

        val openSets = currentExercise.sets.filter { !it.isResolved }
        if (openSets.isEmpty()) {
            return SubstitutionCandidatesResult.StaleSession(SubstitutionStaleReason.NO_OPEN_SETS_REMAINING)
        }
        val preservedResolvedSetCount = currentExercise.sets.count { it.isResolved }
        val openWorkSetsCount = openSets.count { it.type != SetType.WARMUP }

        val exercisesById = allExercises.associateBy(Exercise::id)
        val sourceExercise = exercisesById[currentExercise.exerciseId]
        val sourceMetadata = sourceExercise?.acceptedMetadata()
            ?: return SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.NO_APPROVED_SOURCE_METADATA)

        val authoredEdges = sourceMetadata.approvedSubstitutions
            .filter { it.exerciseId.isNotBlank() && it.exerciseId != sourceExercise.id }
            .distinctBy { it.exerciseId }
        if (authoredEdges.isEmpty()) {
            return SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.NO_APPROVED_SUBSTITUTIONS)
        }

        val programState = context.trainingProgramState
        if (programState != null && !isUsableProgramState(programState)) {
            return SubstitutionCandidatesResult.Conflict(listOf(SubstitutionConflictReason.VALIDATION_FAILED))
        }

        val conditionReady = context.conditionPlanning as? ConditionPlanningResult.Ready
        if (session.conditionContext != null && conditionReady == null) {
            return SubstitutionCandidatesResult.Conflict(listOf(SubstitutionConflictReason.CONDITION_INCOMPATIBLE))
        }
        if (context.conditionPlanning is ConditionPlanningResult.Blocked) {
            return SubstitutionCandidatesResult.Conflict(listOf(SubstitutionConflictReason.CONDITION_INCOMPATIBLE))
        }

        val effectiveEligibility = context.automaticEligibilityResult ?: ExerciseEligibilityPolicy().evaluate(
            exercises = allExercises,
            profile = context.userProfile,
            adaptationState = programState?.adaptationState
                ?: AdaptationStatePolicy().derive(context.userProfile, acceptedDeload = false),
            demonstratedProgressionFamilies = context.exerciseHistory.keys.mapNotNullTo(linkedSetOf()) { id ->
                exercisesById[id]?.acceptedMetadata()?.progressionFamily
            }
        )
        val allowedById = context.allowedExercises.associateBy(Exercise::id)
        val decisionsById = effectiveEligibility
            .decisions
            .associateBy { it.exerciseId }
        val sourceDecision = decisionsById[sourceExercise.id]
        val sourceLimitedCapabilities = sourceDecision
            ?.preferences
            ?.filterIsInstance<EligibilityPreference.Limited>()
            ?.map(EligibilityPreference.Limited::capability)
            ?.toSet()
            .orEmpty()

        // Remaining exercises that coexist with the substitute in this session.
        val otherSessionExercises = if (preservedResolvedSetCount == 0) {
            session.exercises.filter { it.id != currentExercise.id }
        } else {
            session.exercises
        }
        val occupiedExerciseIds = otherSessionExercises.mapTo(mutableSetOf()) { it.exerciseId }
        val otherProgressionFamilies = otherSessionExercises
            .filter { it.prescription.purpose == PrescriptionPurpose.ORDINARY }
            .mapNotNullTo(mutableSetOf()) { ex ->
                exercisesById[ex.exerciseId]?.acceptedMetadata()?.progressionFamily
            }
        val otherMovementPatterns = otherSessionExercises
            .filter { it.prescription.purpose == PrescriptionPurpose.ORDINARY }
            .mapNotNullTo(mutableSetOf()) { ex ->
                exercisesById[ex.exerciseId]?.let { it.acceptedMetadata()?.movementPattern ?: it.programming?.movementPattern }
            }

        // Package 4 accounting: prior week completed + already-completed sets in this session +
        // open non-warmup sets on OTHER ordinary exercises in this session.
        val committedDirectPrimarySets = buildCommittedDirectPrimarySets(
            priorCompleted = programState?.weeklyLedger?.directPrimarySets.orEmpty(),
            session = session,
            replacedExerciseId = currentExercise.id,
            exercisesById = exercisesById
        )
        val augmentedProgramState = programState?.copy(
            weeklyLedger = programState.weeklyLedger.copy(
                directPrimarySets = committedDirectPrimarySets
            )
        )
        if (augmentedProgramState != null && !augmentedProgramState.weeklyLedger.isWellFormed()) {
            return SubstitutionCandidatesResult.Conflict(listOf(SubstitutionConflictReason.VALIDATION_FAILED))
        }

        // Deterministic remaining-duration allowance using WorkoutDurationEstimator assumptions.
        val configuredBudgetSeconds = when (session.origin) {
            WorkoutOrigin.PLANNER -> context.preferredWorkoutDurationMinutes.toLong() * 60L
            WorkoutOrigin.CUSTOM_TEMPLATE ->
                maxOf(context.preferredWorkoutDurationMinutes, session.targetDurationMinutes).toLong() * 60L
        }
        val occupiedSeconds = session.exercises.sumOf { ex ->
            val countedSets = if (ex.id == currentExercise.id) preservedResolvedSetCount else ex.sets.size
            estimateSetsSeconds(ex.prescription, countedSets)
        }
        val remainingDurationBudgetSeconds = (configuredBudgetSeconds - occupiedSeconds).coerceAtLeast(0L)
        val currentOpenSeconds = estimateSetsSeconds(currentExercise.prescription, openSets.size)

        val accepted = mutableListOf<SubstitutionCandidate>()
        val conflictReasons = linkedSetOf<SubstitutionConflictReason>()

        for (edge in authoredEdges) {
            val target = exercisesById[edge.exerciseId]
            if (target == null) {
                conflictReasons += SubstitutionConflictReason.METADATA_NOT_ACCEPTED
                continue
            }
            val targetMetadata = target.acceptedMetadata()
            if (targetMetadata == null) {
                conflictReasons += SubstitutionConflictReason.METADATA_NOT_ACCEPTED
                continue
            }
            if (target.type != currentExercise.prescription.exerciseType ||
                !targetMetadata.matches(target.type, currentExercise.prescription.exerciseType)
            ) {
                conflictReasons += SubstitutionConflictReason.TYPE_INCOMPATIBLE
                continue
            }
            if ((context.programConstraints.uniqueExerciseIds || session.conditionContext != null) &&
                target.id in occupiedExerciseIds
            ) {
                conflictReasons += SubstitutionConflictReason.ALREADY_IN_SESSION
                continue
            }
            if (context.programConstraints.uniqueProgressionFamilies &&
                targetMetadata.progressionFamily in otherProgressionFamilies
            ) {
                conflictReasons += SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE
                continue
            }
            if (context.programConstraints.requiredMovementPatterns.isNotEmpty() &&
                !(otherMovementPatterns + targetMetadata.movementPattern)
                    .containsAll(context.programConstraints.requiredMovementPatterns)
            ) {
                conflictReasons += SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE
                continue
            }
            if (session.origin == WorkoutOrigin.PLANNER && session.focusMuscles.isNotEmpty()) {
                val resultingOrdinary = otherSessionExercises
                    .filter { it.prescription.purpose == PrescriptionPurpose.ORDINARY }
                    .mapNotNull { exercisesById[it.exerciseId] } + target
                val trainedFocus = resultingOrdinary
                    .filter(Exercise::isStrengthWork)
                    .flatMapTo(mutableSetOf(), Exercise::focusMuscles)
                if (!trainedFocus.containsAll(session.focusMuscles)) {
                    conflictReasons += SubstitutionConflictReason.VALIDATION_FAILED
                    continue
                }
            }

            val decision = decisionsById[target.id]
            if (decision == null || !decision.eligible) {
                conflictReasons += mapEligibilityReasons(decision?.reasons.orEmpty())
                continue
            }
            if (target.id !in allowedById) {
                conflictReasons += if (conditionReady != null && target.id !in conditionReady.ordinaryRules) {
                    SubstitutionConflictReason.CONDITION_INCOMPATIBLE
                } else {
                    SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE
                }
                continue
            }

            if (session.conditionContext != null) {
                val frozen = session.conditionContext
                val selectedIds = frozen.selectedConditions.map { it.conditionId }.toSet()
                val frozenRules = frozen.appliedRules.filter {
                    it.exerciseIdentity.exerciseId == target.id &&
                        it.purpose == PrescriptionPurpose.ORDINARY
                }
                if (conditionReady == null ||
                    target.id !in conditionReady.ordinaryRules ||
                    selectedIds.isEmpty() ||
                    frozenRules.map { it.reference.conditionId }.toSet() != selectedIds ||
                    frozenRules.any { it.exerciseIdentity.exerciseType != target.type }
                ) {
                    conflictReasons += SubstitutionConflictReason.CONDITION_INCOMPATIBLE
                    continue
                }
            }

            val validationContext = context.copy(
                automaticEligibilityResult = effectiveEligibility,
                trainingProgramState = augmentedProgramState,
                planningIntent = WorkoutPlanningIntent.ORDINARY,
                programInput = null,
                programConstraints = SessionProgramConstraints(
                    uniqueExerciseIds = true,
                    uniqueProgressionFamilies = context.programConstraints.uniqueProgressionFamilies,
                    requiredMovementPatterns = emptySet()
                )
            )

            val progressionDecision = try {
                prescriptionFactory.createDecision(target, validationContext)
            } catch (error: TrainingPolicyResultException) {
                conflictReasons += when (
                    (error.result as? TrainingPolicyResult.NoGuidance)?.reason
                ) {
                    TrainingPolicyNoGuidanceReason.WEEKLY_DIRECT_PRIMARY_ALLOWANCE_EXHAUSTED ->
                        SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED
                    else -> SubstitutionConflictReason.VALIDATION_FAILED
                }
                continue
            } catch (error: WorkoutValidationException) {
                conflictReasons += if (error.failure == WorkoutPlanningFailure.CONDITION_REQUIREMENTS_UNSATISFIED) {
                    SubstitutionConflictReason.CONDITION_INCOMPATIBLE
                } else {
                    SubstitutionConflictReason.VALIDATION_FAILED
                }
                continue
            }

            val requestedOpenSets = if (openWorkSetsCount > 0) {
                openWorkSetsCount
            } else {
                openSets.size
            }.coerceIn(1, ExercisePrescription.MAX_TARGET_SETS)

            val boundedSets = minOf(requestedOpenSets, progressionDecision.prescription.targetSets)
            if (conditionReady != null) {
                val minSets = conditionReady.ordinaryRules[target.id]?.bounds?.minSets ?: 1
                if (boundedSets < minSets) {
                    conflictReasons += SubstitutionConflictReason.CONDITION_INCOMPATIBLE
                    continue
                }
            }

            val finalDecision = adjustDecisionSets(
                decision = progressionDecision,
                targetSets = boundedSets,
                conditionReady = conditionReady != null
            )
            val finalPrescription = finalDecision.prescription
            val candidatePlanned = GeneratedExercise(
                exerciseId = target.id,
                prescription = finalPrescription,
                notes = target.programming?.coachingSummary.orEmpty()
            )
            val candidateDurationSeconds = WorkoutDurationEstimator.estimateSeconds(listOf(candidatePlanned))
            if (candidateDurationSeconds > remainingDurationBudgetSeconds) {
                conflictReasons += SubstitutionConflictReason.DURATION_EXCEEDED
                continue
            }

            val proposedWorkout = buildValidationWorkout(
                target = target,
                targetMetadata = targetMetadata,
                candidatePlanned = candidatePlanned,
                finalDecision = finalDecision,
                conditionReady = conditionReady,
                preferredUnits = context.preferredUnits
            )
            val validationResult = programValidator.validate(
                workout = proposedWorkout,
                context = validationContext,
                allowRepair = false
            )
            if (validationResult is ProgramValidationResult.Invalid) {
                conflictReasons += mapProgramViolations(validationResult.violations)
                continue
            }

            val validResult = validationResult as ProgramValidationResult.Valid
            val doseEntry = validResult.snapshot.doseAccounting
                .firstOrNull { it.muscle == targetMetadata.directPrimaryMuscle }
            val remainingAllowanceAfterSwap = doseEntry?.allowanceSets?.let { allowance ->
                val addedWorkSets = if (openWorkSetsCount > 0) finalPrescription.targetSets else 0
                (allowance - doseEntry.completedSets - addedWorkSets).coerceAtLeast(0)
            }

            val capabilityPenalty = capabilityPreferenceRankingPolicy.penalties(
                candidateExerciseIds = listOf(target.id),
                automaticEligibilityResult = effectiveEligibility,
                capabilityEvidence = context.capabilityEvidence
            )[target.id] ?: 0
            val hasPriorHistory = context.guidedLoadSource(target.id, target.type) != null ||
                target.id in context.exerciseHistory

            val reasonCodes = buildList {
                add(SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE)
                if (targetMetadata.directPrimaryMuscle == sourceMetadata.directPrimaryMuscle) {
                    add(SubstitutionReasonCode.SAME_PRIMARY_MUSCLE)
                }
                if (targetMetadata.movementPattern == sourceMetadata.movementPattern) {
                    add(SubstitutionReasonCode.SAME_MOVEMENT_PATTERN)
                }
                if (remainingAllowanceAfterSwap != null) {
                    add(SubstitutionReasonCode.WITHIN_WEEKLY_ALLOWANCE)
                }
                add(SubstitutionReasonCode.WITHIN_REMAINING_DURATION)
                add(SubstitutionReasonCode.PRESERVED_SESSION_CONSTRAINTS)
                if (capabilityPenalty == 0 && targetMetadata.capabilityRequirements.isNotEmpty()) {
                    add(SubstitutionReasonCode.CAPABILITY_COMFORTABLE)
                }
                if (targetMetadata.supportRequirement == SupportRequirement.SUPPORTED) {
                    add(SubstitutionReasonCode.SUPPORTED_OPTION)
                }
                if (hasPriorHistory) {
                    add(SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE)
                }
            }

            val sessionPrescription = if (session.weightUnit == context.preferredUnits) {
                finalPrescription
            } else {
                finalPrescription.copy(
                    targetWeight = finalPrescription.targetWeight
                        ?.let { convertWeight(it, context.preferredUnits, session.weightUnit) }
                        ?.takeIf { it.isFinite() && it in 0.0..ExercisePrescription.MAX_WEIGHT },
                    targetAssistanceWeight = finalPrescription.targetAssistanceWeight
                        ?.let { convertWeight(it, context.preferredUnits, session.weightUnit) }
                        ?.takeIf { it.isFinite() && it in 0.0..ExercisePrescription.MAX_WEIGHT }
                )
            }

            accepted += SubstitutionCandidate(
                exercise = target,
                prescription = sessionPrescription,
                openSetCount = sessionPrescription.targetSets,
                estimatedDurationSeconds = candidateDurationSeconds,
                remainingWeeklyAllowanceAfterSwap = remainingAllowanceAfterSwap,
                reasonCodes = reasonCodes,
                edgeRationale = edge.rationale
            )
        }

        if (accepted.isEmpty()) {
            val orderedConflicts = conflictReasons
                .ifEmpty { setOf(SubstitutionConflictReason.VALIDATION_FAILED) }
                .sortedBy(SubstitutionConflictReason::ordinal)
            return SubstitutionCandidatesResult.Conflict(orderedConflicts)
        }

        val penalties = capabilityPreferenceRankingPolicy.penalties(
            candidateExerciseIds = accepted.map { it.exercise.id },
            automaticEligibilityResult = effectiveEligibility,
            capabilityEvidence = context.capabilityEvidence
        )
        val ranked = accepted.sortedWith(
            compareBy<SubstitutionCandidate>(
                { penalties[it.exercise.id] ?: 0 },
                { candidate ->
                    val meta = candidate.exercise.acceptedMetadata()
                    val addressesLimited = sourceLimitedCapabilities.isNotEmpty() &&
                        meta?.supportRequirement == SupportRequirement.SUPPORTED &&
                        sourceLimitedCapabilities.any { cap -> cap !in meta.capabilityRequirements }
                    if (addressesLimited) 0 else 1
                },
                { candidate ->
                    if (candidate.exercise.acceptedMetadata()?.movementPattern == sourceMetadata.movementPattern) 0 else 1
                },
                { candidate ->
                    if (candidate.exercise.acceptedMetadata()?.directPrimaryMuscle == sourceMetadata.directPrimaryMuscle) 0 else 1
                },
                { candidate ->
                    if (SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE in candidate.reasonCodes) 0 else 1
                },
                { candidate -> abs(candidate.estimatedDurationSeconds - currentOpenSeconds) },
                { candidate -> candidate.exercise.id }
            )
        )

        return SubstitutionCandidatesResult.Ready(
            sourceWorkoutExerciseId = currentExercise.id,
            sourceExerciseId = currentExercise.exerciseId,
            openSetIds = openSets.map(WorkoutSet::id),
            preservedResolvedSetCount = preservedResolvedSetCount,
            candidates = ranked,
            expectedProfileRevision = context.userProfile.revision
        )
    }

    private fun isUsableProgramState(state: wallcrawl.elopenmike.com.core.model.TrainingProgramState): Boolean =
        state.policyVersion in setOf(
            TrainingProgramStatePolicyVersion.PROGRAM_STATE_V1,
            TrainingProgramStatePolicyVersion.PROGRAM_STATE_V2
        ) &&
            state.weeklyLedger.policyVersion == LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2 &&
            state.weeklyLedger.isWellFormed()

    private fun buildCommittedDirectPrimarySets(
        priorCompleted: Map<String, Int>,
        session: WorkoutSession,
        replacedExerciseId: String,
        exercisesById: Map<String, Exercise>
    ): Map<String, Int> {
        val totals = sortedMapOf<String, Int>()
        priorCompleted.forEach { (muscle, sets) ->
            if (sets > 0) totals[muscle] = sets
        }
        session.exercises.forEach { ex ->
            if (ex.prescription.purpose != PrescriptionPurpose.ORDINARY || ex.isLegacyMobility) return@forEach
            val muscle = exercisesById[ex.exerciseId]?.acceptedMetadata()?.directPrimaryMuscle ?: return@forEach
            val completedWorkSets = ex.sets.count(WorkoutSet::isCreditableWorkSet)
            val otherOpenWorkSets = if (ex.id == replacedExerciseId) {
                0
            } else {
                ex.sets.count { !it.isResolved && it.type != SetType.WARMUP }
            }
            val added = completedWorkSets + otherOpenWorkSets
            if (added > 0) {
                totals[muscle] = (totals[muscle] ?: 0) + added
            }
        }
        return totals
    }

    private fun estimateSetsSeconds(prescription: ExercisePrescription, setCount: Int): Long {
        if (setCount <= 0) return 0L
        val setSeconds = (prescription.targetDurationSeconds ?: DEFAULT_SET_SECONDS).toLong()
        return setCount.toLong() * (setSeconds + prescription.restSeconds.toLong())
    }

    private fun adjustDecisionSets(
        decision: ProgressionDecision,
        targetSets: Int,
        conditionReady: Boolean
    ): ProgressionDecision {
        if (targetSets == decision.prescription.targetSets) return decision
        val repairReference = if (conditionReady) decision.prescription else decision.referencePrescription
        return decision.copy(
            reason = ProgressionReason.HOLD_VALIDATION_REPAIR,
            axis = null,
            referencePrescription = repairReference,
            prescription = repairReference.copy(targetSets = targetSets),
            sourceSessionIds = if (conditionReady) emptyList() else decision.sourceSessionIds
        )
    }

    private fun buildValidationWorkout(
        target: Exercise,
        targetMetadata: wallcrawl.elopenmike.com.core.model.ReviewedExerciseMetadata,
        candidatePlanned: GeneratedExercise,
        finalDecision: ProgressionDecision,
        conditionReady: ConditionPlanningResult.Ready?,
        preferredUnits: WeightUnit
    ): GeneratedWorkout {
        val supportiveExercises = conditionReady?.supportive.orEmpty().map { support ->
            GeneratedExercise(
                exerciseId = support.exerciseId,
                prescription = support.prescription.copy(
                    targetWeight = support.prescription.targetWeight?.let { convertWeight(it, WeightUnit.KG, preferredUnits) },
                    targetAssistanceWeight = support.prescription.targetAssistanceWeight?.let {
                        convertWeight(it, WeightUnit.KG, preferredUnits)
                    }
                )
            )
        }
        val exercises = listOf(candidatePlanned) + supportiveExercises
        val conditionDecisions = if (conditionReady != null) {
            buildList {
                val ordinaryRules = conditionReady.context.appliedRules.filter {
                    it.exerciseIdentity.exerciseId == target.id && it.purpose == PrescriptionPurpose.ORDINARY
                }
                if (ordinaryRules.isNotEmpty()) {
                    add(
                        ConditionPrescriptionDecision(
                            exerciseIdentity = ordinaryRules.first().exerciseIdentity,
                            purpose = PrescriptionPurpose.ORDINARY,
                            executionIdentity = ordinaryRules.first().executionIdentity,
                            sourceRuleReferences = ordinaryRules.map { it.reference }.toSet()
                        )
                    )
                }
                conditionReady.supportive.forEach { support ->
                    val supportRules = conditionReady.context.appliedRules.filter {
                        it.exerciseIdentity.exerciseId == support.exerciseId &&
                            it.purpose == PrescriptionPurpose.SUPPORTIVE
                    }
                    if (supportRules.isNotEmpty()) {
                        add(
                            ConditionPrescriptionDecision(
                                exerciseIdentity = supportRules.first().exerciseIdentity,
                                purpose = PrescriptionPurpose.SUPPORTIVE,
                                executionIdentity = supportRules.first().executionIdentity,
                                sourceRuleReferences = supportRules.map { it.reference }.toSet()
                            )
                        )
                    }
                }
            }
        } else {
            emptyList()
        }

        val split = WorkoutSplit.entries.firstOrNull { it.trainsAsFocus(target) } ?: WorkoutSplit.FULL_BODY
        val focusMuscles = if (target.isStrengthWork()) listOf(targetMetadata.directPrimaryMuscle) else emptyList()
        return GeneratedWorkout(
            title = WorkoutTitleSpec(split = split, emphasis = WorkoutEmphasis.ATHLETIC_FOUNDATION),
            focusMuscles = focusMuscles,
            estimatedDurationMinutes = WorkoutDurationEstimator.estimateMinutes(exercises),
            exercises = exercises,
            rationale = WorkoutRationaleSpec.GoalFocus(emptyList(), focusMuscles),
            progressionDecisions = listOf(finalDecision),
            conditionDecisions = conditionDecisions
        )
    }

    private fun mapEligibilityReasons(reasons: List<EligibilityReason>): List<SubstitutionConflictReason> {
        if (reasons.isEmpty()) return listOf(SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE)
        return reasons.map { reason ->
            when (reason) {
                EligibilityReason.MISSING_EQUIPMENT -> SubstitutionConflictReason.EQUIPMENT_INCOMPATIBLE
                EligibilityReason.MISSING_APPROVED_METADATA -> SubstitutionConflictReason.METADATA_NOT_ACCEPTED
                EligibilityReason.CAPABILITY_AVOID,
                EligibilityReason.UNMAPPED_TRAINING_CONSTRAINT,
                EligibilityReason.HIGH_IMPACT_DISALLOWED,
                EligibilityReason.REPORTED_CONDITION_RESTRICTION,
                EligibilityReason.USER_EXCLUDED,
                EligibilityReason.ADVANCED_WHILE_UNCALIBRATED,
                EligibilityReason.ADVANCED_WHILE_RETURNING ->
                    SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE
                EligibilityReason.APPROVED -> SubstitutionConflictReason.VALIDATION_FAILED
            }
        }
    }

    private fun mapProgramViolations(violations: List<ProgramViolation>): List<SubstitutionConflictReason> {
        if (violations.isEmpty()) return listOf(SubstitutionConflictReason.VALIDATION_FAILED)
        return violations.map { violation ->
            when (violation.code) {
                ProgramViolationCode.WEEKLY_ALLOWANCE_EXCEEDED ->
                    SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED
                ProgramViolationCode.DURATION_OUT_OF_BOUNDS,
                ProgramViolationCode.DURATION_ESTIMATE_MISMATCH ->
                    SubstitutionConflictReason.DURATION_EXCEEDED
                ProgramViolationCode.PRESCRIPTION_TYPE_MISMATCH,
                ProgramViolationCode.PRESCRIPTION_SHAPE_MISMATCH ->
                    SubstitutionConflictReason.TYPE_INCOMPATIBLE
                ProgramViolationCode.MISSING_APPROVED_METADATA ->
                    SubstitutionConflictReason.METADATA_NOT_ACCEPTED
                ProgramViolationCode.DUPLICATE_EXERCISE_IN_SESSION ->
                    SubstitutionConflictReason.ALREADY_IN_SESSION
                ProgramViolationCode.EXPLICIT_CONSTRAINT_VIOLATED ->
                    if (violation.detail?.startsWith("CONDITION:") == true) {
                        SubstitutionConflictReason.CONDITION_INCOMPATIBLE
                    } else {
                        SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE
                    }
                else -> SubstitutionConflictReason.VALIDATION_FAILED
            }
        }
    }

    private companion object {
        const val DEFAULT_SET_SECONDS = 45
    }
}
