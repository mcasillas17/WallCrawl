package wallcrawl.elopenmike.com.core.model

/** Version identity of the deterministic in-session substitution policy. */
enum class SubstitutionPolicyVersion {
    REVIEWED_SUBSTITUTION_V1
}

/**
 * Structured, deterministic reasons explaining why a substitution candidate was legal and
 * how it ranked. Persisted by enum name in the immutable session snapshot and translated
 * by the presentation layer.
 *
 * Every code names a product-policy or structural fact — never a medical, injury-prevention,
 * or physiological-recovery claim.
 */
enum class SubstitutionReasonCode {
    APPROVED_SUBSTITUTION_EDGE,
    SAME_PRIMARY_MUSCLE,
    SAME_MOVEMENT_PATTERN,
    WITHIN_WEEKLY_ALLOWANCE,
    WITHIN_REMAINING_DURATION,
    PRESERVED_SESSION_CONSTRAINTS,
    CAPABILITY_COMFORTABLE,
    SUPPORTED_OPTION,
    PRIOR_HISTORY_AVAILABLE
}

/**
 * Immutable planned-versus-performed provenance recorded on a [WorkoutExercise] created
 * or replaced by a validated in-session substitution.
 *
 * When a substitution replaces an exercise with zero resolved sets, the exercise instance is
 * updated in place and retains the original [plannedExerciseId] and [plannedPrescription].
 * When one or more sets were already completed or stopped on the original exercise, those
 * resolved sets stay on that original instance (referenced by [replacedWorkoutExerciseId])
 * while the substitute instance holds only the replacement open sets.
 */
data class ExerciseSubstitutionProvenance(
    val plannedExerciseId: String,
    val plannedPrescription: ExercisePrescription,
    val policyVersion: String = SubstitutionPolicyVersion.REVIEWED_SUBSTITUTION_V1.name,
    val reasonCodes: List<String> = emptyList(),
    val replacedWorkoutExerciseId: String? = null,
    val substitutedAtTimestamp: Long
) {
    init {
        require(
            plannedExerciseId.isNotBlank() &&
                plannedExerciseId.length <= MAX_ID_LENGTH &&
                plannedExerciseId.none(Char::isISOControl)
        ) {
            "plannedExerciseId must be a non-blank bounded identifier."
        }
        require(
            policyVersion.isNotBlank() &&
                policyVersion.length <= MAX_TOKEN_LENGTH &&
                policyVersion.none(Char::isISOControl)
        ) {
            "policyVersion must be a non-blank bounded token."
        }
        require(
            reasonCodes.size <= MAX_REASON_CODES &&
                reasonCodes.distinct().size == reasonCodes.size
        ) {
            "Substitution reason codes must be bounded and distinct."
        }
        reasonCodes.forEach { code ->
            require(
                code.isNotBlank() &&
                    code.length <= MAX_TOKEN_LENGTH &&
                    code.none(Char::isISOControl) &&
                    "|||" !in code
            ) {
                "Substitution reason code must be a valid bounded token."
            }
        }
        replacedWorkoutExerciseId?.let { id ->
            require(
                id.isNotBlank() &&
                    id.length <= MAX_ID_LENGTH &&
                    id.none(Char::isISOControl)
            ) {
                "replacedWorkoutExerciseId must be a non-blank bounded identifier."
            }
        }
        require(substitutedAtTimestamp in 1L..MAX_TIMESTAMP_MILLIS) {
            "substitutedAtTimestamp must be a valid positive timestamp."
        }
    }

    companion object {
        const val MAX_ID_LENGTH: Int = 200
        const val MAX_TOKEN_LENGTH: Int = 200
        const val MAX_REASON_CODES: Int = 16
        const val MAX_TIMESTAMP_MILLIS: Long = 4_102_444_800_000L
    }
}

/** Why no reviewed substitution edges exist for the requested exercise. */
enum class SubstitutionEmptyReason {
    NO_APPROVED_SOURCE_METADATA,
    NO_APPROVED_SUBSTITUTIONS,
    UNSUPPORTED_EXERCISE_PURPOSE
}

