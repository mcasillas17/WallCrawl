package wallcrawl.elopenmike.com.feature.workout

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import wallcrawl.elopenmike.com.core.model.ExercisePrescription

/** Counting direction for an in-set duration/hold timer. */
enum class HoldTimerMode {
    /** Counts down from the set's target seconds to zero, then completes automatically. */
    COUNTDOWN,

    /** Counts up from zero like a stopwatch until the user finishes the hold. */
    COUNT_UP
}

/** Tactile/audio events emitted at explicit phase boundaries of a live hold. */
enum class HoldTimerCue {
    PREP_TICK,
    HOLD_START,
    SIDE_SWITCH,
    COMPLETED
}

/** Monotonic state for a live in-set duration/hold timer. */
sealed interface HoldTimerState {
    data object Idle : HoldTimerState

    /** Short get-into-position countdown (typically 3-2-1) before the hold starts. */
    data class Preparing(
        val setId: String,
        val mode: HoldTimerMode,
        val targetSeconds: Int,
        val switchSidesEnabled: Boolean,
        val prepDeadlineElapsedRealtime: Long,
        val lastPrepTickSecond: Int
    ) : HoldTimerState

    /** Hold is actively running; elapsed time is derived from [ElapsedRealtimeClock]. */
    data class Running(
        val setId: String,
        val mode: HoldTimerMode,
        val targetSeconds: Int,
        val switchSidesEnabled: Boolean,
        val segmentStartedAtElapsedRealtime: Long,
        val accumulatedElapsedMillis: Long,
        val sideSwitchAnnounced: Boolean = false
    ) : HoldTimerState

    /** Hold is paused with exact [elapsedMillis] preserved for drift-free resume. */
    data class Paused(
        val setId: String,
        val mode: HoldTimerMode,
        val targetSeconds: Int,
        val switchSidesEnabled: Boolean,
        val elapsedMillis: Long,
        val sideSwitchAnnounced: Boolean = false
    ) : HoldTimerState

    /** Hold finished; [completedSeconds] auto-fills the set's duration input. */
    data class Finished(
        val setId: String,
        val mode: HoldTimerMode,
        val targetSeconds: Int,
        val completedSeconds: Int,
        val completionSequence: Long
    ) : HoldTimerState
}

/** Presentation snapshot derived from [HoldTimerState] and the monotonic clock. */
data class HoldTimerUiState(
    val state: HoldTimerState = HoldTimerState.Idle,
    val displaySeconds: Int = 0,
    val elapsedSeconds: Int = 0,
    val prepRemainingSeconds: Int = 0,
    val progress: Float = 0f
) {
    val activeSetId: String?
        get() = when (state) {
            HoldTimerState.Idle -> null
            is HoldTimerState.Preparing -> state.setId
            is HoldTimerState.Running -> state.setId
            is HoldTimerState.Paused -> state.setId
            is HoldTimerState.Finished -> state.setId
        }

    val isTicking: Boolean
        get() = state is HoldTimerState.Preparing || state is HoldTimerState.Running

    val isSideTwo: Boolean
        get() = when (state) {
            is HoldTimerState.Running -> state.switchSidesEnabled && state.sideSwitchAnnounced
            is HoldTimerState.Paused -> state.switchSidesEnabled && state.sideSwitchAnnounced
            else -> false
        }

    fun isForSet(setId: String): Boolean = activeSetId == setId

    companion object {
        val Idle = HoldTimerUiState()
    }
}

/**
 * Bundled `ExerciseType.DURATION` exercises that are typically performed one side at a time.
 *
 * Used only as the initial toggle suggestion for the optional midpoint side-switch cue; the
 * user can enable or disable the cue on any duration exercise.
 */
object UnilateralDurationExercises {
    val IDS: Set<String> = setOf(
        "side-plank",
        "copenhagen-plank",
        "cable-pallof-hold",
        "cross-body-shoulder-stretch",
        "kneeling-hip-flexor-stretch",
        "standing-quad-stretch",
        "wall-calf-stretch",
        "worlds-greatest-stretch",
        "leg-swings-stretch",
        "supine-wall-supported-piriformis-stretch",
        "figure-four-stretch",
        "pht-single-leg-calf-supported-isometric-hamstring-bridge",
        "seated-hand-resisted-cervical-rotation-isometric",
        "seated-short-foot-arch-hold-no-toe-flexion",
        "seated-hand-assisted-plantar-fascia-stretch",
        "wrist-extensor-stretch",
        "side-lying-isometric-hip-abduction-hold"
    )

