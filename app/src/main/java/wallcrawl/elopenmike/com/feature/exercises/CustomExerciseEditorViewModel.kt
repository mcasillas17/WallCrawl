package wallcrawl.elopenmike.com.feature.exercises

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseLimitReachedException
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseTypeLockedException
import wallcrawl.elopenmike.com.core.database.repository.MissingCustomExerciseException
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles

data class CustomExerciseEditorUiState(
    val isLoading: Boolean = true,
    val exerciseId: String? = null,
    val name: String = "",
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val listedEquipment: List<String> = emptyList(),
    val setupNotes: String = "",
    val isTypeLocked: Boolean = false,
    val templateUsageCount: Int = 0,
    val hasLoadFailed: Boolean = false,
    val isMissing: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val isDirty: Boolean = false,
    val showDiscardConfirmation: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    @StringRes val errorMessage: Int? = null,
    val errorLimitArg: Int? = null
) {
    val isEditing: Boolean get() = exerciseId != null
    val isBusy: Boolean get() = isSaving || isDeleting
}

class CustomExerciseEditorViewModel(
    private val exerciseId: String?,
    private val customExerciseRepository: CustomExerciseRepository,
    private val nowTimestamp: () -> Long = System::currentTimeMillis,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    private data class Baseline(
        val name: String,
        val type: ExerciseType,
        val primaryMuscles: List<String>,
        val secondaryMuscles: List<String>,
        val listedEquipment: List<String>,
        val setupNotes: String
    )

    private val saveId: String = exerciseId
        ?: savedStateHandle.get<String>(KEY_SAVE_ID)
        ?: CustomExercise.newId().also { savedStateHandle[KEY_SAVE_ID] = it }

    private val hasRestoredDraft: Boolean = savedStateHandle.get<Boolean>(KEY_HAS_DRAFT) == true

    private var originalExercise: CustomExercise? = null
    private var baseline: Baseline = Baseline("", ExerciseType.WEIGHT_REPS, emptyList(), emptyList(), emptyList(), "")

    private val mutableState = MutableStateFlow(
        if (hasRestoredDraft) {
            CustomExerciseEditorUiState(
                isLoading = exerciseId != null,
                exerciseId = exerciseId,
                name = savedStateHandle.get<String>(KEY_NAME).orEmpty(),
                type = ExerciseType.entries.firstOrNull { it.name == savedStateHandle.get<String>(KEY_TYPE) }
                    ?: ExerciseType.WEIGHT_REPS,
                primaryMuscles = savedStateHandle.get<ArrayList<String>>(KEY_PRIMARY).orEmpty()
                    .filter { it in StandardMuscles.ALL }.distinct(),
                secondaryMuscles = savedStateHandle.get<ArrayList<String>>(KEY_SECONDARY).orEmpty()
                    .filter { it in StandardMuscles.ALL }.distinct(),
                listedEquipment = savedStateHandle.get<ArrayList<String>>(KEY_EQUIPMENT).orEmpty()
                    .filter { it in StandardEquipment.ALL }.distinct(),
                setupNotes = savedStateHandle.get<String>(KEY_NOTES).orEmpty(),
                isDirty = true
            )
        } else {
            CustomExerciseEditorUiState(
                isLoading = exerciseId != null,
                exerciseId = exerciseId
            )
        }
    )
    val uiState: StateFlow<CustomExerciseEditorUiState> = mutableState.asStateFlow()

    init {
        if (exerciseId != null) {
            viewModelScope.launch {
                try {
                    val loaded = customExerciseRepository.getActiveExerciseById(exerciseId)
                    if (loaded == null) {
                        mutableState.value = mutableState.value.copy(
                            isLoading = false,
                            isMissing = true,
                            errorMessage = R.string.custom_exercise_error_missing,
                            errorLimitArg = null
                        )
                        return@launch
                    }
                    val usage = customExerciseRepository.getUsage(exerciseId)
                    originalExercise = loaded
                    baseline = Baseline(
                        name = loaded.name,
                        type = loaded.type,
                        primaryMuscles = loaded.primaryMuscles,
                        secondaryMuscles = loaded.secondaryMuscles,
                        listedEquipment = loaded.listedEquipment,
                        setupNotes = loaded.setupNotes
                    )
                    if (hasRestoredDraft) {
                        val restored = mutableState.value
                        val safeType = if (usage.isInUse) loaded.type else restored.type
                        val updated = restored.copy(
                            isLoading = false,
                            type = safeType,
                            isTypeLocked = usage.isInUse,
                            templateUsageCount = usage.templateCount
                        )
                        mutableState.value = updated.copy(isDirty = isDirty(updated))
                    } else {
                        mutableState.value = CustomExerciseEditorUiState(
                            isLoading = false,
                            exerciseId = loaded.id,
                            name = loaded.name,
                            type = loaded.type,
                            primaryMuscles = loaded.primaryMuscles,
                            secondaryMuscles = loaded.secondaryMuscles,
                            listedEquipment = loaded.listedEquipment,
                            setupNotes = loaded.setupNotes,
                            isTypeLocked = usage.isInUse,
                            templateUsageCount = usage.templateCount,
                            isDirty = false
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    mutableState.value = mutableState.value.copy(
                        isLoading = false,
                        hasLoadFailed = true,
                        errorMessage = R.string.custom_exercise_error_load_failed,
                        errorLimitArg = null
                    )
                }
            }
        }
    }

    fun updateName(value: String) = edit { state ->
        val cleaned = value.filterNot(Char::isISOControl).take(CustomExercise.MAX_NAME_LENGTH)
        state.copy(name = cleaned, errorMessage = null, errorLimitArg = null)
    }

    fun selectType(type: ExerciseType) = edit { state ->
        if (state.isTypeLocked) {
            state.copy(errorMessage = R.string.custom_exercise_error_type_locked, errorLimitArg = null)
        } else {
            state.copy(type = type, errorMessage = null, errorLimitArg = null)
        }
    }

    fun togglePrimaryMuscle(muscle: String) = edit { state ->
        if (muscle !in StandardMuscles.ALL) return@edit state
        if (muscle in state.primaryMuscles) {
            state.copy(
                primaryMuscles = state.primaryMuscles - muscle,
                errorMessage = null,
                errorLimitArg = null
            )
        } else if (state.primaryMuscles.size >= CustomExercise.MAX_PRIMARY_MUSCLES) {
            state.copy(
                errorMessage = R.string.custom_exercise_error_primary_limit,
                errorLimitArg = CustomExercise.MAX_PRIMARY_MUSCLES
            )
        } else {
            state.copy(
                primaryMuscles = state.primaryMuscles + muscle,
                secondaryMuscles = state.secondaryMuscles - muscle,
                errorMessage = null,
                errorLimitArg = null
            )
        }
    }

    fun toggleSecondaryMuscle(muscle: String) = edit { state ->
        if (muscle !in StandardMuscles.ALL || muscle in state.primaryMuscles) return@edit state
        if (muscle in state.secondaryMuscles) {
            state.copy(
                secondaryMuscles = state.secondaryMuscles - muscle,
                errorMessage = null,
                errorLimitArg = null
            )
        } else if (state.secondaryMuscles.size >= CustomExercise.MAX_SECONDARY_MUSCLES) {
            state.copy(
                errorMessage = R.string.custom_exercise_error_secondary_limit,
                errorLimitArg = CustomExercise.MAX_SECONDARY_MUSCLES
            )
        } else {
            state.copy(
                secondaryMuscles = state.secondaryMuscles + muscle,
                errorMessage = null,
                errorLimitArg = null
            )
        }
    }

    fun toggleEquipment(equipment: String) = edit { state ->
        if (equipment !in StandardEquipment.ALL) return@edit state
        if (equipment in state.listedEquipment) {
            state.copy(
                listedEquipment = state.listedEquipment - equipment,
                errorMessage = null,
                errorLimitArg = null
            )
        } else if (state.listedEquipment.size >= CustomExercise.MAX_EQUIPMENT) {
            state.copy(
                errorMessage = R.string.custom_exercise_error_equipment_limit,
                errorLimitArg = CustomExercise.MAX_EQUIPMENT
            )
        } else {
            state.copy(
                listedEquipment = state.listedEquipment + equipment,
                errorMessage = null,
                errorLimitArg = null
            )
        }
    }

    fun updateSetupNotes(value: String) = edit { state ->
        val cleaned = value
            .filterNot { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }
            .take(CustomExercise.MAX_SETUP_NOTES_LENGTH)
        state.copy(setupNotes = cleaned, errorMessage = null, errorLimitArg = null)
    }

    fun requestDiscard() {
        val state = mutableState.value
        if (state.isBusy) return
        if (state.isDirty) {
            mutableState.value = state.copy(showDiscardConfirmation = true)
        }
    }

    fun dismissDiscard() {
        mutableState.value = mutableState.value.copy(showDiscardConfirmation = false)
    }

    fun confirmDiscard() {
        if (mutableState.value.isBusy) return
        clearDraft()
        mutableState.value = mutableState.value.copy(
            showDiscardConfirmation = false,
            isDirty = false
        )
    }

    fun requestDelete() {
        val state = mutableState.value
        if (!state.isEditing || state.isBusy || state.isMissing || state.hasLoadFailed) return
        mutableState.value = state.copy(showDeleteConfirmation = true, errorMessage = null, errorLimitArg = null)
    }

    fun dismissDelete() {
        mutableState.value = mutableState.value.copy(showDeleteConfirmation = false)
    }

    fun confirmDelete() {
        val targetId = exerciseId ?: return
        val state = mutableState.value
        if (state.isBusy) return
        mutableState.value = state.copy(
            showDeleteConfirmation = false,
            isDeleting = true,
            errorMessage = null,
            errorLimitArg = null
        )
        viewModelScope.launch {
            try {
                customExerciseRepository.deleteCustomExercise(targetId)
                clearDraft()
                mutableState.value = mutableState.value.copy(isDeleting = false, isDeleted = true)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(
                    isDeleting = false,
                    errorMessage = R.string.custom_exercise_error_delete_failed,
                    errorLimitArg = null
                )
            }
        }
    }

    fun save() {
        val state = mutableState.value
        if (state.isLoading || state.isBusy) return
        if (state.hasLoadFailed) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_load_failed,
                errorLimitArg = null
            )
            return
        }
        if (state.isMissing || (exerciseId != null && originalExercise == null)) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_missing,
                errorLimitArg = null
            )
            return
        }
        val trimmedName = state.name.trim()
        if (trimmedName.isBlank()) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_name_required,
                errorLimitArg = null
            )
            return
        }
        if (state.primaryMuscles.isEmpty()) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_primary_required,
                errorLimitArg = null
            )
            return
        }
        if (state.primaryMuscles.size > CustomExercise.MAX_PRIMARY_MUSCLES) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_primary_limit,
                errorLimitArg = CustomExercise.MAX_PRIMARY_MUSCLES
            )
            return
        }
        if (state.secondaryMuscles.size > CustomExercise.MAX_SECONDARY_MUSCLES) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_secondary_limit,
                errorLimitArg = CustomExercise.MAX_SECONDARY_MUSCLES
            )
            return
        }
        if (state.listedEquipment.size > CustomExercise.MAX_EQUIPMENT) {
            mutableState.value = state.copy(
                errorMessage = R.string.custom_exercise_error_equipment_limit,
                errorLimitArg = CustomExercise.MAX_EQUIPMENT
            )
            return
        }

        mutableState.value = state.copy(isSaving = true, errorMessage = null, errorLimitArg = null)
        val snapshot = mutableState.value
        viewModelScope.launch {
            try {
                val now = nowTimestamp().coerceAtLeast(0L)
                val created = originalExercise?.createdAtTimestamp ?: now
                val exercise = CustomExercise(
                    id = saveId,
                    name = trimmedName,
                    type = snapshot.type,
                    primaryMuscles = snapshot.primaryMuscles,
                    secondaryMuscles = snapshot.secondaryMuscles.filterNot { it in snapshot.primaryMuscles },
                    listedEquipment = snapshot.listedEquipment,
                    setupNotes = snapshot.setupNotes.trim(),
                    createdAtTimestamp = created,
                    updatedAtTimestamp = now.coerceAtLeast(created)
                )
                customExerciseRepository.saveCustomExercise(
                    exercise = exercise,
                    mustExist = originalExercise != null
                )
                clearDraft()
                mutableState.value = mutableState.value.copy(isSaving = false, isSaved = true)
            } catch (error: CancellationException) {
                throw error
            } catch (_: MissingCustomExerciseException) {
                originalExercise = null
                mutableState.value = mutableState.value.copy(
                    isSaving = false,
                    isMissing = true,
                    errorMessage = R.string.custom_exercise_error_missing,
                    errorLimitArg = null
                )
            } catch (_: CustomExerciseTypeLockedException) {
                mutableState.value = mutableState.value.copy(
                    isSaving = false,
                    isTypeLocked = true,
                    type = originalExercise?.type ?: mutableState.value.type,
                    errorMessage = R.string.custom_exercise_error_type_locked,
                    errorLimitArg = null
                )
            } catch (_: CustomExerciseLimitReachedException) {
                mutableState.value = mutableState.value.copy(
                    isSaving = false,
                    errorMessage = R.string.custom_exercise_error_limit,
                    errorLimitArg = null
                )
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(
                    isSaving = false,
                    errorMessage = R.string.custom_exercise_error_save_failed,
                    errorLimitArg = null
                )
            }
        }
    }

    private fun edit(transform: (CustomExerciseEditorUiState) -> CustomExerciseEditorUiState) {
        val current = mutableState.value
        if (current.isBusy || current.isLoading) return
        val next = transform(current)
        val dirty = isDirty(next)
        mutableState.value = next.copy(isDirty = dirty)
        persistDraft(next)
    }

    private fun isDirty(state: CustomExerciseEditorUiState): Boolean =
        state.name != baseline.name ||
            state.type != baseline.type ||
            state.primaryMuscles != baseline.primaryMuscles ||
            state.secondaryMuscles != baseline.secondaryMuscles ||
            state.listedEquipment != baseline.listedEquipment ||
            state.setupNotes != baseline.setupNotes

    private fun persistDraft(state: CustomExerciseEditorUiState) {
        savedStateHandle[KEY_HAS_DRAFT] = true
        savedStateHandle[KEY_NAME] = state.name
        savedStateHandle[KEY_TYPE] = state.type.name
        savedStateHandle[KEY_PRIMARY] = ArrayList(state.primaryMuscles)
        savedStateHandle[KEY_SECONDARY] = ArrayList(state.secondaryMuscles)
        savedStateHandle[KEY_EQUIPMENT] = ArrayList(state.listedEquipment)
        savedStateHandle[KEY_NOTES] = state.setupNotes
    }

    private fun clearDraft() {
        listOf(KEY_HAS_DRAFT, KEY_NAME, KEY_TYPE, KEY_PRIMARY, KEY_SECONDARY, KEY_EQUIPMENT, KEY_NOTES)
            .forEach { savedStateHandle.remove<Any>(it) }
    }

    companion object {
        private const val KEY_SAVE_ID = "custom_exercise_save_id"
        private const val KEY_HAS_DRAFT = "custom_exercise_has_draft"
        private const val KEY_NAME = "custom_exercise_name"
        private const val KEY_TYPE = "custom_exercise_type"
        private const val KEY_PRIMARY = "custom_exercise_primary"
        private const val KEY_SECONDARY = "custom_exercise_secondary"
        private const val KEY_EQUIPMENT = "custom_exercise_equipment"
        private const val KEY_NOTES = "custom_exercise_notes"

        fun provideFactory(
            exerciseId: String?,
            customExerciseRepository: CustomExerciseRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CustomExerciseEditorViewModel(
                    exerciseId = exerciseId,
                    customExerciseRepository = customExerciseRepository,
                    savedStateHandle = createSavedStateHandle()
                )
            }
        }
    }
}
