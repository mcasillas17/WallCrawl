package wallcrawl.elopenmike.com.core.model

import java.util.UUID

/**
 * Pure, unit-safe conversions that turn generated plans, completed workouts, or existing
 * routines into valid [WorkoutTemplate] instances ready for [WorkoutTemplateRepository].
 *
 * Every conversion enforces the same boundaries templates hold everywhere:
 * - generated warm-up/cooldown phases and legacy mobility rows are excluded;
 * - per-repetition holds are stripped because templates do not persist them;
 * - loads are kept in their source unit, rounded to editable precision, and bounded to
 *   [WorkoutTemplate.maxLoad] so the routine stays startable in either unit;
 * - orphaned singleton superset group IDs are cleared;
 * - legacy routines with unconfirmed load units are never guessed or silently relabelled.
 */
object RoutineBuilder {

    fun fromGeneratedWorkout(
        workout: GeneratedWorkout,
        displayName: String,
        prescriptionUnit: WeightUnit,
        nowTimestamp: Long,
        id: String = UUID.randomUUID().toString()
    ): WorkoutTemplate {
        val safeTimestamp = nowTimestamp.coerceAtLeast(0L)
        val safeName = displayName.trim().takeSafe(WorkoutTemplate.MAX_NAME_LENGTH)
        require(safeName.isNotBlank()) { "Routine name must not be blank." }

        val trainingExercises = workout.exercises
            .filterNot { it.prescription.purpose.isWorkoutPhase }
            .take(WorkoutTemplate.MAX_EXERCISES)
        require(trainingExercises.isNotEmpty()) {
            "A generated workout must contain at least one training exercise to save as a routine."
        }

        val cleanedGroups = SupersetGrouping.cleanupSingletonGroupIds(
            trainingExercises.map { it.supersetGroupId }
        )
        val exercises = trainingExercises.mapIndexed { index, exercise ->
            PlannedExercise(
                exerciseId = exercise.exerciseId,
                prescription = exercise.prescription.forTemplate(prescriptionUnit),
                notes = "",
                supersetGroupId = cleanedGroups[index]
            )
        }

        return WorkoutTemplate(
            id = id,
            name = safeName,
            notes = "",
            createdAtTimestamp = safeTimestamp,
            updatedAtTimestamp = safeTimestamp,
            exercises = exercises,
            weightUnit = prescriptionUnit
        )
    }

