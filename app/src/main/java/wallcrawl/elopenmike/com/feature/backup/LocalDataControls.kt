package wallcrawl.elopenmike.com.feature.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveFormat
import wallcrawl.elopenmike.com.core.backup.WorkoutCsvExporter
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary

const val LOCAL_DATA_EXPORT_TEST_TAG = "local_data_export"
const val LOCAL_DATA_CSV_EXPORT_TEST_TAG = "local_data_csv_export"
const val LOCAL_DATA_CSV_SHARE_TEST_TAG = "local_data_csv_share"
const val LOCAL_DATA_RESTORE_TEST_TAG = "local_data_restore"
const val LOCAL_DATA_RESTORE_ENTRY_TEST_TAG = "local_data_restore_entry"
const val LOCAL_DATA_RESTORE_SHEET_TEST_TAG = "local_data_restore_sheet"
const val LOCAL_DATA_DELETE_TEST_TAG = "local_data_delete"
const val LOCAL_DATA_MESSAGE_TEST_TAG = "local_data_message"
const val LOCAL_DATA_DELETE_CONFIRM_TEST_TAG = "local_data_delete_confirm"

/**
 * The full export / restore / delete-all card shown on the Training Profile screen.
 *
 * Completion is reported by [LocalDataOutcomeEffect], which the host places outside the
 * scrolling list, so scrolling this card off-screen cannot lose the outcome.
 */
@Composable
fun LocalDataSection(
    viewModel: LocalDataViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()

    WallCrawlCard(modifier = modifier.fillMaxWidth(), cornerRadius = 16.dp, contentPadding = 16.dp) {
        SectionHeading(stringResource(R.string.local_data_title))
        Spacer(modifier = Modifier.height(4.dp))
        BodyText(stringResource(R.string.local_data_description))
        Spacer(modifier = Modifier.height(12.dp))

        ExportControl(viewModel = viewModel, state = state)

        Spacer(modifier = Modifier.height(16.dp))
        CsvExportControl(viewModel = viewModel, state = state)

        Spacer(modifier = Modifier.height(16.dp))
        RestoreControl(viewModel = viewModel, state = state)

        Spacer(modifier = Modifier.height(20.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.guided_danger_zone),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(4.dp))
        BodyText(stringResource(R.string.local_data_delete_hint))
        Spacer(modifier = Modifier.height(10.dp))
        val deleteEnabled = !state.isBusy
        val deleteTint = if (deleteEnabled) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
        }
        OutlinedButton(
            onClick = viewModel::requestDeleteConfirmation,
            enabled = deleteEnabled,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, deleteTint),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.error,
                disabledContentColor = MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag(LOCAL_DATA_DELETE_TEST_TAG)
        ) {
            Text(
                text = stringResource(
                    if (state.operation == LocalDataOperation.DELETING) {
                        R.string.local_data_delete_progress
                    } else {
                        R.string.local_data_delete
                    }
                ),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = deleteTint
            )
        }

        LocalDataMessageText(state)
    }

    if (state.isConfirmingDelete) {
        DeleteEverythingDialog(
            trackedHealthConnectExports = state.trackedHealthConnectExports,
            deleteHealthConnectFirst = state.deleteHealthConnectFirst,
            onToggleDeleteHealthConnectFirst = viewModel::setDeleteHealthConnectFirst,
            onConfirm = viewModel::confirmDeleteAllLocalData,
            onDismiss = viewModel::cancelDeleteConfirmation
        )
    }
}

/**
 * Reports a finished restore or deletion, from somewhere that stays composed.
 *
 * Deliberately not inside the controls below. [RestoreFromArchiveButton] opens a sheet
 * that exists only while it is open, and [LocalDataSection] is one item in a scrolling list that
 * Compose disposes once it leaves the viewport — either way an effect living with the card
 * can be gone when the operation it was watching finishes. Host screens place this above
 * the step switch and above the list, where it outlives both.
 */
