package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class ProgressionFeedbackReadinessTest {

    @Test
    fun nonOrdinaryOrNoCompletedWorkSets_returnsNotApplicable() {
        val warmupOnly = exercise(
            sets = listOf(
                normalSet(1, completed = false),
                normalSet(2, completed = false).copy(id = "w1", type = SetType.WARMUP, isCompleted = true)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(warmupOnly))
            .isEqualTo(ProgressionFeedbackReadiness.NotApplicable)

        val supportive = exercise(
            purpose = PrescriptionPurpose.SUPPORTIVE,
            sets = listOf(normalSet(1, completed = true, feltManageable = true, rir = 3))
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(supportive))
            .isEqualTo(ProgressionFeedbackReadiness.NotApplicable)

        val distance = exercise(
            prescription = ExercisePrescription(ExerciseType.DISTANCE_DURATION, 1, targetDurationSeconds = 600),
            sets = listOf(
                WorkoutSet(
                    id = "d1", workoutExerciseId = "ex", setNumber = 1,
                    exerciseType = ExerciseType.DISTANCE_DURATION, targetDurationSeconds = 600,
                    completedDurationSeconds = 600, isCompleted = true, feltManageable = true, rir = 3
                )
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(distance))
            .isEqualTo(ProgressionFeedbackReadiness.NotApplicable)
    }

    @Test
    fun missingManageableOrEffort_reportsExactMissingCountsAndIgnoresWarmups() {
        val warmup = normalSet(1, completed = true).copy(id = "w1", type = SetType.WARMUP)
        val missingBoth = exercise(
            sets = listOf(
                warmup,
                normalSet(2, completed = true),
                normalSet(3, completed = false)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(missingBoth)).isEqualTo(
            ProgressionFeedbackReadiness.NeedsFeedback(
                missingManageableCount = 1,
                missingEffortCount = 1,
                completedWorkSets = 1,
                totalWorkSets = 2
            )
        )

        val missingEffortOnly = exercise(
            sets = listOf(
                normalSet(1, completed = true, feltManageable = true),
                normalSet(2, completed = false)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(missingEffortOnly)).isEqualTo(
            ProgressionFeedbackReadiness.NeedsFeedback(
                missingManageableCount = 0,
                missingEffortCount = 1,
                completedWorkSets = 1,
                totalWorkSets = 2
            )
        )
    }

    @Test
    fun qualifyingFeedback_reportsQualifyingPartialAndComplete() {
        val partial = exercise(
            sets = listOf(
                normalSet(1, completed = true, feltManageable = true, rir = 2),
                normalSet(2, completed = false)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(partial)).isEqualTo(
            ProgressionFeedbackReadiness.RecordedQualifying(
                completedWorkSets = 1,
                totalWorkSets = 2,
                allWorkSetsCompleted = false
            )
        )

        val complete = exercise(
            sets = listOf(
                normalSet(1, completed = true, feltManageable = true, rir = 2),
                normalSet(2, completed = true, feltManageable = true, rpe = 8f)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(complete)).isEqualTo(
            ProgressionFeedbackReadiness.RecordedQualifying(
                completedWorkSets = 2,
                totalWorkSets = 2,
                allWorkSetsCompleted = true
            )
        )
    }

    @Test
    fun unmanageableHardUnderTargetOrStoppedWork_reportsHoldExpected() {
        val unmanageable = exercise(
            sets = listOf(normalSet(1, completed = true, feltManageable = false, rir = 3), normalSet(2, completed = false))
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(unmanageable))
            .isInstanceOf(ProgressionFeedbackReadiness.RecordedHoldExpected::class.java)

        val lowRir = exercise(
            sets = listOf(normalSet(1, completed = true, feltManageable = true, rir = 1), normalSet(2, completed = false))
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(lowRir))
            .isInstanceOf(ProgressionFeedbackReadiness.RecordedHoldExpected::class.java)

        val highRpe = exercise(
            sets = listOf(normalSet(1, completed = true, feltManageable = true, rpe = 9f), normalSet(2, completed = false))
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(highRpe))
            .isInstanceOf(ProgressionFeedbackReadiness.RecordedHoldExpected::class.java)

        val underTarget = exercise(
            sets = listOf(
                normalSet(1, completed = true, reps = 8, feltManageable = true, rir = 3),
                normalSet(2, completed = false)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(underTarget))
            .isInstanceOf(ProgressionFeedbackReadiness.RecordedHoldExpected::class.java)

        val stopped = exercise(
            sets = listOf(
                normalSet(1, completed = true, feltManageable = true, rir = 3),
                normalSet(2, completed = false).copy(stopReason = SetStopReason.USER_SKIPPED, stoppedAtTimestamp = 2_000L)
            )
        )
        assertThat(ProgressionFeedbackReadiness.evaluate(stopped))
            .isInstanceOf(ProgressionFeedbackReadiness.RecordedHoldExpected::class.java)
    }

    private fun exercise(
        purpose: PrescriptionPurpose = PrescriptionPurpose.ORDINARY,
        prescription: ExercisePrescription = ExercisePrescription(
            exerciseType = ExerciseType.WEIGHT_REPS,
            targetSets = 2,
            repRange = RepRange(8, 10),
            targetWeight = 40.0,
            purpose = purpose
        ),
        sets: List<WorkoutSet>
    ) = WorkoutExercise(
        id = "ex",
        sessionId = "session",
        exerciseId = "barbell-bench-press",
        orderIndex = 0,
        prescription = prescription,
        sets = sets
    )

    private fun normalSet(
        number: Int,
        completed: Boolean,
        reps: Int = 10,
        weight: Double = 40.0,
        feltManageable: Boolean? = null,
        rir: Int? = null,
        rpe: Float? = null
    ) = WorkoutSet(
        id = "set-$number",
        workoutExerciseId = "ex",
        setNumber = number,
        exerciseType = ExerciseType.WEIGHT_REPS,
        targetReps = 10,
        targetWeight = 40.0,
        completedReps = if (completed) reps else null,
        completedWeight = if (completed) weight else null,
        isCompleted = completed,
        feltManageable = feltManageable,
        rir = rir,
        rpe = rpe,
        completedAtTimestamp = if (completed) 1_000L + number else null,
        type = SetType.NORMAL
    )
}
