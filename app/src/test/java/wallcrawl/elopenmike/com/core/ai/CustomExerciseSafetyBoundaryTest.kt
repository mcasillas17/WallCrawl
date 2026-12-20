package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.database.repository.WeeklyDoseLedgerPayload
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.AdaptationState
import wallcrawl.elopenmike.com.core.model.AnalyticsMetric
import wallcrawl.elopenmike.com.core.model.AnalyticsRange
import wallcrawl.elopenmike.com.core.model.AnalyticsScope
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.EligibilityReason
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.GeneratedExercise
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.LedgerOmissionReason
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutRationaleSpec
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import wallcrawl.elopenmike.com.core.progress.ProgressAnalyticsCalculator

class CustomExerciseSafetyBoundaryTest {

    private val custom = CustomExercise(
        id = CustomExercise.newId(),
        name = "Belt Squat",
        type = ExerciseType.WEIGHT_REPS,
        primaryMuscles = listOf(StandardMuscles.QUADS),
        secondaryMuscles = listOf(StandardMuscles.GLUTES),
        listedEquipment = listOf(StandardEquipment.BODYWEIGHT),
        setupNotes = "Controlled tempo",
        createdAtTimestamp = 1_000L,
        updatedAtTimestamp = 1_000L
    )
    private val customExercise = custom.toExercise()
    private val fullGymProfile = UserProfile(availableEquipment = StandardEquipment.FULL_GYM)

    @Test
    fun eligibilityFilterConditionPolicyAndPlannerStrictlyExcludeCustomExercises() = runTest {
        assertThat(customExercise.acceptedMetadata()).isNull()

        // Legacy filter excludes custom exercises even when equipment matches.
        val filtered = ExerciseFilter().filterCandidates(listOf(customExercise), fullGymProfile)
        assertThat(filtered).isEmpty()

        // Reviewed eligibility rejects custom exercises with MISSING_APPROVED_METADATA.
        val eligibility = ExerciseEligibilityPolicy().evaluate(
            exercises = listOf(customExercise),
            profile = fullGymProfile,
            adaptationState = AdaptationState.BUILD
        )
        assertThat(eligibility.decisions.single().eligible).isFalse()
        assertThat(eligibility.decisions.single().reasons).contains(EligibilityReason.MISSING_APPROVED_METADATA)

        // Condition planning policy excludes custom exercises on both reviewed and legacy paths.
        val conditionPolicy = ConditionPlanningPolicy()
        assertThat(conditionPolicy.ordinaryEligible(customExercise, fullGymProfile, reviewed = true)).isFalse()
        assertThat(conditionPolicy.ordinaryEligible(customExercise, fullGymProfile, reviewed = false)).isFalse()

        // FakeWorkoutPlanner refuses even if a caller passes a custom exercise in allowedExercises.
        val context = WorkoutGenerationContext(
            userProfile = fullGymProfile,
            allowedExercises = listOf(customExercise)
        )
        val failure = assertThrows(WorkoutValidationException::class.java) {
            kotlinx.coroutines.runBlocking { FakeWorkoutPlanner().generateWorkout(context) }
        }
        assertThat(failure.failure).isEqualTo(WorkoutPlanningFailure.NO_CANDIDATES)
    }

