package wallcrawl.elopenmike.com.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary

@Composable
internal fun TodayDeloadCard(
    state: TodayDeloadState,
    onAction: (DeloadAction) -> Unit,
    enabled: Boolean,
    workout: GeneratedWorkout?,
    unit: WeightUnit?
) {
    val accepted = state.acceptedChoice != null
    val offer = state.acceptedChoice?.offer ?: state.offer ?: return
    Text(
        text = stringResource(when (offer.source) {
            DeloadSource.EXPLICIT_REQUEST -> R.string.today_deload_reason_request
            DeloadSource.RETURNING -> R.string.today_deload_reason_returning
        }),
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        text = stringResource(R.string.today_deload_effect),
        style = MaterialTheme.typography.bodyMedium
    )
    if (accepted) {
        Text(
            text = stringResource(R.string.today_deload_accepted_detail),
            style = MaterialTheme.typography.bodyMedium
        )
        WallCrawlSecondaryButton(
            text = stringResource(R.string.today_deload_cancel),
            onClick = { onAction(DeloadAction.CANCEL) },
            enabled = enabled
        )
    } else {
        val decisions = workout?.progressionDecisions.orEmpty()
        if (unit != null && decisions.isNotEmpty()) {
            Text(
                text = stringResource(R.string.today_deload_preview_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { heading() }
            )
            decisions.forEach { decision ->
                val reference = decision.referencePrescription
                val previewShape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, previewShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, previewShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = LocalExerciseVocabulary.current.exerciseName(decision.exerciseId),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    PrescriptionPreview(
                        PlannedExercise(
                            decision.exerciseId,
                            reference.copy(targetSets = (reference.targetSets - 1).coerceAtLeast(1))
                        ),
                        unit
                    )
                }
            }
        } else {
            Text(
                text = stringResource(R.string.guided_train_adjustment_unavailable),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WallCrawlPrimaryButton(
                text = stringResource(R.string.today_deload_accept),
                onClick = { onAction(DeloadAction.ACCEPT) },
                enabled = enabled && unit != null && decisions.isNotEmpty()
            )
            val fontScale = LocalConfiguration.current.fontScale
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 280.dp && fontScale < 1.4f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.today_deload_decline),
                            onClick = { onAction(DeloadAction.DECLINE) },
                            modifier = Modifier.weight(1f),
                            enabled = enabled
                        )
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.today_deload_dismiss),
                            onClick = { onAction(DeloadAction.DISMISS) },
                            modifier = Modifier.weight(1f),
                            enabled = enabled
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.today_deload_decline),
                            onClick = { onAction(DeloadAction.DECLINE) },
                            enabled = enabled
                        )
                        WallCrawlSecondaryButton(
                            text = stringResource(R.string.today_deload_dismiss),
                            onClick = { onAction(DeloadAction.DISMISS) },
                            enabled = enabled
                        )
                    }
                }
            }
        }
    }
}

/** "2 × 6–8", "1 × 30 s", with any hold: the dose line both previews share. */
@Composable
internal fun prescriptionSetsText(target: ExercisePrescription): String {
    val locale = LocalConfiguration.current.locales[0]
    fun count(value: Int) = LocaleFormatting.formatCount(value, locale)
    val values = buildList {
        target.repRange?.let { add(if (it.min == it.max) count(it.min)
            else stringResource(R.string.prescription_rep_range, count(it.min), count(it.max))) }
        target.targetDurationSeconds?.let { add(stringResource(R.string.prescription_seconds, count(it))) }
        target.targetDistanceMeters?.let { add(stringResource(R.string.prescription_meters,
            LocaleFormatting.formatMeasurement(it, locale))) }
    }
    val sets = stringResource(R.string.prescription_sets_by_reps, count(target.targetSets), values.joinToString(" · "))
    return target.holdSeconds?.let { stringResource(R.string.workout_target_with_hold, sets, count(it)) } ?: sets
}

@Composable
internal fun PrescriptionPreview(exercise: PlannedExercise, unit: WeightUnit) {
    val locale = LocalConfiguration.current.locales[0]
    fun count(value: Int) = LocaleFormatting.formatCount(value, locale)
    val target = exercise.prescription
    Text(prescriptionSetsText(target))
    target.targetWeight?.let { Text(stringResource(R.string.previous_load, LocaleFormatting.formatMeasurement(it, locale), unit.symbol)) }
    target.targetAssistanceWeight?.let { Text(stringResource(R.string.workout_assistance, LocaleFormatting.formatMeasurement(it, locale), unit.symbol)) }
    Text(stringResource(R.string.today_deload_preview_rest, stringResource(R.string.prescription_seconds, count(target.restSeconds))))
    target.effortTarget?.let {
        Text(stringResource(R.string.today_deload_preview_effort, stringResource(R.string.prescription_rep_range, count(it.minRir), count(it.maxRir))))
    }
}
