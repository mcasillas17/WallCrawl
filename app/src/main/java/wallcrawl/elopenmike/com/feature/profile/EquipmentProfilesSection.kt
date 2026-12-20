package wallcrawl.elopenmike.com.feature.profile

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.EquipmentProfilePreset
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.ui.components.BandSetupControls
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.labelRes

internal data class EquipmentProfileEditorState(
    val isOpen: Boolean = false,
    val editingId: String? = null,
    val name: String = "",
    val equipment: Set<String> = emptySet(),
    val dumbbellRackUnit: WeightUnit = WeightUnit.LBS,
    val dumbbellRackWeights: List<Double> = emptyList(),
    val dumbbellRackInput: String = "",
    val activateOnSave: Boolean = true,
    val saving: Boolean = false,
    val error: Int? = null,
    val rackError: Int? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EquipmentProfilesSection(
    viewModel: ProfileViewModel,
    profile: UserProfile,
    availableEquipmentOptions: List<String>
) {
    val editor by viewModel.equipmentProfileEditor.collectAsState()
    val actionError by viewModel.equipmentProfileActionError.collectAsState()
    var pendingDelete by remember { mutableStateOf<EquipmentProfile?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val vocabulary = LocalExerciseVocabulary.current
    val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val separator = stringResource(R.string.detail_separator)

    Column(
        modifier = Modifier.fillMaxWidth().testTag("equipment-profiles-section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.equipment_profiles_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = stringResource(R.string.equipment_profiles_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        profile.equipmentProfiles.forEach { saved ->
            val isActive = saved.id == profile.activeEquipmentProfileId
            val equipmentSummary = if (saved.equipment.size in 1..2) {
                vocabulary.equipment(saved.equipment).joinToString(separator)
            } else {
                pluralStringResource(
                    R.plurals.count_equipment_available,
                    saved.equipment.size,
                    LocaleFormatting.formatCount(saved.equipment.size, locale)
                )
            }
            val rackSummary = saved.dumbbellRack?.let { rack ->
                if (rack.weights.size == 1) {
                    stringResource(R.string.editor_summary_load, number.format(rack.weights.single()), rack.unit.symbol)
                } else {
                    stringResource(
                        R.string.rack_summary,
                        number.format(rack.weights.size),
                        number.format(rack.weights.first()),
                        number.format(rack.weights.last()),
                        rack.unit.symbol
                    )
                }
            }
            WallCrawlCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = saved.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = listOfNotNull(equipmentSummary, rackSummary).joinToString(separator),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isActive) {
                        Text(
                            text = stringResource(R.string.equipment_profiles_active),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isActive) {
                        TextButton(onClick = { viewModel.selectEquipmentProfile(saved.id) }) {
                            Text(stringResource(R.string.equipment_profiles_use))
                        }
                    }
                    TextButton(onClick = { viewModel.startEditingEquipmentProfile(saved.id) }) {
                        Text(stringResource(R.string.equipment_profiles_edit))
                    }
                    TextButton(onClick = { pendingDelete = saved }) {
                        Text(stringResource(R.string.equipment_profiles_delete))
                    }
                }
            }
        }

        if (profile.equipmentProfiles.size < EquipmentProfile.MAX_PROFILES) {
            Text(
                text = stringResource(R.string.equipment_profiles_quick_presets),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EquipmentProfilePreset.entries.forEach { preset ->
                    val presetName = stringResource(preset.labelRes)
                    SuggestionChip(
                        onClick = { viewModel.startNewEquipmentProfile(preset, presetName) },
                        label = { Text(presetName) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { viewModel.startNewEquipmentProfile() }) {
                    Text(
                        stringResource(
                            if (profile.equipmentProfiles.isEmpty()) R.string.equipment_profiles_save_current
                            else R.string.equipment_profiles_add
                        )
                    )
                }
            }
        }

        actionError?.let { errorRes ->
            val message = if (errorRes == R.string.equipment_profiles_error_limit) {
                stringResource(errorRes, LocaleFormatting.formatCount(EquipmentProfile.MAX_PROFILES, locale))
            } else {
                stringResource(errorRes)
            }
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.equipment_profiles_delete_confirm_title, target.name)) },
            text = { Text(stringResource(R.string.equipment_profiles_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteEquipmentProfile(target.id)
                    pendingDelete = null
                }) {
                    Text(stringResource(R.string.equipment_profiles_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.rack_cancel))
                }
            }
        )
    }

    if (editor.isOpen) {
        EquipmentProfileEditorSheet(
            state = editor,
            availableEquipmentOptions = availableEquipmentOptions,
            onNameChange = viewModel::updateEquipmentProfileName,
            onToggleEquipment = viewModel::toggleEquipmentProfileEquipment,
            onRackUnitChange = viewModel::updateEquipmentProfileRackUnit,
            onRackInputChange = viewModel::updateEquipmentProfileRackInput,
            onRackAdd = viewModel::addEquipmentProfileRackWeight,
            onRackRemove = viewModel::removeEquipmentProfileRackWeight,
            onRackClear = viewModel::clearEquipmentProfileRack,
            onSave = viewModel::saveEquipmentProfile,
            onDismiss = viewModel::cancelEquipmentProfileEditing
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EquipmentProfileEditorSheet(
    state: EquipmentProfileEditorState,
    availableEquipmentOptions: List<String>,
    onNameChange: (String) -> Unit,
    onToggleEquipment: (String) -> Unit,
    onRackUnitChange: (WeightUnit) -> Unit,
    onRackInputChange: (String) -> Unit,
    onRackAdd: () -> Unit,
    onRackRemove: (Double) -> Unit,
    onRackClear: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val titleRes = if (state.editingId == null) R.string.equipment_profiles_new_title
        else R.string.equipment_profiles_edit_title

    ModalBottomSheet(
        onDismissRequest = { if (!state.saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false
    ) {
        val pane = stringResource(titleRes)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("equipment-profile-editor-sheet")
                .semantics { paneTitle = pane }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(enabled = !state.saving, onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    enabled = !state.saving,
                    singleLine = true,
                    label = { Text(stringResource(R.string.equipment_profiles_name_label)) },
                    placeholder = { Text(stringResource(R.string.equipment_profiles_name_placeholder)) },
                    modifier = Modifier.fillMaxWidth().testTag("equipment-profile-name-field")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableEquipmentOptions.filterNot { it in StandardEquipment.BAND_SETUPS }.forEach { equipment ->
                        FilterChip(
                            selected = equipment in state.equipment,
                            enabled = !state.saving,
                            onClick = { onToggleEquipment(equipment) },
                            label = { Text(vocabulary.equipment(equipment)) }
                        )
                    }
                }

                BandSetupControls(state.equipment.toList(), onToggleEquipment)

                if (StandardEquipment.DUMBBELL in state.equipment) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.rack_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.rack_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.dumbbellRackWeights.isEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeightUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = state.dumbbellRackUnit == unit,
                                        enabled = !state.saving,
                                        onClick = { onRackUnitChange(unit) },
                                        label = { Text(unit.symbol) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        } else {
                            Text(stringResource(R.string.rack_unit, state.dumbbellRackUnit.symbol))
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.dumbbellRackWeights.forEach { weight ->
                                val remove = stringResource(
                                    R.string.rack_remove_weight,
                                    number.format(weight),
                                    state.dumbbellRackUnit.symbol
                                )
                                InputChip(
                                    selected = false,
                                    enabled = !state.saving,
                                    onClick = { onRackRemove(weight) },
                                    label = { Text("${number.format(weight)} ${state.dumbbellRackUnit.symbol}") },
                                    trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remove }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = state.dumbbellRackInput,
                            onValueChange = onRackInputChange,
                            enabled = !state.saving,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onRackAdd() }),
                            label = { Text(stringResource(R.string.rack_weight_label, state.dumbbellRackUnit.symbol)) }
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = !state.saving, onClick = onRackAdd) {
                                Text(stringResource(R.string.rack_add))
                            }
                            if (state.dumbbellRackWeights.isNotEmpty()) {
                                TextButton(enabled = !state.saving, onClick = onRackClear) {
                                    Text(stringResource(R.string.rack_clear))
                                }
                            }
                        }
                        state.rackError?.let { errorRes ->
                            val message = if (errorRes == R.string.rack_invalid) {
                                stringResource(
                                    errorRes,
                                    number.format(WorkoutTemplate.maxLoad(state.dumbbellRackUnit)),
                                    state.dumbbellRackUnit.symbol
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

                state.error?.let { errorRes ->
                    Text(
                        text = stringResource(errorRes),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(enabled = !state.saving, onClick = onDismiss) {
                    Text(stringResource(R.string.rack_cancel))
                }
                Button(
                    enabled = !state.saving,
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.rack_save))
                }
            }
        }
    }
}