    @Test
    fun generatedWorkoutValidatorRejectsCustomExercisesEvenBehindCompositeCatalog() = runTest {
        val composite = CompositeExerciseCatalog(
            bundled = InMemoryExerciseCatalog(),
            observeCustomExercises = { flowOf(listOf(custom)) },
            getCustomExerciseById = { id -> custom.takeIf { it.id == id } }
        )
        val validator = GeneratedWorkoutValidator(composite)
        val workout = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.LEGS, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf(StandardMuscles.QUADS),
            estimatedDurationMinutes = 30,
            exercises = listOf(
                GeneratedExercise(
                    exerciseId = custom.id,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(8, 12)
                    )
                )
            ),
            rationale = WorkoutRationaleSpec.GoalFocus(
                listOf(fullGymProfile.primaryGoal),
                listOf(StandardMuscles.QUADS)
            )
        )

        val violations = validator.structuralViolations(workout, allowedExerciseIds = setOf(custom.id))
        assertThat(violations.map { it.code }).contains(ProgramViolationCode.UNKNOWN_EXERCISE_ID)
    }

    @Test
    fun weeklyDoseLedgerStrictlyOmitsCustomExercisesUnderBothPolicyVersionsAndRoundTripsCache() {
        val now = Instant.parse("2026-10-14T15:00:00Z")
        val zone = ZoneOffset.UTC
        val week = TrainingWeek.containing(now, zone)
        val session = completedCustomSession(
            sessionId = "s-custom",
            exerciseId = custom.id,
            completedAt = now.toEpochMilli(),
            workSets = 3
        )
        val calculator = WeeklyDoseLedgerCalculator()

        // Tested under both PRIMARY_ONLY_V1 and ORDINARY_PRIMARY_ONLY_V2, and both when
        // the custom exercise is present in exercisesById and when absent (deleted).
        for (policy in listOf(LedgerPolicyVersion.PRIMARY_ONLY_V1, LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2)) {
            for (catalogMap in listOf(mapOf(custom.id to customExercise), emptyMap())) {
                val ledger = calculator.calculate(
                    sessions = listOf(session),
                    exercisesById = catalogMap,
                    policyVersion = policy,
                    week = week,
                    catalogVersion = "test-catalog",
                    reviewPolicyVersion = 2
                )
                assertThat(ledger.creditedWorkSets).isEqualTo(0)
                assertThat(ledger.directPrimarySets).isEmpty()
                assertThat(ledger.secondaryInvolvement).isEmpty()
                assertThat(ledger.unattributedWorkSets).containsExactly(LedgerOmissionReason.CUSTOM_EXERCISE, 3)

                val encoded = WeeklyDoseLedgerPayload.encode(ledger)
                val decoded = WeeklyDoseLedgerPayload.decode(
                    payload = encoded,
                    policyVersion = policy,
                    weekStartEpochDay = week.startEpochDay,
                    timeZoneId = week.zoneId.id,
                    catalogVersion = "test-catalog",
                    reviewPolicyVersion = 2
                )
                assertThat(decoded).isEqualTo(ledger)
            }
        }

        // Fingerprint produces identical digest whether custom exercise is active or deleted.
        val activeFp = LedgerSourceFingerprint.of(
            listOf(session), mapOf(custom.id to customExercise),
            LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2, week, "test-catalog", 2
        )
        val deletedFp = LedgerSourceFingerprint.of(
            listOf(session), emptyMap(),
            LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2, week, "test-catalog", 2
        )
        assertThat(activeFp).isEqualTo(deletedFp)
    }

    @Test
    fun progressAnalyticsChartsCustomExercisesWhileOmittingFromReviewedPrimaryDose() {
        val now = Instant.parse("2026-10-14T15:00:00Z")
        val zone = ZoneOffset.UTC
        val session = completedCustomSession(
            sessionId = "s-custom",
            exerciseId = custom.id,
            completedAt = now.toEpochMilli() - 60_000L,
            workSets = 2
        )
        val setIds = session.exercises.single().sets.map { it.id }.toSet()

        val exerciseScoped = ProgressAnalyticsCalculator().calculate(
            range = AnalyticsRange.WEEKS_4,
            scope = AnalyticsScope.Exercise(custom.id),
            sessions = listOf(session),
            comparableSetIds = setIds,
            exercisesById = mapOf(custom.id to customExercise),
            catalogVersion = "test-catalog",
            reviewPolicyVersion = 2,
            preferredUnit = WeightUnit.KG,
            now = now,
            zoneId = zone
        )
        assertThat(exerciseScoped.performance).hasSize(1)
        assertThat(exerciseScoped.performance.single().observations).hasSize(1)
        assertThat(exerciseScoped.series.getValue(AnalyticsMetric.COMPLETED_SETS).buckets.last().value).isEqualTo(2.0)
        assertThat(exerciseScoped.series.getValue(AnalyticsMetric.REVIEWED_PRIMARY_DOSE).buckets.last().value).isEqualTo(0.0)
        assertThat(exerciseScoped.unattributedWorkSets).containsExactly(LedgerOmissionReason.CUSTOM_EXERCISE, 2)

        val muscleScoped = ProgressAnalyticsCalculator().calculate(
            range = AnalyticsRange.WEEKS_4,
            scope = AnalyticsScope.Muscle(StandardMuscles.QUADS),
            sessions = listOf(session),
            comparableSetIds = emptySet(),
            exercisesById = mapOf(custom.id to customExercise),
            catalogVersion = "test-catalog",
            reviewPolicyVersion = 2,
            preferredUnit = WeightUnit.KG,
            now = now,
            zoneId = zone
        )
        assertThat(muscleScoped.unclassifiableSets).isEqualTo(0)
        assertThat(muscleScoped.series.getValue(AnalyticsMetric.COMPLETED_SETS).buckets.last().value).isEqualTo(2.0)
        assertThat(muscleScoped.series.getValue(AnalyticsMetric.REVIEWED_PRIMARY_DOSE).buckets.last().value).isEqualTo(0.0)
        assertThat(muscleScoped.unattributedWorkSets).containsExactly(LedgerOmissionReason.CUSTOM_EXERCISE, 2)
    }

    @Test
    fun productionContainerWiresBundledCatalogIntoAutomaticPlanningAndValidation() {
        val application = File("src/main/java/wallcrawl/elopenmike/com/WallCrawlApplication.kt").readText()
        assertThat(application).contains("ProgramValidator(GeneratedWorkoutValidator(bundledExerciseCatalog))")
        assertThat(application).contains("ConditionSupportStore(context.assets, bundledExerciseCatalog")
        assertThat(application).contains("exerciseCatalog = bundledExerciseCatalog,")
    }

    private fun completedCustomSession(
        sessionId: String,
        exerciseId: String,
        completedAt: Long,
        workSets: Int
    ): WorkoutSession {
        val instanceId = "$sessionId-ex"
        return WorkoutSession(
            id = sessionId,
            name = "Manual Belt Squat",
            startedAtTimestamp = completedAt - 1_800_000L,
            completedAtTimestamp = completedAt,
            targetDurationMinutes = 30,
            actualDurationMinutes = 30,
            weightUnit = WeightUnit.KG,
            status = SessionStatus.COMPLETED,
            origin = WorkoutOrigin.CUSTOM_TEMPLATE,
            exercises = listOf(
                WorkoutExercise(
                    id = instanceId,
                    sessionId = sessionId,
                    exerciseId = exerciseId,
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = workSets,
                        repRange = RepRange(8, 10),
                        targetWeight = 80.0
                    ),
                    sets = (1..workSets).map { number ->
                        WorkoutSet(
                            id = "$instanceId-set-$number",
                            workoutExerciseId = instanceId,
                            setNumber = number,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            targetReps = 10,
                            completedReps = 10,
                            targetWeight = 80.0,
                            completedWeight = 80.0,
                            isCompleted = true,
                            completedAtTimestamp = completedAt - 60_000L,
                            type = SetType.NORMAL
                        )
                    }
                )
            )
        )
    }
}
