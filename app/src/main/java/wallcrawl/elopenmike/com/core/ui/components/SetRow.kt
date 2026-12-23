package wallcrawl.elopenmike.com.core.ui.components

import java.text.DecimalFormatSymbols
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.annotation.StringRes
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import wallcrawl.elopenmike.com.core.model.MeasurementPrecision
import wallcrawl.elopenmike.com.core.model.WeightUnit
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetValuesDraft
import wallcrawl.elopenmike.com.core.model.asPerformanceInput
import wallcrawl.elopenmike.com.core.ai.FirstWeightGuidance
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.feature.workout.HoldTimerMode
import wallcrawl.elopenmike.com.feature.workout.HoldTimerState
import wallcrawl.elopenmike.com.feature.workout.HoldTimerUiState

/** One editable measurement of a set, with the step a gym-floor adjustment actually uses. */
enum class SetInputField(
    @StringRes val labelRes: Int,
    val increments: List<Double>,
    val isDecimal: Boolean,
    val maximum: Double
) {
    LOAD(R.string.set_field_load, increments = listOf(2.5, 1.0, 0.1, 0.01), isDecimal = true, maximum = 100_000.0),
    ASSISTANCE(R.string.set_field_assist, increments = listOf(2.5, 1.0, 0.1, 0.01), isDecimal = true, maximum = 100_000.0),
    REPS(R.string.set_field_reps, increments = listOf(1.0), isDecimal = false, maximum = 1_000.0),
    DURATION(R.string.set_field_seconds, increments = listOf(5.0, 1.0), isDecimal = false, maximum = 86_400.0),
    DISTANCE(R.string.set_field_meters, increments = listOf(50.0, 1.0, 0.1, 0.01), isDecimal = true, maximum = 1_000_000.0);

    val stepSize: Double get() = increments.first()

    /**
     * One step up or down from [current], clamped to the range the repository accepts.
     *
     * With no current value the first step starts from [fallback] -- the planned target
     * for this set -- so the control offers what was prescribed instead of inventing a
     * value. With no target either, stepping up starts at one step.
     */
    fun stepped(current: Double?, increase: Boolean, fallback: Double? = null, increment: Double = stepSize): Double {
        if (current == null && fallback != null && increase) return fallback.coerceIn(0.0, maximum)
        val base = current ?: 0.0
        val next = (base.toBigDecimal() + (if (increase) increment else -increment).toBigDecimal()).toDouble()
        return next.coerceIn(0.0, maximum)
    }

    /** The value this field recorded in a previous comparable set, if it completed one. */
    fun previousValue(previousSet: WorkoutSet?): Double? {
        val set = previousSet?.takeIf { it.isCompleted } ?: return null
        return when (this) {
            LOAD -> set.completedWeight
            ASSISTANCE -> set.completedAssistanceWeight
            REPS -> set.completedReps?.toDouble()
            DURATION -> set.completedDurationSeconds?.toDouble()
            DISTANCE -> set.completedDistanceMeters
        }
    }

    /** Parses and validates keyboard-entered text for this field. */
    fun parseTypedInput(raw: String): TypedFieldInputResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return TypedFieldInputResult.Empty
        if (!isDecimal) {
            val parsed = LocaleFormatting.parseIntInput(trimmed)
                ?: return TypedFieldInputResult.InvalidInteger
            val asDouble = parsed.toDouble()
            return if (asDouble in 0.0..maximum) TypedFieldInputResult.Valid(asDouble)
            else TypedFieldInputResult.OutOfRange
        }
        val separatorIndex = trimmed.indexOfFirst { it == '.' || it == ',' }
        if (separatorIndex >= 0) {
            val fractionDigits = trimmed.length - separatorIndex - 1
            if (fractionDigits > MeasurementPrecision.EDITABLE_FRACTION_DIGITS) {
                return TypedFieldInputResult.InvalidDecimal
            }
        }
        val parsed = LocaleFormatting.parseDecimalInput(trimmed)
            ?: return TypedFieldInputResult.InvalidDecimal
        return if (parsed in 0.0..maximum) TypedFieldInputResult.Valid(parsed)
        else TypedFieldInputResult.OutOfRange
    }

    companion object {
        /** Only the measurements this exercise type supports, in logging order. */
        fun forType(exerciseType: ExerciseType): List<SetInputField> = when (exerciseType) {
            ExerciseType.WEIGHT_REPS -> listOf(LOAD, REPS)
            ExerciseType.BODYWEIGHT_REPS -> listOf(REPS)
            ExerciseType.ASSISTED_BODYWEIGHT -> listOf(ASSISTANCE, REPS)
            ExerciseType.DURATION -> listOf(DURATION)
            ExerciseType.DISTANCE_DURATION -> listOf(DISTANCE, DURATION)
        }
    }
}

sealed interface TypedFieldInputResult {
    data object Empty : TypedFieldInputResult
    data class Valid(val value: Double) : TypedFieldInputResult
    data object InvalidInteger : TypedFieldInputResult
    data object InvalidDecimal : TypedFieldInputResult
    data object OutOfRange : TypedFieldInputResult
}

/**
 * Plain, non-diagnostic wording for a typed stop reason.
 *
 * [SetStopReason.PAIN_STOP] says only that the user chose to stop; it is never phrased as
 * a symptom, an injury, or advice, in any language.
 */
