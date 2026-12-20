package wallcrawl.elopenmike.com.core.ai

import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePerformanceHistory
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.convertWeight

/**
 * Converts completed workout sessions into the compact performance summaries used by
 * workout planners. The analyzer is pure so history policy stays independent of Room.
 */
class WorkoutHistoryAnalyzer {

    fun exerciseHistory(
        sessions: List<WorkoutSession>,
        targetWeightUnit: WeightUnit = WeightUnit.LBS
    ): Map<String, ExercisePerformanceHistory> {
        val completedSessions = sessions
            .filter { it.status == SessionStatus.COMPLETED && it.completedAtTimestamp != null }
            .sortedByDescending { it.completedAtTimestamp }

        val performancesByExerciseId = completedSessions
            .flatMap { session ->
                session.exercises.filter { it.prescription.purpose == PrescriptionPurpose.ORDINARY }.map { exercise ->
                    ExercisePerformance(
                        exerciseId = exercise.exerciseId,
                        completedAtTimestamp = session.completedAtTimestamp ?: Long.MIN_VALUE,
                        completedSets = exercise.sets
                            .completedPerformanceSets()
                            .map { set ->
                                set.convertWeights(
                                    from = session.weightUnit,
                                    to = targetWeightUnit
                                )
                            }
                    )
                }
            }
            .filter { it.completedSets.isNotEmpty() }
            .groupBy { it.exerciseId }

        return performancesByExerciseId.mapValues { (exerciseId, performances) ->
            val latestPerformance = performances.maxBy { it.completedAtTimestamp }
            val latestSet = latestPerformance.completedSets.maxBy { it.setNumber }
            val bestEstimatedOneRepMax = performances
                .asSequence()
                .flatMap { it.completedSets.asSequence() }
                .mapNotNull(::estimatedOneRepMax)
                .maxOrNull()

            ExercisePerformanceHistory(
                exerciseId = exerciseId,
                lastWeight = latestSet.completedWeight,
                lastReps = latestSet.completedReps,
                bestEstimated1RM = bestEstimatedOneRepMax,
                recentSets = latestPerformance.completedSets.sortedBy { it.setNumber }
            )
        }
    }

