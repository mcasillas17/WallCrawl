package wallcrawl.elopenmike.com.feature.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseRepository
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.hasRequiredEquipment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ExercisesViewModel(
    private val exerciseCatalog: ExerciseCatalog,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** The equipment from the user's profile; null when there is none to sort by. */
    ownedEquipment: Flow<Set<String>?> = flowOf(null),
    private val customExerciseRepository: CustomExerciseRepository? = null
) : ViewModel() {

    private data class FilterParams(
        val query: String,
        val muscle: String?,
        val equipment: String?,
        val customOnly: Boolean
    )

    private val queryFlow = savedState.getStateFlow("query", "")
    private val selectedMuscleFlow = savedState.getStateFlow<String?>("muscle", null)
    private val selectedEquipmentFlow = savedState.getStateFlow<String?>("equipment", null)
    private val customOnlyFlow = savedState.getStateFlow("customOnly", false)
    private val deleteErrorFlow = MutableStateFlow<Int?>(null)

    private val selectedExerciseDetailFlow = combine(
        savedState.getStateFlow<String?>("exerciseId", null),
        exerciseCatalog.getAllExercises()
    ) { id, all ->
        id?.let { target -> all.firstOrNull { it.id.equals(target, ignoreCase = true) } }
    }.mapLatest { detail ->
        val repository = customExerciseRepository
        val templateCount = if (detail?.isCustom == true && repository != null) {
            runCatching { repository.getUsage(detail.id).templateCount }.getOrDefault(0)
        } else 0
        detail to templateCount
    }

    private val filterParamsFlow = combine(
        queryFlow,
        selectedMuscleFlow,
        selectedEquipmentFlow,
        customOnlyFlow
    ) { query, muscle, equipment, customOnly ->
        FilterParams(query, muscle, equipment, customOnly)
    }

    private val searchResultsFlow = combine(
        filterParamsFlow.flatMapLatest { params ->
            exerciseCatalog.searchExercises(
                query = params.query,
                muscle = params.muscle,
                equipment = params.equipment
            ).map { list ->
                val filtered = if (params.customOnly) list.filter(Exercise::isCustom) else list
                filtered to params
            }
        },
        ownedEquipment
    ) { (exercises, params), owned ->
        // What the user can do with their equipment comes first; catalog order holds within each group.
        val sorted = if (owned == null) exercises else exercises.sortedBy { !it.hasRequiredEquipment(owned) }
        Triple(sorted, params, owned)
    }

    private val results = combine(
        searchResultsFlow,
        selectedExerciseDetailFlow,
        deleteErrorFlow
    ) { (exercises, params, owned), (detail, templateUsageCount), deleteError ->
        val muscles = exerciseCatalog.getMuscleGroups()
        val eqTypes = exerciseCatalog.getEquipmentTypes()

        val state: ExercisesUiState = ExercisesUiState.Success(
            exercises = exercises,
            query = params.query,
            selectedMuscle = params.muscle,
            selectedEquipment = params.equipment,
            customOnly = params.customOnly,
            availableMuscles = muscles,
            availableEquipment = eqTypes,
            selectedExerciseDetail = detail,
            selectedExerciseTemplateUsageCount = templateUsageCount,
            deleteErrorRes = deleteError,
            ownedEquipment = owned
        )
        state
    }.catch { error ->
        if (error is CancellationException) throw error
        emit(ExercisesUiState.Error())
    }
    private val loadAttempt = MutableStateFlow(0)
    val uiState: StateFlow<ExercisesUiState> = loadAttempt.flatMapLatest {
        results.onStart { emit(ExercisesUiState.Loading) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExercisesUiState.Loading
    )

    fun retryLoad() { loadAttempt.value++ }

    fun onQueryChanged(newQuery: String) {
        savedState["query"] = newQuery.take(256)
    }

    fun selectMuscle(muscle: String?) {
        savedState["muscle"] = if (selectedMuscleFlow.value == muscle) null else muscle
    }

    fun selectEquipment(equipment: String?) {
        savedState["equipment"] = if (selectedEquipmentFlow.value == equipment) null else equipment
    }

    fun toggleCustomOnly() {
        savedState["customOnly"] = !customOnlyFlow.value
    }

    fun setCustomOnly(enabled: Boolean) {
        savedState["customOnly"] = enabled
    }

    fun clearSearchAndFilters() {
        savedState["query"] = ""
        savedState["muscle"] = null
        savedState["equipment"] = null
        savedState["customOnly"] = false
    }

    fun openExerciseDetail(exercise: Exercise) {
        deleteErrorFlow.value = null
        savedState["exerciseId"] = exercise.id
    }

    fun closeExerciseDetail() {
        deleteErrorFlow.value = null
        savedState["exerciseId"] = null
    }

    fun deleteCustomExercise(exerciseId: String) {
        val repository = customExerciseRepository ?: return
        deleteErrorFlow.value = null
        viewModelScope.launch {
            try {
                repository.deleteCustomExercise(exerciseId)
                if (savedState.get<String>("exerciseId") == exerciseId) {
                    savedState["exerciseId"] = null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                deleteErrorFlow.value = R.string.custom_exercise_error_delete_failed
            }
        }
    }

    companion object {
        fun provideFactory(
            exerciseCatalog: ExerciseCatalog,
            profile: Flow<UserProfile>? = null,
            customExerciseRepository: CustomExerciseRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ExercisesViewModel(
                    exerciseCatalog = exerciseCatalog,
                    savedState = createSavedStateHandle(),
                    ownedEquipment = profile?.map { it.availableEquipment.toSet().ifEmpty { null } } ?: flowOf(null),
                    customExerciseRepository = customExerciseRepository
                )
            }
        }
    }
}
