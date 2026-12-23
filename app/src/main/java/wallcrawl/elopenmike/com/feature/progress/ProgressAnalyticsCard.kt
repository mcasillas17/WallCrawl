package wallcrawl.elopenmike.com.feature.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.popup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.AnalyticsBucket
import wallcrawl.elopenmike.com.core.model.AnalyticsMetric
import wallcrawl.elopenmike.com.core.model.AnalyticsRange
import wallcrawl.elopenmike.com.core.model.AnalyticsScope
import wallcrawl.elopenmike.com.core.model.AnalyticsSeries
import wallcrawl.elopenmike.com.core.model.AnalyticsSelection
import wallcrawl.elopenmike.com.core.model.MeasurementPrecision
import wallcrawl.elopenmike.com.core.model.PerformanceObservation
import wallcrawl.elopenmike.com.core.model.PerformanceSeries
import wallcrawl.elopenmike.com.core.model.PerformanceShape
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.ui.components.AnalyticsBarChart
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.recordedDeloadRes
import wallcrawl.elopenmike.com.core.ui.localization.recordedProgressionText

internal const val PROGRESS_ANALYTICS_TEST_TAG = "progress-analytics"
internal const val PROGRESS_SELECTION_SEARCH_TAG = "progress-selection-search"

/**
 * The "Over time" card. Its filters change only this card. Every week has a row that reads its
 * value out in full and lists the workouts behind it, each opening its history; observation and
 * decision rows open their workout. Range-wide totals and omission counts are text only, so the
 * chart is never the only way to read a value.
 */
@Composable
internal fun ProgressAnalyticsCard(
    state: ProgressAnalyticsUiState,
    selection: AnalyticsSelection,
    zoneId: ZoneId,
    actions: ProgressAnalyticsActions,
    onOpenSession: (String) -> Unit
) {
    // Options survive a reload so the chooser stays usable while a new range is read.
    // Null pair: no read has supplied options yet. Null list: too many recorded exercises to list.
    var options by remember { mutableStateOf<Pair<List<String>?, Map<String, String>>?>(null) }
    if (state is ProgressAnalyticsUiState.Loaded) options = state.exerciseOptions to state.catalogNames
    val locale = LocalConfiguration.current.locales[0]
    val friendlyZone = remember(zoneId, locale) { formatFriendlyTimeZone(zoneId, locale) }

    WallCrawlCard(cornerRadius = 16.dp, contentPadding = 16.dp, modifier = Modifier.testTag(PROGRESS_ANALYTICS_TEST_TAG)) {
        Text(
            text = stringResource(R.string.analytics_heading),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Body(stringResource(R.string.analytics_scope_note, friendlyZone))
        Spacer(Modifier.height(8.dp))
        Filters(selection, options?.first, options?.second.orEmpty(), when {
            options != null -> R.string.analytics_exercise_options_too_many
            state == ProgressAnalyticsUiState.TooLarge -> R.string.analytics_too_large
            state == ProgressAnalyticsUiState.NoProfile -> R.string.progress_no_profile
            state == ProgressAnalyticsUiState.Error -> R.string.analytics_error
            else -> R.string.analytics_loading
        }, actions)
        Spacer(Modifier.height(10.dp))
        when (state) {
            ProgressAnalyticsUiState.Loading -> AnalyticsLoading()
            ProgressAnalyticsUiState.NoProfile -> Body(stringResource(R.string.progress_no_profile))
            // No remedy is offered: every range ends with the current weeks, where the overflow may lie.
            ProgressAnalyticsUiState.TooLarge -> Body(stringResource(R.string.analytics_too_large))
            ProgressAnalyticsUiState.Error -> {
                Text(stringResource(R.string.analytics_error), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = actions.onRetry) { Text(stringResource(R.string.action_try_again)) }
            }
            is ProgressAnalyticsUiState.Loaded -> if (state.analytics.range == selection.range &&
                state.analytics.scope == selection.scope
            ) {
                LoadedContent(state, selection, zoneId, onOpenSession)
            } else {
                // A result for a previous filter is shown as loading, never under the new filter's labels.
                AnalyticsLoading()
            }
        }
    }
}

@Composable
private fun AnalyticsLoading() {
    val skeletonColor = rememberSkeletonColor()
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.analytics_loading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(16.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(skeletonColor)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            listOf(0.45f, 0.72f, 0.58f, 0.88f, 0.64f, 0.40f).forEach { fraction ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((76 * fraction).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(skeletonColor)
                )
            }
        }
    }
}

