package wallcrawl.elopenmike.com.feature.history

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.StateFlow
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ai.ProgramViolationCode
import wallcrawl.elopenmike.com.core.database.repository.HistoricalSessionHeader
import wallcrawl.elopenmike.com.core.database.repository.HistoricalSourceKey
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryDetail
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WorkoutPhaseLabel
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.localization.recordedDeloadRes
import wallcrawl.elopenmike.com.core.ui.localization.recordedProgressionText
import wallcrawl.elopenmike.com.core.ui.localization.workoutRankingNotice
import wallcrawl.elopenmike.com.core.ui.theme.SuccessGreen
import wallcrawl.elopenmike.com.core.ui.theme.SuccessGreenDeep
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState
import wallcrawl.elopenmike.com.feature.workout.substitutionReasonRes

@Composable
fun WorkoutHistoryDetailScreen(
    viewModel: WorkoutHistoryDetailViewModel,
    onBack: () -> Unit,
    onEditTemplate: ((String) -> Unit)? = null
) {
    val state by resumedHistoryState(viewModel.uiState, WorkoutHistoryDetailUiState.Loading)
    val saveRoutineState by viewModel.saveRoutineState.collectAsState()
    val fallbackName = stringResource(R.string.routine_default_name)
    WorkoutHistoryDetailScreen(
        state = state,
        onRetry = viewModel::retry,
        onBack = onBack,
        saveRoutineState = saveRoutineState,
        onSaveAsRoutine = { viewModel.saveAsRoutine(fallbackName) },
        onOpenSavedRoutine = onEditTemplate
    )
}

@Composable
fun WorkoutHistoryListScreen(
    viewModel: WorkoutHistoryListViewModel,
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by resumedHistoryState(viewModel.uiState, WorkoutHistoryListUiState.Loading)
    WorkoutHistoryListScreen(state, onOpenSession, onBack, viewModel::retry, viewModel::older, viewModel::newer)
}

@Composable
private fun <T> resumedHistoryState(flow: StateFlow<T>, loading: T): State<T> {
    val owner = LocalLifecycleOwner.current
    return produceState(loading, flow, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                flow.collect { value = it }
            } finally {
                value = loading
            }
        }
    }
}

