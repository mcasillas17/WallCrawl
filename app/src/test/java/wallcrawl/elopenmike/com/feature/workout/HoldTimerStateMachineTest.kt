package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HoldTimerStateMachineTest {

    private val clock = FakeElapsedRealtimeClock()
    private val timer = HoldTimerStateMachine(clock)

    @Test
    fun countdownWithDefaultPrep_emitsThreePrepTicksThenHoldStartThenCompleted() {
        assertThat(timer.start(setId = "set-1", targetSeconds = 45))
            .containsExactly(HoldTimerCue.PREP_TICK)
        assertThat(timer.snapshot().prepRemainingSeconds).isEqualTo(3)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(45)

        clock.advanceMillis(1_000L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.PREP_TICK)
        assertThat(timer.snapshot().prepRemainingSeconds).isEqualTo(2)

        clock.advanceMillis(1_000L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.PREP_TICK)
        assertThat(timer.snapshot().prepRemainingSeconds).isEqualTo(1)

        clock.advanceMillis(1_000L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.HOLD_START)
        assertThat(timer.state.value).isInstanceOf(HoldTimerState.Running::class.java)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(45)

        clock.advanceMillis(20_000L)
        assertThat(timer.refresh()).isEmpty()
        assertThat(timer.snapshot().displaySeconds).isEqualTo(25)
        assertThat(timer.snapshot().elapsedSeconds).isEqualTo(20)

        clock.advanceMillis(25_000L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.COMPLETED)
        val finished = timer.state.value as HoldTimerState.Finished
        assertThat(finished.setId).isEqualTo("set-1")
        assertThat(finished.completedSeconds).isEqualTo(45)
        assertThat(finished.completionSequence).isEqualTo(1L)

        // Subsequent refreshes after completion are no-ops.
        clock.advanceMillis(10_000L)
        assertThat(timer.refresh()).isEmpty()
    }

    @Test
    fun skippingPrep_startsHoldImmediatelyAndEmitsHoldStart() {
        timer.start(setId = "set-1", targetSeconds = 30, prepSeconds = 3)
        clock.advanceMillis(500L)

        assertThat(timer.skipPrep()).containsExactly(HoldTimerCue.HOLD_START)
        assertThat(timer.state.value).isInstanceOf(HoldTimerState.Running::class.java)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(30)

        clock.advanceMillis(10_000L)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(20)
    }

    @Test
    fun zeroPrep_entersRunningImmediately() {
        val cues = timer.start(setId = "set-1", targetSeconds = 30, prepSeconds = 0)

        assertThat(cues).containsExactly(HoldTimerCue.HOLD_START)
        assertThat(timer.state.value).isInstanceOf(HoldTimerState.Running::class.java)
    }

    @Test
    fun pauseAndResume_preserveExactElapsedMillisecondsWithoutDrift() {
        timer.start(setId = "set-1", targetSeconds = 40, prepSeconds = 0)
        clock.advanceMillis(12_400L)

        timer.pause()
        assertThat(timer.state.value).isInstanceOf(HoldTimerState.Paused::class.java)
        assertThat(timer.snapshot().elapsedSeconds).isEqualTo(12)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(28)

        // Time passes while paused; nothing accumulates.
        clock.advanceMillis(60_000L)
        assertThat(timer.snapshot().elapsedSeconds).isEqualTo(12)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(28)

        timer.resume()
        clock.advanceMillis(27_600L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.COMPLETED)
        val finished = timer.state.value as HoldTimerState.Finished
        assertThat(finished.completedSeconds).isEqualTo(40)
    }

    @Test
    fun backgroundingAcrossPrepIntoRunning_countsOverrunAccurately() {
        timer.start(setId = "set-1", targetSeconds = 30, prepSeconds = 3)

        // Process was away for 13 seconds: 3s prep + 10s of actual hold.
        clock.advanceMillis(13_000L)
        val cues = timer.refresh()

        assertThat(cues).containsExactly(HoldTimerCue.HOLD_START)
        assertThat(timer.snapshot().elapsedSeconds).isEqualTo(10)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(20)
    }

    @Test
    fun backgroundingPastEntireHold_finishesCleanlyWithOnlyCompletedCue() {
        timer.start(
            setId = "set-1",
            targetSeconds = 30,
            prepSeconds = 3,
            switchSidesEnabled = true
        )

        clock.advanceMillis(60_000L)
        val cues = timer.refresh()

        assertThat(cues).containsExactly(HoldTimerCue.COMPLETED)
        val finished = timer.state.value as HoldTimerState.Finished
        assertThat(finished.completedSeconds).isEqualTo(30)
    }

    @Test
    fun unilateralSideSwitch_firesExactlyOnceAtMidpointInCountdown() {
        timer.start(
            setId = "set-1",
            targetSeconds = 45,
            mode = HoldTimerMode.COUNTDOWN,
            prepSeconds = 0,
            switchSidesEnabled = true
        )

        // Just before midpoint (22.5 s)
        clock.advanceMillis(22_400L)
        assertThat(timer.refresh()).isEmpty()
        assertThat(timer.snapshot().isSideTwo).isFalse()

        // Cross midpoint at 22.5 s
        clock.advanceMillis(100L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.SIDE_SWITCH)
        assertThat(timer.snapshot().isSideTwo).isTrue()

        // Staying past midpoint never repeats SIDE_SWITCH
        clock.advanceMillis(10_000L)
        assertThat(timer.refresh()).isEmpty()
        assertThat(timer.snapshot().isSideTwo).isTrue()

        // Reaching end emits COMPLETED
        clock.advanceMillis(12_500L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.COMPLETED)
    }

    @Test
    fun countUpMode_countsElapsedAndFillsWholeSecondsOnFinishEarly() {
        timer.start(
            setId = "set-1",
            targetSeconds = 30,
            mode = HoldTimerMode.COUNT_UP,
            prepSeconds = 0,
            switchSidesEnabled = true
        )

        clock.advanceMillis(15_000L)
        assertThat(timer.refresh()).containsExactly(HoldTimerCue.SIDE_SWITCH)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(15)

        // Continues past target without auto-stopping
        clock.advanceMillis(48_700L)
        assertThat(timer.refresh()).isEmpty()
        assertThat(timer.snapshot().displaySeconds).isEqualTo(63)

        assertThat(timer.finishEarly()).isEmpty()
        val finished = timer.state.value as HoldTimerState.Finished
        assertThat(finished.completedSeconds).isEqualTo(63)
    }

    @Test
    fun finishEarlyBeforeOneFullSecond_resetsToIdleWithoutFillingZero() {
        timer.start(setId = "set-1", targetSeconds = 30, prepSeconds = 0)
        clock.advanceMillis(800L)

        timer.finishEarly()

        assertThat(timer.state.value).isEqualTo(HoldTimerState.Idle)
    }

    @Test
    fun countdownWithNonPositiveTarget_staysIdle() {
        assertThat(timer.start(setId = "set-1", targetSeconds = 0, mode = HoldTimerMode.COUNTDOWN)).isEmpty()
        assertThat(timer.state.value).isEqualTo(HoldTimerState.Idle)
    }

    @Test
    fun countUpWithZeroTarget_runsOpenEndedStopwatch() {
        assertThat(timer.start(setId = "set-1", targetSeconds = 0, mode = HoldTimerMode.COUNT_UP, prepSeconds = 0))
            .containsExactly(HoldTimerCue.HOLD_START)
        clock.advanceMillis(17_000L)
        assertThat(timer.snapshot().displaySeconds).isEqualTo(17)
        timer.finishEarly()
        assertThat((timer.state.value as HoldTimerState.Finished).completedSeconds).isEqualTo(17)
    }

    @Test
    fun secondCompletionIncrementsCompletionSequence() {
        timer.start(setId = "set-1", targetSeconds = 10, prepSeconds = 0)
        clock.advanceMillis(10_000L)
        timer.refresh()
        val first = (timer.state.value as HoldTimerState.Finished).completionSequence

        timer.start(setId = "set-1", targetSeconds = 15, prepSeconds = 0)
        clock.advanceMillis(15_000L)
        timer.refresh()
        val second = (timer.state.value as HoldTimerState.Finished).completionSequence

        assertThat(second).isGreaterThan(first)
    }

    @Test
    fun unilateralHelper_recognizesKnownSingleSideHoldsAndNotBilateralPlank() {
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("side-plank")).isTrue()
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("copenhagen-plank")).isTrue()
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("wall-calf-stretch")).isTrue()
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("plank")).isFalse()
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("wall-sit")).isFalse()
        assertThat(UnilateralDurationExercises.isDefaultUnilateral("dead-hang")).isFalse()
    }
}