@Composable
fun LocalDataOutcomeEffect(
    viewModel: LocalDataViewModel,
    onRestored: (onboardingCompleted: Boolean) -> Unit = {},
    onDeleted: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.restoredOnboardingCompleted, state.deletionCompleted) {
        val restored = state.restoredOnboardingCompleted
        val deleted = state.deletionCompleted
        if (restored == null && !deleted) return@LaunchedEffect

        viewModel.consumeNavigation()
        if (restored != null) onRestored(restored) else onDeleted()
    }
}

/**
 * Restore on its own, for the first onboarding step.
 *
 * A user who has just reinstalled, or who has just deleted everything, can restore before
 * being asked to build a profile they would immediately discard — so this has to be
 * reachable with the wizard untouched and no name typed. It is a quiet text button because
 * most people setting up are not restoring, and the whole flow lives in a sheet behind it
 * rather than competing with the name field for the first screen.
 *
 * Completion is reported by [LocalDataOutcomeEffect], not from inside the sheet, so
 * dismissing the sheet — or Compose disposing its content — cannot lose a finished restore.
 * While one is running the button says so and refuses to open a second entry, which is also
 * what keeps a running restore visible after the sheet is closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreFromArchiveButton(
    viewModel: LocalDataViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val restoring = state.operation == LocalDataOperation.RESTORING

    TextButton(
        onClick = { sheetOpen = true },
        enabled = !state.isBusy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(LOCAL_DATA_RESTORE_ENTRY_TEST_TAG)
    ) {
        Text(
            text = stringResource(
                if (restoring) {
                    R.string.local_data_restore_progress
                } else {
                    R.string.onboarding_restore_action
                }
            ),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.testTag(LOCAL_DATA_RESTORE_SHEET_TEST_TAG)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Explanation, eligibility text and an error can outgrow the sheet at a
                    // large font scale or in landscape, and the action is underneath them.
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                SectionHeading(stringResource(R.string.onboarding_restore_title))
                Spacer(modifier = Modifier.height(4.dp))
                // The button that opens this says "profile", because that is what someone
                // setting up is looking for. What actually gets restored is the whole
                // archive, and this is where that is stated rather than implied. The
                // eligibility line below carries the rest; a second "restores an exported
                // file" sentence here only repeated it.
                BodyText(stringResource(R.string.onboarding_restore_scope))
                Spacer(modifier = Modifier.height(12.dp))
                RestoreControl(viewModel = viewModel, state = state)
                // The picker returns to a sheet that is still open, so this is where the
                // ordinary failure is read. The copy below covers the other case.
                LocalDataMessageText(state)
            }
        }
    }

    // Outside the sheet as well, because the sheet can be dismissed while a restore is
    // still reading the document, and a failure arriving afterwards would otherwise be
    // reported to nobody: the entry line would just re-enable with its usual label. The
    // same goes for a restored archive whose onboarding was never finished — it stays in
    // the wizard, so it navigates nowhere to announce itself. Guarded rather than merely
    // covered by the scrim: two of these would be two polite live regions announcing the
    // same failure, and two nodes sharing one test tag.
    if (!sheetOpen) LocalDataMessageText(state)
}

@Composable
private fun ExportControl(viewModel: LocalDataViewModel, state: LocalDataUiState) {
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(LocalDataArchiveFormat.MIME_TYPE)
    ) { destination ->
        // A null result means the user backed out of the picker. Nothing was created and
        // nothing needs undoing, so the screen is left exactly as it was.
        if (destination != null) viewModel.exportTo(destination)
    }

    BodyText(stringResource(R.string.local_data_export_hint))
    Spacer(modifier = Modifier.height(8.dp))
    WallCrawlOutlinedButton(
        text = stringResource(
            if (state.operation == LocalDataOperation.EXPORTING) {
                R.string.local_data_export_progress
            } else {
                R.string.local_data_export
            }
        ),
        onClick = { createDocument.launch(viewModel.suggestedFileName()) },
        enabled = !state.isBusy,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(LOCAL_DATA_EXPORT_TEST_TAG)
    )
    BusyIndicator(visible = state.operation == LocalDataOperation.EXPORTING)
}

@Composable
private fun CsvExportControl(viewModel: LocalDataViewModel, state: LocalDataUiState) {
    val context = LocalContext.current
    val vocabulary = LocalExerciseVocabulary.current
    val chooserTitle = stringResource(R.string.local_data_csv_share_chooser)
    val createCsvDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(WorkoutCsvExporter.MIME_TYPE)
    ) { destination ->
        if (destination != null) {
            viewModel.exportWorkoutsCsvTo(destination, exerciseNameResolver = vocabulary::exerciseName)
        }
    }

    Text(
        text = stringResource(R.string.local_data_csv_title),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(2.dp))
    BodyText(stringResource(R.string.local_data_csv_hint))
    Spacer(modifier = Modifier.height(8.dp))
    val exportLabel = stringResource(
        if (state.operation == LocalDataOperation.EXPORTING_CSV) {
            R.string.local_data_csv_export_progress
        } else {
            R.string.local_data_csv_export
        }
    )
    val shareLabel = stringResource(R.string.local_data_csv_share)
    val onExportCsv = { createCsvDocument.launch(viewModel.suggestedCsvFileName()) }
    val onShareCsv = {
        viewModel.prepareShareWorkoutsCsv(
            context = context,
            chooserTitle = chooserTitle,
            exerciseNameResolver = vocabulary::exerciseName
        ) { intent -> context.startActivity(intent) }
    }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= 280.dp && fontScale < 1.5f) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CsvActionButton(
                    text = exportLabel,
                    onClick = onExportCsv,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(LOCAL_DATA_CSV_EXPORT_TEST_TAG)
                )
                CsvActionButton(
                    text = shareLabel,
                    onClick = onShareCsv,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag(LOCAL_DATA_CSV_SHARE_TEST_TAG)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WallCrawlOutlinedButton(
                    text = exportLabel,
                    onClick = onExportCsv,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(LOCAL_DATA_CSV_EXPORT_TEST_TAG)
                )
                WallCrawlOutlinedButton(
                    text = shareLabel,
                    onClick = onShareCsv,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(LOCAL_DATA_CSV_SHARE_TEST_TAG)
                )
            }
        }
    }
    BusyIndicator(visible = state.operation == LocalDataOperation.EXPORTING_CSV)
}

@Composable
private fun CsvActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val labelColor = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            color = labelColor
        )
    }
}

@Composable
private fun RestoreControl(viewModel: LocalDataViewModel, state: LocalDataUiState) {
    // Providers disagree about the type they report for a saved .json document, and every
    // archive is fully validated after it is opened, so the picker does not filter by type.
    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { source ->
        if (source != null) viewModel.restoreFrom(source)
    }

    BodyText(
        stringResource(
            when {
                state.restoreAllowed == true -> R.string.local_data_restore_hint
                state.restoreAllowed == false -> R.string.local_data_restore_blocked
                state.restoreEligibilityUnknown -> R.string.local_data_restore_check_failed
                else -> R.string.local_data_restore_checking
            }
        )
    )
    Spacer(modifier = Modifier.height(8.dp))
    WallCrawlOutlinedButton(
        text = stringResource(
            if (state.operation == LocalDataOperation.RESTORING) {
                R.string.local_data_restore_progress
            } else {
                R.string.local_data_restore
            }
        ),
        onClick = { openDocument.launch(arrayOf("*/*")) },
        // Offered when eligibility could not be read: the restore transaction rechecks it
        // from inside, so an attempt is safe and is how a transient failure recovers.
        enabled = !state.isBusy &&
            (state.restoreAllowed == true || state.restoreEligibilityUnknown),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(LOCAL_DATA_RESTORE_TEST_TAG)
    )
    BusyIndicator(visible = state.operation == LocalDataOperation.RESTORING)
}

