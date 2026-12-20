package wallcrawl.elopenmike.com.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.feature.personalize.PersonalizeCard
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.components.ConditionExecution
import wallcrawl.elopenmike.com.core.ui.components.WorkoutPhaseLabel
import wallcrawl.elopenmike.com.core.ui.components.ConditionRefusal
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.*
import wallcrawl.elopenmike.com.core.ui.theme.CrimsonRedLight
import wallcrawl.elopenmike.com.core.ui.theme.TextWhite
import wallcrawl.elopenmike.com.feature.program.ProgramPlanningChoice
import wallcrawl.elopenmike.com.feature.program.ProgramUiState
import wallcrawl.elopenmike.com.feature.program.positionText
import wallcrawl.elopenmike.com.feature.program.programFailureRes
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    visualProvider: ExerciseVisualProvider,
    onStartWorkout: (sessionId: String) -> Unit,
    onResumeWorkout: (sessionId: String) -> Unit,
    onOpenTemplates: () -> Unit,
    programState: ProgramUiState,
    onManageProgram: () -> Unit,
    onRetryProgram: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenProfile: () -> Unit = {},
    onPersonalize: () -> Unit = {},
    onEditTemplate: ((String) -> Unit)? = null,
    autoStartRequested: Boolean = false,
    onAutoStartHandled: () -> Unit = {}
) {
    val pending by viewModel.pendingConditions.collectAsState()
    val selected by viewModel.planningIntent.collectAsState()
    val saveRoutineState by viewModel.saveRoutineState.collectAsState()
    val owner = LocalLifecycleOwner.current
    val state by produceState<TodayUiState>(TodayUiState.Loading, viewModel, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.uiState.collect { value = it }
        }
    }
    val ready = state as? TodayUiState.Success
    val active = when (val current = state) {
        is TodayUiState.Success -> current.activeSession
        is TodayUiState.Preparing -> current.activeSession
        is TodayUiState.Error -> current.activeSession
        TodayUiState.Loading -> null
    }
    val workout = ready?.suggestedWorkout
    val name = workout?.let { generatedWorkoutTitle(it.title) }.orEmpty()
    val rationale = workout?.let { generatedWorkoutRationale(it.rationale, it.unavailableFocusMuscles, it.rankingReasons) }.orEmpty()

    LaunchedEffect(autoStartRequested, state, pending) {
        if (!autoStartRequested) return@LaunchedEffect
        if (active != null) {
            onAutoStartHandled()
            onResumeWorkout(active.id)
            return@LaunchedEffect
        }
        when (state) {
            TodayUiState.Loading, is TodayUiState.Preparing -> Unit
            is TodayUiState.Error -> onAutoStartHandled()
            is TodayUiState.Success -> {
                onAutoStartHandled()
                if (!pending.pendingFailed && pending.pending.isNullOrEmpty() && workout != null) {
                    viewModel.startWorkout(name, rationale, workout) { id ->
                        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            onStartWorkout(id)
                        }
                    }
                }
            }
        }
    }
    TodayContent(
        state = state, visualProvider = visualProvider, modifier = modifier,
        onStartWorkout = {
            viewModel.startWorkout(name, rationale, workout) { id ->
                // If the user left Train during the write, its next visit offers this saved session.
                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onStartWorkout(id)
            }
        },
        onResumeWorkout = { active?.let { onResumeWorkout(it.id) } },
        onRegenerate = viewModel::regenerateWorkout, onOpenTemplates = onOpenTemplates,
        onDeloadAction = viewModel::decideDeload, onOpenProfile = onOpenProfile,
        programState = programState, selected = selected, onSelect = viewModel::selectPlanningIntent,
        onManageProgram = onManageProgram, onRetryProgram = onRetryProgram,
        onPersonalize = onPersonalize, onDismissPersonalize = viewModel::dismissPersonalizeCard,
        onApplyOverrides = viewModel::applySessionOverrides,
        onResetOverrides = viewModel::resetSessionOverrides,
        onSelectEquipmentProfile = viewModel::selectEquipmentProfile,
        saveRoutineState = saveRoutineState,
        onSaveAsRoutine = { viewModel.saveSuggestedAsRoutine(name, workout) },
        onOpenSavedRoutine = onEditTemplate,
        conditionContent = {
            if (pending.pendingFailed) StatusText(stringResource(R.string.condition_pending_read_error))
            if (!pending.pending.isNullOrEmpty()) {
                Text(stringResource(R.string.condition_pending_hint))
                TextButton(onClick = onOpenProfile) { Text(stringResource(R.string.condition_edit)) }
            }
        }
    )
}

