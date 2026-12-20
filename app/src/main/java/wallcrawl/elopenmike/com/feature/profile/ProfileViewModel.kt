package wallcrawl.elopenmike.com.feature.profile

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import wallcrawl.elopenmike.com.core.ui.*
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.ai.ConditionPlanningPolicy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.model.ExperienceLevel
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.CapabilityLevel
import wallcrawl.elopenmike.com.core.model.MovementCapabilities
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.PriorityLevel
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.ThemePreference
import wallcrawl.elopenmike.com.core.model.ProfileGender
import wallcrawl.elopenmike.com.core.model.TrainingConstraint
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class ProfileViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    conditionSupport: suspend () -> ConditionSupportCatalog = { ConditionSupportCatalog("empty", emptyMap()) },
    workoutRepository: WorkoutRepository? = null
) : ViewModel() {

    private val conditionState = MutableStateFlow(ConditionUiState(
        draft = savedStateHandle.get<List<String>>(CONDITION_DRAFT)?.let(::decodeConditionDraft),
        reassessmentEventId = savedStateHandle[REASSESS_EVENT],
        reassessmentAnswers = savedStateHandle.get<List<String>>(REASSESS_ANSWERS)
            ?.let { decodeConditionDraft(it).single().answers } ?: emptyMap()
    ))
    val conditions: StateFlow<ConditionUiState> = conditionState

    init {
        viewModelScope.launch {
            try {
                val records = conditionSupport().records.values.filter(ConditionPlanningPolicy()::supports)
                conditionState.value = conditionState.value.copy(records = records)
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) { conditionState.value = conditionState.value.copy(loadFailed = true) }
        }
        if (workoutRepository != null) viewModelScope.launch {
            workoutRepository.observePendingConditionReassessments(UserProfile.DEFAULT_PROFILE_ID)
                .catch { error ->
                    if (error is CancellationException) throw error
                    conditionState.value = conditionState.value.copy(pendingFailed = true)
                }.collect { rows -> conditionState.value = conditionState.value.copy(pending = rows, pendingFailed = false) }
        }
    }

    fun startConditionEditing() {
        val profile = (uiState.value as? ProfileUiState.Success)?.profile ?: return
        if (conditionState.value.draft == null) updateConditionDraft(profile.activeConditions)
    }

    fun updateConditionDraft(selections: List<SelectedCondition>) {
        if (conditionState.value.saving) return
        savedStateHandle[CONDITION_DRAFT] = encodeConditionDraft(selections)
        conditionState.value = conditionState.value.copy(draft = selections.toList(), saveFailed = false)
    }

    fun cancelConditionEditing() {
        if (conditionState.value.saving) return
        savedStateHandle.remove<List<String>>(CONDITION_DRAFT)
        conditionState.value = conditionState.value.copy(draft = null, saveFailed = false)
    }

    fun saveConditions() {
        val draft = conditionState.value.draft ?: return
        if (conditionState.value.saving) return
        conditionState.value = conditionState.value.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            try {
                userProfileRepository.updateActiveConditions(draft)
                conditionState.value = conditionState.value.copy(saving = false)
                cancelConditionEditing()
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) { conditionState.value = conditionState.value.copy(saving = false, saveFailed = true) }
        }
    }

    fun updateReassessmentAnswers(eventId: String, answers: Map<String, String?>) {
        if (conditionState.value.saving) return
        if (answers.size > SelectedCondition.MAX_ANSWERS) {
            conditionState.value = conditionState.value.copy(reassessmentAnswerLimitEventId = eventId)
            return
        }
        val encoded = encodeConditionDraft(listOf(SelectedCondition("answers", 1, answers)))
        savedStateHandle[REASSESS_EVENT] = eventId
        savedStateHandle[REASSESS_ANSWERS] = encoded
        conditionState.value = conditionState.value.copy(reassessmentEventId = eventId,
            reassessmentAnswers = answers.toMap(), reassessmentRefusal = null, reassessmentAnswerLimitEventId = null, saveFailed = false)
    }

    fun reassess(event: PendingConditionReassessment) {
        val state = conditionState.value
        if (state.saving || state.reassessmentEventId != event.eventId) return
        conditionState.value = state.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            try {
                userProfileRepository.reassessCondition(event.conditionId, event.exerciseId, event.eventId, state.reassessmentAnswers)
                savedStateHandle.remove<String>(REASSESS_EVENT)
                savedStateHandle.remove<List<String>>(REASSESS_ANSWERS)
                conditionState.value = conditionState.value.copy(saving = false, reassessmentEventId = null,
                    reassessmentAnswers = emptyMap(), reassessmentRefusal = null, reassessmentAnswerLimitEventId = null)
            } catch (error: CancellationException) { throw error
            } catch (error: ConditionReassessmentRefused) {
                conditionState.value = conditionState.value.copy(saving = false, reassessmentRefusal = error)
            } catch (_: Exception) { conditionState.value = conditionState.value.copy(saving = false, saveFailed = true) }
        }
    }

    private var nextRackUndoEventId = 0L

    private val rackEditor = MutableStateFlow(DumbbellRackEditorState())
    internal val dumbbellRackEditor: StateFlow<DumbbellRackEditorState> = rackEditor

    private val equipmentProfileEditorFlow = MutableStateFlow(EquipmentProfileEditorState())
    internal val equipmentProfileEditor: StateFlow<EquipmentProfileEditorState> = equipmentProfileEditorFlow

    private val equipmentProfileActionErrorFlow = MutableStateFlow<Int?>(null)
    internal val equipmentProfileActionError: StateFlow<Int?> = equipmentProfileActionErrorFlow

    fun startNewEquipmentProfile(preset: EquipmentProfilePreset? = null, presetName: String? = null) {
        if (equipmentProfileEditorFlow.value.isOpen) return
        val profile = (uiState.value as? ProfileUiState.Success)?.profile ?: return
        if (profile.equipmentProfiles.size >= EquipmentProfile.MAX_PROFILES) {
            equipmentProfileActionErrorFlow.value = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_limit
            return
        }
        equipmentProfileActionErrorFlow.value = null
        val initialEquipment = preset?.defaultEquipment?.toSet()
            ?: profile.availableEquipment.toSet().ifEmpty { setOf(StandardEquipment.BODYWEIGHT) }
        val initialRack = if (preset == null) profile.dumbbellRack else null
        equipmentProfileEditorFlow.value = EquipmentProfileEditorState(
            isOpen = true,
            editingId = null,
            name = EquipmentProfile.nameInput(presetName.orEmpty()),
            equipment = initialEquipment,
            dumbbellRackUnit = initialRack?.unit ?: profile.preferredUnit,
            dumbbellRackWeights = initialRack?.weights.orEmpty(),
            activateOnSave = true
        )
    }

    fun startEditingEquipmentProfile(profileId: String) {
        if (equipmentProfileEditorFlow.value.isOpen) return
        val profile = (uiState.value as? ProfileUiState.Success)?.profile ?: return
        val existing = profile.equipmentProfiles.firstOrNull { it.id == profileId } ?: return
        equipmentProfileActionErrorFlow.value = null
        equipmentProfileEditorFlow.value = EquipmentProfileEditorState(
            isOpen = true,
            editingId = existing.id,
            name = existing.name,
            equipment = existing.equipment.toSet(),
            dumbbellRackUnit = existing.dumbbellRack?.unit ?: profile.preferredUnit,
            dumbbellRackWeights = existing.dumbbellRack?.weights.orEmpty(),
            activateOnSave = existing.id == profile.activeEquipmentProfileId
        )
    }

    fun updateEquipmentProfileName(raw: String) {
        if (!equipmentProfileEditorFlow.value.saving) {
            equipmentProfileEditorFlow.value = equipmentProfileEditorFlow.value.copy(
                name = EquipmentProfile.nameInput(raw),
                error = null
            )
        }
    }

    fun toggleEquipmentProfileEquipment(equipment: String) {
        val state = equipmentProfileEditorFlow.value
        if (state.saving) return
        val updated = if (equipment in state.equipment) state.equipment - equipment else state.equipment + equipment
        equipmentProfileEditorFlow.value = state.copy(equipment = updated, error = null)
    }

    fun updateEquipmentProfileRackUnit(unit: WeightUnit) {
        val state = equipmentProfileEditorFlow.value
        if (!state.saving && state.dumbbellRackWeights.isEmpty()) {
            equipmentProfileEditorFlow.value = state.copy(
                dumbbellRackUnit = unit,
                rackError = null,
                pendingRackClearUndo = null
            )
        }
    }

    fun updateEquipmentProfileRackInput(input: String) {
        if (!equipmentProfileEditorFlow.value.saving) {
            equipmentProfileEditorFlow.value = equipmentProfileEditorFlow.value.copy(
                dumbbellRackInput = input,
                rackError = null
            )
        }
    }

    fun addEquipmentProfileRackWeight() {
        val state = equipmentProfileEditorFlow.value
        if (state.saving) return
        val input = state.dumbbellRackInput.trim()
        val separator = input.indexOfFirst { it == '.' || it == ',' }
        val weight = if (separator >= 0 && input.length - separator - 1 > 2) null
            else wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting.parseDecimalInput(input)
        val weights = state.dumbbellRackWeights
        if (weight == null || weights.size >= DumbbellRack.MAX_WEIGHTS || weight in weights ||
            runCatching { DumbbellRack(state.dumbbellRackUnit, (weights + weight).sorted()) }.isFailure
        ) {
            equipmentProfileEditorFlow.value = state.copy(rackError = wallcrawl.elopenmike.com.R.string.rack_invalid)
        } else {
            equipmentProfileEditorFlow.value = state.copy(
                dumbbellRackWeights = (weights + weight).sorted(),
                dumbbellRackInput = "",
                rackError = null,
                pendingRackClearUndo = null
            )
        }
    }

    fun removeEquipmentProfileRackWeight(weight: Double) {
        val state = equipmentProfileEditorFlow.value
        if (!state.saving) {
            equipmentProfileEditorFlow.value = state.copy(
                dumbbellRackWeights = state.dumbbellRackWeights - weight,
                rackError = null,
                pendingRackClearUndo = null
            )
        }
    }

    fun clearEquipmentProfileRack() {
        val state = equipmentProfileEditorFlow.value
        if (!state.saving) {
            val undo = if (state.dumbbellRackWeights.isNotEmpty()) {
                DumbbellRackClearUndo(
                    eventId = ++nextRackUndoEventId,
                    unit = state.dumbbellRackUnit,
                    weights = state.dumbbellRackWeights,
                    input = state.dumbbellRackInput
                )
            } else {
                null
            }
            equipmentProfileEditorFlow.value = state.copy(
                dumbbellRackWeights = emptyList(),
                dumbbellRackInput = "",
                rackError = null,
                pendingRackClearUndo = undo
            )
        }
    }

    fun undoClearEquipmentProfileRack() {
        val state = equipmentProfileEditorFlow.value
        val undo = state.pendingRackClearUndo ?: return
        if (!state.saving && state.isOpen) {
            equipmentProfileEditorFlow.value = state.copy(
                dumbbellRackUnit = undo.unit,
                dumbbellRackWeights = undo.weights,
                dumbbellRackInput = undo.input,
                rackError = null,
                pendingRackClearUndo = null
            )
        }
    }

    fun consumeEquipmentProfileRackClearUndo(eventId: Long) {
        val state = equipmentProfileEditorFlow.value
        if (state.pendingRackClearUndo?.eventId == eventId) {
            equipmentProfileEditorFlow.value = state.copy(pendingRackClearUndo = null)
        }
    }

    fun cancelEquipmentProfileEditing() {
        if (!equipmentProfileEditorFlow.value.saving) {
            equipmentProfileEditorFlow.value = EquipmentProfileEditorState()
        }
    }

    fun saveEquipmentProfile() {
        val state = equipmentProfileEditorFlow.value
        if (!state.isOpen || state.saving) return
        val trimmedName = state.name.trim()
        if (trimmedName.isEmpty()) {
            equipmentProfileEditorFlow.value = state.copy(error = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_name_required)
            return
        }
        if (state.equipment.isEmpty()) {
            equipmentProfileEditorFlow.value = state.copy(error = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_equipment_required)
            return
        }
        if (StandardEquipment.DUMBBELL in state.equipment && state.dumbbellRackInput.isNotBlank()) {
            equipmentProfileEditorFlow.value = state.copy(rackError = wallcrawl.elopenmike.com.R.string.rack_pending)
            return
        }
        val rack = if (state.dumbbellRackWeights.isEmpty()) null
            else DumbbellRack(state.dumbbellRackUnit, state.dumbbellRackWeights)
        val orderedEquipment = StandardEquipment.ALL.filter { it in state.equipment }
        val equipmentProfile = EquipmentProfile(
            id = state.editingId ?: UUID.randomUUID().toString(),
            name = trimmedName,
            equipment = orderedEquipment,
            dumbbellRack = rack
        )
        equipmentProfileEditorFlow.value = state.copy(saving = true, error = null, rackError = null)
        viewModelScope.launch {
            try {
                profileEdits.withLock {
                    userProfileRepository.saveEquipmentProfile(equipmentProfile, activate = state.activateOnSave)
                }
                if (state.activateOnSave) rackEditor.value = DumbbellRackEditorState()
                equipmentProfileEditorFlow.value = EquipmentProfileEditorState()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                equipmentProfileEditorFlow.value = equipmentProfileEditorFlow.value.copy(
                    saving = false,
                    error = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_save
                )
            }
        }
    }

    fun selectEquipmentProfile(profileId: String) {
        if (equipmentProfileEditorFlow.value.saving || rackEditor.value.saving) return
        equipmentProfileActionErrorFlow.value = null
        viewModelScope.launch {
            try {
                profileEdits.withLock {
                    userProfileRepository.selectEquipmentProfile(profileId)
                }
                rackEditor.value = DumbbellRackEditorState()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                equipmentProfileActionErrorFlow.value = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_switch
            }
        }
    }

    fun deleteEquipmentProfile(profileId: String) {
        if (equipmentProfileEditorFlow.value.saving || rackEditor.value.saving) return
        equipmentProfileActionErrorFlow.value = null
        viewModelScope.launch {
            try {
                profileEdits.withLock {
                    userProfileRepository.deleteEquipmentProfile(profileId)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                equipmentProfileActionErrorFlow.value = wallcrawl.elopenmike.com.R.string.equipment_profiles_error_delete
            }
        }
    }

    fun startDumbbellRackEditing() {
        if (rackEditor.value.weights != null) return
        val profile = (uiState.value as? ProfileUiState.Success)?.profile ?: return
        val rack = profile.dumbbellRack
        rackEditor.value = DumbbellRackEditorState(unit = rack?.unit ?: profile.preferredUnit,
            weights = rack?.weights ?: emptyList(), original = rack)
    }

    fun updateDumbbellRackUnit(unit: WeightUnit) {
        val state = rackEditor.value
        if (!state.saving && state.weights?.isEmpty() == true) {
            rackEditor.value = state.copy(unit = unit, error = null, pendingClearUndo = null)
        }
    }

    fun updateDumbbellRackInput(input: String) {
        if (!rackEditor.value.saving) rackEditor.value = rackEditor.value.copy(input = input, error = null)
    }

    fun addDumbbellRackWeight() {
        val state = rackEditor.value
        val weights = state.weights ?: return
        if (state.saving) return
        val input = state.input.trim()
        val separator = input.indexOfFirst { it == '.' || it == ',' }
        val weight = if (separator >= 0 && input.length - separator - 1 > 2) null
            else wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting.parseDecimalInput(input)
        if (weight == null || weights.size >= DumbbellRack.MAX_WEIGHTS || weight in weights ||
            runCatching { DumbbellRack(state.unit, (weights + weight).sorted()) }.isFailure) {
            rackEditor.value = state.copy(error = wallcrawl.elopenmike.com.R.string.rack_invalid)
        } else rackEditor.value = state.copy(
            weights = (weights + weight).sorted(),
            input = "",
            error = null,
            pendingClearUndo = null
        )
    }

    fun removeDumbbellRackWeight(weight: Double) {
        val state = rackEditor.value
        if (!state.saving) rackEditor.value = state.copy(
            weights = state.weights?.minus(weight),
            error = null,
            pendingClearUndo = null
        )
    }

    fun clearDumbbellRack() {
        val state = rackEditor.value
        if (state.saving) return
        val weights = state.weights
        val undo = if (!weights.isNullOrEmpty()) {
            DumbbellRackClearUndo(
                eventId = ++nextRackUndoEventId,
                unit = state.unit,
                weights = weights,
                input = state.input
            )
        } else {
            null
        }
        rackEditor.value = state.copy(
            weights = emptyList(),
            input = "",
            error = null,
            pendingClearUndo = undo
        )
    }

    fun undoClearDumbbellRack() {
        val state = rackEditor.value
        val undo = state.pendingClearUndo ?: return
        if (!state.saving && state.weights != null) {
            rackEditor.value = state.copy(
                unit = undo.unit,
                weights = undo.weights,
                input = undo.input,
                error = null,
                pendingClearUndo = null
            )
        }
    }

    fun consumeDumbbellRackClearUndo(eventId: Long) {
        val state = rackEditor.value
        if (state.pendingClearUndo?.eventId == eventId) {
            rackEditor.value = state.copy(pendingClearUndo = null)
        }
    }

    fun cancelDumbbellRackEditing() {
        if (!rackEditor.value.saving) rackEditor.value = DumbbellRackEditorState()
    }

    fun saveDumbbellRack() {
        val state = rackEditor.value
        val weights = state.weights ?: return
        if (state.saving) return
        if (state.input.isNotBlank()) {
            rackEditor.value = state.copy(error = wallcrawl.elopenmike.com.R.string.rack_pending)
            return
        }
        rackEditor.value = state.copy(saving = true, error = null, pendingClearUndo = null)
        viewModelScope.launch {
            try {
                profileEdits.withLock {
                    if (!userProfileRepository.updateDumbbellRackIfUnchanged(
                            state.original, if (weights.isEmpty()) null else DumbbellRack(state.unit, weights))) {
                        rackEditor.value = state.copy(error = wallcrawl.elopenmike.com.R.string.rack_conflict)
                        return@launch
                    }
                }
                rackEditor.value = DumbbellRackEditorState()
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) { rackEditor.value = state.copy(error = wallcrawl.elopenmike.com.R.string.rack_save_error) }
        }
    }

    private val capabilityEditorFlow = MutableStateFlow(CapabilityEditorState())
    // A whole-profile capability save must serialize with individual equipment and report edits.
    private val profileEdits = Mutex()

    private val exclusionSaveFailed = MutableStateFlow(false)
    private val loadAttempt = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ProfileUiState> = loadAttempt.flatMapLatest {
        combine(
            userProfileRepository.getUserProfile(),
            capabilityEditorFlow,
            exclusionSaveFailed
        ) { profile, editor, exclusionFailed ->
            val state: ProfileUiState = ProfileUiState.Success(
                profile = profile,
                isSaving = editor.isSaving,
                movementCapabilityDraft = editor.draft,
                movementCapabilityError = editor.error,
                exclusionSaveFailed = exclusionFailed,
                availableEquipmentOptions = StandardEquipment.ALL,
                availableMuscleOptions = StandardMuscles.PRIORITY_OPTIONS,
                availableConstraintOptions = TrainingConstraint.entries
            )
            state
        }.onStart { emit(ProfileUiState.Loading) }
            .catch { error ->
                // The error carried no message anyone could read before; it now surfaces a
                // resource-backed one, the same way every other screen reports a failed load.
                if (error is CancellationException) throw error
                emit(ProfileUiState.Error())
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProfileUiState.Loading
    )

    fun retry() {
        loadAttempt.value++
    }

    fun setReportedCondition(conditionId: String, selected: Boolean) {
        if (conditionState.value.saving) return
        conditionState.value = conditionState.value.copy(saving = true, reportedSaveFailed = false)
        viewModelScope.launch {
            try {
                profileEdits.withLock { userProfileRepository.setReportedCondition(conditionId, selected) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                conditionState.value = conditionState.value.copy(reportedSaveFailed = true)
            } finally {
                conditionState.value = conditionState.value.copy(saving = false)
            }
        }
    }

    fun removeExcludedExercise(exerciseId: String) {
        viewModelScope.launch {
            try {
                userProfileRepository.setExerciseExcluded(exerciseId, false)
                exclusionSaveFailed.value = false
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                exclusionSaveFailed.value = true
            }
        }
    }

    fun updateThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            userProfileRepository.updateThemePreference(theme)
        }
    }

    /** Detached from the scope: the field saves on leaving, when this view model may already be cleared. */
    fun updateName(name: String) {
        viewModelScope.launch(NonCancellable) { userProfileRepository.updateName(name) }
    }

    fun updateGender(gender: ProfileGender) {
        viewModelScope.launch { userProfileRepository.updateGender(gender) }
    }


    fun toggleGoal(goal: FitnessGoal) {
        viewModelScope.launch {
            val current = userProfileRepository.getProfileOnce()
            val currentGoals = current.goals
            val updated = if (goal in currentGoals) {
                if (currentGoals.size > 1) currentGoals - goal else currentGoals
            } else {
                currentGoals + goal
            }
            userProfileRepository.updateGoals(updated)
        }
    }

    fun updateGoals(goals: Set<FitnessGoal>) {
        if (goals.isEmpty()) return
        viewModelScope.launch {
            userProfileRepository.updateGoals(goals)
        }
    }

    fun updateGoal(goal: FitnessGoal) {
        viewModelScope.launch {
            userProfileRepository.updatePrimaryGoal(goal)
        }
    }

    fun updateExperience(experience: ExperienceLevel) {
        viewModelScope.launch {
            userProfileRepository.updateExperienceLevel(experience)
        }
    }

    fun updateDuration(durationMinutes: Int) {
        viewModelScope.launch {
            userProfileRepository.updatePreferredDuration(durationMinutes)
        }
    }

    fun updateDaysPerWeek(days: Int) {
        viewModelScope.launch {
            userProfileRepository.updateDaysPerWeek(days)
        }
    }

    fun updateUnit(unit: WeightUnit) {
        viewModelScope.launch {
            userProfileRepository.updateUnit(unit)
        }
    }

    fun toggleEquipment(equipment: String) {
        viewModelScope.launch {
            profileEdits.withLock {
                val current = userProfileRepository.getProfileOnce()
                val updated = if (equipment in current.availableEquipment) {
                    current.availableEquipment - equipment
                } else {
                    current.availableEquipment + equipment
                }
                userProfileRepository.updateEquipment(updated)
            }
        }
    }

    fun setMusclePriority(muscle: String, priority: PriorityLevel) {
        viewModelScope.launch {
            val current = userProfileRepository.getProfileOnce()
            val updated = current.musclePriorities.toMutableMap().apply {
                put(muscle, priority)
            }
            userProfileRepository.updateMusclePriorities(updated)
        }
    }

    fun toggleTrainingConstraint(constraint: TrainingConstraint) {
        viewModelScope.launch {
            val current = userProfileRepository.getProfileOnce()
            if (current.unresolvedTrainingConstraintsRaw != null) return@launch
            val updated = if (constraint in current.trainingConstraints) {
                current.trainingConstraints - constraint
            } else {
                current.trainingConstraints + constraint
            }
            userProfileRepository.updateTrainingConstraints(updated)
        }
    }

    fun updateReturningAfterBreakWeeks(weeks: Int) {
        viewModelScope.launch {
            userProfileRepository.updateReturningAfterBreakWeeks(weeks)
        }
    }

    fun startMovementCapabilityEditing() {
        val profile = (uiState.value as? ProfileUiState.Success)?.profile ?: return
        capabilityEditorFlow.value = CapabilityEditorState(
            draft = profile.movementCapabilities
        )
    }

    fun updateMovementCapabilityDraft(
        type: MovementCapabilityType,
        level: CapabilityLevel
    ) {
        val editor = capabilityEditorFlow.value
        val draft = editor.draft ?: return
        if (editor.isSaving) return
        capabilityEditorFlow.value = editor.copy(
            draft = MovementCapabilities.from(draft.values + (type to level)),
            error = null
        )
    }

    fun cancelMovementCapabilityEditing() {
        if (capabilityEditorFlow.value.isSaving) return
        capabilityEditorFlow.value = CapabilityEditorState()
    }

    fun saveMovementCapabilities() {
        val draft = capabilityEditorFlow.value.draft ?: return
        if (capabilityEditorFlow.value.isSaving) return

        capabilityEditorFlow.value = capabilityEditorFlow.value.copy(isSaving = true, error = null)
        viewModelScope.launch {
            try {
                profileEdits.withLock {
                    val current = userProfileRepository.getProfileOnce()
                    userProfileRepository.saveProfile(
                        current.copy(movementCapabilities = draft)
                    )
                }
                capabilityEditorFlow.value = CapabilityEditorState()
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalArgumentException) {
                capabilityEditorFlow.value = capabilityEditorFlow.value.copy(
                    isSaving = false,
                    error = ProfileCapabilityError.INVALID
                )
            } catch (error: Exception) {
                capabilityEditorFlow.value = capabilityEditorFlow.value.copy(
                    isSaving = false,
                    error = ProfileCapabilityError.SAVE_FAILED
                )
            }
        }
    }

    companion object {
        private const val CONDITION_DRAFT = "profile.conditions"
        private const val REASSESS_EVENT = "profile.reassessment.event"
        private const val REASSESS_ANSWERS = "profile.reassessment.answers"
        fun provideFactory(
            userProfileRepository: UserProfileRepository,
            conditionSupport: suspend () -> ConditionSupportCatalog = { ConditionSupportCatalog("empty", emptyMap()) },
            workoutRepository: WorkoutRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ProfileViewModel(userProfileRepository, createSavedStateHandle(), conditionSupport, workoutRepository) }
        }
    }

    private data class CapabilityEditorState(
        val draft: MovementCapabilities? = null,
        val isSaving: Boolean = false,
        val error: ProfileCapabilityError? = null
    )
}
