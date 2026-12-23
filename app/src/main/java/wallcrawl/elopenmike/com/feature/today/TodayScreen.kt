package wallcrawl.elopenmike.com.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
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
import wallcrawl.elopenmike.com.core.ui.components.ConditionRefusal
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.components.localized
import wallcrawl.elopenmike.com.core.ui.components.ExerciseStill
import wallcrawl.elopenmike.com.core.ui.components.WorkoutPhaseLabel
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.*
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
    modifier: Modifier = Modifier,
    onDeloadAction: (DeloadAction) -> Unit = {},
    conditionContent: @Composable () -> Unit = {},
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
    val busy = ready?.isStarting == true || ready?.isRegenerating == true || ready?.isSwitchingEquipmentProfile == true ||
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
    val listState = rememberLazyListState()
    val settled = ready != null || error != null
    Column(modifier.fillMaxSize().testTag("today-viewport")) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(if (settled) "today-list" else "today-preparing"),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Keep the leading key stable while the workout loads. Otherwise the list anchors
            // to the next item and the weekly progress starts above the viewport.
            item(key = "week") {
                if (ready == null) return@item
                val name = UserProfile.displayName(ready.userProfile.name)
                if (name.isNotEmpty()) Text(stringResource(R.string.today_greeting, name),
                    style = MaterialTheme.typography.titleMedium)
                val goal = ready.userProfile.daysPerWeek
                val completedCount = LocaleFormatting.formatCount(ready.completedThisWeek, locale)
                val goalCount = LocaleFormatting.formatCount(goal, locale)
                FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(pluralStringResource(R.plurals.today_weekly_progress, goal, completedCount, goalCount),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (goal in 1..7) {
                        val progressDescription = stringResource(
                            R.string.guided_train_weekly_progress_bar,
                            completedCount,
                            goalCount
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .testTag("today-weekly-progress-bar")
                                .semantics {
                                    contentDescription = progressDescription
                                    progressBarRangeInfo = ProgressBarRangeInfo(
                                        current = ready.completedThisWeek.coerceIn(0, goal).toFloat(),
                                        range = 0f..goal.toFloat(),
                                        steps = (goal - 1).coerceAtLeast(0)
                                    )
                                }
                        ) {
                            repeat(goal) { index ->
                                Spacer(Modifier.size(width = 15.dp, height = 4.dp).background(
                                    if (index < ready.completedThisWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(2.dp)))
                            }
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
                            state = ready,
                            visualProvider = visualProvider,
                            selected = selected,
                            busy = busy,
                            onChange = chooseSource,
                            onDialog = { dialog = it },
                            onResetOverrides = onResetOverrides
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
                        WorkoutHeroSkeleton()
                    }
                }
                if (deload?.offer != null || (error != null && deload?.acceptedChoice != null)) item(key = "adjustment") {
                    TrainLink(stringResource(if (deload.acceptedChoice != null) R.string.today_deload_accepted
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
            if (active == null && error != null) item(key = "adjust") {
                TrainLink(stringResource(R.string.today_adjust_title), overridesSummary, onClick = { dialog = TrainDialog.ADJUST })
            }
            if (active == null && (ready != null || deload != null)) item(key = "options") {
                TrainLink(stringResource(R.string.guided_train_options), onClick = { dialog = TrainDialog.OPTIONS })
            }
            if (ready?.showPersonalizeCard == true) item(key = "personalize") {
                PersonalizeCard(
                    title = stringResource(R.string.personalize_today_title),
                    body = stringResource(R.string.personalize_today_body),
                    onPersonalize = onPersonalize,
                    onDismiss = onDismissPersonalize,
                    dismissLabel = null
                )
            }
        }
        if (active != null || ready != null) {
            val label = when {
                active != null -> R.string.guided_train_resume
                selected == WorkoutPlanningIntent.PROGRAM -> R.string.program_start_session
                else -> R.string.today_action_start
            }
            WallCrawlPrimaryButton(
                text = stringResource(label),
                onClick = if (active != null) onResumeWorkout else onStartWorkout,
                enabled = active != null || !busy,
                showForwardArrow = true,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).heightIn(min = 56.dp)
            )
        }
    }
    if (active != null) return
    val close = { dialog = null }
    when (dialog) {
        TrainDialog.SOURCE -> TrainDetail(R.string.guided_train_source, close, testTag = "today-source-sheet") {
            ProgramPlanningChoice(
                selected = selected,
                programAvailable = program?.enrollment?.status == ProgramStatus.ACTIVE && program.profileFailure == null && programProblem == null,
                enabled = !busy && programState.activeSession == null
            ) { intent -> close(); onSelect(intent) }
            if (programSummary != null) {
                Text(
                    text = programSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (programProblem == null) {
                Text(
                    text = stringResource(R.string.guided_train_source_no_program),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (programProblem != null) Text(stringResource(programProblem), color = MaterialTheme.colorScheme.error)
            if (programState.error != null) TextButton(onClick = onRetryProgram) { Text(stringResource(R.string.action_try_again)) }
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
            TrainDetail(R.string.guided_train_why, close, testTag = "today-reasons-sheet") {
                Text(
                    text = generatedWorkoutRationale(
                        it.suggestedWorkout.rationale,
                        it.suggestedWorkout.unavailableFocusMuscles,
                        it.suggestedWorkout.rankingReasons
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        TrainDialog.OPTIONS -> TrainDetail(R.string.guided_train_options, close, testTag = "today-options-sheet") {
            if (ready != null) {
                Text(
                    text = stringResource(R.string.guided_train_regenerate_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WallCrawlSecondaryButton(
                    text = stringResource(R.string.today_regenerate_content_description),
                    onClick = { close(); onRegenerate() },
                    enabled = !busy
                )
            }
            if (ready != null && deload != null && deload.acceptedChoice == null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (deload != null && deload.acceptedChoice == null) {
                WallCrawlSecondaryButton(
                    text = stringResource(R.string.today_deload_request),
                    onClick = { onDeloadAction(DeloadAction.REQUEST); close() },
                    enabled = !busy
                )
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
            TrainDetail(
                title = if (it.acceptedChoice != null) R.string.today_deload_accepted else R.string.today_deload_title,
                onDismiss = close,
                testTag = "today-adjustment-sheet"
            ) {
                TodayDeloadCard(it, { action -> onDeloadAction(action); close() },
                    enabled = !busy, workout = ready?.suggestedWorkout, unit = ready?.prescriptionUnit)
            }
        }
        null -> Unit
    }
}

@Composable
private fun WorkoutHero(
    state: TodayUiState.Success,
    visualProvider: ExerciseVisualProvider?,
    selected: WorkoutPlanningIntent,
    busy: Boolean,
    onChange: () -> Unit,
    onDialog: (TrainDialog) -> Unit,
    onResetOverrides: () -> Unit = {}
) {
    val workout = state.suggestedWorkout
    val locale = LocalConfiguration.current.locales[0]
    val vocabulary = LocalExerciseVocabulary.current
    if (state.planningIntent != selected) {
        SourceRow(selected, onChange, false)
        StatusText(stringResource(R.string.guided_train_busy))
        return
    }
    val summary: @Composable () -> Unit = {
        SourceRow(selected, onChange, !busy)
        state.programSession?.let {
            Text(positionText(it.position), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
        val first = workout.exercises.firstOrNull { !it.prescription.purpose.isWorkoutPhase }
            ?: workout.exercises.firstOrNull()
        WorkoutPoster(workout.title, first?.exerciseId, visualProvider)
        val minutes = LocaleFormatting.formatCount(workout.estimatedDurationMinutes, locale)
        val count = workout.exercises.size
        val exercises = LocaleFormatting.formatCount(count, locale)
        val sets = workout.workingSets
        val setCount = LocaleFormatting.formatCount(sets, locale)
        FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp))
                WorkoutStat(stringResource(R.string.today_stat_duration, minutes), minutes)
            }
            WorkoutStat(pluralStringResource(R.plurals.count_exercises, count, exercises), exercises)
            WorkoutStat(pluralStringResource(R.plurals.train_working_sets, sets, setCount), setCount)
        }
        Column(Modifier.fillMaxWidth()) {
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
            state.conditionContext?.let { context ->
                ConditionSummaryBanner(state.suggestedWorkout, context)
            }
            if (busy) StatusText(stringResource(when {
                state.isStarting -> R.string.guided_train_starting
                state.deload?.isSaving == true -> R.string.today_deload_saving
                else -> R.string.guided_train_busy
            }))
        }
    }
    val plan: @Composable () -> Unit = {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onDialog(TrainDialog.PREVIEW) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.today_view_exercises), style = MaterialTheme.typography.titleLarge)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
            TextButton(onClick = { onDialog(TrainDialog.ADJUST) }, enabled = !busy) {
                Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.today_adjust_title))
            }
        }
        workout.exercises.forEach { exercise ->
            PlanRow(exercise, visualProvider) { onDialog(TrainDialog.PREVIEW) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 704.dp && LocalDensity.current.fontScale <= 1.3f) {
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f)) { summary() }
                Column(Modifier.weight(1f)) { plan() }
            }
        } else {
            Column {
                summary()
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                plan()
            }
        }
    }
    if (workout.unavailableFocusMuscles.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { onDialog(TrainDialog.REASONS) }
                .heightIn(min = 48.dp).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.guided_train_focus_missing,
                        vocabulary.muscles(workout.unavailableFocusMuscles).joinToString(stringResource(R.string.list_separator))),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(stringResource(R.string.guided_train_why), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    } else if (workout.rankingReasons.isNotEmpty()) {
        TextButton(onClick = { onDialog(TrainDialog.REASONS) }) {
            Text(stringResource(R.string.guided_train_why))
        }
    }
}

@Composable
private fun PlanRow(exercise: PlannedExercise, visualProvider: ExerciseVisualProvider?, onClick: () -> Unit) {
    val label = LocalExerciseVocabulary.current.exerciseName(exercise.exerciseId)
    val target = exercise.prescription
    val dose = prescriptionSetsText(target)
    val stacked = LocalDensity.current.fontScale > 1.3f || dose.length > 14 || LocalWindowInfo.current.containerDpSize.width < 350.dp
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (visualProvider != null) {
            Box(Modifier.size(44.dp).clearAndSetSemantics {}) {
                ExerciseStill(exercise.exerciseId, visualProvider, Modifier.fillMaxSize(), onDarkSurface = false)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(label, modifier = if (target.purpose.isWorkoutPhase) Modifier else Modifier.testTag("train-working-exercise"),
                style = MaterialTheme.typography.titleSmall)
            WorkoutPhaseLabel(target.purpose)
            if (stacked) Text(dose, style = MaterialTheme.typography.bodyMedium)
        }
        if (!stacked) Text(dose, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ConditionSummaryBanner(
    workout: GeneratedWorkout,
    conditionContext: SessionConditionContext
) {
    val workoutExercisePurposes = workout.exercises
        .map { it.exerciseId to it.prescription.purpose }
        .toSet()
    val hasSupportive = workout.exercises.any { it.prescription.purpose == PrescriptionPurpose.SUPPORTIVE }
    val summaryNotes = conditionContext.appliedRules
        .filter { (it.exerciseIdentity.exerciseId to it.purpose) in workoutExercisePurposes }
        .map { it.explanation.localized() }
        .distinct()
        .take(2)
    val bannerShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .testTag("today-condition-summary")
            .background(MaterialTheme.colorScheme.surface, bannerShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, bannerShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 1.dp).size(18.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.guided_train_condition_adapted),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (hasSupportive) {
                Text(
                    text = stringResource(R.string.condition_supportive),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            summaryNotes.forEach { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WorkoutHeroSkeleton() {
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val posterTint = MaterialTheme.colorScheme.surface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today-loading-skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.55f)
                .height(26.dp)
                .background(placeholderColor, RoundedCornerShape(8.dp))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.58f)
                    .height(14.dp)
                    .background(placeholderColor, RoundedCornerShape(6.dp))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(4) {
                    Spacer(
                        Modifier
                            .size(width = 15.dp, height = 4.dp)
                            .background(placeholderColor, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        WallCrawlCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(posterTint)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .background(placeholderColor, RoundedCornerShape(6.dp))
                    )
                    Box(
                        Modifier
                            .width(56.dp)
                            .height(14.dp)
                            .background(placeholderColor, RoundedCornerShape(6.dp))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.85f)
                                .height(36.dp)
                                .background(placeholderColor, RoundedCornerShape(8.dp))
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.55f)
                                .height(16.dp)
                                .background(placeholderColor, RoundedCornerShape(6.dp))
                        )
                    }
                    Box(
                        Modifier
                            .size(width = 96.dp, height = 104.dp)
                            .background(placeholderColor, RoundedCornerShape(12.dp))
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.45f)
                        .height(14.dp)
                        .background(placeholderColor, RoundedCornerShape(6.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .width(72.dp)
                                .height(22.dp)
                                .background(placeholderColor, RoundedCornerShape(6.dp))
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(placeholderColor, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    StatusText(stringResource(R.string.today_loading))
                }
            }
        }
    }
}

@Composable
private fun WorkoutStat(label: String, value: String) {
    Text(
        text = buildAnnotatedString {
            append(label)
            val start = label.indexOf(value)
            if (start >= 0) addStyle(
                SpanStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                start,
                start + value.length
            )
        },
        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    )
}

@Composable
private fun SourceRow(intent: WorkoutPlanningIntent, onChange: () -> Unit, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(if (intent == WorkoutPlanningIntent.PROGRAM) R.string.program_session_choice
            else R.string.guided_train_ordinary), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.guided_train_change), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Icon(Icons.Filled.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrainDetail(
    title: Int,
    onDismiss: () -> Unit,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    val overscrollConnection = rememberConsumeUpwardOverscrollConnection()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = true,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val titleText = stringResource(title)
        val closeLabel = stringResource(R.string.action_close)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .semantics { paneTitle = titleText }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.semantics { text = AnnotatedString(closeLabel) }
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .nestedScroll(overscrollConnection)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
