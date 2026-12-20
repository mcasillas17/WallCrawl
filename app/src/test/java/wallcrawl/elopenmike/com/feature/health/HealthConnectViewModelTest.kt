package wallcrawl.elopenmike.com.feature.health

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.health.FakeHealthConnectExportStore
import wallcrawl.elopenmike.com.core.health.FakeHealthConnectGateway
import wallcrawl.elopenmike.com.core.health.FakeHealthConnectPreferencesStore
import wallcrawl.elopenmike.com.core.health.HealthConnectSyncCoordinator
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class HealthConnectViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun deniedPermissionLeavesExportOffAndReportsNonBlockingMessage() = runTest {
        val gateway = FakeHealthConnectGateway(hasPermission = false)
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = false)
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { null }
        )
        val vm = HealthConnectViewModel(coordinator)
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

        vm.onPermissionResult(emptySet())
        advanceUntilIdle()

        assertThat(vm.uiState.value.status.exportEnabled).isFalse()
        assertThat(vm.uiState.value.message).isEqualTo(HealthConnectUiMessage.PermissionDenied)
        collector.cancel()
    }

    @Test
    fun disableAndDeleteAreDistinctUserActionsWithHonestRevocationFeedback() = runTest {
        val gateway = FakeHealthConnectGateway(hasPermission = true)
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val start = Instant.parse("2026-12-10T17:00:00Z").toEpochMilli()
        val session = WorkoutSession(
            id = "s-1",
            name = "Push",
            startedAtTimestamp = start,
            completedAtTimestamp = start + 1_800_000L,
            actualDurationMinutes = 30,
            status = SessionStatus.COMPLETED
        )
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { session },
            zoneId = { ZoneId.of("UTC") }
        )
        coordinator.exportCompletedSessionIfEnabled("s-1")

        val vm = HealthConnectViewModel(coordinator)
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        // Disabling keeps the exported record untouched.
        vm.disableExport()
        advanceUntilIdle()
        assertThat(vm.uiState.value.status.exportEnabled).isFalse()
        assertThat(vm.uiState.value.status.exportedCount).isEqualTo(1)
        assertThat(vm.uiState.value.message).isEqualTo(HealthConnectUiMessage.ExportDisabled)

        // Revoking permission makes explicit deletion fail honestly without erasing local IDs.
        gateway.hasPermission = false
        vm.requestDeleteExportedRecords()
        advanceUntilIdle()
        assertThat(vm.uiState.value.isConfirmingDeleteExternal).isTrue()
        vm.confirmDeleteExportedRecords()
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(HealthConnectUiMessage.DeletePermissionRevoked)
        assertThat(vm.uiState.value.status.exportedCount).isEqualTo(1)

        // Re-granting lets explicit deletion remove external records and clear local IDs.
        gateway.hasPermission = true
        vm.requestDeleteExportedRecords()
        vm.confirmDeleteExportedRecords()
        advanceUntilIdle()
        assertThat(vm.uiState.value.message).isEqualTo(HealthConnectUiMessage.DeleteSucceeded(1))
        assertThat(vm.uiState.value.status.exportedCount).isEqualTo(0)

        collector.cancel()
    }
}
