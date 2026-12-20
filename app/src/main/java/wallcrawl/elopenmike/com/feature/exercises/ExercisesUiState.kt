package wallcrawl.elopenmike.com.feature.exercises

import androidx.annotation.StringRes
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.Exercise

sealed interface ExercisesUiState {
    data object Loading : ExercisesUiState

    data class Success(
        val exercises: List<Exercise>,
        val query: String = "",
        val selectedMuscle: String? = null,
        val selectedEquipment: String? = null,
        val customOnly: Boolean = false,
        val availableMuscles: List<String> = emptyList(),
        val availableEquipment: List<String> = emptyList(),
        val selectedExerciseDetail: Exercise? = null,
        val selectedExerciseTemplateUsageCount: Int = 0,
        @StringRes val deleteErrorRes: Int? = null,
        /** The user's equipment, which marks what each exercise is missing; null when unknown. */
        val ownedEquipment: Set<String>? = null
    ) : ExercisesUiState

    data class Error(
        @StringRes val messageRes: Int = R.string.exercises_catalog_error
    ) : ExercisesUiState
}
