package wallcrawl.elopenmike.com.core.model

import java.util.UUID

/**
 * High-level generated workout recommendation.
 *
 * The title and the explanation are structured rather than written out, because the
 * planner must not depend on a display language: the screen turns [title] and [rationale]
 * into text, and the text it produced is what gets persisted when the workout is started.
 * A session written in one language therefore keeps its original wording forever, which is
 * the same rule every other piece of user-visible free text in WallCrawl follows.
 */
data class GeneratedWorkout(
    val id: String = UUID.randomUUID().toString(),
    val title: WorkoutTitleSpec,
    val focusMuscles: List<String>,
    val estimatedDurationMinutes: Int,
    val exercises: List<PlannedExercise>,
    val rationale: WorkoutRationaleSpec,
    /** Applied, canonical ranking decisions; presentation translates these facts later. */
    val rankingReasons: List<WorkoutRankingReason> = emptyList(),
    val progressionDecisions: List<ProgressionDecision> = emptyList(),
    /**
     * High-priority muscles nothing available trains as its own purpose.
     *
     * Muscle priorities are soft, so an unavailable one is not a refusal: the session is a
     * truthfully labelled alternative and this list is why. Canonical muscle names in a
     * stable order, like every other planner output, so the screen can say it in the
     * reader's language without the planner knowing one. Empty is the ordinary case.
     */
    val unavailableFocusMuscles: List<String> = emptyList(),
    /** Recorded separately from freshness: advancing the planner must not stale this plan. */
    val generationIndex: Int? = null,
    val conditionDecisions: List<ConditionPrescriptionDecision> = emptyList()
)

/** The exact condition rule provenance for one generated exercise instance. */
class ConditionPrescriptionDecision(
    val exerciseIdentity: ConditionExerciseIdentity,
    val purpose: PrescriptionPurpose,
    val executionIdentity: String,
    sourceRuleReferences: Set<ConditionRuleReference>
) {
    val sourceRuleReferences = conditionSet(sourceRuleReferences)

    init {
        requireConditionToken(executionIdentity)
        require(sourceRuleReferences.size in 1..512)
    }

    private fun valueFields(): List<Any?> = listOf(exerciseIdentity, purpose, executionIdentity, sourceRuleReferences)
    override fun equals(other: Any?): Boolean = other is ConditionPrescriptionDecision && valueFields() == other.valueFields()
    override fun hashCode(): Int = valueFields().hashCode()
}

sealed interface WorkoutRankingReason {
    data class TrainingFrequencyRecencyPreference(
        val preferredExerciseId: String,
        val alternativeExerciseId: String,
        val directPrimaryMuscle: String,
        val daysPerWeek: Int,
        val daysSinceLastPractice: Int
    ) : WorkoutRankingReason {
        init {
            require(preferredExerciseId.isNotBlank() && alternativeExerciseId.isNotBlank())
            require(preferredExerciseId != alternativeExerciseId)
            require(directPrimaryMuscle.isNotBlank() &&
                directPrimaryMuscle.length <= MuscleDoseAccounting.MAX_MUSCLE_LENGTH &&
                directPrimaryMuscle.none(Char::isISOControl))
            require(daysPerWeek in 2..6)
            require(daysSinceLastPractice in ((7 + daysPerWeek - 1) / daysPerWeek)..
                TrainingFrequencyRecencyEvidence.MAX_LAST_PRACTICE_AGE_DATES)
        }
    }
    data class SupportedRegressionPreference(
        val preferredExerciseId: String,
        val sourceExerciseId: String,
        val capability: MovementCapabilityType
    ) : WorkoutRankingReason {
        init {
            require(preferredExerciseId.isNotBlank()) {
                "preferredExerciseId must not be blank."
            }
            require(sourceExerciseId.isNotBlank()) {
                "sourceExerciseId must not be blank."
            }
            require(preferredExerciseId != sourceExerciseId) {
                "A supported regression preference needs distinct endpoints."
            }
        }
    }
}

/**
 * A persistent workout session representing either an active or completed workout.
 */
data class WorkoutSession(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val startedAtTimestamp: Long = System.currentTimeMillis(),
    val completedAtTimestamp: Long? = null,
    val targetDurationMinutes: Int = 50,
    val actualDurationMinutes: Int = 0,
    val weightUnit: WeightUnit = WeightUnit.LBS,
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val origin: WorkoutOrigin = WorkoutOrigin.PLANNER,
    val sourceTemplateId: String? = null,
    val focusMuscles: List<String> = emptyList(),
    val exercises: List<WorkoutExercise> = emptyList(),
    val notes: String = "",
    val conditionContext: SessionConditionContext? = null
) {
    val totalVolume: Double
        get() = exercises.sumOf { it.totalVolume }

    val completedSetsCount: Int
        get() = exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }

    val totalSetsCount: Int
        get() = exercises.sumOf { it.sets.size }
}

/**
 * The session without its non-training rows: legacy mobility and generated warm-up/cooldown.
 * Empty workouts predate the mobility block and retain their original training-day semantics.
 */
