package wallcrawl.elopenmike.com.feature.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.feature.personalize.PersonalizeCard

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
    val useSingleColumn = LocalDensity.current.fontScale >= 1.5f
    val hasVolume = summary.totalVolume > 0
    val volume = if (hasVolume) {
        stringResource(
            R.string.progress_volume_tonnage,
            LocaleFormatting.formatVolume(summary.totalVolume, locale),
            summary.unit.symbol
        )
    } else {
        stringResource(R.string.summary_no_external_volume)
    }
    val durationValue = stringResource(
        R.string.summary_duration_value,
        LocaleFormatting.formatCount(summary.durationMinutes, locale)
    )
    val setsValue = LocaleFormatting.formatCount(summary.totalSetsCompleted, locale)
    val prValue = LocaleFormatting.formatCount(summary.prCount, locale)
    val hasPrs = summary.prCount > 0

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.summary_success_content_description),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Text(
                text = summary.workoutName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }

        if (useSingleColumn) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryMetricCard(
                    icon = Icons.Outlined.Schedule,
                    label = stringResource(R.string.summary_metric_duration),
                    value = durationValue,
                    modifier = Modifier.fillMaxWidth()
                )
                SummaryMetricCard(
                    icon = Icons.Default.CheckCircleOutline,
                    label = stringResource(R.string.summary_metric_sets),
                    value = setsValue,
                    modifier = Modifier.fillMaxWidth()
                )
                SummaryMetricCard(
                    icon = Icons.Default.FitnessCenter,
                    label = stringResource(R.string.summary_metric_volume),
                    value = volume,
                    compactValueStyle = !hasVolume,
                    modifier = Modifier.fillMaxWidth()
                )
                SummaryMetricCard(
                    icon = Icons.Default.EmojiEvents,
                    label = stringResource(R.string.summary_metric_prs),
                    value = prValue,
                    highlighted = hasPrs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("summary-pr-card")
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryMetricCard(
                        icon = Icons.Outlined.Schedule,
                        label = stringResource(R.string.summary_metric_duration),
                        value = durationValue,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SummaryMetricCard(
                        icon = Icons.Default.CheckCircleOutline,
                        label = stringResource(R.string.summary_metric_sets),
                        value = setsValue,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryMetricCard(
                        icon = Icons.Default.FitnessCenter,
                        label = stringResource(R.string.summary_metric_volume),
                        value = volume,
                        compactValueStyle = !hasVolume,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SummaryMetricCard(
                        icon = Icons.Default.EmojiEvents,
                        label = stringResource(R.string.summary_metric_prs),
                        value = prValue,
                        highlighted = hasPrs,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("summary-pr-card")
                    )
                }
            }
        }

        if (advancedPartialProgram) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.guided_summary_partial),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (showPersonalize && !hidden) PersonalizeCard(
            title = stringResource(R.string.personalize_summary_title),
            body = stringResource(R.string.personalize_summary_body),
            onPersonalize = onPersonalize,
            onDismiss = { hidden = true },
            dismissLabel = stringResource(R.string.personalize_not_now)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
            if (onOpenDetails != null) {
                TextButton(onClick = onOpenDetails, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.guided_view_workout),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    compactValueStyle: Boolean = false
) {
    val containerColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val labelColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconTint: Color = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderStroke = if (highlighted) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                    color = labelColor
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = if (compactValueStyle) {
                    MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    )
                },
                color = contentColor
            )
        }
    }
}
