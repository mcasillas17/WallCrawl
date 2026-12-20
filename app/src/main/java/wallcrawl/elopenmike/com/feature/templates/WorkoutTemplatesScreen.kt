package wallcrawl.elopenmike.com.feature.templates

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.withResumed
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferFormat
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.theme.TextWhite

@Composable
fun WorkoutTemplatesScreen(
    viewModel: WorkoutTemplatesViewModel,
    onBack: (() -> Unit)?,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    onWorkoutStarted: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<WorkoutTemplate?>(null) }
    var pendingExportTemplateId by remember { mutableStateOf<String?>(null) }
    val shareChooserTitle = stringResource(R.string.template_share_chooser)

    val hasActivityResultRegistry = LocalActivityResultRegistryOwner.current != null
    val exportDocument = if (hasActivityResultRegistry) {
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(WorkoutTemplateTransferFormat.MIME_TYPE)
        ) { destination ->
            val id = pendingExportTemplateId
            pendingExportTemplateId = null
            if (destination != null && id != null) {
                viewModel.exportTemplateTo(id, destination)
            }
        }
    } else null
    val importDocument = if (hasActivityResultRegistry) {
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { source ->
            if (source != null) {
                viewModel.importTemplateFrom(source)
            }
        }
    } else null

    // While a start is in flight nothing else opens: the start navigates when it returns,
    // and would land on top of whatever was opened meanwhile.
    val anyStarting by viewModel.navigationLocked.collectAsState()
    val busy = anyStarting || state.isTransferring
    // Every action is taken only from the settled list (dropUnlessResumed). A second tap
    // while the list animates away would otherwise stack a second editor, or start a
    // workout that finishes after the list left composition, with nobody to open it until
    // the user comes back here and is sent forward again. A dropped tap changes nothing,
    // so it does not clear a message either.
    // Opening the editor is acting on the last message (for example, confirming a unit).
    val openCreate = dropUnlessResumed {
        if (!viewModel.navigationLocked.value && !state.isTransferring) {
            viewModel.clearError()
            onCreate()
        }
    }
    val openImport = dropUnlessResumed {
        if (!viewModel.navigationLocked.value && !state.isTransferring) {
            viewModel.clearError()
            importDocument?.launch(arrayOf("*/*"))
        }
    }
    // Leaving would clear this screen's ViewModel and cancel a start that may already have
    // written its session, which then opens nowhere; as the editor does during a save,
    // back waits for the start to finish.
    BackHandler(enabled = onBack != null || anyStarting) {
        if (!viewModel.navigationLocked.value) onBack?.invoke()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage = state.statusMessage
    val statusText = statusMessage?.let { status ->
        when (status) {
            TemplateStatusMessage.Duplicated -> stringResource(R.string.template_duplicated)
            is TemplateStatusMessage.Exported -> stringResource(R.string.template_export_success, status.name)
            is TemplateStatusMessage.Imported -> stringResource(R.string.template_import_success, status.name)
        }
    }
    LaunchedEffect(statusMessage) {
        val current = statusMessage ?: return@LaunchedEffect
        val message = statusText ?: return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        } finally {
            viewModel.clearStatusMessage(current)
        }
    }
    LaunchedEffect(state.startedSessionId, lifecycle) {
        val sessionId = state.startedSessionId ?: return@LaunchedEffect
        lifecycle.withResumed {
            viewModel.onStartHandled()
            onWorkoutStarted(sessionId)
        }
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (onBack != null || state.templates.isNotEmpty()) Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = dropUnlessResumed { if (!viewModel.navigationLocked.value) onBack() }, enabled = !anyStarting) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                    Text(
                        stringResource(R.string.templates_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                val importLabel = stringResource(R.string.template_action_import_description)
                TextButton(
                    onClick = openImport,
                    enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = importLabel }
                ) {
                    Icon(
                        Icons.Default.FileOpen,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(R.string.template_action_import))
                }
                val createLabel = stringResource(R.string.templates_create_content_description)
                if (state.templates.isNotEmpty()) TextButton(onClick = openCreate, enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = createLabel }) {
                    Icon(
                        Icons.Default.Add,
                        null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(stringResource(R.string.templates_action_create))
                }
            }

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.conditionRefusal?.let { refusal ->
                    item { wallcrawl.elopenmike.com.core.ui.components.ConditionRefusal(refusal.reasons) }
                }
                state.errorMessage?.let { error ->
                    item {
                        Text(stringResource(error), color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                when {
                    state.loadFailed -> item {
                        Text(stringResource(R.string.guided_workouts_load_error), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::retryLoad) { Text(stringResource(R.string.history_retry)) }
                    }
                    state.templates.isEmpty() -> item {
                        EmptyTemplates(
                            onCreate = openCreate,
                            onImport = openImport,
                            importEnabled = !busy,
                            catalogSize = state.catalogSize
                        )
                    }
                    else -> items(state.templates, key = WorkoutTemplate::id) { template ->
                        val duplicateName = stringResource(R.string.template_duplicate_name, template.name)
                        TemplateCard(
                            template = template,
                            isStarting = state.startingTemplateId == template.id,
                            anyStarting = busy,
                            onStart = dropUnlessResumed { viewModel.startTemplate(template) },
                            onEdit = dropUnlessResumed {
                                if (!viewModel.navigationLocked.value && !state.isTransferring) {
                                    viewModel.clearError()
                                    onEdit(template.id)
                                }
                            },
                            onDuplicate = {
                                if (!viewModel.navigationLocked.value && !state.isTransferring) {
                                    viewModel.duplicateTemplate(template, duplicateName)
                                }
                            },
                            onExportFile = {
                                if (!viewModel.navigationLocked.value && !state.isTransferring) {
                                    pendingExportTemplateId = template.id
                                    exportDocument?.launch(viewModel.suggestedExportFileName(template.name))
                                }
                            },
                            onShare = {
                                if (!viewModel.navigationLocked.value && !state.isTransferring) {
                                    viewModel.prepareShareTemplate(context, template.id, shareChooserTitle) { intent ->
                                        context.startActivity(intent)
                                    }
                                }
                            },
                            onDelete = { if (!viewModel.navigationLocked.value && !state.isTransferring) pendingDelete = template }
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }

    pendingDelete?.let { template ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    // The template's own name is user-authored text and is quoted, never
                    // translated.
                    text = stringResource(R.string.template_delete_title, template.name),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.template_delete_body),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTemplate(template.id)
                    pendingDelete = null
                }) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(
                        stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}

@Composable
private fun EmptyTemplates(
    onCreate: () -> Unit,
    onImport: () -> Unit,
    importEnabled: Boolean,
    catalogSize: Int
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        WallCrawlCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(
                    stringResource(R.string.templates_empty_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                pluralStringResource(
                    R.plurals.templates_empty_body,
                    catalogSize,
                    LocaleFormatting.formatCount(catalogSize, locale)
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(16.dp))
            WallCrawlPrimaryButton(
                stringResource(R.string.templates_action_create),
                onClick = onCreate
            )
            Spacer(Modifier.height(8.dp))
            WallCrawlOutlinedButton(
                text = stringResource(R.string.template_action_import_description),
                onClick = onImport,
                enabled = importEnabled,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TemplateCard(
    template: WorkoutTemplate,
    isStarting: Boolean,
    anyStarting: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onExportFile: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    var menuOpen by remember { mutableStateOf(false) }
    WallCrawlCard {
        val totalSets = template.exercises.sumOf { it.targetSets }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                // A saved routine's name and notes are the user's own words. They are
                // never translated, in either direction.
                Text(
                    template.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(
                        R.string.template_summary,
                        pluralStringResource(
                            R.plurals.count_exercises,
                            template.exercises.size,
                            LocaleFormatting.formatCount(template.exercises.size, locale)
                        ),
                        pluralStringResource(
                            R.plurals.count_sets,
                            totalSets,
                            LocaleFormatting.formatCount(totalSets, locale)
                        )
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
                if (template.notes.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(template.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit, enabled = !anyStarting) {
                    Icon(
                        Icons.Default.Edit,
                        stringResource(R.string.action_edit),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = !anyStarting) {
                        Icon(
                            Icons.Default.MoreVert,
                            stringResource(R.string.template_action_more),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_action_duplicate)) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_action_share)) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onShare()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_action_export_file)) },
                            leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onExportFile()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.action_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WallCrawlPrimaryButton(
            text = stringResource(
                if (isStarting) R.string.template_action_starting else R.string.template_action_start
            ),
            enabled = !anyStarting,
            onClick = onStart,
            leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = TextWhite) }
        )
    }
}
