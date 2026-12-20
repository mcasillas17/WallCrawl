package wallcrawl.elopenmike.com.feature.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

internal data class DumbbellRackClearUndo(
    val eventId: Long,
    val unit: WeightUnit,
    val weights: List<Double>,
    val input: String
)

internal data class DumbbellRackEditorState(
    val unit: WeightUnit = WeightUnit.KG,
    val weights: List<Double>? = null,
    val original: DumbbellRack? = null,
    val input: String = "",
    val saving: Boolean = false,
    val error: Int? = null,
    val pendingClearUndo: DumbbellRackClearUndo? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DumbbellRackEditor(viewModel: ProfileViewModel, rack: DumbbellRack?) {
    val state by viewModel.dumbbellRackEditor.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val weights = state.weights
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.rack_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        if (weights == null) {
            val summary = when {
                rack == null -> stringResource(R.string.rack_unset)
                rack.weights.size == 1 -> stringResource(
                    R.string.editor_summary_load,
                    number.format(rack.weights.single()),
                    rack.unit.symbol
                )
                else -> stringResource(
                    R.string.rack_summary,
                    number.format(rack.weights.size),
                    number.format(rack.weights.first()),
                    number.format(rack.weights.last()),
                    rack.unit.symbol
                )
            }
            Text(summary)
            TextButton(onClick = viewModel::startDumbbellRackEditing) { Text(stringResource(R.string.rack_edit)) }
        } else {
            DumbbellRackFields(
                unit = state.unit,
                weights = weights,
                input = state.input,
                saving = state.saving,
                error = state.error,
                onUnitChange = viewModel::updateDumbbellRackUnit,
                onInputChange = viewModel::updateDumbbellRackInput,
                onAdd = viewModel::addDumbbellRackWeight,
                onRemove = viewModel::removeDumbbellRackWeight,
                onClear = viewModel::clearDumbbellRack
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !state.saving, onClick = viewModel::cancelDumbbellRackEditing) {
                    Text(stringResource(R.string.rack_cancel))
                }
                Button(enabled = !state.saving, onClick = viewModel::saveDumbbellRack) {
                    Text(stringResource(R.string.rack_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DumbbellRackFields(
    unit: WeightUnit,
    weights: List<Double>,
    input: String,
    saving: Boolean,
    error: Int?,
    onUnitChange: (WeightUnit) -> Unit,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Double) -> Unit,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null
) {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.rack_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (weights.isEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { option ->
                    FilterChip(
                        selected = unit == option,
                        enabled = !saving,
                        onClick = { onUnitChange(option) },
                        label = { Text(option.symbol) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        } else {
            Text(stringResource(R.string.rack_unit, unit.symbol))
        }
        if (weights.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                weights.forEach { weight ->
                    val remove = stringResource(
                        R.string.rack_remove_weight,
                        number.format(weight),
                        unit.symbol
                    )
                    InputChip(
                        selected = false,
                        enabled = !saving,
                        onClick = { onRemove(weight) },
                        label = { Text("${number.format(weight)} ${unit.symbol}") },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = remove }
                    )
                }
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            enabled = !saving,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            label = { Text(stringResource(R.string.rack_weight_label, unit.symbol)) }
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !saving, onClick = onAdd) {
                Text(stringResource(R.string.rack_add))
            }
            if (onClear != null && weights.isNotEmpty()) {
                TextButton(enabled = !saving, onClick = onClear) {
                    Text(stringResource(R.string.rack_clear))
                }
            }
        }
        error?.let { errorRes ->
            val message = if (errorRes == R.string.rack_invalid) {
                stringResource(
                    errorRes,
                    number.format(WorkoutTemplate.maxLoad(unit)),
                    unit.symbol
                )
            } else {
                stringResource(errorRes)
            }
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}
