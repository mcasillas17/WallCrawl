package wallcrawl.elopenmike.com.feature.health

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.LocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.LocalDataExportResult
import wallcrawl.elopenmike.com.core.database.repository.LocalDataRestoreResult
import wallcrawl.elopenmike.com.core.health.HealthConnectAvailability
import wallcrawl.elopenmike.com.core.health.HealthConnectDeleteResult
import wallcrawl.elopenmike.com.core.health.HealthConnectExportError
import wallcrawl.elopenmike.com.core.health.HealthConnectExportPayload
import wallcrawl.elopenmike.com.core.health.HealthConnectExportRecord
import wallcrawl.elopenmike.com.core.health.HealthConnectExportStatus
import wallcrawl.elopenmike.com.core.health.HealthConnectExportStore
import wallcrawl.elopenmike.com.core.health.HealthConnectGateway
import wallcrawl.elopenmike.com.core.health.HealthConnectPreferencesStore
import wallcrawl.elopenmike.com.core.health.HealthConnectSyncCoordinator
import wallcrawl.elopenmike.com.core.health.HealthConnectWriteResult
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.ThemePreference
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme
import wallcrawl.elopenmike.com.feature.backup.LOCAL_DATA_DELETE_TEST_TAG
import wallcrawl.elopenmike.com.feature.backup.LOCAL_DATA_MESSAGE_TEST_TAG
import wallcrawl.elopenmike.com.feature.backup.LocalDataSection
import wallcrawl.elopenmike.com.feature.backup.LocalDataViewModel

