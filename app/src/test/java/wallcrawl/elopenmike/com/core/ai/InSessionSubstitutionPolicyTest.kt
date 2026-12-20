package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.AdaptationState
import wallcrawl.elopenmike.com.core.model.AppliedConditionRule
import wallcrawl.elopenmike.com.core.model.CapabilityLevel
import wallcrawl.elopenmike.com.core.model.ConditionExerciseIdentity
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.ConditionRuleReference
import wallcrawl.elopenmike.com.core.model.ConditionText
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.MovementCapabilities
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.ReviewedExerciseLink
import wallcrawl.elopenmike.com.core.model.SelectedCondition
import wallcrawl.elopenmike.com.core.model.SessionConditionContext
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidatesResult
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionEmptyReason
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.TrainingProgramState
import wallcrawl.elopenmike.com.core.model.TrainingProgramStatePolicyVersion
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class InSessionSubstitutionPolicyTest {

    private val projection = PlannerFixtureContextFactory().bundledCatalogProjection()
    private val bundledExercises = projection.exercises
    private val bundledById = bundledExercises.associateBy(Exercise::id)
    private val catalog = InMemoryExerciseCatalog(bundledExercises)
    private val validator = ProgramValidator(GeneratedWorkoutValidator(catalog))
    private val policy = InSessionSubstitutionPolicy(validator)

    @Test
    fun returnsRankedProgramValidatorCheckedAlternativesFromApprovedEdges() = runTest {
        val profile = fullGymProfile(confirmedLoads = mapOf("cable-curl" to 30.0))
        val session = activeSession(
            exercises = listOf(openExercise("ex-1", "bicep-curl", sets = 3))
        )
        val context = contextFor(profile, AdaptationState.BUILD)

        val first = policy.evaluate(session, "ex-1", bundledExercises, context)
        val replay = policy.evaluate(session, "ex-1", bundledExercises, context)

        assertThat(first).isInstanceOf(SubstitutionCandidatesResult.Ready::class.java)
        assertThat(replay).isEqualTo(first)
        val ready = first as SubstitutionCandidatesResult.Ready
        assertThat(ready.candidates.map { it.exercise.id })
            .containsExactly("cable-curl", "barbell-bicep-curl")
            .inOrder()
        val cable = ready.candidates.first()
        assertThat(cable.openSetCount).isEqualTo(3)
        assertThat(cable.prescription.targetWeight).isEqualTo(30.0)
        assertThat(cable.reasonCodes).containsAtLeast(
            SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE,
            SubstitutionReasonCode.SAME_PRIMARY_MUSCLE,
            SubstitutionReasonCode.SAME_MOVEMENT_PATTERN,
            SubstitutionReasonCode.WITHIN_WEEKLY_ALLOWANCE,
            SubstitutionReasonCode.WITHIN_REMAINING_DURATION,
            SubstitutionReasonCode.PRESERVED_SESSION_CONSTRAINTS,
            SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE
        )
        // Candidate without prior/confirmed load never inherits the replaced exercise's weight.
        val barbell = ready.candidates[1]
        assertThat(barbell.prescription.targetWeight).isNull()
    }

    @Test
    fun failsClosedWhenAuthoredSubstitutionEdgePointsToDraftTarget() = runTest {
        val profile = fullGymProfile()
        val session = activeSession(
            exercises = listOf(openExercise("ex-1", "seated-row", sets = 3))
        )
        val context = contextFor(profile, AdaptationState.BUILD)

        val result = policy.evaluate(session, "ex-1", bundledExercises, context)

        assertThat(result).isInstanceOf(SubstitutionCandidatesResult.Conflict::class.java)
        val conflict = result as SubstitutionCandidatesResult.Conflict
        assertThat(conflict.reasons).containsExactly(SubstitutionConflictReason.METADATA_NOT_ACCEPTED)
    }

    @Test
    fun filtersCandidatesByEquipmentAndReportsConflictWhenNoTargetEquipmentOwned() = runTest {
        val cableAndDb = fullGymProfile(equipment = listOf(StandardEquipment.DUMBBELL, StandardEquipment.CABLE))
        val session = activeSession(listOf(openExercise("ex-1", "bicep-curl", sets = 3)))

        val partial = policy.evaluate(session, "ex-1", bundledExercises, contextFor(cableAndDb, AdaptationState.BUILD))
        assertThat((partial as SubstitutionCandidatesResult.Ready).candidates.map { it.exercise.id })
            .containsExactly("cable-curl")

        val dbOnly = fullGymProfile(equipment = listOf(StandardEquipment.DUMBBELL))
        val none = policy.evaluate(session, "ex-1", bundledExercises, contextFor(dbOnly, AdaptationState.BUILD))
        assertThat((none as SubstitutionCandidatesResult.Conflict).reasons)
            .contains(SubstitutionConflictReason.EQUIPMENT_INCOMPATIBLE)
    }

    @Test
    fun enforcesCapabilityAvoidAndPrefersSupportedOptionWhenCapabilityLimited() = runTest {
        val avoidBalance = fullGymProfile(
            capabilities = MovementCapabilities.from(
                mapOf(MovementCapabilityType.BALANCE_WITHOUT_SUPPORT to CapabilityLevel.AVOID)
            )
        )
        val session = activeSession(listOf(openExercise("ex-1", "dumbbell-shoulder-press", sets = 2)))
        val avoidResult = policy.evaluate(
            session, "ex-1", bundledExercises, contextFor(avoidBalance, AdaptationState.BUILD)
        ) as SubstitutionCandidatesResult.Ready
        assertThat(avoidResult.candidates.map { it.exercise.id }).containsExactly("machine-shoulder-press")

        val limitedBalance = fullGymProfile(
            capabilities = MovementCapabilities.from(
                mapOf(MovementCapabilityType.BALANCE_WITHOUT_SUPPORT to CapabilityLevel.LIMITED)
            )
        )
        val limitedResult = policy.evaluate(
            session, "ex-1", bundledExercises, contextFor(limitedBalance, AdaptationState.BUILD)
        ) as SubstitutionCandidatesResult.Ready
        assertThat(limitedResult.candidates.map { it.exercise.id })
            .containsExactly("machine-shoulder-press", "standing-dumbbell-press")
            .inOrder()
        assertThat(limitedResult.candidates.first().reasonCodes)
            .contains(SubstitutionReasonCode.SUPPORTED_OPTION)
    }

    @Test
    fun accountsForPriorCompletedInSessionCompletedAndOtherOpenSetsUnderPackage4Contract() = runTest {
        // UNCALIBRATED weekly direct-primary allowance is 6 sets.
        // Prior week: 4 Chest sets. Current exercise (cable-fly): 1 completed + 2 open.
        // Committed Chest = 4 + 1 = 5 -> only 1 open set fits within the 6-set allowance.
        val profile = fullGymProfile()
        val cableFly = WorkoutExercise(
            id = "ex-1",
            sessionId = "session-1",
            exerciseId = "cable-fly",
            orderIndex = 0,
            prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, targetSets = 3, repRange = RepRange(8, 12), restSeconds = 60),
            sets = listOf(
                WorkoutSet(id = "s1", workoutExerciseId = "ex-1", setNumber = 1, completedReps = 10, completedWeight = 20.0, isCompleted = true, completedAtTimestamp = 1_500L),
                WorkoutSet(id = "s2", workoutExerciseId = "ex-1", setNumber = 2, isCompleted = false),
                WorkoutSet(id = "s3", workoutExerciseId = "ex-1", setNumber = 3, isCompleted = false)
            )
        )
        val session = activeSession(listOf(cableFly))
        val context = contextFor(profile, AdaptationState.UNCALIBRATED, priorDirectSets = mapOf("Chest" to 4))

        val ready = policy.evaluate(session, "ex-1", bundledExercises, context) as SubstitutionCandidatesResult.Ready
        assertThat(ready.preservedResolvedSetCount).isEqualTo(1)
        assertThat(ready.openSetIds).containsExactly("s2", "s3").inOrder()
        assertThat(ready.candidates).isNotEmpty()
        ready.candidates.forEach { candidate ->
            assertThat(candidate.openSetCount).isEqualTo(1)
            assertThat(candidate.remainingWeeklyAllowanceAfterSwap).isEqualTo(0)
        }

        // If prior week already has 5 Chest sets + 1 completed in session = 6, allowance is exhausted.
        val exhaustedContext = contextFor(profile, AdaptationState.UNCALIBRATED, priorDirectSets = mapOf("Chest" to 5))
        val exhausted = policy.evaluate(session, "ex-1", bundledExercises, exhaustedContext)
        assertThat(exhausted).isInstanceOf(SubstitutionCandidatesResult.Conflict::class.java)
        assertThat((exhausted as SubstitutionCandidatesResult.Conflict).reasons)
            .contains(SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED)
    }

    @Test
    fun enforcesRemainingDurationAllowanceDeterministically() = runTest {
        // 5-minute budget = 300s. Other exercise occupies 4 sets * (45 + 60) = 420s -> 0s remaining.
        val tightProfile = fullGymProfile(durationMinutes = 5)
        val session = activeSession(
            exercises = listOf(
                openExercise("ex-1", "bicep-curl", sets = 3),
                openExercise("ex-2", "dumbbell-shoulder-press", sets = 4)
            )
        )
        val result = policy.evaluate(session, "ex-1", bundledExercises, contextFor(tightProfile, AdaptationState.BUILD))
        assertThat(result).isInstanceOf(SubstitutionCandidatesResult.Conflict::class.java)
        assertThat((result as SubstitutionCandidatesResult.Conflict).reasons)
            .contains(SubstitutionConflictReason.DURATION_EXCEEDED)
    }

    @Test
    fun excludesCandidatesAlreadyPresentInSession() = runTest {
        val profile = fullGymProfile()
        val session = activeSession(
            exercises = listOf(
                openExercise("ex-1", "bicep-curl", sets = 3),
                openExercise("ex-2", "cable-curl", sets = 3)
            )
        )
        val ready = policy.evaluate(session, "ex-1", bundledExercises, contextFor(profile, AdaptationState.BUILD))
            as SubstitutionCandidatesResult.Ready
        assertThat(ready.candidates.map { it.exercise.id }).containsExactly("barbell-bicep-curl")
    }

    @Test
    fun reportsEmptyAndStaleStatesAccurately() = runTest {
        val profile = fullGymProfile()
        val context = contextFor(profile, AdaptationState.BUILD)

        // Source with accepted metadata but no approvedSubstitutions -> Empty
        val noSubsId = bundledExercises.first {
            it.acceptedMetadata()?.approvedSubstitutions?.isEmpty() == true
        }.id
        val emptySubs = policy.evaluate(
            activeSession(listOf(openExercise("ex-1", noSubsId, sets = 2))),
            "ex-1", bundledExercises, context
        )
        assertThat(emptySubs).isEqualTo(SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.NO_APPROVED_SUBSTITUTIONS))

        // Source without accepted metadata -> Empty
        val unacceptedId = bundledExercises.first { it.acceptedMetadata() == null }.id
        val emptyMeta = policy.evaluate(
            activeSession(listOf(openExercise("ex-1", unacceptedId, sets = 2))),
            "ex-1", bundledExercises, context
        )
        assertThat(emptyMeta).isEqualTo(SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.NO_APPROVED_SOURCE_METADATA))

        // Warm-up phase exercise -> Empty(UNSUPPORTED_EXERCISE_PURPOSE)
        val warmupExercise = openExercise("ex-w", "bicep-curl", sets = 1).let {
            it.copy(prescription = it.prescription.copy(purpose = PrescriptionPurpose.WARMUP))
        }
        assertThat(policy.evaluate(activeSession(listOf(warmupExercise)), "ex-w", bundledExercises, context))
            .isEqualTo(SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.UNSUPPORTED_EXERCISE_PURPOSE))

        // Completed session -> StaleSession(SESSION_NOT_ACTIVE)
        val completed = activeSession(listOf(openExercise("ex-1", "bicep-curl", sets = 2)))
            .copy(status = SessionStatus.COMPLETED, completedAtTimestamp = 2_000L)
        assertThat(policy.evaluate(completed, "ex-1", bundledExercises, context))
            .isEqualTo(SubstitutionCandidatesResult.StaleSession(SubstitutionStaleReason.SESSION_NOT_ACTIVE))

        // All sets resolved (completed or stopped) -> StaleSession(NO_OPEN_SETS_REMAINING)
        val allResolved = WorkoutExercise(
            id = "ex-1",
            sessionId = "session-1",
            exerciseId = "bicep-curl",
            orderIndex = 0,
            prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 12)),
            sets = listOf(
                WorkoutSet(id = "s1", workoutExerciseId = "ex-1", setNumber = 1, completedReps = 10, completedWeight = 20.0, isCompleted = true, completedAtTimestamp = 1_500L),
                WorkoutSet(id = "s2", workoutExerciseId = "ex-1", setNumber = 2, stopReason = SetStopReason.USER_SKIPPED, stoppedAtTimestamp = 1_600L)
            )
        )
        assertThat(policy.evaluate(activeSession(listOf(allResolved)), "ex-1", bundledExercises, context))
            .isEqualTo(SubstitutionCandidatesResult.StaleSession(SubstitutionStaleReason.NO_OPEN_SETS_REMAINING))
    }

    @Test
    fun rejectsTypeIncompatibleEdgesAndConditionMismatchAndConvertsUnitsSafely() = runTest {
        // Synthetic type-incompatible edge: weight_reps -> bodyweight_reps
        val curl = bundledById.getValue("bicep-curl")
        val squat = bundledById.getValue("bodyweight-squat")
        val badEdgeCurl = curl.copy(
            reviewedMetadata = curl.reviewedMetadata!!.copy(
                approvedSubstitutions = listOf(ReviewedExerciseLink(squat.id, "Synthetic mismatched type"))
            )
        )
        val customExercises = listOf(badEdgeCurl, squat)
        val customPolicy = InSessionSubstitutionPolicy(
            ProgramValidator(GeneratedWorkoutValidator(InMemoryExerciseCatalog(customExercises)))
        )
        val profile = fullGymProfile()
        val typeConflict = customPolicy.evaluate(
            activeSession(listOf(openExercise("ex-1", curl.id, sets = 2))),
            "ex-1",
            customExercises,
            contextFor(profile, AdaptationState.BUILD, exercises = customExercises)
        )
        assertThat((typeConflict as SubstitutionCandidatesResult.Conflict).reasons)
            .containsExactly(SubstitutionConflictReason.TYPE_INCOMPATIBLE)

        // Frozen condition context without matching target rules -> CONDITION_INCOMPATIBLE
        val frozen = SessionConditionContext(
            formatVersion = 1,
            policyVersion = 1,
            selectedConditions = listOf(SelectedCondition("cond-1", 1, emptyMap())),
            sourceSupportVersions = mapOf("cond-1" to "v1"),
            appliedRules = listOf(
                AppliedConditionRule(
                    ConditionRuleReference("cond-1", "v1", "case-1", "rule-1", 1),
                    ConditionExerciseIdentity("bicep-curl", "a".repeat(64), ExerciseType.WEIGHT_REPS, "b".repeat(64)),
                    "exec-1",
                    PrescriptionPurpose.ORDINARY,
                    ConditionText("Keep elbows steady.", "Mantén los codos firmes.")
                )
            ),
            consumedScheduleEvidence = emptyList(),
            consumedReassessmentEventIds = emptyList()
        )
        val condSession = activeSession(listOf(openExercise("ex-1", "bicep-curl", sets = 2)))
            .copy(conditionContext = frozen)
        val condConflict = policy.evaluate(condSession, "ex-1", bundledExercises, contextFor(profile, AdaptationState.BUILD))
        assertThat((condConflict as SubstitutionCandidatesResult.Conflict).reasons)
            .containsExactly(SubstitutionConflictReason.CONDITION_INCOMPATIBLE)

        // Unit safety: profile switched to KG while active session remains LBS -> load converted to LBS
        val kgProfile = fullGymProfile(
            unit = WeightUnit.KG,
            confirmedLoads = mapOf("cable-curl" to 20.0)
        )
        val lbsSession = activeSession(listOf(openExercise("ex-1", "bicep-curl", sets = 2)))
            .copy(weightUnit = WeightUnit.LBS)
        val unitReady = policy.evaluate(
            lbsSession, "ex-1", bundledExercises, contextFor(kgProfile, AdaptationState.BUILD)
        ) as SubstitutionCandidatesResult.Ready
        val cableTargetWeight = unitReady.candidates.first { it.exercise.id == "cable-curl" }.prescription.targetWeight
        assertThat(cableTargetWeight).isNotNull()
        assertThat(cableTargetWeight!!).isWithin(0.1).of(44.09)
    }

    private fun fullGymProfile(
        equipment: List<String> = StandardEquipment.FULL_GYM,
        durationMinutes: Int = 50,
        unit: WeightUnit = WeightUnit.LBS,
        confirmedLoads: Map<String, Double> = emptyMap(),
        capabilities: MovementCapabilities = MovementCapabilities.from(
            MovementCapabilityType.entries.associateWith { CapabilityLevel.COMFORTABLE }
        )
    ) = UserProfile(
        id = UserProfile.DEFAULT_PROFILE_ID,
        revision = 3L,
        goals = linkedSetOf(FitnessGoal.BUILD_MUSCLE),
        preferredDurationMinutes = durationMinutes,
        daysPerWeek = 4,
        availableEquipment = equipment,
        preferredUnit = unit,
        onboardingCompleted = true,
        personalizationCompleted = true,
        confirmedStartingLoads = confirmedLoads,
        movementCapabilities = capabilities
    )

    private fun contextFor(
        profile: UserProfile,
        adaptationState: AdaptationState,
        priorDirectSets: Map<String, Int> = emptyMap(),
        exercises: List<Exercise> = bundledExercises
    ): WorkoutGenerationContext {
        val reviewPolicyVersion = exercises.acceptedReviewPolicyVersion()
        val eligibility = ExerciseEligibilityPolicy().evaluate(
            exercises = exercises,
            profile = profile,
            adaptationState = adaptationState
        )
        val allowed = (eligibility as? wallcrawl.elopenmike.com.core.model.AutomaticEligibilityResult.Candidates)
            ?.exercises.orEmpty()
        val ledger = WeeklyDoseLedger(
            policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
            weekStartEpochDay = 20_696L,
            timeZoneId = "UTC",
            catalogVersion = projection.sourceCommit,
            reviewPolicyVersion = reviewPolicyVersion,
            directPrimarySets = priorDirectSets,
            secondaryInvolvement = emptyMap(),
            unattributedWorkSets = emptyMap()
        )
        val state = TrainingProgramState(
            policyVersion = TrainingProgramStatePolicyVersion.PROGRAM_STATE_V2,
            adaptationState = adaptationState,
            weeklyLedger = ledger
        )
        return WorkoutGenerationContext(
            userProfile = profile,
            allowedExercises = allowed,
            automaticEligibilityResult = eligibility,
            trainingProgramState = state,
            preferredUnits = profile.preferredUnit,
            catalogVersion = projection.sourceCommit,
            reviewPolicyVersion = reviewPolicyVersion,
            conditionPlanning = ConditionPlanningResult.NotApplicable
        )
    }

    private fun activeSession(exercises: List<WorkoutExercise>) = WorkoutSession(
        id = "session-1",
        name = "Pull · Hypertrophy",
        startedAtTimestamp = 1_000L,
        targetDurationMinutes = 50,
        weightUnit = WeightUnit.LBS,
        status = SessionStatus.IN_PROGRESS,
        origin = WorkoutOrigin.PLANNER,
        exercises = exercises
    )

    private fun openExercise(id: String, exerciseId: String, sets: Int) = WorkoutExercise(
        id = id,
        sessionId = "session-1",
        exerciseId = exerciseId,
        orderIndex = 0,
        prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, targetSets = sets, repRange = RepRange(8, 12), restSeconds = 60),
        sets = (1..sets).map { num ->
            WorkoutSet(id = "$id-s$num", workoutExerciseId = id, setNumber = num, type = SetType.NORMAL)
        }
    )
}