/** Callbacks grouped so the stateless screen stays readable. */
class ProgressAnalyticsActions(
    val onSelectRange: (AnalyticsRange) -> Unit,
    val onSelectScope: (AnalyticsScope) -> Unit,
    val onSelectMetric: (AnalyticsMetric) -> Unit,
    val onReset: () -> Unit,
    val onRetry: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(
    selection: AnalyticsSelection,
    /** Null until a read has supplied them, which is not the same as none recorded. */
    exerciseOptions: List<String>?,
    catalogNames: Map<String, String>,
    /** Why there are no options to list: too many to list, or the card's own state before any read. */
    @androidx.annotation.StringRes unavailableRes: Int,
    actions: ProgressAnalyticsActions
) {
    val locale = LocalConfiguration.current.locales[0]
    val vocabulary = LocalExerciseVocabulary.current
    var rangeMenu by remember { mutableStateOf(false) }
    var metricMenu by remember { mutableStateOf(false) }
    var exerciseSheet by remember { mutableStateOf(false) }
    var muscleSheet by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Compact toolbar row 1: Range and Measure dropdown pills (<= 2 controls).
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                val rangeValue = pluralStringResource(
                    R.plurals.analytics_range_weeks,
                    selection.range.weeks,
                    LocaleFormatting.formatCount(selection.range.weeks, locale)
                )
                FilterPickerPill(
                    label = stringResource(R.string.analytics_range_label),
                    value = rangeValue,
                    expanded = rangeMenu,
                    onClick = { rangeMenu = true }
                )
                DropdownMenu(
                    expanded = rangeMenu,
                    onDismissRequest = { rangeMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    AnalyticsRange.entries.forEach { range ->
                        val isSelected = selection.range == range
                        val itemLabel = pluralStringResource(
                            R.plurals.analytics_range_weeks,
                            range.weeks,
                            LocaleFormatting.formatCount(range.weeks, locale)
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = itemLabel,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = { rangeMenu = false; actions.onSelectRange(range) },
                            modifier = Modifier.semantics {
                                selected = isSelected
                                role = Role.RadioButton
                            }
                        )
                    }
                }
            }

            Box {
                FilterPickerPill(
                    label = stringResource(R.string.analytics_metric_label),
                    value = stringResource(selection.metric.labelRes()),
                    expanded = metricMenu,
                    onClick = { metricMenu = true }
                )
                DropdownMenu(
                    expanded = metricMenu,
                    onDismissRequest = { metricMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    AnalyticsMetric.entries.forEach { metric ->
                        val isSelected = selection.metric == metric
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(metric.labelRes()),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = { metricMenu = false; actions.onSelectMetric(metric) },
                            modifier = Modifier.semantics {
                                selected = isSelected
                                role = Role.RadioButton
                            }
                        )
                    }
                }
            }
        }

        // Compact toolbar row 2: Scope selector (<= 3 controls).
        ChipRow {
            Chip(stringResource(R.string.analytics_scope_all), selection.scope == AnalyticsScope.All) {
                actions.onSelectScope(AnalyticsScope.All)
            }
            Chip(
                label = stringResource(R.string.analytics_scope_exercise),
                selected = selection.scope is AnalyticsScope.Exercise,
                opensMenu = exerciseSheet
            ) { exerciseSheet = true }
            Chip(
                label = stringResource(R.string.analytics_scope_muscle),
                selected = selection.scope is AnalyticsScope.Muscle,
                opensMenu = muscleSheet
            ) { muscleSheet = true }
        }

        // Active entity selector / reset row (only shown when customized).
        val hasEntityScope = selection.scope !is AnalyticsScope.All
        val isCustom = selection != AnalyticsSelection()
        if (hasEntityScope || isCustom) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (val scope = selection.scope) {
                    is AnalyticsScope.Exercise -> OutlinedButton(
                        onClick = { exerciseSheet = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            stringResource(
                                R.string.analytics_choose_exercise,
                                vocabulary.exerciseName(scope.exerciseId, catalogNames[scope.exerciseId])
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    is AnalyticsScope.Muscle -> OutlinedButton(
                        onClick = { muscleSheet = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            stringResource(R.string.analytics_choose_muscle, vocabulary.muscle(scope.muscle)),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnalyticsScope.All -> Unit
                }
                if (isCustom) {
                    TextButton(onClick = actions.onReset, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.analytics_reset), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }

    if (exerciseSheet) {
        val labelled = remember(exerciseOptions, catalogNames, vocabulary) {
            vocabulary.exerciseIdsByLabel(exerciseOptions.orEmpty(), catalogNames)
                .map { it to vocabulary.exerciseName(it, catalogNames[it]) }
        }
        ProgressSelectionSheet(
            title = stringResource(R.string.progress_choose_exercise_title),
            searchPlaceholder = stringResource(R.string.progress_search_exercises),
            noMatchesText = stringResource(R.string.progress_search_no_matches),
            onDismiss = { exerciseSheet = false },
            options = labelled,
            selectedId = (selection.scope as? AnalyticsScope.Exercise)?.exerciseId,
            emptyText = stringResource(if (exerciseOptions != null) R.string.analytics_no_exercise_options else unavailableRes),
            onSelect = { actions.onSelectScope(AnalyticsScope.Exercise(it)) }
        )
    }

    if (muscleSheet) {
        val labelled = remember(vocabulary) {
            vocabulary.musclesByLabel(StandardMuscles.TRAINABLE).map { it to vocabulary.muscle(it) }
        }
        ProgressSelectionSheet(
            title = stringResource(R.string.progress_choose_muscle_title),
            searchPlaceholder = stringResource(R.string.progress_search_muscles),
            noMatchesText = stringResource(R.string.progress_search_no_muscle_matches),
            onDismiss = { muscleSheet = false },
            options = labelled,
            selectedId = (selection.scope as? AnalyticsScope.Muscle)?.muscle,
            emptyText = null,
            onSelect = { actions.onSelectScope(AnalyticsScope.Muscle(it)) }
        )
    }
}

@Composable
private fun FilterPickerPill(
    label: String,
    value: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val stateText = stringResource(
        if (expanded) R.string.progress_details_expanded else R.string.progress_details_collapsed
    )
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { stateDescription = stateText },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(end = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun LoadedContent(
    state: ProgressAnalyticsUiState.Loaded,
    selection: AnalyticsSelection,
    zoneId: ZoneId,
    onOpenSession: (String) -> Unit
) {
    val analytics = state.analytics
    val series = analytics.series.getValue(selection.metric)
    val locale = LocalConfiguration.current.locales[0]
    val unit = state.preferredUnit
    if (!analytics.hasWorkoutsInRange) return Body(stringResource(R.string.analytics_empty_range))
    // Classification and omission notes come before "no matches", so they can explain it.
    Body(metricDefinition(selection.metric, unit))
    if (selection.scope is AnalyticsScope.Exercise &&
        wallcrawl.elopenmike.com.core.model.CustomExercise.isCustomId(selection.scope.exerciseId)
    ) {
        Body(stringResource(R.string.custom_exercise_progress_disclosure))
    }
    if (selection.scope is AnalyticsScope.Muscle) {
        Body(stringResource(if (selection.metric == AnalyticsMetric.REVIEWED_PRIMARY_DOSE) {
            R.string.analytics_muscle_dose_basis
        } else R.string.analytics_muscle_basis))
        if (selection.metric != AnalyticsMetric.REVIEWED_PRIMARY_DOSE && analytics.unclassifiableSets > 0) {
            Body(pluralStringResource(R.plurals.analytics_unclassifiable, analytics.unclassifiableSets,
                LocaleFormatting.formatCount(analytics.unclassifiableSets, locale)))
        }
    }
    if (selection.metric == AnalyticsMetric.REVIEWED_PRIMARY_DOSE) {
        val omitted = analytics.unattributedWorkSets.values.sum()
        if (omitted > 0) {
            Body(pluralStringResource(R.plurals.analytics_unattributed, omitted, LocaleFormatting.formatCount(omitted, locale)))
            analytics.unattributedWorkSets.forEach { (reason, count) ->
                Body("${stringResource(reason.labelRes())}: ${pluralStringResource(R.plurals.count_sets, count,
                    LocaleFormatting.formatCount(count, locale))}")
            }
        }
    }
    val dates = rememberDateFormat(zoneId)
    val shortDates = rememberShortDateFormat(zoneId)
    if (series.hasScopeMatches) {
        WeeklySeries(series, selection, unit, dates, shortDates, analytics.fullWeeks, onOpenSession)
    } else {
        Body(stringResource(selection.metric.noMatchesRes()))
    }
    // Performance and recorded decisions do not depend on the selected measure's matches.
    if (selection.scope is AnalyticsScope.Exercise) {
        Section(stringResource(R.string.analytics_performance_heading))
        Body(stringResource(R.string.analytics_performance_note))
        if (analytics.performance.isEmpty()) Body(stringResource(R.string.analytics_performance_empty))
        // Paging restarts at 20 rows for every new selection.
        analytics.performance.forEach { PerformanceSection(it, selection, unit, dates, shortDates, onOpenSession) }
        DecisionsSection(state.decisions, selection, dates, onOpenSession)
    }
}

@Composable
private fun WeeklySeries(
    series: AnalyticsSeries,
    selection: AnalyticsSelection,
    unit: WeightUnit,
    dates: DateFormat,
    shortDates: DateFormat,
    fullWeeks: Int,
    onOpenSession: (String) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val metricName = stringResource(selection.metric.labelRes())
    val buckets = series.buckets
    val highest = buckets.maxByOrNull { it.value }?.value ?: 0.0
    Text(
        text = stringResource(R.string.analytics_total, metricValue(selection.metric, series.rangeTotal, unit)),
        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Body(pluralStringResource(R.plurals.analytics_full_weeks, fullWeeks, LocaleFormatting.formatCount(fullWeeks, locale)))
    Spacer(Modifier.height(8.dp))
    val formatScale: (Double) -> String = remember(selection.metric, locale) {
        { value ->
            when (selection.metric) {
                AnalyticsMetric.EXTERNAL_LOAD_VOLUME -> LocaleFormatting.formatVolume(value, locale)
                else -> LocaleFormatting.formatMeasurement(value, locale)
            }
        }
    }
    AnalyticsBarChart(
        values = buckets.map { it.value },
        hatched = buckets.indices.filter { buckets[it].partial }.toSet(),
        description = stringResource(
            R.string.analytics_chart_description,
            metricName,
            dates.format(Date(buckets.first().week.startEpochMillis)),
            dates.format(Date(buckets.last().week.endEpochMillisExclusive - 1)),
            metricValue(selection.metric, highest, unit)
        ),
        startLabel = shortDates.format(Date(buckets.first().week.startEpochMillis)),
        midLabel = if (buckets.size >= 8) shortDates.format(Date(buckets[buckets.size / 2].week.startEpochMillis)) else null,
        endLabel = shortDates.format(Date(buckets.last().week.startEpochMillis)),
        formatScaleValue = formatScale
    )
    Spacer(Modifier.height(8.dp))

    var expandedWeek by rememberSaveable(selection) { mutableStateOf<Long?>(null) }
    buckets.asReversed().forEach { bucket ->
        WeekRow(bucket, selection.metric, unit, dates, bucket.week.startEpochDay == expandedWeek) {
            expandedWeek = bucket.week.startEpochDay.takeUnless { it == expandedWeek }
        }
        if (bucket.week.startEpochDay == expandedWeek) {
            Label(stringResource(R.string.analytics_week_contributors))
            PagedRows(bucket.contributors, bucket.week to selection) { contributor ->
                LinkRow(stringResource(R.string.analytics_contributor_row, contributor.name,
                    dates.format(Date(contributor.completedAtTimestamp)), metricValue(selection.metric, contributor.value, unit))) {
                    onOpenSession(contributor.sessionId)
                }
            }
            if (bucket.contributors.isEmpty()) Body(stringResource(R.string.analytics_week_empty))
        }
    }
}

@Composable
private fun PerformanceSection(
    series: PerformanceSeries,
    selection: AnalyticsSelection,
    unit: WeightUnit,
    dates: DateFormat,
    shortDates: DateFormat,
    onOpenSession: (String) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    Label(stringResource(series.shape.labelRes()))
    when (series.shape) {
        PerformanceShape.ASSISTED_REPS -> Body(stringResource(R.string.analytics_shape_assisted_note))
        PerformanceShape.DISTANCE_AND_TIME -> Body(stringResource(R.string.analytics_shape_distance_time_note))
        else -> {
            val comparison = series.comparison
            if (comparison == null) {
                Body(stringResource(R.string.analytics_insufficient))
            } else {
                Body(stringResource(R.string.analytics_comparison,
                    observationValue(series.shape, comparison.earliest, unit), dates.format(Date(comparison.earliest.completedAtTimestamp)),
                    observationValue(series.shape, comparison.latest, unit), dates.format(Date(comparison.latest.completedAtTimestamp)),
                    performanceChange(series.shape, comparison.earliest, comparison.latest, unit)))
            }
            if (series.observations.size > MAX_CHART_BARS) {
                Body(stringResource(R.string.analytics_observation_chart_omitted))
            } else if (series.observations.size > 1) {
                AnalyticsBarChart(
                    values = series.observations.map { it.value },
                    description = stringResource(
                        R.string.analytics_observation_chart_description,
                        stringResource(series.shape.labelRes()),
                        dates.format(Date(series.observations.first().completedAtTimestamp)),
                        dates.format(Date(series.observations.last().completedAtTimestamp)),
                        observationValue(series.shape, series.observations.maxBy { it.value }, unit)
                    ),
                    startLabel = shortDates.format(Date(series.observations.first().completedAtTimestamp)),
                    endLabel = shortDates.format(Date(series.observations.last().completedAtTimestamp)),
                    formatScaleValue = { LocaleFormatting.formatMeasurement(it, locale) }
                )
            }
        }
    }
    PagedRows(series.observations.asReversed(), selection to series.shape) { observation ->
        LinkRow(stringResource(R.string.analytics_contributor_row, observation.sessionName,
            dates.format(Date(observation.completedAtTimestamp)), observationValue(series.shape, observation, unit))) {
            onOpenSession(observation.sessionId)
        }
    }
}

@Composable
private fun DecisionsSection(
    decisions: List<AnalyticsDecision>,
    selection: AnalyticsSelection,
    dates: DateFormat,
    onOpenSession: (String) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    Section(stringResource(R.string.analytics_decisions_heading))
    Body(stringResource(R.string.analytics_decisions_note))
    if (decisions.isEmpty()) Body(stringResource(R.string.analytics_decisions_empty))
    PagedRows(decisions.asReversed(), selection) { decision ->
        val lines = buildList {
            decision.progression?.let { reason ->
                add(recordedProgressionText(reason))
                add(if (reason.sourceSessionIds.isEmpty()) stringResource(R.string.analytics_decision_no_sources)
                else pluralStringResource(R.plurals.analytics_decision_sources, reason.sourceSessionIds.size,
                    LocaleFormatting.formatCount(reason.sourceSessionIds.size, locale)))
            }
            decision.acceptedDeload?.let { add(stringResource(recordedDeloadRes(it))) }
            if (decision.unsupportedIdentities.isNotEmpty()) add(stringResource(R.string.history_unsupported_details))
        }
        LinkRow(stringResource(R.string.analytics_decision_row, decision.sessionName,
            dates.format(Date(decision.completedAtTimestamp))), lines) { onOpenSession(decision.sessionId) }
    }
}

@Composable
private fun WeekRow(bucket: AnalyticsBucket, metric: AnalyticsMetric, unit: WeightUnit, dates: DateFormat, expanded: Boolean, onToggle: () -> Unit) {
    val value = if (bucket.contributors.isEmpty()) stringResource(R.string.analytics_week_value_none)
    else metricValue(metric, bucket.value, unit)
    val start = dates.format(Date(bucket.week.startEpochMillis))
    val end = dates.format(Date(bucket.week.endEpochMillisExclusive - 1))
    val text = stringResource(if (bucket.partial) R.string.analytics_week_row_partial else R.string.analytics_week_row, start, end, value)
    val stateText = stringResource(if (expanded) R.string.progress_details_expanded else R.string.progress_details_collapsed)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
        fontWeight = if (expanded) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.analytics_select_week), onClick = onToggle)
            .semantics { stateDescription = stateText }
            .padding(vertical = 12.dp)
    )
}

/**
 * Rows a page at a time with an explicit count of what is not shown yet, so a range near its
 * representation bound neither composes thousands of rows at once nor hides any silently.
 */
@Composable
private fun <T> PagedRows(items: List<T>, key: Any, row: @Composable (T) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var shown by rememberSaveable(key) { mutableIntStateOf(ROW_PAGE_SIZE) }
    items.take(shown).forEach { row(it) }
    val remaining = items.size - shown
    if (remaining > 0) {
        TextButton(onClick = { shown += ROW_PAGE_SIZE }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(pluralStringResource(R.plurals.analytics_show_more, remaining, LocaleFormatting.formatCount(remaining, locale)),
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

private const val ROW_PAGE_SIZE = 20
// The chart draws every value it is given, so it is used only where bars stay readable.
private const val MAX_CHART_BARS = 52

@Composable
private fun LinkRow(title: String, lines: List<String> = emptyList(), onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.history_open_workout), onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        lines.forEach { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) { content() }
}

/**
 * A choice chip. [opensMenu] non-null marks a chip that opens a chooser rather than selecting
 * a value, so it is announced as a button with its expanded state, not as a radio button.
 */
@Composable
private fun Chip(label: String, selected: Boolean, opensMenu: Boolean? = null, onClick: () -> Unit) {
    val menuState = opensMenu?.let {
        stringResource(if (it) R.string.progress_details_expanded else R.string.progress_details_collapsed)
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        },
        modifier = Modifier.heightIn(min = 48.dp).semantics {
            this.selected = selected
            if (menuState == null) {
                role = Role.RadioButton
            } else {
                role = Role.Button
                stateDescription = menuState
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProgressSelectionSheet(
    title: String,
    searchPlaceholder: String,
    noMatchesText: String,
    onDismiss: () -> Unit,
    options: List<Pair<String, String>>,
    selectedId: String?,
    emptyText: String?,
    onSelect: (String) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(options, query, locale) {
        val needle = normalizeForSearch(query, locale)
        if (needle.isEmpty()) options
        else options.filter { (_, label) -> normalizeForSearch(label, locale).contains(needle) }
    }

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
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                // Marks the sheet content as an overlay chooser so popup-scoped semantics stay consistent.
                .semantics { popup() }
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .semantics { heading() }
            )
            if (options.isEmpty() && emptyText != null) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag(PROGRESS_SELECTION_SEARCH_TAG),
                    singleLine = true,
                    placeholder = { Text(searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.progress_search_clear))
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(12.dp)
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = noMatchesText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(filtered, key = { it.first }) { (id, label) ->
                            val isSelected = id == selectedId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.RadioButton) { onDismiss(); onSelect(id) }
                                    .semantics { selected = isSelected }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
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

private val COMBINING_MARKS = Regex("\\p{Mn}+")

internal fun normalizeForSearch(value: String, locale: Locale): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase(locale)

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun Body(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 2.dp))
}

@Composable
private fun rememberDateFormat(zoneId: ZoneId): DateFormat {
    val locale = LocalConfiguration.current.locales[0]
    return remember(zoneId, locale) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = TimeZone.getTimeZone(zoneId) }
    }
}

@Composable
private fun rememberShortDateFormat(zoneId: ZoneId): DateFormat {
    val locale = LocalConfiguration.current.locales[0]
    return remember(zoneId, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd")
        SimpleDateFormat(pattern, locale).apply { timeZone = TimeZone.getTimeZone(zoneId) }
    }
}

@Composable
private fun metricDefinition(metric: AnalyticsMetric, unit: WeightUnit): String = when (metric) {
    AnalyticsMetric.WORKOUTS -> stringResource(R.string.analytics_def_workouts)
    AnalyticsMetric.COMPLETED_SETS -> stringResource(R.string.progress_metric_sets_def)
    AnalyticsMetric.REPS -> stringResource(R.string.progress_metric_reps_def)
    AnalyticsMetric.EXTERNAL_LOAD_VOLUME -> stringResource(R.string.progress_metric_volume_def) + " " +
        stringResource(R.string.analytics_def_volume_units, unit.symbol)
    AnalyticsMetric.REVIEWED_PRIMARY_DOSE -> stringResource(R.string.progress_dose_policy)
}

/** Counts are whole numbers by construction; volume is rounded only here, for display. */
@Composable
private fun metricValue(metric: AnalyticsMetric, value: Double, unit: WeightUnit): String {
    val locale = LocalConfiguration.current.locales[0]
    val count = value.toInt()
    return when (metric) {
        AnalyticsMetric.WORKOUTS -> pluralStringResource(R.plurals.count_workouts, count, LocaleFormatting.formatCount(count, locale))
        AnalyticsMetric.COMPLETED_SETS, AnalyticsMetric.REVIEWED_PRIMARY_DOSE ->
            pluralStringResource(R.plurals.count_sets, count, LocaleFormatting.formatCount(count, locale))
        AnalyticsMetric.REPS -> pluralStringResource(R.plurals.count_reps, count, LocaleFormatting.formatCount(count, locale))
        AnalyticsMetric.EXTERNAL_LOAD_VOLUME ->
            stringResource(R.string.progress_volume_tonnage, LocaleFormatting.formatVolume(value, locale), unit.symbol)
    }
}

@Composable
internal fun observationValue(shape: PerformanceShape, observation: PerformanceObservation, unit: WeightUnit): String {
    val locale = LocalConfiguration.current.locales[0]
    fun reps(value: Int) = LocaleFormatting.formatCount(value, locale)
    return when (shape) {
        PerformanceShape.WEIGHTED_REPS -> stringResource(R.string.progress_performance_weight_reps,
            LocaleFormatting.formatMeasurement(observation.value, locale), unit.symbol, reps(requireNotNull(observation.reps)))
        PerformanceShape.BODYWEIGHT_REPS -> pluralStringResource(R.plurals.count_reps, observation.value.toInt(), reps(observation.value.toInt()))
        PerformanceShape.ASSISTED_REPS -> {
            val repsText = pluralStringResource(R.plurals.count_reps, observation.value.toInt(), reps(observation.value.toInt()))
            observation.secondaryValue?.let {
                stringResource(R.string.analytics_value_assisted, repsText, LocaleFormatting.formatMeasurement(it, locale), unit.symbol)
            } ?: repsText
        }
        PerformanceShape.HOLD_DURATION, PerformanceShape.TIME_ONLY ->
            stringResource(R.string.prescription_seconds, LocaleFormatting.formatCount(observation.value.toInt(), locale))
        PerformanceShape.DISTANCE_ONLY -> stringResource(R.string.prescription_meters, LocaleFormatting.formatMeasurement(observation.value, locale))
        PerformanceShape.DISTANCE_AND_TIME -> stringResource(R.string.analytics_value_distance_time,
            stringResource(R.string.prescription_meters, LocaleFormatting.formatMeasurement(observation.value, locale)),
            stringResource(R.string.prescription_seconds, LocaleFormatting.formatCount(requireNotNull(observation.secondaryValue).toInt(), locale)))
    }
}

/** A value at the precision the card shows it, so a shown difference reconciles with shown endpoints. */
// Rounds the shortest decimal form, as the platform number formatter does, not the exact binary value.
private fun displayed(value: Double): Double =
    value.toBigDecimal().setScale(MeasurementPrecision.EDITABLE_FRACTION_DIGITS, java.math.RoundingMode.HALF_UP).toDouble()

@Composable
internal fun performanceChange(
    shape: PerformanceShape,
    previous: PerformanceObservation,
    current: PerformanceObservation,
    unit: WeightUnit
): String = signedDifference(shape, displayed(current.value) - displayed(previous.value), unit)

/** The recorded difference in the shape's own unit, with an explicit sign and no percentage. */
@Composable
private fun signedDifference(shape: PerformanceShape, difference: Double, unit: WeightUnit): String {
    val locale = LocalConfiguration.current.locales[0]
    val magnitude = displayed(kotlin.math.abs(difference))
    val sign = when {
        magnitude == 0.0 -> ""
        difference > 0 -> "+"
        else -> "−"
    }
    val text = when (shape) {
        PerformanceShape.WEIGHTED_REPS -> stringResource(R.string.progress_volume_value, LocaleFormatting.formatMeasurement(magnitude, locale), unit.symbol)
        PerformanceShape.BODYWEIGHT_REPS, PerformanceShape.ASSISTED_REPS ->
            pluralStringResource(R.plurals.count_reps, magnitude.toInt(), LocaleFormatting.formatCount(magnitude.toInt(), locale))
        PerformanceShape.HOLD_DURATION, PerformanceShape.TIME_ONLY ->
            stringResource(R.string.prescription_seconds, LocaleFormatting.formatCount(magnitude.toInt(), locale))
        PerformanceShape.DISTANCE_ONLY, PerformanceShape.DISTANCE_AND_TIME ->
            stringResource(R.string.prescription_meters, LocaleFormatting.formatMeasurement(magnitude, locale))
    }
    return sign + text
}

private fun AnalyticsMetric.noMatchesRes(): Int = when (this) {
    AnalyticsMetric.WORKOUTS -> R.string.analytics_no_matches_workouts
    AnalyticsMetric.COMPLETED_SETS -> R.string.analytics_no_matches
    AnalyticsMetric.REPS -> R.string.analytics_no_matches_reps
    AnalyticsMetric.EXTERNAL_LOAD_VOLUME -> R.string.analytics_no_matches_volume
    AnalyticsMetric.REVIEWED_PRIMARY_DOSE -> R.string.analytics_no_matches_dose
}

private fun AnalyticsMetric.labelRes(): Int = when (this) {
    AnalyticsMetric.WORKOUTS -> R.string.analytics_metric_workouts
    AnalyticsMetric.COMPLETED_SETS -> R.string.analytics_metric_sets
    AnalyticsMetric.REPS -> R.string.analytics_metric_reps
    AnalyticsMetric.EXTERNAL_LOAD_VOLUME -> R.string.analytics_metric_volume
    AnalyticsMetric.REVIEWED_PRIMARY_DOSE -> R.string.analytics_metric_dose
}

private fun PerformanceShape.labelRes(): Int = when (this) {
    PerformanceShape.WEIGHTED_REPS -> R.string.analytics_shape_weighted
    PerformanceShape.BODYWEIGHT_REPS -> R.string.analytics_shape_bodyweight
    PerformanceShape.ASSISTED_REPS -> R.string.analytics_shape_assisted
    PerformanceShape.HOLD_DURATION -> R.string.analytics_shape_hold
    PerformanceShape.DISTANCE_ONLY -> R.string.analytics_shape_distance
    PerformanceShape.TIME_ONLY -> R.string.analytics_shape_time
    PerformanceShape.DISTANCE_AND_TIME -> R.string.analytics_shape_distance_time
}
