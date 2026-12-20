package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ExperienceLevel
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.ProgramEnrollment
import wallcrawl.elopenmike.com.core.model.ProgramHeader
import wallcrawl.elopenmike.com.core.model.ProgramPlanningInput
import wallcrawl.elopenmike.com.core.model.ProgramStatus
import wallcrawl.elopenmike.com.core.model.SessionOverrideReasonCode
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutPlanningIntent
import wallcrawl.elopenmike.com.core.model.WorkoutSplit

class TodaySessionOverridesPlannerTest {

    private val catalogExercises = PlannerFixtureContextFactory().bundledCatalogProjection().exercises
    private val catalog = InMemoryExerciseCatalog(catalogExercises)
    private val planner = FakeWorkoutPlanner()
    private val validator = ProgramValidator(GeneratedWorkoutValidator(catalog))

    private fun baseProfile(equipment: List<String> = StandardEquipment.FULL_GYM): UserProfile = UserProfile(
        id = UserProfile.DEFAULT_PROFILE_ID,
        revision = 4,
        goals = setOf(FitnessGoal.BUILD_MUSCLE),
        experienceLevel = ExperienceLevel.INTERMEDIATE,
        preferredDurationMinutes = 60,
        daysPerWeek = 4,
        availableEquipment = equipment,
        onboardingCompleted = true,
        personalizationCompleted = true
    )

    private fun baseContext(
        profile: UserProfile = baseProfile(),
        overrides: TodaySessionOverrides = TodaySessionOverrides.NONE,
        intent: WorkoutPlanningIntent = WorkoutPlanningIntent.ORDINARY,
        programHeader: ProgramHeader = ProgramHeader.absent(profile.id),
        programInput: ProgramPlanningInput? = null
    ): WorkoutGenerationContext {
        val allowed = catalogExercises.filter { exercise ->
            exercise.acceptedMetadata() != null &&
                exercise.programming?.requiredEquipmentCombinations.orEmpty().any { combo ->
                    combo.all { it in profile.availableEquipment }
                }
        }
        return WorkoutGenerationContext(
            userProfile = profile,
            availableEquipment = profile.availableEquipment,
            preferredWorkoutDurationMinutes = overrides.durationMinutes ?: profile.preferredDurationMinutes,
            allowedExercises = allowed,
            phaseExercises = catalogExercises.filter(WorkoutPhasePolicy::isCatalogCandidate),
            planningIntent = intent,
            programHeader = programHeader,
            programInput = programInput,
            sessionOverrides = overrides
        )
    }

    @Test
    fun durationOverrideFitsWithinOverriddenBudgetAndPassesWholeProgramValidation() = runTest {
        val overrides = TodaySessionOverrides(durationMinutes = 20)
        val context = baseContext(overrides = overrides)

        val workout = planner.generateWorkout(context)
        val validation = validator.validate(workout, context, allowRepair = false)

        assertThat(validation).isInstanceOf(ProgramValidationResult.Valid::class.java)
        assertThat(WorkoutDurationEstimator.estimateSeconds(workout.exercises)).isAtMost(20L * 60L)
        val valid = validation as ProgramValidationResult.Valid
        assertThat(valid.snapshot.sessionOverrides).isEqualTo(overrides)
        val record = valid.snapshot.asRecord("session-duration-override", 1_000L)
        assertThat(SessionOverrideReasonCode.decode(record.reasonCodes)).isEqualTo(overrides)
    }

    @Test
    fun targetSplitOverrideHonorsEveryFillableSplitAndFailsClosedForUnfillableSplit() = runTest {
        val base = baseContext()
        val fillable = fillableWorkoutSplits(base)
        assertThat(fillable).containsAtLeast(
            WorkoutSplit.PUSH, WorkoutSplit.PULL, WorkoutSplit.LEGS,
            WorkoutSplit.UPPER_BODY, WorkoutSplit.FULL_BODY
        )

        fillable.forEach { split ->
            val overrides = TodaySessionOverrides(targetSplit = split)
            val context = baseContext(overrides = overrides)
            val workout = planner.generateWorkout(context)
            assertThat(workout.title.split).isEqualTo(split)
            val result = validator.validate(workout, context, allowRepair = false)
            assertThat(result).isInstanceOf(ProgramValidationResult.Valid::class.java)
        }

        // Validator rejects a workout whose split disagrees with targetSplit override.
        val pushContext = baseContext(overrides = TodaySessionOverrides(targetSplit = WorkoutSplit.PUSH))
        val pullContext = baseContext(overrides = TodaySessionOverrides(targetSplit = WorkoutSplit.PULL))
        val pullWorkout = planner.generateWorkout(pullContext)
        val mismatched = validator.validate(pullWorkout, pushContext, allowRepair = false)
        assertThat(mismatched).isInstanceOf(ProgramValidationResult.Invalid::class.java)
        assertThat((mismatched as ProgramValidationResult.Invalid).violations.any {
            it.code == ProgramViolationCode.EXPLICIT_CONSTRAINT_VIOLATED &&
                it.detail == "SESSION_OVERRIDE_SPLIT:PUSH"
        }).isTrue()

        // Unfillable split fails closed in planner.
        val pushOnly = listOf(syntheticApprovedExercise(id = "push-only", directPrimaryMuscle = "Chest"))
        val unfillableContext = WorkoutGenerationContext(
            userProfile = baseProfile(),
            allowedExercises = pushOnly,
            sessionOverrides = TodaySessionOverrides(targetSplit = WorkoutSplit.LEGS)
        )
        assertThat(fillableWorkoutSplits(unfillableContext)).containsExactly(
            WorkoutSplit.PUSH, WorkoutSplit.UPPER_BODY, WorkoutSplit.FULL_BODY
        )
        val failure = assertThrows(WorkoutValidationException::class.java) {
            kotlinx.coroutines.runBlocking { planner.generateWorkout(unfillableContext) }
        }
        assertThat(failure.failure).isEqualTo(WorkoutPlanningFailure.NO_CANDIDATES_FOR_ANY_SPLIT)
    }

