package wallcrawl.elopenmike.com.feature.workout

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A monotonic clock, injected so rest-timer behaviour is deterministic in tests.
 *
 * Rest is measured with elapsed realtime, never wall-clock time: a user changing the
 * device clock, a timezone change, or an NTP correction must not lengthen or shorten a
 * rest period that is already running.
 */
fun interface ElapsedRealtimeClock {
    fun elapsedRealtimeMillis(): Long

    companion object {
        val System: ElapsedRealtimeClock = ElapsedRealtimeClock { SystemClock.elapsedRealtime() }
    }
}

/** Local rest-timer state for the active workout. */
sealed interface RestTimerState {
    /** No rest is being tracked. */
    data object Idle : RestTimerState

    /** Rest is counting down for [setId] until [deadlineElapsedRealtime] on the monotonic clock. */
    data class Running(
        val setId: String,
        val deadlineElapsedRealtime: Long
    ) : RestTimerState

    /** Rest for [setId] finished, either by reaching its deadline or by being skipped. */
    data class Expired(val setId: String) : RestTimerState
}

/**
 * The rest-timer state machine.
 *
 * Remaining time is always derived from the deadline and the monotonic clock rather than
 * decremented, so backgrounding the app, a paused UI, or a missed tick cannot make the
 * countdown drift. Every transition is an explicit event; nothing starts a timer
 * implicitly.
 *
 * This state is deliberately in-memory only. It survives recomposition and configuration
 * changes because it lives in the ViewModel, but it is not restored after process death:
 * a deadline captured against a previous process's elapsed-realtime baseline could be
 * restored as a misleading countdown, and showing an invented rest period is worse than
 * showing none.
 */
class RestTimerStateMachine(
    private val clock: ElapsedRealtimeClock,
    /** Upper bound on total rest, matching the prescription's own valid rest range. */
    private val maxRestSeconds: Int = MAX_REST_SECONDS
) {
    private val _state = MutableStateFlow<RestTimerState>(RestTimerState.Idle)
    val state: StateFlow<RestTimerState> = _state.asStateFlow()

    /** Elapsed-realtime instant this rest period began, used to clamp extensions. */
    private var restStartedAtElapsedRealtime: Long = 0L

    /** Total duration in seconds for the active countdown progress bar. */
    private var totalRestSeconds: Int = 0

    /**
     * Starts (or replaces) the rest period for [setId] using that exercise's persisted
     * rest length. A rest length of zero or less skips the running state entirely and
     * leaves the timer idle, because there is no rest to show.
     */
    fun start(setId: String, restSeconds: Int) {
        val clamped = restSeconds.coerceAtMost(maxRestSeconds)
        if (clamped <= 0) {
            totalRestSeconds = 0
            _state.value = RestTimerState.Idle
            return
        }
        val now = clock.elapsedRealtimeMillis()
        restStartedAtElapsedRealtime = now
        totalRestSeconds = clamped
        _state.value = RestTimerState.Running(
            setId = setId,
            deadlineElapsedRealtime = now + clamped * 1_000L
        )
    }

    /**
     * Extends the current rest period, clamped so total rest never exceeds the
     * prescription's valid maximum. After expiry it resumes from now, which is what the
     * user means when they ask for more rest after the countdown has already ended.
     */
    fun addThirtySeconds() {
        val previous = _state.value
        val setId = when (previous) {
            is RestTimerState.Running -> previous.setId
            is RestTimerState.Expired -> previous.setId
            RestTimerState.Idle -> return
        }
        val now = clock.elapsedRealtimeMillis()
        val currentDeadline = (previous as? RestTimerState.Running)
            ?.deadlineElapsedRealtime
            ?: now
        val maximumDeadline = restStartedAtElapsedRealtime + maxRestSeconds * 1_000L
        val extended = (currentDeadline + EXTENSION_SECONDS * 1_000L)
            .coerceAtMost(maximumDeadline)
        if (extended <= now) {
            _state.value = RestTimerState.Expired(setId)
            return
        }
        _state.value = RestTimerState.Running(setId = setId, deadlineElapsedRealtime = extended)
        val remaining = remainingSeconds()
        totalRestSeconds = if (previous is RestTimerState.Expired) {
            remaining.coerceAtLeast(1)
        } else {
            val totalSpan = ((extended - restStartedAtElapsedRealtime) / 1_000L).toInt()
            maxOf(totalRestSeconds, totalSpan, remaining)
        }
    }

    /** Ends the countdown early; rest is over, but the app still knows which set it followed. */
    fun skip() {
        val running = _state.value as? RestTimerState.Running ?: return
        _state.value = RestTimerState.Expired(running.setId)
    }

    /** Dismisses rest entirely. */
    fun cancel() {
        totalRestSeconds = 0
        _state.value = RestTimerState.Idle
    }

    /**
     * Moves a running timer to [RestTimerState.Expired] once its deadline has passed.
     *
     * Returns `true` only on the exact transition from [RestTimerState.Running] to
     * [RestTimerState.Expired], so completion alerts fire at most once and never on skip.
     */
    fun refresh(): Boolean {
        val running = _state.value as? RestTimerState.Running ?: return false
        if (clock.elapsedRealtimeMillis() >= running.deadlineElapsedRealtime) {
            _state.value = RestTimerState.Expired(running.setId)
            return true
        }
        return false
    }

    /** Whole seconds left, derived from the deadline; zero whenever nothing is running. */
    fun remainingSeconds(): Int {
        val running = _state.value as? RestTimerState.Running ?: return 0
        val remainingMillis = running.deadlineElapsedRealtime - clock.elapsedRealtimeMillis()
        if (remainingMillis <= 0L) return 0
        return ((remainingMillis + 999L) / 1_000L).toInt()
    }

    /** Milliseconds left until the deadline; zero whenever nothing is running. */
    fun remainingMillis(): Long {
        val running = _state.value as? RestTimerState.Running ?: return 0L
        return (running.deadlineElapsedRealtime - clock.elapsedRealtimeMillis()).coerceAtLeast(0L)
    }

    /** Total duration in seconds for the current countdown window, used for progress display. */
    fun totalSeconds(): Int = totalRestSeconds

    companion object {
        /** Mirrors `ExercisePrescription`'s valid rest range. */
        const val MAX_REST_SECONDS: Int = 1_800
        const val EXTENSION_SECONDS: Int = 30
    }
}

