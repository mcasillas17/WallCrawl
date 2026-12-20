package wallcrawl.elopenmike.com.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class RoutineBuilderTest {

    @Test
    fun fromGeneratedWorkout_stripsWarmupCooldownPhasesAndHoldsWhileKeepingUnitAndTrainingExercises() {
        val generated = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.UPPER_BODY, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf(StandardMuscles.CHEST, StandardMuscles.BACK),
            estimatedDurationMinutes = 45,
            rationale = WorkoutRationaleSpec.GoalFocus(listOf(FitnessGoal.BUILD_MUSCLE), emptyList()),
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "warmup-stretch",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 60,
                        purpose = PrescriptionPurpose.WARMUP
                    ),
                    notes = "English warmup cue"
                ),
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 4,
                        repRange = RepRange(6, 8),
                        targetWeight = 82.555,
                        restSeconds = 120
                    ),
                    notes = "English catalog summary",
                    supersetGroupId = "ss-1"
                ),
                PlannedExercise(
                    exerciseId = "push-up",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.BODYWEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(8, 12),
                        holdSeconds = 3
                    ),
                    supersetGroupId = "ss-1"
                ),
                PlannedExercise(
                    exerciseId = "cooldown-stretch",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 60,
                        purpose = PrescriptionPurpose.COOLDOWN
                    )
                )
            )
        )

        val template = RoutineBuilder.fromGeneratedWorkout(
            workout = generated,
            displayName = "  Upper Body Power  ",
            prescriptionUnit = WeightUnit.KG,
            nowTimestamp = 12_345L,
            id = "tpl-1"
        )

        assertThat(template.id).isEqualTo("tpl-1")
        assertThat(template.name).isEqualTo("Upper Body Power")
        assertThat(template.notes).isEmpty()
        assertThat(template.weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(template.exercises.map { it.exerciseId }).containsExactly("barbell-bench-press", "push-up").inOrder()
        assertThat(template.exercises[0].prescription.targetWeight).isEqualTo(82.56)
        assertThat(template.exercises[0].notes).isEmpty()
        assertThat(template.exercises[0].supersetGroupId).isEqualTo("ss-1")
        assertThat(template.exercises[1].prescription.holdSeconds).isNull()
        assertThat(template.exercises[1].supersetGroupId).isEqualTo("ss-1")
    }

    @Test
    fun fromWorkoutSession_preservesUnitNotesSupersetsAndLatestWorkingLoadsWithoutMutatingHistory() {
        val session = WorkoutSession(
            id = "session-1",
            name = "Push Day",
            startedAtTimestamp = 1_000L,
            completedAtTimestamp = 4_000L,
            weightUnit = WeightUnit.KG,
            status = SessionStatus.COMPLETED,
            notes = "Felt sharp",
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-warmup",
                    sessionId = "session-1",
                    exerciseId = "arm-circles",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 45,
                        purpose = PrescriptionPurpose.WARMUP
                    )
                ),
                WorkoutExercise(
                    id = "ex-1",
                    sessionId = "session-1",
                    exerciseId = "barbell-bench-press",
                    orderIndex = 1,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(6, 8),
                        targetWeight = 80.0,
                        restSeconds = 120
                    ),
                    notes = "Pinkies on rings",
                    supersetGroupId = "pair-1",
                    sets = listOf(
                        WorkoutSet(
                            id = "s0",
                            workoutExerciseId = "ex-1",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            completedReps = 10,
                            completedWeight = 40.0,
                            isCompleted = true,
                            type = SetType.WARMUP
                        ),
                        WorkoutSet(
                            id = "s1",
                            workoutExerciseId = "ex-1",
                            setNumber = 2,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            completedReps = 8,
                            completedWeight = 82.5,
                            isCompleted = true,
                            type = SetType.NORMAL
                        )
                    )
                ),
                WorkoutExercise(
                    id = "ex-2",
                    sessionId = "session-1",
                    exerciseId = "barbell-row",
                    orderIndex = 2,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(8, 10),
                        targetWeight = 60.0,
                        restSeconds = 90
                    ),
                    supersetGroupId = "pair-1",
                    sets = listOf(
                        WorkoutSet(
                            id = "s2",
                            workoutExerciseId = "ex-2",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            isCompleted = false,
                            stopReason = SetStopReason.TIME_CONSTRAINT,
                            stoppedAtTimestamp = 3_000L
                        )
                    )
                )
            )
        )

        val template = RoutineBuilder.fromWorkoutSession(
            session = session,
            fallbackName = "Saved workout",
            nowTimestamp = 9_999L,
            id = "tpl-from-session"
        )

        assertThat(template.name).isEqualTo("Push Day")
        assertThat(template.notes).isEqualTo("Felt sharp")
        assertThat(template.weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(template.exercises.map { it.exerciseId }).containsExactly("barbell-bench-press", "barbell-row").inOrder()
        // Bench adopted latest completed working set load (82.5), skipping warmup (40.0)
        assertThat(template.exercises[0].prescription.targetWeight).isEqualTo(82.5)
        assertThat(template.exercises[0].notes).isEqualTo("Pinkies on rings")
        // Row had no completed sets, so it kept its prescribed target weight (60.0)
        assertThat(template.exercises[1].prescription.targetWeight).isEqualTo(60.0)
        assertThat(template.exercises.map { it.supersetGroupId }).containsExactly("pair-1", "pair-1")
    }

    @Test
    fun duplicate_refusesUnconfirmedLegacyLoadsAndTruncatesLongNamesSafely() {
        val legacy = WorkoutTemplate(
            id = "legacy",
            name = "Legacy",
            weightUnit = null,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(5, 8),
                        targetWeight = 100.0
                    )
                )
            )
        )
        assertThrows(UnconfirmedTemplateUnitException::class.java) {
            RoutineBuilder.duplicate(legacy, "Legacy (Copy)", 2_000L)
        }

        val original = legacy.copy(weightUnit = WeightUnit.LBS, exercises = legacy.exercises.map { it.copy(supersetGroupId = "ss-a") })
        val longName = "💪".repeat(WorkoutTemplate.MAX_NAME_LENGTH)
        val copy = RoutineBuilder.duplicate(original, longName, 5_000L, id = "copy-1")

        assertThat(copy.id).isEqualTo("copy-1")
        assertThat(copy.createdAtTimestamp).isEqualTo(5_000L)
        assertThat(copy.name.length).isAtMost(WorkoutTemplate.MAX_NAME_LENGTH)
        assertThat(copy.name.last().isHighSurrogate()).isFalse()
        assertThat(copy.weightUnit).isEqualTo(WeightUnit.LBS)
        assertThat(copy.exercises.single().supersetGroupId).isEqualTo("ss-a")
    }
}
