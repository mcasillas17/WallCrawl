package wallcrawl.elopenmike.com.feature.workout

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidance
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidancePolicy
import wallcrawl.elopenmike.com.core.ai.CompletedExercisePerformance
import wallcrawl.elopenmike.com.core.ai.WarmupRampGenerator
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.ExerciseSearchIndex
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalization
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalizationSource
import wallcrawl.elopenmike.com.core.model.BarbellPlateCalculator
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditException
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditFailure
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RoutineBuilder
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SetValuesDraft
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidate
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidatesResult
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.SupersetGrouping
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.preferences.InMemoryWorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    private val sessionId: String,
    private val workoutRepository: WorkoutRepository,
    private val exerciseCatalog: ExerciseCatalog,
    private val workoutHistoryAnalyzer: WorkoutHistoryAnalyzer,
    // Wall-clock stamp for persisted set outcomes, injected so tests are deterministic.
    // The rest and hold timers never use this clock; they use the monotonic one below.
    private val nowMillis: () -> Long = System::currentTimeMillis,
    elapsedRealtimeClock: ElapsedRealtimeClock = ElapsedRealtimeClock.System,
    private val programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository? = null,
    private val userProfileRepository: UserProfileRepository? = null,
    private val exerciseLocalizationSource: ExerciseLocalizationSource? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val timerPreferencesRepository: WorkoutTimerPreferencesRepository = InMemoryWorkoutTimerPreferencesRepository(),
    private val timerAlertFeedback: TimerAlertFeedback = NoOpTimerAlertFeedback,
    private val restTimerCoordinator: RestTimerCoordinator = RestTimerCoordinator(elapsedRealtimeClock),
    private val restNotificationBridge: RestTimerNotificationBridge = NoOpRestTimerNotificationBridge,
    private val templateRepository: WorkoutTemplateRepository? = null,
    private val deletedCustomExerciseLookup: (suspend (String) -> Exercise?)? = null
) : ViewModel() {

    private val currentExerciseIndexFlow = savedStateHandle.getStateFlow("exerciseIndex", 0)
    private var catalogRequest: kotlinx.coroutines.Job? = null
    private var requestedExerciseId: String? = null
    private val currentCatalogLifts = MutableStateFlow<Map<String, Exercise>>(emptyMap())
    // Every failure the screen can show is a resource id rather than a sentence: an
    // exception message is written for a log and cannot be translated.
    @StringRes
    private val errorFlow = MutableStateFlow<Int?>(null)
    // A failed set update must never become a terminal, screen-replacing error the way
    // errorFlow does (see uiState below): it is a recoverable, dismissible condition on
    // the Active state, cleared automatically the next time a set update succeeds.
    private val setUpdateErrorFlow = MutableStateFlow<Int?>(null)
    private val programFinishUnsupportedFlow = MutableStateFlow(false)
    private val isSavingNoteFlow = MutableStateFlow(false)
    private val noteWritesInFlight = mutableSetOf<String>()
    private val saveRoutineFlow = MutableStateFlow<SaveRoutineState>(SaveRoutineState.Idle)
    private val refreshRequests = MutableStateFlow(0L)

    // Hold timer state lives here so it survives recomposition and configuration changes.
    // Rest timer state is owned by the process-scoped coordinator so notification actions
    // stay synchronized with this screen while remaining strictly in-memory across process death.
    private val holdTimer = HoldTimerStateMachine(elapsedRealtimeClock)
    private val holdTimerFlow = MutableStateFlow(HoldTimerUiState.Idle)
    private val restTimerFlow = restTimerCoordinator.snapshot.map { snapshot ->
        if (snapshot.context == null || snapshot.context.sessionId == sessionId) {
            RestTimerUiState(
                state = snapshot.state,
                remainingSeconds = snapshot.remainingSeconds,
                totalSeconds = snapshot.totalSeconds,
                naturalExpirySequence = snapshot.naturalExpirySequence
            )
        } else {
            RestTimerUiState.Idle
        }
    }
    private val quickFeedbackSetIdFlow = MutableStateFlow<String?>(null)

    private val confirmationFlow = MutableStateFlow(ConfirmationState())
    private val liveEditFlow = MutableStateFlow(LiveEditState())
    private var swapLoadJob: kotlinx.coroutines.Job? = null
    private var exerciseSearchIndex: ExerciseSearchIndex? = null
    // A second tap cannot interleave with an uncommitted write to the same set; a distinct
    // follow-up edit (such as tapping Manageable then RIR back-to-back) is coalesced and
    // drained once the active write lands so no gym-floor tap is silently dropped.
    private val writesInFlight = mutableSetOf<String>()
    private val inFlightOutcomes = mutableMapOf<String, SetPerformanceInput>()
    private val queuedOutcomes = mutableMapOf<String, Pair<SetPerformanceInput, Boolean>>()
    // The outcome most recently written for a set, held only until the observed session
    // catches up. Room commits a write before its invalidation-driven query re-emits, so
    // for a short window the session still reports the old row and the completion control
    // still renders unchecked. Without this, a tap in that window would read a stale
    // "not completed" set and produce a second write, a fresh completion timestamp, and a
    // restarted rest period. All access is on the main dispatcher, like the flows above.
    private val outcomesAwaitingObservation = mutableMapOf<String, SetPerformanceInput>()
    private var latestSession: WorkoutSession? = null

    private val sessionHistoryFlow = refreshRequests.flatMapLatest {
        flow {
            coroutineScope {
                val sessions = flow {
                    emitAll(workoutRepository.observeSession(sessionId))
                }.stateIn(this)
                emitAll(sessions.map { it?.status }.distinctUntilChanged().flatMapLatest { status ->
                    val matchingSessions = sessions.filter { it?.status == status }
                    if (status == SessionStatus.IN_PROGRESS) {
                        workoutRepository.observeCompletedSessions(MAX_PREVIOUS_PERFORMANCE_SESSIONS + 1).flatMapLatest { history ->
                            val active = sessions.value
                            val startedAt = active?.startedAtTimestamp ?: 0L
                            val cutoff = history.getOrNull(MAX_PREVIOUS_PERFORMANCE_SESSIONS)?.completedAtTimestamp
                            val previous = history.take(MAX_PREVIOUS_PERFORMANCE_SESSIONS).filter { session ->
                                session.completedAtTimestamp?.let { it < startedAt } == true
                            }
                            val older = if (history.size >= MAX_PREVIOUS_PERFORMANCE_SESSIONS) olderWorkingSets(active, previous) else emptyMap()
                            matchingSessions.map { session -> SessionHistory(session, previous, olderWorkingSets = older, oldestUnexaminedSession = cutoff) }
                        }
                    } else {
                        matchingSessions.transformLatest { session ->
                            if (session?.status == SessionStatus.COMPLETED) {
                                emit(SessionHistory(null, emptyList(), isLoading = true))
                                emit(SessionHistory(session, emptyList(),
                                    summary = workoutRepository.getWorkoutSummary(session.id)))
                            } else {
                                emit(SessionHistory(session, emptyList()))
                            }
                        }
                    }
                })
            }
        }.onStart {
            emit(SessionHistory(null, emptyList(), isLoading = true))
        }.catch { error ->
            if (error is CancellationException) throw error
            emit(SessionHistory(null, emptyList(), readError = R.string.workout_summary_error))
        }
    }

    private val associationFlow = refreshRequests.flatMapLatest {
        programRepository?.let { repository ->
            flow { emitAll(repository.observeAssociation(sessionId)) }
        }?.map { AssociationState(it) }
            ?.catch { error ->
                if (error is CancellationException) throw error
                if (!wallcrawl.elopenmike.com.feature.program.isExpectedProgramReadFailure(error)) throw error
                emit(AssociationState(error = R.string.program_read_failed))
            } ?: kotlinx.coroutines.flow.flowOf(AssociationState())
    }
    private data class AssociationState(
        val association: wallcrawl.elopenmike.com.core.model.ProgramHistoryAssociation? = null,
        val error: Int? = null
    )
    private val timerStateFlow = combine(
        restTimerFlow,
        holdTimerFlow,
        timerPreferencesRepository.preferences
    ) { restTimerState, holdTimerState, timerPreferences ->
        TimerScreenState(restTimerState, holdTimerState, timerPreferences)
    }

    private val errorStateFlow = combine(
        combine(
            errorFlow,
            setUpdateErrorFlow,
            timerStateFlow,
            confirmationFlow,
            programFinishUnsupportedFlow
        ) { error, setUpdateError, timerState, confirmations, programFinishUnsupported ->
            ScreenState(
                error = error,
                setUpdateError = setUpdateError,
                restTimer = timerState.restTimer,
                holdTimer = timerState.holdTimer,
                timerPreferences = timerState.preferences,
                confirmations = confirmations,
                programFinishUnsupported = programFinishUnsupported
            )
        },
        liveEditFlow
    ) { screen, liveEdit -> screen.copy(liveEdit = liveEdit) }

    private val profileDumbbellRack = userProfileRepository?.getUserProfile()
        ?.map { it.dumbbellRack }
        ?.onStart { emit(null) }
        ?.catch { error ->
            if (error is CancellationException) throw error
            emit(null)
        } ?: flowOf(null)

    // An unavailable profile or reassessment read leaves manual logging available.
    private val guidanceProfile = userProfileRepository?.getUserProfile()?.flatMapLatest { profile ->
        workoutRepository.observePendingConditionReassessments(profile.id)
            .map { pending -> profile.takeIf { pending.isEmpty() } }
            .onStart { emit(null) }
    }?.onStart { emit(null) }?.catch { error ->
        if (error is CancellationException) throw error
        emit(null)
    } ?: flowOf(null)

    private data class WorkoutRead(
        val history: SessionHistory,
        val exerciseIndex: Int,
        val catalogExercise: Exercise?,
        val guidance: FirstWeightGuidance
    )

    private val workoutRead = combine(
        sessionHistoryFlow, currentExerciseIndexFlow, currentCatalogLifts, guidanceProfile
    ) { history, index, catalog, profile ->
        val session = history.session
        val exercise = session?.exercises?.getOrNull(index.coerceIn(0, session.exercises.lastIndex.coerceAtLeast(0)))
        val matchingCatalog = exercise?.let { catalog[it.exerciseId] }
        val guidance = if (session?.status == SessionStatus.IN_PROGRESS && exercise != null &&
            exercise.sets.any { !it.isResolved && it.exerciseType == ExerciseType.WEIGHT_REPS && it.targetWeight == null }) {
            FirstWeightGuidancePolicy.evaluate(exercise, session, profile, history.completedSessions, matchingCatalog,
                hasPendingReassessment = profile == null, comparableCatalog = catalog,
                oldestUnexaminedSession = history.oldestUnexaminedSession)
        } else FirstWeightGuidance()
        WorkoutRead(history, index, matchingCatalog, guidance)
    }

    // A failed profile read just hides the prompt; the summary never depends on it.
    private val offerPersonalize = userProfileRepository?.getUserProfile()
        ?.map { !it.personalizationCompleted }
        ?.catch { error ->
            if (error is CancellationException) throw error
            emit(false)
        } ?: flowOf(false)

    private val auxiliaryUiFlow = combine(
        quickFeedbackSetIdFlow,
        profileDumbbellRack,
        isSavingNoteFlow,
        saveRoutineFlow,
        offerPersonalize
    ) { quickFeedbackSetId, rack, savingNote, saveRoutine, showPersonalize ->
        AuxiliaryUiState(quickFeedbackSetId, rack, savingNote, saveRoutine, showPersonalize)
    }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        workoutRead, errorStateFlow, associationFlow, auxiliaryUiFlow
    ) { read, screenState, associationState, auxiliary ->
        val (sessionHistory, exerciseIndex, catalogEx, guidance) = read
        val (session, completedSessions) = sessionHistory
        latestSession = session
        forgetOutcomesObservedIn(session)
        val error = screenState.error
        if (sessionHistory.isLoading) {
            ActiveWorkoutUiState.Loading
        } else if (sessionHistory.readError != null) {
            ActiveWorkoutUiState.Error(sessionHistory.readError)
        } else if (session == null) {
            ActiveWorkoutUiState.Error(R.string.workout_no_longer_active)
        } else if (session.status == SessionStatus.COMPLETED) {
            sessionHistory.summary?.let {
                ActiveWorkoutUiState.Completed(
                    summary = it,
                    advancedPartialProgram = associationState.association?.supportedSnapshot != null &&
                        session.exercises.any { exercise -> exercise.sets.any { set -> !set.isCompleted } },
                    showPersonalize = auxiliary.showPersonalize,
                    saveRoutineState = auxiliary.saveRoutineState
                )
            }
                ?: ActiveWorkoutUiState.Error(R.string.workout_no_longer_active)
        } else if (error != null) {
            ActiveWorkoutUiState.Error(error)
        } else if (session.status != SessionStatus.IN_PROGRESS) {
            ActiveWorkoutUiState.Error(R.string.workout_no_longer_active)
        } else if (session.exercises.isEmpty()) {
            ActiveWorkoutUiState.Error(R.string.workout_has_no_exercises)
        } else {
            val safeExerciseIndex = exerciseIndex.coerceIn(0, session.exercises.lastIndex)
            val currentEx = session.exercises[safeExerciseIndex]
            if (requestedExerciseId != currentEx.exerciseId) {
                loadCatalogExercise(currentEx.exerciseId)
            }

            val previousPerformance = workoutHistoryAnalyzer.latestCompletedExercisePerformance(
                sessions = completedSessions,
                exerciseId = currentEx.exerciseId,
                purpose = currentEx.prescription.purpose,
                isLegacyMobility = currentEx.isLegacyMobility
            ) ?: sessionHistory.olderWorkingSets[currentEx.exerciseId]?.takeIf {
                currentEx.prescription.purpose == PrescriptionPurpose.ORDINARY && !currentEx.isLegacyMobility &&
                    currentEx.prescription.exerciseType == ExerciseType.WEIGHT_REPS
            }
            val previousNote = workoutHistoryAnalyzer.latestExerciseNote(
                sessions = completedSessions,
                exerciseId = currentEx.exerciseId,
                catalogCoachingSummary = catalogEx?.programming?.coachingSummary
            )
            val groupIds = session.exercises.map { it.supersetGroupId }
            val supersetLabels = SupersetGrouping.labelsFor(groupIds)
            val supersetBlock = SupersetGrouping.blockContaining(groupIds, safeExerciseIndex)

            val visibleQuickFeedbackSetId = auxiliary.quickFeedbackSetId?.takeIf { candidateId ->
                currentEx.sets.any { it.id == candidateId && it.isCompleted && it.type != SetType.WARMUP }
            }

            ActiveWorkoutUiState.Active(
                session = session,
                currentExerciseIndex = safeExerciseIndex,
                currentCatalogExercise = catalogEx,
                firstWeightGuidance = guidance,
                isSaving = screenState.confirmations.saving ||
                    screenState.confirmations.ending ||
                    screenState.liveEdit.saving ||
                    outcomesAwaitingObservation.isNotEmpty(),
                weightUnit = session.weightUnit,
                previousSets = previousPerformance?.sets.orEmpty(),
                previousSessionTimestamp = previousPerformance?.sessionCompletedAtTimestamp,
                previousWeightUnit = previousPerformance?.weightUnit ?: session.weightUnit,
                previousExerciseNote = previousNote?.note,
                previousExerciseNoteTimestamp = previousNote?.sessionCompletedAtTimestamp,
                isSavingNote = auxiliary.isSavingNote,
                supersetLabel = supersetLabels.getOrNull(safeExerciseIndex),
                supersetMemberIndices = supersetBlock?.indices.orEmpty(),
                setUpdateError = screenState.setUpdateError,
                restTimer = screenState.restTimer,
                holdTimer = screenState.holdTimer,
                timerPreferences = screenState.timerPreferences,
                pendingFinish = screenState.confirmations.pendingFinish,
                isConfirmingDiscard = screenState.confirmations.isConfirmingDiscard,
                programAssociation = associationState.association,
                programReadError = associationState.error,
                programFinishUnsupported = screenState.programFinishUnsupported,
                painExclusionOffer = screenState.confirmations.painExclusionOffer,
                swapSheet = screenState.liveEdit.swapSheet,
                addExerciseSheet = screenState.liveEdit.addExerciseSheet,
                pendingSelectedSetId = screenState.liveEdit.pendingSelectedSetId,
                userDumbbellRack = auxiliary.dumbbellRack,
                quickFeedbackSetId = visibleQuickFeedbackSetId,
                progressionReadiness = ProgressionFeedbackReadiness.evaluate(currentEx)
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0),
        initialValue = ActiveWorkoutUiState.Loading
    )

    fun retry() {
        requestedExerciseId = null
        errorFlow.value = null
        refreshRequests.update { it + 1 }
    }

    private fun loadCatalogExercise(exerciseId: String) {
        requestedExerciseId = exerciseId
        catalogRequest?.cancel()
        catalogRequest = viewModelScope.launch {
            try {
                val current = exerciseCatalog.getExerciseById(exerciseId)
                    ?: deletedCustomExerciseLookup?.invoke(exerciseId)
                val lifts = mutableMapOf<String, Exercise>()
                if (current != null) {
                    lifts[exerciseId] = current
                    for (id in FirstWeightGuidancePolicy.comparableExerciseIds(exerciseId)) {
                        val related = try {
                            exerciseCatalog.getExerciseById(id)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null // A missing comparison must leave the current lift available.
                        }
                        if (related != null) lifts[id] = related
                    }
                }
                currentCatalogLifts.value = lifts
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorFlow.value = R.string.workout_catalog_error
            }
        }
    }

    fun nextExercise() {
        val currentState = uiState.value as? ActiveWorkoutUiState.Active ?: return
        if (currentState.currentExerciseIndex < currentState.totalExercises - 1) {
            savedStateHandle["exerciseIndex"] = currentState.currentExerciseIndex + 1
        }
    }

    fun previousExercise() {
        val currentState = uiState.value as? ActiveWorkoutUiState.Active ?: return
        if (currentState.currentExerciseIndex > 0) {
            savedStateHandle["exerciseIndex"] = currentState.currentExerciseIndex - 1
        }
    }

    fun goToExercise(index: Int) {
        savedStateHandle["exerciseIndex"] = index
    }

    fun updateSet(setId: String, reps: Int?, weight: Double?, isCompleted: Boolean) {
        updateSet(
            setId,
            SetPerformanceInput(
                reps = reps,
                weight = weight,
                completedAtTimestamp = if (isCompleted) nowMillis() else null,
                isCompleted = isCompleted
            )
        )
    }

    fun updateSet(setId: String, performance: SetPerformanceInput) {
        updateSetInternal(setId, performance, exerciseDisplayName = null, allowRestStart = true)
    }

    /**
     * Restores a previously recorded set outcome (such as from an Undo action after
     * marking a set unlogged) without starting a fresh rest countdown or auto-advancing.
     */
    fun restoreSetOutcome(setId: String, performance: SetPerformanceInput) {
        updateSetInternal(setId, performance, exerciseDisplayName = null, allowRestStart = false)
    }

    private fun updateSetInternal(
        setId: String,
        performance: SetPerformanceInput,
        exerciseDisplayName: String?,
        allowRestStart: Boolean = true
    ) {
        if (uiState.value !is ActiveWorkoutUiState.Active || confirmationFlow.value.ending) return
        val current = currentOutcome(setId)
        // A repeat of the outcome this set already has is a duplicate tap or a re-emitted
        // edit, not new information, so it is never written again.
        if (current == performance) return
        val stoppedExerciseId = if (allowRestStart && performance.stopReason == SetStopReason.PAIN_STOP && current?.stopReason != SetStopReason.PAIN_STOP) {
            exerciseContaining(setId)?.exerciseId
        } else null
        val wasCompleted = current?.isCompleted == true
        val targetSetType = findSet(setId)?.type
        // Rest starts only on a genuine false -> true completion transition, so editing a
        // value on an already-completed set never hands out another rest period.
        val startsRest = allowRestStart && performance.isCompleted && !wasCompleted
        val resolvedSet = performance.isCompleted || performance.stopReason != null
        if (!writesInFlight.add(setId)) {
            queuedOutcomes[setId] = performance to allowRestStart
            return
        }
        inFlightOutcomes[setId] = performance
        confirmationFlow.update { it.copy(saving = true) }
        setUpdateErrorFlow.value = null

        viewModelScope.launch {
            var succeeded = false
            try {
                workoutRepository.logSetCompletion(
                    setId = setId,
                    performance = performance
                )
                succeeded = true
                outcomesAwaitingObservation[setId] = performance
                setUpdateErrorFlow.value = null
                if (resolvedSet) {
                    holdTimer.resetIfForSet(setId)
                    publishHoldTimer()
                }
                if (startsRest) {
                    val isWarmup = targetSetType == SetType.WARMUP
                    val sessionSnapshot = currentSession()
                    val completedIndex = sessionSnapshot?.exercises?.indexOfFirst { ex ->
                        ex.sets.any { it.id == setId }
                    } ?: -1
                    val supersetStep = if (!isWarmup && sessionSnapshot != null && completedIndex >= 0) {
                        SupersetGrouping.nextStepAfterCompletion(
                            exercises = sessionSnapshot.exercises,
                            completedExerciseIndex = completedIndex,
                            justResolvedSetId = setId
                        )
                    } else null
                    if (supersetStep != null) {
                        if (supersetStep.shouldStartRest) startRestFor(setId, exerciseDisplayName, isWarmup = false)
                        if (supersetStep.nextExerciseIndex != completedIndex && stoppedExerciseId == null) {
                            savedStateHandle["exerciseIndex"] = supersetStep.nextExerciseIndex
                        }
                    } else {
                        startRestFor(setId, exerciseDisplayName, isWarmup = isWarmup)
                    }
                    if (!isWarmup) {
                        quickFeedbackSetIdFlow.value = setId
                    }
                } else if (!performance.isCompleted && quickFeedbackSetIdFlow.value == setId) {
                    quickFeedbackSetIdFlow.value = null
                }
                if (stoppedExerciseId != null) offerPainExclusion(stoppedExerciseId)
            } catch (e: CancellationException) {
                queuedOutcomes.remove(setId)
                throw e
            } catch (e: Exception) {
                // The write did not land, so the observed session remains the truth.
                queuedOutcomes.remove(setId)
                setUpdateErrorFlow.value = R.string.workout_set_update_error
            } finally {
                inFlightOutcomes.remove(setId)
                writesInFlight.remove(setId)
                val nextQueued = if (succeeded && !confirmationFlow.value.ending) {
                    queuedOutcomes.remove(setId)
                } else {
                    queuedOutcomes.remove(setId)
                    null
                }
                confirmationFlow.update { it.copy(saving = writesInFlight.isNotEmpty() || nextQueued != null) }
                if (nextQueued != null) {
                    updateSetInternal(setId, nextQueued.first, exerciseDisplayName = null, allowRestStart = nextQueued.second)
                }
            }
        }
    }

    /**
     * Persists edited values without changing the outcome: correcting a number on a
     * completed set keeps it completed, and on a stopped set keeps it stopped.
     */
    fun updateSetValues(setId: String, values: SetValuesDraft) {
        val current = currentOutcome(setId) ?: return
        updateSet(setId, current.withValues(values))
    }

    /**
     * Explicitly completes or un-completes a set.
     *
     * Completing stamps the outcome timestamp here, in one place, and clears any stop
     * reason. Un-completing clears every completion-only field in the same write, so the
     * row can never claim completion without a timestamp or keep feedback for work that
     * is no longer recorded as done.
     */
    fun setCompletion(
        setId: String,
        values: SetValuesDraft,
        completed: Boolean,
        exerciseDisplayName: String? = null
    ) {
        val existing = currentOutcome(setId) ?: SetPerformanceInput(isCompleted = false)
        val updated = if (completed) {
            existing.withValues(values).copy(
                stopReason = null,
                stoppedAtTimestamp = null,
                completedAtTimestamp = existing.completedAtTimestamp
                    ?.takeIf { existing.isCompleted }
                    ?: nowMillis(),
                isCompleted = true
            )
        } else {
            existing.withValues(values).copy(
                rpe = null,
                rir = null,
                feltManageable = null,
                completedAtTimestamp = null,
                stoppedAtTimestamp = null,
                stopReason = null,
                isCompleted = false
            )
        }
        updateSetInternal(setId, updated, exerciseDisplayName)
    }

    /**
     * Records that the user deliberately skipped or stopped this set, with a typed
     * reason. Nothing about the reason is diagnostic, and no rest period follows work
     * that was not performed.
     */
    fun skipSet(setId: String, reason: SetStopReason, values: SetValuesDraft? = null) {
        // Partial work already entered for an unfinished set is kept; a set that was
        // completed and is now being stopped drops its completion-only fields, which the
        // outcome invariants require anyway.
        val base = currentOutcome(setId)
            ?.takeIf { !it.isCompleted }
            ?: SetPerformanceInput(isCompleted = false)
        val stopped = if (values == null || currentOutcome(setId)?.isCompleted == true) base else base.withValues(values)
        updateSet(
            setId,
            stopped.copy(
                rpe = null,
                rir = null,
                feltManageable = null,
                completedAtTimestamp = null,
                stopReason = reason,
                stoppedAtTimestamp = base.stoppedAtTimestamp?.takeIf { base.stopReason == reason } ?: nowMillis(),
                isCompleted = false
            )
        )
    }

    private suspend fun offerPainExclusion(exerciseId: String) {
        if (wallcrawl.elopenmike.com.core.model.CustomExercise.isCustomId(exerciseId)) return
        val repository = userProfileRepository ?: return
        val profile = try {
            repository.getUserProfile().first()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return // The stop was recorded even if exclusions could not be read.
        }
        val confirmations = confirmationFlow.value
        if (exerciseId !in profile.excludedExerciseIds && exerciseId !in confirmations.pendingExclusions) {
            confirmationFlow.value = confirmations.copy(pendingExclusions = confirmations.pendingExclusions + exerciseId)
        }
    }

    fun acceptPainExclusion(exerciseId: String) {
        val repository = userProfileRepository ?: return
        val confirmations = confirmationFlow.value
        if (confirmations.pendingExclusions.firstOrNull() != exerciseId || confirmations.exclusionSaving) return
        confirmationFlow.value = confirmations.copy(exclusionSaving = true, exclusionSaveFailed = false)
        viewModelScope.launch {
            try {
                repository.setExerciseExcluded(exerciseId, true)
                confirmationFlow.update { it.withoutFirstExclusion() }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                confirmationFlow.update { it.copy(exclusionSaving = false, exclusionSaveFailed = true) }
            }
        }
    }

    fun dismissPainExclusionOffer(exerciseId: String) {
        val confirmations = confirmationFlow.value
        if (confirmations.pendingExclusions.firstOrNull() == exerciseId && !confirmations.exclusionSaving) {
            confirmationFlow.value = confirmations.withoutFirstExclusion()
        }
    }

    /** Records the optional manageable confirmation for work the user already completed. */
    fun recordFeltManageable(setId: String, feltManageable: Boolean) {
        val current = currentOutcome(setId) ?: return
        if (!current.isCompleted) return
        updateSet(setId, current.copy(feltManageable = feltManageable))
    }

    /**
     * Records optional effort feedback. Both values stay nullable: leaving them unanswered
     * is a first-class outcome and never blocks completing a set.
     */
    fun recordEffort(setId: String, rpe: Float?, rir: Int?) {
        val current = currentOutcome(setId) ?: return
        if (!current.isCompleted && current.stopReason == null) return
        updateSet(setId, current.copy(rpe = rpe, rir = rir))
    }

    /** Dismisses a recoverable set-update error without requiring another edit. */
    fun dismissSetUpdateError() {
        setUpdateErrorFlow.value = null
    }

    /** Persists an exercise note edit while the workout session is in progress. */
    fun updateExerciseNotes(workoutExerciseId: String, notes: String) {
        if (uiState.value !is ActiveWorkoutUiState.Active || confirmationFlow.value.ending) return
        val key = "exercise:$workoutExerciseId"
        if (!noteWritesInFlight.add(key)) return
        isSavingNoteFlow.value = true
        setUpdateErrorFlow.value = null
        viewModelScope.launch {
            try {
                workoutRepository.updateExerciseNotes(workoutExerciseId, notes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setUpdateErrorFlow.value = R.string.workout_notes_save_error
            } finally {
                noteWritesInFlight.remove(key)
                isSavingNoteFlow.value = noteWritesInFlight.isNotEmpty()
            }
        }
    }

    /** Persists a session-level workout note edit while the workout session is in progress. */
    fun updateSessionNotes(notes: String) {
        if (uiState.value !is ActiveWorkoutUiState.Active || confirmationFlow.value.ending) return
        val key = "session:$sessionId"
        if (!noteWritesInFlight.add(key)) return
        isSavingNoteFlow.value = true
        setUpdateErrorFlow.value = null
        viewModelScope.launch {
            try {
                workoutRepository.updateSessionNotes(sessionId, notes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setUpdateErrorFlow.value = R.string.workout_notes_save_error
            } finally {
                noteWritesInFlight.remove(key)
                isSavingNoteFlow.value = noteWritesInFlight.isNotEmpty()
            }
        }
    }

    /** Saves the finished workout snapshot as a reusable template without altering history. */
    fun saveCompletedAsRoutine(fallbackName: String) {
        val repository = templateRepository ?: return
        if (saveRoutineFlow.value is SaveRoutineState.Saving || saveRoutineFlow.value is SaveRoutineState.Saved) return
        val completed = latestSession?.takeIf { it.status == SessionStatus.COMPLETED } ?: return
        saveRoutineFlow.value = SaveRoutineState.Saving
        viewModelScope.launch {
            try {
                val template = try {
                    RoutineBuilder.fromWorkoutSession(
                        session = completed,
                        fallbackName = fallbackName,
                        nowTimestamp = nowMillis()
                    )
                } catch (_: IllegalArgumentException) {
                    saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error_no_exercises)
                    return@launch
                }
                repository.saveTemplate(template, mustExist = false)
                saveRoutineFlow.value = SaveRoutineState.Saved(template.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error_catalog)
            } catch (_: Exception) {
                saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error)
            }
        }
    }

    /** Re-evaluates the rest countdown against the monotonic clock; the UI calls this while resting. */
    fun onRestTimerTick() {
        val expiredSequence = restTimerCoordinator.refresh()
        if (expiredSequence != null) {
            onRestExpiredObserved(expiredSequence)
        }
    }

    /**
     * Claims the natural rest-expiry alert once when the screen observes expiry in the
     * foreground (including when the background service refreshed the deadline a few ms earlier).
     */
    fun onRestExpiredObserved(sequence: Long) {
        if (restTimerCoordinator.claimNaturalExpiryAlert(sequence)) {
            timerAlertFeedback.onRestCompleted(timerPreferencesRepository.preferences.value)
            restNotificationBridge.stop()
        }
    }

    fun addRestTime() {
        val snapshot = restTimerCoordinator.addThirtySeconds()
        if (snapshot.context?.sessionId == sessionId) {
            syncRestNotification()
        }
    }

    fun skipRest() {
        restTimerCoordinator.skip()
        restNotificationBridge.stop()
    }

    fun cancelRest() {
        restTimerCoordinator.cancel()
        restNotificationBridge.stop()
        quickFeedbackSetIdFlow.value = null
    }

    fun syncRestNotification() {
        val snapshot = restTimerCoordinator.snapshot.value
        val prefs = timerPreferencesRepository.preferences.value
        if (prefs.restNotificationEnabled && snapshot.context?.sessionId == sessionId && snapshot.isRunning) {
            restNotificationBridge.syncRunningRest(snapshot, prefs)
        } else {
            restNotificationBridge.stop()
        }
    }

    fun startHoldTimer(
        setId: String,
        targetSeconds: Int,
        mode: HoldTimerMode = HoldTimerMode.COUNTDOWN,
        usePrep: Boolean = true,
        switchSides: Boolean = false
    ) {
        val cues = holdTimer.start(
            setId = setId,
            targetSeconds = targetSeconds,
            mode = mode,
            prepSeconds = if (usePrep) HoldTimerStateMachine.DEFAULT_PREP_SECONDS else 0,
            switchSidesEnabled = switchSides
        )
        publishHoldTimer()
        dispatchHoldCues(cues)
    }

    fun skipHoldPrep() {
        val cues = holdTimer.skipPrep()
        publishHoldTimer()
        dispatchHoldCues(cues)
    }

    fun pauseHoldTimer() {
        val cues = holdTimer.pause()
        publishHoldTimer()
        dispatchHoldCues(cues)
    }

    fun resumeHoldTimer() {
        holdTimer.resume()
        publishHoldTimer()
    }

    fun finishHoldTimer() {
        val cues = holdTimer.finishEarly()
        publishHoldTimer()
        dispatchHoldCues(cues)
    }

    fun resetHoldTimer() {
        holdTimer.reset()
        publishHoldTimer()
    }

    fun onHoldTimerTick() {
        val cues = holdTimer.refresh()
        publishHoldTimer()
        dispatchHoldCues(cues)
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        timerPreferencesRepository.setKeepScreenAwake(enabled)
    }

    fun setHapticAlerts(enabled: Boolean) {
        timerPreferencesRepository.setHapticAlerts(enabled)
    }

    fun setAudioAlerts(enabled: Boolean) {
        timerPreferencesRepository.setAudioAlerts(enabled)
    }

    fun setRestNotificationEnabled(enabled: Boolean) {
        timerPreferencesRepository.setRestNotificationEnabled(enabled)
        syncRestNotification()
    }

    fun dismissQuickFeedback() {
        quickFeedbackSetIdFlow.value = null
    }

    fun addWarmupSets(count: Int, workingWeightOverride: Double? = null) {
        if (writePending()) return
        val currentState = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val exercise = currentState.currentExercise ?: return
        if (exercise.prescription.exerciseType != ExerciseType.WEIGHT_REPS ||
            exercise.prescription.purpose != PrescriptionPurpose.ORDINARY ||
            exercise.isLegacyMobility ||
            exercise.sets.any { it.type == SetType.WARMUP || it.isResolved }
        ) return

        val workingWeight = workingWeightOverride ?: exercise.prescription.targetWeight ?: return
        val workingReps = exercise.prescription.repRange?.max ?: exercise.prescription.repRange?.min ?: 8
        val catalogExercise = currentState.currentCatalogExercise
        val applicableRack = currentState.userDumbbellRack?.takeIf {
            catalogExercise != null && FirstWeightGuidancePolicy.requiresDumbbellLoad(catalogExercise)
        }
        val minBarWeight = if (BarbellPlateCalculator.usesBarbell(catalogExercise)) {
            BarbellPlateCalculator.defaultBarWeight(currentState.weightUnit, catalogExercise)
        } else null
        val specs = WarmupRampGenerator.generate(
            workingWeight = workingWeight,
            workingReps = workingReps,
            unit = currentState.weightUnit,
            count = count,
            dumbbellRack = applicableRack,
            minimumBarWeight = minBarWeight
        )
        if (specs.isEmpty()) return

        val lockKey = "warmup-${exercise.id}"
        if (!writesInFlight.add(lockKey)) return
        confirmationFlow.update { it.copy(saving = true) }
        setUpdateErrorFlow.value = null
        viewModelScope.launch {
            try {
                workoutRepository.addWarmupSets(exercise.id, specs)
                setUpdateErrorFlow.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setUpdateErrorFlow.value = R.string.workout_set_update_error
            } finally {
                writesInFlight.remove(lockKey)
                confirmationFlow.update { it.copy(saving = writesInFlight.isNotEmpty()) }
            }
        }
    }

    fun removeUnloggedWarmupSets() {
        if (writePending()) return
        val currentState = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val exercise = currentState.currentExercise ?: return
        if (exercise.sets.none { it.type == SetType.WARMUP && !it.isResolved }) return

        val lockKey = "warmup-${exercise.id}"
        if (!writesInFlight.add(lockKey)) return
        confirmationFlow.update { it.copy(saving = true) }
        setUpdateErrorFlow.value = null
        viewModelScope.launch {
            try {
                workoutRepository.removeUnloggedWarmupSets(exercise.id)
                setUpdateErrorFlow.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setUpdateErrorFlow.value = R.string.workout_set_update_error
            } finally {
                writesInFlight.remove(lockKey)
                confirmationFlow.update { it.copy(saving = writesInFlight.isNotEmpty()) }
            }
        }
    }

    /**
     * Asks to finish. With open sets this only raises a confirmation carrying their count;
     * nothing is persisted until the user explicitly confirms.
     */
    fun requestFinish() {
        if (writePending()) return
        val session = (uiState.value as? ActiveWorkoutUiState.Active)?.session ?: return
        when (val decision = session.finishDecision()) {
            FinishDecision.Complete -> finishWorkout()
            is FinishDecision.ConfirmIncomplete ->
                confirmationFlow.value = confirmationFlow.value.copy(pendingFinish = decision)
        }
    }

    fun confirmFinish() {
        if (confirmationFlow.value.pendingFinish == null) return
        confirmationFlow.value = confirmationFlow.value.copy(pendingFinish = null)
        finishWorkout()
    }

    fun dismissFinishConfirmation() {
        confirmationFlow.value = confirmationFlow.value.copy(pendingFinish = null)
    }

    fun requestCancel() {
        if (writePending()) return
        confirmationFlow.value = confirmationFlow.value.copy(isConfirmingDiscard = true)
    }

    fun dismissCancelConfirmation() {
        confirmationFlow.value = confirmationFlow.value.copy(isConfirmingDiscard = false)
    }

    fun finishWorkout() {
        if (writePending()) return
        val currentState = uiState.value as? ActiveWorkoutUiState.Active ?: return
        confirmationFlow.update { it.copy(ending = true) }
        viewModelScope.launch {
            try {
                val elapsedMinutes = elapsedWorkoutMinutes(
                    startedAtTimestamp = currentState.session.startedAtTimestamp,
                    nowTimestamp = nowMillis()
                )
                // Its return describes the completion transaction. The observed read stays
                // authoritative if deletion/restore replaces history before this call resumes.
                workoutRepository.completeWorkout(sessionId, elapsedMinutes)
                restTimerCoordinator.cancelForSession(sessionId)
                restNotificationBridge.stop()
                holdTimer.reset()
                publishHoldTimer()
            } catch (e: CancellationException) {
                confirmationFlow.update { it.copy(ending = false) }
                throw e
            } catch (e: wallcrawl.elopenmike.com.core.model.ProgramException) {
                confirmationFlow.update { it.copy(ending = false) }
                if (e.failure == wallcrawl.elopenmike.com.core.model.ProgramFailure.UNSUPPORTED_POLICY) {
                    programFinishUnsupportedFlow.value = true
                    setUpdateErrorFlow.value = R.string.program_finish_unsupported
                } else setUpdateErrorFlow.value = R.string.workout_finish_error
            } catch (e: Exception) {
                confirmationFlow.update { it.copy(ending = false) }
                errorFlow.value = R.string.workout_finish_error
            }
        }
    }

    fun confirmCancel(onCancelled: () -> Unit) {
        if (!confirmationFlow.value.isConfirmingDiscard) return
        confirmationFlow.value = confirmationFlow.value.copy(isConfirmingDiscard = false)
        cancelWorkout(onCancelled)
    }

    fun cancelWorkout(onCancelled: () -> Unit) {
        if (writePending() || uiState.value !is ActiveWorkoutUiState.Active) return
        confirmationFlow.update { it.copy(ending = true) }
        viewModelScope.launch {
            try {
                workoutRepository.cancelWorkout(sessionId)
                restTimerCoordinator.cancelForSession(sessionId)
                restNotificationBridge.stop()
                holdTimer.reset()
                publishHoldTimer()
                onCancelled()
            } catch (e: CancellationException) {
                confirmationFlow.update { it.copy(ending = false) }
                throw e
            } catch (e: Exception) {
                confirmationFlow.update { it.copy(ending = false) }
                errorFlow.value = R.string.workout_cancel_error
            }
        }
    }

    fun openSwapSheet() {
        val active = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val current = active.currentExercise ?: return
        if (writePending()) return
        loadSwapCandidates(current.id, current.exerciseId)
    }

    fun reloadSwapCandidates() {
        val currentSheet = liveEditFlow.value.swapSheet
        val (workoutExerciseId, sourceExerciseId) = when (currentSheet) {
            is SwapSheetUiState.Ready -> currentSheet.workoutExerciseId to currentSheet.sourceExerciseId
            is SwapSheetUiState.Empty -> currentSheet.workoutExerciseId to currentSheet.sourceExerciseId
            is SwapSheetUiState.Conflict -> currentSheet.workoutExerciseId to currentSheet.sourceExerciseId
            is SwapSheetUiState.StaleSession -> currentSheet.workoutExerciseId to currentSheet.sourceExerciseId
            is SwapSheetUiState.PersistenceError -> currentSheet.workoutExerciseId to currentSheet.sourceExerciseId
            is SwapSheetUiState.Loading, is SwapSheetUiState.Applying, SwapSheetUiState.Closed -> return
        }
        val active = uiState.value as? ActiveWorkoutUiState.Active
        val exercise = active?.session?.exercises?.firstOrNull { it.id == workoutExerciseId }
            ?: active?.currentExercise
        loadSwapCandidates(exercise?.id ?: workoutExerciseId, exercise?.exerciseId ?: sourceExerciseId)
    }

    private fun loadSwapCandidates(workoutExerciseId: String, sourceExerciseId: String) {
        swapLoadJob?.cancel()
        liveEditFlow.update {
            it.copy(swapSheet = SwapSheetUiState.Loading(workoutExerciseId, sourceExerciseId))
        }
        swapLoadJob = viewModelScope.launch {
            val nextState = try {
                when (val result = workoutRepository.loadSubstitutionCandidates(sessionId, workoutExerciseId)) {
                    is SubstitutionCandidatesResult.Ready -> SwapSheetUiState.Ready(
                        workoutExerciseId = result.sourceWorkoutExerciseId,
                        sourceExerciseId = result.sourceExerciseId,
                        openSetIds = result.openSetIds,
                        preservedResolvedSetCount = result.preservedResolvedSetCount,
                        expectedProfileRevision = result.expectedProfileRevision,
                        candidates = result.candidates
                    )
                    is SubstitutionCandidatesResult.Empty -> SwapSheetUiState.Empty(
                        workoutExerciseId = workoutExerciseId,
                        sourceExerciseId = sourceExerciseId,
                        reason = result.reason
                    )
                    is SubstitutionCandidatesResult.Conflict -> SwapSheetUiState.Conflict(
                        workoutExerciseId = workoutExerciseId,
                        sourceExerciseId = sourceExerciseId,
                        reasons = result.reasons
                    )
                    is SubstitutionCandidatesResult.StaleSession -> SwapSheetUiState.StaleSession(
                        workoutExerciseId = workoutExerciseId,
                        sourceExerciseId = sourceExerciseId,
                        reason = result.reason
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                SwapSheetUiState.Conflict(
                    workoutExerciseId = workoutExerciseId,
                    sourceExerciseId = sourceExerciseId,
                    reasons = listOf(SubstitutionConflictReason.VALIDATION_FAILED)
                )
            }
            liveEditFlow.update { it.copy(swapSheet = nextState) }
        }
    }

    fun applySubstitution(candidate: SubstitutionCandidate) {
        if (writePending()) return
        val ready = when (val sheet = liveEditFlow.value.swapSheet) {
            is SwapSheetUiState.Ready -> sheet
            is SwapSheetUiState.PersistenceError -> SwapSheetUiState.Ready(
                workoutExerciseId = sheet.workoutExerciseId,
                sourceExerciseId = sheet.sourceExerciseId,
                openSetIds = sheet.openSetIds,
                preservedResolvedSetCount = sheet.preservedResolvedSetCount,
                expectedProfileRevision = sheet.expectedProfileRevision,
                candidates = sheet.candidates
            )
            else -> return
        }
        liveEditFlow.update {
            it.copy(
                saving = true,
                swapSheet = SwapSheetUiState.Applying(
                    workoutExerciseId = ready.workoutExerciseId,
                    sourceExerciseId = ready.sourceExerciseId,
                    selectedExerciseId = candidate.exercise.id
                )
            )
        }
        viewModelScope.launch {
            try {
                val result = workoutRepository.substituteExercise(
                    sessionId = sessionId,
                    workoutExerciseId = ready.workoutExerciseId,
                    expectedOpenSetIds = ready.openSetIds,
                    expectedProfileRevision = ready.expectedProfileRevision,
                    candidateExerciseId = candidate.exercise.id
                )
                requestedExerciseId = null
                savedStateHandle["exerciseIndex"] = result.activeExerciseIndex
                setUpdateErrorFlow.value = null
                liveEditFlow.update { it.copy(saving = false, swapSheet = SwapSheetUiState.Closed) }
            } catch (cancelled: CancellationException) {
                liveEditFlow.update { it.copy(saving = false) }
                throw cancelled
            } catch (error: LiveWorkoutEditException) {
                val failureSheet = when (error.failure) {
                    LiveWorkoutEditFailure.STALE_SESSION -> SwapSheetUiState.StaleSession(
                        workoutExerciseId = ready.workoutExerciseId,
                        sourceExerciseId = ready.sourceExerciseId,
                        reason = SubstitutionStaleReason.PROFILE_OR_SESSION_CHANGED
                    )
                    LiveWorkoutEditFailure.CONFLICT,
                    LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION,
                    LiveWorkoutEditFailure.LIMIT_REACHED -> SwapSheetUiState.Conflict(
                        workoutExerciseId = ready.workoutExerciseId,
                        sourceExerciseId = ready.sourceExerciseId,
                        reasons = listOf(SubstitutionConflictReason.VALIDATION_FAILED)
                    )
                }
                liveEditFlow.update { it.copy(saving = false, swapSheet = failureSheet) }
            } catch (_: Exception) {
                liveEditFlow.update {
                    it.copy(
                        saving = false,
                        swapSheet = SwapSheetUiState.PersistenceError(
                            workoutExerciseId = ready.workoutExerciseId,
                            sourceExerciseId = ready.sourceExerciseId,
                            openSetIds = ready.openSetIds,
                            preservedResolvedSetCount = ready.preservedResolvedSetCount,
                            expectedProfileRevision = ready.expectedProfileRevision,
                            candidates = ready.candidates,
                            failedCandidateExerciseId = candidate.exercise.id
                        )
                    )
                }
            }
        }
    }

    fun retryFailedSubstitution() {
        val failed = liveEditFlow.value.swapSheet as? SwapSheetUiState.PersistenceError ?: return
        val candidate = failed.candidates.firstOrNull { it.exercise.id == failed.failedCandidateExerciseId }
            ?: return reloadSwapCandidates()
        applySubstitution(candidate)
    }

    fun dismissSwapSheet() {
        if (liveEditFlow.value.swapSheet is SwapSheetUiState.Applying) return
        swapLoadJob?.cancel()
        liveEditFlow.update { it.copy(swapSheet = SwapSheetUiState.Closed) }
    }

    fun addWorkingSet() {
        addLiveSet(warmup = false)
    }

    fun addWarmupSet() {
        addLiveSet(warmup = true)
    }

    private fun addLiveSet(warmup: Boolean) {
        val active = uiState.value as? ActiveWorkoutUiState.Active ?: return
        val current = active.currentExercise ?: return
        if (writePending() || !active.canAddSetsToCurrentExercise) return
        liveEditFlow.update { it.copy(saving = true) }
        setUpdateErrorFlow.value = null
        viewModelScope.launch {
            try {
                val result = if (warmup) {
                    workoutRepository.addWarmupSet(sessionId, current.id)
                } else {
                    workoutRepository.addWorkingSet(sessionId, current.id)
                }
                liveEditFlow.update { it.copy(saving = false, pendingSelectedSetId = result.addedSetId) }
            } catch (cancelled: CancellationException) {
                liveEditFlow.update { it.copy(saving = false) }
                throw cancelled
            } catch (error: LiveWorkoutEditException) {
                setUpdateErrorFlow.value = when (error.failure) {
                    LiveWorkoutEditFailure.LIMIT_REACHED -> R.string.live_edit_error_limit
                    LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION -> R.string.live_edit_error_unsupported
                    LiveWorkoutEditFailure.STALE_SESSION,
                    LiveWorkoutEditFailure.CONFLICT -> R.string.live_edit_error_generic
                }
                liveEditFlow.update { it.copy(saving = false) }
            } catch (_: Exception) {
                setUpdateErrorFlow.value = R.string.live_edit_error_generic
                liveEditFlow.update { it.copy(saving = false) }
            }
        }
    }

    fun consumeSelectedSetRequest() {
        if (liveEditFlow.value.pendingSelectedSetId != null) {
            liveEditFlow.update { it.copy(pendingSelectedSetId = null) }
        }
    }

    fun openAddExerciseSheet() {
        val active = uiState.value as? ActiveWorkoutUiState.Active ?: return
        if (writePending() || !active.canAppendExerciseToSession) return
        val cached = exerciseSearchIndex
        if (cached != null) {
            liveEditFlow.update {
                it.copy(
                    addExerciseSheet = AddExerciseSheetUiState(
                        isOpen = true,
                        query = "",
                        selectedMuscle = null,
                        availableMuscles = availableMusclesFrom(cached),
                        results = cached.all
                    )
                )
            }
            return
        }
        liveEditFlow.update {
            it.copy(addExerciseSheet = AddExerciseSheetUiState(isOpen = true, isLoading = true))
        }
        viewModelScope.launch {
            try {
                val all = exerciseCatalog.getAllExercises().first()
                val localization = try {
                    exerciseLocalizationSource?.localization() ?: ExerciseLocalization.EMPTY
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ExerciseLocalization.EMPTY
                }
                val index = ExerciseSearchIndex(all, localization)
                exerciseSearchIndex = index
                val muscles = availableMusclesFrom(index)
                liveEditFlow.update { state ->
                    if (!state.addExerciseSheet.isOpen) state
                    else state.copy(
                        addExerciseSheet = state.addExerciseSheet.copy(
                            isLoading = false,
                            availableMuscles = muscles,
                            results = filterAddExercises(
                                index = index,
                                query = state.addExerciseSheet.query,
                                selectedMuscle = state.addExerciseSheet.selectedMuscle
                            ),
                            errorRes = null
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                liveEditFlow.update { state ->
                    state.copy(
                        addExerciseSheet = state.addExerciseSheet.copy(
                            isLoading = false,
                            errorRes = R.string.workout_catalog_error
                        )
                    )
                }
            }
        }
    }

    fun updateAddExerciseQuery(query: String) {
        val index = exerciseSearchIndex
        liveEditFlow.update { state ->
            state.copy(
                addExerciseSheet = state.addExerciseSheet.copy(
                    query = query,
                    results = index?.let {
                        filterAddExercises(it, query, state.addExerciseSheet.selectedMuscle)
                    } ?: state.addExerciseSheet.results,
                    errorRes = null
                )
            )
        }
    }

    fun selectAddExerciseMuscleFilter(muscle: String?) {
        val index = exerciseSearchIndex
        liveEditFlow.update { state ->
            state.copy(
                addExerciseSheet = state.addExerciseSheet.copy(
                    selectedMuscle = muscle,
                    results = index?.let {
                        filterAddExercises(it, state.addExerciseSheet.query, muscle)
                    } ?: state.addExerciseSheet.results,
                    errorRes = null
                )
            )
        }
    }

    private fun availableMusclesFrom(index: ExerciseSearchIndex): List<String> =
        index.all
            .flatMap { it.primaryMuscles }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

    private fun filterAddExercises(
        index: ExerciseSearchIndex,
        query: String,
        selectedMuscle: String?
    ): List<Exercise> {
        val matches = index.matching(query)
        return if (selectedMuscle == null) matches
        else matches.filter { selectedMuscle in it.primaryMuscles }
    }

    fun appendExercise(exerciseId: String) {
        val active = uiState.value as? ActiveWorkoutUiState.Active ?: return
        if (writePending() || !active.canAppendExerciseToSession) return
        liveEditFlow.update { state ->
            state.copy(
                saving = true,
                addExerciseSheet = state.addExerciseSheet.copy(isSaving = true, errorRes = null)
            )
        }
        viewModelScope.launch {
            try {
                val result = workoutRepository.appendExercise(sessionId, exerciseId)
                requestedExerciseId = null
                savedStateHandle["exerciseIndex"] = result.exerciseIndex
                setUpdateErrorFlow.value = null
                liveEditFlow.update {
                    it.copy(
                        saving = false,
                        addExerciseSheet = AddExerciseSheetUiState()
                    )
                }
            } catch (cancelled: CancellationException) {
                liveEditFlow.update {
                    it.copy(
                        saving = false,
                        addExerciseSheet = it.addExerciseSheet.copy(isSaving = false)
                    )
                }
                throw cancelled
            } catch (error: LiveWorkoutEditException) {
                val msg = when (error.failure) {
                    LiveWorkoutEditFailure.LIMIT_REACHED -> R.string.live_edit_error_limit
                    LiveWorkoutEditFailure.UNSUPPORTED_FOR_SESSION -> R.string.live_edit_error_unsupported
                    LiveWorkoutEditFailure.STALE_SESSION,
                    LiveWorkoutEditFailure.CONFLICT -> R.string.live_edit_error_generic
                }
                liveEditFlow.update { state ->
                    state.copy(
                        saving = false,
                        addExerciseSheet = state.addExerciseSheet.copy(isSaving = false, errorRes = msg)
                    )
                }
            } catch (_: Exception) {
                liveEditFlow.update { state ->
                    state.copy(
                        saving = false,
                        addExerciseSheet = state.addExerciseSheet.copy(
                            isSaving = false,
                            errorRes = R.string.live_edit_error_generic
                        )
                    )
                }
            }
        }
    }

    fun dismissAddExerciseSheet() {
        if (liveEditFlow.value.addExerciseSheet.isSaving) return
        liveEditFlow.update { it.copy(addExerciseSheet = AddExerciseSheetUiState()) }
    }

    private fun writePending() =
        confirmationFlow.value.ending ||
            writesInFlight.isNotEmpty() ||
            liveEditFlow.value.saving ||
            outcomesAwaitingObservation.isNotEmpty()

    private fun startRestFor(setId: String, exerciseDisplayName: String?, isWarmup: Boolean = false) {
        val exercise = exerciseContaining(setId) ?: return
        val restSeconds = exercise.prescription.restSeconds
        val effectiveRest = if (isWarmup) minOf(restSeconds, WARMUP_REST_SECONDS) else restSeconds
        val label = exerciseDisplayName?.takeIf(String::isNotBlank)
            ?: currentCatalogLifts.value[exercise.exerciseId]?.name.orEmpty()
        restTimerCoordinator.start(
            sessionId = sessionId,
            setId = setId,
            exerciseName = label,
            restSeconds = effectiveRest
        )
        syncRestNotification()
    }

    private fun publishHoldTimer() {
        holdTimerFlow.value = holdTimer.snapshot()
    }

    private fun dispatchHoldCues(cues: List<HoldTimerCue>) {
        if (cues.isEmpty()) return
        val prefs = timerPreferencesRepository.preferences.value
        for (cue in cues) {
            when (cue) {
                HoldTimerCue.PREP_TICK -> timerAlertFeedback.onPrepTick(prefs)
                HoldTimerCue.HOLD_START -> timerAlertFeedback.onHoldStarted(prefs)
                HoldTimerCue.SIDE_SWITCH -> timerAlertFeedback.onSideSwitch(prefs)
                HoldTimerCue.COMPLETED -> timerAlertFeedback.onHoldCompleted(prefs)
            }
        }
    }

    /**
     * The outcome this ViewModel believes a set currently has: the last one it wrote if
     * the observed session has not caught up yet, otherwise whatever is persisted.
     */
    private fun currentOutcome(setId: String): SetPerformanceInput? =
        queuedOutcomes[setId]?.first
            ?: inFlightOutcomes[setId]
            ?: outcomesAwaitingObservation[setId]
            ?: findSet(setId)?.toPerformanceInput()

    /** Drops pending outcomes the observed session now reports, so it becomes the truth again. */
    private fun forgetOutcomesObservedIn(session: WorkoutSession?) {
        if (outcomesAwaitingObservation.isEmpty()) return
        val observed = session
            ?.exercises
            ?.flatMap { it.sets }
            ?.associate { it.id to it.toPerformanceInput() }
            .orEmpty()
        outcomesAwaitingObservation.entries.removeAll { (setId, pending) ->
            observed[setId] == pending
        }
    }

    private fun currentSession(): WorkoutSession? =
        (uiState.value as? ActiveWorkoutUiState.Active)?.session ?: latestSession

    private fun findSet(setId: String): WorkoutSet? = currentSession()
        ?.exercises
        ?.firstNotNullOfOrNull { exercise -> exercise.sets.firstOrNull { it.id == setId } }

    private fun exerciseContaining(setId: String): WorkoutExercise? = currentSession()
        ?.exercises
        ?.firstOrNull { exercise -> exercise.sets.any { it.id == setId } }

    companion object {
        private const val MAX_PREVIOUS_PERFORMANCE_SESSIONS = 50
        internal const val WARMUP_REST_SECONDS = 45

        fun provideFactory(
            sessionId: String,
            workoutRepository: WorkoutRepository,
            exerciseCatalog: ExerciseCatalog,
            workoutHistoryAnalyzer: WorkoutHistoryAnalyzer,
            programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository? = null,
            userProfileRepository: UserProfileRepository,
            exerciseLocalizationSource: ExerciseLocalizationSource? = null,
            timerPreferencesRepository: WorkoutTimerPreferencesRepository = InMemoryWorkoutTimerPreferencesRepository(),
            timerAlertFeedback: TimerAlertFeedback = NoOpTimerAlertFeedback,
            restTimerCoordinator: RestTimerCoordinator = RestTimerCoordinator(ElapsedRealtimeClock.System),
            restNotificationBridge: RestTimerNotificationBridge = NoOpRestTimerNotificationBridge,
            templateRepository: WorkoutTemplateRepository? = null,
            deletedCustomExerciseLookup: (suspend (String) -> Exercise?)? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ActiveWorkoutViewModel(
                    sessionId = sessionId,
                    workoutRepository = workoutRepository,
                    exerciseCatalog = exerciseCatalog,
                    workoutHistoryAnalyzer = workoutHistoryAnalyzer,
                    programRepository = programRepository,
                    userProfileRepository = userProfileRepository,
                    exerciseLocalizationSource = exerciseLocalizationSource,
                    savedStateHandle = createSavedStateHandle(),
                    timerPreferencesRepository = timerPreferencesRepository,
                    timerAlertFeedback = timerAlertFeedback,
                    restTimerCoordinator = restTimerCoordinator,
                    restNotificationBridge = restNotificationBridge,
                    templateRepository = templateRepository,
                    deletedCustomExerciseLookup = deletedCustomExerciseLookup
                )
            }
        }
    }

    private suspend fun olderWorkingSets(
        active: WorkoutSession?, recent: List<WorkoutSession>
    ): Map<String, CompletedExercisePerformance> {
        if (active == null || active.startedAtTimestamp <= 0) return emptyMap()
        val missing = active.exercises.filter { exercise ->
            exercise.prescription.exerciseType == ExerciseType.WEIGHT_REPS && exercise.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                !exercise.isLegacyMobility && workoutHistoryAnalyzer.latestCompletedExercisePerformance(recent, exercise.exerciseId) == null
        }.map { it.exerciseId }.distinct()
        return if (missing.isEmpty()) emptyMap() else workoutRepository.getLatestWorkingSets(missing, active.startedAtTimestamp - 1)
    }

    private data class SessionHistory(
        val session: WorkoutSession?,
        val completedSessions: List<WorkoutSession>,
        val summary: WorkoutSummary? = null,
        val olderWorkingSets: Map<String, CompletedExercisePerformance> = emptyMap(),
        val oldestUnexaminedSession: Long? = null,
        val isLoading: Boolean = false,
        @StringRes val readError: Int? = null
    )

    private data class ConfirmationState(
        val saving: Boolean = false,
        val ending: Boolean = false,
        val pendingFinish: FinishDecision.ConfirmIncomplete? = null,
        val isConfirmingDiscard: Boolean = false,
        val pendingExclusions: List<String> = emptyList(),
        val exclusionSaving: Boolean = false,
        val exclusionSaveFailed: Boolean = false
    ) {
        val painExclusionOffer: PainExclusionOffer?
            get() = pendingExclusions.firstOrNull()?.let { PainExclusionOffer(it, exclusionSaving, exclusionSaveFailed) }

        fun withoutFirstExclusion() = copy(
            pendingExclusions = pendingExclusions.drop(1), exclusionSaving = false, exclusionSaveFailed = false
        )
    }

    private data class LiveEditState(
        val saving: Boolean = false,
        val swapSheet: SwapSheetUiState = SwapSheetUiState.Closed,
        val addExerciseSheet: AddExerciseSheetUiState = AddExerciseSheetUiState(),
        val pendingSelectedSetId: String? = null
    )

    private data class TimerScreenState(
        val restTimer: RestTimerUiState,
        val holdTimer: HoldTimerUiState,
        val preferences: WorkoutTimerPreferences
    )

    private data class ScreenState(
        @StringRes val error: Int?,
        @StringRes val setUpdateError: Int?,
        val restTimer: RestTimerUiState,
        val holdTimer: HoldTimerUiState,
        val timerPreferences: WorkoutTimerPreferences,
        val confirmations: ConfirmationState,
        val programFinishUnsupported: Boolean,
        val liveEdit: LiveEditState = LiveEditState()
    )

    private data class AuxiliaryUiState(
        val quickFeedbackSetId: String?,
        val dumbbellRack: DumbbellRack?,
        val isSavingNote: Boolean,
        val saveRoutineState: SaveRoutineState,
        val showPersonalize: Boolean
    )

}

/**
 * The values already recorded for a set, as an input that re-states the same outcome.
 *
 * Feedback edits build on this so that answering "felt manageable" or adding an RPE never
 * silently rewrites the performance values or the completion timestamp.
 */
internal fun WorkoutSet.toPerformanceInput(): SetPerformanceInput = SetPerformanceInput(
    reps = completedReps,
    weight = completedWeight,
    assistanceWeight = completedAssistanceWeight,
    durationSeconds = completedDurationSeconds,
    distanceMeters = completedDistanceMeters,
    rpe = rpe,
    rir = rir,
    feltManageable = feltManageable,
    completedAtTimestamp = completedAtTimestamp,
    stoppedAtTimestamp = stoppedAtTimestamp,
    stopReason = stopReason,
    isCompleted = isCompleted
)

/** The same outcome with new type-specific values. */
internal fun SetPerformanceInput.withValues(values: SetValuesDraft): SetPerformanceInput = copy(
    reps = values.reps,
    weight = values.weight,
    assistanceWeight = values.assistanceWeight,
    durationSeconds = values.durationSeconds,
    distanceMeters = values.distanceMeters
)

internal fun elapsedWorkoutMinutes(
    startedAtTimestamp: Long,
    nowTimestamp: Long
): Int {
    val elapsedMillis = if (startedAtTimestamp < 0 || nowTimestamp <= startedAtTimestamp) {
        0L
    } else {
        nowTimestamp - startedAtTimestamp
    }
    return (elapsedMillis / 60_000L)
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
        .coerceAtLeast(1)
}
