package wallcrawl.elopenmike.com.feature.today

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import wallcrawl.elopenmike.com.core.model.ConditionStartRefused
import wallcrawl.elopenmike.com.core.model.ConditionViolation
import wallcrawl.elopenmike.com.core.model.ConditionPlanningResult
import wallcrawl.elopenmike.com.core.model.WorkoutPlanningIntent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.ZoneId
import wallcrawl.elopenmike.com.core.ai.ProgramValidationResult
import wallcrawl.elopenmike.com.core.ai.ProgramValidator
import wallcrawl.elopenmike.com.core.ai.ProgramViolation
import wallcrawl.elopenmike.com.core.ai.ProgramViolationCode
import wallcrawl.elopenmike.com.core.ai.RecommendationContextIdentity
import wallcrawl.elopenmike.com.core.ai.RecommendationSnapshot
import wallcrawl.elopenmike.com.core.ai.TrainingPolicyNoGuidanceReason
import wallcrawl.elopenmike.com.core.ai.TrainingPolicyResult
import wallcrawl.elopenmike.com.core.ai.TrainingPolicyResultException
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.ai.WorkoutPlanner
import wallcrawl.elopenmike.com.core.ai.WorkoutPlanningFailure
import wallcrawl.elopenmike.com.core.ai.WorkoutValidationException
import wallcrawl.elopenmike.com.core.ai.fillableWorkoutSplits
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.DeloadRepository
import wallcrawl.elopenmike.com.core.model.DeloadPreferences
import wallcrawl.elopenmike.com.core.model.DeloadAction
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.ai.DeloadOfferPolicy
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.AutomaticEligibilityFailure
import wallcrawl.elopenmike.com.core.model.RoutineBuilder
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.feature.personalize.shouldShowTodayCard
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val workoutRepository: WorkoutRepository,
    private val workoutGenerationContextBuilder: WorkoutGenerationContextBuilder,
    private val workoutPlanner: WorkoutPlanner,
    private val programValidator: ProgramValidator,
    private val nowTimestamp: () -> Long = System::currentTimeMillis,
    clock: Flow<Long> = minuteClock(nowTimestamp),
    zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val deloadRepository: DeloadRepository? = null,
    private val programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository? = null,
    private val savedStateHandle: androidx.lifecycle.SavedStateHandle = androidx.lifecycle.SavedStateHandle(),
    /** Disk copy of the Today keys, so a relaunch shows the same plan instead of a new one. */
    private val prefs: SharedPreferences? = null,
    /** Device setting: when the personalize card was dismissed. Not profile data, never exported. */
    private val personalizePrefs: SharedPreferences? = null,
    private val templateRepository: WorkoutTemplateRepository? = null
) : ViewModel() {

    private val saveRoutineFlow = MutableStateFlow<SaveRoutineState>(SaveRoutineState.Idle)
    val saveRoutineState: StateFlow<SaveRoutineState> = saveRoutineFlow.asStateFlow()

    val pendingConditions = workoutRepository.observePendingConditionReassessments(UserProfile.DEFAULT_PROFILE_ID)
        .map { wallcrawl.elopenmike.com.core.ui.ConditionUiState(pending = it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(wallcrawl.elopenmike.com.core.ui.ConditionUiState(pendingFailed = true))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), wallcrawl.elopenmike.com.core.ui.ConditionUiState())

    init {
        prefs?.all?.forEach { (key, value) ->
            if (key.startsWith("today.") && !savedStateHandle.contains(key)) savedStateHandle[key] = value
        }
    }

    private fun remember(key: String, value: Any) {
        savedStateHandle[key] = value
        prefs?.edit()?.apply {
            when (value) {
                is Int -> putInt(key, value)
                is String -> putString(key, value)
            }
        }?.apply()
    }

    private val selectedIntentFlow = MutableStateFlow(
        savedStateHandle.get<String>("today.intent")?.let { name -> WorkoutPlanningIntent.entries.firstOrNull { it.name == name } }
            ?: WorkoutPlanningIntent.ORDINARY)
    val planningIntent: StateFlow<WorkoutPlanningIntent> = selectedIntentFlow
    private val sessionOverridesFlow = MutableStateFlow(restoreSessionOverrides(savedStateHandle))
    val sessionOverrides: StateFlow<TodaySessionOverrides> = sessionOverridesFlow
    private val fillableSplitsFlow = MutableStateFlow<List<WorkoutSplit>>(emptyList())
    private val isSwitchingEquipmentProfileFlow = MutableStateFlow(false)
    private val equipmentProfileErrorFlow = MutableStateFlow<TodayError?>(null)
    private var selectionRevision = 0L
    private var programObserverJob: Job? = null
    private val programObservationFailed = MutableStateFlow(false)
    /**
     * The workout, validation evidence, and source unit currently on screen.
     *
     * Publish and capture these together: a profile update may arrive while generation is
     * suspended, and a completed generation may arrive while start revalidation is suspended.
     * Neither can pair one plan's values with another plan's unit or context identity.
     *
     * A rejected regeneration deliberately leaves the previous value in place, because the
     * plan it belongs to is still the one on screen.
     */
    private val recommendationFlow = MutableStateFlow<PublishedRecommendation?>(null)
    private var lastSettledContextIdentity: String? = null
    private var observedSchedulingEvidence: TrainingFrequencyRecencyEvidence? = null
    private val isRegeneratingFlow = MutableStateFlow(false)
    private val conditionRefusalFlow = MutableStateFlow<ConditionStartRefused?>(null)
    private val errorFlow = MutableStateFlow<TodayError?>(null)
    private val schedulingObservationFailed = MutableStateFlow(false)
    private val deloadObservationFailed = MutableStateFlow(false)
    private val isSavingDeloadFlow = MutableStateFlow(false)
    private val isStartingFlow = MutableStateFlow(false)
    private val deloadDecisionErrorFlow = MutableStateFlow<TodayError?>(null)
    private val visibleErrorFlow = combine(errorFlow, schedulingObservationFailed, deloadObservationFailed, programObservationFailed, conditionRefusalFlow) { error, failed, deloadFailed, programFailed, refusal ->
        when {
            deloadFailed -> TodayError.DELOAD_READ_FAILED
            programFailed -> TodayError.PROGRAM_UNAVAILABLE
            failed -> TodayError.RECOMMENDATION_OUT_OF_DATE
            else -> error
        } to refusal
    }
    private var schedulingObserverJob: Job? = null
    private var deloadObserverJob: Job? = null
    private val deloadPreferencesFlow = MutableStateFlow<DeloadPreferences?>(null)
    private val deloadControlFlow = combine(
        deloadPreferencesFlow, isSavingDeloadFlow, deloadDecisionErrorFlow
    ) { preferences, saving, error -> Triple(preferences, saving, error) }
    private val overrideControlFlow = combine(
        sessionOverridesFlow,
        fillableSplitsFlow,
        isSwitchingEquipmentProfileFlow,
        equipmentProfileErrorFlow
    ) { overrides, fillable, switching, switchError ->
        TodayOverrideControlState(overrides, fillable, switching, switchError)
    }
    private val isBusyFlow = combine(
        isRegeneratingFlow, isSavingDeloadFlow, isStartingFlow, isSwitchingEquipmentProfileFlow
    ) { generating, saving, starting, switching ->
        generating || saving || starting || switching
    }
    private var isTodayVisible = false
    private var generationJob: Job? = null
    private var pendingExplicitGenerations = 0
    private var hasPendingFreshnessCheck = false

    private val sharedClock = clock.shareIn(
        viewModelScope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), replay = 1
    )
    private val completedThisWeekFlow = sharedClock
        .map { TrainingWeek.containing(Instant.ofEpochMilli(it), zoneId()) }
        .distinctUntilChanged()
        .flatMapLatest { week ->
            workoutRepository.observeCompletedWorkoutCountInRange(
                startTimestamp = week.startEpochMillis,
                endTimestampExclusive = week.endEpochMillisExclusive
            )
        }

    private val personalizeDismissedAt = MutableStateFlow(
        personalizePrefs?.takeIf { it.contains(PERSONALIZE_DISMISSED_KEY) }?.getLong(PERSONALIZE_DISMISSED_KEY, 0L)
    )

    fun dismissPersonalizeCard() {
        val now = nowTimestamp()
        personalizePrefs?.edit()?.putLong(PERSONALIZE_DISMISSED_KEY, now)?.apply()
        personalizeDismissedAt.value = now
    }

    private val sourceStateFlow = combine(
        userProfileRepository.getUserProfile(),
        workoutRepository.observeActiveSession(),
        completedThisWeekFlow,
        workoutRepository.observeCompletedWorkoutCount(),
        personalizeDismissedAt
    ) { profile, activeSession, completedThisWeek, completedTotal, dismissedAt ->
        TodaySourceState(
            userProfile = profile,
            activeSession = activeSession,
            completedThisWeek = completedThisWeek,
            showPersonalizeCard = shouldShowTodayCard(
                profile.personalizationCompleted, completedTotal, dismissedAt, nowTimestamp()
            )
        )
    }

    val uiState: StateFlow<TodayUiState> = combine(
        combine(sourceStateFlow, overrideControlFlow) { source, overrides -> source to overrides },
        recommendationFlow,
        isBusyFlow,
        visibleErrorFlow,
        deloadControlFlow
    ) { (sourceState, overrideControl), recommendation, isRegenerating, errors, deloadControl ->
        val (planningError, conditionRefusal) = errors
        val error = if (sourceState.userProfile.unresolvedTrainingConstraintsRaw != null) TodayError.UNREADABLE_RESTRICTIONS else planningError
        val (preferences, saving, decisionError) = deloadControl
        val deload = preferences?.takeIf {
            sourceState.userProfile.onboardingCompleted && sourceState.activeSession == null
        }?.let {
            TodayDeloadState(
                profileRevision = sourceState.userProfile.revision,
                preferences = it,
                offer = DeloadOfferPolicy.offer(sourceState.userProfile, it),
                acceptedChoice = DeloadOfferPolicy.accepted(it),
                isSaving = saving || isStartingFlow.value,
                error = decisionError
            )
        }
        if (error != null) {
            TodayUiState.Error(
                error = error,
                activeSession = sourceState.activeSession,
                deload = deload,
                conditionRefusal = conditionRefusal,
                isBusy = isRegenerating,
                userProfile = sourceState.userProfile,
                sessionOverrides = overrideControl.overrides,
                fillableSplits = overrideControl.fillableSplits,
                equipmentProfileError = overrideControl.equipmentProfileError
            )
        } else if (recommendation == null) {
            sourceState.activeSession?.let { TodayUiState.Preparing(it) } ?: TodayUiState.Loading
        } else {
            TodayUiState.Success(
                userProfile = sourceState.userProfile,
                suggestedWorkout = recommendation.workout,
                activeSession = sourceState.activeSession,
                isRegenerating = isRegenerating,
                completedThisWeek = sourceState.completedThisWeek,
                deload = deload,
                prescriptionUnit = recommendation.prescriptionUnit,
                planningIntent = recommendation.intent,
                programSession = recommendation.snapshot.programSession,
                conditionContext = recommendation.snapshot.conditionContext,
                isStarting = isStartingFlow.value,
                showPersonalizeCard = sourceState.showPersonalizeCard,
                showStarterSafetyLine = !sourceState.userProfile.personalizationCompleted,
                sessionOverrides = overrideControl.overrides,
                appliedOverrides = recommendation.overrides,
                fillableSplits = overrideControl.fillableSplits,
                isSwitchingEquipmentProfile = overrideControl.isSwitchingEquipmentProfile,
                equipmentProfileError = overrideControl.equipmentProfileError
            )
        }
    }.onStart {
        isTodayVisible = true
        refreshRecommendation()
    }.onCompletion {
        isTodayVisible = false
        schedulingObserverJob?.cancel()
        schedulingObserverJob = null
        deloadObserverJob?.cancel()
        deloadObserverJob = null
        programObserverJob?.cancel()
        programObserverJob = null
        observedSchedulingEvidence = null
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0),
        initialValue = TodayUiState.Loading
    )

    init {
        viewModelScope.launch {
            userProfileRepository.getUserProfile()
                .distinctUntilChanged()
                .drop(1)
                .collect { requestWorkoutGeneration(isRegeneration = true) }
        }
        viewModelScope.launch {
            // Finishing a workout advances the split. This screen outlives the trip to the
            // workout and back, so without this the card still offers the day just finished.
            workoutRepository.observeCompletedWorkoutCount()
                .distinctUntilChanged()
                .drop(1)
                .collect { requestWorkoutGeneration(isRegeneration = true) }
        }
        requestWorkoutGeneration(isRegeneration = false, explicit = true)
    }

    fun selectPlanningIntent(intent: WorkoutPlanningIntent) {
        if (isStartingFlow.value || selectedIntentFlow.value == intent) return
        selectedIntentFlow.value = intent
        remember("today.intent", intent.name)
        selectionRevision++
        lastSettledContextIdentity = null
        conditionRefusalFlow.value = null
        errorFlow.value = null
        requestWorkoutGeneration(isRegeneration = true)
    }

    /** Applies ephemeral one-session overrides without modifying the saved [UserProfile]. */
    fun applySessionOverrides(overrides: TodaySessionOverrides) {
        if (isStartingFlow.value || sessionOverridesFlow.value == overrides) return
        sessionOverridesFlow.value = overrides
        saveSessionOverrides(savedStateHandle, overrides)
        selectionRevision++
        lastSettledContextIdentity = null
        conditionRefusalFlow.value = null
        errorFlow.value = null
        requestWorkoutGeneration(isRegeneration = true)
    }

    /** 1-tap reset of all ephemeral overrides back to profile defaults. */
    fun resetSessionOverrides() {
        applySessionOverrides(TodaySessionOverrides.NONE)
    }

    /** Switches the active named equipment profile (equipment + dumbbell rack) right from Train. */
    fun selectEquipmentProfile(profileId: String) {
        if (isStartingFlow.value || isSwitchingEquipmentProfileFlow.value) return
        val hasActiveWorkout = when (val current = uiState.value) {
            is TodayUiState.Success -> current.activeSession != null
            is TodayUiState.Preparing -> true
            is TodayUiState.Error -> current.activeSession != null
            TodayUiState.Loading -> false
        }
        if (hasActiveWorkout) return
        isSwitchingEquipmentProfileFlow.value = true
        equipmentProfileErrorFlow.value = null
        viewModelScope.launch {
            try {
                userProfileRepository.selectEquipmentProfile(profileId)
                selectionRevision++
                lastSettledContextIdentity = null
                conditionRefusalFlow.value = null
                errorFlow.value = null
                requestWorkoutGeneration(isRegeneration = true)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                equipmentProfileErrorFlow.value = TodayError.EQUIPMENT_PROFILE_SWITCH_FAILED
            } finally {
                isSwitchingEquipmentProfileFlow.value = false
            }
        }
    }

    private fun ensureProgramObservation() {
        val repository = programRepository ?: return
        if (!isTodayVisible || (programObserverJob?.isActive == true && !programObservationFailed.value)) return
        programObserverJob?.cancel()
        programObserverJob = viewModelScope.launch {
            repository.observeHeader().distinctUntilChanged().catch { error ->
                if (error is CancellationException) throw error
                if (!wallcrawl.elopenmike.com.feature.program.isExpectedProgramReadFailure(error)) throw error
                programObservationFailed.value = true
            }.collect {
                programObservationFailed.value = false
                requestWorkoutGeneration(isRegeneration = true)
            }
        }
    }

    fun regenerateWorkout() {
        if (selectedIntentFlow.value == WorkoutPlanningIntent.PROGRAM) {
            val variation = savedStateHandle.get<Int>("today.program.variation") ?: 0
            if (variation < Int.MAX_VALUE) remember("today.program.variation", variation + 1)
        }
        ensureProgramObservation()
        ensureSchedulingObservation()
        ensureDeloadObservation()
        requestWorkoutGeneration(isRegeneration = true, explicit = true)
    }

    /** Resume/clock-change check: never leave a stale-looking card until the user starts it. */
    fun refreshRecommendation() {
        ensureProgramObservation()
        ensureSchedulingObservation()
        ensureDeloadObservation()
        requestWorkoutGeneration(isRegeneration = true)
    }

    private fun ensureDeloadObservation() {
        val repository = deloadRepository ?: return
        if (!isTodayVisible || (deloadObserverJob?.isActive == true && !deloadObservationFailed.value)) return
        deloadObserverJob?.cancel()
        deloadObserverJob = viewModelScope.launch {
            repository.observe().distinctUntilChanged().catch { error ->
                if (error is CancellationException) throw error
                deloadObservationFailed.value = true
                deloadPreferencesFlow.value = null
            }.collect {
                deloadObservationFailed.value = false
                deloadPreferencesFlow.value = it
                requestWorkoutGeneration(isRegeneration = true)
            }
        }
    }

    fun decideDeload(action: DeloadAction) {
        val repository = deloadRepository ?: return
        if (isSavingDeloadFlow.value || isStartingFlow.value || deloadObservationFailed.value) return
        val state = when (val current = uiState.value) {
            is TodayUiState.Success -> current.deload.takeIf { current.activeSession == null }
            is TodayUiState.Error -> current.deload.takeIf { current.activeSession == null }
            TodayUiState.Loading, is TodayUiState.Preparing -> null
        } ?: return
        val offerId = when (action) {
            DeloadAction.REQUEST -> null
            DeloadAction.CANCEL -> state.acceptedChoice?.offer?.id ?: return
            else -> state.offer?.id ?: return
        }
        // Set before launching: a tap on Start in the same frame must not race this write.
        isSavingDeloadFlow.value = true
        deloadDecisionErrorFlow.value = null
        viewModelScope.launch {
            try {
                repository.decide(action, state.profileRevision, state.preferences.revision, offerId)
                requestWorkoutGeneration(isRegeneration = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                deloadDecisionErrorFlow.value = TodayError.DELOAD_WRITE_FAILED
            } finally {
                isSavingDeloadFlow.value = false
            }
        }
    }

    private fun ensureSchedulingObservation() {
        if (!isTodayVisible || (schedulingObserverJob?.isActive == true && !schedulingObservationFailed.value)) return
        schedulingObserverJob?.cancel()
        schedulingObserverJob = viewModelScope.launch {
            workoutGenerationContextBuilder.observeSchedulingEvidence(sharedClock)
                .catch { error ->
                    if (error is CancellationException) throw error
                    schedulingObservationFailed.value = true
                }
                .collect { evidence ->
                    // Only a successful subscription read clears an observation failure.
                    // A one-shot generation is not proof that live freshness reconnected.
                    schedulingObservationFailed.value = false
                    observedSchedulingEvidence = evidence
                    // Equal scheduling dates need not mean equal capability/load/rest/dose.
                    // The full consumed-context identity coalesces redundant history reads.
                    requestWorkoutGeneration(isRegeneration = true)
                }
        }
    }

    private fun requestWorkoutGeneration(isRegeneration: Boolean, explicit: Boolean = false) {
        if (explicit) pendingExplicitGenerations++ else hasPendingFreshnessCheck = true
        if (generationJob?.isActive == true) {
            return
        }

        generationJob = viewModelScope.launch {
            var currentRequestIsRegeneration = isRegeneration
            while (pendingExplicitGenerations > 0 || hasPendingFreshnessCheck) {
                val forceGeneration = pendingExplicitGenerations > 0
                if (forceGeneration) pendingExplicitGenerations--
                hasPendingFreshnessCheck = false
                isRegeneratingFlow.value = currentRequestIsRegeneration
                val processingSelectionRevision = selectionRevision
                try {
                    generateValidatedWorkout(currentRequestIsRegeneration, forceGeneration)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (processingSelectionRevision == selectionRevision) {
                        conditionRefusalFlow.value = (e as? ConditionStartRefused)
                            ?: (e as? WorkoutValidationException)?.conditionReasons?.takeIf { it.isNotEmpty() }?.let(::ConditionStartRefused)
                        errorFlow.value = userFacingError(e, currentRequestIsRegeneration)
                    } else hasPendingFreshnessCheck = true
                } finally {
                    isRegeneratingFlow.value = false
                }
                currentRequestIsRegeneration = true
            }
        }
    }

    /**
     * Generates a recommendation and validates the whole proposal before anything is shown.
     *
     * One deterministic repair pass is permitted here and only here. Nothing reaches the
     * screen or the database until whole-program validation has accepted the complete plan
     * against the exact context that produced it.
     */
    private suspend fun generateValidatedWorkout(isRegeneration: Boolean, forceGeneration: Boolean) {
        val observedBeforeBuild = observedSchedulingEvidence
        val deloadBeforeBuild = deloadPreferencesFlow.value
        val intent = selectedIntentFlow.value
        val requestedOverrides = sessionOverridesFlow.value
        val requestedSelectionRevision = selectionRevision
        fun buildFor(overrides: TodaySessionOverrides): suspend () -> wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext = {
            workoutGenerationContextBuilder.build(
                intent,
                if (intent == WorkoutPlanningIntent.PROGRAM)
                    savedStateHandle.get<Int>("today.program.variation")?.coerceAtLeast(0) ?: 0 else null,
                overrides
            ).let { current ->
                if (intent == WorkoutPlanningIntent.PROGRAM) {
                    val input = requireNotNull(current.programInput)
                    val positionKey = "${input.enrollment.programId}:${input.position.slotOrdinal}"
                    if (savedStateHandle.get<String>("today.program.position") != positionKey) {
                        remember("today.program.position", positionKey)
                        remember("today.program.variation", 0)
                        current.copy(regenerationIndex = 0)
                    } else current
                } else
                // Freshness rebuilds the displayed variant; only an explicit variation request
                // advances to the next variant. Completed history already advances the split.
                run {
                    // The first load is also forced; it restores the saved variant rather than advancing.
                    val displayed = recommendationFlow.value?.workout?.generationIndex
                    if (forceGeneration && displayed != null) current.copy(regenerationIndex = displayed.takeIf { it < Int.MAX_VALUE }?.plus(1))
                    else current.copy(regenerationIndex = displayed ?: savedStateHandle.get<Int>("today.generation"))
                }
            }
        }
        var context = buildFor(requestedOverrides)()
        if (requestedSelectionRevision != selectionRevision) {
            hasPendingFreshnessCheck = true
            return
        }
        val fillable = fillableWorkoutSplits(context)
        fillableSplitsFlow.value = fillable
        // If equipment/profile changes made an ephemeral split override unfillable, fall back
        // to automatic split selection rather than stranding the user on an error card.
        if (requestedOverrides.targetSplit != null && fillable.isNotEmpty() && requestedOverrides.targetSplit !in fillable) {
            val reconciled = requestedOverrides.copy(targetSplit = null)
            sessionOverridesFlow.value = reconciled
            saveSessionOverrides(savedStateHandle, reconciled)
            context = buildFor(reconciled)()
            if (requestedSelectionRevision != selectionRevision) {
                hasPendingFreshnessCheck = true
                return
            }
        }
        // Count/history/profile notifications can describe the context just published.
        // Only an explicit variation request may spend another ordinal for equal inputs.
        val identity = RecommendationContextIdentity.of(context)
        if (!forceGeneration && (identity == recommendationFlow.value?.snapshot?.contextIdentity ||
            identity == lastSettledContextIdentity)) return
        val result = try {
            programValidator.validate(
                workout = workoutPlanner.generateWorkout(context),
                context = context,
                allowRepair = true
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (requestedSelectionRevision == selectionRevision) lastSettledContextIdentity = identity
            throw error
        }
        if (requestedSelectionRevision != selectionRevision) {
            hasPendingFreshnessCheck = true
            return
        }
        when (result) {
            is ProgramValidationResult.Valid -> {
                // Initial Room observation can arrive after the builder's read. Do not
                // discard that notification. Teardown's null is not newer evidence.
                val latestObservation = observedSchedulingEvidence
                if (latestObservation != null && latestObservation != observedBeforeBuild &&
                    latestObservation != context.schedulingEvidence
                ) {
                    hasPendingFreshnessCheck = true
                    return
                }
                if (deloadPreferencesFlow.value?.let {
                        it != deloadBeforeBuild && it != context.deloadPreferences
                    } == true
                ) {
                    hasPendingFreshnessCheck = true
                    return
                }
                recommendationFlow.value = PublishedRecommendation(
                    result.workout, result.snapshot, context.userProfile.preferredUnit, intent, context.sessionOverrides
                )
                saveRoutineFlow.value = SaveRoutineState.Idle
                if (intent != WorkoutPlanningIntent.PROGRAM) result.workout.generationIndex?.let { remember("today.generation", it) }
                conditionRefusalFlow.value = null
                errorFlow.value = null
            }

            is ProgramValidationResult.Invalid -> {
                // Fail closed. A rejected proposal is never shown, and the previously
                // displayed workout is left alone rather than replaced by an invalid one.
                conditionRefusalFlow.value = conditionRefusal(result.violations, context.userProfile)
                errorFlow.value = validationError(result.violations, isRegeneration)
            }
        }
        // Published or failed proposals settle an identity; superseded/cancelled ones do not.
        lastSettledContextIdentity = identity
    }

    private fun conditionRefusal(violations: List<ProgramViolation>, profile: UserProfile): ConditionStartRefused? {
        val conditionIds = profile.activeConditions.map { it.conditionId }.toSet()
        val reasons = violations.mapNotNull { violation ->
            violation.detail?.takeIf { it.startsWith("CONDITION:") }?.let { detail ->
                ConditionViolation(detail.removePrefix("CONDITION:"), conditionIds, setOfNotNull(violation.exerciseId))
            }
        }
        return reasons.takeIf { it.isNotEmpty() }?.let(::ConditionStartRefused)
    }

    /**
     * Turns a whole-program rejection into a typed reason for the Today error card.
     *
     * A rejection whose every reason is an exceeded configured allowance is the one case a
     * user can act on directly, so it gets its own copy. It reports that this week's planned
     * volume is already covered under WallCrawl's configured policy — not that more training
     * would be unsafe.
     */
    private fun validationError(
        violations: List<ProgramViolation>,
        isRegeneration: Boolean
    ): TodayError = when {
        violations.isNotEmpty() &&
            violations.all { it.code == ProgramViolationCode.WEEKLY_ALLOWANCE_EXCEEDED } ->
            TodayError.WEEKLY_ALLOWANCE_REACHED

        isRegeneration -> TodayError.REGENERATION_FAILED
        else -> TodayError.FIRST_GENERATION_FAILED
    }

    /**
     * Turns a planning failure into a typed reason for the Today error card.
     *
     * Exception messages are written for logs, so they are mapped here rather than rendered:
     * the planner should not have to phrase user-facing text in any language, and "no
     * allowed candidate exercises available" is not something to show a person
     * mid-workout-planning.
     *
     * A week whose configured allowance is already spent reaches this as a refusal from the
     * prescription policy rather than as a whole-program rejection, because no prescription
     * can be written at all. It is the same configured-policy limit either way, so it gets
     * the same copy as [validationError] gives it instead of a generic failure.
     */
    private fun userFacingError(error: Exception, isRegeneration: Boolean): TodayError {
        if (error is wallcrawl.elopenmike.com.core.model.ProgramException) return when (error.failure) {
            wallcrawl.elopenmike.com.core.model.ProgramFailure.UNSUPPORTED_POLICY -> TodayError.PROGRAM_UNSUPPORTED
            wallcrawl.elopenmike.com.core.model.ProgramFailure.PROFILE_MISMATCH -> TodayError.PROGRAM_PROFILE_MISMATCH
            wallcrawl.elopenmike.com.core.model.ProgramFailure.MISSING_OR_NOT_ACTIVE -> TodayError.PROGRAM_INACTIVE
            else -> TodayError.PROGRAM_UNAVAILABLE
        }
        val exhaustedAllowance = (error as? TrainingPolicyResultException)?.result
            ?.let { it as? TrainingPolicyResult.NoGuidance }
            ?.reason == TrainingPolicyNoGuidanceReason.WEEKLY_DIRECT_PRIMARY_ALLOWANCE_EXHAUSTED
        if (exhaustedAllowance) return TodayError.WEEKLY_ALLOWANCE_REACHED

        val planningError = error as? WorkoutValidationException
        return when (planningError?.failure) {
            WorkoutPlanningFailure.NO_CANDIDATES -> TodayError.NO_CANDIDATES

            WorkoutPlanningFailure.REVIEWED_ELIGIBILITY_NO_CANDIDATES ->
                automaticEligibilityError(planningError.automaticEligibilityFailure)

            WorkoutPlanningFailure.NO_STRENGTH_CANDIDATES -> TodayError.NO_STRENGTH_CANDIDATES

            WorkoutPlanningFailure.NO_CANDIDATES_FOR_ANY_SPLIT ->
                TodayError.NO_CANDIDATES_FOR_ANY_SPLIT

            WorkoutPlanningFailure.INSUFFICIENT_DURATION -> TodayError.INSUFFICIENT_DURATION

            WorkoutPlanningFailure.CONDITION_REQUIREMENTS_UNSATISFIED,
            null ->
                if (isRegeneration) {
                    TodayError.REGENERATION_FAILED
                } else {
                    TodayError.FIRST_GENERATION_FAILED
                }
        }
    }

    /**
     * Starts the suggested workout.
     *
     * [displayName] and [displayRationale] arrive already written by the screen, which is
     * the only layer that knows what language the reader chose. They are what the session
     * keeps: a workout started in Spanish stays named in Spanish in the history, exactly as
     * it was seen when it was started.
     *
     * The recommendation is revalidated first, against a freshly built context and with
     * repair switched off. An edited profile, newly completed history, or a crossed week or
     * time-zone boundary changes the context fingerprint, and that is reported as an
     * out-of-date recommendation rather than started quietly. Nothing is repaired here
     * either, so a displayed plan is never swapped for a materially different one while it
     * is being started.
     */
    fun startWorkout(
        displayName: String,
        displayRationale: String,
        displayedWorkout: GeneratedWorkout? = recommendationFlow.value?.workout,
        onWorkoutStarted: (sessionId: String) -> Unit
    ) {
        if (generationJob?.isActive == true || schedulingObservationFailed.value ||
            deloadObservationFailed.value || isSavingDeloadFlow.value || isStartingFlow.value ||
            isSwitchingEquipmentProfileFlow.value || programObservationFailed.value || errorFlow.value != null
        ) return
        val published = recommendationFlow.value ?: return
        if (published.intent != selectedIntentFlow.value ||
            published.overrides != sessionOverridesFlow.value ||
            published.workout !== displayedWorkout
        ) return
        val currentWorkout = published.workout
        val recommendation = published.snapshot
        conditionRefusalFlow.value = null
        isStartingFlow.value = true
        viewModelScope.launch {
            try {
                if (workoutRepository.getActiveSessionOnce() != null) return@launch
                val currentContext = workoutGenerationContextBuilder.build(
                    published.intent, currentWorkout.generationIndex, published.overrides
                )
                (currentContext.conditionPlanning as? ConditionPlanningResult.Blocked)?.let { throw ConditionStartRefused(it.reasons) }
                if (
                    RecommendationContextIdentity.of(currentContext) !=
                    recommendation.contextIdentity
                ) {
                    if (recommendation.conditionContext != null || currentContext.userProfile.hasConditionReports) {
                        conditionRefusalFlow.value = ConditionStartRefused("changed-condition-facts",
                            currentContext.userProfile.activeConditions.map { it.conditionId }.toSet())
                    }
                    errorFlow.value = TodayError.RECOMMENDATION_OUT_OF_DATE
                    return@launch
                }
                val result = programValidator.validate(
                    workout = currentWorkout,
                    context = currentContext,
                    allowRepair = false
                )
                if (result is ProgramValidationResult.Invalid) {
                    conditionRefusalFlow.value = conditionRefusal(result.violations, currentContext.userProfile)
                    errorFlow.value = TodayError.START_VALIDATION_FAILED
                    return@launch
                }
                // The generation-time evidence is what is recorded: it describes the decision
                // that produced the plan the user accepted, and the identity check above has
                // just established that its inputs still hold.
                val session = workoutRepository.startWorkoutFromGenerated(
                    generated = currentWorkout,
                    displayName = displayName,
                    displayRationale = displayRationale,
                    userProfile = currentContext.userProfile,
                    recommendation = recommendation
                )
                // Ephemeral one-session overrides reset once the workout starts so the next
                // session returns to profile defaults automatically.
                if (!sessionOverridesFlow.value.isDefault) {
                    sessionOverridesFlow.value = TodaySessionOverrides.NONE
                    saveSessionOverrides(savedStateHandle, TodaySessionOverrides.NONE)
                    lastSettledContextIdentity = null
                }
                onWorkoutStarted(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConditionStartRefused) {
                conditionRefusalFlow.value = e
                errorFlow.value = TodayError.START_VALIDATION_FAILED
            } catch (e: Exception) {
                errorFlow.value = TodayError.START_FAILED
            } finally {
                isStartingFlow.value = false
            }
        }
    }

    fun saveSuggestedAsRoutine(
        displayName: String,
        displayedWorkout: GeneratedWorkout? = recommendationFlow.value?.workout
    ) {
        val repository = templateRepository ?: return
        if (saveRoutineFlow.value is SaveRoutineState.Saving || saveRoutineFlow.value is SaveRoutineState.Saved) return
        val published = recommendationFlow.value ?: return
        if (displayedWorkout != null && published.workout !== displayedWorkout) return
        saveRoutineFlow.value = SaveRoutineState.Saving
        viewModelScope.launch {
            try {
                val template = try {
                    RoutineBuilder.fromGeneratedWorkout(
                        workout = published.workout,
                        displayName = displayName,
                        prescriptionUnit = published.prescriptionUnit,
                        nowTimestamp = nowTimestamp()
                    )
                } catch (_: IllegalArgumentException) {
                    saveRoutineFlow.value = SaveRoutineState.Failed(wallcrawl.elopenmike.com.R.string.routine_save_error_no_exercises)
                    return@launch
                }
                repository.saveTemplate(template, mustExist = false)
                saveRoutineFlow.value = SaveRoutineState.Saved(template.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                saveRoutineFlow.value = SaveRoutineState.Failed(wallcrawl.elopenmike.com.R.string.routine_save_error_catalog)
            } catch (_: Exception) {
                saveRoutineFlow.value = SaveRoutineState.Failed(wallcrawl.elopenmike.com.R.string.routine_save_error)
            }
        }
    }

    companion object {
        fun provideFactory(
            userProfileRepository: UserProfileRepository,
            workoutRepository: WorkoutRepository,
            workoutGenerationContextBuilder: WorkoutGenerationContextBuilder,
            workoutPlanner: WorkoutPlanner,
            programValidator: ProgramValidator,
            deloadRepository: DeloadRepository? = null,
            programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository? = null,
            prefs: SharedPreferences? = null,
            personalizePrefs: SharedPreferences? = null,
            templateRepository: WorkoutTemplateRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TodayViewModel(
                    userProfileRepository,
                    workoutRepository,
                    workoutGenerationContextBuilder,
                    workoutPlanner,
                    programValidator,
                    deloadRepository = deloadRepository,
                    programRepository = programRepository,
                    savedStateHandle = createSavedStateHandle(),
                    prefs = prefs,
                    personalizePrefs = personalizePrefs,
                    templateRepository = templateRepository
                )
            }
        }
    }

    private data class PublishedRecommendation(
        val workout: GeneratedWorkout,
        val snapshot: RecommendationSnapshot,
        val prescriptionUnit: WeightUnit,
        val intent: WorkoutPlanningIntent,
        val overrides: TodaySessionOverrides = TodaySessionOverrides.NONE
    )

    private data class TodayOverrideControlState(
        val overrides: TodaySessionOverrides,
        val fillableSplits: List<WorkoutSplit>,
        val isSwitchingEquipmentProfile: Boolean,
        val equipmentProfileError: TodayError?
    )

    private data class TodaySourceState(
        val userProfile: UserProfile,
        val activeSession: WorkoutSession?,
        val completedThisWeek: Int,
        val showPersonalizeCard: Boolean
    )
}

private const val PERSONALIZE_DISMISSED_KEY = "dismissed_at"
private const val OVERRIDE_DURATION_KEY = "override.duration"
private const val OVERRIDE_SPLIT_KEY = "override.split"
private const val OVERRIDE_PHASES_KEY = "override.phases"

private fun restoreSessionOverrides(savedStateHandle: SavedStateHandle): TodaySessionOverrides {
    val duration = savedStateHandle.get<Int>(OVERRIDE_DURATION_KEY)
        ?.takeIf { it in TodaySessionOverrides.MIN_DURATION_MINUTES..TodaySessionOverrides.MAX_DURATION_MINUTES }
    val split = savedStateHandle.get<String>(OVERRIDE_SPLIT_KEY)
        ?.let { name -> WorkoutSplit.entries.firstOrNull { it.name == name } }
    val includePhases = savedStateHandle.get<Boolean>(OVERRIDE_PHASES_KEY)
    return TodaySessionOverrides(
        durationMinutes = duration,
        targetSplit = split,
        includePhases = includePhases
    )
}

private fun saveSessionOverrides(savedStateHandle: SavedStateHandle, overrides: TodaySessionOverrides) {
    if (overrides.durationMinutes != null) savedStateHandle[OVERRIDE_DURATION_KEY] = overrides.durationMinutes
    else savedStateHandle.remove<Int>(OVERRIDE_DURATION_KEY)
    if (overrides.targetSplit != null) savedStateHandle[OVERRIDE_SPLIT_KEY] = overrides.targetSplit.name
    else savedStateHandle.remove<String>(OVERRIDE_SPLIT_KEY)
    if (overrides.includePhases != null) savedStateHandle[OVERRIDE_PHASES_KEY] = overrides.includePhases
    else savedStateHandle.remove<Boolean>(OVERRIDE_PHASES_KEY)
}

internal fun automaticEligibilityError(failure: AutomaticEligibilityFailure?): TodayError =
    when (failure) {
        AutomaticEligibilityFailure.NO_APPROVED_METADATA ->
            TodayError.REVIEWED_NO_APPROVED_METADATA

        AutomaticEligibilityFailure.USER_EXCLUSIONS_REMOVED_ALL ->
            TodayError.REVIEWED_EXCLUSIONS_REMOVED_ALL

        AutomaticEligibilityFailure.EQUIPMENT_REMOVED_ALL ->
            TodayError.REVIEWED_EQUIPMENT_REMOVED_ALL

        AutomaticEligibilityFailure.CAPABILITIES_REMOVED_ALL ->
            TodayError.REVIEWED_CAPABILITIES_REMOVED_ALL

        AutomaticEligibilityFailure.TRAINING_CONSTRAINTS_REMOVED_ALL ->
            TodayError.REVIEWED_CONSTRAINTS_REMOVED_ALL

        AutomaticEligibilityFailure.CALIBRATION_COMPLEXITY_REMOVED_ALL ->
            TodayError.REVIEWED_CALIBRATION_REMOVED_ALL

        AutomaticEligibilityFailure.NO_ELIGIBLE_CANDIDATES, null ->
            TodayError.REVIEWED_NONE_ELIGIBLE
    }

private fun minuteClock(nowTimestamp: () -> Long): Flow<Long> = flow {
    while (true) {
        emit(nowTimestamp())
        delay(MINUTE_MILLIS)
    }
}

private const val MINUTE_MILLIS = 60_000L
