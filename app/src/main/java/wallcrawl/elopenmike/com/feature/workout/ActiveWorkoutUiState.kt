package wallcrawl.elopenmike.com.feature.workout

import androidx.annotation.StringRes
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidance
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidate
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionEmptyReason
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.SupersetLabel
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences

sealed interface SaveRoutineState {
    data object Idle : SaveRoutineState
    data object Saving : SaveRoutineState
    data class Saved(val templateId: String) : SaveRoutineState
    data class Failed(@StringRes val messageRes: Int) : SaveRoutineState
}

data class PainExclusionOffer(val exerciseId: String, val saving: Boolean, val saveFailed: Boolean)

/** State of the one-tap in-session exercise substitution sheet. */
sealed interface SwapSheetUiState {
    data object Closed : SwapSheetUiState

    data class Loading(
        val workoutExerciseId: String,
        val sourceExerciseId: String
    ) : SwapSheetUiState

    data class Ready(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val openSetIds: List<String>,
        val preservedResolvedSetCount: Int,
        val expectedProfileRevision: Long,
        val candidates: List<SubstitutionCandidate>
    ) : SwapSheetUiState

    data class Applying(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val selectedExerciseId: String
    ) : SwapSheetUiState

    data class Empty(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val reason: SubstitutionEmptyReason
    ) : SwapSheetUiState

    data class Conflict(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val reasons: List<SubstitutionConflictReason>
    ) : SwapSheetUiState

    data class StaleSession(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val reason: SubstitutionStaleReason
    ) : SwapSheetUiState

    data class PersistenceError(
        val workoutExerciseId: String,
        val sourceExerciseId: String,
        val openSetIds: List<String>,
        val preservedResolvedSetCount: Int,
        val expectedProfileRevision: Long,
        val candidates: List<SubstitutionCandidate>,
        val failedCandidateExerciseId: String
    ) : SwapSheetUiState
}

/** State of the live exercise picker sheet for manual/template sessions. */
data class AddExerciseSheetUiState(
    val isOpen: Boolean = false,
    val query: String = "",
    val selectedMuscle: String? = null,
    val availableMuscles: List<String> = emptyList(),
    val results: List<Exercise> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null
)

/** What finishing the workout right now would mean. */
sealed interface FinishDecision {
    /** Every planned set is resolved: finishing needs no further confirmation. */
    data object Complete : FinishDecision

    /** Sets are still open; the user is told how many before anything is persisted. */
    data class ConfirmIncomplete(val openSetCount: Int) : FinishDecision
}

/** Rest-timer state plus the remaining seconds derived from its deadline. */
data class RestTimerUiState(
    val state: RestTimerState = RestTimerState.Idle,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val naturalExpirySequence: Long = 0L
) {
    val isRunning: Boolean get() = state is RestTimerState.Running
    val isVisible: Boolean get() = state !is RestTimerState.Idle
    val progress: Float
        get() = if (isRunning && totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else 0f

    companion object {
        val Idle = RestTimerUiState()
    }
}

sealed interface ActiveWorkoutUiState {
    data object Loading : ActiveWorkoutUiState

    data class Active(
        val session: WorkoutSession,
        val currentExerciseIndex: Int = 0,
        val currentCatalogExercise: Exercise? = null,
        val weightUnit: WeightUnit = WeightUnit.LBS,
        val isSaving: Boolean = false,
        val previousSets: List<WorkoutSet> = emptyList(),
        val previousSessionTimestamp: Long? = null,
        val previousWeightUnit: WeightUnit = WeightUnit.LBS,
        val previousExerciseNote: String? = null,
        val previousExerciseNoteTimestamp: Long? = null,
        val isSavingNote: Boolean = false,
        val supersetLabel: SupersetLabel? = null,
        val supersetMemberIndices: List<Int> = emptyList(),
        // A rejected set update (e.g. a transient invalid edit slipping through, or an
        // explicit but invalid completion attempt) is recoverable: it never replaces the
        // active workout, only surfaces here to be dismissed or cleared by the next
        // successful update.
        @StringRes val setUpdateError: Int? = null,
        val restTimer: RestTimerUiState = RestTimerUiState.Idle,
        val holdTimer: HoldTimerUiState = HoldTimerUiState.Idle,
        val timerPreferences: WorkoutTimerPreferences = WorkoutTimerPreferences(),
        /** Non-null while the user is being asked to confirm finishing with open sets. */
        val pendingFinish: FinishDecision.ConfirmIncomplete? = null,
        /** True while the user is being asked to confirm discarding this workout. */
        val isConfirmingDiscard: Boolean = false,
        val programAssociation: wallcrawl.elopenmike.com.core.model.ProgramHistoryAssociation? = null,
        @StringRes val programReadError: Int? = null,
        val programFinishUnsupported: Boolean = false,
        val painExclusionOffer: PainExclusionOffer? = null,
        val firstWeightGuidance: FirstWeightGuidance = FirstWeightGuidance(),
        val swapSheet: SwapSheetUiState = SwapSheetUiState.Closed,
        val addExerciseSheet: AddExerciseSheetUiState = AddExerciseSheetUiState(),
        val pendingSelectedSetId: String? = null,
        val userDumbbellRack: DumbbellRack? = null,
        /** Most recently completed non-warmup set ID on the current exercise for 1-tap feedback. */
        val quickFeedbackSetId: String? = null,
        val progressionReadiness: ProgressionFeedbackReadiness = ProgressionFeedbackReadiness.NotApplicable
    ) : ActiveWorkoutUiState {
        val currentExercise: WorkoutExercise?
            get() = session.exercises.getOrNull(currentExerciseIndex)

        val isLastExercise: Boolean
            get() = currentExerciseIndex >= session.exercises.size - 1

        val isFirstExercise: Boolean
            get() = currentExerciseIndex <= 0

        val totalExercises: Int
            get() = session.exercises.size

        val canSwapCurrentExercise: Boolean
            get() {
                val ex = currentExercise ?: return false
                return ex.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                    !ex.isLegacyMobility &&
                    ex.sets.any { !it.isResolved }
            }

        val canAddSetsToCurrentExercise: Boolean
            get() {
                val ex = currentExercise ?: return false
                return ex.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                    !ex.isLegacyMobility &&
                    session.conditionContext == null
            }

        val canAppendExerciseToSession: Boolean
            get() = session.origin == WorkoutOrigin.CUSTOM_TEMPLATE &&
                session.conditionContext == null
    }

    data class Completed(
        val summary: WorkoutSummary,
        val session: WorkoutSession,
        val advancedPartialProgram: Boolean = false,
        val showPersonalize: Boolean = false,
        val saveRoutineState: SaveRoutineState = SaveRoutineState.Idle
    ) : ActiveWorkoutUiState

    data class Error(@StringRes val messageRes: Int) : ActiveWorkoutUiState
}

/**
 * Sets that are neither completed nor deliberately skipped or stopped.
 *
 * A skipped set is a resolved decision, so it never triggers the finish confirmation --
 * but it also never counts as completed work.
 */
internal fun WorkoutSession.openSetCount(): Int =
    exercises.sumOf { exercise -> exercise.sets.count { !it.isResolved } }

internal fun WorkoutSession.finishDecision(): FinishDecision {
    val open = openSetCount()
    return if (open == 0) FinishDecision.Complete else FinishDecision.ConfirmIncomplete(open)
}