/** Why every authored substitution edge was ruled out for the current session and profile. */
enum class SubstitutionConflictReason {
    EQUIPMENT_INCOMPATIBLE,
    CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE,
    TYPE_INCOMPATIBLE,
    ALREADY_IN_SESSION,
    WEEKLY_ALLOWANCE_EXCEEDED,
    DURATION_EXCEEDED,
    CONDITION_INCOMPATIBLE,
    METADATA_NOT_ACCEPTED,
    VALIDATION_FAILED
}

/** Why substitution evaluation could not proceed against the current workout snapshot. */
enum class SubstitutionStaleReason {
    SESSION_NOT_ACTIVE,
    EXERCISE_NOT_FOUND,
    NO_OPEN_SETS_REMAINING,
    PROFILE_OR_SESSION_CHANGED
}

/** A ranked, whole-program-validated substitution candidate ready to apply to open sets. */
data class SubstitutionCandidate(
    val exercise: Exercise,
    val prescription: ExercisePrescription,
    val openSetCount: Int,
    val estimatedDurationSeconds: Long,
    val remainingWeeklyAllowanceAfterSwap: Int?,
    val reasonCodes: List<SubstitutionReasonCode>,
    val edgeRationale: String? = null
) {
    init {
        require(openSetCount in 1..ExercisePrescription.MAX_TARGET_SETS) {
            "Substitution openSetCount must be positive and bounded."
        }
        require(prescription.targetSets == openSetCount) {
            "Substitute prescription targetSets must match the replacement open set count."
        }
        require(estimatedDurationSeconds >= 0L) {
            "estimatedDurationSeconds cannot be negative."
        }
        require(remainingWeeklyAllowanceAfterSwap == null || remainingWeeklyAllowanceAfterSwap >= 0) {
            "remainingWeeklyAllowanceAfterSwap cannot be negative."
        }
    }
}

/** Complete outcome of evaluating in-session substitutions for one active exercise. */
sealed interface SubstitutionCandidatesResult {
    data class Ready(
        val sourceWorkoutExerciseId: String,
        val sourceExerciseId: String,
        val openSetIds: List<String>,
        val preservedResolvedSetCount: Int,
        val candidates: List<SubstitutionCandidate>,
        val expectedProfileRevision: Long
    ) : SubstitutionCandidatesResult {
        init {
            require(openSetIds.isNotEmpty()) { "Ready substitution result requires open sets." }
            require(candidates.isNotEmpty()) { "Ready substitution result requires candidates." }
        }
    }

    data class Empty(val reason: SubstitutionEmptyReason) : SubstitutionCandidatesResult

    data class Conflict(val reasons: List<SubstitutionConflictReason>) : SubstitutionCandidatesResult {
        init {
            require(reasons.isNotEmpty()) { "Conflict substitution result requires at least one reason." }
        }
    }

    data class StaleSession(val reason: SubstitutionStaleReason) : SubstitutionCandidatesResult
}

/** Typed failure modes when applying an in-session swap or live session adjustment. */
enum class LiveWorkoutEditFailure {
    STALE_SESSION,
    CONFLICT,
    UNSUPPORTED_FOR_SESSION,
    LIMIT_REACHED
}

class LiveWorkoutEditException(
    val failure: LiveWorkoutEditFailure,
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/** Result of applying an in-session exercise substitution. */
data class SubstitutionApplyResult(
    val session: WorkoutSession,
    val activeWorkoutExerciseId: String,
    val activeExerciseIndex: Int
)

/** Result of adding a set or appending an exercise to an active workout. */
data class LiveSetAddedResult(
    val session: WorkoutSession,
    val addedSetId: String
)

data class LiveExerciseAppendedResult(
    val session: WorkoutSession,
    val addedWorkoutExerciseId: String,
    val exerciseIndex: Int
)