/**
 * The confirmation for the one irreversible action in this feature.
 *
 * Every text colour is explicit. The shared typography hard-codes a light colour into
 * `headlineSmall` and `labelLarge` — the styles an `AlertDialog` applies to its title and its
 * button labels — and an explicit colour inside a `TextStyle` wins over the content colour the
 * dialog provides. Without these the title and the safe way out would render near-invisibly on
 * the light theme's dialog surface while the destructive action stayed perfectly readable,
 * which is the opposite of what a destructive confirmation owes the user. The other dialogs in
 * this app set the same colours for the same reason.
 */
@Composable
private fun DeleteEverythingDialog(
    trackedHealthConnectExports: Int,
    deleteHealthConnectFirst: Boolean,
    onToggleDeleteHealthConnectFirst: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(LOCAL_DATA_DELETE_CONFIRM_TEST_TAG),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.local_data_delete_confirm_title),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.local_data_delete_confirm_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trackedHealthConnectExports > 0) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.local_data_delete_hc_notice,
                            trackedHealthConnectExports,
                            LocaleFormatting.formatCount(trackedHealthConnectExports, locale)
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = deleteHealthConnectFirst,
                                role = Role.Checkbox,
                                onValueChange = onToggleDeleteHealthConnectFirst
                            )
                            .testTag("local_data_delete_hc_checkbox"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = deleteHealthConnectFirst,
                            onCheckedChange = null
                        )
                        Text(
                            text = stringResource(R.string.local_data_delete_hc_checkbox),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.local_data_delete_confirm_action),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.local_data_delete_confirm_cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

