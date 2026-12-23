package wallcrawl.elopenmike.com.feature.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidance
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidancePolicy
import wallcrawl.elopenmike.com.core.ai.WarmupRampGenerator
import wallcrawl.elopenmike.com.core.ai.WarmupSetSpec
import wallcrawl.elopenmike.com.core.model.BarbellPlateCalculator
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SupersetGrouping
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.model.convertWeightForEditing
import wallcrawl.elopenmike.com.core.ui.components.MIN_TOUCH_TARGET
import wallcrawl.elopenmike.com.core.ui.components.stopReasonLabel
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.produceState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.ui.adaptive.COMPACT_MAX_WIDTH
import wallcrawl.elopenmike.com.core.ui.components.ExerciseIllustration
import wallcrawl.elopenmike.com.core.ui.components.WorkoutPhaseLabel
import wallcrawl.elopenmike.com.core.ui.components.GymFloorSetRow
import wallcrawl.elopenmike.com.core.ui.components.restCountdownLabel
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.components.WorkoutTimerPreferencesContent
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun ActiveWorkoutScreen(
    viewModel: ActiveWorkoutViewModel,
    visualProvider: ExerciseVisualProvider,
    onNavigateBack: () -> Unit,
    onWorkoutFinished: (summarySessionId: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: ((String) -> Unit)? = null,
    onEditTemplate: ((String) -> Unit)? = null,
    onLeaveForLater: () -> Unit = onNavigateBack,
    onPersonalize: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by produceState<ActiveWorkoutUiState>(ActiveWorkoutUiState.Loading, viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.uiState.collect { value = it }
        }
    }

    val sessionState = rememberSaveableStateHolder()
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground) {

        when (val state = uiState) {
            is ActiveWorkoutUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is ActiveWorkoutUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    WallCrawlCard(borderColor = MaterialTheme.colorScheme.error) {
                        Text(
                            stringResource(R.string.workout_error_title),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(state.messageRes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.action_try_again),
                            onClick = viewModel::retry
                        )
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.workout_action_go_back),
                            onClick = onNavigateBack
                        )
                    }
                }
            }

            is ActiveWorkoutUiState.Completed -> {
                val fallbackRoutineName = stringResource(R.string.routine_default_name)
                WorkoutSummaryScreen(
                    summary = state.summary,
                    session = state.session,
                    advancedPartialProgram = state.advancedPartialProgram,
                    onDone = { onWorkoutFinished(state.summary.sessionId) },
                    onOpenDetails = onOpenHistory?.let { open -> { open(state.summary.sessionId) } },
                    showPersonalize = state.showPersonalize,
                    onPersonalize = onPersonalize,
                    saveRoutineState = state.saveRoutineState,
                    onSaveAsRoutine = { viewModel.saveCompletedAsRoutine(fallbackRoutineName) },
                    onOpenSavedRoutine = onEditTemplate
                )
            }

            is ActiveWorkoutUiState.Active -> {
                KeepScreenAwakeEffect(enabled = state.timerPreferences.keepScreenAwake)

                // The countdown is derived from the rest deadline, so the UI only has to
                // ask the ViewModel to re-evaluate it; nothing here counts time itself.
                LaunchedEffect(state.restTimer.state) {
                    while (state.restTimer.state is RestTimerState.Running) {
                        delay(REST_TICK_MILLIS)
                        viewModel.onRestTimerTick()
                    }
                }
                LaunchedEffect(state.restTimer.naturalExpirySequence) {
                    if (state.restTimer.naturalExpirySequence > 0L) {
                        viewModel.onRestExpiredObserved(state.restTimer.naturalExpirySequence)
                    }
                }
                LaunchedEffect(state.timerPreferences.restNotificationEnabled, state.restTimer.state) {
                    if (state.restTimer.isRunning) {
                        viewModel.syncRestNotification()
                    }
                }
                LaunchedEffect(state.holdTimer.isTicking) {
                    while (state.holdTimer.isTicking) {
                        delay(HOLD_TICK_MILLIS)
                        viewModel.onHoldTimerTick()
                    }
                }

                sessionState.SaveableStateProvider(state.session.id) {
                    var leaving by rememberSaveable { mutableStateOf(false) }
                    var showTimerSettings by rememberSaveable { mutableStateOf(false) }
                    val snackbarHostState = remember { SnackbarHostState() }
                    BackHandler { if (!state.isSaving) leaving = true }
                    Box(Modifier.fillMaxSize()) {
                        ActiveWorkoutContent(
                            state = state,
                            visualProvider = visualProvider,
                            viewModel = viewModel,
                            snackbarHostState = snackbarHostState,
                            onLeave = { leaving = true },
                            onOpenTimerSettings = { showTimerSettings = true }
                        )
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    if (showTimerSettings) {
                        WorkoutTimerSettingsDialog(
                            preferences = state.timerPreferences,
                            onKeepScreenAwakeChanged = viewModel::setKeepScreenAwake,
                            onHapticAlertsChanged = viewModel::setHapticAlerts,
                            onAudioAlertsChanged = viewModel::setAudioAlerts,
                            onRestNotificationChanged = viewModel::setRestNotificationEnabled,
                            onDismiss = { showTimerSettings = false }
                        )
                    }
                    if (leaving) {
                        LeaveWorkoutSheet(
                            enabled = !state.isSaving,
                            onKeepTraining = { leaving = false },
                            onLeaveForLater = {
                                leaving = false
                                onLeaveForLater()
                            },
                            onDiscardWorkout = {
                                leaving = false
                                viewModel.requestCancel()
                            },
                            onDismiss = { leaving = false }
                        )
                    }
                }

                state.pendingFinish?.let { pending ->
                    FinishConfirmationDialog(
                        openSetCount = pending.openSetCount,
                        isProgram = state.programAssociation?.supportedSnapshot != null && !state.programFinishUnsupported,
                        onConfirm = { viewModel.confirmFinish() },
                        onDismiss = { viewModel.dismissFinishConfirmation() }
                    )
                }

                state.painExclusionOffer?.let { offer ->
                    val name = LocalExerciseVocabulary.current.exerciseName(offer.exerciseId)
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissPainExclusionOffer(offer.exerciseId) },
                        title = { Text(stringResource(R.string.pain_offer_title, name)) },
                        text = {
                            Column {
                                Text(stringResource(R.string.pain_offer_body))
                                if (offer.saveFailed) Text(
                                    stringResource(R.string.profile_exclusion_save_error),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(enabled = !offer.saving, onClick = { viewModel.acceptPainExclusion(offer.exerciseId) }) {
                                Text(stringResource(R.string.pain_offer_accept))
                            }
                        },
                        dismissButton = {
                            TextButton(enabled = !offer.saving, onClick = { viewModel.dismissPainExclusionOffer(offer.exerciseId) }) {
                                Text(stringResource(R.string.pain_offer_decline))
                            }
                        }
                    )
                }

                if (state.isConfirmingDiscard) {
                    DiscardConfirmationDialog(
                        onConfirm = { viewModel.confirmCancel(onNavigateBack) },
                        onDismiss = { viewModel.dismissCancelConfirmation() }
                    )
                }

                SwapExerciseSheet(
                    state = state.swapSheet,
                    weightUnit = state.weightUnit,
                    onSelectCandidate = viewModel::applySubstitution,
                    onRetryFailedSwap = viewModel::retryFailedSubstitution,
                    onReload = viewModel::reloadSwapCandidates,
                    onDismiss = viewModel::dismissSwapSheet
                )

                AddExerciseSheet(
                    state = state.addExerciseSheet,
                    onQueryChange = viewModel::updateAddExerciseQuery,
                    onSelectExercise = viewModel::appendExercise,
                    onDismiss = viewModel::dismissAddExerciseSheet,
                    onSelectMuscle = viewModel::selectAddExerciseMuscleFilter
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveWorkoutContent(
    state: ActiveWorkoutUiState.Active,
    visualProvider: ExerciseVisualProvider,
    viewModel: ActiveWorkoutViewModel,
    snackbarHostState: SnackbarHostState,
    onLeave: () -> Unit,
    onOpenTimerSettings: () -> Unit
) {
    val exercise = state.currentExercise ?: return
    val locale = LocalConfiguration.current.locales[0]
    val vocabulary = LocalExerciseVocabulary.current
    val snackbarScope = rememberCoroutineScope()
    val name = vocabulary.exerciseName(exercise.exerciseId, state.currentCatalogExercise?.name)
    val position = stringResource(R.string.workout_exercise_position,
        LocaleFormatting.formatCount(state.currentExerciseIndex + 1, locale),
        LocaleFormatting.formatCount(state.totalExercises, locale))
    val openOverviewLabel = stringResource(R.string.guided_all_exercises_open)
    val undoLabel = stringResource(R.string.guided_action_undo)
    val exerciseState = rememberSaveableStateHolder()
    var showAllExercises by rememberSaveable { mutableStateOf(false) }
    var showWorkoutTools by rememberSaveable { mutableStateOf(false) }
    val timerButtonLabel = stringResource(R.string.timer_settings_button_accessibility)
    val awakeStateLabel = stringResource(
        if (state.timerPreferences.keepScreenAwake) R.string.timer_settings_screen_awake_on
        else R.string.timer_settings_screen_awake_off
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWideWorkout = maxWidth >= COMPACT_MAX_WIDTH
        Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLeave, enabled = !state.isSaving) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.guided_leave_workout))
            }
            Text(state.session.name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            IconButton(
                onClick = onOpenTimerSettings,
                modifier = Modifier.semantics {
                    contentDescription = timerButtonLabel
                    stateDescription = awakeStateLabel
                }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = if (state.timerPreferences.keepScreenAwake) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            TextButton(onClick = viewModel::requestFinish, enabled = !state.isSaving) {
                Text(stringResource(R.string.workout_action_finish), color = MaterialTheme.colorScheme.onSurface)
            }
        }

        Box(Modifier.padding(horizontal = 20.dp)) {
            WorkoutProgressTrack(
                exercises = state.session.exercises,
                currentExerciseIndex = state.currentExerciseIndex
            )
        }

        exerciseState.SaveableStateProvider(exercise.id) {
            val sets = exercise.sets
            val nextOpen = sets.firstOrNull { !it.isResolved }
            var selectedId by rememberSaveable { mutableStateOf(nextOpen?.id) }
            var awaitingResolution by rememberSaveable { mutableStateOf<String?>(null) }
            var selectFirstWarmup by rememberSaveable { mutableStateOf(false) }
            var showWarmupDialog by rememberSaveable { mutableStateOf(false) }
            var currentLoadDraft by remember(exercise.id) { mutableStateOf(exercise.prescription.targetWeight) }
            val selected = sets.firstOrNull { it.id == selectedId } ?: nextOpen ?: sets.firstOrNull()
            val draftState = rememberSaveableStateHolder()
            var expanded by rememberSaveable { mutableStateOf(false) }
            val thumbnailFocus = remember { FocusRequester() }
            var returnFocus by remember { mutableStateOf(false) }
            val scroll = rememberScrollState()

            val warmupSets = sets.filter { it.type == SetType.WARMUP && !exercise.prescription.purpose.isWorkoutPhase }
            val workSets = sets.filter { it.type != SetType.WARMUP }
            val quickFeedbackSet = state.quickFeedbackSetId?.let { feedbackId ->
                sets.firstOrNull { it.id == feedbackId && it.isCompleted && it.type != SetType.WARMUP }
            }
            val quickFeedbackDisplayNumber = quickFeedbackSet?.let { feedback ->
                val workIndex = workSets.indexOfFirst { it.id == feedback.id }
                if (workIndex >= 0 && warmupSets.isNotEmpty()) workIndex + 1 else feedback.setNumber
            }

            val workingWeightForWarmup = exercise.prescription.targetWeight ?: currentLoadDraft
            val workingRepsForWarmup = exercise.prescription.repRange?.max
                ?: exercise.prescription.repRange?.min
                ?: 8
            val applicableRack = state.userDumbbellRack?.takeIf {
                state.currentCatalogExercise != null &&
                    FirstWeightGuidancePolicy.requiresDumbbellLoad(state.currentCatalogExercise)
            }
            val minBarWeight = if (BarbellPlateCalculator.usesBarbell(state.currentCatalogExercise)) {
                BarbellPlateCalculator.defaultBarWeight(state.weightUnit, state.currentCatalogExercise)
            } else null
            val oneSetRamp = workingWeightForWarmup?.let {
                WarmupRampGenerator.generate(it, workingRepsForWarmup, state.weightUnit, 1, applicableRack, minBarWeight)
            }.orEmpty()
            val twoSetRamp = workingWeightForWarmup?.let {
                WarmupRampGenerator.generate(it, workingRepsForWarmup, state.weightUnit, 2, applicableRack, minBarWeight)
            }.orEmpty()
            val canAddWarmups = exercise.prescription.exerciseType == ExerciseType.WEIGHT_REPS &&
                exercise.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                !exercise.isLegacyMobility &&
                sets.none { it.type == SetType.WARMUP || it.isResolved } &&
                (oneSetRamp.isNotEmpty() || twoSetRamp.isNotEmpty())
            val canRemoveUnloggedWarmups = exercise.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                !exercise.isLegacyMobility &&
                sets.any { it.type == SetType.WARMUP && !it.isResolved }

            LaunchedEffect(state.pendingSelectedSetId, sets) {
                val requested = state.pendingSelectedSetId
                if (requested != null && sets.any { it.id == requested }) {
                    selectedId = requested
                    awaitingResolution = null
                    viewModel.consumeSelectedSetRequest()
                }
            }
            LaunchedEffect(sets, selectFirstWarmup, state.setUpdateError) {
                if (state.setUpdateError != null) {
                    selectFirstWarmup = false
                } else if (selectFirstWarmup) {
                    val firstWarmup = sets.firstOrNull { it.type == SetType.WARMUP && !it.isResolved }
                    if (firstWarmup != null) {
                        selectedId = firstWarmup.id
                        selectFirstWarmup = false
                    }
                } else if (selectedId != null && sets.none { it.id == selectedId }) {
                    selectedId = nextOpen?.id ?: sets.firstOrNull()?.id
                }
            }

            LaunchedEffect(awaitingResolution, selected?.isResolved, state.isSaving, state.setUpdateError, state.painExclusionOffer) {
                if (awaitingResolution != null && !state.isSaving && state.painExclusionOffer == null) {
                    if (state.setUpdateError != null) {
                        awaitingResolution = null
                    } else if (awaitingResolution == selectedId && selected?.isResolved == true) {
                        selectedId = nextOpen?.id
                        awaitingResolution = null
                    }
                }
            }
            LaunchedEffect(state.setUpdateError) {
                if (state.setUpdateError != null) scroll.scrollTo(0)
            }
            LaunchedEffect(expanded) {
                if (!expanded && returnFocus) {
                    thumbnailFocus.requestFocus()
                    returnFocus = false
                }
            }
            val compactDemo = !isWideWorkout && (state.restTimer.isVisible || quickFeedbackSet != null)
            LaunchedEffect(quickFeedbackSet?.id, state.restTimer.isVisible) {
                if (quickFeedbackSet != null || state.restTimer.isVisible) scroll.scrollTo(0)
            }
            val demo: @Composable () -> Unit = {
                val expandLabel = stringResource(R.string.guided_expand_demo, name)
                Box(Modifier.fillMaxSize().focusRequester(thumbnailFocus)
                    .clickable(role = Role.Button) { expanded = true }
                    .clearAndSetSemantics { contentDescription = expandLabel }) {
                    ExerciseIllustration(
                        state.currentCatalogExercise, visualProvider, Modifier.matchParentSize(),
                        showFrameCounter = false, framed = false, thumbnail = compactDemo
                    )
                    if (!compactDemo) Icon(Icons.Default.OpenInFull, null, Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).padding(12.dp).size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            val heading: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = viewModel::previousExercise, enabled = !state.isFirstExercise && !state.isSaving) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.guided_previous_exercise))
                        }
                        Row(
                            Modifier.weight(1f).heightIn(min = MIN_TOUCH_TARGET)
                                .testTag("exercise-position-pill")
                                .clickable(enabled = !state.isSaving, role = Role.Button, onClickLabel = openOverviewLabel) {
                                    showAllExercises = true
                                }
                                .semantics(mergeDescendants = true) {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = "$position, $name"
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(position, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp))
                        }
                        IconButton(onClick = viewModel::nextExercise, enabled = !state.isLastExercise && !state.isSaving) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.workout_action_next))
                        }
                    }
                    state.supersetLabel?.let { label ->
                        Text(stringResource(R.string.superset_group_header, label.groupLetter),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    WorkoutPhaseLabel(exercise.prescription.purpose)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                        if (compactDemo) Box(Modifier.width(84.dp).height(52.dp)) { demo() }
                        IconButton(
                            onClick = { showWorkoutTools = true },
                            enabled = !state.isSaving,
                            modifier = Modifier.testTag("workout-more-actions")
                        ) {
                            Icon(Icons.Default.MoreHoriz, stringResource(R.string.guided_more_actions_title))
                        }
                    }
                    if (wallcrawl.elopenmike.com.core.model.CustomExercise.isCustomId(exercise.exerciseId)) {
                        Text(
                            stringResource(R.string.custom_exercise_unreviewed_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    val effort = exercise.prescription.effortTarget?.let {
                        val min = LocaleFormatting.formatCount(it.minRir, locale)
                        val range = if (it.minRir == it.maxRir) min else stringResource(R.string.prescription_rep_range,
                            min, LocaleFormatting.formatCount(it.maxRir, locale))
                        stringResource(R.string.logger_effort, range)
                    }
                    Text(listOfNotNull(prescriptionTarget(exercise.prescription), effort).joinToString("   ·   "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val context: @Composable () -> Unit = {
                exercise.substitution?.let { substitution ->
                    val plannedName = vocabulary.exerciseName(substitution.plannedExerciseId)
                    Text(
                        text = stringResource(R.string.swap_banner_swapped_from, plannedName),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (state.supersetLabel != null && state.supersetMemberIndices.size >= 2) {
                    SupersetSwitcherRow(
                        state = state,
                        onSelectExercise = viewModel::goToExercise
                    )
                }
                if (exercise.notes.isNotBlank() && exercise.notes != state.currentCatalogExercise?.programming?.coachingSummary) {
                    Text(exercise.notes, style = MaterialTheme.typography.bodyMedium)
                }
                state.previousExerciseNote?.let { priorNote ->
                    PreviousExerciseNoteReminder(
                        note = priorNote,
                        timestamp = state.previousExerciseNoteTimestamp
                    )
                }
                wallcrawl.elopenmike.com.core.ui.components.ConditionExecution(
                    state.session.conditionContext, exercise.exerciseId, exercise.prescription.purpose)
                state.programAssociation?.let { association ->
                    Text(wallcrawl.elopenmike.com.feature.program.positionText(association.position),
                        style = MaterialTheme.typography.labelLarge)
                }
                if (state.programAssociation?.supportedSnapshot != null && !state.programFinishUnsupported) {
                    Text(stringResource(R.string.program_partial_finish), style = MaterialTheme.typography.bodySmall)
                }
                state.programReadError?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::retry) { Text(stringResource(R.string.action_try_again), color = MaterialTheme.colorScheme.onSurface) }
                }
                state.setUpdateError?.let { SetUpdateErrorBanner(it, viewModel::dismissSetUpdateError) }
                if (state.restTimer.isVisible) {
                    RestTimerBar(
                        restTimer = state.restTimer,
                        onAddRest = viewModel::addRestTime,
                        onSkipRest = viewModel::skipRest,
                        onCancelRest = viewModel::cancelRest
                    )
                }
                if (quickFeedbackSet != null && quickFeedbackDisplayNumber != null) {
                    recordedResult(quickFeedbackSet, state.weightUnit.symbol)?.let { result ->
                        Text(
                            stringResource(R.string.logger_saved, LocaleFormatting.formatCount(quickFeedbackDisplayNumber, locale), result),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 4.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = WallCrawlTheme.extendedColors.success
                        )
                    }
                    PostSetFeedbackCard(
                        set = quickFeedbackSet,
                        displayNumber = quickFeedbackDisplayNumber,
                        progressionReadiness = state.progressionReadiness,
                        enabled = !state.isSaving,
                        onRecordFeltManageable = { viewModel.recordFeltManageable(quickFeedbackSet.id, it) },
                        onRecordRir = { viewModel.recordEffort(quickFeedbackSet.id, quickFeedbackSet.rpe, it) },
                        onDismiss = viewModel::dismissQuickFeedback
                    )
                }
            }
            val setSelector: @Composable () -> Unit = {
                if (sets.size > 1) {
                    FlowRow(
                        Modifier.fillMaxWidth().selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (warmupSets.isEmpty() && selected != null) {
                            Text(
                                stringResource(R.string.logger_set_position,
                                    LocaleFormatting.formatCount(selected.setNumber, locale),
                                    LocaleFormatting.formatCount(sets.size, locale)),
                                modifier = Modifier.weight(1f).align(Alignment.CenterVertically).padding(end = 8.dp),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        var warmupOrdinal = 0
                        sets.forEach { set ->
                            val isExtraWarmup = set.type == SetType.WARMUP && !exercise.prescription.purpose.isWorkoutPhase
                            val chipLabel: String
                            val setAccessibilityLabel: String
                            if (isExtraWarmup) {
                                warmupOrdinal += 1
                                val warmupCount = LocaleFormatting.formatCount(warmupOrdinal, locale)
                                chipLabel = stringResource(R.string.live_warmup_chip, warmupCount)
                                setAccessibilityLabel = stringResource(R.string.live_warmup_set_a11y, warmupCount)
                            } else {
                                val displayNumber = if (warmupSets.isEmpty()) set.setNumber
                                    else workSets.indexOfFirst { it.id == set.id } + 1
                                val number = LocaleFormatting.formatCount(displayNumber, locale)
                                chipLabel = number
                                setAccessibilityLabel = stringResource(R.string.set_number, number)
                            }
                            val result = recordedResult(set, state.weightUnit.symbol)
                            val status = listOfNotNull(when {
                                set.isCompleted -> stringResource(R.string.set_completed)
                                set.stopReason != null -> stopReasonLabel(set.stopReason)
                                else -> stringResource(R.string.guided_unlogged)
                            }, result).joinToString(", ")
                            val isSelected = set.id == selected?.id
                            Box(Modifier.sizeIn(minWidth = 50.dp, minHeight = 48.dp)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    RoundedCornerShape(12.dp))
                                .selectable(isSelected, enabled = !state.isSaving, role = Role.RadioButton, onClick = {
                                    selectedId = set.id
                                    awaitingResolution = null
                                }).semantics {
                                    contentDescription = setAccessibilityLabel
                                    stateDescription = status
                                },
                                contentAlignment = Alignment.Center) {
                                Text(when { set.isCompleted -> "✓ $chipLabel"; set.isResolved -> "− $chipLabel"; else -> chipLabel },
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        set.isCompleted -> WallCrawlTheme.extendedColors.success
                                        else -> MaterialTheme.colorScheme.onSurface
                                    })
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                if (quickFeedbackSet == null && state.progressionReadiness != ProgressionFeedbackReadiness.NotApplicable) {
                    ProgressionReadinessHint(state.progressionReadiness)
                }
                if (canRemoveUnloggedWarmups) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        TextButton(
                            onClick = viewModel::removeUnloggedWarmupSets,
                            enabled = !state.isSaving,
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        ) {
                            Text(
                                stringResource(R.string.warmup_ramp_remove),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            val exerciseActions: @Composable () -> Unit = {
                if (state.canSwapCurrentExercise) {
                    TextButton(
                        onClick = viewModel::openSwapSheet,
                        enabled = !state.isSaving,
                        modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.swap_action), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (state.canAddSetsToCurrentExercise) {
                    TextButton(
                        onClick = viewModel::addWorkingSet,
                        enabled = !state.isSaving,
                        modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                    ) {
                        Text(stringResource(R.string.live_add_set), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            val page: @Composable (@Composable () -> Unit, @Composable () -> Unit) -> Unit = { fields, actions ->
                WorkoutPage(
                    modifier = Modifier.fillMaxSize().pointerInput(exercise.id, state.isSaving) {
                        if (state.isSaving) return@pointerInput
                        var distance = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { distance = 0f },
                            onHorizontalDrag = { _, delta -> distance += delta },
                            onDragEnd = {
                                val threshold = 48.dp.toPx()
                                if (distance < -threshold) viewModel.nextExercise()
                                if (distance > threshold) viewModel.previousExercise()
                            }
                        )
                    },
                    scrollState = scroll,
                    useTwoPane = isWideWorkout,
                    compactDemo = compactDemo,
                    heading = heading,
                    demonstration = demo,
                    context = context,
                    controls = {
                        setSelector()
                        fields()
                    },
                    actions = {
                        actions()
                        if (nextOpen == null) {
                            val nextLabel = stringResource(if (state.isLastExercise) R.string.workout_action_finish_workout
                                else R.string.workout_action_next)
                            WallCrawlPrimaryButton(nextLabel,
                                if (state.isLastExercise) viewModel::requestFinish else viewModel::nextExercise,
                                enabled = !state.isSaving)
                        }
                    }
                )
            }
            selected?.let { set ->
                draftState.SaveableStateProvider(set.id) {
                    val workOrdinal = workSets.indexOfFirst { it.id == set.id }
                    val matchedSet = if (set.type == SetType.NORMAL && warmupSets.isNotEmpty() && workOrdinal >= 0) {
                        state.previousSets.filter {
                            it.type == SetType.NORMAL && it.exerciseType == set.exerciseType &&
                                it.isCompleted && it.stopReason == null && it.stoppedAtTimestamp == null
                        }.getOrNull(workOrdinal)
                    } else {
                        state.previousSets.firstOrNull {
                            it.setNumber == set.setNumber && it.type == set.type && it.exerciseType == set.exerciseType &&
                                it.isCompleted && it.stopReason == null && it.stoppedAtTimestamp == null
                        }
                    }
                    val prior = matchedSet ?: state.previousSets.lastOrNull {
                        set.type == SetType.NORMAL && it.type == SetType.NORMAL && it.exerciseType == set.exerciseType &&
                            it.isCompleted && it.stopReason == null && it.stoppedAtTimestamp == null
                    }
                    val comparable = if (prior != null && state.previousWeightUnit != state.weightUnit) {
                        prior.copy(completedWeight = prior.completedWeight?.let {
                            convertWeightForEditing(it, state.previousWeightUnit, state.weightUnit)
                        }, completedAssistanceWeight = prior.completedAssistanceWeight?.let {
                            convertWeightForEditing(it, state.previousWeightUnit, state.weightUnit)
                        })
                    } else prior
                    val precedingWorkSet = if (exercise.prescription.purpose == PrescriptionPurpose.ORDINARY &&
                        !exercise.isLegacyMobility && set.type == SetType.NORMAL) {
                        sets.lastOrNull { it.setNumber < set.setNumber && it.type != SetType.WARMUP }
                            ?.takeIf { it.type == SetType.NORMAL && it.isCompleted && it.stopReason == null &&
                                it.exerciseType == set.exerciseType && (it.completedReps ?: 0) > 0 }
                    } else null
                    val selectedDisplayNumber = if (set.type == SetType.WARMUP && !exercise.prescription.purpose.isWorkoutPhase) {
                        (warmupSets.indexOfFirst { it.id == set.id } + 1).coerceAtLeast(1)
                    } else if (warmupSets.isNotEmpty() && workOrdinal >= 0) {
                        workOrdinal + 1
                    } else set.setNumber
                    val unloggedSetMessage = stringResource(
                        R.string.guided_set_marked_unlogged,
                        LocaleFormatting.formatCount(selectedDisplayNumber, locale)
                    )
                    GymFloorSetRow(
                        set = set, weightUnit = state.weightUnit.symbol, previousSet = comparable,
                        precedingWorkSet = precedingWorkSet,
                        firstWeightGuidance = if (set.type == SetType.NORMAL) state.firstWeightGuidance else
                            FirstWeightGuidance(),
                        prescription = exercise.prescription.takeIf { set.type == SetType.NORMAL },
                        holdTimer = state.holdTimer,
                        defaultUnilateralHold = UnilateralDurationExercises.isDefaultUnilateral(exercise.exerciseId),
                        onStartHoldTimer = { targetSeconds, mode, usePrep, switchSides ->
                            viewModel.startHoldTimer(
                                setId = set.id,
                                targetSeconds = targetSeconds,
                                mode = mode,
                                usePrep = usePrep,
                                switchSides = switchSides
                            )
                        },
                        onSkipHoldPrep = viewModel::skipHoldPrep,
                        onPauseHoldTimer = viewModel::pauseHoldTimer,
                        onResumeHoldTimer = viewModel::resumeHoldTimer,
                        onFinishHoldTimer = viewModel::finishHoldTimer,
                        onResetHoldTimer = viewModel::resetHoldTimer,
                        showPlateHelper = BarbellPlateCalculator.supportsPlateHelper(state.currentCatalogExercise),
                        plateHelperUnit = state.weightUnit,
                        plateHelperDefaultBarWeight = BarbellPlateCalculator.defaultBarWeight(
                            state.weightUnit, state.currentCatalogExercise
                        ),
                        onLoadDraftChanged = if (set.type == SetType.NORMAL) { load ->
                            currentLoadDraft = load
                        } else null,
                        displaySetNumber = selectedDisplayNumber,
                        onCompletionChanged = { values, completed ->
                            val priorOutcome = if (!completed && set.isResolved) set.asRestorableOutcome() else null
                            if (!set.isResolved && completed) awaitingResolution = set.id
                            viewModel.setCompletion(set.id, values, completed, exerciseDisplayName = name)
                            if (priorOutcome != null) {
                                snackbarScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result = snackbarHostState.showSnackbar(
                                        message = unloggedSetMessage,
                                        actionLabel = undoLabel,
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.restoreSetOutcome(set.id, priorOutcome)
                                    }
                                }
                            }
                        },
                        onSkipSet = { reason, partial ->
                            if (!set.isResolved) awaitingResolution = set.id
                            viewModel.skipSet(set.id, reason, partial)
                        },
                        onRecordEffort = { rpe, rir -> viewModel.recordEffort(set.id, rpe, rir) },
                        onRecordFeltManageable = { viewModel.recordFeltManageable(set.id, it) },
                        saving = state.isSaving,
                        extraActions = exerciseActions,
                        layout = { inputs, actions ->
                            page({
                                if (set.type == SetType.WARMUP && !exercise.prescription.purpose.isWorkoutPhase) {
                                    Text(stringResource(R.string.history_warmup), style = MaterialTheme.typography.labelLarge)
                                }
                                comparable?.let { recordedResult(it, state.weightUnit.symbol) }?.let { result ->
                                    Text(stringResource(if (matchedSet == null) R.string.guided_last_working_set else R.string.guided_last_time, result), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                inputs()
                            }, actions)
                        }
                    )
                }
            } ?: page({}, exerciseActions)
            if (showAllExercises) {
                AllExercisesOverviewSheet(
                    exercises = state.session.exercises,
                    currentExerciseIndex = state.currentExerciseIndex,
                    enabled = !state.isSaving,
                    onSelectExercise = { index ->
                        showAllExercises = false
                        viewModel.goToExercise(index)
                    },
                    onDismiss = { showAllExercises = false }
                )
            }
            if (showWorkoutTools) {
                WorkoutToolsSheet(
                    state = state,
                    exercise = exercise,
                    warmupAction = {
                        if (canAddWarmups || state.canAddSetsToCurrentExercise) {
                            TextButton(
                                onClick = {
                                    showWorkoutTools = false
                                    if (canAddWarmups) showWarmupDialog = true
                                    else viewModel.addWarmupSet()
                                },
                                enabled = !state.isSaving,
                                modifier = Modifier
                                    .heightIn(min = MIN_TOUCH_TARGET)
                                    .testTag("unified-warmup-action")
                            ) {
                                Text(stringResource(R.string.guided_warmup_action), color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    },
                    onOpenAddExercise = {
                        showWorkoutTools = false
                        viewModel.openAddExerciseSheet()
                    },
                    onSaveExerciseNotes = { viewModel.updateExerciseNotes(exercise.id, it) },
                    onSaveSessionNotes = viewModel::updateSessionNotes,
                    onDismiss = { showWorkoutTools = false }
                )
            }
            if (showWarmupDialog && canAddWarmups) {
                WarmupRampDialog(
                    oneSetRamp = oneSetRamp,
                    twoSetRamp = twoSetRamp,
                    unitSymbol = state.weightUnit.symbol,
                    onConfirm = { chosenCount ->
                        showWarmupDialog = false
                        selectFirstWarmup = true
                        viewModel.addWarmupSets(chosenCount, workingWeightForWarmup)
                    },
                    onDismiss = { showWarmupDialog = false }
                )
            }
            if (expanded) {
                val dismiss = { returnFocus = true; expanded = false }
                Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    Surface(Modifier.fillMaxSize()) {
                        WorkoutPage(
                            scrollState = rememberScrollState(),
                            useTwoPane = isWideWorkout,
                            compactDemo = false,
                            context = {},
                            actions = {},
                            modifier = Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            heading = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = dismiss) { Text(stringResource(R.string.action_close)) }
                            }
                        }, demonstration = {
                            ExerciseIllustration(state.currentCatalogExercise, visualProvider, Modifier.fillMaxSize())
                        }) {
                            val isCustom = wallcrawl.elopenmike.com.core.model.CustomExercise.isCustomId(exercise.exerciseId)
                            if (isCustom) {
                                Text(
                                    stringResource(R.string.custom_exercise_unreviewed_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    state.currentCatalogExercise?.let(vocabulary::coachingSummary)
                                        ?: stringResource(R.string.custom_exercise_no_setup_notes)
                                )
                                Text(
                                    stringResource(R.string.custom_exercise_detail_disclosure),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(state.currentCatalogExercise?.let(vocabulary::coachingSummary)
                                    ?: stringResource(R.string.exercise_detail_no_programming))
                                if (state.currentCatalogExercise?.let(vocabulary::hasUntranslatedCoachingSummary) == true)
                                    Text(stringResource(R.string.exercise_detail_original_language), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

internal const val WORKOUT_TWO_PANE_TEST_TAG = "workout-two-pane-layout"
internal const val WORKOUT_SINGLE_PANE_TEST_TAG = "workout-single-pane-layout"

/**
 * Only the action strip is fixed. Inputs, guidance and feedback share one scroll so no
 * combination of font scale, prescription and timer state can cover the commit button.
 */
@Composable
private fun WorkoutPage(
    modifier: Modifier,
    scrollState: ScrollState,
    useTwoPane: Boolean,
    compactDemo: Boolean,
    heading: @Composable () -> Unit,
    demonstration: @Composable () -> Unit,
    context: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    controls: @Composable () -> Unit
) {
    Row(modifier.testTag(if (useTwoPane) WORKOUT_TWO_PANE_TEST_TAG else WORKOUT_SINGLE_PANE_TEST_TAG)) {
        if (useTwoPane) {
            Column(
                Modifier.weight(.45f).fillMaxHeight().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                heading()
                Box(Modifier.weight(1f).heightIn(min = 120.dp).fillMaxWidth()) { demonstration() }
            }
        }
        BoxWithConstraints(Modifier.weight(.55f).fillMaxHeight()) {
            val panelColor = MaterialTheme.colorScheme.surfaceContainer
            val maxActionsHeight = maxHeight * .55f
            Column(Modifier.fillMaxSize()) {
                Layout(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
                    content = {
                        Box(Modifier.padding(horizontal = 20.dp)) { if (!useTwoPane) heading() }
                        Box(Modifier.padding(horizontal = 16.dp), propagateMinConstraints = true) {
                            if (!useTwoPane && !compactDemo) demonstration()
                        }
                        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            context()
                        }
                        Column(
                            Modifier.fillMaxWidth().background(panelColor, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) { controls() }
                    }
                ) { (headingSlot, demoSlot, contextSlot, editorSlot), constraints ->
                    val natural = constraints.copy(minHeight = 0)
                    val title = headingSlot.measure(natural)
                    val details = contextSlot.measure(natural)
                    val editor = editorSlot.measure(natural)
                    val gap = 6.dp.roundToPx()
                    val remaining = constraints.minHeight - title.height - details.height - editor.height - gap * 2
                    val demoHeight = if (useTwoPane || compactDemo) 0 else remaining.coerceAtLeast(120.dp.roundToPx())
                    val demo = demoSlot.measure(Constraints.fixed(constraints.maxWidth, demoHeight))
                    val detailsTop = title.height + demoHeight + gap
                    val editorTop = maxOf(detailsTop + details.height + gap, constraints.minHeight - editor.height)
                    layout(constraints.maxWidth, editorTop + editor.height) {
                        title.placeRelative(0, 0)
                        demo.placeRelative(0, title.height)
                        details.placeRelative(0, detailsTop)
                        editor.placeRelative(0, editorTop)
                    }
                }
                Column(
                    Modifier.fillMaxWidth().background(panelColor)
                        .heightIn(max = maxActionsHeight).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) { actions() }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestTimerBar(
    restTimer: RestTimerUiState,
    onAddRest: () -> Unit,
    onSkipRest: () -> Unit,
    onCancelRest: () -> Unit
) {
    val countdown = restCountdownLabel(restTimer.remainingSeconds)
    val label = if (restTimer.isRunning) stringResource(R.string.rest_running, countdown) else stringResource(R.string.rest_finished)
    val spoken = if (restTimer.isRunning) stringResource(R.string.rest_remaining_accessibility, countdown) else label
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center
        ) {
            Column(Modifier.align(Alignment.CenterVertically).clearAndSetSemantics { contentDescription = spoken }) {
                if (restTimer.isRunning) {
                    Text(
                        stringResource(R.string.guided_rest),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        countdown,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            TextButton(
                onClick = onAddRest,
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Text(stringResource(R.string.rest_add_thirty), color = MaterialTheme.colorScheme.onSurface)
            }
            if (restTimer.isRunning) {
                TextButton(
                    onClick = onSkipRest,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                ) {
                    Text(stringResource(R.string.rest_skip), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            IconButton(
                onClick = onCancelRest,
                modifier = Modifier.sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.guided_dismiss_timer),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (restTimer.isRunning) {
            LinearProgressIndicator(
                progress = { restTimer.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .testTag("rest-timer-progress"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
private fun PostSetFeedbackCard(
    set: WorkoutSet,
    displayNumber: Int,
    progressionReadiness: ProgressionFeedbackReadiness,
    enabled: Boolean,
    onRecordFeltManageable: (Boolean) -> Unit,
    onRecordRir: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("post-set-feedback-card"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PostSetFeedbackControls(
                set = set,
                displayNumber = displayNumber,
                progressionReadiness = progressionReadiness,
                enabled = enabled,
                onRecordFeltManageable = onRecordFeltManageable,
                onRecordRir = onRecordRir,
                onDismiss = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostSetFeedbackControls(
    set: WorkoutSet,
    displayNumber: Int,
    progressionReadiness: ProgressionFeedbackReadiness,
    enabled: Boolean,
    onRecordFeltManageable: (Boolean) -> Unit,
    onRecordRir: (Int?) -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    val locale = LocalConfiguration.current.locales[0]
    val setNumber = LocaleFormatting.formatCount(displayNumber, locale)
    var showRirHelp by rememberSaveable(set.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.post_set_feedback_heading, setNumber),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showRirHelp = !showRirHelp },
                modifier = Modifier.sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.guided_effort_help_toggle),
                    tint = if (showRirHelp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.post_set_feedback_dismiss),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (showRirHelp) {
            Text(
                text = stringResource(R.string.guided_rir_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.set_felt_manageable),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            listOf(true to R.string.answer_yes, false to R.string.answer_no).forEach { (answer, labelRes) ->
                val label = stringResource(labelRes)
                val description = stringResource(R.string.set_manageable_accessibility, setNumber, label)
                FilterChip(
                    selected = set.feltManageable == answer,
                    enabled = enabled,
                    onClick = { onRecordFeltManageable(answer) },
                    label = { Text(label, color = LocalContentColor.current) },
                    modifier = Modifier
                        .heightIn(min = MIN_TOUCH_TARGET)
                        .semantics { contentDescription = description }
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.logger_reserve_question),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
            (0..5).forEach { value ->
                val valueText = LocaleFormatting.formatCount(value, locale)
                val description = stringResource(R.string.effort_rir_accessibility, valueText, setNumber)
                FilterChip(
                    selected = set.rir == value,
                    enabled = enabled,
                    onClick = { onRecordRir(if (set.rir == value) null else value) },
                    label = { Text(valueText, color = LocalContentColor.current) },
                    modifier = Modifier
                        .sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
                        .semantics { contentDescription = description }
                )
            }
        }
        if (progressionReadiness != ProgressionFeedbackReadiness.NotApplicable) {
            ProgressionReadinessHint(progressionReadiness)
        }
    }
}

@Composable
private fun ProgressionReadinessHint(readiness: ProgressionFeedbackReadiness) {
    val locale = LocalConfiguration.current.locales[0]
    val text = when (readiness) {
        ProgressionFeedbackReadiness.NotApplicable -> return
        is ProgressionFeedbackReadiness.NeedsFeedback -> when {
            readiness.missingManageableCount > 0 && readiness.missingEffortCount > 0 ->
                stringResource(R.string.progression_readiness_missing_both)
            readiness.missingManageableCount > 0 ->
                stringResource(R.string.progression_readiness_missing_manageable)
            else ->
                stringResource(R.string.progression_readiness_missing_effort)
        }
        is ProgressionFeedbackReadiness.RecordedQualifying -> if (readiness.allWorkSetsCompleted) {
            stringResource(
                R.string.progression_readiness_recorded_all,
                LocaleFormatting.formatCount(readiness.totalWorkSets, locale)
            )
        } else {
            stringResource(
                R.string.progression_readiness_recorded_partial,
                LocaleFormatting.formatCount(readiness.completedWorkSets, locale),
                LocaleFormatting.formatCount(readiness.totalWorkSets, locale)
            )
        }
        is ProgressionFeedbackReadiness.RecordedHoldExpected ->
            stringResource(R.string.progression_readiness_hold_expected)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WarmupRampDialog(
    oneSetRamp: List<WarmupSetSpec>,
    twoSetRamp: List<WarmupSetSpec>,
    unitSymbol: String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val canOfferTwo = twoSetRamp.size == 2
    var chosenCount by rememberSaveable(canOfferTwo) { mutableIntStateOf(if (canOfferTwo) 2 else 1) }
    val preview = if (chosenCount == 2 && canOfferTwo) twoSetRamp else oneSetRamp.ifEmpty { twoSetRamp }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.warmup_ramp_dialog_title),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.warmup_ramp_dialog_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (canOfferTwo) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = chosenCount == 1,
                            onClick = { chosenCount = 1 },
                            label = { Text(stringResource(R.string.warmup_ramp_count_one)) },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                        FilterChip(
                            selected = chosenCount == 2,
                            onClick = { chosenCount = 2 },
                            label = { Text(stringResource(R.string.warmup_ramp_count_two)) },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                    }
                }
                preview.forEachIndexed { index, spec ->
                    val ordinal = LocaleFormatting.formatCount(index + 1, locale)
                    val weight = LocaleFormatting.formatMeasurement(spec.targetWeight, locale)
                    val reps = LocaleFormatting.formatCount(spec.targetReps, locale)
                    Text(
                        text = stringResource(R.string.warmup_ramp_preview_row, ordinal, weight, unitSymbol, reps),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(chosenCount) },
                enabled = preview.isNotEmpty(),
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Text(stringResource(R.string.editor_action_apply))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Keeps the screen awake strictly while this active workout is in composition and the user
 * enabled the preference; restores the prior View state immediately on toggle-off or exit.
 */
@Composable
internal fun KeepScreenAwakeEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val previous = view.keepScreenOn
        if (enabled) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }
}

@Composable
private fun WorkoutTimerSettingsDialog(
    preferences: wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences,
    onKeepScreenAwakeChanged: (Boolean) -> Unit,
    onHapticAlertsChanged: (Boolean) -> Unit,
    onAudioAlertsChanged: (Boolean) -> Unit,
    onRestNotificationChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.timer_settings_dialog_title),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WorkoutTimerPreferencesContent(
                    preferences = preferences,
                    onKeepScreenAwakeChanged = onKeepScreenAwakeChanged,
                    onHapticAlertsChanged = onHapticAlertsChanged,
                    onAudioAlertsChanged = onAudioAlertsChanged,
                    onRestNotificationChanged = onRestNotificationChanged
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_close),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Finishing with work still open is confirmed first, and the confirmation says exactly
 * how much is unlogged so nothing incomplete is silently recorded as a finished session.
 */
@Composable
private fun FinishConfirmationDialog(
    openSetCount: Int,
    isProgram: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val openSets = LocaleFormatting.formatCount(openSetCount, locale)
    val title = pluralStringResource(R.plurals.finish_confirm_title, openSetCount, openSets)
    val body = pluralStringResource(R.plurals.finish_confirm_body, openSetCount, openSets)
    val programExplanation = if (isProgram) stringResource(R.string.program_partial_finish) else null
    val confirmLabel = stringResource(R.string.finish_confirm_action)
    val keepLabel = stringResource(R.string.finish_confirm_keep_going)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                programExplanation?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(keepLabel, color = MaterialTheme.colorScheme.onSurface) }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
private fun DiscardConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.discard_confirm_title),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                stringResource(R.string.discard_confirm_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    stringResource(R.string.discard_confirm_action),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(R.string.discard_confirm_keep),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/** The compact prescribed target for this exercise, written for the reader. */
@Composable
private fun prescriptionTarget(
    prescription: wallcrawl.elopenmike.com.core.model.ExercisePrescription
): String {
    val locale = LocalConfiguration.current.locales[0]
    val sets = LocaleFormatting.formatCount(prescription.targetSets, locale)
    val target = when (prescription.exerciseType) {
        ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS,
        ExerciseType.ASSISTED_BODYWEIGHT -> {
            val range = prescription.repRange
            val reps = when {
                range == null -> ""
                range.min == range.max -> LocaleFormatting.formatCount(range.min, locale)
                else -> stringResource(
                    R.string.prescription_rep_range,
                    LocaleFormatting.formatCount(range.min, locale),
                    LocaleFormatting.formatCount(range.max, locale)
                )
            }
            stringResource(R.string.prescription_sets_by_reps, sets, reps)
        }

        ExerciseType.DURATION -> stringResource(
            R.string.prescription_sets_by_reps,
            sets,
            stringResource(
                R.string.prescription_seconds,
                LocaleFormatting.formatCount(prescription.targetDurationSeconds ?: 0, locale)
            )
        )

        ExerciseType.DISTANCE_DURATION -> listOfNotNull(
            pluralStringResource(R.plurals.count_sets, prescription.targetSets, sets),
            prescription.targetDistanceMeters?.let {
                stringResource(
                    R.string.prescription_meters,
                    LocaleFormatting.formatMeasurement(it, locale)
                )
            },
            prescription.targetDurationSeconds?.let {
                stringResource(
                    R.string.prescription_seconds,
                    LocaleFormatting.formatCount(it, locale)
                )
            }
        ).joinToString(stringResource(R.string.detail_separator))
    }
    return prescription.holdSeconds?.let { value ->
        stringResource(R.string.workout_target_with_hold, target, LocaleFormatting.formatCount(value, locale))
    } ?: target
}

/**
 * A rejected set update (e.g. an explicit but invalid completion attempt) is
 * recoverable, not terminal: it surfaces here, dismissible, instead of replacing the
 * active workout with a full-screen error.
 */
@Composable
private fun SetUpdateErrorBanner(@StringRes messageRes: Int, onDismiss: () -> Unit) {
    WallCrawlCard(
        cornerRadius = 12.dp,
        contentPadding = 12.dp,
        borderColor = MaterialTheme.colorScheme.error
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(messageRes),
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.workout_dismiss_error),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PreviousPerformanceCard(
    sets: List<WorkoutSet>,
    completedAtTimestamp: Long?,
    weightUnit: String
) {
    val locale = LocalConfiguration.current.locales[0]
    WallCrawlCard(
        cornerRadius = 12.dp,
        contentPadding = 12.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.workout_previous_session),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        completedAtTimestamp?.let { timestamp ->
            Text(
                text = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                    .format(Date(timestamp)),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        sets.forEach { set ->
            val result = recordedResult(set, weightUnit) ?: return@forEach
            Text(
                text = stringResource(R.string.previous_entry, result),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun recordedResult(set: WorkoutSet, weightUnit: String): String? {
    val locale = LocalConfiguration.current.locales[0]
    val detailSeparator = stringResource(R.string.detail_separator)
    return when (set.exerciseType) {
        ExerciseType.WEIGHT_REPS -> {
            val reps = set.completedReps ?: return null
            stringResource(
                R.string.previous_weight_reps,
                set.completedWeight?.let {
                    stringResource(
                        R.string.previous_load,
                        LocaleFormatting.formatMeasurement(it, locale),
                        weightUnit
                    )
                } ?: stringResource(R.string.previous_no_load),
                LocaleFormatting.formatCount(reps, locale)
            )
        }
        ExerciseType.BODYWEIGHT_REPS -> stringResource(
            R.string.previous_bodyweight_reps,
            LocaleFormatting.formatCount(set.completedReps ?: return null, locale)
        )
        ExerciseType.ASSISTED_BODYWEIGHT -> {
            val assistance = set.completedAssistanceWeight?.let {
                stringResource(
                    R.string.previous_assistance,
                    LocaleFormatting.formatMeasurement(it, locale),
                    weightUnit
                )
            } ?: stringResource(R.string.previous_assistance_missing)
            stringResource(
                R.string.previous_weight_reps,
                assistance,
                LocaleFormatting.formatCount(set.completedReps ?: return null, locale)
            )
        }
        ExerciseType.DURATION -> stringResource(
            R.string.prescription_seconds,
            LocaleFormatting.formatCount(
                set.completedDurationSeconds ?: return null,
                locale
            )
        )
        ExerciseType.DISTANCE_DURATION -> listOfNotNull(
            set.completedDistanceMeters?.let {
                stringResource(
                    R.string.prescription_meters,
                    LocaleFormatting.formatMeasurement(it, locale)
                )
            },
            set.completedDurationSeconds?.let {
                stringResource(
                    R.string.prescription_seconds,
                    LocaleFormatting.formatCount(it, locale)
                )
            }
        ).joinToString(detailSeparator).ifBlank { return null }
    }
}

/** How often the visible countdown re-derives itself from the rest deadline. */
private const val REST_TICK_MILLIS = 250L

/** How often the live hold timer re-derives itself from the monotonic clock. */
private const val HOLD_TICK_MILLIS = 100L

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupersetSwitcherRow(
    state: ActiveWorkoutUiState.Active,
    onSelectExercise: (Int) -> Unit
) {
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val labels = SupersetGrouping.labelsFor(state.session.exercises.map { it.supersetGroupId })
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        state.supersetMemberIndices.forEach { index ->
            val member = state.session.exercises.getOrNull(index) ?: return@forEach
            val memberTag = labels.getOrNull(index)?.shortTag.orEmpty()
            val memberName = vocabulary.exerciseName(member.exerciseId)
            val doneCount = LocaleFormatting.formatCount(member.sets.count { it.isResolved }, locale)
            val totalCount = LocaleFormatting.formatCount(member.sets.size, locale)
            FilterChip(
                selected = index == state.currentExerciseIndex,
                enabled = !state.isSaving,
                onClick = { onSelectExercise(index) },
                label = {
                    Text(
                        "$memberTag · $memberName ($doneCount/$totalCount)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun PreviousExerciseNoteReminder(
    note: String,
    timestamp: Long?
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateLabel = timestamp?.let {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(it))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = if (dateLabel != null) {
                stringResource(R.string.workout_notes_previous_title, dateLabel)
            } else {
                stringResource(R.string.workout_notes_previous_no_date)
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveNotesSection(
    exerciseId: String,
    exerciseNotes: String,
    catalogSummary: String?,
    sessionNotes: String,
    isSaving: Boolean,
    onSaveExerciseNotes: (String) -> Unit,
    onSaveSessionNotes: (String) -> Unit
) {
    val effectiveExerciseNote = if (exerciseNotes == catalogSummary) "" else exerciseNotes
    var exerciseEditorOpen by rememberSaveable(exerciseId) { mutableStateOf(false) }
    var exerciseDraft by rememberSaveable(exerciseId) { mutableStateOf(effectiveExerciseNote) }
    var sessionEditorOpen by rememberSaveable { mutableStateOf(false) }
    var sessionDraft by rememberSaveable { mutableStateOf(sessionNotes) }

    LaunchedEffect(effectiveExerciseNote, exerciseEditorOpen) {
        if (!exerciseEditorOpen) exerciseDraft = effectiveExerciseNote
    }
    LaunchedEffect(sessionNotes, sessionEditorOpen) {
        if (!sessionEditorOpen) sessionDraft = sessionNotes
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = {
                    if (!exerciseEditorOpen) exerciseDraft = effectiveExerciseNote
                    exerciseEditorOpen = !exerciseEditorOpen
                },
                enabled = !isSaving
            ) {
                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(
                        if (effectiveExerciseNote.isBlank()) R.string.workout_notes_exercise_add
                        else R.string.workout_notes_exercise_edit
                    )
                )
            }
            TextButton(
                onClick = {
                    if (!sessionEditorOpen) sessionDraft = sessionNotes
                    sessionEditorOpen = !sessionEditorOpen
                },
                enabled = !isSaving
            ) {
                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(
                        if (sessionNotes.isBlank()) R.string.workout_notes_session_add
                        else R.string.workout_notes_session_edit
                    )
                )
            }
        }

        if (exerciseEditorOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = exerciseDraft,
                    onValueChange = { exerciseDraft = it.take(WorkoutTemplate.MAX_EXERCISE_NOTES_LENGTH) },
                    enabled = !isSaving,
                    label = { Text(stringResource(R.string.workout_notes_exercise_edit)) },
                    placeholder = { Text(stringResource(R.string.workout_notes_exercise_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            exerciseDraft = effectiveExerciseNote
                            exerciseEditorOpen = false
                        },
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            onSaveExerciseNotes(exerciseDraft)
                            exerciseEditorOpen = false
                        },
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.workout_notes_save))
                    }
                }
            }
        }

        if (sessionEditorOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = sessionDraft,
                    onValueChange = { sessionDraft = it.take(WorkoutTemplate.MAX_NOTES_LENGTH) },
                    enabled = !isSaving,
                    label = { Text(stringResource(R.string.workout_notes_session_edit)) },
                    placeholder = { Text(stringResource(R.string.workout_notes_session_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            sessionDraft = sessionNotes
                            sessionEditorOpen = false
                        },
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            onSaveSessionNotes(sessionDraft)
                            sessionEditorOpen = false
                        },
                        enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.workout_notes_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutProgressTrack(
    exercises: List<WorkoutExercise>,
    currentExerciseIndex: Int
) {
    if (exercises.isEmpty()) return
    val locale = LocalConfiguration.current.locales[0]
    val completedExercises = exercises.count { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.isResolved } }
    val progressDescription = stringResource(
        R.string.guided_workout_progress_accessibility,
        LocaleFormatting.formatCount(completedExercises, locale),
        LocaleFormatting.formatCount(exercises.size, locale)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("workout-progress-track")
            .clearAndSetSemantics { contentDescription = progressDescription },
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        exercises.forEachIndexed { index, ex ->
            val totalSets = ex.sets.size.coerceAtLeast(1)
            val resolvedSets = ex.sets.count { it.isResolved }
            val isCompleted = ex.sets.isNotEmpty() && resolvedSets == ex.sets.size
            val isCurrent = index == currentExerciseIndex
            val trackColor = if (isCurrent) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
            val fillFraction = when {
                isCompleted -> 1f
                isCurrent -> (resolvedSets.toFloat() / totalSets.toFloat()).coerceAtLeast(0.25f)
                resolvedSets > 0 -> (resolvedSets.toFloat() / totalSets.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            val fillColor = when {
                isCompleted || isCurrent -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(trackColor)
            ) {
                if (fillFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillFraction)
                            .clip(RoundedCornerShape(2.dp))
                            .background(fillColor)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AllExercisesOverviewSheet(
    exercises: List<WorkoutExercise>,
    currentExerciseIndex: Int,
    enabled: Boolean,
    onSelectExercise: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val supersetLabels = SupersetGrouping.labelsFor(exercises.map { it.supersetGroupId })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = true,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("all-exercises-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.guided_all_exercises_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(exercises, key = { _, ex -> ex.id }) { index, ex ->
                    val isCurrent = index == currentExerciseIndex
                    val completedCount = ex.sets.count { it.isCompleted }
                    val allResolved = ex.sets.isNotEmpty() && ex.sets.all { it.isResolved }
                    val totalCount = ex.sets.size
                    val exerciseName = vocabulary.exerciseName(ex.exerciseId)
                    val supersetLabel = supersetLabels.getOrNull(index)
                    val setsCountLabel = stringResource(
                        R.string.guided_all_exercises_sets_count,
                        LocaleFormatting.formatCount(completedCount, locale),
                        LocaleFormatting.formatCount(totalCount, locale)
                    )
                    val containerColor = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    val contentColor = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val secondaryTextColor = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val border = if (isCurrent) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    }
                    Surface(
                        onClick = { onSelectExercise(index) },
                        enabled = enabled,
                        shape = RoundedCornerShape(12.dp),
                        color = containerColor,
                        contentColor = contentColor,
                        border = border,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("all-exercises-item-$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (allResolved) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = LocaleFormatting.formatCount(index + 1, locale),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = exerciseName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = setsCountLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = secondaryTextColor,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    if (supersetLabel != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = stringResource(R.string.superset_badge, supersetLabel.shortTag),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (isCurrent) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.guided_all_exercises_current),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutToolsSheet(
    state: ActiveWorkoutUiState.Active,
    exercise: WorkoutExercise,
    warmupAction: @Composable () -> Unit,
    onOpenAddExercise: () -> Unit,
    onSaveExerciseNotes: (String) -> Unit,
    onSaveSessionNotes: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = true,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("workout-tools-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.guided_more_actions_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
            warmupAction()
            if (state.canAppendExerciseToSession) {
                WallCrawlOutlinedButton(
                    text = stringResource(R.string.live_add_exercise),
                    onClick = onOpenAddExercise,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            LiveNotesSection(
                exerciseId = exercise.id,
                exerciseNotes = exercise.notes,
                catalogSummary = state.currentCatalogExercise?.programming?.coachingSummary,
                sessionNotes = state.session.notes,
                isSaving = state.isSaving || state.isSavingNote,
                onSaveExerciseNotes = onSaveExerciseNotes,
                onSaveSessionNotes = onSaveSessionNotes
            )
            if (state.previousSets.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                var showHistory by rememberSaveable(exercise.id) { mutableStateOf(true) }
                TextButton(
                    onClick = { showHistory = !showHistory },
                    modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                ) {
                    Icon(Icons.Default.History, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (showHistory) R.string.guided_hide_previous_workout
                            else R.string.guided_show_previous_workout
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (showHistory) {
                    PreviousPerformanceCard(
                        sets = state.previousSets,
                        completedAtTimestamp = state.previousSessionTimestamp,
                        weightUnit = state.previousWeightUnit.symbol
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaveWorkoutSheet(
    enabled: Boolean,
    onKeepTraining: () -> Unit,
    onLeaveForLater: () -> Unit,
    onDiscardWorkout: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = true,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("leave-workout-sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.guided_leave_workout),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
            Text(
                text = stringResource(R.string.guided_leave_workout_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            WallCrawlPrimaryButton(
                text = stringResource(R.string.guided_keep_training),
                onClick = onKeepTraining
            )
            WallCrawlOutlinedButton(
                text = stringResource(R.string.guided_resume_later),
                onClick = onLeaveForLater,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(
                onClick = onDiscardWorkout,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Text(
                    text = stringResource(R.string.guided_discard_workout),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun WorkoutSet.asRestorableOutcome(): SetPerformanceInput = SetPerformanceInput(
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
