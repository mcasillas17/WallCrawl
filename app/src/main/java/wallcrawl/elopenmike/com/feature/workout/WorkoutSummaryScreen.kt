package wallcrawl.elopenmike.com.feature.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.feature.personalize.PersonalizeCard
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting

@Composable
fun WorkoutSummaryScreen(
    summary: WorkoutSummary,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDetails: (() -> Unit)? = null,
    advancedPartialProgram: Boolean = false,
    showPersonalize: Boolean = false,
    onPersonalize: () -> Unit = {},
    saveRoutineState: SaveRoutineState = SaveRoutineState.Idle,
    onSaveAsRoutine: (() -> Unit)? = null,
    onOpenSavedRoutine: ((String) -> Unit)? = null
) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val volume = if (summary.totalVolume > 0) {
        stringResource(R.string.progress_volume_tonnage,
            LocaleFormatting.formatVolume(summary.totalVolume, locale), summary.unit.symbol)
    } else stringResource(R.string.summary_no_external_volume)
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.summary_success_content_description),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(summary.workoutName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        WallCrawlCard(contentPadding = 12.dp) {
            SummaryMetric(stringResource(R.string.summary_metric_duration), stringResource(R.string.summary_duration_value,
                LocaleFormatting.formatCount(summary.durationMinutes, locale)))
            SummaryMetric(stringResource(R.string.summary_metric_sets), LocaleFormatting.formatCount(summary.totalSetsCompleted, locale))
            SummaryMetric(stringResource(R.string.summary_metric_volume), volume)
            if (summary.prCount > 0) SummaryMetric(stringResource(R.string.summary_metric_prs),
                LocaleFormatting.formatCount(summary.prCount, locale))
        }
        if (advancedPartialProgram) Text(stringResource(R.string.guided_summary_partial),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        if (showPersonalize && !hidden) PersonalizeCard(
            title = stringResource(R.string.personalize_summary_title),
            body = stringResource(R.string.personalize_summary_body),
            onPersonalize = onPersonalize,
            onDismiss = { hidden = true },
            dismissLabel = stringResource(R.string.personalize_not_now)
        )
        WallCrawlPrimaryButton(stringResource(R.string.summary_action_done), onDone)
        if (onSaveAsRoutine != null) {
            when (saveRoutineState) {
                is SaveRoutineState.Saved -> {
                    Text(
                        stringResource(R.string.routine_saved),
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
                else -> {
                    WallCrawlOutlinedButton(
                        text = stringResource(
                            if (saveRoutineState is SaveRoutineState.Saving) R.string.routine_saving
                            else R.string.routine_save_action
                        ),
                        onClick = onSaveAsRoutine,
                        enabled = saveRoutineState !is SaveRoutineState.Saving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (saveRoutineState is SaveRoutineState.Failed) {
                        Text(
                            stringResource(saveRoutineState.messageRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                }
            }
        }
        if (onOpenDetails != null) TextButton(onClick = onOpenDetails, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.guided_view_workout), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
