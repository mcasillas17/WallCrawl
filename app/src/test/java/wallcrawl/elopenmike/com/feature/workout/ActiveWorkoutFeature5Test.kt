package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetValuesDraft
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutFeature5Test {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun supersetSession() = WorkoutSession(
        id = "session-1",
        name = "Upper Superset",
        startedAtTimestamp = 10_000L,
        weightUnit = WeightUnit.KG,
        status = SessionStatus.IN_PROGRESS,
        exercises = listOf(
            WorkoutExercise(
                id = "ex-a",
                sessionId = "session-1",
                exerciseId = "barbell-bench-press",
                orderIndex = 0,
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 2,
                    repRange = RepRange(6, 8),
                    targetWeight = 80.0,
                    restSeconds = 90
                ),
                supersetGroupId = "ss-1",
                sets = listOf(
                    WorkoutSet("a1", "ex-a", 1, ExerciseType.WEIGHT_REPS, targetReps = 8, targetWeight = 80.0),
                    WorkoutSet("a2", "ex-a", 2, ExerciseType.WEIGHT_REPS, targetReps = 8, targetWeight = 80.0)
                )
            ),
            WorkoutExercise(
                id = "ex-b",
                sessionId = "session-1",
                exerciseId = "barbell-row",
                orderIndex = 1,
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 2,
                    repRange = RepRange(8, 10),
                    targetWeight = 60.0,
                    restSeconds = 120
                ),
                supersetGroupId = "ss-1",
                sets = listOf(
                    WorkoutSet("b1", "ex-b", 1, ExerciseType.WEIGHT_REPS, targetReps = 10, targetWeight = 60.0),
                    WorkoutSet("b2", "ex-b", 2, ExerciseType.WEIGHT_REPS, targetReps = 10, targetWeight = 60.0)
                )
            )
        )
    )

    @Test
    fun completingPairedExercisesAlternatesA1ToB1WithoutRestThenRestAndBackToA2() = runTest {
        val repo = FakeRepository(supersetSession())
        var clock = 1_000L
        val viewModel = ActiveWorkoutViewModel(
            sessionId = "session-1",
            workoutRepository = repo,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            nowMillis = { 20_000L },
            elapsedRealtimeClock = ElapsedRealtimeClock { clock }
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        val initial = viewModel.uiState.first { it is ActiveWorkoutUiState.Active } as ActiveWorkoutUiState.Active
        assertThat(initial.currentExerciseIndex).isEqualTo(0)
        assertThat(initial.supersetLabel?.shortTag).isEqualTo("A1")
        assertThat(initial.supersetMemberIndices).containsExactly(0, 1).inOrder()

        // Complete A1 -> advances directly to B1 with no rest timer started
        viewModel.setCompletion("a1", SetValuesDraft(reps = 8, weight = 80.0), completed = true)
        advanceUntilIdle()
        val onB1 = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(onB1.currentExerciseIndex).isEqualTo(1)
        assertThat(onB1.supersetLabel?.shortTag).isEqualTo("A2")
        assertThat(onB1.restTimer.isRunning).isFalse()

        // Complete B1 -> starts rest timer (120s from B) and returns to A1 for round 2
        viewModel.setCompletion("b1", SetValuesDraft(reps = 10, weight = 60.0), completed = true)
        advanceUntilIdle()
        val backOnA2 = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(backOnA2.currentExerciseIndex).isEqualTo(0)
        assertThat(backOnA2.restTimer.isRunning).isTrue()
        assertThat(backOnA2.restTimer.remainingSeconds).isEqualTo(120)
    }

    @Test
    fun liveNoteEditsPersistDuringActiveSessionAndPriorExerciseNoteIsSurfaced() = runTest {
        val priorCompleted = WorkoutSession(
            id = "prior-1",
            name = "Last Week",
            startedAtTimestamp = 1_000L,
            completedAtTimestamp = 5_000L,
            status = SessionStatus.COMPLETED,
            exercises = listOf(
                WorkoutExercise(
                    id = "prior-ex",
                    sessionId = "prior-1",
                    exerciseId = "barbell-bench-press",
                    orderIndex = 0,
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(6, 8)),
                    notes = "Rack height 4, pause at bottom"
                )
            )
        )
        val repo = FakeRepository(supersetSession()).apply {
            completedSessions = listOf(priorCompleted)
        }
        val viewModel = ActiveWorkoutViewModel(
            sessionId = "session-1",
            workoutRepository = repo,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            nowMillis = { 20_000L }
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        val active = viewModel.uiState.first { it is ActiveWorkoutUiState.Active } as ActiveWorkoutUiState.Active
        assertThat(active.previousExerciseNote).isEqualTo("Rack height 4, pause at bottom")
        assertThat(active.previousExerciseNoteTimestamp).isEqualTo(5_000L)

        viewModel.updateExerciseNotes("ex-a", "Wider grip felt great")
        viewModel.updateSessionNotes("High energy today")
        advanceUntilIdle()

        val updated = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(updated.session.exercises.first().notes).isEqualTo("Wider grip felt great")
        assertThat(updated.session.notes).isEqualTo("High energy today")

        repo.failNoteUpdates = true
        viewModel.updateExerciseNotes("ex-a", "Will fail")
        advanceUntilIdle()
        val failed = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(failed.setUpdateError).isEqualTo(R.string.workout_notes_save_error)
    }

    @Test
    fun saveCompletedAsRoutine_persistsTemplateFromFinishedSession() = runTest {
        val savedTemplates = mutableListOf<WorkoutTemplate>()
        val templateRepo = object : WorkoutTemplateRepository {
            override fun observeTemplates(): Flow<List<WorkoutTemplate>> = MutableStateFlow(savedTemplates)
            override fun observeTemplate(templateId: String) =
                observeTemplates().map { it.firstOrNull { t -> t.id == templateId } }
            override suspend fun getTemplate(templateId: String) = savedTemplates.firstOrNull { it.id == templateId }
            override suspend fun saveTemplate(template: WorkoutTemplate, mustExist: Boolean) {
                savedTemplates += template
            }
            override suspend fun deleteTemplate(templateId: String) = Unit
        }
        val repo = FakeRepository(supersetSession())
        val viewModel = ActiveWorkoutViewModel(
            sessionId = "session-1",
            workoutRepository = repo,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            nowMillis = { 90_000L },
            templateRepository = templateRepo
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it is ActiveWorkoutUiState.Active }

        viewModel.setCompletion("a1", SetValuesDraft(reps = 8, weight = 85.0), completed = true)
        advanceUntilIdle()
        viewModel.finishWorkout()
        advanceUntilIdle()

        val completed = viewModel.uiState.first { it is ActiveWorkoutUiState.Completed } as ActiveWorkoutUiState.Completed
        assertThat(completed.saveRoutineState).isEqualTo(SaveRoutineState.Idle)

        viewModel.saveCompletedAsRoutine("Saved workout")
        advanceUntilIdle()

        val afterSave = viewModel.uiState.value as ActiveWorkoutUiState.Completed
        assertThat(afterSave.saveRoutineState).isInstanceOf(SaveRoutineState.Saved::class.java)
        assertThat(savedTemplates).hasSize(1)
        val saved = savedTemplates.single()
        assertThat(saved.weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(saved.exercises.map { it.supersetGroupId }).containsExactly("ss-1", "ss-1")
        assertThat(saved.exercises[0].prescription.targetWeight).isEqualTo(85.0)
    }
}
