package wallcrawl.elopenmike.com.feature.workout

import wallcrawl.elopenmike.com.core.ai.ProgressionEngine
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.MeasurementPrecision
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSet

/**
 * Live, deterministic summary of whether the current exercise's completed work sets carry
 * the explicit feedback (`feltManageable` + `rir`/`rpe`) required by [ProgressionEngine].
 *
 * Never fabricates feedback and never promises progression on its own (progression also
 * depends on two consecutive matching sessions and configured bounds).
 */
sealed interface ProgressionFeedbackReadiness {
    data object NotApplicable : ProgressionFeedbackReadiness

    data class NeedsFeedback(
        val missingManageableCount: Int,
        val missingEffortCount: Int,
        val completedWorkSets: Int,
        val totalWorkSets: Int
    ) : ProgressionFeedbackReadiness

    data class RecordedQualifying(
        val completedWorkSets: Int,
        val totalWorkSets: Int,
        val allWorkSetsCompleted: Boolean
    ) : ProgressionFeedbackReadiness

    data class RecordedHoldExpected(
        val completedWorkSets: Int,
        val totalWorkSets: Int,
        val allWorkSetsCompleted: Boolean
    ) : ProgressionFeedbackReadiness

    companion object {
        fun evaluate(exercise: WorkoutExercise): ProgressionFeedbackReadiness {
            val prescription = exercise.prescription
            if (prescription.purpose != PrescriptionPurpose.ORDINARY ||
                exercise.isLegacyMobility ||
                prescription.exerciseType == ExerciseType.DISTANCE_DURATION
            ) {
                return NotApplicable
            }

            val workSets = exercise.sets.filter { it.type != SetType.WARMUP }
            if (workSets.isEmpty()) return NotApplicable

            val completed = workSets.filter { it.isCompleted }
            if (completed.isEmpty()) return NotApplicable

            val missingManageable = completed.count { it.feltManageable == null }
            val missingEffort = completed.count { it.rir == null && it.rpe == null }
            val totalWorkSets = workSets.size

            if (missingManageable > 0 || missingEffort > 0) {
                return NeedsFeedback(
                    missingManageableCount = missingManageable,
                    missingEffortCount = missingEffort,
                    completedWorkSets = completed.size,
                    totalWorkSets = totalWorkSets
                )
            }

            val hasStoppedWork = workSets.any { it.stopReason != null || it.stoppedAtTimestamp != null }
            val hasNonNormalWork = workSets.any { it.type != SetType.NORMAL }
            val allQualify = !hasStoppedWork && !hasNonNormalWork && completed.all { set ->
                qualifiesForProgression(set, prescription)
            }
            val allDone = completed.size == totalWorkSets
            return if (allQualify) {
                RecordedQualifying(
                    completedWorkSets = completed.size,
                    totalWorkSets = totalWorkSets,
                    allWorkSetsCompleted = allDone
                )
            } else {
                RecordedHoldExpected(
                    completedWorkSets = completed.size,
                    totalWorkSets = totalWorkSets,
                    allWorkSetsCompleted = allDone
                )
            }
        }

        private fun qualifiesForProgression(
            set: WorkoutSet,
            prescription: ExercisePrescription
        ): Boolean {
            if (set.feltManageable != true) return false
            if (set.rir == null && set.rpe == null) return false
            if (set.rir?.let { it < ProgressionEngine.MIN_QUALIFYING_RIR } == true) return false
            if (set.rpe?.let { it > ProgressionEngine.MAX_QUALIFYING_RPE } == true) return false
            val repsMet = prescription.repRange?.let { (set.completedReps ?: 0) >= it.max } ?: true
            val loadMet = prescription.targetWeight?.let { target ->
                set.completedWeight?.let { MeasurementPrecision.sameEditableValue(it, target) } == true
            } ?: true
            val assistMet = prescription.targetAssistanceWeight?.let { target ->
                set.completedAssistanceWeight?.let { MeasurementPrecision.sameEditableValue(it, target) } == true
            } ?: true
            val durationMet = prescription.targetDurationSeconds?.let {
                (set.completedDurationSeconds ?: 0) >= it
            } ?: true
            return repsMet && loadMet && assistMet && durationMet
        }
    }
}