private enum class TrainDialog { SOURCE, PREVIEW, OPTIONS, ADJUSTMENT, REASONS, ADJUST }

@Composable
internal fun TodayContent(
    state: TodayUiState,
    onStartWorkout: () -> Unit,
    onResumeWorkout: () -> Unit,
    onRegenerate: () -> Unit,
    onOpenTemplates: () -> Unit,
    onDeloadAction: (DeloadAction) -> Unit = {},
    conditionContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    programState: ProgramUiState = ProgramUiState(),
    selected: WorkoutPlanningIntent = WorkoutPlanningIntent.ORDINARY,
    onSelect: (WorkoutPlanningIntent) -> Unit = {},
    onManageProgram: () -> Unit = {},
    onRetryProgram: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    visualProvider: ExerciseVisualProvider? = null,
    onPersonalize: () -> Unit = {},
    onDismissPersonalize: () -> Unit = {},
    onApplyOverrides: (TodaySessionOverrides) -> Unit = {},
    onResetOverrides: () -> Unit = {},
    onSelectEquipmentProfile: (String) -> Unit = {},
    saveRoutineState: SaveRoutineState = SaveRoutineState.Idle,
    onSaveAsRoutine: (() -> Unit)? = null,
    onOpenSavedRoutine: ((String) -> Unit)? = null
) {
    var dialog by rememberSaveable { mutableStateOf<TrainDialog?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val ready = state as? TodayUiState.Success
    val error = state as? TodayUiState.Error
    val active = ready?.activeSession ?: error?.activeSession ?: (state as? TodayUiState.Preparing)?.activeSession
    val deload = ready?.deload ?: error?.deload
    val profile = ready?.userProfile ?: error?.userProfile
    val equipmentProfiles = profile?.equipmentProfiles.orEmpty()
    val activeEquipmentProfileId = profile?.activeEquipmentProfileId
    val sessionOverrides = ready?.sessionOverrides ?: error?.sessionOverrides ?: TodaySessionOverrides.NONE
    val fillableSplits = ready?.fillableSplits ?: error?.fillableSplits.orEmpty()
    val equipmentProfileError = ready?.equipmentProfileError ?: error?.equipmentProfileError
    val overridesSummary = sessionOverridesSummary(sessionOverrides)
    val busy = ready?.isRegenerating == true || ready?.isSwitchingEquipmentProfile == true ||
        error?.isBusy == true || deload?.isSaving == true ||
        (ready != null && (ready.planningIntent != selected || ready.appliedOverrides != ready.sessionOverrides))
    val program = programState.program as? ProgramReadState.Supported
    val manageLabel = stringResource(if (programState.program is ProgramReadState.Empty) R.string.guided_train_explore else R.string.program_manage)
    val programProblem = programState.error ?: when {
        programState.program is ProgramReadState.Unsupported -> R.string.program_unsupported
        else -> program?.profileFailure?.let(::programFailureRes)
    }
    val programSummary = program?.let {
        val status = when (it.enrollment.status) {
            ProgramStatus.ACTIVE -> R.string.program_active
            ProgramStatus.PAUSED -> R.string.program_paused
            ProgramStatus.COMPLETED -> R.string.program_completed
        }
        val progress = stringResource(R.string.program_progress, LocaleFormatting.formatCount(it.progress.completedSlots, locale),
            LocaleFormatting.formatCount(it.enrollment.configuration.sessionsPerWeek * 4, locale))
        "${stringResource(status)} · $progress"
    }
    val chooseSource = { dialog = TrainDialog.SOURCE }
    val settledListState = rememberLazyListState()
    val settled = ready != null || error != null
    LazyColumn(modifier.fillMaxSize().testTag(if (settled) "today-list" else "today-preparing"),
        state = if (settled) settledListState else rememberLazyListState(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ready?.showPersonalizeCard == true) item(key = "personalize") {
            PersonalizeCard(
                title = stringResource(R.string.personalize_today_title),
                body = stringResource(R.string.personalize_today_body),
                onPersonalize = onPersonalize,
                onDismiss = onDismissPersonalize,
                dismissLabel = null
            )
        }
        if (ready != null) item(key = "week") {
            val name = UserProfile.displayName(ready.userProfile.name)
            Text(if (name.isEmpty()) stringResource(R.string.today_greeting_no_name) else stringResource(R.string.today_greeting, name),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val goal = ready.userProfile.daysPerWeek
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(pluralStringResource(R.plurals.today_weekly_progress, goal,
                    LocaleFormatting.formatCount(ready.completedThisWeek, locale), LocaleFormatting.formatCount(goal, locale)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (goal in 1..7) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(goal) { index ->
                        Spacer(Modifier.size(width = 15.dp, height = 4.dp).background(
                            if (index < ready.completedThisWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(2.dp)))
                    }
                }
            }
        }
        if (active != null) item(key = "resume") {
            WallCrawlCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.guided_train_active), style = MaterialTheme.typography.labelLarge)
                Text(active.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(pluralStringResource(R.plurals.today_active_session_sets, active.totalSetsCount,
                    LocaleFormatting.formatCount(active.completedSetsCount, locale),
                    LocaleFormatting.formatCount(active.totalSetsCount, locale)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                WallCrawlPrimaryButton(stringResource(R.string.guided_train_resume), onResumeWorkout)
            }
        }
        item(key = "conditions") { conditionContent() }
        if (active == null && equipmentProfiles.isNotEmpty()) item(key = "equipment-profiles") {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("today-equipment-profile-bar"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(equipmentProfiles, key = { it.id }) { eqProfile ->
                    FilterChip(
                        selected = eqProfile.id == activeEquipmentProfileId,
                        enabled = !busy,
                        onClick = { if (eqProfile.id != activeEquipmentProfileId) onSelectEquipmentProfile(eqProfile.id) },
                        label = { Text(eqProfile.name) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            equipmentProfileError?.let { switchError ->
                StatusText(stringResource(switchError.messageRes))
            }
        }
        if (active == null) {
            when {
                ready != null -> item(key = "workout") {
                    if (ready.showStarterSafetyLine) Text(stringResource(R.string.personalize_starter_safety),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp))
                    WorkoutHero(
                        ready, visualProvider, selected, busy, onStartWorkout, chooseSource,
                        onDialog = { dialog = it },
                        onResetOverrides = onResetOverrides,
                        saveRoutineState = saveRoutineState,
                        onSaveAsRoutine = onSaveAsRoutine,
                        onOpenSavedRoutine = onOpenSavedRoutine
                    )
                }
                error != null -> item(key = "error") {
                    WallCrawlCard(Modifier.fillMaxWidth()) {
                        SourceRow(selected, chooseSource, !busy)
                        Text(stringResource(R.string.guided_train_error), style = MaterialTheme.typography.titleLarge)
                        error.conditionRefusal?.let { ConditionRefusal(it.reasons) }
                        StatusText(stringResource(error.error.messageRes))
                        Spacer(Modifier.height(12.dp))
                        if (error.error == TodayError.REVIEWED_CONSTRAINTS_REMOVED_ALL) {
                            WallCrawlPrimaryButton(stringResource(R.string.program_edit_profile), onOpenProfile)
                        } else {
                            WallCrawlPrimaryButton(stringResource(R.string.action_try_again), onRegenerate, enabled = !busy)
                            TextButton(onClick = onOpenProfile) { Text(stringResource(R.string.program_edit_profile)) }
                        }
                        if (!error.sessionOverrides.isDefault) {
                            TextButton(onClick = onResetOverrides, enabled = !busy) {
                                Text(stringResource(R.string.today_adjust_reset))
                            }
                        }
                        if (busy) StatusText(stringResource(R.string.guided_train_busy))
                    }
                }
                else -> item(key = "loading") {
                    Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        StatusText(stringResource(R.string.today_loading))
                    }
                }
            }
            if (deload?.offer != null || (error != null && deload?.acceptedChoice != null)) item(key = "adjustment") {
                TrainLink(stringResource(if (deload?.acceptedChoice != null) R.string.today_deload_accepted
                    else R.string.guided_train_adjustment_review), onClick = { dialog = TrainDialog.ADJUSTMENT })
            }
            deload?.error?.let { item { StatusText(stringResource(it.messageRes)) } }
        }
        item(key = "routines") {
            TrainLink(stringResource(R.string.today_my_workouts_title), onClick = onOpenTemplates)
        }
        item(key = "program") {
            TrainLink(manageLabel, programSummary, onManageProgram)
            if (programProblem != null) {
                Text(stringResource(programProblem), color = MaterialTheme.colorScheme.error)
                if (programState.error != null) TextButton(onClick = onRetryProgram) { Text(stringResource(R.string.action_try_again)) }
            }
        }
        if (active == null && (ready != null || error != null)) item(key = "adjust") {
            TrainLink(stringResource(R.string.today_adjust_title), overridesSummary, onClick = { dialog = TrainDialog.ADJUST })
        }
        if (active == null && (ready != null || deload != null)) item(key = "options") {
            TrainLink(stringResource(R.string.guided_train_options), onClick = { dialog = TrainDialog.OPTIONS })
        }
    }
    if (active != null) return
    val close = { dialog = null }
    when (dialog) {
        TrainDialog.SOURCE -> TrainDetail(R.string.guided_train_source, close) {
            ProgramPlanningChoice(selected,
                program?.enrollment?.status == ProgramStatus.ACTIVE && program.profileFailure == null && programProblem == null,
                !busy && programState.activeSession == null) { intent -> close(); onSelect(intent) }
            if (programProblem != null) Text(stringResource(programProblem), color = MaterialTheme.colorScheme.error)
            if (programState.error != null) TextButton(onClick = onRetryProgram) { Text(stringResource(R.string.action_try_again)) }
            TrainLink(stringResource(R.string.today_my_workouts_title), onClick = { close(); onOpenTemplates() })
            TrainLink(manageLabel, programSummary, onClick = { close(); onManageProgram() })
        }
        TrainDialog.PREVIEW -> ready?.let {
            WorkoutPreviewSheet(
                state = it,
                visualProvider = visualProvider,
                startLabel = stringResource(if (selected == WorkoutPlanningIntent.PROGRAM) R.string.program_start_session
                    else R.string.today_action_start),
                startEnabled = !busy,
                onStart = { close(); onStartWorkout() },
                onDismiss = close,
                saveRoutineState = saveRoutineState,
                onSaveAsRoutine = onSaveAsRoutine,
                onOpenSavedRoutine = onOpenSavedRoutine?.let { open -> { id -> close(); open(id) } }
            )
        }
        TrainDialog.REASONS -> ready?.let {
            TrainDetail(R.string.guided_train_why, close) {
                Text(generatedWorkoutRationale(it.suggestedWorkout.rationale, it.suggestedWorkout.unavailableFocusMuscles,
                    it.suggestedWorkout.rankingReasons))
            }
        }
        TrainDialog.OPTIONS -> TrainDetail(R.string.guided_train_options, close) {
            if (ready != null || error != null) {
                WallCrawlSecondaryButton(stringResource(R.string.today_adjust_title), { dialog = TrainDialog.ADJUST }, enabled = !busy)
            }
            if (ready != null) {
                Text(stringResource(R.string.guided_train_regenerate_hint))
                WallCrawlSecondaryButton(stringResource(R.string.today_regenerate_content_description), { close(); onRegenerate() }, enabled = !busy)
            }
            if (deload != null && deload.acceptedChoice == null) {
                WallCrawlSecondaryButton(stringResource(R.string.today_deload_request), { onDeloadAction(DeloadAction.REQUEST); close() }, enabled = !busy)
            }
        }
        TrainDialog.ADJUST -> profile?.let { currentProfile ->
            TodayAdjustSheet(
                profileDurationMinutes = currentProfile.preferredDurationMinutes,
                currentOverrides = sessionOverrides,
                fillableSplits = fillableSplits,
                equipmentProfiles = equipmentProfiles,
                activeEquipmentProfileId = activeEquipmentProfileId,
                hasActiveConditions = currentProfile.activeConditions.isNotEmpty() || ready?.conditionContext != null,
                busy = busy,
                onSelectEquipmentProfile = onSelectEquipmentProfile,
                onApply = onApplyOverrides,
                onReset = onResetOverrides,
                onDismiss = close
            )
        }
        TrainDialog.ADJUSTMENT -> deload?.let {
            TrainDetail(if (it.acceptedChoice != null) R.string.today_deload_accepted else R.string.today_deload_title, close) {
                TodayDeloadCard(it, { action -> onDeloadAction(action); close() },
                    enabled = !busy, workout = ready?.suggestedWorkout, unit = ready?.prescriptionUnit)
            }
        }
        null -> Unit
    }
}

@Composable
private fun WorkoutHero(
    state: TodayUiState.Success, visualProvider: ExerciseVisualProvider?, selected: WorkoutPlanningIntent, busy: Boolean, onStart: () -> Unit,
    onChange: () -> Unit, onDialog: (TrainDialog) -> Unit,
    onResetOverrides: () -> Unit = {},
    saveRoutineState: SaveRoutineState = SaveRoutineState.Idle,
    onSaveAsRoutine: (() -> Unit)? = null,
    onOpenSavedRoutine: ((String) -> Unit)? = null
) {
    val workout = state.suggestedWorkout
    val locale = LocalConfiguration.current.locales[0]
    val vocabulary = LocalExerciseVocabulary.current
    val startLabel = stringResource(if (selected == WorkoutPlanningIntent.PROGRAM) R.string.program_start_session
        else R.string.today_action_start)
    if (state.planningIntent != selected) {
        WallCrawlCard(Modifier.fillMaxWidth()) {
            SourceRow(selected, onChange, !busy)
            StatusText(stringResource(R.string.guided_train_busy))
            WallCrawlPrimaryButton(startLabel, onStart, enabled = false)
        }
        return
    }
    WallCrawlCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
        // The poster shows what starts first; the totals count training work only.
        val training = workout.exercises.filterNot { it.prescription.purpose.isWorkoutPhase }
        WorkoutPoster(workout.title, workout.exercises.firstOrNull()?.exerciseId, visualProvider) {
            SourceRow(selected, onChange, !busy, onPoster = true)
            state.programSession?.let { Text(positionText(it.position), color = TextWhite, style = MaterialTheme.typography.labelLarge) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            val focus = vocabulary.muscles(workout.focusMuscles).joinToString(stringResource(R.string.detail_separator))
            if (focus.isNotEmpty()) Text(focus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val minutes = LocaleFormatting.formatCount(workout.estimatedDurationMinutes, locale)
            val count = training.size
            val exercises = LocaleFormatting.formatCount(count, locale)
            val sets = training.sumOf { it.targetSets }
            val setCount = LocaleFormatting.formatCount(sets, locale)
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                WorkoutStat(stringResource(R.string.today_stat_duration, minutes), minutes)
                WorkoutStat(pluralStringResource(R.plurals.count_exercises, count, exercises), exercises)
                WorkoutStat(pluralStringResource(R.plurals.count_sets, sets, setCount), setCount)
            }
            if (workout.unavailableFocusMuscles.isNotEmpty()) {
                Text(stringResource(R.string.guided_train_focus_missing,
                    vocabulary.muscles(workout.unavailableFocusMuscles).joinToString(stringResource(R.string.list_separator))))
            }
            if (state.deload?.acceptedChoice != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.today_deload_applied_summary), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onDialog(TrainDialog.ADJUSTMENT) }) { Text(stringResource(R.string.today_details)) }
                }
            }
            sessionOverridesSummary(state.appliedOverrides)?.let { summary ->
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("today-active-overrides-banner"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.today_adjust_active_banner, summary),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onResetOverrides, enabled = !busy) {
                        Text(stringResource(R.string.today_adjust_reset_short))
                    }
                }
            }
            if (state.conditionContext != null) ExercisePreview(state)
            if (busy) StatusText(stringResource(when {
                state.isStarting -> R.string.guided_train_starting
                state.deload?.isSaving == true -> R.string.today_deload_saving
                else -> R.string.guided_train_busy
            }))
            WallCrawlPrimaryButton(startLabel, onStart, enabled = !busy, showForwardArrow = true)
            if (state.conditionContext == null) TextButton(onClick = { onDialog(TrainDialog.PREVIEW) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.today_view_exercises))
            } else if (onSaveAsRoutine != null) {
                when (saveRoutineState) {
                    is SaveRoutineState.Saved -> {
                        StatusText(stringResource(R.string.routine_saved))
                        if (onOpenSavedRoutine != null) {
                            TextButton(onClick = { onOpenSavedRoutine(saveRoutineState.templateId) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.routine_open_saved))
                            }
                        }
                    }
                    else -> {
                        TextButton(
                            onClick = onSaveAsRoutine,
                            enabled = !busy && saveRoutineState !is SaveRoutineState.Saving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(if (saveRoutineState is SaveRoutineState.Saving) R.string.routine_saving else R.string.routine_save_action))
                        }
                        if (saveRoutineState is SaveRoutineState.Failed) {
                            StatusText(stringResource(saveRoutineState.messageRes))
                        }
                    }
                }
            }
            if (workout.unavailableFocusMuscles.isNotEmpty() || workout.rankingReasons.isNotEmpty()) {
                TextButton(onClick = { onDialog(TrainDialog.REASONS) }) { Text(stringResource(R.string.guided_train_why)) }
            }
        }
    }
}