    @Test
    fun phaseOverrideDisablesWarmupAndCooldownAndValidatorRejectsSneakedPhases() = runTest {
        val withPhasesContext = baseContext(overrides = TodaySessionOverrides.NONE)
        val withPhases = planner.generateWorkout(withPhasesContext)
        assertThat(withPhases.exercises.any { it.prescription.purpose.isWorkoutPhase }).isTrue()

        val noPhasesOverrides = TodaySessionOverrides(includePhases = false)
        val noPhasesContext = baseContext(overrides = noPhasesOverrides)
        val withoutPhases = planner.generateWorkout(noPhasesContext)
        assertThat(withoutPhases.exercises.none { it.prescription.purpose.isWorkoutPhase }).isTrue()
        assertThat(validator.validate(withoutPhases, noPhasesContext, allowRepair = false))
            .isInstanceOf(ProgramValidationResult.Valid::class.java)

        // Feeding a workout that still has phases into a context with includePhases = false must fail validation.
        val invalid = validator.validate(withPhases, noPhasesContext, allowRepair = false)
        assertThat(invalid).isInstanceOf(ProgramValidationResult.Invalid::class.java)
        assertThat((invalid as ProgramValidationResult.Invalid).violations.any {
            it.code == ProgramViolationCode.EXPLICIT_CONSTRAINT_VIOLATED && it.detail == "WORKOUT_PHASE"
        }).isTrue()
    }

    @Test
    fun overridesInMultiWeekProgramModeDoNotCauseProfileMismatchAndValidateCleanly() = runTest {
        val profile = baseProfile()
        val config = MultiWeekProgramPolicy.configurationFromProfile(profile)
        val enrollment = ProgramEnrollment(
            profileId = profile.id,
            programId = "00000000-0000-0000-0000-000000000042",
            revision = 1,
            configuration = config,
            status = ProgramStatus.ACTIVE,
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 1_000L
        )
        val position = MultiWeekProgramPolicy.position(config, 0)
        val header = ProgramHeader(profile.id, enrollment.programId, enrollment.revision, "a".repeat(64))
        val input = ProgramPlanningInput(
            enrollment = enrollment,
            sessions = emptyList(),
            position = position,
            objective = MultiWeekProgramPolicy.objective(position)
        )
        val overrides = TodaySessionOverrides(
            durationMinutes = 30,
            targetSplit = WorkoutSplit.LEGS,
            includePhases = false
        )
        val context = baseContext(
            profile = profile,
            overrides = overrides,
            intent = WorkoutPlanningIntent.PROGRAM,
            programHeader = header,
            programInput = input
        )

        val workout = planner.generateWorkout(context)
        val result = validator.validate(workout, context, allowRepair = false)
        assertThat(result).isInstanceOf(ProgramValidationResult.Valid::class.java)
        val valid = result as ProgramValidationResult.Valid
        assertThat(valid.workout.title.split).isEqualTo(WorkoutSplit.LEGS)
        assertThat(valid.workout.exercises.none { it.prescription.purpose.isWorkoutPhase }).isTrue()
        assertThat(valid.snapshot.programSession?.position).isEqualTo(position)
        assertThat(valid.snapshot.sessionOverrides).isEqualTo(overrides)
        assertThat(context.userProfile.goals).isEqualTo(profile.goals)
        assertThat(context.userProfile.daysPerWeek).isEqualTo(profile.daysPerWeek)
    }

    @Test
    fun contextIdentityMovesForEveryOverrideFieldAndRemainsLocaleInvariant() {
        val base = baseContext()
        val baseId = RecommendationContextIdentity.of(base)

        val durationId = RecommendationContextIdentity.of(baseContext(overrides = TodaySessionOverrides(durationMinutes = 30)))
        val splitId = RecommendationContextIdentity.of(baseContext(overrides = TodaySessionOverrides(targetSplit = WorkoutSplit.PULL)))
        val phasesId = RecommendationContextIdentity.of(baseContext(overrides = TodaySessionOverrides(includePhases = false)))

        assertThat(setOf(baseId, durationId, splitId, phasesId)).hasSize(4)

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-MX"))
            val spanishId = RecommendationContextIdentity.of(
                baseContext(overrides = TodaySessionOverrides(durationMinutes = 30, targetSplit = WorkoutSplit.LEGS, includePhases = false))
            )
            Locale.setDefault(Locale.ENGLISH)
            val englishId = RecommendationContextIdentity.of(
                baseContext(overrides = TodaySessionOverrides(durationMinutes = 30, targetSplit = WorkoutSplit.LEGS, includePhases = false))
            )
            assertThat(spanishId).isEqualTo(englishId)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
