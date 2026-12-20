package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import wallcrawl.elopenmike.com.core.model.ConditionPrescriptionBounds
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SelectedCondition
import wallcrawl.elopenmike.com.core.model.SessionConditionContext
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.AdaptationState
import wallcrawl.elopenmike.com.core.model.EffortTarget
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePerformanceHistory
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.RestClass
import wallcrawl.elopenmike.com.core.model.RestTargetSource
import wallcrawl.elopenmike.com.core.model.TrainingProgramState
import wallcrawl.elopenmike.com.core.model.TrainingProgramStatePolicyVersion
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class DefaultExercisePrescriptionFactoryTest {

    @Test fun rememberedWeightRespectsExplicitBaselineAndCurrentConditionBound() {
        val exercise = syntheticApprovedExercise("press", "Chest")
        val context = ConditionPlannerFixtures.context(ordinaryExercises = listOf(exercise),
            bounds = ConditionPrescriptionBounds(maxLoadKg = 15.0)).copy(
            trainingProgramState = programState(AdaptationState.UNCALIBRATED),
            rememberedWorkingWeights = mapOf(exercise.id to 20.0))
        assertThat(factory.create(exercise, context).targetWeight).isEqualTo(15.0)
        val explicit = context.copy(userProfile = context.userProfile.copy(
            confirmedStartingLoads = mapOf(exercise.id to 12.0)))
        assertThat(factory.create(exercise, explicit).targetWeight).isEqualTo(12.0)
    }

    @Test
    fun supportiveRecommendationCannotReplaceOrdinaryProgressionReference() {
        val exercise = syntheticApprovedExercise("press", "Chest")
        val initial = WorkoutGenerationContext(userProfile = UserProfile(preferredUnit = WeightUnit.KG,
            confirmedStartingLoads = mapOf(exercise.id to 40.0)),
            trainingProgramState = programState(AdaptationState.UNCALIBRATED))
        val baseline = factory.createDecision(exercise, initial)
        val sessions = listOf(progressionSession("one", exercise.id, baseline.prescription, 10_000),
            progressionSession("two", exercise.id, baseline.prescription, 20_000),
            progressionSession("support", exercise.id, baseline.prescription.copy(
                purpose = wallcrawl.elopenmike.com.core.model.PrescriptionPurpose.SUPPORTIVE), 25_000))
        val result = factory.createDecision(exercise, initial.copy(progressionHistory = sessions,
            historyAsOfTimestamp = 30_000, recentRecommendationRecords = mapOf("support" to
                progressionRecord("support", listOf(baseline.copy(baseConfigurationDigest = "b".repeat(64)))))))
        assertThat(result.reason).isEqualTo(wallcrawl.elopenmike.com.core.model.ProgressionReason.ADVANCED)
        assertThat(result.sourceSessionIds).containsExactly("one", "two").inOrder()
    }

    @Test
    fun supportiveRecordedLoadNeverReplacesOrdinaryWorkingLoad() {
        val exercise = syntheticApprovedExercise("press", "Chest")
        val initial = WorkoutGenerationContext(userProfile = UserProfile(preferredUnit = WeightUnit.KG,
            confirmedStartingLoads = mapOf(exercise.id to 40.0)),
            trainingProgramState = programState(AdaptationState.UNCALIBRATED))
        val prescription = factory.create(exercise, initial)
        val ordinary = progressionSession("ordinary", exercise.id, prescription, 10_000)
        val supportive = progressionSession("supportive", exercise.id,
            prescription.copy(targetWeight = 90.0, purpose = wallcrawl.elopenmike.com.core.model.PrescriptionPurpose.SUPPORTIVE), 20_000)
        val context = initial.copy(recentWorkoutHistory = listOf(ordinary, supportive),
            progressionHistory = listOf(ordinary, supportive), historyAsOfTimestamp = 30_000)
        val ordinaryPurpose = supportive.copy(exercises = supportive.exercises.map { ex -> ex.copy(
            prescription = ex.prescription.copy(purpose = wallcrawl.elopenmike.com.core.model.PrescriptionPurpose.ORDINARY)) })
        val allOrdinary = context.copy(recentWorkoutHistory = listOf(ordinary, ordinaryPurpose),
            progressionHistory = listOf(ordinary, ordinaryPurpose))
        assertThat(allOrdinary.recordedWorkLoad(exercise.id, ExerciseType.WEIGHT_REPS)).isEqualTo(90.0)
        assertThat(RecommendationContextIdentity.of(context)).isNotEqualTo(RecommendationContextIdentity.of(allOrdinary))
        assertThat(context.recordedWorkLoad(exercise.id, ExerciseType.WEIGHT_REPS)).isEqualTo(40.0)
        assertThat(factory.create(exercise, context).targetWeight).isEqualTo(40.0)
        assertThat(context.copy(recentWorkoutHistory = listOf(supportive)).recordedWorkLoad(exercise.id, ExerciseType.WEIGHT_REPS)).isNull()
    }

    @Test fun conditionOrdinaryBoundsApplyAfterGuidanceAndKeepCoherentReceipt() {
        val context = ConditionPlannerFixtures.context(bounds = ConditionPrescriptionBounds(
            minSets = 2, maxSets = 2, minReps = 4, maxReps = 5, minRestSeconds = 91, maxRestSeconds = 91))
        val decision = DefaultExercisePrescriptionFactory().createDecision(ConditionPlannerFixtures.ordinary, context)
        assertThat(decision.prescription.targetSets).isEqualTo(2)
        assertThat(decision.prescription.repRange).isEqualTo(RepRange(5, 5))
        assertThat(decision.prescription.restSeconds).isEqualTo(91)
        assertThat(decision.referencePrescription).isEqualTo(decision.prescription)
        assertThat(decision.axis).isNull()
    }

    @Test fun conditionExecutionAndPresenceChangeOrdinaryContinuity() {
        val context = ConditionPlannerFixtures.context()
        val factory = DefaultExercisePrescriptionFactory()
        val original = factory.createDecision(ConditionPlannerFixtures.ordinary, context).baseConfigurationDigest
        val changed = factory.createDecision(ConditionPlannerFixtures.ordinary, ConditionPlannerFixtures.context(execution = "changed-execution")).baseConfigurationDigest
        assertThat(changed).isNotEqualTo(original)
        val noConditions = factory.createDecision(ConditionPlannerFixtures.ordinary,
            context.copy(conditionPlanning = ConditionPlanningResult.NotApplicable)).baseConfigurationDigest
        assertThat(noConditions).isNotEqualTo(original)
    }

    @Test fun conditionMinimumLoadNeverInventsConfirmation() {
        val exercise = syntheticApprovedExercise(id = "ordinary", directPrimaryMuscle = "Chest")
        val context = ConditionPlannerFixtures.context(ordinaryExercises = listOf(exercise),
            bounds = ConditionPrescriptionBounds(minLoadKg = 2.0))
        val error = assertThrows(WorkoutValidationException::class.java) { factory.createDecision(exercise, context) }
        assertThat(error.conditionReasons.map { it.reason }).containsExactly("unconfirmed-load")
    }

    @Test fun conditionBoundCannotOverrideExistingStateDoseCap() {
        val context = ConditionPlannerFixtures.context(bounds = ConditionPrescriptionBounds(minSets = 4))
            .copy(trainingProgramState = programState(AdaptationState.RETURNING))
        val error = assertThrows(WorkoutValidationException::class.java) { factory.createDecision(ConditionPlannerFixtures.ordinary, context) }
        assertThat(error.conditionReasons.map { it.reason }).containsExactly("incompatible-ordinary-dose")
    }

    @Test fun conditionProgressionPermissionAndBoundsApplyAfterEligibleProgression() {
        val exercise = syntheticApprovedExercise(id = "ordinary", directPrimaryMuscle = "Chest")
        fun context(allow: Boolean, maxKg: Double? = null) = ConditionPlannerFixtures.context(
            ordinaryExercises = listOf(exercise), allowProgression = allow,
            bounds = ConditionPrescriptionBounds(maxLoadKg = maxKg),
            profile = UserProfile(preferredUnit = WeightUnit.KG, confirmedStartingLoads = mapOf(exercise.id to 10.0),
                activeConditions = listOf(SelectedCondition("fictional-condition", 1, emptyMap())))
        ).copy(trainingProgramState = programState(AdaptationState.UNCALIBRATED))
        for (allow in listOf(false, true)) {
            val initial = context(allow)
            val base = factory.createDecision(exercise, initial)
            val sessions = listOf(progressionSession("one", exercise.id, base.prescription, 10_000), progressionSession("two", exercise.id, base.prescription, 20_000))
            val progressed = factory.createDecision(exercise, initial.copy(progressionHistory = sessions, historyAsOfTimestamp = 30_000))
            assertThat(progressed.prescription.targetWeight).isEqualTo(if (allow) 12.5 else 10.0)
            if (!allow) assertThat(progressed.axis).isNull()
        }
        val bounded = context(true, 11.0)
        val base = factory.createDecision(exercise, bounded)
        val sessions = listOf(progressionSession("one", exercise.id, base.prescription, 10_000), progressionSession("two", exercise.id, base.prescription, 20_000))
        val result = factory.createDecision(exercise, bounded.copy(progressionHistory = sessions, historyAsOfTimestamp = 30_000))
        assertThat(result.prescription.targetWeight).isEqualTo(11.0)
        assertThat(result.referencePrescription).isEqualTo(result.prescription)
        assertThat(result.axis).isNull()
    }

    @Test fun conditionCheckTimeAndNotDueStateDoNotResetOrdinaryContinuity() {
        val context = ConditionPlannerFixtures.context()
        val ready = context.conditionPlanning as ConditionPlanningResult.Ready
        val frozen = ready.context
        val later = SessionConditionContext(frozen.formatVersion, frozen.policyVersion,
            frozen.selectedConditions, frozen.sourceSupportVersions, frozen.appliedRules,
            frozen.consumedScheduleEvidence.map { it.copy(checkedAtTimestamp = it.checkedAtTimestamp + 1) }, frozen.consumedReassessmentEventIds)
        val changed = context.copy(conditionPlanning = ConditionPlanningResult.Ready(ready.ordinaryRules, ready.supportive, later, ready.weightUnit))
        val notDue = ConditionPlannerFixtures.context(exposures = listOf(ConditionExposure("manual", "supportive", ConditionPlannerFixtures.now - 1)))
        assertThat(factory.createDecision(ConditionPlannerFixtures.ordinary, changed).baseConfigurationDigest)
            .isEqualTo(factory.createDecision(ConditionPlannerFixtures.ordinary, context).baseConfigurationDigest)
        assertThat(factory.createDecision(ConditionPlannerFixtures.ordinary, notDue).baseConfigurationDigest)
            .isEqualTo(factory.createDecision(ConditionPlannerFixtures.ordinary, context).baseConfigurationDigest)
    }

    @Test fun conditionSameLabelChangedContentCannotReuseOrdinaryContinuity() {
        val current = ConditionPlannerFixtures.context()
        val changed = ConditionPlannerFixtures.context(supportContentSha256 = "d".repeat(64))
        assertThat(factory.createDecision(ConditionPlannerFixtures.ordinary, changed).baseConfigurationDigest)
            .isNotEqualTo(factory.createDecision(ConditionPlannerFixtures.ordinary, current).baseConfigurationDigest)
    }

    @Test fun conditionMinimumMatchingEngineStepStillDoesNotAuthorizeProgression() {
        val exercise = syntheticApprovedExercise(id = "ordinary", directPrimaryMuscle = "Chest")
        val context = ConditionPlannerFixtures.context(ordinaryExercises = listOf(exercise), allowProgression = false,
            bounds = ConditionPrescriptionBounds(minLoadKg = 12.5),
            profile = UserProfile(preferredUnit = WeightUnit.KG, confirmedStartingLoads = mapOf(exercise.id to 10.0),
                activeConditions = listOf(SelectedCondition("fictional-condition", 1, emptyMap()))))
            .copy(trainingProgramState = programState(AdaptationState.UNCALIBRATED))
        val ordinary = factory.createDecision(exercise, context.copy(conditionPlanning = ConditionPlanningResult.NotApplicable)).prescription
        val sessions = listOf(progressionSession("one", exercise.id, ordinary, 10_000), progressionSession("two", exercise.id, ordinary, 20_000))
        val result = factory.createDecision(exercise, context.copy(progressionHistory = sessions, historyAsOfTimestamp = 30_000))
        assertThat(result.prescription.targetWeight).isEqualTo(12.5)
        assertThat(result.axis).isNull()
        assertThat(result.reason).isEqualTo(wallcrawl.elopenmike.com.core.model.ProgressionReason.HOLD_AT_BOUND)
        assertThat(result.referencePrescription).isEqualTo(result.prescription)
    }

    private val factory = DefaultExercisePrescriptionFactory()
    private val context = WorkoutGenerationContext(
        userProfile = UserProfile(goals = setOf(FitnessGoal.GENERAL_FITNESS))
    )

    @Test
    fun noHistoryAndNoConfirmedBaseline_doesNotPrescribeLoad_inLbs() {
        // Regression guard: barbell-bench-press used to fabricate 135.0 (lbs) here.
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(preferredUnit = WeightUnit.LBS)

        val prescription = factory.create(
            benchPress,
            WorkoutGenerationContext(userProfile = profile)
        )

        assertThat(prescription.targetWeight).isNull()
    }

    @Test
    fun noHistoryAndNoConfirmedBaseline_doesNotPrescribeLoad_inKg() {
        // Regression guard: the old fabricated 135.0 must not resurface unit-mislabeled
        // as 135 kg either -- the unsafe default must be gone in every unit.
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(preferredUnit = WeightUnit.KG)

        val prescription = factory.create(
            benchPress,
            WorkoutGenerationContext(userProfile = profile)
        )

        assertThat(prescription.targetWeight).isNull()
    }

    @Test
    fun confirmedBaseline_withNonFiniteOrNegativeValue_isIgnoredRatherThanPropagated() {
        // Task 1's repository validation already rejects these before they can be
        // persisted, but the factory must not trust a WorkoutGenerationContext built
        // directly (e.g. by another caller or a test) and propagate NaN/negative math
        // into a prescription.
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")

        listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -10.0).forEach { invalid ->
            val profile = UserProfile(
                preferredUnit = WeightUnit.LBS,
                confirmedStartingLoads = mapOf("barbell-bench-press" to invalid)
            )

            val prescription = factory.create(
                benchPress,
                WorkoutGenerationContext(userProfile = profile)
            )

            assertThat(prescription.targetWeight).isNull()
        }
    }

    @Test
    fun confirmedBaseline_isUsedInTheProfilesUnit() {
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(
            preferredUnit = WeightUnit.KG,
            confirmedStartingLoads = mapOf("barbell-bench-press" to 40.0)
        )

        val prescription = factory.create(
            benchPress,
            WorkoutGenerationContext(userProfile = profile)
        )

        assertThat(prescription.targetWeight).isEqualTo(40.0)
    }

    @Test
    fun priorHistory_takesPrecedenceOverConfirmedBaseline_andHoldsWeightWithNoCompletedSets() {
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(
            goals = setOf(FitnessGoal.GENERAL_FITNESS),
            preferredUnit = WeightUnit.KG,
            confirmedStartingLoads = mapOf("barbell-bench-press" to 40.0)
        )
        val historyContext = WorkoutGenerationContext(
            userProfile = profile,
            exerciseHistory = mapOf(
                "barbell-bench-press" to ExercisePerformanceHistory(
                    exerciseId = "barbell-bench-press",
                    lastWeight = 60.0,
                    lastReps = 8,
                    bestEstimated1RM = 75.0,
                    recentSets = emptyList()
                )
            )
        )

        val prescription = factory.create(benchPress, historyContext)

        assertThat(prescription.targetWeight).isEqualTo(60.0)
    }

    @Test
    fun historyProgression_incrementsWeightByFivePoundsWhenTopOfRepRangeWasReached_inLbs() {
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(
            goals = setOf(FitnessGoal.GENERAL_FITNESS),
            preferredUnit = WeightUnit.LBS
        )
        val historyContext = WorkoutGenerationContext(
            userProfile = profile,
            exerciseHistory = mapOf(
                "barbell-bench-press" to completedTopOfRangeHistory(lastWeight = 100.0)
            )
        )

        val prescription = factory.create(benchPress, historyContext)

        assertThat(prescription.targetWeight).isEqualTo(105.0)
    }

    @Test
    fun historyProgression_incrementsWeightByTwoPointFiveKilogramsWhenTopOfRepRangeWasReached_inKg() {
        val benchPress = exercise(ExerciseType.WEIGHT_REPS).copy(id = "barbell-bench-press")
        val profile = UserProfile(
            goals = setOf(FitnessGoal.GENERAL_FITNESS),
            preferredUnit = WeightUnit.KG
        )
        val historyContext = WorkoutGenerationContext(
            userProfile = profile,
            exerciseHistory = mapOf(
                "barbell-bench-press" to completedTopOfRangeHistory(lastWeight = 40.0)
            )
        )

        val prescription = factory.create(benchPress, historyContext)

        assertThat(prescription.targetWeight).isEqualTo(42.5)
    }

    /**
     * Recent completed sets that all reached the top of the general-fitness rep range
     * (12 reps) so the factory's progression logic increments rather than holds.
     */
    private fun completedTopOfRangeHistory(lastWeight: Double) = ExercisePerformanceHistory(
        exerciseId = "barbell-bench-press",
        lastWeight = lastWeight,
        lastReps = 12,
        bestEstimated1RM = lastWeight * 1.3,
        recentSets = listOf(
            WorkoutSet(
                workoutExerciseId = "workout-exercise",
                setNumber = 1,
                exerciseType = ExerciseType.WEIGHT_REPS,
                completedReps = 12,
                completedWeight = lastWeight,
                isCompleted = true
            )
        )
    )

    @Test
    fun create_returnsStructurallyValidDefaultsForEveryCatalogExerciseType() {
        val prescriptions = ExerciseType.entries.associateWith { type ->
            factory.create(exercise(type), context)
        }

        assertThat(prescriptions.getValue(ExerciseType.WEIGHT_REPS).repRange).isNotNull()
        assertThat(prescriptions.getValue(ExerciseType.BODYWEIGHT_REPS).repRange).isNotNull()
        assertThat(prescriptions.getValue(ExerciseType.ASSISTED_BODYWEIGHT).repRange).isNotNull()
        assertThat(prescriptions.getValue(ExerciseType.DURATION).targetDurationSeconds)
            .isEqualTo(45)
        assertThat(prescriptions.getValue(ExerciseType.DISTANCE_DURATION).targetDurationSeconds)
            .isEqualTo(600)
        assertThat(prescriptions.values.map { it.exerciseType })
            .containsExactlyElementsIn(ExerciseType.entries)
    }

    @Test
    fun create_usesShorterDurationAndOneSetForStretch() {
        val stretch = exercise(ExerciseType.DURATION).copy(isStretch = true)

        val prescription = factory.create(stretch, context)

        assertThat(prescription.targetSets).isEqualTo(1)
        assertThat(prescription.targetDurationSeconds).isEqualTo(30)
    }

    @Test
    fun create_hybridGoals_prescribesStrengthForCompoundsAndHypertrophyForAccessories() {
        val compoundExercise = exercise(ExerciseType.WEIGHT_REPS).copy(
            id = "barbell-bench-press",
            programming = wallcrawl.elopenmike.com.core.model.ExerciseProgrammingMetadata(
                requiredEquipmentCombinations = listOf(listOf(wallcrawl.elopenmike.com.core.model.StandardEquipment.BARBELL)),
                movementPattern = wallcrawl.elopenmike.com.core.model.MovementPattern.HORIZONTAL_PUSH,
                difficulty = wallcrawl.elopenmike.com.core.model.Difficulty.INTERMEDIATE,
                mechanics = wallcrawl.elopenmike.com.core.model.MechanicsType.COMPOUND,
                recommendedRepRange = wallcrawl.elopenmike.com.core.model.RepRange(4, 6),
                fatigueScore = 8,
                progressionType = wallcrawl.elopenmike.com.core.model.ProgressionType.LOAD,
                coachingSummary = "Keep bar path controlled."
            )
        )
        val isolationExercise = exercise(ExerciseType.WEIGHT_REPS).copy(
            id = "dumbbell-fly",
            programming = wallcrawl.elopenmike.com.core.model.ExerciseProgrammingMetadata(
                requiredEquipmentCombinations = listOf(listOf(wallcrawl.elopenmike.com.core.model.StandardEquipment.DUMBBELL)),
                movementPattern = wallcrawl.elopenmike.com.core.model.MovementPattern.HORIZONTAL_PUSH,
                difficulty = wallcrawl.elopenmike.com.core.model.Difficulty.BEGINNER,
                mechanics = wallcrawl.elopenmike.com.core.model.MechanicsType.ISOLATION,
                recommendedRepRange = wallcrawl.elopenmike.com.core.model.RepRange(8, 12),
                fatigueScore = 3,
                progressionType = wallcrawl.elopenmike.com.core.model.ProgressionType.REPETITIONS_THEN_LOAD,
                coachingSummary = "Control the stretch."
            )
        )
        val hybridProfile = UserProfile(
            goals = setOf(FitnessGoal.STRENGTH, FitnessGoal.BUILD_MUSCLE)
        )
        val hybridContext = WorkoutGenerationContext(userProfile = hybridProfile)

        val compoundPrescription = factory.create(compoundExercise, hybridContext)
        val isolationPrescription = factory.create(isolationExercise, hybridContext)

        // Compound gets heavy Strength sets & rep range
        assertThat(compoundPrescription.targetSets).isEqualTo(4)
        assertThat(compoundPrescription.repRange?.min).isEqualTo(4)
        assertThat(compoundPrescription.repRange?.max).isEqualTo(6)
        assertThat(compoundPrescription.restSeconds).isEqualTo(120)

        // Isolation gets Hypertrophy sets & rep range
        assertThat(isolationPrescription.targetSets).isEqualTo(3)
        assertThat(isolationPrescription.repRange?.min).isEqualTo(8)
        assertThat(isolationPrescription.repRange?.max).isEqualTo(12)
        assertThat(isolationPrescription.restSeconds).isEqualTo(90)
    }

    @Test
    fun create_extendedBreakOverOneYear_capsSetsToTwoAndUsesReentryRepRange() {
        val compoundExercise = exercise(ExerciseType.WEIGHT_REPS).copy(
            id = "barbell-bench-press",
            programming = wallcrawl.elopenmike.com.core.model.ExerciseProgrammingMetadata(
                requiredEquipmentCombinations = listOf(listOf(wallcrawl.elopenmike.com.core.model.StandardEquipment.BARBELL)),
                movementPattern = wallcrawl.elopenmike.com.core.model.MovementPattern.HORIZONTAL_PUSH,
                difficulty = wallcrawl.elopenmike.com.core.model.Difficulty.INTERMEDIATE,
                mechanics = wallcrawl.elopenmike.com.core.model.MechanicsType.COMPOUND,
                recommendedRepRange = wallcrawl.elopenmike.com.core.model.RepRange(4, 6),
                fatigueScore = 8,
                progressionType = wallcrawl.elopenmike.com.core.model.ProgressionType.LOAD,
                coachingSummary = "Keep bar path controlled."
            )
        )
        val multiYearBreakProfile = UserProfile(
            goals = setOf(FitnessGoal.STRENGTH),
            returningAfterBreakWeeks = 104 // 2 years off
        )
        val context = WorkoutGenerationContext(userProfile = multiYearBreakProfile)

        val prescription = factory.create(compoundExercise, context)

        // A configured product cap, not a claim about physiological protection.
        assertThat(prescription.targetSets).isEqualTo(2)
        // Rep range uses introductory 6–8 reps rather than heavy 4–6 grinders
        assertThat(prescription.repRange?.min).isEqualTo(6)
        assertThat(prescription.repRange?.max).isEqualTo(8)
    }

    @Test
    fun create_moderateBreak_scalesSetsConservatively() {
        val compoundExercise = exercise(ExerciseType.WEIGHT_REPS).copy(
            id = "barbell-bench-press",
            programming = wallcrawl.elopenmike.com.core.model.ExerciseProgrammingMetadata(
                requiredEquipmentCombinations = listOf(listOf(wallcrawl.elopenmike.com.core.model.StandardEquipment.BARBELL)),
                movementPattern = wallcrawl.elopenmike.com.core.model.MovementPattern.HORIZONTAL_PUSH,
                difficulty = wallcrawl.elopenmike.com.core.model.Difficulty.INTERMEDIATE,
                mechanics = wallcrawl.elopenmike.com.core.model.MechanicsType.COMPOUND,
                recommendedRepRange = wallcrawl.elopenmike.com.core.model.RepRange(4, 6),
                fatigueScore = 8,
                progressionType = wallcrawl.elopenmike.com.core.model.ProgressionType.LOAD,
                coachingSummary = "Keep bar path controlled."
            )
        )
        val moderateBreakProfile = UserProfile(
            goals = setOf(FitnessGoal.STRENGTH),
            returningAfterBreakWeeks = 12 // ~3 months off
        )
        val context = WorkoutGenerationContext(userProfile = moderateBreakProfile)

        val prescription = factory.create(compoundExercise, context)

        // Capped to 3 sets instead of full 4
        assertThat(prescription.targetSets).isEqualTo(3)
    }

    @Test
    fun noProgramState_returnsTheExactLegacyPrescriptionWithoutGuidance() {
        val legacy = exercise(ExerciseType.WEIGHT_REPS).copy(id = "legacy-press")

        val prescription = factory.create(
            legacy,
            WorkoutGenerationContext(
                userProfile = UserProfile(goals = setOf(FitnessGoal.GENERAL_FITNESS))
            )
        )

        assertThat(prescription.targetSets).isEqualTo(3)
        assertThat(prescription.repRange).isEqualTo(wallcrawl.elopenmike.com.core.model.RepRange(10, 12))
        assertThat(prescription.targetWeight).isNull()
        assertThat(prescription.restSeconds).isEqualTo(90)
        assertThat(prescription.effortTarget).isNull()
        assertThat(prescription.restClass).isNull()
        assertThat(prescription.restTargetSource).isNull()
    }

    @Test
    fun reviewedProgramState_appliesGuidanceWithoutChangingConfirmedLoad() {
        val exercise = syntheticApprovedExercise(
            id = "reviewed-press",
            directPrimaryMuscle = "Chest"
        )
        val profile = UserProfile(
            goals = setOf(FitnessGoal.BUILD_MUSCLE),
            confirmedStartingLoads = mapOf(exercise.id to 40.0)
        )

        val prescription = factory.create(
            exercise,
            WorkoutGenerationContext(
                userProfile = profile,
                trainingProgramState = programState(AdaptationState.RETURNING)
            )
        )

        assertThat(prescription.targetSets).isEqualTo(2)
        assertThat(prescription.targetWeight).isEqualTo(40.0)
        assertThat(prescription.effortTarget).isEqualTo(EffortTarget(2, 4))
        assertThat(prescription.restClass).isEqualTo(RestClass.MODERATE)
        assertThat(prescription.restTargetSource).isEqualTo(RestTargetSource.PRODUCT_POLICY)
    }

    @Test
    fun reviewedHistoryWithoutEffort_doesNotUseTheLegacyIncrement() {
        val exercise = syntheticApprovedExercise(
            id = "barbell-bench-press",
            directPrimaryMuscle = "Chest"
        )
        val context = WorkoutGenerationContext(
            userProfile = UserProfile(
                goals = setOf(FitnessGoal.GENERAL_FITNESS),
                preferredUnit = WeightUnit.KG
            ),
            exerciseHistory = mapOf(exercise.id to completedTopOfRangeHistory(40.0)),
            trainingProgramState = programState(AdaptationState.UNCALIBRATED)
        )

        val recorded = progressionSession(
            "recorded", exercise.id,
            factory.create(exercise, context.copy(userProfile = context.userProfile.copy(
                confirmedStartingLoads = mapOf(exercise.id to 40.0)
            ))),
            10_000
        ).let { session ->
            session.copy(exercises = session.exercises.map { instance ->
                instance.copy(sets = instance.sets.map { it.copy(rir = null, feltManageable = null) })
            })
        }
        assertThat(factory.create(exercise, context.copy(
            recentWorkoutHistory = listOf(recorded), progressionHistory = listOf(recorded),
            historyAsOfTimestamp = 20_000
        )).targetWeight).isEqualTo(40.0)
    }

    @Test
    fun reviewedComparableFeedback_advancesOneLoadStep_withoutLegacyStacking() {
        val exercise = syntheticApprovedExercise(id = "barbell-bench-press", directPrimaryMuscle = "Chest")
        val initial = WorkoutGenerationContext(
            userProfile = UserProfile(
                goals = setOf(FitnessGoal.GENERAL_FITNESS), preferredUnit = WeightUnit.LBS,
                confirmedStartingLoads = mapOf(exercise.id to 100.0)
            ),
            trainingProgramState = programState(AdaptationState.UNCALIBRATED)
        )
        val baseline = factory.create(exercise, initial)
        val sessions = listOf(
            progressionSession("one", exercise.id, baseline, 10_000, WeightUnit.LBS),
            progressionSession("two", exercise.id, baseline, 20_000, WeightUnit.LBS)
        )
        val context = initial.copy(
            progressionHistory = sessions, historyAsOfTimestamp = 30_000,
            exerciseHistory = mapOf(exercise.id to completedTopOfRangeHistory(100.0))
        )
        val result = factory.create(exercise, context)
        assertThat(result.targetWeight).isWithin(1e-8).of(
            100.0 + wallcrawl.elopenmike.com.core.model.convertWeight(2.5, WeightUnit.KG, WeightUnit.LBS)
        )
        assertThat(result.copy(targetWeight = baseline.targetWeight)).isEqualTo(baseline)
    }

    @Test
    fun dumbbellExerciseUsesConfiguredRackStep_whileBarbellExerciseIgnoresDumbbellRack() {
        val catalogProjection = PlannerFixtureContextFactory().bundledCatalogProjection()
        val catalog = catalogProjection.exercises.associateBy { it.id }
        val rack = wallcrawl.elopenmike.com.core.model.DumbbellRack(
            WeightUnit.LBS, listOf(10.0, 15.0, 20.0, 25.0, 30.0)
        )
        val dumbbellPress = catalog.getValue("dumbbell-bench-press")
        val barbellPress = catalog.getValue("barbell-bench-press")
        val reviewVersion = dumbbellPress.acceptedMetadata()!!.provenance.policyVersion
        val state = TrainingProgramState(
            policyVersion = TrainingProgramStatePolicyVersion.PROGRAM_STATE_V2,
            adaptationState = AdaptationState.UNCALIBRATED,
            weeklyLedger = WeeklyDoseLedger(
                policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
                weekStartEpochDay = MONDAY_EPOCH_DAY,
                timeZoneId = "UTC",
                catalogVersion = SYNTHETIC_CATALOG_VERSION,
                reviewPolicyVersion = reviewVersion,
                directPrimarySets = emptyMap(),
                secondaryInvolvement = emptyMap(),
                unattributedWorkSets = emptyMap()
            )
        )

        val dbInitial = WorkoutGenerationContext(
            userProfile = UserProfile(
                goals = setOf(FitnessGoal.GENERAL_FITNESS),
                preferredUnit = WeightUnit.LBS,
                confirmedStartingLoads = mapOf(dumbbellPress.id to 20.0),
                dumbbellRack = rack
            ),
            catalogVersion = SYNTHETIC_CATALOG_VERSION,
            reviewPolicyVersion = reviewVersion,
            trainingProgramState = state
        )
        val dbBaseline = factory.create(dumbbellPress, dbInitial)
        val dbSessions = listOf(
            progressionSession("one", dumbbellPress.id, dbBaseline, 10_000, WeightUnit.LBS),
            progressionSession("two", dumbbellPress.id, dbBaseline, 20_000, WeightUnit.LBS)
        )
        val dbResult = factory.createDecision(
            dumbbellPress,
            dbInitial.copy(progressionHistory = dbSessions, historyAsOfTimestamp = 30_000)
        )
        assertThat(dbResult.reason).isEqualTo(wallcrawl.elopenmike.com.core.model.ProgressionReason.ADVANCED)
        assertThat(dbResult.prescription.targetWeight).isEqualTo(25.0)

        val bbInitial = WorkoutGenerationContext(
            userProfile = UserProfile(
                goals = setOf(FitnessGoal.GENERAL_FITNESS),
                preferredUnit = WeightUnit.LBS,
                confirmedStartingLoads = mapOf(barbellPress.id to 20.0),
                dumbbellRack = rack
            ),
            catalogVersion = SYNTHETIC_CATALOG_VERSION,
            reviewPolicyVersion = reviewVersion,
            trainingProgramState = state
        )
        val bbBaseline = factory.create(barbellPress, bbInitial)
        val bbSessions = listOf(
            progressionSession("one", barbellPress.id, bbBaseline, 10_000, WeightUnit.LBS),
            progressionSession("two", barbellPress.id, bbBaseline, 20_000, WeightUnit.LBS)
        )
        val bbResult = factory.createDecision(
            barbellPress,
            bbInitial.copy(progressionHistory = bbSessions, historyAsOfTimestamp = 30_000)
        )
        assertThat(bbResult.reason).isEqualTo(wallcrawl.elopenmike.com.core.model.ProgressionReason.ADVANCED)
        assertThat(bbResult.prescription.targetWeight).isWithin(1e-8).of(
            20.0 + wallcrawl.elopenmike.com.core.model.convertWeight(2.5, WeightUnit.KG, WeightUnit.LBS)
        )
    }

    @Test
    fun offerDoesNotReduceSets_acceptanceDoes_andReturningGuidanceRemains() {
        val exercise = syntheticApprovedExercise(id = "reviewed-press", directPrimaryMuscle = "Chest")
        val context = WorkoutGenerationContext(
            userProfile = UserProfile(goals = setOf(FitnessGoal.GENERAL_FITNESS)),
            trainingProgramState = programState(AdaptationState.RETURNING)
        )
        val baseline = factory.create(exercise, context)
        val offered = wallcrawl.elopenmike.com.core.model.DeloadChoice(
            wallcrawl.elopenmike.com.core.model.DeloadOffer("offer", wallcrawl.elopenmike.com.core.model.DeloadSource.EXPLICIT_REQUEST, DeloadOfferPolicy.VERSION),
            wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus.OFFERED, 1
        )
        fun withChoice(status: wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus) = context.copy(
            deloadPreferences = wallcrawl.elopenmike.com.core.model.DeloadPreferences(
                context.userProfile.id, 1, offered.copy(status = status)
            )
        )
        assertThat(factory.create(exercise, withChoice(wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus.OFFERED)))
            .isEqualTo(baseline)
        assertThat(factory.create(exercise, withChoice(wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus.DECLINED)))
            .isEqualTo(baseline)
        assertThat(factory.create(exercise, withChoice(wallcrawl.elopenmike.com.core.model.DeloadChoiceStatus.ACCEPTED)))
            .isEqualTo(baseline.copy(targetSets = 1))
    }

    @Test
    fun exhaustedReviewedDose_throwsTypedResultInsteadOfReturningZeroSets() {
        val exercise = syntheticApprovedExercise(
            id = "reviewed-press",
            directPrimaryMuscle = "Chest"
        )
        val profile = UserProfile(goals = setOf(FitnessGoal.BUILD_MUSCLE))
        val context = WorkoutGenerationContext(
            userProfile = profile,
            trainingProgramState = programState(
                adaptationState = AdaptationState.RETURNING,
                directPrimarySets = mapOf("Chest" to 6)
            )
        )

        val error = assertThrows(TrainingPolicyResultException::class.java) {
            factory.create(exercise, context)
        }

        assertThat(error.result).isEqualTo(
            TrainingPolicyResult.NoGuidance(
                TrainingPolicyNoGuidanceReason.WEEKLY_DIRECT_PRIMARY_ALLOWANCE_EXHAUSTED
            )
        )
    }

    private fun programState(
        adaptationState: AdaptationState,
        directPrimarySets: Map<String, Int> = emptyMap()
    ) = TrainingProgramState(
        policyVersion = TrainingProgramStatePolicyVersion.PROGRAM_STATE_V1,
        adaptationState = adaptationState,
        weeklyLedger = WeeklyDoseLedger(
            policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
            weekStartEpochDay = MONDAY_EPOCH_DAY,
            timeZoneId = "UTC",
            catalogVersion = SYNTHETIC_CATALOG_VERSION,
            reviewPolicyVersion = 1,
            directPrimarySets = directPrimarySets,
            secondaryInvolvement = emptyMap(),
            unattributedWorkSets = emptyMap()
        )
    )

    private fun exercise(type: ExerciseType) = Exercise(
        id = "unreviewed-${type.name.lowercase()}",
        name = type.name,
        primaryMuscles = listOf("Core"),
        listedEquipment = listOf("Bodyweight"),
        type = type,
        programming = null
    )
}