/** Identifies the active workout and exercise that owns the current rest countdown. */
data class ActiveRestContext(
    val sessionId: String,
    val exerciseName: String
)

/** Coordinated in-memory rest timer snapshot shared between the workout UI and notification service. */
data class RestTimerSnapshot(
    val state: RestTimerState = RestTimerState.Idle,
    val remainingSeconds: Int = 0,
    val remainingMillis: Long = 0L,
    val totalSeconds: Int = 0,
    val context: ActiveRestContext? = null,
    val naturalExpirySequence: Long = 0L
) {
    val isRunning: Boolean get() = state is RestTimerState.Running

    companion object {
        val Idle = RestTimerSnapshot()
    }
}

/**
 * Process-scoped coordinator wrapping [RestTimerStateMachine] so the active workout screen
 * and the optional background rest notification stay synchronized on the same monotonic
 * deadline.
 *
 * Still strictly in-memory only: after process death, the coordinator starts fresh in
 * [RestTimerState.Idle] so an obsolete elapsed-realtime baseline is never resurrected.
 */
class RestTimerCoordinator(
    private val clock: ElapsedRealtimeClock = ElapsedRealtimeClock.System,
    maxRestSeconds: Int = RestTimerStateMachine.MAX_REST_SECONDS
) {
    private val lock = Any()
    private val machine = RestTimerStateMachine(clock, maxRestSeconds)
    private var context: ActiveRestContext? = null
    private var naturalExpirySequence: Long = 0L
    private var lastClaimedExpirySequence: Long = 0L

    private val _snapshot = MutableStateFlow(RestTimerSnapshot.Idle)
    val snapshot: StateFlow<RestTimerSnapshot> = _snapshot.asStateFlow()

    fun start(
        sessionId: String,
        setId: String,
        exerciseName: String,
        restSeconds: Int
    ): RestTimerSnapshot = synchronized(lock) {
        machine.start(setId = setId, restSeconds = restSeconds)
        context = if (machine.state.value is RestTimerState.Running) {
            ActiveRestContext(sessionId = sessionId, exerciseName = exerciseName)
        } else {
            null
        }
        publishLocked()
    }

    fun addThirtySeconds(): RestTimerSnapshot = synchronized(lock) {
        machine.addThirtySeconds()
        publishLocked()
    }

    fun skip(): RestTimerSnapshot = synchronized(lock) {
        machine.skip()
        publishLocked()
    }

    fun cancel(): RestTimerSnapshot = synchronized(lock) {
        machine.cancel()
        context = null
        publishLocked()
    }

    /** Cancels rest only if it belongs to [sessionId]. */
    fun cancelForSession(sessionId: String): RestTimerSnapshot = synchronized(lock) {
        if (context?.sessionId == sessionId) {
            machine.cancel()
            context = null
        }
        publishLocked()
    }

    /**
     * Re-evaluates the deadline against the monotonic clock.
     *
     * Returns the new [naturalExpirySequence] if this call triggered a natural deadline
     * expiry, or `null` otherwise.
     */
    fun refresh(): Long? = synchronized(lock) {
        val expiredNow = machine.refresh()
        if (expiredNow) {
            naturalExpirySequence++
        }
        publishLocked()
        if (expiredNow) naturalExpirySequence else null
    }

    /**
     * Atomically claims the completion alert for [sequence].
     *
     * Both the foreground ViewModel and the background foreground service observe the same
     * expiry; only the first caller to claim [sequence] plays the completion alert.
     */
    fun claimNaturalExpiryAlert(sequence: Long): Boolean = synchronized(lock) {
        if (sequence <= 0L || sequence != naturalExpirySequence || sequence <= lastClaimedExpirySequence) {
            return@synchronized false
        }
        lastClaimedExpirySequence = sequence
        true
    }

    fun currentRemainingMillis(): Long = synchronized(lock) { machine.remainingMillis() }

    private fun publishLocked(): RestTimerSnapshot {
        val next = RestTimerSnapshot(
            state = machine.state.value,
            remainingSeconds = machine.remainingSeconds(),
            remainingMillis = machine.remainingMillis(),
            totalSeconds = machine.totalSeconds(),
            context = context,
            naturalExpirySequence = naturalExpirySequence
        )
        _snapshot.value = next
        return next
    }
}
