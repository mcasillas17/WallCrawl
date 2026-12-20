package wallcrawl.elopenmike.com.feature.history

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryDetail
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryPage
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutHistorySaveRoutineTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun saveAsRoutine_readsImmutableHistoryDetailAndPersistsNewTemplate() = runTest {
        val completed = WorkoutSession(
            id = "hist-1",
            name = "Full Body A",
            startedAtTimestamp = 1_000L,
            completedAtTimestamp = 5_000L,
            actualDurationMinutes = 40,
            weightUnit = WeightUnit.LBS,
            status = SessionStatus.COMPLETED,
            notes = "Strong session",
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-1",
                    sessionId = "hist-1",
                    exerciseId = "barbell-back-squat",
                    orderIndex = 0,
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(5, 8), targetWeight = 185.0),
                    notes = "Deep reps",
                    sets = listOf(
                        WorkoutSet(
                            id = "s-1",
                            workoutExerciseId = "ex-1",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            completedReps = 6,
                            completedWeight = 195.0,
                            isCompleted = true,
                            type = SetType.NORMAL
                        )
                    )
                )
            )
        )
        val detail = WorkoutHistoryDetail(
            session = completed,
            summary = WorkoutSummary("hist-1", "Full Body A", 40, 1, 1170.0, 0, WeightUnit.LBS, 5_000L),
            recommendation = null,
            previousPerformances = emptyMap(),
            progressionSources = emptyMap()
        )
        val historyRepo = object : WorkoutHistoryRepository {
            override fun observeDetail(sessionId: String): Flow<WorkoutHistoryDetail?> = flowOf(detail)
            override fun observeHistory(page: Int): Flow<WorkoutHistoryPage> = flowOf(WorkoutHistoryPage(emptyList(), false))
        }
        val saved = mutableListOf<WorkoutTemplate>()
        val templateRepo = object : WorkoutTemplateRepository {
            override fun observeTemplates() = MutableStateFlow(saved.toList())
            override fun observeTemplate(templateId: String) = observeTemplates().map { it.firstOrNull { t -> t.id == templateId } }
            override suspend fun getTemplate(templateId: String) = saved.firstOrNull { it.id == templateId }
            override suspend fun saveTemplate(template: WorkoutTemplate, mustExist: Boolean) { saved += template }
            override suspend fun deleteTemplate(templateId: String) = Unit
        }

        val viewModel = WorkoutHistoryDetailViewModel(
            sessionId = "hist-1",
            repository = historyRepo,
            templateRepository = templateRepo,
            nowTimestamp = { 99_000L }
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it is WorkoutHistoryDetailUiState.Loaded }

        viewModel.saveAsRoutine("Saved workout")
        advanceUntilIdle()

        assertThat(viewModel.saveRoutineState.value).isInstanceOf(SaveRoutineState.Saved::class.java)
        assertThat(saved).hasSize(1)
        val template = saved.single()
        assertThat(template.name).isEqualTo("Full Body A")
        assertThat(template.notes).isEqualTo("Strong session")
        assertThat(template.weightUnit).isEqualTo(WeightUnit.LBS)
        assertThat(template.exercises.single().prescription.targetWeight).isEqualTo(195.0)
        assertThat(template.exercises.single().notes).isEqualTo("Deep reps")
    }
}
