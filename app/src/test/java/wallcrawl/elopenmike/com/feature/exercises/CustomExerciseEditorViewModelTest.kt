package wallcrawl.elopenmike.com.feature.exercises

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseTypeLockedException
import wallcrawl.elopenmike.com.core.database.repository.MissingCustomExerciseException
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.CustomExerciseUsage
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class CustomExerciseEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun createValidatesRequiredFieldsKeepsMusclesDisjointAndSaves() = runTest {
        val repo = InMemoryCustomExerciseRepository()
        val viewModel = CustomExerciseEditorViewModel(
            exerciseId = null,
            customExerciseRepository = repo,
            nowTimestamp = { 5_000L }
        )

        viewModel.save()
        assertThat(viewModel.uiState.value.errorMessage).isEqualTo(R.string.custom_exercise_error_name_required)

        viewModel.updateName("  Belt Squat  ")
        viewModel.save()
        assertThat(viewModel.uiState.value.errorMessage).isEqualTo(R.string.custom_exercise_error_primary_required)

        viewModel.toggleSecondaryMuscle(StandardMuscles.QUADS)
        viewModel.toggleSecondaryMuscle(StandardMuscles.CORE)
        // Promoting Quads to primary removes it from secondary automatically.
        viewModel.togglePrimaryMuscle(StandardMuscles.QUADS)
        assertThat(viewModel.uiState.value.primaryMuscles).containsExactly(StandardMuscles.QUADS)
        assertThat(viewModel.uiState.value.secondaryMuscles).containsExactly(StandardMuscles.CORE)

        viewModel.toggleEquipment(StandardEquipment.MACHINE)
        viewModel.selectType(ExerciseType.WEIGHT_REPS)
        viewModel.updateSetupNotes("  Pause 1s at bottom  ")
        viewModel.save()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.isSaved).isTrue()
        val saved = repo.observeActiveExercises().first().single()
        assertThat(CustomExercise.isValidId(saved.id)).isTrue()
        assertThat(saved.name).isEqualTo("Belt Squat")
        assertThat(saved.setupNotes).isEqualTo("Pause 1s at bottom")
        assertThat(saved.primaryMuscles).containsExactly(StandardMuscles.QUADS)
        assertThat(saved.secondaryMuscles).containsExactly(StandardMuscles.CORE)
        assertThat(saved.listedEquipment).containsExactly(StandardEquipment.MACHINE)
    }

    @Test
    fun editLocksExerciseTypeWhenReferencedInTemplatesOrWorkoutsAndRestoresDraftAcrossProcessDeath() = runTest {
        val existing = CustomExercise(
            id = CustomExercise.newId(),
            name = "Meadows Row",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.LATS),
            listedEquipment = listOf(StandardEquipment.BARBELL),
            setupNotes = "Straps optional",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 1_000L
        )
        val repo = InMemoryCustomExerciseRepository(
            initial = listOf(existing),
            usageById = mapOf(existing.id to CustomExerciseUsage(templateCount = 1, workoutCount = 2))
        )
        val handle = SavedStateHandle()
        val original = CustomExerciseEditorViewModel(existing.id, repo, { 2_000L }, handle)
        advanceUntilIdle()

        assertThat(original.uiState.value.isTypeLocked).isTrue()
        assertThat(original.uiState.value.templateUsageCount).isEqualTo(1)

        original.selectType(ExerciseType.DURATION)
        assertThat(original.uiState.value.type).isEqualTo(ExerciseType.WEIGHT_REPS)
        assertThat(original.uiState.value.errorMessage).isEqualTo(R.string.custom_exercise_error_type_locked)

        original.updateName("Heavy Meadows Row")

        val restored = CustomExerciseEditorViewModel(
            existing.id,
            repo,
            { 3_000L },
            SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        )
        advanceUntilIdle()

        assertThat(restored.uiState.value.name).isEqualTo("Heavy Meadows Row")
        assertThat(restored.uiState.value.isDirty).isTrue()
        assertThat(restored.uiState.value.isTypeLocked).isTrue()

        restored.save()
        advanceUntilIdle()
        assertThat(restored.uiState.value.isSaved).isTrue()
        assertThat(repo.getActiveExerciseById(existing.id)?.name).isEqualTo("Heavy Meadows Row")
    }

    @Test
    fun exercisesViewModelFiltersCustomOnlyAndUpdatesReactivelyOnDelete() = runTest {
        val custom = CustomExercise(
            id = CustomExercise.newId(),
            name = "Zercher Hold",
            type = ExerciseType.DURATION,
            primaryMuscles = listOf(StandardMuscles.CORE),
            listedEquipment = listOf(StandardEquipment.BARBELL),
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 1_000L
        )
        val repo = InMemoryCustomExerciseRepository(initial = listOf(custom))
        val catalog = CompositeExerciseCatalog(
            bundled = InMemoryExerciseCatalog(),
            observeCustomExercises = repo::observeActiveExercises,
            getCustomExerciseById = repo::getActiveExerciseById,
            searchDispatcher = UnconfinedTestDispatcher(testScheduler)
        )
        val viewModel = ExercisesViewModel(catalog, SavedStateHandle(), customExerciseRepository = repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.toggleCustomOnly()
        advanceUntilIdle()
        val filtered = viewModel.uiState.value as ExercisesUiState.Success
        assertThat(filtered.customOnly).isTrue()
        assertThat(filtered.exercises.map { it.id }).containsExactly(custom.id)

        viewModel.openExerciseDetail(filtered.exercises.single())
        advanceUntilIdle()
        assertThat((viewModel.uiState.value as ExercisesUiState.Success).selectedExerciseDetail?.id).isEqualTo(custom.id)

        viewModel.deleteCustomExercise(custom.id)
        advanceUntilIdle()
        val afterDelete = viewModel.uiState.value as ExercisesUiState.Success
        assertThat(afterDelete.exercises).isEmpty()
        assertThat(afterDelete.selectedExerciseDetail).isNull()
    }

    private class InMemoryCustomExerciseRepository(
        initial: List<CustomExercise> = emptyList(),
        private val usageById: Map<String, CustomExerciseUsage> = emptyMap()
    ) : CustomExerciseRepository {
        private val store = MutableStateFlow(initial.associateBy { it.id })

        override fun observeActiveExercises(): Flow<List<CustomExercise>> =
            store.map { map -> map.values.filterNot(CustomExercise::isDeleted) }

        override fun observeAllExercisesIncludingDeleted(): Flow<List<CustomExercise>> =
            store.map { it.values.toList() }

        override suspend fun getActiveExerciseById(id: String): CustomExercise? =
            store.value[id]?.takeUnless(CustomExercise::isDeleted)

        override suspend fun getExerciseIncludingDeleted(id: String): CustomExercise? =
            store.value[id]

        override suspend fun getAllExercisesIncludingDeleted(): List<CustomExercise> =
            store.value.values.toList()

        override suspend fun getUsage(exerciseId: String): CustomExerciseUsage =
            usageById[exerciseId] ?: CustomExerciseUsage(0, 0)

        override suspend fun saveCustomExercise(exercise: CustomExercise, mustExist: Boolean) {
            val existing = store.value[exercise.id]
            if (mustExist && (existing == null || existing.isDeleted)) {
                throw MissingCustomExerciseException(exercise.id)
            }
            if (existing != null && existing.type != exercise.type && getUsage(exercise.id).isInUse) {
                throw CustomExerciseTypeLockedException(exercise.id)
            }
            store.value = store.value + (exercise.id to exercise)
        }

        override suspend fun deleteCustomExercise(exerciseId: String) {
            store.value = store.value - exerciseId
        }
    }
}
