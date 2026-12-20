package wallcrawl.elopenmike.com.feature.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.MechanicsType
import wallcrawl.elopenmike.com.core.model.missingEquipmentAlternatives
import wallcrawl.elopenmike.com.core.ui.components.ExerciseIllustration
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.feature.templates.WorkoutTemplatesScreen
import wallcrawl.elopenmike.com.feature.templates.WorkoutTemplatesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    viewModel: ExercisesViewModel,
    visualProvider: ExerciseVisualProvider,
    modifier: Modifier = Modifier,
    onOpenConditionReference: (() -> Unit)? = null,
    onCreateCustomExercise: (() -> Unit)? = null,
    onEditCustomExercise: ((String) -> Unit)? = null,
    templatesViewModel: WorkoutTemplatesViewModel? = null,
    onCreateTemplate: () -> Unit = {},
    onEditTemplate: (String) -> Unit = {},
    onWorkoutStarted: (String) -> Unit = {}
) {
    var showWorkouts by rememberSaveable { mutableStateOf(false) }
    val tabState = rememberSaveableStateHolder()
    Column(modifier.fillMaxSize()) {
        if (templatesViewModel != null) {
            val locked by templatesViewModel.navigationLocked.collectAsState()
            PrimaryTabRow(selectedTabIndex = if (showWorkouts) 1 else 0, containerColor = MaterialTheme.colorScheme.background) {
                listOf(R.string.guided_exercises, R.string.templates_title).forEachIndexed { index, label ->
                    Tab(
                        selected = showWorkouts == (index == 1), enabled = !locked,
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = dropUnlessResumed { if (!templatesViewModel.navigationLocked.value) showWorkouts = index == 1 },
                        text = { Text(stringResource(label)) }
                    )
                }
            }
        }
        tabState.SaveableStateProvider(showWorkouts) {
            if (showWorkouts && templatesViewModel != null) {
                WorkoutTemplatesScreen(templatesViewModel, onBack = null, onCreate = onCreateTemplate,
                    onEdit = onEditTemplate, onWorkoutStarted = onWorkoutStarted)
            } else {
                when (val state = viewModel.uiState.collectAsState().value) {
                    ExercisesUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is ExercisesUiState.Error -> Column(Modifier.padding(16.dp)) {
                        Text(stringResource(state.messageRes), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::retryLoad) { Text(stringResource(R.string.history_retry)) }
                    }
                    is ExercisesUiState.Success -> {
                        ExerciseList(state, viewModel, visualProvider, onOpenConditionReference, onCreateCustomExercise)
                        state.selectedExerciseDetail?.let { exercise ->
                            ExerciseDetailSheet(
                                exercise = exercise,
                                visualProvider = visualProvider,
                                onDismiss = viewModel::closeExerciseDetail,
                                templateUsageCount = state.selectedExerciseTemplateUsageCount,
                                deleteErrorRes = state.deleteErrorRes,
                                onEditCustomExercise = if (exercise.isCustom && onEditCustomExercise != null) {
                                    {
                                        viewModel.closeExerciseDetail()
                                        onEditCustomExercise(exercise.id)
                                    }
                                } else null,
                                onDeleteCustomExercise = if (exercise.isCustom) {
                                    { viewModel.deleteCustomExercise(exercise.id) }
                                } else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExerciseList(
    state: ExercisesUiState.Success,
    viewModel: ExercisesViewModel,
    visualProvider: ExerciseVisualProvider,
    onOpenConditionReference: (() -> Unit)?,
    onCreateCustomExercise: (() -> Unit)?
) {
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val activeFilters = listOfNotNull(
        if (state.customOnly) stringResource(R.string.custom_exercise_filter_only) else null,
        state.selectedMuscle?.let(vocabulary::muscle),
        state.selectedEquipment?.let(vocabulary::equipment)
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            OutlinedTextField(
                value = state.query, onValueChange = viewModel::onQueryChanged, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(stringResource(R.string.guided_search_exercises)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) IconButton(onClick = { viewModel.onQueryChanged("") }) {
                        Icon(Icons.Default.Close, stringResource(R.string.exercises_search_clear))
                    }
                }
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { filtersOpen = true }, colors = ButtonDefaults.textButtonColors(
                    contentColor = if (activeFilters.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                )) {
                    Icon(Icons.Default.FilterList, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (activeFilters.isEmpty()) stringResource(R.string.guided_filters) else
                        stringResource(R.string.guided_filter_count, LocaleFormatting.formatCount(activeFilters.size, locale)))
                }
                if (onCreateCustomExercise != null) {
                    TextButton(
                        onClick = dropUnlessResumed { onCreateCustomExercise() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.custom_exercise_create_action))
                    }
                }
                if (onOpenConditionReference != null) TextButton(onClick = dropUnlessResumed { onOpenConditionReference() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    Icon(Icons.AutoMirrored.Filled.LibraryBooks, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.guided_condition_guide))
                }
            }
            if (activeFilters.isNotEmpty()) Text(
                activeFilters.joinToString(stringResource(R.string.detail_separator)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                pluralStringResource(R.plurals.count_exercises_found, state.exercises.size,
                    LocaleFormatting.formatCount(state.exercises.size, locale)),
                Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.exercises.isEmpty()) item {
            val hasActiveFiltersOrQuery = state.query.isNotEmpty() || activeFilters.isNotEmpty()
            WallCrawlCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.exercises_empty),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.guided_exercises_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasActiveFiltersOrQuery) {
                    Spacer(Modifier.height(12.dp))
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.guided_clear_search_and_filters),
                        onClick = viewModel::clearSearchAndFilters,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        items(state.exercises, key = Exercise::id) { exercise ->
            ListItem(
                modifier = Modifier.clickable(role = Role.Button) { viewModel.openExerciseDetail(exercise) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                leadingContent = {
                    ExerciseIllustration(exercise, visualProvider, Modifier.size(64.dp).clearAndSetSemantics {},
                        height = 64, thumbnail = true)
                },
                headlineContent = { Text(vocabulary.exerciseName(exercise)) },
                supportingContent = {
                    val equipment = vocabulary.equipment(exercise.listedEquipment)
                    Column {
                        if (exercise.isCustom) {
                            Text(
                                text = stringResource(R.string.custom_exercise_unreviewed_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(equipment.ifEmpty { vocabulary.muscles(exercise.primaryMuscles) }
                            .joinToString(stringResource(R.string.list_separator)))
                        // The smallest set of equipment that would make this exercise possible.
                        state.ownedEquipment?.let { exercise.missingEquipmentAlternatives(it).minByOrNull(List<String>::size) }
                            ?.let { missing ->
                                Text(stringResource(R.string.editor_equipment_missing,
                                    vocabulary.equipment(missing).joinToString(stringResource(R.string.list_separator))),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                    }
                },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
            )
            HorizontalDivider()
        }
    }
    if (filtersOpen) {
        ModalBottomSheet(onDismissRequest = { filtersOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.guided_filters),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(enabled = activeFilters.isNotEmpty(), onClick = {
                        viewModel.setCustomOnly(false)
                        viewModel.selectMuscle(null)
                        viewModel.selectEquipment(null)
                    }) { Text(stringResource(R.string.guided_clear_filters)) }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.customOnly,
                            onClick = viewModel::toggleCustomOnly,
                            label = { Text(stringResource(R.string.custom_exercise_filter_only)) }
                        )
                    }
                    FilterOptions(stringResource(R.string.guided_muscles), vocabulary.musclesByLabel(state.availableMuscles),
                        state.selectedMuscle, vocabulary::muscle, viewModel::selectMuscle)
                    FilterOptions(stringResource(R.string.guided_equipment), vocabulary.equipmentByLabel(state.availableEquipment),
                        state.selectedEquipment, vocabulary::equipment, viewModel::selectEquipment)
                }
                WallCrawlPrimaryButton(
                    text = stringResource(R.string.guided_show_results),
                    onClick = { filtersOpen = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterOptions(
    title: String, keys: List<String>, selected: String?, label: (String) -> String, onSelect: (String) -> Unit
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.forEach { key ->
            FilterChip(selected = key == selected, onClick = { onSelect(key) }, label = { Text(label(key)) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseDetailSheet(
    exercise: Exercise,
    visualProvider: ExerciseVisualProvider,
    onDismiss: () -> Unit,
    templateUsageCount: Int = 0,
    deleteErrorRes: Int? = null,
    onEditCustomExercise: (() -> Unit)? = null,
    onDeleteCustomExercise: (() -> Unit)? = null
) {
    val vocabulary = LocalExerciseVocabulary.current
    val listSeparator = stringResource(R.string.list_separator)
    var confirmDelete by rememberSaveable(exercise.id) { mutableStateOf(false) }

    if (confirmDelete && onDeleteCustomExercise != null) {
        CustomExerciseDeleteDialog(
            exerciseName = vocabulary.exerciseName(exercise),
            templateUsageCount = templateUsageCount,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDeleteCustomExercise()
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    vocabulary.exerciseName(exercise),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
            if (exercise.isCustom) {
                WallCrawlCard {
                    Text(
                        text = stringResource(R.string.custom_exercise_unreviewed_badge),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.custom_exercise_detail_disclosure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ExerciseIllustration(exercise, visualProvider, height = 200)
            vocabulary.coachingSummary(exercise)?.let { description ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            if (exercise.isCustom) R.string.custom_exercise_setup_notes_heading
                            else R.string.exercise_detail_how_to
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(description, style = MaterialTheme.typography.bodyLarge)
                    if (vocabulary.hasUntranslatedCoachingSummary(exercise)) {
                        Text(stringResource(R.string.exercise_detail_original_language), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (exercise.listedEquipment.isNotEmpty()) Text(
                stringResource(R.string.exercise_detail_equipment, vocabulary.equipment(exercise.listedEquipment).joinToString(listSeparator)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExerciseDetailsTable(exercise)
            deleteErrorRes?.let { errorRes ->
                Text(stringResource(errorRes), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (exercise.isCustom) {
                onEditCustomExercise?.let { editAction ->
                    WallCrawlPrimaryButton(stringResource(R.string.custom_exercise_edit_action), onClick = editAction)
                }
                onDeleteCustomExercise?.let {
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.custom_exercise_delete_action),
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            WallCrawlOutlinedButton(
                text = stringResource(R.string.exercise_detail_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ExerciseDetailsTable(exercise: Exercise) {
    val vocabulary = LocalExerciseVocabulary.current
    val locale = LocalConfiguration.current.locales[0]
    val separator = stringResource(R.string.list_separator)
    val noneListed = stringResource(R.string.exercise_detail_none_listed)
    val notRated = stringResource(R.string.exercise_detail_not_rated)
    val rows = if (exercise.isCustom) {
        listOf(
            R.string.custom_exercise_type_label to stringResource(exercise.type.labelRes),
            R.string.exercise_detail_primary to vocabulary.muscles(exercise.primaryMuscles).joinToString(separator).ifEmpty { noneListed },
            R.string.exercise_detail_secondary to vocabulary.muscles(exercise.secondaryMuscles).joinToString(separator).ifEmpty { noneListed }
        )
    } else {
        val programming = exercise.programming
        val compound = stringResource(when (programming?.mechanics) {
            MechanicsType.COMPOUND -> R.string.answer_yes
            MechanicsType.ISOLATION -> R.string.answer_no
            null -> R.string.exercise_detail_unclassified
        })
        listOf(
            R.string.exercise_detail_primary to vocabulary.muscles(exercise.primaryMuscles).joinToString(separator).ifEmpty { noneListed },
            R.string.exercise_detail_secondary to vocabulary.muscles(exercise.secondaryMuscles).joinToString(separator).ifEmpty { noneListed },
            R.string.exercise_detail_compound to compound,
            R.string.exercise_detail_difficulty to (programming?.let { stringResource(it.difficulty.labelRes) } ?: notRated),
            R.string.exercise_detail_fatigue to (programming?.let {
                stringResource(R.string.exercise_detail_score_out_of_five, LocaleFormatting.formatCount(it.fatigueScore, locale))
            } ?: notRated)
        )
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(stringResource(R.string.exercise_detail_table), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        rows.forEach { (label, value) ->
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(label), Modifier.weight(0.44f), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, Modifier.weight(0.56f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
