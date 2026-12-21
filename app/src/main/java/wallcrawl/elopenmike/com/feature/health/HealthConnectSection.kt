package wallcrawl.elopenmike.com.feature.health

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.health.HealthConnectAvailability
import wallcrawl.elopenmike.com.core.health.HealthConnectExportError
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

const val HEALTH_CONNECT_TOGGLE_TEST_TAG = "health_connect_toggle"
const val HEALTH_CONNECT_RETRY_TEST_TAG = "health_connect_retry"
const val HEALTH_CONNECT_DELETE_TEST_TAG = "health_connect_delete_exported"
const val HEALTH_CONNECT_DELETE_CONFIRM_TEST_TAG = "health_connect_delete_confirm"
const val HEALTH_CONNECT_MESSAGE_TEST_TAG = "health_connect_message"

@Composable
fun HealthConnectSection(
    viewModel: HealthConnectViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locale = LocalConfiguration.current.locales[0]

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = if (LocalActivityResultRegistryOwner.current != null) {
        rememberLauncherForActivityResult(
            contract = PermissionController.createRequestPermissionResultContract()
        ) { granted ->
            viewModel.onPermissionResult(granted)
        }
    } else null

    val status = state.status
    val available = status.availability == HealthConnectAvailability.AVAILABLE

    WallCrawlCard(modifier = modifier.fillMaxWidth(), cornerRadius = 16.dp, contentPadding = 16.dp) {
        Text(
            text = stringResource(R.string.hc_section_heading),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = WallCrawlTheme.extendedColors.accentText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.hc_section_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        when (status.availability) {
            HealthConnectAvailability.NOT_SUPPORTED -> {
                Text(
                    text = stringResource(R.string.hc_status_not_supported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED -> {
                Text(
                    text = stringResource(R.string.hc_status_update_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HealthConnectAvailability.AVAILABLE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = status.exportEnabled,
                            enabled = !state.isBusy,
                            role = Role.Switch,
                            onValueChange = { wantEnabled ->
                                if (!wantEnabled) {
                                    viewModel.disableExport()
                                } else if (status.hasWritePermission) {
                                    viewModel.enableExportWhenPermitted()
                                } else {
                                    permissionLauncher?.launch(viewModel.requiredPermissions)
                                }
                            }
                        )
                        .testTag(HEALTH_CONNECT_TOGGLE_TEST_TAG),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.hc_toggle_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                if (status.exportEnabled) {
                                    R.string.hc_toggle_on_subtitle
                                } else {
                                    R.string.hc_toggle_off_subtitle
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = status.exportEnabled,
                        onCheckedChange = null,
                        enabled = !state.isBusy
                    )
                }

                if (status.exportEnabled && !status.hasWritePermission) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.hc_permission_missing_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.hc_grant_permission_action),
                        onClick = { permissionLauncher?.launch(viewModel.requiredPermissions) },
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (status.exportedCount > 0 || status.pendingOrFailedCount > 0) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = pluralStringResource(
                    R.plurals.hc_exported_count,
                    status.exportedCount,
                    LocaleFormatting.formatCount(status.exportedCount, locale)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (status.pendingOrFailedCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.hc_pending_retry_count,
                        status.pendingOrFailedCount,
                        LocaleFormatting.formatCount(status.pendingOrFailedCount, locale)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                status.lastError?.let { error ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(errorDescriptionRes(error)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (available && status.exportEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.hc_retry_exports_action),
                        onClick = viewModel::retryPendingExports,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(HEALTH_CONNECT_RETRY_TEST_TAG)
                    )
                }
            }
        }

        if (status.hasTrackedExternalRecords) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.hc_delete_exported_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            WallCrawlOutlinedButton(
                text = stringResource(R.string.hc_delete_exported_action),
                onClick = viewModel::requestDeleteExportedRecords,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(HEALTH_CONNECT_DELETE_TEST_TAG)
            )
        }

        if (available) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = {
                    viewModel.managePermissionsIntent()?.let { intent ->
                        runCatching { context.startActivity(intent) }
                    }
                },
                enabled = !state.isBusy
            ) {
                Text(stringResource(R.string.hc_open_settings_action))
            }
        }

        if (state.isBusy) {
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
            }
        }

        state.message?.let { message ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = messageText(message, locale),
                style = MaterialTheme.typography.bodySmall,
                color = if (message.isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(HEALTH_CONNECT_MESSAGE_TEST_TAG)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.hc_privacy_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (state.isConfirmingDeleteExternal) {
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteExportedRecords,
            modifier = Modifier.testTag(HEALTH_CONNECT_DELETE_CONFIRM_TEST_TAG),
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = stringResource(R.string.hc_delete_confirm_title),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = pluralStringResource(
                        R.plurals.hc_delete_confirm_body,
                        status.exportedCount,
                        LocaleFormatting.formatCount(status.exportedCount, locale)
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteExportedRecords) {
                    Text(
                        text = stringResource(R.string.hc_delete_confirm_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeleteExportedRecords) {
                    Text(
                        text = stringResource(R.string.hc_delete_confirm_cancel),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )
    }
}

@Composable
private fun messageText(
    message: HealthConnectUiMessage,
    locale: java.util.Locale
): String = when (message) {
    HealthConnectUiMessage.ExportEnabled -> stringResource(R.string.hc_msg_enabled)
    HealthConnectUiMessage.ExportDisabled -> stringResource(R.string.hc_msg_disabled)
    HealthConnectUiMessage.PermissionDenied -> stringResource(R.string.hc_msg_permission_denied)
    is HealthConnectUiMessage.RetrySucceeded -> pluralStringResource(
        R.plurals.hc_msg_retry_succeeded,
        message.exportedCount,
        LocaleFormatting.formatCount(message.exportedCount, locale)
    )
    HealthConnectUiMessage.RetryFailed -> stringResource(R.string.hc_msg_retry_failed)
    is HealthConnectUiMessage.DeleteSucceeded -> pluralStringResource(
        R.plurals.hc_msg_delete_succeeded,
        message.deletedCount,
        LocaleFormatting.formatCount(message.deletedCount, locale)
    )
    HealthConnectUiMessage.DeleteNothingToRemove -> stringResource(R.string.hc_msg_delete_nothing)
    HealthConnectUiMessage.DeletePermissionRevoked -> stringResource(R.string.hc_msg_delete_permission_revoked)
    HealthConnectUiMessage.DeleteProviderUnavailable -> stringResource(R.string.hc_msg_delete_provider_unavailable)
    HealthConnectUiMessage.DeleteFailed -> stringResource(R.string.hc_msg_delete_failed)
}

private fun errorDescriptionRes(error: HealthConnectExportError): Int = when (error) {
    HealthConnectExportError.PROVIDER_UNAVAILABLE -> R.string.hc_error_provider_unavailable
    HealthConnectExportError.PERMISSION_DENIED -> R.string.hc_error_permission_denied
    HealthConnectExportError.INVALID_SESSION_TIMING -> R.string.hc_error_invalid_timing
    HealthConnectExportError.WRITE_FAILED -> R.string.hc_error_write_failed
    HealthConnectExportError.DELETE_FAILED -> R.string.hc_error_delete_failed
}
