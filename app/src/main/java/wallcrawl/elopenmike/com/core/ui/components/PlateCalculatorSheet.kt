package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DecimalFormatSymbols
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.BarbellPlateCalculator
import wallcrawl.elopenmike.com.core.model.MeasurementPrecision
import wallcrawl.elopenmike.com.core.model.PlateBreakdown
import wallcrawl.elopenmike.com.core.model.PlateCalculationStatus
import wallcrawl.elopenmike.com.core.model.PlateCount
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.roundForEditing
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlateCalculatorSheet(
    initialWeight: Double?,
    unit: WeightUnit,
    defaultBarWeight: Double,
    onApplyWeight: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val decimal = DecimalFormatSymbols.getInstance(locale).decimalSeparator.takeIf { it == ',' } ?: '.'
    val barPresets = BarbellPlateCalculator.standardBarWeights(unit)
    val allPlates = BarbellPlateCalculator.allConfigurablePlates(unit)
    val defaultEnabled = BarbellPlateCalculator.defaultPlates(unit)
    val step = if (unit == WeightUnit.LBS) 5.0 else 2.5

    var barWeight by rememberSaveable(unit, defaultBarWeight) {
        mutableDoubleStateOf(defaultBarWeight)
    }
    var enabledPlateCsv by rememberSaveable(unit) {
        mutableStateOf(defaultEnabled.joinToString(","))
    }
    val initialText = (initialWeight ?: defaultBarWeight).takeIf { it > 0.0 }
        ?.let { exactMeasurement(roundForEditing(it), decimal) }
        .orEmpty()
    var targetText by rememberSaveable(unit, initialWeight) { mutableStateOf(initialText) }

    val enabledPlates = enabledPlateCsv.split(",")
        .mapNotNull { it.toDoubleOrNull() }
        .filter { it in allPlates }
    val parsedTarget = LocaleFormatting.parseDecimalInput(targetText)
        ?.takeIf { it in 0.0..SetInputField.LOAD.maximum }
    val breakdown: PlateBreakdown? = parsedTarget?.let { target ->
        BarbellPlateCalculator.calculate(
            targetWeight = target,
            unit = unit,
            barWeight = barWeight,
            availablePlates = enabledPlates
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = true
    ) {
        val title = stringResource(R.string.plate_helper_title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        val next = ((parsedTarget ?: barWeight) - step).coerceAtLeast(0.0)
                        targetText = exactMeasurement(roundForEditing(next), decimal)
                    },
                    modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.plate_helper_decrease_weight))
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { if (it.length <= LocaleFormatting.MAX_INPUT_LENGTH) targetText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.plate_helper_target_label, unit.symbol)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    )
                )
                IconButton(
                    onClick = {
                        val next = ((parsedTarget ?: barWeight) + step).coerceAtMost(SetInputField.LOAD.maximum)
                        targetText = exactMeasurement(roundForEditing(next), decimal)
                    },
                    modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.plate_helper_increase_weight))
                }
            }

            if (breakdown != null) {
                PlateResultCard(
                    breakdown = breakdown,
                    hasEnabledPlates = enabledPlates.isNotEmpty(),
                    locale = locale
                )
            }

            Text(
                text = stringResource(R.string.plate_helper_bar_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                barPresets.forEach { preset ->
                    val label = if (preset == 0.0) {
                        stringResource(R.string.plate_helper_bar_none, unit.symbol)
                    } else {
                        stringResource(
                            R.string.editor_summary_load,
                            LocaleFormatting.formatMeasurement(preset, locale),
                            unit.symbol
                        )
                    }
                    FilterChip(
                        selected = MeasurementPrecision.sameEditableValue(barWeight, preset),
                        onClick = { barWeight = preset },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                    )
                }
            }

            Text(
                text = stringResource(R.string.plate_helper_plates_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                allPlates.forEach { plate ->
                    val isSelected = enabledPlates.any { MeasurementPrecision.sameEditableValue(it, plate) }
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val updated = if (isSelected) {
                                enabledPlates.filterNot { MeasurementPrecision.sameEditableValue(it, plate) }
                            } else {
                                (enabledPlates + plate).sortedDescending()
                            }
                            enabledPlateCsv = updated.joinToString(",")
                        },
                        label = { Text(LocaleFormatting.formatMeasurement(plate, locale)) },
                        modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)
                    )
                }
            }

            val applyableWeight = breakdown?.achievedWeight?.takeIf {
                it > 0.0 &&
                    breakdown.status != PlateCalculationStatus.BELOW_BAR &&
                    (enabledPlates.isNotEmpty() || breakdown.status == PlateCalculationStatus.BAR_ONLY)
            }
            if (applyableWeight != null) {
                val formatted = LocaleFormatting.formatMeasurement(applyableWeight, locale)
                WallCrawlPrimaryButton(
                    text = stringResource(R.string.plate_helper_use_weight, formatted, unit.symbol),
                    onClick = {
                        onApplyWeight(applyableWeight)
                        onDismiss()
                    }
                )
            } else {
                WallCrawlSecondaryButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PlateResultCard(
    breakdown: PlateBreakdown,
    hasEnabledPlates: Boolean,
    locale: java.util.Locale
) {
    val unit = breakdown.unit.symbol
    val achievedText = LocaleFormatting.formatMeasurement(breakdown.achievedWeight, locale)
    val barText = LocaleFormatting.formatMeasurement(breakdown.barWeight, locale)
    val remainderText = LocaleFormatting.formatMeasurement(breakdown.remainder, locale)

    WallCrawlCard(cornerRadius = 12.dp, contentPadding = 12.dp) {
        when {
            breakdown.status == PlateCalculationStatus.BELOW_BAR -> {
                Text(
                    text = stringResource(R.string.plate_helper_below_bar, barText, unit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            breakdown.status == PlateCalculationStatus.BAR_ONLY -> {
                Text(
                    text = stringResource(R.string.plate_helper_bar_only, barText, unit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            !hasEnabledPlates -> {
                Text(
                    text = stringResource(R.string.plate_helper_no_plates_selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                val summary = if (breakdown.status == PlateCalculationStatus.EXACT) {
                    stringResource(R.string.plate_helper_exact, achievedText, unit)
                } else {
                    stringResource(R.string.plate_helper_approximate, achievedText, unit, remainderText)
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                if (breakdown.platesPerSide.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.plate_helper_each_side),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    BarbellSleeveDiagram(
                        platesPerSide = breakdown.platesPerSide,
                        unit = breakdown.unit,
                        locale = locale
                    )
                    Spacer(Modifier.height(8.dp))
                    val plateEntries = breakdown.platesPerSide.map { count ->
                        stringResource(
                            R.string.plate_helper_plate_count,
                            LocaleFormatting.formatCount(count.count, locale),
                            LocaleFormatting.formatMeasurement(count.weight, locale),
                            unit
                        )
                    }
                    Text(
                        text = plateEntries.joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun BarbellSleeveDiagram(
    platesPerSide: List<PlateCount>,
    unit: WeightUnit,
    locale: java.util.Locale
) {
    val maxPlate = if (unit == WeightUnit.LBS) 45.0 else 25.0
    val expandedPlates = platesPerSide.flatMap { plate ->
        List(plate.count.coerceAtMost(12)) { plate.weight }
    }
    val spokenList = platesPerSide.map { plate ->
        stringResource(
            R.string.plate_helper_plate_count,
            LocaleFormatting.formatCount(plate.count, locale),
            LocaleFormatting.formatMeasurement(plate.weight, locale),
            unit.symbol
        )
    }.joinToString(", ")
    val diagramLabel = stringResource(R.string.plate_helper_diagram_accessibility, spokenList)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = diagramLabel },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Collar / shaft anchor
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(10.dp)
                .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
        )
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(26.dp)
                .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))
        )
        expandedPlates.forEach { weight ->
            val ratio = (weight / maxPlate).coerceIn(0.45, 1.0).toFloat()
            val plateHeight = (28 + (36 * ratio)).dp
            val containerColor = when {
                weight >= maxPlate -> MaterialTheme.colorScheme.primary
                weight >= maxPlate * 0.55 -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.tertiary
            }
            val contentColor = when {
                weight >= maxPlate -> MaterialTheme.colorScheme.onPrimary
                weight >= maxPlate * 0.55 -> MaterialTheme.colorScheme.onSecondary
                else -> MaterialTheme.colorScheme.onTertiary
            }
            Box(
                modifier = Modifier
                    .height(plateHeight)
                    .background(containerColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = LocaleFormatting.formatMeasurement(weight, locale),
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
        // Sleeve tip
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(10.dp)
                .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
        )
    }
}
