package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseSubstitutionProvenance
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.LiveExerciseAppendedResult
import wallcrawl.elopenmike.com.core.model.LiveSetAddedResult
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditException
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditFailure
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SubstitutionApplyResult
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidate
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidatesResult
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionEmptyReason
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutSwapAndLiveSetViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val curl = Exercise(
        id = "bicep-curl",
        name = "Dumbbell Bicep Curl",
        primaryMuscles = listOf("Biceps"),
        type = ExerciseType.WEIGHT_REPS
    )
    private val cableCurl = Exercise(
        id = "cable-curl",
        name = "Cable Curl",
        primaryMuscles = listOf("Biceps"),
        type = ExerciseType.WEIGHT_REPS
    )
    private val catalog = InMemoryExerciseCatalog(listOf(curl, cableCurl))

    @Test
    fun swapSheetFlowLoadsAppliesNavigatesAndHandlesEmptyConflictStaleAndPersistenceRetry() = runTest {
        val baseSession = activeSession(WorkoutOrigin.PLANNER)
        val stored = FakeRepository(baseSession)
        val candidate = SubstitutionCandidate(
            exercise = cableCurl,
            prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, targetSets = 2, repRange = RepRange(8, 12)),
            openSetCount = 2,
            estimatedDurationSeconds = 270L,
            remainingWeeklyAllowanceAfterSwap = 4,
            reasonCodes = listOf(SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE)
        )
        var loadResult: SubstitutionCandidatesResult = SubstitutionCandidatesResult.Ready(
            sourceWorkoutExerciseId = "ex-1",
            sourceExerciseId = "bicep-curl",
            openSetIds = listOf("s1", "s2"),
            preservedResolvedSetCount = 0,
            candidates = listOf(candidate),
            expectedProfileRevision = 1L
        )
        var applyAction: () -> SubstitutionApplyResult = {
            throw RuntimeException("Simulated disk error")
        }

        val repository = object : WorkoutRepository by stored {
            override suspend fun loadSubstitutionCandidates(sessionId: String, workoutExerciseId: String) = loadResult
            override suspend fun substituteExercise(
                sessionId: String,
                workoutExerciseId: String,
                expectedOpenSetIds: List<String>,
                expectedProfileRevision: Long,
                candidateExerciseId: String
            ): SubstitutionApplyResult = applyAction()
        }

        val vm = ActiveWorkoutViewModel(SESSION_ID, repository, catalog, WorkoutHistoryAnalyzer())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        // 1. Open -> Ready -> PersistenceError -> Retry succeeds
        vm.openSwapSheet()
        advanceUntilIdle()
        val ready = (vm.uiState.value as ActiveWorkoutUiState.Active).swapSheet as SwapSheetUiState.Ready
        assertThat(ready.candidates).containsExactly(candidate)

        vm.applySubstitution(candidate)
        advanceUntilIdle()
        val failed = (vm.uiState.value as ActiveWorkoutUiState.Active).swapSheet
        assertThat(failed).isInstanceOf(SwapSheetUiState.PersistenceError::class.java)

        val swappedSession = baseSession.copy(
            exercises = listOf(
                baseSession.exercises.single().copy(
                    exerciseId = "cable-curl",
                    substitution = ExerciseSubstitutionProvenance(
                        plannedExerciseId = "bicep-curl",
                        plannedPrescription = baseSession.exercises.single().prescription,
                        substitutedAtTimestamp = 5_000L
                    )
                )
            )
        )
        applyAction = {
            stored.publishSession(swappedSession)
            SubstitutionApplyResult(swappedSession, "ex-1", 0)
        }
        vm.retryFailedSubstitution()
        advanceUntilIdle()
        val afterSwap = vm.uiState.value as ActiveWorkoutUiState.Active
        assertThat(afterSwap.swapSheet).isEqualTo(SwapSheetUiState.Closed)
        assertThat(afterSwap.currentExercise?.exerciseId).isEqualTo("cable-curl")

        // 2. Empty state
        loadResult = SubstitutionCandidatesResult.Empty(SubstitutionEmptyReason.NO_APPROVED_SUBSTITUTIONS)
        vm.openSwapSheet()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).swapSheet)
            .isEqualTo(SwapSheetUiState.Empty("ex-1", "cable-curl", SubstitutionEmptyReason.NO_APPROVED_SUBSTITUTIONS))

        // 3. Conflict state
        loadResult = SubstitutionCandidatesResult.Conflict(listOf(SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED))
        vm.reloadSwapCandidates()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).swapSheet)
            .isEqualTo(
                SwapSheetUiState.Conflict(
                    "ex-1", "cable-curl", listOf(SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED)
                )
            )

        // 4. Stale apply state -> Reload recovers
        loadResult = SubstitutionCandidatesResult.Ready(
            "ex-1", "cable-curl", listOf("s1", "s2"), 0, listOf(candidate), 1L
        )
        vm.reloadSwapCandidates()
        advanceUntilIdle()
        applyAction = { throw LiveWorkoutEditException(LiveWorkoutEditFailure.STALE_SESSION, "stale") }
        vm.applySubstitution(candidate)
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).swapSheet)
            .isEqualTo(
                SwapSheetUiState.StaleSession(
                    "ex-1", "cable-curl", SubstitutionStaleReason.PROFILE_OR_SESSION_CHANGED
                )
            )
    }

    @Test
    fun liveSetAdditionsAndManualExerciseAppendUpdateSelectionAndGuardOrigin() = runTest {
        val templateSession = activeSession(WorkoutOrigin.CUSTOM_TEMPLATE)
        val stored = FakeRepository(templateSession)
        val repository = object : WorkoutRepository by stored {
            override suspend fun addWorkingSet(sessionId: String, workoutExerciseId: String): LiveSetAddedResult {
                val ex = stored.observeSession(sessionId).let { templateSession.exercises.single() }
                val added = WorkoutSet(id = "s-extra", workoutExerciseId = workoutExerciseId, setNumber = 3, type = SetType.NORMAL)
                val updated = templateSession.copy(exercises = listOf(ex.copy(sets = ex.sets + added)))
                stored.publishSession(updated)
                return LiveSetAddedResult(updated, added.id)
            }

            override suspend fun addWarmupSet(sessionId: String, workoutExerciseId: String): LiveSetAddedResult {
                val current = (stored.getActiveSessionOnce() ?: templateSession)
                val ex = current.exercises.single()
                val warmup = WorkoutSet(id = "s-warmup", workoutExerciseId = workoutExerciseId, setNumber = 1, type = SetType.WARMUP)
                val updated = current.copy(exercises = listOf(ex.copy(sets = listOf(warmup) + ex.sets.map { it.copy(setNumber = it.setNumber + 1) })))
                stored.publishSession(updated)
                return LiveSetAddedResult(updated, warmup.id)
            }

            override suspend fun appendExercise(sessionId: String, exerciseId: String): LiveExerciseAppendedResult {
                val current = (stored.getActiveSessionOnce() ?: templateSession)
                val appended = WorkoutExercise(
                    id = "ex-2",
                    sessionId = sessionId,
                    exerciseId = exerciseId,
                    orderIndex = 1,
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(8, 12)),
                    sets = listOf(WorkoutSet(id = "ex2-s1", workoutExerciseId = "ex-2", setNumber = 1))
                )
                val updated = current.copy(exercises = current.exercises + appended)
                stored.publishSession(updated)
                return LiveExerciseAppendedResult(updated, appended.id, 1)
            }
        }

        val vm = ActiveWorkoutViewModel(SESSION_ID, repository, catalog, WorkoutHistoryAnalyzer())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        val initial = vm.uiState.value as ActiveWorkoutUiState.Active
        assertThat(initial.canAddSetsToCurrentExercise).isTrue()
        assertThat(initial.canAppendExerciseToSession).isTrue()

        vm.addWorkingSet()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).pendingSelectedSetId).isEqualTo("s-extra")
        vm.consumeSelectedSetRequest()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).pendingSelectedSetId).isNull()

        vm.addWarmupSet()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).pendingSelectedSetId).isEqualTo("s-warmup")

        vm.openAddExerciseSheet()
        advanceUntilIdle()
        vm.updateAddExerciseQuery("cable")
        advanceUntilIdle()
        val sheet = (vm.uiState.value as ActiveWorkoutUiState.Active).addExerciseSheet
        assertThat(sheet.results.map { it.id }).containsExactly("cable-curl")

        vm.appendExercise("cable-curl")
        advanceUntilIdle()
        val afterAppend = vm.uiState.value as ActiveWorkoutUiState.Active
        assertThat(afterAppend.addExerciseSheet.isOpen).isFalse()
        assertThat(afterAppend.currentExerciseIndex).isEqualTo(1)
        assertThat(afterAppend.currentExercise?.exerciseId).isEqualTo("cable-curl")

        // Planner sessions do not allow live unvalidated exercise appends.
        stored.publishSession(activeSession(WorkoutOrigin.PLANNER))
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).canAppendExerciseToSession).isFalse()
    }

    @Test
    fun limitErrorDuringLiveSetAddSurfacesDismissibleBannerWithoutBreakingActiveState() = runTest {
        val stored = FakeRepository(activeSession(WorkoutOrigin.PLANNER))
        val repository = object : WorkoutRepository by stored {
            override suspend fun addWorkingSet(sessionId: String, workoutExerciseId: String): LiveSetAddedResult {
                throw LiveWorkoutEditException(LiveWorkoutEditFailure.LIMIT_REACHED, "limit")
            }
        }
        val vm = ActiveWorkoutViewModel(SESSION_ID, repository, catalog, WorkoutHistoryAnalyzer())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.addWorkingSet()
        advanceUntilIdle()
        val active = vm.uiState.value as ActiveWorkoutUiState.Active
        assertThat(active.setUpdateError).isEqualTo(R.string.live_edit_error_limit)
        vm.dismissSetUpdateError()
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).setUpdateError).isNull()
    }

    @Test
    fun topSwapReasons_capsToThreeMostInformativeInPriorityOrder() {
        val allNine = SubstitutionReasonCode.entries.reversed()

        val top = topSwapReasons(allNine)

        assertThat(top).containsExactly(
            SubstitutionReasonCode.SAME_PRIMARY_MUSCLE,
            SubstitutionReasonCode.SAME_MOVEMENT_PATTERN,
            SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE
        ).inOrder()
    }

    @Test
    fun addExerciseSheet_filtersByMuscleChipAndQueryTogether() = runTest {
        val bench = Exercise(
            id = "bench-press",
            name = "Barbell Bench Press",
            primaryMuscles = listOf("Chest"),
            type = ExerciseType.WEIGHT_REPS
        )
        val multiCatalog = InMemoryExerciseCatalog(listOf(curl, cableCurl, bench))
        val stored = FakeRepository(activeSession(WorkoutOrigin.CUSTOM_TEMPLATE))
        val vm = ActiveWorkoutViewModel(SESSION_ID, stored, multiCatalog, WorkoutHistoryAnalyzer())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.openAddExerciseSheet()
        advanceUntilIdle()
        val opened = (vm.uiState.value as ActiveWorkoutUiState.Active).addExerciseSheet
        assertThat(opened.availableMuscles).containsExactly("Biceps", "Chest").inOrder()
        assertThat(opened.results).hasSize(3)

        vm.selectAddExerciseMuscleFilter("Chest")
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).addExerciseSheet.results.map { it.id })
            .containsExactly("bench-press")

        vm.selectAddExerciseMuscleFilter("Biceps")
        vm.updateAddExerciseQuery("cable")
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).addExerciseSheet.results.map { it.id })
            .containsExactly("cable-curl")

        vm.selectAddExerciseMuscleFilter(null)
        vm.updateAddExerciseQuery("")
        advanceUntilIdle()
        assertThat((vm.uiState.value as ActiveWorkoutUiState.Active).addExerciseSheet.results).hasSize(3)
    }

    private fun activeSession(origin: WorkoutOrigin) = WorkoutSession(
        id = SESSION_ID,
        name = "Workout",
        startedAtTimestamp = 1_000L,
        status = SessionStatus.IN_PROGRESS,
        origin = origin,
        weightUnit = WeightUnit.LBS,
        exercises = listOf(
            WorkoutExercise(
                id = "ex-1",
                sessionId = SESSION_ID,
                exerciseId = "bicep-curl",
                orderIndex = 0,
                prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 12)),
                sets = listOf(
                    WorkoutSet(id = "s1", workoutExerciseId = "ex-1", setNumber = 1),
                    WorkoutSet(id = "s2", workoutExerciseId = "ex-1", setNumber = 2)
                )
            )
        )
    )

    private companion object {
        const val SESSION_ID = "session-1"
    }
}