    fun recentlyTrainedMuscles(
        sessions: List<WorkoutSession>,
        nowTimestamp: Long,
        lookbackHours: Int = DEFAULT_HISTORY_LOOKBACK_HOURS,
        exercisesById: Map<String, Exercise> = emptyMap()
    ): List<String> {
        require(lookbackHours >= 0) { "lookbackHours must not be negative." }
        val earliestTimestamp = nowTimestamp - (lookbackHours * HOUR_MILLIS)

        return sessions
            .asSequence()
            .filter { session ->
                val completedAt = session.completedAtTimestamp
                session.status == SessionStatus.COMPLETED &&
                    completedAt != null &&
                    completedAt in earliestTimestamp..nowTimestamp
            }
            .sortedByDescending { it.completedAtTimestamp }
            .flatMap { session ->
                if (session.exercises.none { it.prescription.purpose == PrescriptionPurpose.SUPPORTIVE }) {
                    session.focusMuscles.asSequence()
                } else {
                    val ordinaryMuscles = session.exercises
                        .filter { it.prescription.purpose == PrescriptionPurpose.ORDINARY }
                        .flatMap { exercisesById[it.exerciseId]?.primaryMuscles.orEmpty() }.toSet()
                    session.focusMuscles.asSequence().filter { it in ordinaryMuscles }
                }
            }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun latestCompletedExercisePerformance(
        sessions: List<WorkoutSession>,
        exerciseId: String,
        purpose: PrescriptionPurpose = PrescriptionPurpose.ORDINARY,
        isLegacyMobility: Boolean = false
    ): CompletedExercisePerformance? {
        require(exerciseId.isNotBlank()) { "exerciseId must not be blank." }

        return sessions
            .asSequence()
            .filter { it.status == SessionStatus.COMPLETED && it.completedAtTimestamp != null }
            .sortedByDescending { it.completedAtTimestamp }
            .mapNotNull { session ->
                val completedSets = session.exercises
                    .firstOrNull { it.exerciseId == exerciseId && it.prescription.purpose == purpose && it.isLegacyMobility == isLegacyMobility }
                    ?.let { instance ->
                        val completed = instance.sets.completedPerformanceSets()
                        if (instance.prescription.exerciseType == ExerciseType.WEIGHT_REPS &&
                            purpose == PrescriptionPurpose.ORDINARY && !isLegacyMobility) {
                            completed.filter { set ->
                                set.exerciseType == ExerciseType.WEIGHT_REPS && set.type != SetType.WARMUP &&
                                    set.stopReason == null && set.stoppedAtTimestamp == null && (set.completedWeight ?: 0.0) > 0.0 &&
                                    set.completedAssistanceWeight == null && set.completedDistanceMeters == null && set.completedDurationSeconds == null
                            }
                        } else completed
                    }
                    ?.sortedBy { it.setNumber }
                    .orEmpty()
                if (completedSets.isEmpty()) {
                    null
                } else {
                    CompletedExercisePerformance(
                        sessionCompletedAtTimestamp = requireNotNull(session.completedAtTimestamp),
                        weightUnit = session.weightUnit,
                        sets = completedSets
                    )
                }
            }
            .firstOrNull()
    }

    /**
     * Returns the most recent user-authored note recorded on [exerciseId] in a completed
     * session, ignoring blank notes and unmodified catalog coaching summaries.
     */
    fun latestExerciseNote(
        sessions: List<WorkoutSession>,
        exerciseId: String,
        catalogCoachingSummary: String? = null
    ): PreviousExerciseNote? {
        require(exerciseId.isNotBlank()) { "exerciseId must not be blank." }
        val normalizedCatalogNote = catalogCoachingSummary?.trim()
        return sessions
            .asSequence()
            .filter { it.status == SessionStatus.COMPLETED && it.completedAtTimestamp != null }
            .sortedByDescending { it.completedAtTimestamp }
            .mapNotNull { session ->
                val note = session.exercises
                    .asSequence()
                    .filter { it.exerciseId == exerciseId }
                    .map { it.notes.trim() }
                    .firstOrNull { trimmed ->
                        trimmed.isNotEmpty() && trimmed != normalizedCatalogNote
                    }
                    ?: return@mapNotNull null
                PreviousExerciseNote(
                    note = note,
                    sessionCompletedAtTimestamp = requireNotNull(session.completedAtTimestamp)
                )
            }
            .firstOrNull()
    }

    private fun List<WorkoutSet>.completedPerformanceSets(): List<WorkoutSet> =
        filter { set ->
            set.isCompleted &&
                set.completedReps != null &&
                set.completedReps > 0 &&
                (set.completedWeight == null ||
                    (set.completedWeight.isFinite() && set.completedWeight >= 0.0))
        }

    private fun estimatedOneRepMax(set: WorkoutSet): Double? {
        val weight = set.completedWeight ?: return null
        val reps = set.completedReps ?: return null
        if (!weight.isFinite() || weight <= 0.0 || reps <= 0) return null
        return weight * (1.0 + reps / 30.0)
    }

    private fun WorkoutSet.convertWeights(from: WeightUnit, to: WeightUnit): WorkoutSet = copy(
        targetWeight = targetWeight.convertIfValid(from, to),
        completedWeight = completedWeight.convertIfValid(from, to)
    )

    private fun Double?.convertIfValid(from: WeightUnit, to: WeightUnit): Double? =
        this?.takeIf { it.isFinite() && it >= 0.0 }?.let { convertWeight(it, from, to) }

    private data class ExercisePerformance(
        val exerciseId: String,
        val completedAtTimestamp: Long,
        val completedSets: List<WorkoutSet>
    )

    private companion object {
        /**
         * How far back completed sessions are read when summarising recent focus muscles.
         *
         * This is a history-selection window, not a validated recovery interval: no rule
         * treats a muscle inside or outside it as recovered, overloaded, or ready.
         */
        const val DEFAULT_HISTORY_LOOKBACK_HOURS = 72
        const val HOUR_MILLIS = 60 * 60 * 1_000L
    }
}

data class CompletedExercisePerformance(
    val sessionCompletedAtTimestamp: Long,
    val weightUnit: WeightUnit,
    val sets: List<WorkoutSet>
)

data class PreviousExerciseNote(
    val note: String,
    val sessionCompletedAtTimestamp: Long
)
