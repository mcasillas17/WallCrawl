package wallcrawl.elopenmike.com.feature.exercises

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.theme.CrimsonRedPrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomExerciseEditorScreen(
    viewModel: CustomExerciseEditorViewModel,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]

    var hasLeft by rememberSaveable { mutableStateOf(false) }
    val leaveOnce = { leave: () -> Unit ->
        if (!hasLeft) {
            hasLeft = true
            leave()
        }
    }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        if (state.isSaved || state.isDeleted) leaveOnce(onFinished)
    }

    val leaveEditor = {
        when {
            state.isBusy -> Unit
            state.isDirty -> viewModel.requestDiscard()
            else -> leaveOnce(onBack)
        }
    }

    BackHandler(enabled = state.isDirty || state.isBusy) {
        if (!state.isBusy) viewModel.requestDiscard()
    }

    if (state.showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiscard,
            title = {
                Text(
                    stringResource(R.string.custom_exercise_discard_title),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    stringResource(R.string.custom_exercise_discard_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (!state.isBusy) {
                        viewModel.confirmDiscard()
                        leaveOnce(onBack)
                    }
                }) {
                    Text(
                        stringResource(R.string.editor_discard_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDiscard) {
                    Text(
                        stringResource(R.string.editor_discard_keep),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (state.showDeleteConfirmation) {
        CustomExerciseDeleteDialog(
            exerciseName = state.name.trim().ifEmpty { stringResource(R.string.custom_exercise_badge) },
            templateUsageCount = state.templateUsageCount,
            onDismiss = viewModel::dismissDelete,
            onConfirm = viewModel::confirmDelete
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = leaveEditor, enabled = !state.isBusy) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(
                        if (state.isEditing) {
                            R.string.custom_exercise_editor_edit_title
                        } else {
                            R.string.custom_exercise_editor_create_title
                        }
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CrimsonRedPrimary)
                }
                return
            }

            val muscleOptions = vocabulary.musclesByLabel(StandardMuscles.ALL)
            val secondaryOptions = muscleOptions.filterNot { it in state.primaryMuscles }
            val equipmentOptions = vocabulary.equipmentByLabel(
                (StandardEquipment.FULL_GYM + state.listedEquipment).distinct()
            )

            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    WallCrawlCard {
                        Text(
                            text = stringResource(R.string.custom_exercise_unreviewed_badge),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.custom_exercise_editor_scope_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::updateName,
                        enabled = !state.isBusy && !state.isMissing,
                        textStyle = LocalTextStyle.current.copy(color = Color.Unspecified),
                        label = {
                            Text(
                                stringResource(R.string.custom_exercise_field_name),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        placeholder = {
                            Text(
                                stringResource(R.string.custom_exercise_field_name_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = customEditorFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.custom_exercise_field_type),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (state.isTypeLocked) {
                            Text(
                                text = stringResource(R.string.custom_exercise_field_type_locked),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.selectableGroup()
                        ) {
                            ExerciseType.entries.forEach { type ->
                                val selected = state.type == type
                                val enabled = !state.isBusy && !state.isMissing && !state.isTypeLocked
                                FilterChip(
                                    selected = selected,
                                    enabled = enabled,
                                    onClick = { viewModel.selectType(type) },
                                    label = {
                                        Text(
                                            text = stringResource(type.labelRes),
                                            color = chipLabelColor(selected = selected, enabled = enabled)
                                        )
                                    },
                                    colors = customChipColors(),
                                    modifier = Modifier.semantics { role = Role.RadioButton }
                                )
                            }
                        }
                    }
                }

                item {
                    ChipSelectionSection(
                        title = stringResource(R.string.custom_exercise_field_primary_muscles),
                        keys = muscleOptions,
                        selectedKeys = state.primaryMuscles,
                        label = vocabulary::muscle,
                        enabled = !state.isBusy && !state.isMissing,
                        onToggle = viewModel::togglePrimaryMuscle
                    )
                }

                item {
                    ChipSelectionSection(
                        title = stringResource(R.string.custom_exercise_field_secondary_muscles),
                        keys = secondaryOptions,
                        selectedKeys = state.secondaryMuscles,
                        label = vocabulary::muscle,
                        enabled = !state.isBusy && !state.isMissing,
                        onToggle = viewModel::toggleSecondaryMuscle
                    )
                }

                item {
                    ChipSelectionSection(
                        title = stringResource(R.string.custom_exercise_field_equipment),
                        keys = equipmentOptions,
                        selectedKeys = state.listedEquipment,
                        label = vocabulary::equipment,
                        enabled = !state.isBusy && !state.isMissing,
                        onToggle = viewModel::toggleEquipment
                    )
                }

                item {
                    OutlinedTextField(
                        value = state.setupNotes,
                        onValueChange = viewModel::updateSetupNotes,
                        enabled = !state.isBusy && !state.isMissing,
                        textStyle = LocalTextStyle.current.copy(color = Color.Unspecified),
                        label = {
                            Text(
                                stringResource(R.string.custom_exercise_field_setup_notes),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        placeholder = {
                            Text(
                                stringResource(R.string.custom_exercise_field_setup_notes_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(12.dp),
                        colors = customEditorFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.errorMessage?.let { messageRes ->
                    item {
                        val message = state.errorLimitArg?.let { limit ->
                            stringResource(messageRes, LocaleFormatting.formatCount(limit, locale))
                        } ?: stringResource(messageRes)
                        WallCrawlCard(borderColor = CrimsonRedPrimary) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 13.sp,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }
                        }
                    }
                }

                item {
                    WallCrawlPrimaryButton(
                        text = stringResource(
                            if (state.isSaving) R.string.editor_action_saving else R.string.editor_action_save
                        ),
                        enabled = !state.isBusy && !state.isMissing && !state.hasLoadFailed,
                        onClick = viewModel::save
                    )
                }

                if (state.isEditing && !state.isMissing && !state.hasLoadFailed) {
                    item {
                        WallCrawlOutlinedButton(
                            text = stringResource(R.string.custom_exercise_delete_action),
                            enabled = !state.isBusy,
                            onClick = viewModel::requestDelete,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipSelectionSection(
    title: String,
    keys: List<String>,
    selectedKeys: List<String>,
    label: (String) -> String,
    enabled: Boolean,
    onToggle: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            keys.forEach { key ->
                val selected = key in selectedKeys
                FilterChip(
                    selected = selected,
                    enabled = enabled,
                    onClick = { onToggle(key) },
                    label = {
                        Text(
                            text = label(key),
                            color = chipLabelColor(selected = selected, enabled = enabled)
                        )
                    },
                    colors = customChipColors()
                )
            }
        }
    }
}

@Composable
internal fun CustomExerciseDeleteDialog(
    exerciseName: String,
    templateUsageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.custom_exercise_delete_title),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.custom_exercise_delete_body, exerciseName),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (templateUsageCount > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.custom_exercise_delete_template_warning,
                            templateUsageCount,
                            LocaleFormatting.formatCount(templateUsageCount, locale)
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    stringResource(R.string.custom_exercise_delete_confirm),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
private fun chipLabelColor(selected: Boolean, enabled: Boolean): Color = when {
    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    selected -> MaterialTheme.colorScheme.onSecondary
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun customChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surface,
    selectedContainerColor = MaterialTheme.colorScheme.secondary
)

@Composable
private fun customEditorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = CrimsonRedPrimary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = CrimsonRedPrimary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
)
