package wallcrawl.elopenmike.com.feature.exercises

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.ai.PlannerFixtureContextFactory
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.hasRequiredEquipment
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ExercisesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun uiState_blankSearchExposesAll302BundledExercises() = runTest {
        val bundledExercises = PlannerFixtureContextFactory()
            .bundledCatalogProjection()
            .exercises
        val viewModel = ExercisesViewModel(InMemoryExerciseCatalog(bundledExercises))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        advanceUntilIdle()

        val state = viewModel.uiState.value as ExercisesUiState.Success
        assertThat(state.exercises).hasSize(302)
        assertThat(state.exercises.map(Exercise::id))
            .containsExactlyElementsIn(bundledExercises.map(Exercise::id))
            .inOrder()
    }

    @Test
    fun restoredLibraryKeepsTheSearchFiltersAndOpenExercise() = runTest {
        val catalog = InMemoryExerciseCatalog()
        val handle = SavedStateHandle()
        val original = ExercisesViewModel(catalog, handle)
        val exercise = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first()
        original.onQueryChanged("press")
        original.selectMuscle(exercise.primaryMuscles.first())
        original.selectEquipment(exercise.listedEquipment.first())
        original.openExerciseDetail(exercise)

        val restored = ExercisesViewModel(catalog, SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { restored.uiState.collect {} }
        advanceUntilIdle()

        val state = restored.uiState.value as ExercisesUiState.Success
        assertThat(state.query).isEqualTo("press")
        assertThat(state.selectedMuscle).isEqualTo(exercise.primaryMuscles.first())
        assertThat(state.selectedEquipment).isEqualTo(exercise.listedEquipment.first())
        assertThat(state.exercises).contains(exercise)
        assertThat(state.selectedExerciseDetail).isEqualTo(exercise)
    }

    @Test
    fun exercisesTheUserCanDoComeFirstInCatalogOrder() = runTest {
        val bundled = PlannerFixtureContextFactory().bundledCatalogProjection().exercises
        val owned = setOf("Bodyweight", "Dumbbell")
        val viewModel = ExercisesViewModel(InMemoryExerciseCatalog(bundled), SavedStateHandle(),
            kotlinx.coroutines.flow.flowOf(owned))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value as ExercisesUiState.Success
        val doable = bundled.filter { it.hasRequiredEquipment(owned) }
        assertThat(doable).isNotEmpty()
        assertThat(doable.size).isLessThan(bundled.size)
        assertThat(state.exercises).containsExactlyElementsIn(doable + bundled.filterNot { it.hasRequiredEquipment(owned) })
            .inOrder()
        assertThat(state.ownedEquipment).isEqualTo(owned)
    }

    @Test
    fun clearSearchAndFiltersResetsQueryMuscleAndEquipment() = runTest {
        val catalog = InMemoryExerciseCatalog()
        val exercise = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first()
        val viewModel = ExercisesViewModel(catalog)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onQueryChanged("no-such-exercise")
        viewModel.selectMuscle(exercise.primaryMuscles.first())
        viewModel.selectEquipment(exercise.listedEquipment.first())
        viewModel.setCustomOnly(true)
        advanceUntilIdle()
        val filtered = viewModel.uiState.value as ExercisesUiState.Success
        assertThat(filtered.exercises).isEmpty()
        assertThat(filtered.customOnly).isTrue()

        viewModel.clearSearchAndFilters()
        advanceUntilIdle()
        val cleared = viewModel.uiState.value as ExercisesUiState.Success
        assertThat(cleared.query).isEmpty()
        assertThat(cleared.selectedMuscle).isNull()
        assertThat(cleared.selectedEquipment).isNull()
        assertThat(cleared.customOnly).isFalse()
        assertThat(cleared.exercises).hasSize(InMemoryExerciseCatalog.SAMPLE_EXERCISES.size)
    }

    @Test
    fun uiState_catalogFailureBecomesVisibleError() = runTest {
        val viewModel = ExercisesViewModel(FailingExerciseCatalog())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        advanceUntilIdle()

        val state = viewModel.uiState.value as ExercisesUiState.Error
        assertThat(state.messageRes).isEqualTo(R.string.exercises_catalog_error)
    }

    private class FailingExerciseCatalog : ExerciseCatalog {
        private val failure = IllegalStateException("asset parse failed")

        override fun getAllExercises(): Flow<List<Exercise>> = flow { throw failure }
        override suspend fun getExerciseById(id: String): Exercise? = throw failure
        override fun searchExercises(
            query: String,
            muscle: String?,
            equipment: String?
        ): Flow<List<Exercise>> = flow { throw failure }

        override suspend fun getMuscleGroups(): List<String> = throw failure
        override suspend fun getEquipmentTypes(): List<String> = throw failure
    }
}