    /**
     * Builds a new reusable routine from an immutable [WorkoutSession] without mutating it.
     *
     * For weighted and assisted exercises, if the user completed working sets in the session,
     * the routine captures the latest completed working load (bounded to editable precision);
     * otherwise it keeps the session's prescribed target.
     */
    fun fromWorkoutSession(
        session: WorkoutSession,
        fallbackName: String,
        nowTimestamp: Long,
        id: String = UUID.randomUUID().toString()
    ): WorkoutTemplate {
        val safeTimestamp = nowTimestamp.coerceAtLeast(0L)
        val rawName = session.name.trim().ifBlank { fallbackName.trim() }
        val safeName = rawName.takeSafe(WorkoutTemplate.MAX_NAME_LENGTH)
        require(safeName.isNotBlank()) { "Routine name must not be blank." }

        val trainingExercises = session.exercises
            .sortedWith(compareBy<WorkoutExercise> { it.orderIndex }.thenBy { it.id })
            .filterNot { it.isLegacyMobility || it.prescription.purpose.isWorkoutPhase }
            .take(WorkoutTemplate.MAX_EXERCISES)
        require(trainingExercises.isNotEmpty()) {
            "A workout session must contain at least one training exercise to save as a routine."
        }

        val cleanedGroups = SupersetGrouping.cleanupSingletonGroupIds(
            trainingExercises.map { it.supersetGroupId }
        )
        val unit = session.weightUnit
        val exercises = trainingExercises.mapIndexed { index, exercise ->
            val basePrescription = exercise.prescription.forTemplate(unit)
            val workingSets = exercise.sets
                .sortedWith(compareBy<WorkoutSet> { it.setNumber }.thenBy { it.id })
                .filter { it.isCompleted && it.type != SetType.WARMUP && it.stopReason == null }
            val resolvedPrescription = when (basePrescription.exerciseType) {
                ExerciseType.WEIGHT_REPS -> {
                    val lastWeight = workingSets
                        .mapNotNull { it.completedWeight?.takeIf { w -> w.isFinite() && w > 0.0 } }
                        .lastOrNull()
                    if (lastWeight != null) {
                        basePrescription.copy(targetWeight = clampTemplateLoad(lastWeight, unit))
                    } else {
                        basePrescription
                    }
                }

                ExerciseType.ASSISTED_BODYWEIGHT -> {
                    val lastAssistance = workingSets
                        .mapNotNull { it.completedAssistanceWeight?.takeIf { w -> w.isFinite() && w >= 0.0 } }
                        .lastOrNull()
                    if (lastAssistance != null) {
                        basePrescription.copy(targetAssistanceWeight = clampTemplateLoad(lastAssistance, unit))
                    } else {
                        basePrescription
                    }
                }

                else -> basePrescription
            }
            PlannedExercise(
                exerciseId = exercise.exerciseId,
                prescription = resolvedPrescription,
                notes = exercise.notes.trim().takeSafe(WorkoutTemplate.MAX_EXERCISE_NOTES_LENGTH),
                supersetGroupId = cleanedGroups[index]
            )
        }

        return WorkoutTemplate(
            id = id,
            name = safeName,
            notes = session.notes.trim().takeSafe(WorkoutTemplate.MAX_NOTES_LENGTH),
            createdAtTimestamp = safeTimestamp,
            updatedAtTimestamp = safeTimestamp,
            exercises = exercises,
            weightUnit = unit
        )
    }

    /**
     * Duplicates an existing routine under a new identifier and timestamps.
     *
     * Refuses a legacy routine whose loads have no confirmed unit so duplication never
     * guesses a unit or silently relabels stored numbers.
     */
    fun duplicate(
        template: WorkoutTemplate,
        duplicatedName: String,
        nowTimestamp: Long,
        id: String = UUID.randomUUID().toString()
    ): WorkoutTemplate {
        if (template.requiresUnitConfirmation) throw UnconfirmedTemplateUnitException()
        val safeTimestamp = nowTimestamp.coerceAtLeast(0L)
        val safeName = duplicatedName.trim().takeSafe(WorkoutTemplate.MAX_NAME_LENGTH)
        require(safeName.isNotBlank()) { "Duplicated routine name must not be blank." }
        return WorkoutTemplate(
            id = id,
            name = safeName,
            notes = template.notes.trim().takeSafe(WorkoutTemplate.MAX_NOTES_LENGTH),
            createdAtTimestamp = safeTimestamp,
            updatedAtTimestamp = safeTimestamp,
            exercises = template.exercises.map { it.copy(notes = it.notes.trim()) },
            weightUnit = template.weightUnit
        )
    }

    private fun ExercisePrescription.forTemplate(unit: WeightUnit): ExercisePrescription = copy(
        targetWeight = targetWeight?.let { clampTemplateLoad(it, unit) },
        targetAssistanceWeight = targetAssistanceWeight?.let { clampTemplateLoad(it, unit) },
        targetDistanceMeters = targetDistanceMeters?.let { roundForEditing(it).coerceIn(ExercisePrescription.MIN_DISTANCE_METERS, ExercisePrescription.MAX_DISTANCE_METERS) },
        purpose = if (purpose.isWorkoutPhase) PrescriptionPurpose.ORDINARY else purpose,
        holdSeconds = null
    )

    private fun clampTemplateLoad(load: Double, unit: WeightUnit): Double =
        roundForEditing(load).coerceIn(0.0, WorkoutTemplate.maxLoad(unit))

    /** Truncates to [maxLength] UTF-16 code units without splitting a surrogate pair. */
    fun String.takeSafe(maxLength: Int): String =
        take(maxLength).let {
            if (it.length == maxLength && it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it
        }
}