internal fun WorkoutSession.trainingActivity(): WorkoutSession? {
    fun WorkoutExercise.isNonTraining() = isLegacyMobility || prescription.purpose.isWorkoutPhase
    if (exercises.none { it.isNonTraining() }) return this
    val counted = exercises.filterNot { it.isNonTraining() }
    return if (counted.isEmpty()) null else copy(exercises = counted)
}

enum class SessionStatus {
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}

/** Lightweight browsing entry; exercises, sets and provenance belong to the detail read. */
data class WorkoutHistoryEntry(
    val id: String,
    val name: String,
    val completedAtTimestamp: Long?,
    val actualDurationMinutes: Int
)

/** A timestamp tie or an overlapping workout cannot establish historical evidence. */
internal fun WorkoutSession.hasValidCompletedChronology(): Boolean =
    status == SessionStatus.COMPLETED && startedAtTimestamp > 0 &&
        completedAtTimestamp != null && completedAtTimestamp >= startedAtTimestamp

internal fun WorkoutSession.isStrictlyPriorTo(viewed: WorkoutSession): Boolean =
    id != viewed.id && hasValidCompletedChronology() && viewed.hasValidCompletedChronology() &&
        requireNotNull(completedAtTimestamp) < viewed.startedAtTimestamp

/**
 * An exercise instance within an active or completed [WorkoutSession].
 */
data class WorkoutExercise(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val exerciseId: String,
    val orderIndex: Int,
    val prescription: ExercisePrescription,
    val notes: String = "",
    val sets: List<WorkoutSet> = emptyList(),
    /** Mobility from the earlier routine block is visible in history but excluded from training totals. */
    val isLegacyMobility: Boolean = false,
    /** Planned-versus-performed provenance when this slot was created or replaced by a swap. */
    val substitution: ExerciseSubstitutionProvenance? = null,
    val supersetGroupId: String? = null
) {
    init {
        require(!isLegacyMobility || prescription.purpose == PrescriptionPurpose.SUPPORTIVE)
        require(substitution == null || substitution.plannedExerciseId != exerciseId) {
            "A substitution record must reference a planned exercise distinct from the performed exercise."
        }
        require(substitution == null || substitution.replacedWorkoutExerciseId != id) {
            "A substitution record cannot reference its own workout exercise instance as replaced."
        }
        SupersetGrouping.requireValidGroupId(supersetGroupId)
    }

    /** Compatibility constructor for persisted repetition-only sessions before schema 4. */
    constructor(
        id: String = UUID.randomUUID().toString(),
        sessionId: String,
        exerciseId: String,
        orderIndex: Int,
        targetSets: Int,
        targetRepMin: Int,
        targetRepMax: Int,
        targetWeight: Double? = null,
        notes: String = "",
        sets: List<WorkoutSet> = emptyList()
    ) : this(
        id = id,
        sessionId = sessionId,
        exerciseId = exerciseId,
        orderIndex = orderIndex,
        prescription = ExercisePrescription(
            exerciseType = ExerciseType.WEIGHT_REPS,
            targetSets = targetSets,
            repRange = RepRange(targetRepMin, targetRepMax),
            targetWeight = targetWeight
        ),
        notes = notes,
        sets = sets
    )

    val totalVolume: Double
        get() = sets.filter { it.isCompleted }.sumOf { (it.completedWeight ?: 0.0) * (it.completedReps ?: 0) }

    val targetSets: Int get() = prescription.targetSets
    val targetRepMin: Int get() = prescription.repRange?.min ?: 0
    val targetRepMax: Int get() = prescription.repRange?.max ?: 0
    val targetWeight: Double? get() = prescription.targetWeight
    val targetRepRange: RepRange? get() = prescription.repRange
}

/**
 * An individual set within a [WorkoutExercise].
 */
data class WorkoutSet(
    val id: String = UUID.randomUUID().toString(),
    val workoutExerciseId: String,
    val setNumber: Int,
    val exerciseType: ExerciseType = ExerciseType.WEIGHT_REPS,
    val targetReps: Int? = null,
    val completedReps: Int? = null,
    val targetWeight: Double? = null,
    val completedWeight: Double? = null,
    val targetAssistanceWeight: Double? = null,
    val completedAssistanceWeight: Double? = null,
    val targetDurationSeconds: Int? = null,
    val completedDurationSeconds: Int? = null,
    val targetDistanceMeters: Double? = null,
    val completedDistanceMeters: Double? = null,
    val isCompleted: Boolean = false,
    val rpe: Float? = null,
    val rir: Int? = null,
    val feltManageable: Boolean? = null,
    val completedAtTimestamp: Long? = null,
    val stoppedAtTimestamp: Long? = null,
    val stopReason: SetStopReason? = null,
    val type: SetType = SetType.NORMAL
) {
    /** True once the user resolved this set, either by completing it or by stopping it. */
    val isResolved: Boolean get() = isCompleted || stopReason != null
}

enum class SetType {
    WARMUP,
    NORMAL,
    DROPSET,
    MYOREP,
    FAILURE
}
