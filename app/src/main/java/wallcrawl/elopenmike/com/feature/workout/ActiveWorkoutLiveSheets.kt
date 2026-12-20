package wallcrawl.elopenmike.com.feature.workout

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidate
import wallcrawl.elopenmike.com.core.model.SubstitutionConflictReason
import wallcrawl.elopenmike.com.core.model.SubstitutionEmptyReason
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode
import wallcrawl.elopenmike.com.core.model.SubstitutionStaleReason
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.ui.components.MIN_TOUCH_TARGET
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SwapExerciseSheet(
    state: SwapSheetUiState,
    weightUnit: WeightUnit,
    onSelectCandidate: (SubstitutionCandidate) -> Unit,
    onRetryFailedSwap: () -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is SwapSheetUiState.Closed) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]

    ModalBottomSheet(
        onDismissRequest = {
            if (state !is SwapSheetUiState.Applying) onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("swap-exercise-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.swap_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(
                    onClick = onDismiss,
                    enabled = state !is SwapSheetUiState.Applying
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            when (state) {
                is SwapSheetUiState.Closed -> Unit

                is SwapSheetUiState.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.swap_loading),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                is SwapSheetUiState.Applying -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.swap_applying),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                is SwapSheetUiState.Empty -> {
                    val messageRes = when (state.reason) {
                        SubstitutionEmptyReason.NO_APPROVED_SOURCE_METADATA ->
                            R.string.swap_empty_no_source_metadata
                        SubstitutionEmptyReason.NO_APPROVED_SUBSTITUTIONS ->
                            R.string.swap_empty_no_substitutions
                        SubstitutionEmptyReason.UNSUPPORTED_EXERCISE_PURPOSE ->
                            R.string.swap_empty_unsupported_purpose
                    }
                    Text(
                        text = stringResource(messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    WallCrawlSecondaryButton(
                        text = stringResource(R.string.action_close),
                        onClick = onDismiss
                    )
                }

                is SwapSheetUiState.Conflict -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.swap_conflict_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.swap_conflict_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.reasons.forEach { reason ->
                            Text(
                                text = "• ${stringResource(substitutionConflictRes(reason))}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.swap_reload_action),
                            onClick = onReload
                        )
                    }
                }

                is SwapSheetUiState.StaleSession -> {
                    val messageRes = when (state.reason) {
                        SubstitutionStaleReason.SESSION_NOT_ACTIVE -> R.string.swap_stale_not_active
                        SubstitutionStaleReason.EXERCISE_NOT_FOUND -> R.string.swap_stale_exercise_missing
                        SubstitutionStaleReason.NO_OPEN_SETS_REMAINING -> R.string.swap_stale_no_open_sets
                        SubstitutionStaleReason.PROFILE_OR_SESSION_CHANGED -> R.string.swap_stale_changed
                    }
                    Text(
                        text = stringResource(R.string.swap_stale_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    if (state.reason == SubstitutionStaleReason.PROFILE_OR_SESSION_CHANGED) {
                        WallCrawlPrimaryButton(
                            text = stringResource(R.string.swap_reload_action),
                            onClick = onReload
                        )
                    } else {
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.action_close),
                            onClick = onDismiss
                        )
                    }
                }

                is SwapSheetUiState.PersistenceError -> {
                    WallCrawlCard(borderColor = MaterialTheme.colorScheme.error, contentPadding = 12.dp) {
                        Text(
                            text = stringResource(R.string.swap_persistence_error_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.swap_persistence_error_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WallCrawlPrimaryButton(
                                text = stringResource(R.string.action_try_again),
                                onClick = onRetryFailedSwap,
                                modifier = Modifier.weight(1f)
                            )
                            WallCrawlSecondaryButton(
                                text = stringResource(R.string.swap_reload_action),
                                onClick = onReload,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is SwapSheetUiState.Ready -> {
                    val sourceName = vocabulary.exerciseName(state.sourceExerciseId)
                    val openCountFormatted = LocaleFormatting.formatCount(state.openSetIds.size, locale)
                    val scopeSummary = if (state.preservedResolvedSetCount == 0) {
                        pluralStringResource(
                            R.plurals.swap_replaces_all_open,
                            state.openSetIds.size,
                            openCountFormatted,
                            sourceName
                        )
                    } else {
                        pluralStringResource(
                            R.plurals.swap_keeps_and_replaces_open,
                            state.preservedResolvedSetCount,
                            LocaleFormatting.formatCount(state.preservedResolvedSetCount, locale),
                            sourceName,
                            openCountFormatted
                        )
                    }
                    Text(
                        text = scopeSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.candidates, key = { it.exercise.id }) { candidate ->
                            SwapCandidateCard(
                                candidate = candidate,
                                weightUnit = weightUnit,
                                onSelect = { onSelectCandidate(candidate) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwapCandidateCard(
    candidate: SubstitutionCandidate,
    weightUnit: WeightUnit,
    onSelect: () -> Unit
) {
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val displayName = vocabulary.exerciseName(candidate.exercise.id, candidate.exercise.name)
    val muscleText = candidate.exercise.reviewedMetadata?.directPrimaryMuscle
        ?.let(vocabulary::muscle)
        ?: candidate.exercise.primaryMuscles.firstOrNull()?.let(vocabulary::muscle).orEmpty()
    val equipmentText = candidate.exercise.listedEquipment
        .map(vocabulary::equipment)
        .distinct()
        .joinToString(stringResource(R.string.list_separator))
    val targetText = candidatePrescriptionSummary(candidate.prescription, weightUnit)

    WallCrawlCard(cornerRadius = 12.dp, contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            val metaLine = listOfNotNull(
                muscleText.takeIf { it.isNotBlank() },
                equipmentText.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = targetText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val visibleReasons = topSwapReasons(candidate.reasonCodes)
            if (visibleReasons.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleReasons.forEach { reason ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = stringResource(substitutionReasonRes(reason)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            OutlinedButton(
                onClick = onSelect,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.swap_choose_action))
            }
        }
    }
}

@Composable
private fun candidatePrescriptionSummary(
    prescription: ExercisePrescription,
    weightUnit: WeightUnit
): String {
    val locale = LocalConfiguration.current.locales[0]
    val sets = LocaleFormatting.formatCount(prescription.targetSets, locale)
    val base = when (prescription.exerciseType) {
        ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS, ExerciseType.ASSISTED_BODYWEIGHT -> {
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
                stringResource(R.string.prescription_meters, LocaleFormatting.formatMeasurement(it, locale))
            },
            prescription.targetDurationSeconds?.let {
                stringResource(R.string.prescription_seconds, LocaleFormatting.formatCount(it, locale))
            }
        ).joinToString(stringResource(R.string.detail_separator))
    }
    val loadDetail = when (prescription.exerciseType) {
        ExerciseType.WEIGHT_REPS -> prescription.targetWeight?.let {
            stringResource(R.string.previous_load, LocaleFormatting.formatMeasurement(it, locale), weightUnit.symbol)
        } ?: stringResource(R.string.swap_no_prior_load)
        ExerciseType.ASSISTED_BODYWEIGHT -> prescription.targetAssistanceWeight?.let {
            stringResource(R.string.previous_assistance, LocaleFormatting.formatMeasurement(it, locale), weightUnit.symbol)
        }
        else -> null
    }
    return listOfNotNull(base, loadDetail).joinToString(" · ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddExerciseSheet(
    state: AddExerciseSheetUiState,
    onQueryChange: (String) -> Unit,
    onSelectExercise: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectMuscle: (String?) -> Unit = {}
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val vocabulary = LocalExerciseVocabulary.current

    ModalBottomSheet(
        onDismissRequest = { if (!state.isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("add-exercise-sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.live_add_exercise_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss, enabled = !state.isSaving) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !state.isSaving,
                label = { Text(stringResource(R.string.live_add_exercise_search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (state.query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { onQueryChange("") },
                            enabled = !state.isSaving
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.guided_clear_search)
                            )
                        }
                    }
                } else null
            )

            if (state.availableMuscles.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().testTag("add-exercise-muscle-filters"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "__all__") {
                        FilterChip(
                            selected = state.selectedMuscle == null,
                            enabled = !state.isSaving,
                            onClick = { onSelectMuscle(null) },
                            label = {
                                Text(
                                    stringResource(R.string.guided_filter_all),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                    }
                    items(state.availableMuscles, key = { it }) { muscle ->
                        val isSelected = state.selectedMuscle == muscle
                        FilterChip(
                            selected = isSelected,
                            enabled = !state.isSaving,
                            onClick = { onSelectMuscle(if (isSelected) null else muscle) },
                            label = {
                                Text(
                                    vocabulary.muscle(muscle),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                    }
                }
            }

            state.errorRes?.let { errorRes ->
                Text(
                    text = stringResource(errorRes),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                )
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (state.results.isEmpty()) {
                Text(
                    text = stringResource(R.string.live_add_exercise_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    items(state.results, key = { it.id }) { exercise ->
                        val title = vocabulary.exerciseName(exercise.id, exercise.name)
                        val muscles = exercise.primaryMuscles
                            .map(vocabulary::muscle)
                            .distinct()
                            .joinToString(stringResource(R.string.list_separator))
                        val equipment = exercise.listedEquipment
                            .map(vocabulary::equipment)
                            .distinct()
                            .joinToString(stringResource(R.string.list_separator))
                        val meta = listOfNotNull(
                            muscles.takeIf { it.isNotBlank() },
                            equipment.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        Surface(
                            onClick = { onSelectExercise(exercise.id) },
                            enabled = !state.isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = MIN_TOUCH_TARGET)
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (meta.isNotBlank()) {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

private val SWAP_REASON_PRIORITY = listOf(
    SubstitutionReasonCode.SAME_PRIMARY_MUSCLE,
    SubstitutionReasonCode.SAME_MOVEMENT_PATTERN,
    SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE,
    SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE,
    SubstitutionReasonCode.CAPABILITY_COMFORTABLE,
    SubstitutionReasonCode.PRESERVED_SESSION_CONSTRAINTS,
    SubstitutionReasonCode.WITHIN_REMAINING_DURATION,
    SubstitutionReasonCode.WITHIN_WEEKLY_ALLOWANCE,
    SubstitutionReasonCode.SUPPORTED_OPTION
)

internal fun topSwapReasons(
    reasons: List<SubstitutionReasonCode>,
    maxCount: Int = MAX_VISIBLE_SWAP_REASONS
): List<SubstitutionReasonCode> = reasons
    .distinct()
    .sortedBy { code ->
        val index = SWAP_REASON_PRIORITY.indexOf(code)
        if (index >= 0) index else SWAP_REASON_PRIORITY.size
    }
    .take(maxCount)

private const val MAX_VISIBLE_SWAP_REASONS = 3

@StringRes
internal fun substitutionReasonRes(code: SubstitutionReasonCode): Int = when (code) {
    SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE -> R.string.swap_reason_approved_edge
    SubstitutionReasonCode.SAME_PRIMARY_MUSCLE -> R.string.swap_reason_same_muscle
    SubstitutionReasonCode.SAME_MOVEMENT_PATTERN -> R.string.swap_reason_same_pattern
    SubstitutionReasonCode.WITHIN_WEEKLY_ALLOWANCE -> R.string.swap_reason_weekly_allowance
    SubstitutionReasonCode.WITHIN_REMAINING_DURATION -> R.string.swap_reason_remaining_duration
    SubstitutionReasonCode.PRESERVED_SESSION_CONSTRAINTS -> R.string.swap_reason_session_constraints
    SubstitutionReasonCode.CAPABILITY_COMFORTABLE -> R.string.swap_reason_capability_comfortable
    SubstitutionReasonCode.SUPPORTED_OPTION -> R.string.swap_reason_supported_option
    SubstitutionReasonCode.PRIOR_HISTORY_AVAILABLE -> R.string.swap_reason_prior_history
}

@StringRes
internal fun substitutionConflictRes(reason: SubstitutionConflictReason): Int = when (reason) {
    SubstitutionConflictReason.EQUIPMENT_INCOMPATIBLE -> R.string.swap_conflict_equipment
    SubstitutionConflictReason.CONSTRAINT_OR_CAPABILITY_INCOMPATIBLE -> R.string.swap_conflict_constraint
    SubstitutionConflictReason.TYPE_INCOMPATIBLE -> R.string.swap_conflict_type
    SubstitutionConflictReason.ALREADY_IN_SESSION -> R.string.swap_conflict_already_in_session
    SubstitutionConflictReason.WEEKLY_ALLOWANCE_EXCEEDED -> R.string.swap_conflict_weekly_allowance
    SubstitutionConflictReason.DURATION_EXCEEDED -> R.string.swap_conflict_duration
    SubstitutionConflictReason.CONDITION_INCOMPATIBLE -> R.string.swap_conflict_condition
    SubstitutionConflictReason.METADATA_NOT_ACCEPTED -> R.string.swap_conflict_metadata
    SubstitutionConflictReason.VALIDATION_FAILED -> R.string.swap_conflict_validation
}
