package wallcrawl.elopenmike.com.core.ai

import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.AutomaticEligibilityResult
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.GeneratedExercise
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.MechanicsType
import wallcrawl.elopenmike.com.core.model.MovementPattern
import wallcrawl.elopenmike.com.core.model.PriorityLevel
import wallcrawl.elopenmike.com.core.model.BreakDurationHelper
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutRationaleSpec
import wallcrawl.elopenmike.com.core.model.WorkoutRankingReason
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import java.util.concurrent.atomic.AtomicInteger
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.ConditionViolation
import wallcrawl.elopenmike.com.core.model.ConditionRuleEffect
import wallcrawl.elopenmike.com.core.model.ConditionPrescriptionDecision
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.ProgressionDecision
import wallcrawl.elopenmike.com.core.model.ProgressionReason
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.convertWeight

/**
 * Rule-based on-device workout planner: the tier that always works.
 *
 * Selects structured workouts from user goals, muscle priorities, and time budget, STRICTLY
 * from [WorkoutGenerationContext.allowedExercises]. No model is involved; when a generative
 * tier is added this stays as its fallback, so its output must be good on its own.
 */
class FakeWorkoutPlanner(
    private val prescriptionFactory: DefaultExercisePrescriptionFactory =
        DefaultExercisePrescriptionFactory(),
    private val difficultyRankingPolicy: ExerciseDifficultyRankingPolicy =
        ExerciseDifficultyRankingPolicy(),
    private val capabilityPreferenceRankingPolicy: CapabilityPreferenceRankingPolicy =
        CapabilityPreferenceRankingPolicy(),
    private val supportedRegressionRankingPolicy: SupportedRegressionRankingPolicy =
        SupportedRegressionRankingPolicy()
) : WorkoutPlanner {

    private val generationCounter = AtomicInteger(0)

    override suspend fun generateWorkout(context: WorkoutGenerationContext): GeneratedWorkout {
        context.validatedProgramSession()
        val planning = context.conditionPlanning
        if (planning is ConditionPlanningResult.Blocked) conditionPlanningFailure(planning.reasons)
        val ready = planning as? ConditionPlanningResult.Ready
        fun refuse(reason: String): Nothing = conditionPlanningFailure(listOf(ConditionViolation(
            reason, ready?.context?.selectedConditions.orEmpty().map { it.conditionId }.toSet())))
        if (!context.userProfile.demandRestrictions.recognizesReports) refuse("legacy-condition-report")
        val supportive = ready?.let { supportiveExercises(context, it) }.orEmpty()
        val reservedIds = supportive.map { it.exerciseId }.toSet()
        val budgetSeconds = context.effectiveWorkoutDurationMinutes.toLong() * 60L
        val supportiveSeconds = WorkoutDurationEstimator.estimateSeconds(supportive)
        if (ready != null && supportiveSeconds >= budgetSeconds) refuse("insufficient-duration")
        val plannerAllowed = context.allowedExercises.filterNot(Exercise::isCustom)
        val eligible = if (context.userProfile.demandRestrictions.active) {
            val policy = ConditionPlanningPolicy()
            plannerAllowed.filter { policy.ordinaryEligible(it, context.userProfile, context.automaticEligibilityResult != null) }
        } else plannerAllowed
        val candidates = if (ready == null) eligible else eligible.filter {
            it.id in ready.ordinaryRules && it.id !in reservedIds
        }
        if (ready != null && candidates.isEmpty()) refuse("insufficient-ordinary-focus")
        if (candidates.isEmpty()) {
            val reviewedFailure =
                (context.automaticEligibilityResult as? AutomaticEligibilityResult.NoCandidates)
                    ?.failure
            throw WorkoutValidationException(
                message = "Cannot generate workout: no allowed candidate exercises available.",
                failure = if (reviewedFailure != null) {
                    WorkoutPlanningFailure.REVIEWED_ELIGIBILITY_NO_CANDIDATES
                } else {
                    WorkoutPlanningFailure.NO_CANDIDATES
                },
                automaticEligibilityFailure = reviewedFailure
            )
        }
        val generationIndex = context.regenerationIndex ?: if (context.programInput != null) 0 else generationCounter.getAndIncrement()
        require(generationIndex >= 0) { "Generation index must not be negative." }
        val splitType = try {
            determineSplit(context, generationIndex, candidates)
        } catch (error: WorkoutValidationException) {
            if (ready != null) refuse("insufficient-ordinary-focus") else throw error
        }

        val selectionContext = if (ready == null) context else context.copy(
            preferredWorkoutDurationMinutes = ((budgetSeconds - supportiveSeconds) / 60L).toInt(),
            sessionOverrides = context.sessionOverrides.copy(durationMinutes = null)
        )
        val selection = selectExercisesForSplit(splitType, candidates, selectionContext)
        val selectedExercises = selection.exercises.toMutableList()
        if (ready != null) {
            val constraints = context.programConstraints
            val patterns = selectedExercises.mapNotNull { it.acceptedMetadata()?.movementPattern ?: it.programming?.movementPattern }.toSet()
            val families = selectedExercises.mapNotNull { it.acceptedMetadata()?.progressionFamily }
            if (!patterns.containsAll(constraints.requiredMovementPatterns) ||
                constraints.uniqueProgressionFamilies && families.distinct().size != families.size ||
                selectedExercises.map { it.id }.distinct().size != selectedExercises.size
            ) refuse("insufficient-ordinary-constraints")
        }
        val prescriptionDecisions = selectedExercises.map { prescriptionFactory.createDecision(it, context) }.toMutableList()
        val conditionDecisions = mutableListOf<ConditionPrescriptionDecision>()
        val phases = if (ready == null && context.phaseExercises.isNotEmpty() && context.sessionOverrides.effectiveIncludePhases) {
            val minimumWorkSeconds = WorkoutDurationEstimator.estimateSeconds(prescriptionDecisions.map {
                GeneratedExercise(it.exerciseId, it.prescription.copy(targetSets = 1))
            })
            val selectedPhases = WorkoutPhasePolicy.select(context, selectedExercises, budgetSeconds - minimumWorkSeconds)
            fitOrdinaryBudget(selectedExercises, prescriptionDecisions, null,
                budgetSeconds - WorkoutDurationEstimator.estimateSeconds(selectedPhases), splitType, context)
            selectedPhases
        } else {
            if (ready == null && context.sessionOverrides.durationMinutes != null) {
                fitOrdinaryBudget(selectedExercises, prescriptionDecisions, null, budgetSeconds, splitType, context)
            }
            emptyList()
        }
        if (ready != null) {
            fitOrdinaryBudget(selectedExercises, prescriptionDecisions, ready, budgetSeconds - supportiveSeconds, splitType, context)
            selectedExercises.zip(prescriptionDecisions).forEach { (exercise, decision) ->
                when (val applied = ConditionPlanningPolicy().applyOrdinary(exercise, decision.prescription, ready)) {
                    is ConditionPrescriptionResult.Blocked -> conditionPlanningFailure(applied.reasons)
                    is ConditionPrescriptionResult.Applied -> conditionDecisions += applied.decisions
                }
            }
            ready.supportive.forEach { support ->
                val rules = ready.context.appliedRules.filter { it.exerciseIdentity.exerciseId == support.exerciseId && it.purpose == PrescriptionPurpose.SUPPORTIVE }
                if (rules.isEmpty() || rules.map { it.reference }.toSet() != support.sourceRuleReferences ||
                    rules.any { it.executionIdentity != support.executionIdentity || it.exerciseIdentity != rules.first().exerciseIdentity }
                ) refuse("support-identity-mismatch")
                conditionDecisions += ConditionPrescriptionDecision(rules.first().exerciseIdentity,
                    PrescriptionPurpose.SUPPORTIVE, support.executionIdentity, support.sourceRuleReferences)
            }
        }
        val ordinary = selectedExercises.zip(prescriptionDecisions).map { (exercise, decision) ->
            GeneratedExercise(exercise.id, decision.prescription, exercise.programming?.coachingSummary.orEmpty())
        }
        val generatedExerciseList = phases.filter { it.prescription.purpose == PrescriptionPurpose.WARMUP } +
            ordinary + supportive + phases.filter { it.prescription.purpose == PrescriptionPurpose.COOLDOWN }
        if (ready != null) {
            val violations = generatedExerciseList.flatMap { ConditionPlanningPolicy().validate(it, ready) }
            if (violations.isNotEmpty()) conditionPlanningFailure(violations)
            if (WorkoutDurationEstimator.estimateSeconds(generatedExerciseList) > budgetSeconds) refuse("insufficient-duration")
        }

        val breakWeeks = context.userProfile.returningAfterBreakWeeks
        val isLongBreak = breakWeeks >= 52
        val isMediumBreak = breakWeeks in 4..51

        val goals = context.fitnessGoals.ifEmpty { setOf(context.fitnessGoal) }
        val focusMuscles = extractFocusMuscles(selectedExercises)
        val estimatedDuration = WorkoutDurationEstimator.estimateMinutes(generatedExerciseList)
        val breakRange = BreakDurationHelper.findMatchingRange(breakWeeks)
        // Ordered by the enum rather than by set iteration, so the same profile always
        // produces the same title and the same explanation.
        val orderedGoals = FitnessGoal.entries.filter { it in goals }

        val rationale = when {
            isLongBreak -> WorkoutRationaleSpec.ReEntryRamp(breakRange)
            isMediumBreak -> WorkoutRationaleSpec.BreakRecovery(orderedGoals, breakRange)
            else -> WorkoutRationaleSpec.GoalFocus(orderedGoals, focusMuscles)
        }

        val removedIds = selection.exercises.map { it.id }.toSet() - selectedExercises.map { it.id }.toSet()
        val rankingReasons = selection.rankingReasons.filter { reason ->
            when (reason) {
                is WorkoutRankingReason.SupportedRegressionPreference ->
                    reason.preferredExerciseId !in removedIds && reason.sourceExerciseId !in removedIds
                is WorkoutRankingReason.TrainingFrequencyRecencyPreference ->
                    reason.preferredExerciseId !in removedIds && reason.alternativeExerciseId !in removedIds
            }
        }
        return GeneratedWorkout(
            title = WorkoutTitleSpec(
                split = splitType,
                emphasis = emphasisFor(goals),
                isReEntry = isLongBreak
            ),
            focusMuscles = focusMuscles,
            estimatedDurationMinutes = estimatedDuration,
            exercises = generatedExerciseList,
            rationale = rationale,
            rankingReasons = rankingReasons,
            progressionDecisions = prescriptionDecisions.takeIf { context.trainingProgramState != null }.orEmpty(),
            unavailableFocusMuscles = unavailableFocusMuscles(context, candidates),
            generationIndex = generationIndex,
            conditionDecisions = conditionDecisions
        )
    }

    private fun supportiveExercises(
        context: WorkoutGenerationContext,
        ready: ConditionPlanningResult.Ready
    ): List<GeneratedExercise> {
        fun refuse(reason: String): Nothing = conditionPlanningFailure(listOf(ConditionViolation(
            reason, ready.context.selectedConditions.map { it.conditionId }.toSet())))
        if (ready.weightUnit != context.preferredUnits) refuse("weight-unit-mismatch")
        val evidence = ready.context.consumedScheduleEvidence
        val authored = evidence.associate { item ->
            val reference = item.reference
            val record = context.conditionSupport?.records?.get(reference.conditionId)
            val case = record?.cases?.singleOrNull { it.id == reference.caseId }
            val rule = case?.rules?.singleOrNull { it.id == reference.ruleId }
            val selection = ready.context.selectedConditions.singleOrNull { it.conditionId == reference.conditionId }
            if (record?.contentVersion != reference.supportVersion || record.policyVersion != reference.policyVersion ||
                selection == null || selection.contextSchemaVersion != record.contextSchemaVersion ||
                case == null || !case.requiredAnswers.all { (id, value) -> selection.answers[id] == value } ||
                rule?.effect != ConditionRuleEffect.PRESCRIBE_SUPPORTIVE || rule.schedule == null
            ) refuse("unresolved-support-schedule")
            if (rule.schedule.sessionsPerWeek > context.trainingFrequencyDaysPerWeek) refuse("insufficient-training-frequency")
            reference to rule
        }
        if (ready.supportive.map { it.exerciseId }.distinct().size != ready.supportive.size) refuse("duplicate-support")
        return ready.supportive.map { support ->
            if (support.sourceRuleReferences.any { reference ->
                    val rule = authored[reference]
                    rule == null || rule.exerciseIdentity.exerciseId != support.exerciseId ||
                        rule.executionIdentity != support.executionIdentity || rule.schedule != support.schedule ||
                        rule.supportivePrescription != support.prescription
                }) refuse("support-identity-mismatch")
            GeneratedExercise(support.exerciseId, support.prescription.copy(
                targetWeight = support.prescription.targetWeight?.let { convertWeight(it, WeightUnit.KG, ready.weightUnit) },
                targetAssistanceWeight = support.prescription.targetAssistanceWeight?.let { convertWeight(it, WeightUnit.KG, ready.weightUnit) }
            ))
        }
    }

    private fun fitOrdinaryBudget(
        exercises: MutableList<Exercise>,
        decisions: MutableList<ProgressionDecision>,
        ready: ConditionPlanningResult.Ready?,
        seconds: Long,
        split: WorkoutSplit,
        context: WorkoutGenerationContext
    ) {
        fun total() = WorkoutDurationEstimator.estimateSeconds(decisions.map { GeneratedExercise(it.exerciseId, it.prescription) })
        // Reduce surplus sets before considering removal of an optional exercise.
        for (index in decisions.indices.reversed()) {
            val decision = decisions[index]
            val minimum = ready?.ordinaryRules?.getValue(decision.exerciseId)?.bounds?.minSets ?: 1
            val reference = if (ready != null) decision.prescription else decision.referencePrescription
            var prescription = decision.prescription
            while (total() > seconds && prescription.targetSets > minimum) {
                prescription = reference.copy(targetSets = prescription.targetSets - 1)
                decisions[index] = decision.copy(reason = ProgressionReason.HOLD_VALIDATION_REPAIR, axis = null,
                    referencePrescription = reference, prescription = prescription, sourceSessionIds = emptyList())
            }
        }
        for (index in exercises.indices.reversed()) {
            if (total() <= seconds) break
            val remaining = exercises.filterIndexed { position, _ -> position != index }
            val patterns = remaining.mapNotNull { it.acceptedMetadata()?.movementPattern ?: it.programming?.movementPattern }.toSet()
            // Removal cannot introduce duplicate IDs/families; focus and required movements must survive.
            if (remaining.any { split.trainsAsFocus(it) } && patterns.containsAll(context.programConstraints.requiredMovementPatterns)) {
                exercises.removeAt(index)
                decisions.removeAt(index)
            }
        }
        if (total() <= seconds) return
        if (ready != null) conditionPlanningFailure(listOf(ConditionViolation(
            "insufficient-duration", ready.context.selectedConditions.map { it.conditionId }.toSet())))
        throw WorkoutValidationException("Required training cannot fit the target duration.",
            WorkoutPlanningFailure.INSUFFICIENT_DURATION)
    }

    /**
     * The high-priority muscles nothing available trains as its own purpose.
     *
     * Reported rather than papered over: the session above is a truthfully labelled
     * alternative, and the user is owed the reason their emphasis is missing from it. This
     * covers both shapes of the problem — a preferred split that nothing can fill, and a
     * split that is fillable while the specific priority inside it is not.
     *
     * Sorted by canonical name, so the order never depends on map iteration or on the
     * device language. Priorities stay soft; nothing here relaxes equipment, exclusion or
     * capability constraints to make a muscle available.
     *
     * Capped at the same three entries [extractFocusMuscles] reports, and for a stronger
     * reason than symmetry: the rendered sentence is stored as the started session's notes,
     * and a restored archive may legitimately carry up to 2,000 profile-supplied priority
     * keys of up to 200 characters each. Uncapped, one such profile would produce notes past
     * the archive's own length limit and break the user's next export.
     */
    private fun unavailableFocusMuscles(
        context: WorkoutGenerationContext,
        candidates: List<Exercise>
    ): List<String> = context.musclePriorities
        .filterValues { it == PriorityLevel.HIGH }
        .keys
        .filterNot { muscle -> candidates.any { it.trainsAsFocus(muscle) } }
        .sorted()
        .take(MAX_REPORTED_MUSCLES)

    private fun determineSplit(
        context: WorkoutGenerationContext,
        generationIndex: Int,
        candidates: List<Exercise>
    ): WorkoutSplit {
        val highPriorityMuscles = context.musclePriorities
            .filter { it.value == PriorityLevel.HIGH }
            .keys

        val preferred = WorkoutSplit.entries.filter { split ->
            highPriorityMuscles.any { it in split.targetMuscles }
        }

        // Only rotate onto splits this profile can actually fill, and fall back to any
        // fillable split when the preferred ones are not. Preferring a split the equipment
        // cannot train and then failing would strand the user: the choice is deterministic,
        // so every retry lands on the same empty split.
        if (candidates.none { it.isStrengthWork() }) {
            throw WorkoutValidationException(
                message = "Every available candidate is cardio or mobility work.",
                failure = WorkoutPlanningFailure.NO_STRENGTH_CANDIDATES
            )
        }

        context.sessionOverrides.targetSplit?.let { requestedSplit ->
            if (candidates.any { requestedSplit.trainsAsFocus(it) }) {
                return requestedSplit
            }
            throw WorkoutValidationException(
                message = "Requested split ${requestedSplit.name} has no fillable candidates for this profile.",
                failure = WorkoutPlanningFailure.NO_CANDIDATES_FOR_ANY_SPLIT
            )
        }

        // Fillable means genuinely trainable, not merely mentioned. A split whose only
        // matches are descriptive secondary muscles cannot be filled with the work its name
        // promises, so it never enters the rotation — see [trainsAsFocus].
        fun List<WorkoutSplit>.fillable() =
            filter { split -> candidates.any { split.trainsAsFocus(it) } }
        val trainable = preferred.fillable().ifEmpty { WorkoutSplit.DEFAULT_ROTATION.fillable() }
        if (trainable.isEmpty()) {
            throw WorkoutValidationException(
                message = "No available exercise trains any split for this profile.",
                failure = WorkoutPlanningFailure.NO_CANDIDATES_FOR_ANY_SPLIT
            )
        }

        return trainable[rotationSeed(context, generationIndex).mod(trainable.size)]
    }

    /**
     * Advances the split from one training day to the next.
     *
     * The in-memory counter alone resets whenever the process is killed, so a user who
     * opens the app once a day would see the first split every day. Completed workouts
     * carry ordinary rotation across restarts; explicit program slots replace that base.
     * The counter still varies within a session so
     * regenerating offers something different.
     */
    private fun rotationSeed(context: WorkoutGenerationContext, generationIndex: Int): Long =
        (context.programInput?.position?.slotOrdinal ?: context.completedWorkoutCount).toLong() + generationIndex

    private fun selectExercisesForSplit(
        split: WorkoutSplit,
        candidates: List<Exercise>,
        context: WorkoutGenerationContext
    ): ExerciseSelection {
        // A candidate that trains none of the split's muscles is not a substitute for one that
        // does. Widening back to the whole catalog is what used to hand a Push day whatever
        // sorted first. `canFill` is a superset of the fillability rule `determineSplit`
        // already applied, so the candidate that made this split fillable is always here.
        val matchingCandidates = candidates.filter { split.canFill(it) }

        val exerciseCountTarget = when {
            context.effectiveWorkoutDurationMinutes <= 35 -> 3
            context.effectiveWorkoutDurationMinutes <= 55 -> 5
            else -> 6
        }
        val compoundSlots = minOf(3, exerciseCountTarget - 1)
        val reviewedEligibilityEnabled = context.automaticEligibilityResult != null
        val capabilityPenalties = capabilityPreferenceRankingPolicy.penalties(
            candidateExerciseIds = matchingCandidates.map(Exercise::id),
            automaticEligibilityResult = context.automaticEligibilityResult,
            capabilityEvidence = context.capabilityEvidence
        )
        val supportedRegressionPreferences = supportedRegressionRankingPolicy.preferences(
            candidates = matchingCandidates,
            automaticEligibilityResult = context.automaticEligibilityResult,
            capabilityEvidence = context.capabilityEvidence
        )
        val preferredMuscles = context.schedulingEvidence
            ?.takeIf { reviewedEligibilityEnabled }
            ?.let { TrainingFrequencyRecencyPolicy().preferredMuscles(it, context.trainingFrequencyDaysPerWeek) }
            .orEmpty()
        // Precomputed once, shared by both passes and the regression counterfactual.
        val schedulingPreferences = matchingCandidates.filter {
            it.acceptedMetadata()?.directPrimaryMuscle in preferredMuscles
        }.mapTo(hashSetOf(), Exercise::id)

        val selectionTrace = selectExercises(
            split = split,
            matchingCandidates = matchingCandidates,
            exerciseCountTarget = exerciseCountTarget,
            compoundSlots = compoundSlots,
            context = context,
            reviewedEligibilityEnabled = reviewedEligibilityEnabled,
            capabilityPenalties = capabilityPenalties,
            supportedRegressionPreferences = supportedRegressionPreferences,
            schedulingPreferences = schedulingPreferences
        )
        val result = selectionTrace.exercises
        val baselineResult = if (supportedRegressionPreferences.isEmpty()) {
            selectionTrace
        } else {
            selectExercises(
                split = split,
                matchingCandidates = matchingCandidates,
                exerciseCountTarget = exerciseCountTarget,
                compoundSlots = compoundSlots,
                context = context,
                reviewedEligibilityEnabled = reviewedEligibilityEnabled,
                capabilityPenalties = capabilityPenalties,
                supportedRegressionPreferences = emptyMap(),
                schedulingPreferences = schedulingPreferences
            )
        }
        val schedulingBaseline = if (schedulingPreferences.isEmpty()) selectionTrace else selectExercises(
            split, matchingCandidates, exerciseCountTarget, compoundSlots, context,
            reviewedEligibilityEnabled, capabilityPenalties, supportedRegressionPreferences, emptySet()
        )

        check(result.any { split.trainsAsFocus(it) }) {
            "Split ${split.name} was selected without an exercise that trains it as a focus."
        }
        return ExerciseSelection(
            exercises = result,
            rankingReasons = appliedRankingReasons(
                candidates = matchingCandidates,
                context = context,
                selectedExercises = selectionTrace,
                baselineExercises = baselineResult,
                split = split,
                capabilityPenalties = capabilityPenalties,
                supportedRegressionPreferences = supportedRegressionPreferences
            ) + appliedSchedulingReasons(
                split, context, selectionTrace, schedulingBaseline,
                capabilityPenalties, supportedRegressionPreferences, schedulingPreferences
            )
        )
    }

    private fun selectExercises(
        split: WorkoutSplit,
        matchingCandidates: List<Exercise>,
        exerciseCountTarget: Int,
        compoundSlots: Int,
        context: WorkoutGenerationContext,
        reviewedEligibilityEnabled: Boolean,
        capabilityPenalties: Map<String, Int>,
        supportedRegressionPreferences: Map<String, List<SupportedRegressionPreference>>,
        schedulingPreferences: Set<String>
    ): SelectionTrace {
        val compounds = chooseCompounds(
                split = split,
                candidates = matchingCandidates,
                slots = compoundSlots,
                context = context,
                reviewedEligibilityEnabled = reviewedEligibilityEnabled,
                capabilityPenalties = capabilityPenalties,
                supportedRegressionPreferences = supportedRegressionPreferences,
                schedulingPreferences = schedulingPreferences
            )
        val accessories = mutableListOf<Exercise>()

        // Fill the remaining slots from every matching exercise. Programming metadata
        // influences ordering but never prevents an otherwise valid exercise from selection.
        val remainingSlots = exerciseCountTarget - compounds.size
        if (remainingSlots > 0) {
            accessories.addAll(
                matchingCandidates
                .filterNot { it in compounds }
                .sortedWith(
                    accessoryOrder(
                        split = split,
                        context = context,
                        reviewedEligibilityEnabled = reviewedEligibilityEnabled,
                        capabilityPenalties = capabilityPenalties,
                        supportedRegressionPreferences = supportedRegressionPreferences,
                        schedulingPreferences = schedulingPreferences
                    )
                )
                .take(remainingSlots)
            )
        }
        return SelectionTrace(compounds = compounds, accessories = accessories)
    }

    /**
     * Picks the heavy work a session is built around.
     *
     * Ordering is by what the exercise trains and how much it demands, because taking
     * candidates in catalog order means taking them alphabetically: a push day led with
     * Arnold Press and a bench dip while the bench press and overhead press sat unused.
     * One exercise per movement pattern keeps the session from becoming three of the
     * same lift.
     */
    private fun chooseCompounds(
        split: WorkoutSplit,
        candidates: List<Exercise>,
        slots: Int,
        context: WorkoutGenerationContext,
        reviewedEligibilityEnabled: Boolean,
        capabilityPenalties: Map<String, Int>,
        supportedRegressionPreferences: Map<String, List<SupportedRegressionPreference>>,
        schedulingPreferences: Set<String>
    ): List<Exercise> {
        if (slots <= 0) return emptyList()
        val compounds = candidates
            .filter { it.programming?.mechanics == MechanicsType.COMPOUND }
            .sortedWith(
                compareByDescending<Exercise> { split.trainsAsFocus(it) }
                    .thenBy { context.userProfile.demandRestrictions.ranksLower(it.id) }
                    .thenBy { capabilityPenalties.getValue(it.id) }
                    .thenBy { if (it.id in supportedRegressionPreferences) 0 else 1 }
                    .thenBy {
                        difficultyRankingPolicy.aboveExperiencePenalty(
                            exercise = it,
                            experienceLevel = context.experienceLevel,
                            reviewedEligibilityEnabled = reviewedEligibilityEnabled
                        )
                    }
                    .thenBy { if (it.id in schedulingPreferences) 0 else 1 }
                    .thenByDescending { it.programming?.fatigueScore ?: 0 }
                    .thenBy { it.id }
            )

        val chosen = mutableListOf<Exercise>()
        val usedPatterns = mutableSetOf<MovementPattern>()
        for (exercise in compounds) {
            if (chosen.size == slots) break
            val pattern = exercise.programming?.movementPattern
            if (pattern != null && !usedPatterns.add(pattern)) continue
            chosen.add(exercise)
        }
        // A split may not offer `slots` distinct patterns; take the best of what is left.
        for (exercise in compounds) {
            if (chosen.size == slots) break
            if (exercise !in chosen) chosen.add(exercise)
        }
        return chosen
    }

    /**
     * Orders the work that fills the rest of the session.
     *
     * Exercises that train the split directly come before ones that only brush against it,
     * and isolation work comes before more compounds: the heavy work is already chosen, so
     * another squat pattern adds fatigue where an accessory adds the volume that was missing.
     */
    private fun accessoryOrder(
        split: WorkoutSplit,
        context: WorkoutGenerationContext,
        reviewedEligibilityEnabled: Boolean,
        capabilityPenalties: Map<String, Int>,
        supportedRegressionPreferences: Map<String, List<SupportedRegressionPreference>>,
        schedulingPreferences: Set<String>
    ): Comparator<Exercise> =
        compareByDescending<Exercise> { split.trainsAsFocus(it) }
            .thenBy { context.userProfile.demandRestrictions.ranksLower(it.id) }
            .thenByDescending { it.programming?.mechanics == MechanicsType.ISOLATION }
            .thenByDescending { it.programming != null }
            .thenBy { capabilityPenalties.getValue(it.id) }
            .thenBy { if (it.id in supportedRegressionPreferences) 0 else 1 }
            .thenBy {
                difficultyRankingPolicy.aboveExperiencePenalty(
                    exercise = it,
                    experienceLevel = context.experienceLevel,
                    reviewedEligibilityEnabled = reviewedEligibilityEnabled
                )
            }
            .thenBy { if (it.id in schedulingPreferences) 0 else 1 }
            .thenByDescending { it.programming?.fatigueScore ?: 0 }
            .thenBy { it.id }

    /**
     * One deterministic inversion witness per preferred selected exercise (at most six).
     * Compare the same full selection with only scheduling disabled, within the same pass.
     * Tier equality and the lower-order comparison rule out incidental pattern/fill movement.
     */
    private fun appliedSchedulingReasons(
        split: WorkoutSplit,
        context: WorkoutGenerationContext,
        selected: SelectionTrace,
        baseline: SelectionTrace,
        capabilityPenalties: Map<String, Int>,
        regressions: Map<String, List<SupportedRegressionPreference>>,
        preferred: Set<String>
    ): List<WorkoutRankingReason> {
        val evidence = context.schedulingEvidence ?: return emptyList()
        return listOf(selected.compounds to baseline.compounds, selected.accessories to baseline.accessories)
            .flatMap { (pass, baselinePass) ->
                pass.mapIndexedNotNull { position, target ->
                    if (target.id !in preferred) return@mapIndexedNotNull null
                    val oldPosition = baselinePass.indexOfFirst { it.id == target.id }
                        .takeIf { it >= 0 } ?: baselinePass.size
                    if (position >= oldPosition) return@mapIndexedNotNull null
                    val witness = baselinePass.take(oldPosition).firstOrNull { alternative ->
                        val newPosition = pass.indexOfFirst { it.id == alternative.id }
                            .takeIf { it >= 0 } ?: pass.size
                        alternative.id !in preferred && position < newPosition &&
                            // An accessory cannot claim a cross-pass compound displacement.
                            (pass !== selected.accessories ||
                                (alternative !in selected.compounds && target !in baseline.compounds)) &&
                            context.userProfile.demandRestrictions.ranksLower(target.id) ==
                                context.userProfile.demandRestrictions.ranksLower(alternative.id) &&
                            target.sharesStrongerRankingTierWith(alternative, split, capabilityPenalties) &&
                            (target.id in regressions) == (alternative.id in regressions) &&
                            difficultyRankingPolicy.aboveExperiencePenalty(target, context.experienceLevel, true) ==
                                difficultyRankingPolicy.aboveExperiencePenalty(alternative, context.experienceLevel, true) &&
                            compareValuesBy(target, alternative,
                                { -(it.programming?.fatigueScore ?: 0) }, { it.id }) > 0
                    } ?: return@mapIndexedNotNull null
                    val primary = requireNotNull(target.acceptedMetadata()).directPrimaryMuscle
                    WorkoutRankingReason.TrainingFrequencyRecencyPreference(
                        preferredExerciseId = target.id,
                        alternativeExerciseId = witness.id,
                        directPrimaryMuscle = primary,
                        daysPerWeek = context.trainingFrequencyDaysPerWeek,
                        daysSinceLastPractice = (evidence.todayEpochDay -
                            evidence.practiceDates.getValue(primary).last()).toInt()
                    )
                }
            }
    }

    private fun appliedRankingReasons(
        split: WorkoutSplit,
        candidates: List<Exercise>,
        context: WorkoutGenerationContext,
        selectedExercises: SelectionTrace,
        baselineExercises: SelectionTrace,
        capabilityPenalties: Map<String, Int>,
        supportedRegressionPreferences: Map<String, List<SupportedRegressionPreference>>
    ): List<WorkoutRankingReason> {
        return supportedRegressionPreferences.entries
            .flatMap { (targetId, preferences) ->
                val targetIsCompound = selectedExercises.compounds.any { it.id == targetId }
                val selectedPass = if (targetIsCompound) {
                    selectedExercises.compounds
                } else {
                    selectedExercises.accessories.takeIf { pass ->
                        pass.any { it.id == targetId }
                    } ?: return@flatMap emptyList()
                }
                val baselinePass = if (targetIsCompound) {
                    baselineExercises.compounds
                } else {
                    baselineExercises.accessories
                }
                val targetSelectedPosition = selectedPass.indexOfFirst { it.id == targetId }
                val targetBaselinePosition = baselinePass.indexOfFirst { it.id == targetId }
                    .takeIf { it >= 0 }
                    ?: baselinePass.size
                if (targetSelectedPosition >= targetBaselinePosition) {
                    return@flatMap emptyList()
                }

                preferences.mapNotNull { preference ->
                    val source = candidates.firstOrNull {
                        it.id == preference.sourceExerciseId
                    } ?: return@mapNotNull null
                    val target = candidates.first { it.id == targetId }
                    val sourceBaselinePosition = baselinePass.indexOfFirst {
                        it.id == preference.sourceExerciseId
                    }
                    if (!targetIsCompound && selectedExercises.compounds.any {
                            it.id == preference.sourceExerciseId
                        }) {
                        return@mapNotNull null
                    }
                    val sourceSelectedPosition = selectedPass.indexOfFirst {
                        it.id == preference.sourceExerciseId
                    }.takeIf { it >= 0 } ?: selectedPass.size
                    val applied = sourceBaselinePosition in 0 until targetBaselinePosition &&
                        context.userProfile.demandRestrictions.ranksLower(target.id) ==
                            context.userProfile.demandRestrictions.ranksLower(source.id) &&
                        source.sharesStrongerRankingTierWith(
                            other = target,
                            split = split,
                            capabilityPenalties = capabilityPenalties
                        ) &&
                        targetSelectedPosition < sourceSelectedPosition
                    if (!applied) return@mapNotNull null

                    WorkoutRankingReason.SupportedRegressionPreference(
                        preferredExerciseId = preference.preferredExerciseId,
                        sourceExerciseId = preference.sourceExerciseId,
                        capability = preference.capability
                    )
                }
            }
    }

    private fun Exercise.sharesStrongerRankingTierWith(
        other: Exercise,
        split: WorkoutSplit,
        capabilityPenalties: Map<String, Int>
    ): Boolean {
        if (split.trainsAsFocus(this) != split.trainsAsFocus(other)) return false
        if (capabilityPenalties.getValue(id) != capabilityPenalties.getValue(other.id)) {
            return false
        }

        val bothCompounds = programming?.mechanics == MechanicsType.COMPOUND &&
            other.programming?.mechanics == MechanicsType.COMPOUND
        if (bothCompounds) return true

        return (programming?.mechanics == MechanicsType.ISOLATION) ==
            (other.programming?.mechanics == MechanicsType.ISOLATION) &&
            (programming != null) == (other.programming != null)
    }


    private fun emphasisFor(goals: Set<FitnessGoal>): WorkoutEmphasis = when {
        FitnessGoal.STRENGTH in goals && FitnessGoal.BUILD_MUSCLE in goals ->
            WorkoutEmphasis.POWER_AND_HYPERTROPHY
        FitnessGoal.STRENGTH in goals && FitnessGoal.ATHLETIC_PERFORMANCE in goals ->
            WorkoutEmphasis.POWER_AND_PERFORMANCE
        FitnessGoal.FAT_LOSS in goals && FitnessGoal.ATHLETIC_PERFORMANCE in goals ->
            WorkoutEmphasis.ATHLETIC_CONDITIONING
        FitnessGoal.BUILD_MUSCLE in goals && FitnessGoal.FAT_LOSS in goals ->
            WorkoutEmphasis.HYPERTROPHY_AND_DEFINITION
        FitnessGoal.BUILD_MUSCLE in goals -> WorkoutEmphasis.HYPERTROPHY
        FitnessGoal.STRENGTH in goals -> WorkoutEmphasis.POWER_AND_STRENGTH
        FitnessGoal.ATHLETIC_PERFORMANCE in goals -> WorkoutEmphasis.AGILITY_AND_EXPLOSIVENESS
        FitnessGoal.FAT_LOSS in goals -> WorkoutEmphasis.HIGH_DENSITY_CIRCUIT
        FitnessGoal.GENERAL_FITNESS in goals -> WorkoutEmphasis.ATHLETIC_FOUNDATION
        else -> WorkoutEmphasis.CONDITIONING
    }

    /**
     * The muscle line the card shows under the title, and what the session records.
     *
     * Reads the same own-purpose muscles the focus contract does, so the reviewed path
     * names the approved direct primary rather than the broad legacy list. Whole-program
     * validation holds this line to the plan, and it could not do that against a second
     * classification.
     */
    private fun extractFocusMuscles(exercises: List<Exercise>): List<String> {
        return exercises
            .flatMap { it.focusMuscles() }
            .distinct()
            .take(MAX_REPORTED_MUSCLES)
    }

    private companion object {
        /** How many muscle names a card line or explanation may carry. */
        const val MAX_REPORTED_MUSCLES = 3
    }

    private data class ExerciseSelection(
        val exercises: List<Exercise>,
        val rankingReasons: List<WorkoutRankingReason>
    )

    private data class SelectionTrace(
        val compounds: List<Exercise>,
        val accessories: List<Exercise>
    ) {
        val exercises: List<Exercise> = compounds + accessories
    }
}
