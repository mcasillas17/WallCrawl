package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RestTimerCoordinatorTest {

    private val clock = FakeElapsedRealtimeClock()
    private val coordinator = RestTimerCoordinator(clock)

    @Test
    fun naturalExpiry_emitsSequenceAndCanBeClaimedOnlyOnce() {
        coordinator.start(sessionId = "s-1", setId = "set-1", exerciseName = "Plank", restSeconds = 45)
        assertThat(coordinator.snapshot.value.isRunning).isTrue()
        assertThat(coordinator.snapshot.value.context).isEqualTo(ActiveRestContext("s-1", "Plank"))

        clock.advanceMillis(45_000L)
        val sequence = coordinator.refresh()
        assertThat(sequence).isEqualTo(1L)
        assertThat(coordinator.snapshot.value.state).isEqualTo(RestTimerState.Expired("set-1"))

        // First consumer (e.g. foreground ViewModel or background service) claims the alert; second does not.
        assertThat(coordinator.claimNaturalExpiryAlert(1L)).isTrue()
        assertThat(coordinator.claimNaturalExpiryAlert(1L)).isFalse()

        // Further ticks do not re-trigger expiry.
        clock.advanceMillis(5_000L)
        assertThat(coordinator.refresh()).isNull()
    }

    @Test
    fun skippingRest_neverProducesANaturalExpirySequence() {
        coordinator.start(sessionId = "s-1", setId = "set-1", exerciseName = "Plank", restSeconds = 60)

        coordinator.skip()

        assertThat(coordinator.snapshot.value.state).isEqualTo(RestTimerState.Expired("set-1"))
        assertThat(coordinator.snapshot.value.naturalExpirySequence).isEqualTo(0L)
        assertThat(coordinator.claimNaturalExpiryAlert(0L)).isFalse()
    }

    @Test
    fun addingThirtySecondsAfterExpiry_armsANewExpirySequence() {
        coordinator.start(sessionId = "s-1", setId = "set-1", exerciseName = "Plank", restSeconds = 30)
        clock.advanceMillis(30_000L)
        val first = coordinator.refresh()!!
        assertThat(coordinator.claimNaturalExpiryAlert(first)).isTrue()

        coordinator.addThirtySeconds()
        assertThat(coordinator.snapshot.value.isRunning).isTrue()
        assertThat(coordinator.snapshot.value.remainingSeconds).isEqualTo(30)

        clock.advanceMillis(30_000L)
        val second = coordinator.refresh()!!
        assertThat(second).isGreaterThan(first)
        assertThat(coordinator.claimNaturalExpiryAlert(second)).isTrue()
        assertThat(coordinator.claimNaturalExpiryAlert(second)).isFalse()
    }

    @Test
    fun cancelForSession_onlyCancelsMatchingSession() {
        coordinator.start(sessionId = "s-1", setId = "set-1", exerciseName = "Plank", restSeconds = 60)

        coordinator.cancelForSession("other-session")
        assertThat(coordinator.snapshot.value.isRunning).isTrue()

        coordinator.cancelForSession("s-1")
        assertThat(coordinator.snapshot.value.state).isEqualTo(RestTimerState.Idle)
        assertThat(coordinator.snapshot.value.context).isNull()
    }
}