@Composable
private fun LocalDataMessageText(state: LocalDataUiState) {
    val message = state.message ?: return
    val text = when (message) {
        is LocalDataMessage.ExportSucceeded -> stringResource(
            R.string.local_data_export_success,
            workoutCount(message.sessionCount),
            templateCount(message.templateCount)
        )

        is LocalDataMessage.CsvExportSucceeded -> stringResource(
            R.string.local_data_csv_export_success,
            workoutCount(message.sessionCount),
            csvRowCount(message.rowCount)
        )

        is LocalDataMessage.RestoreSucceeded -> stringResource(
            R.string.local_data_restore_success,
            workoutCount(message.sessionCount),
            templateCount(message.templateCount)
        )

        is LocalDataMessage.Failure -> stringResource(message.messageRes)
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = text,
        fontSize = 13.sp,
        color = if (message.isError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(LOCAL_DATA_MESSAGE_TEST_TAG)
            // Announced when it appears: the outcome of an export or a restore is the whole
            // point of the interaction, and it is not attached to the control that was used.
            .semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun BusyIndicator(visible: Boolean) {
    if (!visible) return
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.local_data_busy),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The counted halves of an export or restore result.
 *
 * Built as separate plurals and substituted into the sentence, rather than the sentence
 * being assembled from fragments: "1 workout and 3 routines" and "1 entrenamiento y
 * 3 rutinas" agree differently, and only the translation can decide how.
 */
@Composable
private fun workoutCount(count: Int): String = pluralStringResource(
    R.plurals.count_workouts,
    count,
    LocaleFormatting.formatCount(count, LocalConfiguration.current.locales[0])
)

@Composable
private fun templateCount(count: Int): String = pluralStringResource(
    R.plurals.count_templates,
    count,
    LocaleFormatting.formatCount(count, LocalConfiguration.current.locales[0])
)

@Composable
private fun csvRowCount(count: Int): String = pluralStringResource(
    R.plurals.count_csv_rows,
    count,
    LocaleFormatting.formatCount(count, LocalConfiguration.current.locales[0])
)

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