@Composable
fun stopReasonLabel(reason: SetStopReason): String = stringResource(reason.labelRes)

/** Remaining rest as minutes and seconds, with the reader's digits. */
@Composable
fun restCountdownLabel(remainingSeconds: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val (minutes, seconds) = LocaleFormatting.countdownParts(remainingSeconds, locale)
    return stringResource(R.string.rest_countdown, minutes, seconds)
}

private fun SetInputField.target(set: WorkoutSet): Double? = when (this) {
    SetInputField.LOAD -> set.targetWeight
    SetInputField.ASSISTANCE -> set.targetAssistanceWeight
    SetInputField.REPS -> set.targetReps?.toDouble()
    SetInputField.DURATION -> set.targetDurationSeconds?.toDouble()
    SetInputField.DISTANCE -> set.targetDistanceMeters
}

private fun SetInputField.recorded(set: WorkoutSet): Double? = when (this) {
    SetInputField.LOAD -> set.completedWeight
    SetInputField.ASSISTANCE -> set.completedAssistanceWeight
    SetInputField.REPS -> set.completedReps?.toDouble()
    SetInputField.DURATION -> set.completedDurationSeconds?.toDouble()
    SetInputField.DISTANCE -> set.completedDistanceMeters
}

internal fun exactMeasurement(value: Double, decimal: Char): String =
    value.toBigDecimal().stripTrailingZeros().toPlainString().replace('.', decimal)

