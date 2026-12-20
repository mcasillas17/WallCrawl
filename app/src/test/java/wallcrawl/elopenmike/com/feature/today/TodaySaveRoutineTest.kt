package wallcrawl.elopenmike.com.feature.today

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.ai.FakeWorkoutPlanner
import wallcrawl.elopenmike.com.core.ai.GeneratedWorkoutValidator
import wallcrawl.elopenmike.com.core.ai.ProgramValidator
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.FakeUserProfileDao
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.database.repository.toUserProfileEntity
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.feature.workout.FakeRepository
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class TodaySaveRoutineTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun saveSuggestedAsRoutine_persistsGeneratedWorkoutAndResetsOnRegenerate() = runTest {
        val now = 20L * 24 * 60 * 60 * 1000
        val profileDao = FakeUserProfileDao().apply {
            insertOrUpdate(
                UserProfile(
                    availableEquipment = StandardEquipment.ALL,
                    preferredUnit = WeightUnit.KG,
                    onboardingCompleted = true,
                    personalizationCompleted = true
                ).toUserProfileEntity()
            )
        }
        val profileRepo = OfflineUserProfileRepository(profileDao)
        val workoutRepo = FakeRepository(null)
        val catalog = InMemoryExerciseCatalog()
        val saved = mutableListOf<WorkoutTemplate>()
        val templateRepo = object : WorkoutTemplateRepository {
            override fun observeTemplates() = MutableStateFlow(saved.toList())
            override fun observeTemplate(templateId: String) =
                observeTemplates().map { list -> list.firstOrNull { it.id == templateId } }
            override suspend fun getTemplate(templateId: String) = saved.firstOrNull { it.id == templateId }
            override suspend fun saveTemplate(template: WorkoutTemplate, mustExist: Boolean) { saved += template }
            override suspend fun deleteTemplate(templateId: String) = Unit
        }

        val viewModel = TodayViewModel(
            userProfileRepository = profileRepo,
            workoutRepository = workoutRepo,
            workoutGenerationContextBuilder = WorkoutGenerationContextBuilder(
                userProfileRepository = profileRepo,
                workoutRepository = workoutRepo,
                exerciseCatalog = catalog,
                exerciseFilter = ExerciseFilter(),
                historyAnalyzer = WorkoutHistoryAnalyzer(),
                nowTimestamp = { now }
            ),
            workoutPlanner = FakeWorkoutPlanner(),
            programValidator = ProgramValidator(GeneratedWorkoutValidator(catalog)),
            nowTimestamp = { now },
            clock = flowOf(now),
            templateRepository = templateRepo
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val ready = viewModel.uiState.value as TodayUiState.Success
        viewModel.saveSuggestedAsRoutine("Generated Upper", ready.suggestedWorkout)
        advanceUntilIdle()

        assertThat(viewModel.saveRoutineState.value).isInstanceOf(SaveRoutineState.Saved::class.java)
        assertThat(saved).hasSize(1)
        assertThat(saved.single().name).isEqualTo("Generated Upper")
        assertThat(saved.single().weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(saved.single().exercises.none { it.prescription.purpose.isWorkoutPhase }).isTrue()
    }
}