@Composable
fun WorkoutHistoryListScreen(
    state: WorkoutHistoryListUiState,
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOlder: () -> Unit,
    onNewer: () -> Unit
) {
    HistoryScaffold(R.string.history_title, onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("history-list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (state) {
                WorkoutHistoryListUiState.Loading -> {
                    item(key = "loading") {
                        HistoryLoadingBlock()
                    }
                }

                is WorkoutHistoryListUiState.ReadError -> {
                    item(key = "error") {
                        HistoryErrorCard(
                            messageRes = R.string.history_error,
                            onRetry = onRetry,
                            secondaryAction = if (state.page > 0) {
                                R.string.history_newer to onNewer
                            } else {
                                null
                            }
                        )
                    }
                }

                is WorkoutHistoryListUiState.Loaded -> {
                    if (state.sessions.isEmpty()) {
                        item(key = "empty") {
                            HistoryEmptyCard(
                                onNewer = if (state.page > 0) onNewer else null
                            )
                        }
                    } else {
                        item(key = "count-header") {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.ux_history_workout_count,
                                    state.sessions.size,
                                    count(state.sessions.size)
                                ),
                                style = MaterialTheme.typography.labelLarge.withTabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.sessions.forEach { session ->
                            item(key = session.id) {
                                HistorySessionCard(
                                    session = session,
                                    onClick = { onOpenSession(session.id) }
                                )
                            }
                        }
                        if (state.hasOlder) {
                            item(key = "load-older") {
                                WallCrawlOutlinedButton(
                                    text = stringResource(
                                        if (state.isLoadingOlder) R.string.ux_history_loading_older
                                        else R.string.ux_history_load_older
                                    ),
                                    onClick = onOlder,
                                    enabled = !state.isLoadingOlder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("history-load-older")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySessionCard(
    session: WorkoutHistoryEntry,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { role = Role.Button },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = session.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${date(session.completedAtTimestamp)} · ${minutes(session.actualDurationMinutes)}",
                    style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryEmptyCard(onNewer: (() -> Unit)?) {
    WallCrawlCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = stringResource(R.string.ux_history_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.ux_history_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (onNewer != null) {
                WallCrawlOutlinedButton(
                    text = stringResource(R.string.history_newer),
                    onClick = onNewer,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun HistoryLoadingBlock() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.history_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HistoryErrorCard(
    @StringRes messageRes: Int,
    onRetry: () -> Unit,
    secondaryAction: Pair<Int, () -> Unit>? = null
) {
    WallCrawlCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            WallCrawlPrimaryButton(
                text = stringResource(R.string.history_retry),
                onClick = onRetry
            )
            secondaryAction?.let { (labelRes, action) ->
                WallCrawlOutlinedButton(
                    text = stringResource(labelRes),
                    onClick = action,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun WorkoutHistoryDetailScreen(
    state: WorkoutHistoryDetailUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    saveRoutineState: SaveRoutineState = SaveRoutineState.Idle,
    onSaveAsRoutine: (() -> Unit)? = null,
    onOpenSavedRoutine: ((String) -> Unit)? = null
) {
    val sessionKey = (state as? WorkoutHistoryDetailUiState.Loaded)?.detail?.session?.id
    var auditExpanded by rememberSaveable(sessionKey) { mutableStateOf(false) }
    var technicalExpanded by rememberSaveable(sessionKey) { mutableStateOf(false) }
    val successAccent = historySuccessColor()

    HistoryScaffold(R.string.history_detail_title, onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("history-detail"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (state) {
                WorkoutHistoryDetailUiState.Loading -> {
                    item(key = "loading") { HistoryLoadingBlock() }
                }

                WorkoutHistoryDetailUiState.Missing -> {
                    item(key = "missing") {
                        WallCrawlCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        ) {
                            Text(
                                text = stringResource(R.string.history_missing),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                WorkoutHistoryDetailUiState.ReadError -> {
                    item(key = "error") {
                        HistoryErrorCard(messageRes = R.string.history_error, onRetry = onRetry)
                    }
                }

                is WorkoutHistoryDetailUiState.Unsupported -> {
                    item(key = "unsupported") {
                        WallCrawlCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.history_unsupported),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = state.session.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                HistoryField(
                                    R.string.history_status,
                                    stringResource(sessionStatusRes(state.session.status))
                                )
                            }
                        }
                    }
                }

                is WorkoutHistoryDetailUiState.Loaded -> {
                    state.detail.programAssociation?.let { association ->
                        item(key = "program-association") {
                            WallCrawlCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = MaterialTheme.colorScheme.outlineVariant
                            ) {
                                wallcrawl.elopenmike.com.feature.program.ProgramAssociationText(association)
                            }
                        }
                    }

                    item(key = "session-hero") {
                        SessionSummaryHeroCard(
                            detail = state.detail,
                            saveRoutineState = saveRoutineState,
                            onSaveAsRoutine = onSaveAsRoutine,
                            onOpenSavedRoutine = onOpenSavedRoutine
                        )
                    }

                    state.detail.session.conditionContext?.let { context ->
                        item(key = "recorded-conditions") {
                            WallCrawlCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = MaterialTheme.colorScheme.outlineVariant
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    wallcrawl.elopenmike.com.core.ui.components.RecordedConditions(context)
                                }
                            }
                        }
                    }

                    val sortedExercises = state.detail.session.exercises.sortedWith(
                        compareBy({ it.orderIndex }, { it.id })
                    )
                    val supersetLabels = SupersetGrouping.labelsFor(sortedExercises.map { it.supersetGroupId })

                    if (sortedExercises.isNotEmpty()) {
                        item(key = "exercises-header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.ux_history_exercises_heading),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { heading() }
                                )
                                Text(
                                    text = count(sortedExercises.size),
                                    style = MaterialTheme.typography.labelLarge.withTabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    sortedExercises.forEachIndexed { exerciseIdx, exercise ->
                        item(key = "exercise-${exercise.id}") {
                            ExerciseHistoryCard(
                                exercise = exercise,
                                detail = state.detail,
                                supersetLabel = supersetLabels[exerciseIdx],
                                successAccent = successAccent
                            )
                        }
                    }

                    if (state.reasons?.unsupportedIdentities?.isNotEmpty() == true) {
                        item(key = "unsupported-reasons-notice") {
                            WallCrawlCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = MaterialTheme.colorScheme.outlineVariant
                            ) {
                                Text(
                                    text = stringResource(R.string.history_unsupported_details),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "audit-toggle") {
                        ExpandableDrawerToggle(
                            title = stringResource(R.string.ux_history_comparison_and_recommendation),
                            subtitle = stringResource(R.string.ux_history_comparison_and_recommendation_subtitle),
                            expanded = auditExpanded,
                            onToggle = { auditExpanded = !auditExpanded },
                            modifier = Modifier.testTag("history-audit-toggle")
                        )
                    }

                    if (auditExpanded) {
                        auditComparisonAndRecommendationDetails(
                            detail = state.detail,
                            reasons = state.reasons,
                            sortedExercises = sortedExercises
                        )
                    }

                    item(key = "technical-toggle") {
                        ExpandableDrawerToggle(
                            title = stringResource(R.string.history_technical),
                            subtitle = stringResource(R.string.ux_history_technical_subtitle),
                            expanded = technicalExpanded,
                            onToggle = { technicalExpanded = !technicalExpanded },
                            modifier = Modifier.testTag("history-technical-toggle")
                        )
                    }

                    if (technicalExpanded) {
                        technicalDetails(state.detail, state.reasons)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScaffold(
    @StringRes title: Int,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionSummaryHeroCard(
    detail: WorkoutHistoryDetail,
    saveRoutineState: SaveRoutineState,
    onSaveAsRoutine: (() -> Unit)?,
    onOpenSavedRoutine: ((String) -> Unit)?
) {
    val session = detail.session
    val summary = detail.summary
    val vocabulary = LocalExerciseVocabulary.current

    WallCrawlCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = session.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactPill(
                        text = stringResource(
                            if (session.origin == WorkoutOrigin.PLANNER) R.string.history_origin_planner
                            else R.string.history_origin_template
                        )
                    )
                    CompactPill(text = session.weightUnit.symbol)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Key workout metrics with tabular numerals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroMetricCell(
                    label = stringResource(R.string.summary_metric_duration),
                    value = minutes(session.actualDurationMinutes),
                    supporting = if (session.targetDurationMinutes != session.actualDurationMinutes) {
                        stringResource(
                            R.string.ux_history_planned_duration_inline,
                            minutes(session.targetDurationMinutes)
                        )
                    } else null,
                    modifier = Modifier.weight(1f)
                )
                summary?.let {
                    HeroMetricCell(
                        label = stringResource(R.string.summary_metric_sets),
                        value = pluralStringResource(
                            R.plurals.count_sets_logged,
                            it.totalSetsCompleted,
                            count(it.totalSetsCompleted)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            summary?.let {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeroMetricCell(
                        label = stringResource(R.string.summary_metric_volume),
                        value = if (it.totalVolume == 0.0) {
                            stringResource(R.string.summary_no_external_volume)
                        } else {
                            stringResource(
                                R.string.progress_volume_tonnage,
                                measurement(it.totalVolume),
                                it.unit.symbol
                            )
                        },
                        modifier = Modifier.weight(1.6f)
                    )
                    HeroMetricCell(
                        label = stringResource(R.string.summary_metric_prs),
                        value = count(it.prCount),
                        accent = it.prCount > 0,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryMetadataRow(
                    label = stringResource(R.string.history_started),
                    value = date(session.startedAtTimestamp)
                )
                HistoryMetadataRow(
                    label = stringResource(R.string.history_completed_at),
                    value = date(session.completedAtTimestamp)
                )
                if (session.focusMuscles.isNotEmpty()) {
                    HistoryMetadataRow(
                        label = stringResource(R.string.history_focus),
                        value = session.focusMuscles.joinToString(stringResource(R.string.list_separator)) {
                            vocabulary.muscle(it)
                        }
                    )
                }
            }

            if (session.notes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.history_notes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = session.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text(
                text = stringResource(R.string.history_read_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (onSaveAsRoutine != null) {
                SaveAsRoutineControls(
                    saveRoutineState = saveRoutineState,
                    onSaveAsRoutine = onSaveAsRoutine,
                    onOpenSavedRoutine = onOpenSavedRoutine
                )
            }
        }
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    accent: Boolean = false
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.withTabularNumbers().copy(fontWeight = FontWeight.Bold),
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (supporting != null) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryMetadataRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.withTabularNumbers(),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SaveAsRoutineControls(
    saveRoutineState: SaveRoutineState,
    onSaveAsRoutine: () -> Unit,
    onOpenSavedRoutine: ((String) -> Unit)?
) {
    when (saveRoutineState) {
        is SaveRoutineState.Saved -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.routine_saved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                if (onOpenSavedRoutine != null) {
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.routine_open_saved),
                        onClick = { onOpenSavedRoutine(saveRoutineState.templateId) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WallCrawlOutlinedButton(
                    text = stringResource(
                        if (saveRoutineState is SaveRoutineState.Saving) R.string.routine_saving
                        else R.string.routine_save_action
                    ),
                    onClick = onSaveAsRoutine,
                    enabled = saveRoutineState !is SaveRoutineState.Saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history-save-routine")
                )
                if (saveRoutineState is SaveRoutineState.Failed) {
                    Text(
                        text = stringResource(saveRoutineState.messageRes),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseHistoryCard(
    exercise: WorkoutExercise,
    detail: WorkoutHistoryDetail,
    supersetLabel: SupersetLabel?,
    successAccent: Color
) {
    val localizedName = historyExerciseTitle(exercise.exerciseId, detail)
    val isCustom = CustomExercise.isCustomId(exercise.exerciseId)
    val weightUnit = detail.session.weightUnit
    val conditionContext = detail.session.conditionContext
    val sortedSets = exercise.sets.sortedWith(compareBy({ it.setNumber }, { it.id }))

    WallCrawlCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = localizedName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCustom) {
                        val badgeRes = if (exercise.exerciseId in detail.deletedCustomExerciseIds ||
                            exercise.exerciseId !in detail.customExerciseNames
                        ) {
                            R.string.custom_exercise_deleted_badge
                        } else {
                            R.string.custom_exercise_unreviewed_badge
                        }
                        CompactPill(text = stringResource(badgeRes))
                    }
                    if (exercise.prescription.purpose == PrescriptionPurpose.WARMUP ||
                        exercise.prescription.purpose == PrescriptionPurpose.COOLDOWN
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            WorkoutPhaseLabel(exercise.prescription.purpose)
                        }
                    }
                    supersetLabel?.let { label ->
                        CompactPill(
                            text = stringResource(R.string.superset_badge, label.shortTag),
                            accent = true
                        )
                    }
                    CompactPill(text = stringResource(exerciseTypeRes(exercise.prescription.exerciseType)))
                }
                Text(
                    text = compactPrescriptionSummary(exercise.prescription, weightUnit),
                    style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            wallcrawl.elopenmike.com.core.ui.components.ConditionExecution(
                conditionContext,
                exercise.exerciseId,
                exercise.prescription.purpose
            )

            if (exercise.notes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.history_notes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = exercise.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            exercise.substitution?.let { substitution ->
                CompactSubstitutionCallout(
                    exercise = exercise,
                    detail = detail,
                    substitution = substitution,
                    unit = weightUnit
                )
            }

            if (sortedSets.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sortedSets.forEachIndexed { idx, set ->
                        CompactSetRow(
                            set = set,
                            unit = weightUnit,
                            successAccent = successAccent
                        )
                        if (idx < sortedSets.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSubstitutionCallout(
    exercise: WorkoutExercise,
    detail: WorkoutHistoryDetail,
    substitution: ExerciseSubstitutionProvenance,
    unit: WeightUnit
) {
    val decoded = decodeSubstitutionProvenance(substitution)
    val plannedName = historyExerciseTitle(substitution.plannedExerciseId, detail)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.history_substitution_heading),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.ux_history_swapped_from, plannedName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (decoded.recognizedReasons.isNotEmpty()) {
            Text(
                text = decoded.recognizedReasons
                    .map { stringResource(substitutionReasonRes(it)) }
                    .joinToString(stringResource(R.string.list_separator)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (substitution.replacedWorkoutExerciseId != null) {
            Text(
                text = stringResource(R.string.history_substitution_split_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (decoded.unsupportedIdentities.isNotEmpty()) {
            Text(
                text = stringResource(R.string.history_unsupported_details),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.history_substitution_planned_targets),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = compactPrescriptionSummary(substitution.plannedPrescription, unit),
                style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.history_substitution_performed_targets),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = compactPrescriptionSummary(exercise.prescription, unit),
                style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactSetRow(
    set: WorkoutSet,
    unit: WeightUnit,
    successAccent: Color
) {
    val plannedMeasurements = historyMeasurements(set, performed = false)
    val performedMeasurements = historyMeasurements(set, performed = true)
    val hasPerformed = hasRecordedMeasurement(performedMeasurements)
    val hasPlanned = hasRecordedMeasurement(plannedMeasurements)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (set.isCompleted) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = stringResource(R.string.set_completed),
                        tint = successAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.set_number, count(set.setNumber)),
                    style = MaterialTheme.typography.labelLarge.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (set.type != SetType.NORMAL) {
                CompactPill(text = stringResource(setTypeRes(set.type)))
            }
            if (!set.isCompleted) {
                CompactPill(text = stringResource(setStatusRes(set)))
            }
        }

        if (hasPerformed) {
            Text(
                text = formatCompactMeasurements(performedMeasurements, unit),
                style = MaterialTheme.typography.bodyLarge.withTabularNumbers().copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        } else {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.history_performed),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = notRecorded(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (hasPlanned) {
            Text(
                text = stringResource(
                    R.string.ux_history_set_target_inline,
                    formatCompactMeasurements(plannedMeasurements, unit)
                ),
                style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.history_planned),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = notRecorded(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (hasRecordedSetFeedback(set)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                set.rpe?.let { rpe ->
                    CompactPill(text = "${stringResource(R.string.effort_rpe)} ${measurement(rpe.toDouble())}")
                }
                set.rir?.let { rir ->
                    CompactPill(text = "${stringResource(R.string.effort_rir)} ${count(rir)}")
                }
                set.feltManageable?.let { manageable ->
                    CompactPill(
                        text = stringResource(
                            R.string.ux_history_set_manageable_tag,
                            answer(manageable)
                        )
                    )
                }
                set.stopReason?.let { reason ->
                    CompactPill(text = stringResource(reason.labelRes), accent = true)
                }
            }
        }
    }
}

@Composable
private fun ExpandableDrawerToggle(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(
        if (expanded) R.string.progress_details_expanded else R.string.progress_details_collapsed
    )
    Card(
        onClick = onToggle,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                role = Role.Button
                stateDescription = description
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactPill(text: String, accent: Boolean = false) {
    val border = if (accent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = if (accent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.withTabularNumbers(),
            color = textColor
        )
    }
}

private fun LazyListScope.auditComparisonAndRecommendationDetails(
    detail: WorkoutHistoryDetail,
    reasons: HistoryReasons?,
    sortedExercises: List<WorkoutExercise>
) {
    item(key = "audit-recommendation") {
        WallCrawlCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.outlineVariant
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordedReasonsContent(detail, reasons)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = stringResource(R.string.history_summary_semantics),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    sortedExercises.forEach { exercise ->
        item(key = "audit-exercise-${exercise.id}") {
            ExerciseAuditCard(
                exercise = exercise,
                detail = detail,
                reasons = reasons
            )
        }
    }
}

@Composable
private fun RecordedReasonsContent(detail: WorkoutHistoryDetail, reasons: HistoryReasons?) {
    HistoryHeading(stringResource(R.string.history_explanations))
    if (reasons == null) {
        HistoryText(
            stringResource(R.string.history_no_recommendation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    HistoryText(
        stringResource(R.string.history_provenance_limit),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    reasons.outcome?.let { outcome ->
        HistoryText(
            stringResource(
                if (outcome == "VALID") R.string.history_validation_valid
                else R.string.history_validation_repaired
            ),
            style = MaterialTheme.typography.bodyMedium
        )
    }
    reasons.violations.forEach { violation ->
        HistoryText(stringResource(violationRes(violation)), style = MaterialTheme.typography.bodyMedium)
    }
    reasons.progression.forEach { reason ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HistoryText(
                historyExerciseTitle(reason.exerciseId, detail),
                style = MaterialTheme.typography.titleSmall
            )
            HistoryText(recordedProgressionText(reason), style = MaterialTheme.typography.bodyMedium)
        }
    }
    reasons.deload?.let { deload ->
        HistoryText(stringResource(recordedDeloadRes(deload.source)), style = MaterialTheme.typography.bodyMedium)
    }
    reasons.ranking.forEach { reason ->
        workoutRankingNotice(listOf(reason))?.let { notice ->
            HistoryText(notice, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (reasons.unsupportedIdentities.isNotEmpty()) {
        HistoryText(
            stringResource(R.string.history_unsupported_details),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ExerciseAuditCard(
    exercise: WorkoutExercise,
    detail: WorkoutHistoryDetail,
    reasons: HistoryReasons?
) {
    val unit = detail.session.weightUnit
    val previous = detail.previousPerformances[exercise.id]
    val provenance = reasons?.progression?.firstOrNull { it.exerciseId == exercise.exerciseId }

    WallCrawlCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = historyExerciseTitle(exercise.exerciseId, detail),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            // Previous performance comparison
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.history_previous),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.history_comparison_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Core supplies the SQL-filtered comparison exercise, not the intact
                // session's exercise. Do not re-select or reconstruct its eligibility here.
                if (previous == null) {
                    Text(
                        text = stringResource(R.string.history_previous_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    EvidenceBlock(previous.session, previous.exercise)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Progression sources
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.history_sources),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (provenance == null || provenance.sourceSessionIds.isEmpty()) {
                    Text(
                        text = stringResource(R.string.history_no_sources),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    provenance.sourceSessionIds.forEach { sourceId ->
                        HistoryField(R.string.history_source_id, sourceId)
                        val source = detail.progressionSources[HistoricalSourceKey(sourceId, exercise.id)]
                        if (source == null) {
                            Text(
                                text = stringResource(R.string.history_source_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            EvidenceBlock(source.session, source.exercise)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Full recorded plan metadata
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(
                        if (exercise.substitution != null) R.string.history_substitution_performed_targets
                        else R.string.history_prescription
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                PrescriptionMetadataFields(exercise.prescription, unit)
            }

            exercise.substitution?.let { substitution ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HistoryField(
                        R.string.history_substitution_timestamp,
                        date(substitution.substitutedAtTimestamp)
                    )
                    Text(
                        text = stringResource(R.string.history_substitution_planned_targets),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    PrescriptionMetadataFields(substitution.plannedPrescription, unit)
                }
            }

            val timestampedSets = exercise.sets
                .sortedWith(compareBy({ it.setNumber }, { it.id }))
                .filter { it.completedAtTimestamp != null || it.stoppedAtTimestamp != null }
            if (timestampedSets.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.ux_history_set_timestamps),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    timestampedSets.forEach { set ->
                        val label = stringResource(R.string.set_number, count(set.setNumber))
                        set.completedAtTimestamp?.let { ts ->
                            HistoryMetadataRow(
                                label = "$label · ${stringResource(R.string.history_completed_at)}",
                                value = date(ts)
                            )
                        }
                        set.stoppedAtTimestamp?.let { ts ->
                            HistoryMetadataRow(
                                label = "$label · ${stringResource(R.string.history_stopped_at)}",
                                value = date(ts)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceBlock(session: HistoricalSessionHeader, exercise: WorkoutExercise) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = session.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "${date(session.completedAtTimestamp)} · ${session.weightUnit.symbol}",
            style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.history_evidence_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        exercise.sets.sortedWith(compareBy({ it.setNumber }, { it.id })).forEach { set ->
            val performedMeasurements = historyMeasurements(set, performed = true)
            val plannedMeasurements = historyMeasurements(set, performed = false)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${stringResource(R.string.set_number, count(set.setNumber))} · ${
                        if (hasRecordedMeasurement(performedMeasurements)) {
                            formatCompactMeasurements(performedMeasurements, session.weightUnit)
                        } else {
                            notRecorded()
                        }
                    }",
                    style = MaterialTheme.typography.bodyMedium.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hasRecordedMeasurement(plannedMeasurements)) {
                    Text(
                        text = stringResource(
                            R.string.ux_history_set_target_inline,
                            formatCompactMeasurements(plannedMeasurements, session.weightUnit)
                        ),
                        style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PrescriptionMetadataFields(prescription: ExercisePrescription, unit: WeightUnit) {
    HistoryField(
        R.string.history_target_sets,
        pluralStringResource(R.plurals.count_sets, prescription.targetSets, count(prescription.targetSets))
    )
    prescription.repRange?.let { range ->
        HistoryField(
            R.string.history_rep_range,
            stringResource(R.string.prescription_rep_range, count(range.min), count(range.max))
        )
    }
    if (prescription.exerciseType == ExerciseType.WEIGHT_REPS) {
        HistoryField(R.string.set_field_load, weight(prescription.targetWeight, unit))
    }
    if (prescription.exerciseType == ExerciseType.ASSISTED_BODYWEIGHT) {
        HistoryField(R.string.history_assistance, weight(prescription.targetAssistanceWeight, unit))
    }
    prescription.holdSeconds?.let { HistoryField(R.string.history_hold_per_rep, seconds(it)) }
    prescription.targetDurationSeconds?.let { HistoryField(R.string.set_field_seconds, seconds(it)) }
    prescription.targetDistanceMeters?.let { HistoryField(R.string.set_field_meters, meters(it)) }
    prescription.effortTarget?.let { effort ->
        HistoryField(
            R.string.history_effort_target,
            stringResource(R.string.prescription_rep_range, count(effort.minRir), count(effort.maxRir))
        )
    }
    HistoryField(R.string.history_rest_seconds, seconds(prescription.restSeconds))
    prescription.restClass?.let { restClass ->
        HistoryField(
            R.string.history_rest_class,
            stringResource(
                when (restClass) {
                    RestClass.SHORT -> R.string.history_rest_short
                    RestClass.MODERATE -> R.string.history_rest_moderate
                    RestClass.LONG -> R.string.history_rest_long
                }
            )
        )
    }
    prescription.restTargetSource?.let { source ->
        HistoryField(
            R.string.history_rest_source,
            stringResource(
                if (source == RestTargetSource.USER_PREFERENCE) R.string.history_rest_preference
                else R.string.history_rest_policy
            )
        )
    }
}

private fun LazyListScope.technicalDetails(detail: WorkoutHistoryDetail, reasons: HistoryReasons?) {
    item(key = "technical-session") {
        WallCrawlCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.outlineVariant
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reasons?.unsupportedIdentities?.forEach { identity ->
                    HistoryText(
                        stringResource(R.string.history_unsupported_identity, identity),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                HistoryField(R.string.history_session_id, detail.session.id)
                HistoryField(R.string.history_status, stringResource(sessionStatusRes(detail.session.status)))
                detail.session.sourceTemplateId?.let { templateId ->
                    HistoryField(R.string.history_template, templateId)
                }
                detail.programAssociation?.let { association ->
                    HistoryText(
                        stringResource(R.string.program_run, association.facts.programId),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    HistoryText(
                        stringResource(
                            R.string.program_policies,
                            association.facts.lifecyclePolicyVersion,
                            association.facts.configurationPolicyVersion
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    detail.session.exercises.sortedWith(compareBy({ it.orderIndex }, { it.id })).forEach { exercise ->
        item(key = "technical-exercise-${exercise.id}") {
            WallCrawlCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.outlineVariant
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryField(R.string.history_exercise_id, exercise.exerciseId)
                    HistoryField(R.string.history_instance_id, exercise.id)
                    HistoryField(R.string.history_session_id, exercise.sessionId)
                    HistoryField(R.string.history_order, count(exercise.orderIndex))
                    exercise.substitution?.let { substitution ->
                        HistoryField(R.string.history_substitution_planned_id, substitution.plannedExerciseId)
                        HistoryField(R.string.history_substitution_policy, substitution.policyVersion)
                        substitution.replacedWorkoutExerciseId?.let { replacedId ->
                            HistoryField(R.string.history_substitution_replaced_id, replacedId)
                        }
                        substitution.reasonCodes.forEach { code ->
                            HistoryField(R.string.history_substitution_raw_reason, code)
                        }
                    }
                    exercise.sets.sortedWith(compareBy({ it.setNumber }, { it.id })).forEach { set ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        HistoryField(R.string.history_set_id, set.id)
                        HistoryField(R.string.history_instance_id, set.workoutExerciseId)
                        HistoryField(R.string.history_exercise_type, stringResource(exerciseTypeRes(set.exerciseType)))
                    }
                }
            }
        }
    }

    val record = detail.recommendation ?: return
    item(key = "technical-recommendation") {
        WallCrawlCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.outlineVariant
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    R.string.history_session_id to record.sessionId,
                    R.string.history_validator to record.validatorVersion,
                    R.string.history_estimator to record.durationEstimatorVersion,
                    R.string.history_outcome to record.outcome,
                    R.string.history_catalog to record.catalogVersion,
                    R.string.history_review_policy to record.reviewPolicyVersion.toString(),
                    R.string.history_training_policy to record.trainingPolicyVersion,
                    R.string.history_ledger_policy to record.ledgerPolicyVersion,
                    R.string.history_program_policy to record.programStatePolicyVersion,
                    R.string.history_adaptation to record.adaptationState,
                    R.string.history_week to record.weekStartEpochDay?.toString(),
                    R.string.history_zone to record.timeZoneId,
                    R.string.history_profile_revision to record.profileRevision.toString(),
                    R.string.history_context to record.contextIdentity
                ).forEach { (label, value) -> HistoryField(label, value ?: notRecorded()) }
                HistoryField(R.string.history_reviewed_path, answer(record.reviewedPathEnabled))
                HistoryField(R.string.history_recorded_at, date(record.recordedAtEpochMillis))
                record.reasonCodes.forEach { code -> HistoryField(R.string.history_raw_reason, code) }
                reasons?.progression?.forEach { provenance ->
                    HistoryField(R.string.history_digest, provenance.baseConfigurationDigest)
                }
                reasons?.deload?.let { deload ->
                    HistoryField(R.string.history_deload_revision, deload.revision.toString())
                    HistoryField(R.string.history_deload_offer, deload.acceptedOfferId ?: notRecorded())
                }
                record.doseAccounting.forEach { dose ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HistoryHeading(
                        stringResource(
                            R.string.history_accounting,
                            LocalExerciseVocabulary.current.muscle(dose.muscle)
                        )
                    )
                    HistoryField(R.string.history_accounting_completed, count(dose.completedSets))
                    HistoryField(R.string.history_accounting_proposed, count(dose.proposedSets))
                    HistoryField(
                        R.string.history_accounting_allowance,
                        dose.allowanceSets?.let { count(it) } ?: notRecorded()
                    )
                }
            }
        }
    }
}

@Composable
private fun compactPrescriptionSummary(prescription: ExercisePrescription, unit: WeightUnit): String {
    val parts = buildList {
        add(pluralStringResource(R.plurals.count_sets, prescription.targetSets, count(prescription.targetSets)))
        prescription.repRange?.let { range ->
            add(stringResource(R.string.prescription_rep_range, count(range.min), count(range.max)))
        }
        if (prescription.exerciseType == ExerciseType.WEIGHT_REPS && prescription.targetWeight != null) {
            add(weight(prescription.targetWeight, unit))
        }
        if (prescription.exerciseType == ExerciseType.ASSISTED_BODYWEIGHT && prescription.targetAssistanceWeight != null) {
            add(weight(prescription.targetAssistanceWeight, unit))
        }
        prescription.targetDurationSeconds?.let { add(seconds(it)) }
        prescription.targetDistanceMeters?.let { add(meters(it)) }
        if (prescription.restSeconds > 0) {
            add(stringResource(R.string.ux_history_prescription_rest, seconds(prescription.restSeconds)))
        }
    }
    return parts.joinToString(" · ")
}

@Composable
private fun formatCompactMeasurements(measurements: List<HistoryMeasurement>, unit: WeightUnit): String {
    val byKind = measurements.associateBy { it.kind }
    val reps = byKind[HistoryMeasurementKind.REPS]?.value?.toInt()
    val load = byKind[HistoryMeasurementKind.LOAD]?.value
    val assist = byKind[HistoryMeasurementKind.ASSISTANCE]?.value
    val duration = byKind[HistoryMeasurementKind.SECONDS]?.value?.toInt()
    val distance = byKind[HistoryMeasurementKind.METERS]?.value

    if (load != null && reps != null) {
        return stringResource(
            R.string.prescription_sets_by_reps,
            weight(load, unit),
            pluralStringResource(R.plurals.count_reps, reps, count(reps))
        )
    }
    if (assist != null && reps != null) {
        return stringResource(
            R.string.ux_history_set_assisted_reps,
            pluralStringResource(R.plurals.count_reps, reps, count(reps)),
            weight(assist, unit)
        )
    }

    val parts = buildList {
        if (distance != null) add(meters(distance))
        if (duration != null) add(seconds(duration))
        if (load != null) add(weight(load, unit))
        if (assist != null) add(weight(assist, unit))
        if (reps != null) add(pluralStringResource(R.plurals.count_reps, reps, count(reps)))
    }
    return if (parts.isEmpty()) notRecorded() else parts.joinToString(" · ")
}

@Composable
private fun HistoryHeading(text: String) {
    HistoryText(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium
    )
}

@Composable
private fun HistoryField(@StringRes label: Int, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        HistoryText(
            text = stringResource(label),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HistoryText(
            text = value,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium.withTabularNumbers()
        )
    }
}

@Composable
private fun HistoryText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Text(text, modifier, color = color, style = style)
}

@Composable
private fun historyExerciseTitle(exerciseId: String, detail: WorkoutHistoryDetail): String =
    if (CustomExercise.isCustomId(exerciseId)) {
        detail.customExerciseNames[exerciseId]
            ?: stringResource(R.string.custom_exercise_deleted_fallback)
    } else {
        LocalExerciseVocabulary.current.exerciseName(exerciseId)
    }

@Composable
private fun historySuccessColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) SuccessGreen else SuccessGreenDeep

private fun TextStyle.withTabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable private fun count(value: Int) = LocaleFormatting.formatCount(value, LocalConfiguration.current.locales[0])
@Composable private fun measurement(value: Double) = LocaleFormatting.formatMeasurement(value, LocalConfiguration.current.locales[0])
@Composable private fun notRecorded() = stringResource(R.string.effort_not_recorded)
@Composable private fun minutes(value: Int) = stringResource(R.string.prescription_minutes, count(value))
@Composable private fun seconds(value: Int) = stringResource(R.string.prescription_seconds, count(value))
@Composable private fun meters(value: Double) = stringResource(R.string.prescription_meters, measurement(value))
@Composable private fun weight(value: Double?, unit: WeightUnit): String =
    value?.let { stringResource(R.string.previous_load, measurement(it), unit.symbol) } ?: notRecorded()
@Composable private fun answer(value: Boolean?) = when (value) {
    true -> stringResource(R.string.answer_yes)
    false -> stringResource(R.string.answer_no)
    null -> notRecorded()
}
@Composable private fun date(timestamp: Long?): String = timestamp?.let {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, LocalConfiguration.current.locales[0]).format(Date(it))
} ?: notRecorded()

private fun sessionStatusRes(status: SessionStatus) = when (status) {
    SessionStatus.COMPLETED -> R.string.set_completed
    SessionStatus.CANCELLED -> R.string.history_cancelled
    SessionStatus.IN_PROGRESS -> R.string.history_in_progress
}
private fun exerciseTypeRes(type: ExerciseType) = when (type) {
    ExerciseType.WEIGHT_REPS -> R.string.history_weight_reps
    ExerciseType.BODYWEIGHT_REPS -> R.string.history_bodyweight
    ExerciseType.ASSISTED_BODYWEIGHT -> R.string.history_assisted
    ExerciseType.DURATION -> R.string.history_duration
    ExerciseType.DISTANCE_DURATION -> R.string.history_distance_duration
}
private fun setTypeRes(type: SetType) = when (type) {
    SetType.WARMUP -> R.string.history_warmup
    SetType.NORMAL -> R.string.history_normal
    SetType.DROPSET -> R.string.history_dropset
    SetType.MYOREP -> R.string.history_myorep
    SetType.FAILURE -> R.string.history_failure
}
private fun setStatusRes(set: WorkoutSet) = when {
    set.isCompleted -> R.string.set_completed
    set.stopReason == SetStopReason.USER_SKIPPED -> R.string.history_skipped
    set.stopReason != null -> R.string.history_stopped
    else -> R.string.history_unresolved
}
private fun violationRes(code: ProgramViolationCode) = when (code) {
    ProgramViolationCode.MULTI_WEEK_PROGRAM_INVALID -> R.string.history_violation_constraint
    ProgramViolationCode.EMPTY_RECOMMENDATION -> R.string.history_violation_empty
    ProgramViolationCode.DURATION_OUT_OF_BOUNDS -> R.string.history_violation_duration_bounds
    ProgramViolationCode.BLANK_EXERCISE_ID, ProgramViolationCode.UNKNOWN_EXERCISE_ID -> R.string.history_violation_id
    ProgramViolationCode.NOT_IN_CANDIDATE_SET -> R.string.history_violation_candidate
    ProgramViolationCode.PRESCRIPTION_TYPE_MISMATCH, ProgramViolationCode.PRESCRIPTION_SHAPE_MISMATCH -> R.string.history_violation_type
    ProgramViolationCode.UNSUPPORTED_WORKOUT_FOCUS -> R.string.history_violation_focus
    ProgramViolationCode.DUPLICATE_EXERCISE_IN_SESSION, ProgramViolationCode.DUPLICATE_PROGRESSION_FAMILY -> R.string.history_violation_duplicate
    ProgramViolationCode.MISSING_REQUIRED_MOVEMENT_PATTERN -> R.string.history_violation_pattern
    ProgramViolationCode.EXPLICIT_CONSTRAINT_VIOLATED -> R.string.history_violation_constraint
    ProgramViolationCode.MISSING_APPROVED_METADATA -> R.string.history_violation_metadata
    ProgramViolationCode.REVIEW_POLICY_VERSION_MISMATCH -> R.string.history_violation_review
    ProgramViolationCode.UNTRACEABLE_LOAD -> R.string.history_violation_load
    ProgramViolationCode.PROGRESSION_POLICY_MISMATCH -> R.string.history_violation_progression
    ProgramViolationCode.DURATION_ESTIMATE_MISMATCH -> R.string.history_violation_estimate
    ProgramViolationCode.MALFORMED_WEEKLY_LEDGER, ProgramViolationCode.DOSE_ACCOUNTING_OVERFLOW -> R.string.history_violation_ledger
    ProgramViolationCode.WEEKLY_ALLOWANCE_EXCEEDED -> R.string.history_violation_allowance
}