@Composable
private fun WorkoutStat(label: String, value: String) {
    Text(buildAnnotatedString {
        append(label)
        val start = label.indexOf(value)
        if (start >= 0) addStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            start, start + value.length)
    }, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SourceRow(intent: WorkoutPlanningIntent, onChange: () -> Unit, enabled: Boolean, onPoster: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onPoster) Spacer(Modifier.padding(end = 7.dp).size(15.dp, 3.dp).background(CrimsonRedLight))
        Text(stringResource(if (intent == WorkoutPlanningIntent.PROGRAM) R.string.program_session_choice
            else R.string.guided_train_ordinary), Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge, color = if (onPoster) TextWhite else Color.Unspecified)
        val changeColors = if (onPoster) ButtonDefaults.textButtonColors(
            contentColor = Color(0xFFFFB0BC), disabledContentColor = TextWhite.copy(alpha = 0.55f)
        ) else ButtonDefaults.textButtonColors()
        TextButton(onClick = onChange, enabled = enabled, colors = changeColors) {
            Text(stringResource(R.string.guided_train_change))
        }
    }
}

@Composable
private fun ExercisePreview(state: TodayUiState.Success) {
    val workout = state.suggestedWorkout
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    workout.exercises.forEachIndexed { index, exercise ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${LocaleFormatting.formatCount(index + 1, locale)}. ${vocabulary.exerciseName(exercise.exerciseId)}",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            WorkoutPhaseLabel(exercise.prescription.purpose)
            PrescriptionPreview(exercise, state.prescriptionUnit)
            (vocabulary.coachingSummary(exercise.exerciseId) ?: exercise.notes.takeIf(String::isNotBlank))?.let { Text(it) }
            ConditionExecution(state.conditionContext, exercise.exerciseId, exercise.prescription.purpose)
            workout.progressionDecisions.firstOrNull { it.exerciseId == exercise.exerciseId }?.let {
                Text(progressionNotice(it, state.prescriptionUnit, state.prescriptionUnit), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TrainLink(label: String, summary: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun StatusText(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun TrainDetail(title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
        text = { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } })
}