    fun isDefaultUnilateral(exerciseId: String): Boolean = exerciseId in IDS
}

/**
 * Monotonic in-set hold/duration timer state machine.
 *
 * Like [RestTimerStateMachine], every duration is derived from [ElapsedRealtimeClock] so
 * backgrounding, dropped frames, or wall-clock changes never cause drift.
 */
class HoldTimerStateMachine(
    private val clock: ElapsedRealtimeClock,
    private val maxHoldSeconds: Int = MAX_HOLD_SECONDS
) {
    private val _state = MutableStateFlow<HoldTimerState>(HoldTimerState.Idle)
    val state: StateFlow<HoldTimerState> = _state.asStateFlow()

    private var completionCounter: Long = 0L

    /**
     * Starts (or replaces) a live hold for [setId].
     *
     * Countdown mode requires a positive target duration; non-positive targets leave the
     * timer idle. Count-up mode accepts a zero target (open-ended stopwatch) or a positive
     * target used for the optional midpoint side-switch cue.
     */
    fun start(
        setId: String,
        targetSeconds: Int,
        mode: HoldTimerMode = HoldTimerMode.COUNTDOWN,
        prepSeconds: Int = DEFAULT_PREP_SECONDS,
        switchSidesEnabled: Boolean = false
    ): List<HoldTimerCue> {
        val clampedTarget = targetSeconds.coerceAtMost(maxHoldSeconds)
        if (mode == HoldTimerMode.COUNTDOWN && clampedTarget <= 0) {
            _state.value = HoldTimerState.Idle
            return emptyList()
        }
        val normalizedTarget = clampedTarget.coerceAtLeast(0)
        val clampedPrep = prepSeconds.coerceIn(0, MAX_PREP_SECONDS)
        val now = clock.elapsedRealtimeMillis()

        return if (clampedPrep > 0) {
            _state.value = HoldTimerState.Preparing(
                setId = setId,
                mode = mode,
                targetSeconds = normalizedTarget,
                switchSidesEnabled = switchSidesEnabled,
                prepDeadlineElapsedRealtime = now + clampedPrep * 1_000L,
                lastPrepTickSecond = clampedPrep
            )
            listOf(HoldTimerCue.PREP_TICK)
        } else {
            _state.value = HoldTimerState.Running(
                setId = setId,
                mode = mode,
                targetSeconds = normalizedTarget,
                switchSidesEnabled = switchSidesEnabled,
                segmentStartedAtElapsedRealtime = now,
                accumulatedElapsedMillis = 0L,
                sideSwitchAnnounced = false
            )
            listOf(HoldTimerCue.HOLD_START)
        }
    }

    /** Skips any remaining prep countdown and starts holding immediately. */
    fun skipPrep(): List<HoldTimerCue> {
        val preparing = _state.value as? HoldTimerState.Preparing ?: return emptyList()
        val now = clock.elapsedRealtimeMillis()
        _state.value = HoldTimerState.Running(
            setId = preparing.setId,
            mode = preparing.mode,
            targetSeconds = preparing.targetSeconds,
            switchSidesEnabled = preparing.switchSidesEnabled,
            segmentStartedAtElapsedRealtime = now,
            accumulatedElapsedMillis = 0L,
            sideSwitchAnnounced = false
        )
        return listOf(HoldTimerCue.HOLD_START)
    }

    /** Pauses a running hold, freezing exact elapsed milliseconds. */
    fun pause(): List<HoldTimerCue> {
        val cues = refresh()
        val running = _state.value as? HoldTimerState.Running ?: return cues
        val now = clock.elapsedRealtimeMillis()
        val elapsedMillis = elapsedMillisFor(running, now)
        _state.value = HoldTimerState.Paused(
            setId = running.setId,
            mode = running.mode,
            targetSeconds = running.targetSeconds,
            switchSidesEnabled = running.switchSidesEnabled,
            elapsedMillis = elapsedMillis,
            sideSwitchAnnounced = running.sideSwitchAnnounced
        )
        return cues
    }

    /** Resumes a paused hold from its exact preserved elapsed milliseconds. */
    fun resume() {
        val paused = _state.value as? HoldTimerState.Paused ?: return
        val now = clock.elapsedRealtimeMillis()
        _state.value = HoldTimerState.Running(
            setId = paused.setId,
            mode = paused.mode,
            targetSeconds = paused.targetSeconds,
            switchSidesEnabled = paused.switchSidesEnabled,
            segmentStartedAtElapsedRealtime = now,
            accumulatedElapsedMillis = paused.elapsedMillis,
            sideSwitchAnnounced = paused.sideSwitchAnnounced
        )
    }

    /**
     * Completes a running or paused hold manually with its accumulated whole seconds.
     *
     * If less than one whole second has elapsed, resets to [HoldTimerState.Idle] so a zero-second
     * result is never auto-filled into the set.
     */
    fun finishEarly(): List<HoldTimerCue> {
        val cues = refresh()
        val current = _state.value
        val (setId, mode, targetSeconds, elapsedMillis) = when (current) {
            is HoldTimerState.Running -> Quad(
                current.setId,
                current.mode,
                current.targetSeconds,
                elapsedMillisFor(current, clock.elapsedRealtimeMillis())
            )
            is HoldTimerState.Paused -> Quad(
                current.setId,
                current.mode,
                current.targetSeconds,
                current.elapsedMillis
            )
            else -> return cues
        }

        val wholeSeconds = (elapsedMillis / 1_000L).toInt().coerceIn(0, maxHoldSeconds)
        if (wholeSeconds <= 0) {
            _state.value = HoldTimerState.Idle
            return cues
        }
        _state.value = HoldTimerState.Finished(
            setId = setId,
            mode = mode,
            targetSeconds = targetSeconds,
            completedSeconds = wholeSeconds,
            completionSequence = ++completionCounter
        )
        return cues
    }

    /** Resets the timer completely back to idle. */
    fun reset() {
        _state.value = HoldTimerState.Idle
    }

    /** Resets the timer only if it belongs to [setId]. */
    fun resetIfForSet(setId: String) {
        val activeSetId = when (val current = _state.value) {
            HoldTimerState.Idle -> null
            is HoldTimerState.Preparing -> current.setId
            is HoldTimerState.Running -> current.setId
            is HoldTimerState.Paused -> current.setId
            is HoldTimerState.Finished -> current.setId
        }
        if (activeSetId == setId) {
            _state.value = HoldTimerState.Idle
        }
    }

    /**
     * Advances state against the monotonic clock, returning any cues that crossed their
     * boundary since the previous evaluation.
     */
    fun refresh(): List<HoldTimerCue> {
        val now = clock.elapsedRealtimeMillis()
        val cues = mutableListOf<HoldTimerCue>()

        when (val current = _state.value) {
            is HoldTimerState.Preparing -> {
                if (now < current.prepDeadlineElapsedRealtime) {
                    val remaining = ceilSeconds(current.prepDeadlineElapsedRealtime - now)
                    if (remaining < current.lastPrepTickSecond && remaining > 0) {
                        _state.value = current.copy(lastPrepTickSecond = remaining)
                        cues += HoldTimerCue.PREP_TICK
                    }
                    return cues
                }
                // Transition from prep into running anchored to the exact prep deadline so
                // any overrun time counts accurately toward the hold.
                val running = HoldTimerState.Running(
                    setId = current.setId,
                    mode = current.mode,
                    targetSeconds = current.targetSeconds,
                    switchSidesEnabled = current.switchSidesEnabled,
                    segmentStartedAtElapsedRealtime = current.prepDeadlineElapsedRealtime,
                    accumulatedElapsedMillis = 0L,
                    sideSwitchAnnounced = false
                )
                _state.value = running
                val postTransitionCues = evaluateRunning(running, now)
                if (HoldTimerCue.COMPLETED in postTransitionCues) {
                    // Already elapsed past the entire hold while away: emit only COMPLETED.
                    cues += HoldTimerCue.COMPLETED
                } else {
                    cues += HoldTimerCue.HOLD_START
                    cues += postTransitionCues
                }
            }

            is HoldTimerState.Running -> {
                cues += evaluateRunning(current, now)
            }

            HoldTimerState.Idle,
            is HoldTimerState.Paused,
            is HoldTimerState.Finished -> Unit
        }
        return cues
    }

    /** Derives a UI-ready snapshot from the current state and monotonic clock. */
    fun snapshot(): HoldTimerUiState = when (val current = _state.value) {
        HoldTimerState.Idle -> HoldTimerUiState.Idle

        is HoldTimerState.Preparing -> {
            val now = clock.elapsedRealtimeMillis()
            val prepRemaining = ceilSeconds(
                (current.prepDeadlineElapsedRealtime - now).coerceAtLeast(0L)
            )
            HoldTimerUiState(
                state = current,
                displaySeconds = if (current.mode == HoldTimerMode.COUNTDOWN) current.targetSeconds else 0,
                elapsedSeconds = 0,
                prepRemainingSeconds = prepRemaining,
                progress = 0f
            )
        }

        is HoldTimerState.Running -> {
            val now = clock.elapsedRealtimeMillis()
            val elapsedMillis = elapsedMillisFor(current, now)
            snapshotForActive(current, current.mode, current.targetSeconds, elapsedMillis)
        }

        is HoldTimerState.Paused -> {
            snapshotForActive(current, current.mode, current.targetSeconds, current.elapsedMillis)
        }

        is HoldTimerState.Finished -> HoldTimerUiState(
            state = current,
            displaySeconds = if (current.mode == HoldTimerMode.COUNTDOWN) 0 else current.completedSeconds,
            elapsedSeconds = current.completedSeconds,
            prepRemainingSeconds = 0,
            progress = 1f
        )
    }

    private fun evaluateRunning(running: HoldTimerState.Running, now: Long): List<HoldTimerCue> {
        val elapsedMillis = elapsedMillisFor(running, now)
        val targetMillis = running.targetSeconds.toLong() * 1_000L
        val maxMillis = maxHoldSeconds.toLong() * 1_000L

        if (running.mode == HoldTimerMode.COUNTDOWN && elapsedMillis >= targetMillis) {
            _state.value = HoldTimerState.Finished(
                setId = running.setId,
                mode = running.mode,
                targetSeconds = running.targetSeconds,
                completedSeconds = running.targetSeconds,
                completionSequence = ++completionCounter
            )
            return listOf(HoldTimerCue.COMPLETED)
        }

        if (running.mode == HoldTimerMode.COUNT_UP && elapsedMillis >= maxMillis) {
            _state.value = HoldTimerState.Finished(
                setId = running.setId,
                mode = running.mode,
                targetSeconds = running.targetSeconds,
                completedSeconds = maxHoldSeconds,
                completionSequence = ++completionCounter
            )
            return listOf(HoldTimerCue.COMPLETED)
        }

        if (running.switchSidesEnabled && !running.sideSwitchAnnounced && running.targetSeconds >= 2) {
            val midpointMillis = targetMillis / 2L
            if (elapsedMillis >= midpointMillis) {
                _state.value = running.copy(sideSwitchAnnounced = true)
                return listOf(HoldTimerCue.SIDE_SWITCH)
            }
        }

        return emptyList()
    }

    private fun snapshotForActive(
        state: HoldTimerState,
        mode: HoldTimerMode,
        targetSeconds: Int,
        elapsedMillis: Long
    ): HoldTimerUiState {
        val targetMillis = targetSeconds.toLong() * 1_000L
        val elapsedWhole = (elapsedMillis / 1_000L).toInt().coerceIn(0, maxHoldSeconds)
        val displaySeconds = when (mode) {
            HoldTimerMode.COUNTDOWN -> ceilSeconds((targetMillis - elapsedMillis).coerceAtLeast(0L))
            HoldTimerMode.COUNT_UP -> elapsedWhole
        }
        val progress = if (targetMillis > 0L) {
            (elapsedMillis.toFloat() / targetMillis.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        return HoldTimerUiState(
            state = state,
            displaySeconds = displaySeconds,
            elapsedSeconds = elapsedWhole,
            prepRemainingSeconds = 0,
            progress = progress
        )
    }

    private fun elapsedMillisFor(running: HoldTimerState.Running, now: Long): Long {
        val segmentMillis = (now - running.segmentStartedAtElapsedRealtime).coerceAtLeast(0L)
        val total = running.accumulatedElapsedMillis + segmentMillis
        val capMillis = when (running.mode) {
            HoldTimerMode.COUNTDOWN -> running.targetSeconds.toLong() * 1_000L
            HoldTimerMode.COUNT_UP -> maxHoldSeconds.toLong() * 1_000L
        }
        return total.coerceAtMost(capMillis)
    }

    private fun ceilSeconds(millis: Long): Int {
        if (millis <= 0L) return 0
        return ((millis + 999L) / 1_000L).toInt()
    }

    private data class Quad(
        val setId: String,
        val mode: HoldTimerMode,
        val targetSeconds: Int,
        val elapsedMillis: Long
    )

    companion object {
        const val DEFAULT_PREP_SECONDS: Int = 3
        const val MAX_PREP_SECONDS: Int = 10
        const val MAX_HOLD_SECONDS: Int = ExercisePrescription.MAX_DURATION_SECONDS
    }
}