@RunWith(AndroidJUnit4::class)
class HealthConnectControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun disablingExportKeepsExportedRecordsAndExplicitDeleteRequiresConfirmation() {
        val gateway = TestHealthConnectGateway(hasPermission = true)
        val store = TestHealthConnectExportStore()
        val prefs = TestHealthConnectPreferencesStore(enabled = true)
        val coordinator = newCoordinator(gateway, store, prefs)
        runBlocking { coordinator.exportCompletedSessionIfEnabled("sess-1") }
        val viewModel = HealthConnectViewModel(coordinator)

        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    HealthConnectSection(viewModel = viewModel)
                }
            }
        }

        composeRule.waitUntil(5_000) { viewModel.uiState.value.status.exportedCount == 1 }

        // Turning off stops future writes without deleting external records.
        composeRule.onNodeWithTag(HEALTH_CONNECT_TOGGLE_TEST_TAG).performClick()
        composeRule.waitUntil(5_000) { !viewModel.uiState.value.status.exportEnabled }
        assertThat(gateway.deletedClientIds).isEmpty()
        assertThat(viewModel.uiState.value.status.exportedCount).isEqualTo(1)

        // Separate explicit delete control asks for confirmation before deleting.
        composeRule.onNodeWithTag(HEALTH_CONNECT_DELETE_TEST_TAG).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.hc_delete_confirm_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.hc_delete_confirm_action))
            .performClick()

        composeRule.waitUntil(5_000) { viewModel.uiState.value.status.exportedCount == 0 }
        assertThat(gateway.deletedClientIds).containsExactly("wallcrawl-session-sess-1")
    }

    @Test
    fun deleteAllLocalData_whenHealthConnectPermissionRevoked_preservesLocalDataAndReportsHonestly() {
        val gateway = TestHealthConnectGateway(hasPermission = true)
        val store = TestHealthConnectExportStore()
        val prefs = TestHealthConnectPreferencesStore(enabled = true)
        val coordinator = newCoordinator(gateway, store, prefs)
        runBlocking { coordinator.exportCompletedSessionIfEnabled("sess-1") }
        // Revoke permission before the user triggers Delete All Local Data.
        gateway.hasPermission = false

        val backupRepo = TestBackupRepository()
        val localDataViewModel = LocalDataViewModel(
            contentResolver = context.contentResolver,
            repository = backupRepo,
            healthConnectCoordinator = coordinator
        )

        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    LocalDataSection(viewModel = localDataViewModel)
                }
            }
        }

        composeRule.onNodeWithTag(LOCAL_DATA_DELETE_TEST_TAG).performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            localDataViewModel.uiState.value.trackedHealthConnectExports == 1
        }
        composeRule.onNodeWithTag("local_data_delete_hc_checkbox").performClick()
        composeRule.onNodeWithText(context.getString(R.string.local_data_delete_confirm_action))
            .performClick()

        composeRule.waitUntil(5_000) {
            localDataViewModel.uiState.value.message != null
        }
        // Local data and local export IDs must stay intact when external cleanup was blocked.
        assertThat(backupRepo.deleteCount).isEqualTo(0)
        assertThat(runBlocking { store.countTrackedExternalRecords() }).isEqualTo(1)
        composeRule.onNodeWithTag(LOCAL_DATA_MESSAGE_TEST_TAG).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            context.getString(R.string.local_data_delete_hc_permission_revoked)
        ).assertIsDisplayed()
    }

    private fun newCoordinator(
        gateway: TestHealthConnectGateway,
        store: TestHealthConnectExportStore,
        prefs: TestHealthConnectPreferencesStore
    ): HealthConnectSyncCoordinator {
        val start = Instant.parse("2026-12-10T17:00:00Z").toEpochMilli()
        val session = WorkoutSession(
            id = "sess-1",
            name = "Full Body",
            startedAtTimestamp = start,
            completedAtTimestamp = start + 1_800_000L,
            actualDurationMinutes = 30,
            status = SessionStatus.COMPLETED
        )
        return HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { if (it == "sess-1") session else null },
            zoneId = { ZoneId.of("UTC") }
        )
    }

    private class TestHealthConnectGateway(
        var hasPermission: Boolean
    ) : HealthConnectGateway {
        val deletedClientIds = mutableListOf<String>()
        override val requiredPermissions: Set<String> = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        )
        override fun availability() = HealthConnectAvailability.AVAILABLE
        override suspend fun hasWritePermission() = hasPermission
        override suspend fun upsertExerciseSession(payload: HealthConnectExportPayload): HealthConnectWriteResult =
            if (hasPermission) HealthConnectWriteResult.Success("hc-${payload.sessionId}")
            else HealthConnectWriteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)

        override suspend fun deleteExerciseSessions(
            recordIds: List<String>,
            clientRecordIds: List<String>
        ): HealthConnectDeleteResult {
            if (!hasPermission) {
                return HealthConnectDeleteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
            }
            deletedClientIds += clientRecordIds
            return HealthConnectDeleteResult.Success(clientRecordIds.size)
        }
    }

    private class TestHealthConnectPreferencesStore(enabled: Boolean) : HealthConnectPreferencesStore {
        private val state = MutableStateFlow(enabled)
        override val exportEnabled: Flow<Boolean> = state
        override suspend fun isExportEnabled() = state.value
        override suspend fun setExportEnabled(enabled: Boolean) { state.value = enabled }
        override suspend fun clear() { state.value = false }
    }

    private class TestHealthConnectExportStore : HealthConnectExportStore {
        private val rows = MutableStateFlow<Map<String, HealthConnectExportRecord>>(emptyMap())
        override fun observeAll(): Flow<List<HealthConnectExportRecord>> = rows.map { it.values.toList() }
        override suspend fun getBySessionId(sessionId: String) = rows.value[sessionId]
        override suspend fun getTrackedExternalRecords() = rows.value.values.filter {
            it.status == HealthConnectExportStatus.EXPORTED || it.healthConnectRecordId != null
        }
        override suspend fun countTrackedExternalRecords() = getTrackedExternalRecords().size
        override suspend fun getRetryableExports() = rows.value.values.filter {
            it.status != HealthConnectExportStatus.EXPORTED
        }
        override suspend fun upsert(record: HealthConnectExportRecord) {
            rows.value = rows.value + (record.sessionId to record)
        }
        override suspend fun deleteBySessionIds(sessionIds: List<String>) {
            rows.value = rows.value - sessionIds.toSet()
        }
        override suspend fun deleteAll() { rows.value = emptyMap() }
    }

    private class TestBackupRepository : LocalDataBackupRepository {
        var deleteCount = 0
        override suspend fun isRestoreAllowed() = false
        override suspend fun exportTo(openOutput: () -> OutputStream) = LocalDataExportResult(0, 0)
        override suspend fun restoreFrom(input: InputStream) = LocalDataRestoreResult(true, 0, 0)
        override suspend fun deleteAllLocalData() { deleteCount++ }
    }
}