@Composable
private fun countRange(min: Int, max: Int, locale: java.util.Locale): String {
    val first = LocaleFormatting.formatCount(min, locale)
    return if (min == max) first else stringResource(R.string.prescription_rep_range, first, LocaleFormatting.formatCount(max, locale))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GymFloorSetRow(
    set: WorkoutSet,
    weightUnit: String,
    previousSet: WorkoutSet?,
    onCompletionChanged: (values: SetValuesDraft, completed: Boolean) -> Unit,
    onSkipSet: (SetStopReason, SetValuesDraft) -> Unit,
    onRecordEffort: (rpe: Float?, rir: Int?) -> Unit,
    onRecordFeltManageable: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    precedingWorkSet: WorkoutSet? = null,
    firstWeightGuidance: FirstWeightGuidance = FirstWeightGuidance(),
    prescription: ExercisePrescription? = null,
    holdTimer: HoldTimerUiState = HoldTimerUiState.Idle,
    defaultUnilateralHold: Boolean = false,
    onStartHoldTimer: (targetSeconds: Int, mode: HoldTimerMode, usePrep: Boolean, switchSides: Boolean) -> Unit = { _, _, _, _ -> },
    onSkipHoldPrep: () -> Unit = {},
    onPauseHoldTimer: () -> Unit = {},
    onResumeHoldTimer: () -> Unit = {},
    onFinishHoldTimer: () -> Unit = {},
    onResetHoldTimer: () -> Unit = {},
    showPlateHelper: Boolean = false,
    plateHelperUnit: WeightUnit? = null,
    plateHelperDefaultBarWeight: Double? = null,
    onLoadDraftChanged: ((Double?) -> Unit)? = null,
    displaySetNumber: Int = set.setNumber,
    extraActions: @Composable () -> Unit = {},
    layout: @Composable (fields: @Composable () -> Unit, actions: @Composable () -> Unit) -> Unit = { fields, actions ->
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            fields()
            actions()
        }
    }
) {
    val locale = LocalConfiguration.current.locales[0]
    val haptics = LocalHapticFeedback.current
    val decimal = DecimalFormatSymbols.getInstance(locale).decimalSeparator.takeIf { it == ',' } ?: '.'
    val fields = SetInputField.forType(set.exerciseType)
    val setNumber = LocaleFormatting.formatCount(displaySetNumber, locale)
    // Only overrides are saved. Untouched legacy/null measurements follow the recorded row.
    var edits by rememberSaveable(set.id) { mutableStateOf(hashMapOf<String, String>()) }
    var showStopReasons by rememberSaveable(set.id) { mutableStateOf(false) }
    var showFeedback by rememberSaveable(set.id) { mutableStateOf(false) }
    var editingFieldName by rememberSaveable(set.id) { mutableStateOf<String?>(null) }
    var showPlateCalculator by rememberSaveable(set.id) { mutableStateOf(false) }
    var useReferenceRack by rememberSaveable(set.id, firstWeightGuidance.reference?.sourceSetId,
        firstWeightGuidance.reference?.weight, firstWeightGuidance.reference?.unit) { mutableStateOf(false) }
    var manualWeight by rememberSaveable(set.id) { mutableStateOf(false) }
    var submitted by rememberSaveable(set.id) { mutableStateOf(false) }
    var appliedHoldSequence by rememberSaveable(set.id) { mutableLongStateOf(0L) }

    val carriedLoad = precedingWorkSet?.completedWeight?.takeIf {
        !set.isResolved && set.exerciseType == ExerciseType.WEIGHT_REPS && set.targetWeight == null &&
            it.isFinite() && it > 0.0 && it <= SetInputField.LOAD.maximum
    }
    fun initial(field: SetInputField) = field.recorded(set) ?: if (set.isResolved) null
        else field.target(set) ?: carriedLoad.takeIf { field == SetInputField.LOAD }
    fun textFor(field: SetInputField) = edits[field.name]?.replace('.', decimal)?.replace(',', decimal)
        ?: initial(field)?.let { exactMeasurement(it, decimal) }.orEmpty()
    fun parsed(field: SetInputField): Double? {
        val text = edits[field.name] ?: return initial(field)
        return if (field.isDecimal) LocaleFormatting.parseExactMeasurement(text) else LocaleFormatting.parseIntInput(text)?.toDouble()
    }
    fun edit(field: SetInputField, value: String) {
        submitted = false
        edits = HashMap(edits).apply { put(field.name, value) }
    }
    fun draft(partial: Boolean = false): SetValuesDraft {
        fun number(field: SetInputField): Double? {
            if (field !in fields) return null
            if (partial && field.name !in edits) return field.recorded(set)
            val value = parsed(field)
            if (partial && !textFor(field).isBlank() && (value == null || value !in 0.0..field.maximum)) {
                return field.recorded(set)
            }
            return value?.takeIf { it in 0.0..field.maximum }
        }
        return SetValuesDraft(
            reps = number(SetInputField.REPS)?.toInt(), weight = number(SetInputField.LOAD),
            assistanceWeight = number(SetInputField.ASSISTANCE),
            durationSeconds = number(SetInputField.DURATION)?.toInt(),
            distanceMeters = number(SetInputField.DISTANCE)
        )
    }
    val error = fields.firstNotNullOfOrNull { field ->
        val text = textFor(field)
        val value = parsed(field)
        when {
            text.isBlank() -> null
            value == null -> stringResource(R.string.set_field_incomplete_number)
            value > field.maximum -> stringResource(R.string.guided_set_maximum,
                stringResource(field.labelRes), LocaleFormatting.formatCount(field.maximum.toInt(), locale))
            else -> null
        }
    } ?: if (!draft().asPerformanceInput(true).isSubmittableFor(set.exerciseType)) {
        stringResource(when (set.exerciseType) {
            ExerciseType.WEIGHT_REPS -> R.string.guided_set_need_load_reps
            ExerciseType.BODYWEIGHT_REPS, ExerciseType.ASSISTED_BODYWEIGHT -> R.string.guided_set_need_reps
            ExerciseType.DURATION -> R.string.guided_set_need_duration
            ExerciseType.DISTANCE_DURATION -> R.string.guided_set_need_distance_duration
        })
    } else null

    LaunchedEffect(set, submitted, saving) {
        if (submitted && !saving && set.isCompleted && fields.all { parsed(it) == it.recorded(set) }) {
            edits = hashMapOf()
            submitted = false
        }
    }

    val finishedHold = (holdTimer.state as? HoldTimerState.Finished)?.takeIf { it.setId == set.id }
    LaunchedEffect(finishedHold?.completionSequence) {
        if (finishedHold != null && finishedHold.completionSequence > appliedHoldSequence) {
            appliedHoldSequence = finishedHold.completionSequence
            edit(SetInputField.DURATION, finishedHold.completedSeconds.toString())
        }
    }

    val currentLoadDraft = if (SetInputField.LOAD in fields) parsed(SetInputField.LOAD) else null
    LaunchedEffect(set.id, currentLoadDraft) {
        onLoadDraftChanged?.invoke(currentLoadDraft)
    }

    val needsStartingWeight = set.exerciseType == ExerciseType.WEIGHT_REPS && !set.isResolved &&
        textFor(SetInputField.LOAD).isBlank()
    val inputs: @Composable () -> Unit = {
        if (set.exerciseType == ExerciseType.DURATION && (!set.isResolved || holdTimer.isForSet(set.id))) {
            val targetSeconds = parsed(SetInputField.DURATION)?.toInt()?.takeIf { it > 0 }
                ?: set.targetDurationSeconds
                ?: 30
            HoldTimerCard(
                setId = set.id,
                targetSeconds = targetSeconds,
                holdTimer = holdTimer,
                defaultUnilateral = defaultUnilateralHold,
                enabled = !saving,
                onStart = onStartHoldTimer,
                onSkipPrep = onSkipHoldPrep,
                onPause = onPauseHoldTimer,
                onResume = onResumeHoldTimer,
                onFinish = onFinishHoldTimer,
                onReset = onResetHoldTimer
            )
        }
        val targetLoad = if (set.exerciseType == ExerciseType.ASSISTED_BODYWEIGHT) set.targetAssistanceWeight else set.targetWeight
        if (!set.isResolved && targetLoad != null) {
            Text(stringResource(if (set.exerciseType == ExerciseType.ASSISTED_BODYWEIGHT) R.string.workout_assistance
                else R.string.guided_planned_weight, exactMeasurement(targetLoad, decimal), weightUnit),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (needsStartingWeight) {
            val title = if (firstWeightGuidance.perDumbbell) R.string.guided_choose_per_dumbbell else R.string.guided_choose_starting_weight
            Text(stringResource(title, weightUnit), style = MaterialTheme.typography.titleMedium)
            val range = prescription?.repRange
            val effort = prescription?.effortTarget
            if (range != null) {
                val reps = countRange(range.min, range.max, locale)
                val cue = if (effort == null) stringResource(R.string.guided_weight_for_reps, reps)
                    else stringResource(R.string.guided_weight_for_effort, reps, countRange(effort.minRir, effort.maxRir, locale))
                Text(cue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            firstWeightGuidance.reference?.let { ref ->
                Text(stringResource(R.string.guided_other_lift_logged,
                    LocalExerciseVocabulary.current.exerciseName(ref.exerciseId),
                    LocaleFormatting.formatMeasurement(ref.weight, locale), ref.unit.symbol,
                    LocaleFormatting.formatCount(ref.reps, locale)), style = MaterialTheme.typography.bodyMedium)
                if (!useReferenceRack && firstWeightGuidance.confirmedReferenceChoices.isNotEmpty()) {
                    TextButton(onClick = { useReferenceRack = true; manualWeight = false }, enabled = !saving) {
                        Text(stringResource(R.string.guided_confirm_per_dumbbell))
                    }
                }
            }
        } else if (carriedLoad != null && SetInputField.LOAD.name !in edits) {
            Text(stringResource(R.string.guided_weight_from_set, LocaleFormatting.formatCount(precedingWorkSet.setNumber, locale)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        set.stopReason?.let { Text(stopReasonLabel(it), style = MaterialTheme.typography.labelLarge) }
        fields.forEach { field ->
            val label = stringResource(field.labelRes)
            val fieldName = when {
                field == SetInputField.LOAD && firstWeightGuidance.perDumbbell && set.targetWeight == null ->
                    stringResource(R.string.rack_weight_label, weightUnit)
                field == SetInputField.LOAD || field == SetInputField.ASSISTANCE ->
                    stringResource(R.string.set_field_with_unit, label, weightUnit)
                else -> label
            }
            val rackChoices = if (useReferenceRack && firstWeightGuidance.confirmedReferenceChoices.isNotEmpty())
                firstWeightGuidance.confirmedReferenceChoices else firstWeightGuidance.rackChoices
            if (field == SetInputField.LOAD && needsStartingWeight && rackChoices.isNotEmpty() && !manualWeight) {
                Text(stringResource(R.string.guided_from_your_rack), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rackChoices.forEach { amount ->
                        val number = exactMeasurement(amount, decimal)
                        val choose = stringResource(R.string.guided_choose_weight, number, weightUnit)
                        Box(Modifier.weight(1f).sizeIn(minWidth = 48.dp, minHeight = MIN_TOUCH_TARGET)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .clickable(enabled = !saving, role = Role.Button) { edit(field, number) }
                            .semantics { contentDescription = choose }, contentAlignment = Alignment.Center) {
                            Text(
                                number,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    TextButton(onClick = { manualWeight = true }, enabled = !saving) {
                        Text(stringResource(R.string.guided_other_weight))
                    }
                }
            } else {
                val description = stringResource(R.string.set_field_value_accessibility, fieldName, setNumber)
                var stepIndex by rememberSaveable(set.id, field) { mutableStateOf(0) }
                val increment = field.increments[stepIndex]

                fun step(increase: Boolean) {
                    val current = parsed(field)
                    val next = field.stepped(current, increase, field.target(set), increment)
                    val optional = field == SetInputField.ASSISTANCE || set.exerciseType == ExerciseType.DISTANCE_DURATION
                    val clear = optional && !increase && (current == null || current == 0.0)
                    val value = if (clear) "" else exactMeasurement(next, decimal)
                    if (value != textFor(field)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        edit(field, value)
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (field.increments.size > 1) {
                        val amount = exactMeasurement(increment, decimal)
                        val adjustDescription = stringResource(R.string.guided_change_step, fieldName, amount)
                        Column(
                            Modifier.weight(1f).heightIn(min = MIN_TOUCH_TARGET)
                                .clickable(enabled = !saving, role = Role.Button) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    stepIndex = (stepIndex + 1) % field.increments.size
                                }.semantics(mergeDescendants = true) { contentDescription = adjustDescription },
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                        ) {
                            Text(
                                fieldName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "±$amount",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    } else {
                        Text(fieldName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                    StepButton(false, stringResource(R.string.set_field_decrease_accessibility, label, setNumber),
                        { step(false) }, enabled = !saving, repeatOnHold = (parsed(field) ?: 0.0) > 0.0)
                    val enterValueAction = stringResource(R.string.set_field_enter_value)
                    Box(Modifier.weight(1f).heightIn(min = MIN_TOUCH_TARGET)
                        .clickable(enabled = !saving, role = Role.Button, onClickLabel = enterValueAction) {
                            editingFieldName = field.name
                        }
                        .semantics(mergeDescendants = true) { contentDescription = description },
                        contentAlignment = Alignment.Center) {
                        Text(textFor(field).ifBlank { stringResource(R.string.value_not_available) },
                            style = (if (textFor(field).length <= 3) MaterialTheme.typography.headlineLarge
                                else MaterialTheme.typography.titleLarge).copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                    StepButton(true, stringResource(R.string.set_field_increase_accessibility, label, setNumber),
                        { step(true) }, enabled = !saving, repeatOnHold = parsed(field) != field.maximum)
                    field.previousValue(previousSet)?.let { previous ->
                        val copy = stringResource(R.string.set_copy_previous_accessibility, label,
                            exactMeasurement(previous, decimal), setNumber)
                        IconButton(enabled = !saving, onClick = { edit(field, exactMeasurement(previous, decimal)) }) {
                            Icon(Icons.Default.ContentCopy, copy, Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (error != null && !needsStartingWeight) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (set.isResolved && showFeedback) {
            if (set.isCompleted) ManageableConfirmation(setNumber, set.feltManageable, !saving, onRecordFeltManageable)
            EffortControls(setNumber, set.rpe, set.rir, !saving, onRecordEffort)
        }
    }
    layout(inputs) {
        WallCrawlPrimaryButton(
            modifier = Modifier.heightIn(min = 56.dp),
            text = stringResource(if (set.isCompleted) R.string.guided_save_changes else R.string.guided_log_set),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                submitted = true
                onCompletionChanged(draft(), true)
            },
            enabled = !saving && error == null
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = !saving, onClick = { showStopReasons = true }) {
                Text(stringResource(R.string.set_skip_or_stop), color = MaterialTheme.colorScheme.onSurface)
            }
            if (showPlateHelper && plateHelperUnit != null && set.exerciseType == ExerciseType.WEIGHT_REPS) {
                TextButton(enabled = !saving, onClick = { showPlateCalculator = true }) {
                    Icon(Icons.Default.FitnessCenter, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.plate_helper_action), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (set.isResolved) {
                TextButton(enabled = !saving, onClick = { showFeedback = !showFeedback }) {
                    Text(stringResource(if (showFeedback) R.string.set_feedback_hide else R.string.set_feedback_show),
                        color = MaterialTheme.colorScheme.onSurface)
                }
                TextButton(enabled = !saving, onClick = { onCompletionChanged(draft(partial = true), false) }) {
                    Text(stringResource(R.string.guided_mark_unlogged), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            extraActions()
        }
    }

    editingFieldName?.let { name ->
        val field = SetInputField.entries.firstOrNull { it.name == name }
        if (field != null) {
            val label = stringResource(field.labelRes)
            val fieldName = when {
                field == SetInputField.LOAD && firstWeightGuidance.perDumbbell && set.targetWeight == null ->
                    stringResource(R.string.rack_weight_label, weightUnit)
                field == SetInputField.LOAD || field == SetInputField.ASSISTANCE ->
                    stringResource(R.string.set_field_with_unit, label, weightUnit)
                else -> label
            }
            val allowClear = field == SetInputField.ASSISTANCE || set.exerciseType == ExerciseType.DISTANCE_DURATION
            NumericFieldEntryDialog(
                field = field,
                fieldName = fieldName,
                initialText = textFor(field),
                decimal = decimal,
                allowEmpty = allowClear,
                locale = locale,
                onApply = { updatedText ->
                    edit(field, updatedText)
                    editingFieldName = null
                },
                onDismiss = { editingFieldName = null }
            )
        }
    }

    if (showPlateCalculator && plateHelperUnit != null) {
        PlateCalculatorSheet(
            initialWeight = parsed(SetInputField.LOAD) ?: set.targetWeight,
            unit = plateHelperUnit,
            defaultBarWeight = plateHelperDefaultBarWeight
                ?: wallcrawl.elopenmike.com.core.model.BarbellPlateCalculator.defaultBarWeight(plateHelperUnit),
            onApplyWeight = { chosen ->
                edit(SetInputField.LOAD, exactMeasurement(chosen, decimal))
            },
            onDismiss = { showPlateCalculator = false }
        )
    }

    if (showStopReasons) {
        AlertDialog(
            onDismissRequest = { showStopReasons = false },
            title = {
                Text(
                    stringResource(R.string.stop_reason_title),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.stop_reason_body),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SetStopReason.entries.forEach { reason ->
                        TextButton(
                            enabled = !saving,
                            onClick = {
                                showStopReasons = false
                                onSkipSet(reason, draft(partial = true))
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = MIN_TOUCH_TARGET)
                        ) {
                            Text(
                                text = stopReasonLabel(reason),
                                color = LocalContentColor.current,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStopReasons = false }) {
                    Text(
                        stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StepButton(
    increase: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    repeatOnHold: Boolean = false
) {
    val latestClick by rememberUpdatedState(onClick)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
    ) {
        val gesture = if (repeatOnHold && enabled) Modifier.pointerInput(Unit) {
            detectTapGestures(onPress = {
                coroutineScope {
                    var repeated = false
                    val repeater = launch {
                        delay(viewConfiguration.longPressTimeoutMillis)
                        repeated = true
                        while (isActive) {
                            latestClick()
                            delay(90L)
                        }
                    }
                    try {
                        if (tryAwaitRelease() && !repeated) latestClick()
                    } finally {
                        repeater.cancel()
                    }
                }
            })
        } else Modifier
        Box(Modifier.size(MIN_TOUCH_TARGET).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(50)).then(gesture), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (increase) Icons.Default.Add else Icons.Default.Remove,
                contentDescription = contentDescription,
                tint = LocalContentColor.current
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageableConfirmation(
    setNumber: String,
    feltManageable: Boolean?,
    enabled: Boolean,
    onRecord: (Boolean) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.set_felt_manageable),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(true to R.string.answer_yes, false to R.string.answer_no).forEach { (answer, labelRes) ->
            val label = stringResource(labelRes)
            val description = stringResource(
                R.string.set_manageable_accessibility,
                setNumber,
                label
            )
            FilterChip(
                selected = feltManageable == answer,
                enabled = enabled,
                onClick = { onRecord(answer) },
                label = { Text(label, color = LocalContentColor.current) },
                modifier = Modifier
                    .heightIn(min = MIN_TOUCH_TARGET)
                    .semantics { contentDescription = description }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EffortControls(
    setNumber: String,
    rpe: Float?,
    rir: Int?,
    enabled: Boolean,
    onRecordEffort: (rpe: Float?, rir: Int?) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val haptics = LocalHapticFeedback.current
    var showEffortHelp by rememberSaveable(setNumber) { mutableStateOf(false) }
    val rpeText = rpe?.let { LocaleFormatting.formatMeasurement(it.toDouble(), locale) }
    val rpeAnnouncement = stringResource(
        R.string.effort_rpe_value_accessibility,
        setNumber,
        rpeText ?: stringResource(R.string.effort_not_recorded)
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.effort_optional),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showEffortHelp = !showEffortHelp },
                modifier = Modifier.sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.guided_effort_help_toggle),
                    tint = if (showEffortHelp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showEffortHelp) {
            Text(
                text = stringResource(R.string.guided_effort_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                stringResource(R.string.effort_rpe),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(36.dp)
            )
            StepButton(
                enabled = enabled,
                increase = false,
                contentDescription = stringResource(
                    R.string.effort_rpe_decrease_accessibility,
                    setNumber
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRecordEffort(stepRpe(rpe, increase = false), rir)
                }
            )
            Text(
                text = rpeText ?: stringResource(R.string.value_not_available),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .width(40.dp)
                    .clearAndSetSemantics { contentDescription = rpeAnnouncement }
            )
            StepButton(
                enabled = enabled,
                increase = true,
                contentDescription = stringResource(
                    R.string.effort_rpe_increase_accessibility,
                    setNumber
                ),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRecordEffort(stepRpe(rpe, increase = true), rir)
                }
            )
            TextButton(
                onClick = { onRecordEffort(null, rir) },
                enabled = enabled,
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Text(
                    stringResource(R.string.action_clear),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                stringResource(R.string.effort_rir),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .width(36.dp)
                    .heightIn(min = MIN_TOUCH_TARGET)
            )
            (0..5).forEach { value ->
                val valueText = LocaleFormatting.formatCount(value, locale)
                val description = stringResource(
                    R.string.effort_rir_accessibility,
                    valueText,
                    setNumber
                )
                FilterChip(
                    selected = rir == value,
                    enabled = enabled,
                    onClick = { onRecordEffort(rpe, if (rir == value) null else value) },
                    label = { Text(valueText, color = LocalContentColor.current) },
                    modifier = Modifier
                        .heightIn(min = MIN_TOUCH_TARGET)
                        .semantics { contentDescription = description }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HoldTimerCard(
    setId: String,
    targetSeconds: Int,
    holdTimer: HoldTimerUiState,
    defaultUnilateral: Boolean,
    enabled: Boolean,
    onStart: (targetSeconds: Int, mode: HoldTimerMode, usePrep: Boolean, switchSides: Boolean) -> Unit,
    onSkipPrep: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onReset: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    var modeName by rememberSaveable(setId) { mutableStateOf(HoldTimerMode.COUNTDOWN.name) }
    var usePrep by rememberSaveable(setId) { mutableStateOf(true) }
    var switchSides by rememberSaveable(setId, defaultUnilateral) { mutableStateOf(defaultUnilateral) }
    var showOptions by rememberSaveable(setId) { mutableStateOf(false) }
    val selectedMode = HoldTimerMode.entries.firstOrNull { it.name == modeName } ?: HoldTimerMode.COUNTDOWN

    val forThisSet = holdTimer.isForSet(setId)
    val stateForSet = if (forThisSet) holdTimer.state else HoldTimerState.Idle
    val activeOnOtherSet = holdTimer.activeSetId != null && !forThisSet && holdTimer.isTicking
    val isLive = stateForSet is HoldTimerState.Preparing ||
        stateForSet is HoldTimerState.Running ||
        stateForSet is HoldTimerState.Paused

    LaunchedEffect(isLive) {
        if (isLive) showOptions = false
    }

    val activeMode = when (stateForSet) {
        is HoldTimerState.Preparing -> stateForSet.mode
        is HoldTimerState.Running -> stateForSet.mode
        is HoldTimerState.Paused -> stateForSet.mode
        is HoldTimerState.Finished -> stateForSet.mode
        HoldTimerState.Idle -> selectedMode
    }
    val activeSwitchSides = when (stateForSet) {
        is HoldTimerState.Preparing -> stateForSet.switchSidesEnabled
        is HoldTimerState.Running -> stateForSet.switchSidesEnabled
        is HoldTimerState.Paused -> stateForSet.switchSidesEnabled
        else -> switchSides
    }

    val displaySeconds = when (stateForSet) {
        HoldTimerState.Idle -> if (selectedMode == HoldTimerMode.COUNTDOWN) targetSeconds else 0
        else -> holdTimer.displaySeconds
    }
    val formattedTime = restCountdownLabel(displaySeconds)
    val phaseAnnouncement: String? = when (stateForSet) {
        is HoldTimerState.Preparing -> stringResource(
            R.string.hold_timer_preparing_status,
            LocaleFormatting.formatCount(holdTimer.prepRemainingSeconds, locale)
        )
        is HoldTimerState.Running -> when {
            activeSwitchSides && holdTimer.isSideTwo -> stringResource(R.string.hold_timer_side_two_switch)
            activeSwitchSides -> stringResource(R.string.hold_timer_side_one)
            else -> stringResource(R.string.hold_timer_running_status)
        }
        is HoldTimerState.Paused -> stringResource(R.string.hold_timer_paused_status, formattedTime)
        is HoldTimerState.Finished -> stringResource(
            R.string.hold_timer_finished_status,
            LocaleFormatting.formatCount(stateForSet.completedSeconds, locale)
        )
        HoldTimerState.Idle -> null
    }

    WallCrawlCard(
        cornerRadius = 12.dp,
        contentPadding = 12.dp,
        borderColor = if (holdTimer.isSideTwo && forThisSet) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.hold_timer_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (activeMode == HoldTimerMode.COUNT_UP && targetSeconds > 0) {
                    Text(
                        text = stringResource(
                            R.string.hold_timer_target_reference,
                            LocaleFormatting.formatCount(targetSeconds, locale)
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (activeOnOtherSet) {
                Text(
                    text = stringResource(R.string.hold_timer_active_on_other_set),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Readout: big high-contrast clock with on-demand TalkBack description.
            when (stateForSet) {
                is HoldTimerState.Preparing -> {
                    val prepCount = LocaleFormatting.formatCount(holdTimer.prepRemainingSeconds, locale)
                    val prepA11y = stringResource(R.string.hold_timer_preparing_accessibility, prepCount)
                    Text(
                        text = prepCount,
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = prepA11y }
                    )
                }
                else -> {
                    val timeA11y = if (activeMode == HoldTimerMode.COUNTDOWN) {
                        stringResource(R.string.hold_timer_remaining_accessibility, formattedTime)
                    } else {
                        stringResource(R.string.hold_timer_elapsed_accessibility, formattedTime)
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = timeA11y }
                    )
                }
            }

            if (phaseAnnouncement != null) {
                // LiveRegion announces phase changes only (prep, start, side switch, paused, done),
                // never spamming TalkBack on every second tick.
                Text(
                    text = phaseAnnouncement,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (holdTimer.isSideTwo && forThisSet) FontWeight.Bold else FontWeight.Medium,
                    color = if (holdTimer.isSideTwo && forThisSet) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            if (activeMode == HoldTimerMode.COUNTDOWN &&
                (stateForSet is HoldTimerState.Running || stateForSet is HoldTimerState.Paused || stateForSet is HoldTimerState.Finished)
            ) {
                LinearProgressIndicator(
                    progress = { holdTimer.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant
                )
            }

            if (!isLive) {
                val optionsSummary = buildList {
                    add(
                        stringResource(
                            if (selectedMode == HoldTimerMode.COUNTDOWN) R.string.hold_timer_mode_countdown
                            else R.string.hold_timer_mode_count_up
                        )
                    )
                    if (usePrep) add(stringResource(R.string.hold_timer_prep_toggle))
                    if (switchSides && targetSeconds >= 2) {
                        add(stringResource(R.string.hold_timer_switch_sides_toggle))
                    }
                }.joinToString(" · ")
                val optionsLabel = stringResource(R.string.guided_hold_timer_options)
                Surface(
                    onClick = { showOptions = !showOptions },
                    enabled = enabled,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_TARGET)
                        .testTag("hold-timer-options-toggle")
                        .semantics(mergeDescendants = true) {
                            contentDescription = optionsLabel
                            stateDescription = optionsSummary
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = optionsSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (showOptions) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedMode == HoldTimerMode.COUNTDOWN,
                            enabled = enabled,
                            onClick = { modeName = HoldTimerMode.COUNTDOWN.name },
                            label = {
                                Text(
                                    stringResource(R.string.hold_timer_mode_countdown),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                        FilterChip(
                            selected = selectedMode == HoldTimerMode.COUNT_UP,
                            enabled = enabled,
                            onClick = { modeName = HoldTimerMode.COUNT_UP.name },
                            label = {
                                Text(
                                    stringResource(R.string.hold_timer_mode_count_up),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                        FilterChip(
                            selected = usePrep,
                            enabled = enabled,
                            onClick = { usePrep = !usePrep },
                            label = {
                                Text(
                                    stringResource(R.string.hold_timer_prep_toggle),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                        FilterChip(
                            selected = switchSides,
                            enabled = enabled && targetSeconds >= 2,
                            onClick = { switchSides = !switchSides },
                            label = {
                                Text(
                                    stringResource(R.string.hold_timer_switch_sides_toggle),
                                    color = LocalContentColor.current
                                )
                            },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (stateForSet) {
                    HoldTimerState.Idle,
                    is HoldTimerState.Finished -> {
                        WallCrawlOutlinedButton(
                            text = stringResource(R.string.hold_timer_start),
                            onClick = {
                                onStart(
                                    targetSeconds,
                                    selectedMode,
                                    usePrep,
                                    switchSides && targetSeconds >= 2
                                )
                            },
                            enabled = enabled && (selectedMode == HoldTimerMode.COUNT_UP || targetSeconds > 0)
                        )
                        if (stateForSet is HoldTimerState.Finished) {
                            TextButton(
                                onClick = onReset,
                                enabled = enabled,
                                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                            ) {
                                Text(
                                    stringResource(R.string.hold_timer_reset),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    is HoldTimerState.Preparing -> {
                        WallCrawlOutlinedButton(
                            text = stringResource(R.string.hold_timer_start_now),
                            onClick = onSkipPrep,
                            enabled = enabled
                        )
                        TextButton(
                            onClick = onReset,
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        ) {
                            Text(
                                stringResource(R.string.hold_timer_reset),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    is HoldTimerState.Running -> {
                        WallCrawlOutlinedButton(
                            text = stringResource(R.string.hold_timer_pause),
                            onClick = onPause,
                            enabled = enabled
                        )
                        if (holdTimer.elapsedSeconds >= 1) {
                            WallCrawlOutlinedButton(
                                text = stringResource(
                                    R.string.hold_timer_finish_use_time,
                                    LocaleFormatting.formatCount(holdTimer.elapsedSeconds, locale)
                                ),
                                onClick = onFinish,
                                enabled = enabled
                            )
                        }
                        TextButton(
                            onClick = onReset,
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        ) {
                            Text(
                                stringResource(R.string.hold_timer_reset),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    is HoldTimerState.Paused -> {
                        WallCrawlOutlinedButton(
                            text = stringResource(R.string.hold_timer_resume),
                            onClick = onResume,
                            enabled = enabled
                        )
                        if (holdTimer.elapsedSeconds >= 1) {
                            WallCrawlOutlinedButton(
                                text = stringResource(
                                    R.string.hold_timer_finish_use_time,
                                    LocaleFormatting.formatCount(holdTimer.elapsedSeconds, locale)
                                ),
                                onClick = onFinish,
                                enabled = enabled
                            )
                        }
                        TextButton(
                            onClick = onReset,
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                        ) {
                            Text(
                                stringResource(R.string.hold_timer_reset),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumericFieldEntryDialog(
    field: SetInputField,
    fieldName: String,
    initialText: String,
    decimal: Char,
    allowEmpty: Boolean,
    locale: java.util.Locale,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var textValue by remember(field, initialText) {
        mutableStateOf(TextFieldValue(initialText, selection = TextRange(0, initialText.length)))
    }
    val parsed = field.parseTypedInput(textValue.text)
    val validationError = when (parsed) {
        TypedFieldInputResult.Empty -> null
        is TypedFieldInputResult.Valid -> null
        TypedFieldInputResult.InvalidInteger -> stringResource(R.string.set_field_invalid_integer)
        TypedFieldInputResult.InvalidDecimal -> stringResource(R.string.set_field_invalid_decimal)
        TypedFieldInputResult.OutOfRange -> stringResource(
            R.string.guided_set_maximum,
            stringResource(field.labelRes),
            LocaleFormatting.formatCount(field.maximum.toInt(), locale)
        )
    }
    val canApply = when (parsed) {
        is TypedFieldInputResult.Valid -> true
        TypedFieldInputResult.Empty -> allowEmpty
        else -> false
    }
    fun submit() {
        when (parsed) {
            is TypedFieldInputResult.Valid -> onApply(exactMeasurement(parsed.value, decimal))
            TypedFieldInputResult.Empty -> if (allowEmpty) onApply("")
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.set_field_edit_title, fieldName),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { incoming ->
                        if (incoming.text.length <= LocaleFormatting.MAX_INPUT_LENGTH) {
                            textValue = incoming
                        }
                    },
                    singleLine = true,
                    isError = validationError != null,
                    label = { Text(fieldName) },
                    placeholder = { Text(stringResource(R.string.set_field_value_hint)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (field.isDecimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                if (validationError != null) {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submit() },
                enabled = canApply,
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
                Text(
                    stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

internal val MIN_TOUCH_TARGET = 48.dp

internal const val DEFAULT_RPE_START_HIGH = 7.0f
internal const val DEFAULT_RPE_START_LOW = 6.0f

/**
 * Steps RPE by 0.5 within 0..10. Starting from an unset RPE jumps directly into a realistic
 * working range (7.0 on `+`, 6.0 on `−`) instead of counting up from 0.5.
 */
internal fun stepRpe(current: Float?, increase: Boolean): Float = when {
    current == null -> if (increase) DEFAULT_RPE_START_HIGH else DEFAULT_RPE_START_LOW
    increase -> (current + 0.5f).coerceIn(0f, 10f)
    else -> (current - 0.5f).coerceIn(0f, 10f)
}
/**
 * Whether this performance update is safe to submit to the repository as-is. A set
 * marked complete must carry valid, positive values for whatever this exercise type
 * requires -- mirroring [wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository]'s
 * completion invariant -- so a mid-edit value (e.g. a field momentarily cleared to
 * retype a number) is never sent as a rejected completion. An incomplete set is always
 * submittable, since a partial edit is allowed to persist regardless of its contents.
 */
internal fun SetPerformanceInput.isSubmittableFor(exerciseType: ExerciseType): Boolean {
    if (!isCompleted) return true
    val hasPositiveReps = (reps ?: 0) > 0
    return when (exerciseType) {
        ExerciseType.WEIGHT_REPS -> hasPositiveReps && (weight ?: 0.0) > 0.0
        ExerciseType.BODYWEIGHT_REPS, ExerciseType.ASSISTED_BODYWEIGHT -> hasPositiveReps
        ExerciseType.DURATION -> (durationSeconds ?: 0) > 0
        ExerciseType.DISTANCE_DURATION ->
            (durationSeconds ?: 0) > 0 || (distanceMeters ?: 0.0) > 0.0
    }
}
