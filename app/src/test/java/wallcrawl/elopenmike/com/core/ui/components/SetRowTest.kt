package wallcrawl.elopenmike.com.core.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class SetRowTest {

    // The load-field label and the rest countdown are string resources now, so they are
    // covered where resources can actually be read: `SafetyCopyTest` for the wording that
    // must stay non-diagnostic in both languages, and `LocaleFormattingTest` for the
    // countdown's digits.

    @Test
    fun isSubmittableFor_incompleteSet_isAlwaysSubmittableRegardlessOfPartialData() {
        // Partial progress toward an incomplete set is always safe to persist -- the
        // repository already allows a partial edit as long as isCompleted stays false.
        val performance = SetPerformanceInput(reps = null, weight = null, isCompleted = false)

        assertThat(performance.isSubmittableFor(ExerciseType.WEIGHT_REPS)).isTrue()
    }

    @Test
    fun isSubmittableFor_completedWeightRepsWithNullWeight_isNotSubmittable() {
        // Reproduces clearing the load field on an already-completed set to retype it:
        // this transient value must not be sent to the repository as a completion.
        val performance = SetPerformanceInput(reps = 10, weight = null, isCompleted = true)

        assertThat(performance.isSubmittableFor(ExerciseType.WEIGHT_REPS)).isFalse()
    }

    @Test
    fun isSubmittableFor_completedWeightRepsWithZeroWeight_isNotSubmittable() {
        val performance = SetPerformanceInput(reps = 10, weight = 0.0, isCompleted = true)

        assertThat(performance.isSubmittableFor(ExerciseType.WEIGHT_REPS)).isFalse()
    }

    @Test
    fun isSubmittableFor_completedWeightRepsWithNullOrZeroReps_isNotSubmittable() {
        // Reproduces the same latent problem for the reps field.
        assertThat(
            SetPerformanceInput(reps = null, weight = 20.0, isCompleted = true)
                .isSubmittableFor(ExerciseType.WEIGHT_REPS)
        ).isFalse()
        assertThat(
            SetPerformanceInput(reps = 0, weight = 20.0, isCompleted = true)
                .isSubmittableFor(ExerciseType.WEIGHT_REPS)
        ).isFalse()
    }

    @Test
    fun isSubmittableFor_completedWeightRepsWithValidData_isSubmittable() {
        val performance = SetPerformanceInput(reps = 10, weight = 20.0, isCompleted = true)

        assertThat(performance.isSubmittableFor(ExerciseType.WEIGHT_REPS)).isTrue()
    }

    @Test
    fun isSubmittableFor_completedBodyweightRepsRequiresOnlyPositiveReps() {
        assertThat(
            SetPerformanceInput(reps = 10, isCompleted = true)
                .isSubmittableFor(ExerciseType.BODYWEIGHT_REPS)
        ).isTrue()
        assertThat(
            SetPerformanceInput(reps = null, isCompleted = true)
                .isSubmittableFor(ExerciseType.BODYWEIGHT_REPS)
        ).isFalse()
    }

    @Test
    fun isSubmittableFor_completedDurationSetRequiresPositiveDuration() {
        assertThat(
            SetPerformanceInput(durationSeconds = 45, isCompleted = true)
                .isSubmittableFor(ExerciseType.DURATION)
        ).isTrue()
        assertThat(
            SetPerformanceInput(durationSeconds = null, isCompleted = true)
                .isSubmittableFor(ExerciseType.DURATION)
        ).isFalse()
    }

    @Test
    fun isSubmittableFor_completedDistanceDurationSetAcceptsEitherDistanceOrDuration() {
        assertThat(
            SetPerformanceInput(distanceMeters = 100.0, isCompleted = true)
                .isSubmittableFor(ExerciseType.DISTANCE_DURATION)
        ).isTrue()
        assertThat(
            SetPerformanceInput(durationSeconds = 60, isCompleted = true)
                .isSubmittableFor(ExerciseType.DISTANCE_DURATION)
        ).isTrue()
        assertThat(
            SetPerformanceInput(isCompleted = true)
                .isSubmittableFor(ExerciseType.DISTANCE_DURATION)
        ).isFalse()
    }

    @Test
    fun repeatedFineStepsPreserveHundredthsAndClampAtTheLimit() {
        var load = 12.34
        repeat(10) { load = SetInputField.LOAD.stepped(load, true, increment = 0.01) }
        assertThat(load).isEqualTo(12.44)
        val precise = SetInputField.LOAD.stepped(101.123456789, true, increment = 0.01)
        assertThat(LocaleFormatting.parseExactMeasurement(exactMeasurement(precise, ','))).isEqualTo(101.133456789)
        assertThat(SetInputField.LOAD.stepped(0.005, false, increment = 0.01)).isEqualTo(0.0)
        assertThat(SetInputField.DISTANCE.stepped(999_999.99, true, increment = 0.1))
            .isEqualTo(SetInputField.DISTANCE.maximum)
    }

    @Test
    fun stepSize_matchesWhatTheFieldIsActuallyAdjustedByInAGym() {
        assertThat(SetInputField.REPS.stepSize).isEqualTo(1.0)
        assertThat(SetInputField.LOAD.stepSize).isEqualTo(2.5)
        assertThat(SetInputField.ASSISTANCE.stepSize).isEqualTo(2.5)
        assertThat(SetInputField.DURATION.stepSize).isEqualTo(5.0)
        assertThat(SetInputField.DISTANCE.stepSize).isEqualTo(50.0)
    }

    @Test
    fun stepping_movesByOneStepAndNeverBelowZero() {
        assertThat(SetInputField.REPS.stepped(current = 9.0, increase = true)).isEqualTo(10.0)
        assertThat(SetInputField.REPS.stepped(current = 1.0, increase = false)).isEqualTo(0.0)
        assertThat(SetInputField.REPS.stepped(current = 0.0, increase = false)).isEqualTo(0.0)
        assertThat(SetInputField.LOAD.stepped(current = 40.0, increase = true)).isEqualTo(42.5)
        assertThat(SetInputField.LOAD.stepped(current = 1.0, increase = false)).isEqualTo(0.0)
    }

    @Test
    fun steppingFromAnEmptyField_startsFromTheFallbackTargetRatherThanInventingALoad() {
        // A null target means no confirmed baseline exists, so the first press must not
        // conjure a load out of nowhere; it starts at one step above nothing.
        assertThat(SetInputField.LOAD.stepped(current = null, increase = true, fallback = 20.0))
            .isEqualTo(20.0)
        assertThat(SetInputField.LOAD.stepped(current = null, increase = true, fallback = null))
            .isEqualTo(2.5)
        assertThat(SetInputField.LOAD.stepped(current = null, increase = false, fallback = null))
            .isEqualTo(0.0)
    }

    @Test
    fun stepping_staysWithinTheLoggableRange() {
        assertThat(SetInputField.REPS.stepped(current = 1_000.0, increase = true))
            .isEqualTo(1_000.0)
        assertThat(SetInputField.LOAD.stepped(current = 100_000.0, increase = true))
            .isEqualTo(100_000.0)
    }

    @Test
    fun previousComparableValue_isOfferedOnlyWhenThePreviousSetActuallyRecordedIt() {
        val previous = WorkoutSet(
            id = "previous",
            workoutExerciseId = "exercise",
            setNumber = 1,
            exerciseType = ExerciseType.WEIGHT_REPS,
            completedReps = 10,
            completedWeight = 40.0,
            isCompleted = true
        )

        assertThat(SetInputField.LOAD.previousValue(previous)).isEqualTo(40.0)
        assertThat(SetInputField.REPS.previousValue(previous)).isEqualTo(10.0)
        assertThat(SetInputField.DURATION.previousValue(previous)).isNull()
        assertThat(SetInputField.LOAD.previousValue(null)).isNull()
    }

    @Test
    fun previousComparableValue_ignoresASetThatWasSkippedOrNeverCompleted() {
        val skipped = WorkoutSet(
            id = "previous",
            workoutExerciseId = "exercise",
            setNumber = 1,
            exerciseType = ExerciseType.WEIGHT_REPS,
            completedReps = 5,
            completedWeight = 40.0,
            stopReason = SetStopReason.USER_SKIPPED,
            stoppedAtTimestamp = 10L,
            isCompleted = false
        )

        assertThat(SetInputField.LOAD.previousValue(skipped)).isNull()
        assertThat(SetInputField.REPS.previousValue(skipped)).isNull()
    }

    @Test
    fun fieldsForExerciseType_exposeOnlyTheMeasurementsThatTypeSupports() {
        assertThat(SetInputField.forType(ExerciseType.WEIGHT_REPS))
            .containsExactly(SetInputField.LOAD, SetInputField.REPS).inOrder()
        assertThat(SetInputField.forType(ExerciseType.BODYWEIGHT_REPS))
            .containsExactly(SetInputField.REPS)
        assertThat(SetInputField.forType(ExerciseType.ASSISTED_BODYWEIGHT))
            .containsExactly(SetInputField.ASSISTANCE, SetInputField.REPS).inOrder()
        assertThat(SetInputField.forType(ExerciseType.DURATION))
            .containsExactly(SetInputField.DURATION)
        assertThat(SetInputField.forType(ExerciseType.DISTANCE_DURATION))
            .containsExactly(SetInputField.DISTANCE, SetInputField.DURATION).inOrder()
    }

    @Test
    fun parseTypedInput_acceptsLocaleDecimalsAndRejectsMalformedOrOutOfRange() {
        assertThat(SetInputField.LOAD.parseTypedInput("135.5"))
            .isEqualTo(TypedFieldInputResult.Valid(135.5))
        assertThat(SetInputField.LOAD.parseTypedInput("62,25"))
            .isEqualTo(TypedFieldInputResult.Valid(62.25))
        assertThat(SetInputField.LOAD.parseTypedInput("   "))
            .isEqualTo(TypedFieldInputResult.Empty)
        assertThat(SetInputField.LOAD.parseTypedInput("12.345"))
            .isEqualTo(TypedFieldInputResult.InvalidDecimal)
        assertThat(SetInputField.LOAD.parseTypedInput("12."))
            .isEqualTo(TypedFieldInputResult.InvalidDecimal)
        assertThat(SetInputField.LOAD.parseTypedInput("100001"))
            .isEqualTo(TypedFieldInputResult.OutOfRange)

        assertThat(SetInputField.REPS.parseTypedInput("12"))
            .isEqualTo(TypedFieldInputResult.Valid(12.0))
        assertThat(SetInputField.REPS.parseTypedInput("8.5"))
            .isEqualTo(TypedFieldInputResult.InvalidInteger)
        assertThat(SetInputField.REPS.parseTypedInput("1001"))
            .isEqualTo(TypedFieldInputResult.OutOfRange)
    }

    @Test
    fun stepRpe_startsAtRealisticWorkingRangeWhenUnsetAndClampsWithinBounds() {
        assertThat(stepRpe(current = null, increase = true)).isEqualTo(7.0f)
        assertThat(stepRpe(current = null, increase = false)).isEqualTo(6.0f)
        assertThat(stepRpe(current = 7.0f, increase = true)).isEqualTo(7.5f)
        assertThat(stepRpe(current = 7.0f, increase = false)).isEqualTo(6.5f)
        assertThat(stepRpe(current = 10.0f, increase = true)).isEqualTo(10.0f)
        assertThat(stepRpe(current = 0.0f, increase = false)).isEqualTo(0.0f)
    }

}
