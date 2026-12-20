package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetValuesDraft
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.preferences.InMemoryWorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutTimerIntegrationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock = FakeElapsedRealtimeClock()

    @Test
    fun holdTimerLifecycle_dispatchesCuesAndResetsWhenSetIsLogged() = runTest {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(
            WorkoutTimerPreferences(hapticAlerts = true, audioAlerts = true)
        )
        val feedback = RecordingTimerAlertFeedback()
        val coordinator = RestTimerCoordinator(clock)
        val bridge = RecordingRestNotificationBridge()
        val vm = viewModel(prefs, feedback, coordinator, bridge)
        collect(vm)
        advanceUntilIdle()

        vm.startHoldTimer(
            setId = "set-1",
            targetSeconds = 40,
            mode = HoldTimerMode.COUNTDOWN,
            usePrep = true,
            switchSides = true
        )
        assertThat(feedback.events).containsExactly("prep:true:true")

        clock.advanceMillis(3_000L)
        vm.onHoldTimerTick()
        assertThat(feedback.events).containsExactly("prep:true:true", "hold_start:true:true").inOrder()

        clock.advanceMillis(20_000L)
        vm.onHoldTimerTick()
        advanceUntilIdle()
        assertThat(active(vm).holdTimer.isSideTwo).isTrue()
        assertThat(feedback.events.last()).isEqualTo("side_switch:true:true")

        clock.advanceMillis(20_000L)
        vm.onHoldTimerTick()
        advanceUntilIdle()
        val finished = active(vm).holdTimer.state as HoldTimerState.Finished
        assertThat(finished.completedSeconds).isEqualTo(40)
        assertThat(feedback.events.last()).isEqualTo("hold_complete:true:true")

        // Logging the duration set resets its active hold timer and starts rest.
        vm.setCompletion("set-1", SetValuesDraft(durationSeconds = 40), completed = true, exerciseDisplayName = "Plancha lateral")
        advanceUntilIdle()
        assertThat(active(vm).holdTimer.state).isEqualTo(HoldTimerState.Idle)
        assertThat(active(vm).restTimer.isRunning).isTrue()
        assertThat(coordinator.snapshot.value.context?.exerciseName).isEqualTo("Plancha lateral")
    }

    @Test
    fun restNaturalExpiryFiresOnceAndNeverOnSkipOrCancel() = runTest {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(
            WorkoutTimerPreferences(hapticAlerts = true, audioAlerts = false, restNotificationEnabled = true)
        )
        val feedback = RecordingTimerAlertFeedback()
        val coordinator = RestTimerCoordinator(clock)
        val bridge = RecordingRestNotificationBridge()
        val vm = viewModel(prefs, feedback, coordinator, bridge)
        collect(vm)
        advanceUntilIdle()

        vm.setCompletion("set-1", SetValuesDraft(durationSeconds = 45), completed = true, exerciseDisplayName = "Side Plank")
        advanceUntilIdle()
        assertThat(bridge.syncCalls).hasSize(1)
        assertThat(bridge.syncCalls.single().first.isRunning).isTrue()
        assertThat(bridge.syncCalls.single().second.restNotificationEnabled).isTrue()

        // Reaching natural deadline triggers completion cue once and stops ongoing service.
        clock.advanceMillis(45_000L)
        vm.onRestTimerTick()
        vm.onRestTimerTick()
        assertThat(feedback.events).containsExactly("rest_complete:true:false")
        assertThat(bridge.stopCalls).isEqualTo(1)

        // Extending +30s restarts notification; skipping does NOT fire a completion cue.
        vm.addRestTime()
        assertThat(bridge.syncCalls).hasSize(2)
        vm.skipRest()
        assertThat(feedback.events).hasSize(1)
        assertThat(bridge.stopCalls).isEqualTo(2)
    }

    @Test
    fun backgroundServiceClaimingRestAlertPreventsForegroundDuplicate() = runTest {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(
            WorkoutTimerPreferences(hapticAlerts = true, audioAlerts = true, restNotificationEnabled = true)
        )
        val feedback = RecordingTimerAlertFeedback()
        val coordinator = RestTimerCoordinator(clock)
        val bridge = RecordingRestNotificationBridge()
        val vm = viewModel(prefs, feedback, coordinator, bridge)
        collect(vm)
        advanceUntilIdle()

        vm.setCompletion("set-1", SetValuesDraft(durationSeconds = 45), completed = true)
        advanceUntilIdle()

        // Simulate RestTimerForegroundService waking up while app was backgrounded.
        clock.advanceMillis(45_000L)
        val sequence = coordinator.refresh()!!
        assertThat(coordinator.claimNaturalExpiryAlert(sequence)).isTrue()

        // Returning to foreground observes the expired state but must not double-alert.
        vm.onRestExpiredObserved(sequence)
        vm.onRestTimerTick()
        assertThat(feedback.events).isEmpty()
    }

    @Test
    fun togglingRestNotificationOffStopsActiveNotificationImmediately() = runTest {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(
            WorkoutTimerPreferences(restNotificationEnabled = true)
        )
        val feedback = RecordingTimerAlertFeedback()
        val coordinator = RestTimerCoordinator(clock)
        val bridge = RecordingRestNotificationBridge()
        val vm = viewModel(prefs, feedback, coordinator, bridge)
        collect(vm)
        advanceUntilIdle()

        vm.setCompletion("set-1", SetValuesDraft(durationSeconds = 45), completed = true)
        advanceUntilIdle()
        assertThat(bridge.syncCalls).hasSize(1)

        vm.setRestNotificationEnabled(false)
        advanceUntilIdle()
        assertThat(active(vm).timerPreferences.restNotificationEnabled).isFalse()
        assertThat(bridge.stopCalls).isEqualTo(1)
        // In-app rest timer keeps running even though notification was disabled.
        assertThat(active(vm).restTimer.isRunning).isTrue()
    }

    @Test
    fun cancellingWorkoutStopsBothHoldTimerAndRestNotification() = runTest {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(
            WorkoutTimerPreferences(restNotificationEnabled = true)
        )
        val feedback = RecordingTimerAlertFeedback()
        val coordinator = RestTimerCoordinator(clock)
        val bridge = RecordingRestNotificationBridge()
        val vm = viewModel(prefs, feedback, coordinator, bridge)
        collect(vm)
        advanceUntilIdle()

        vm.setCompletion("set-1", SetValuesDraft(durationSeconds = 45), completed = true)
        advanceUntilIdle()
        vm.startHoldTimer("set-2", targetSeconds = 45, usePrep = false)
        advanceUntilIdle()
        assertThat(active(vm).holdTimer.isTicking).isTrue()
        assertThat(active(vm).restTimer.isRunning).isTrue()

        var cancelled = false
        vm.cancelWorkout { cancelled = true }
        advanceUntilIdle()

        assertThat(cancelled).isTrue()
        assertThat(coordinator.snapshot.value.state).isEqualTo(RestTimerState.Idle)
        assertThat(bridge.stopCalls).isAtLeast(1)
    }

    private fun viewModel(
        prefs: InMemoryWorkoutTimerPreferencesRepository,
        feedback: RecordingTimerAlertFeedback,
        coordinator: RestTimerCoordinator,
        bridge: RecordingRestNotificationBridge
    ) = ActiveWorkoutViewModel(
        sessionId = SESSION_ID,
        workoutRepository = FakeRepository(durationSession()),
        exerciseCatalog = InMemoryExerciseCatalog(),
        workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
        nowMillis = { 1_000_000L },
        elapsedRealtimeClock = clock,
        timerPreferencesRepository = prefs,
        timerAlertFeedback = feedback,
        restTimerCoordinator = coordinator,
        restNotificationBridge = bridge
    )

    private fun TestScope.collect(viewModel: ActiveWorkoutViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    private fun active(viewModel: ActiveWorkoutViewModel): ActiveWorkoutUiState.Active =
        viewModel.uiState.value as ActiveWorkoutUiState.Active

    private fun durationSession(): WorkoutSession = WorkoutSession(
        id = SESSION_ID,
        name = "Core",
        status = SessionStatus.IN_PROGRESS,
        exercises = listOf(
            WorkoutExercise(
                id = "ex-1",
                sessionId = SESSION_ID,
                exerciseId = "side-plank",
                orderIndex = 0,
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.DURATION,
                    targetSets = 2,
                    targetDurationSeconds = 45,
                    restSeconds = 45
                ),
                sets = listOf(
                    WorkoutSet(
                        id = "set-1",
                        workoutExerciseId = "ex-1",
                        setNumber = 1,
                        exerciseType = ExerciseType.DURATION,
                        targetDurationSeconds = 45
                    ),
                    WorkoutSet(
                        id = "set-2",
                        workoutExerciseId = "ex-1",
                        setNumber = 2,
                        exerciseType = ExerciseType.DURATION,
                        targetDurationSeconds = 45
                    )
                )
            )
        )
    )

    private class RecordingTimerAlertFeedback : TimerAlertFeedback {
        val events = mutableListOf<String>()
        override fun onPrepTick(preferences: WorkoutTimerPreferences) {
            events += "prep:${preferences.hapticAlerts}:${preferences.audioAlerts}"
        }
        override fun onHoldStarted(preferences: WorkoutTimerPreferences) {
            events += "hold_start:${preferences.hapticAlerts}:${preferences.audioAlerts}"
        }
        override fun onSideSwitch(preferences: WorkoutTimerPreferences) {
            events += "side_switch:${preferences.hapticAlerts}:${preferences.audioAlerts}"
        }
        override fun onHoldCompleted(preferences: WorkoutTimerPreferences) {
            events += "hold_complete:${preferences.hapticAlerts}:${preferences.audioAlerts}"
        }
        override fun onRestCompleted(preferences: WorkoutTimerPreferences) {
            events += "rest_complete:${preferences.hapticAlerts}:${preferences.audioAlerts}"
        }
    }

    private class RecordingRestNotificationBridge : RestTimerNotificationBridge {
        val syncCalls = mutableListOf<Pair<RestTimerSnapshot, WorkoutTimerPreferences>>()
        var stopCalls = 0
        override fun syncRunningRest(snapshot: RestTimerSnapshot, preferences: WorkoutTimerPreferences) {
            syncCalls += snapshot to preferences
        }
        override fun stop() {
            stopCalls++
        }
    }

    private companion object {
        const val SESSION_ID = "session-timer-test"
    }
}
