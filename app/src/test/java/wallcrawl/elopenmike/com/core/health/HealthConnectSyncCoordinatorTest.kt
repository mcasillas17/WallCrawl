package wallcrawl.elopenmike.com.core.health

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.WorkoutSession

class HealthConnectSyncCoordinatorTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun disabledByDefault_completedWorkoutWritesNothing() = runTest {
        val gateway = FakeHealthConnectGateway()
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = false)
        val session = completedSession("s-1")
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { session },
            nowMillis = { 10_000L },
            zoneId = { utc }
        )

        val result = coordinator.exportCompletedSessionIfEnabled("s-1")
        assertThat(result).isNull()
        assertThat(gateway.writtenPayloads).isEmpty()
        assertThat(store.snapshot()).isEmpty()
    }

    @Test
    fun leastPrivilege_requiresOnlyWriteExercisePermission() {
        val gateway = FakeHealthConnectGateway()
        assertThat(gateway.requiredPermissions).containsExactly(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        )
        assertThat(gateway.requiredPermissions).doesNotContain(
            HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        )
    }

    @Test
    fun exportIsIdempotent_secondCallNeverDuplicatesExternalRecord() = runTest {
        val gateway = FakeHealthConnectGateway()
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val session = completedSession("s-1")
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { session },
            nowMillis = { 20_000L },
            zoneId = { utc }
        )

        val first = coordinator.exportCompletedSessionIfEnabled("s-1")
        val second = coordinator.exportCompletedSessionIfEnabled("s-1")

        assertThat(first).isInstanceOf(HealthConnectWriteResult.Success::class.java)
        assertThat(second).isInstanceOf(HealthConnectWriteResult.Success::class.java)
        assertThat(gateway.writtenPayloads).hasSize(1)
        assertThat(store.getBySessionId("s-1")?.status).isEqualTo(HealthConnectExportStatus.EXPORTED)
        assertThat(store.getBySessionId("s-1")?.clientRecordId).isEqualTo("wallcrawl-session-s-1")
    }

    @Test
    fun failedExportPersistsRetryStateAndRetriesWithSameClientRecordId() = runTest {
        val gateway = FakeHealthConnectGateway(hasPermission = false)
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val session = completedSession("s-retry")
        var clock = 100_000L
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { session },
            nowMillis = { clock },
            zoneId = { utc }
        )

        val failed = coordinator.exportCompletedSessionIfEnabled("s-retry")
        assertThat(failed).isEqualTo(HealthConnectWriteResult.Failure(HealthConnectExportError.PERMISSION_DENIED))
        val failedRow = store.getBySessionId("s-retry")!!
        assertThat(failedRow.status).isEqualTo(HealthConnectExportStatus.FAILED)
        assertThat(failedRow.lastError).isEqualTo(HealthConnectExportError.PERMISSION_DENIED)
        assertThat(failedRow.clientRecordId).isEqualTo("wallcrawl-session-s-retry")

        val statusBeforeRetry = coordinator.observeStatus().first()
        assertThat(statusBeforeRetry.pendingOrFailedCount).isEqualTo(1)
        assertThat(statusBeforeRetry.exportedCount).isEqualTo(0)

        // User re-grants permission and retries.
        gateway.hasPermission = true
        clock = 200_000L
        val retried = coordinator.retryPendingExports()
        assertThat(retried).isEqualTo(1)
        assertThat(gateway.writtenPayloads).hasSize(1)
        assertThat(gateway.writtenPayloads.single().clientRecordId).isEqualTo("wallcrawl-session-s-retry")
        val exportedRow = store.getBySessionId("s-retry")!!
        assertThat(exportedRow.status).isEqualTo(HealthConnectExportStatus.EXPORTED)
        assertThat(exportedRow.lastError).isNull()
        assertThat(exportedRow.lastExportedAtTimestamp).isEqualTo(200_000L)
    }

    @Test
    fun disablingExportStopsFutureWritesWithoutDeletingExternalRecordsOrLocalIds() = runTest {
        val gateway = FakeHealthConnectGateway()
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val sessions = mapOf("s-1" to completedSession("s-1"), "s-2" to completedSession("s-2"))
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { sessions[it] },
            nowMillis = { 50_000L },
            zoneId = { utc }
        )

        coordinator.exportCompletedSessionIfEnabled("s-1")
        assertThat(store.countTrackedExternalRecords()).isEqualTo(1)

        // Disabling must NOT delete external records or clear local IDs.
        coordinator.setExportEnabled(false)
        assertThat(gateway.deletedClientRecordIds).isEmpty()
        assertThat(store.countTrackedExternalRecords()).isEqualTo(1)

        // Future completed workout must NOT be written.
        val futureResult = coordinator.exportCompletedSessionIfEnabled("s-2")
        assertThat(futureResult).isNull()
        assertThat(gateway.writtenPayloads).hasSize(1)
    }

    @Test
    fun explicitDeleteRemovesExternalRecordsBeforeClearingLocalIds() = runTest {
        val gateway = FakeHealthConnectGateway()
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val sessions = mapOf("s-1" to completedSession("s-1"), "s-2" to completedSession("s-2"))
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { sessions[it] },
            nowMillis = { 60_000L },
            zoneId = { utc }
        )

        coordinator.exportCompletedSessionIfEnabled("s-1")
        coordinator.exportCompletedSessionIfEnabled("s-2")
        assertThat(store.countTrackedExternalRecords()).isEqualTo(2)

        val deleteResult = coordinator.deleteAllExportedRecords()
        assertThat(deleteResult).isEqualTo(HealthConnectDeleteResult.Success(deletedCount = 2))
        assertThat(gateway.deletedClientRecordIds).containsExactly(
            "wallcrawl-session-s-1",
            "wallcrawl-session-s-2"
        )
        assertThat(store.countTrackedExternalRecords()).isEqualTo(0)
        assertThat(store.snapshot()).isEmpty()
    }

    @Test
    fun revokedPermissionDuringDeletePreservesLocalExportIdsSoUserCanRetryLater() = runTest {
        val gateway = FakeHealthConnectGateway()
        val store = FakeHealthConnectExportStore()
        val prefs = FakeHealthConnectPreferencesStore(enabled = true)
        val session = completedSession("s-1")
        val coordinator = HealthConnectSyncCoordinator(
            gateway = gateway,
            exportStore = store,
            preferencesStore = prefs,
            loadSession = { session },
            nowMillis = { 70_000L },
            zoneId = { utc }
        )

        coordinator.exportCompletedSessionIfEnabled("s-1")
        assertThat(store.countTrackedExternalRecords()).isEqualTo(1)

        // Revoke permission before user requests external deletion.
        gateway.hasPermission = false
        val failedDelete = coordinator.deleteAllExportedRecords()
        assertThat(failedDelete).isEqualTo(
            HealthConnectDeleteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        )
        // Local IDs MUST remain intact so cleanup can still be retried once re-granted.
        assertThat(store.countTrackedExternalRecords()).isEqualTo(1)
        assertThat(store.getBySessionId("s-1")?.clientRecordId).isEqualTo("wallcrawl-session-s-1")

        // Re-grant and retry delete succeeds and then clears local IDs.
        gateway.hasPermission = true
        val succeededDelete = coordinator.deleteAllExportedRecords()
        assertThat(succeededDelete).isEqualTo(HealthConnectDeleteResult.Success(deletedCount = 1))
        assertThat(store.countTrackedExternalRecords()).isEqualTo(0)
    }

    private fun completedSession(id: String): WorkoutSession {
        val start = Instant.parse("2026-12-10T17:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-10T17:35:00Z").toEpochMilli()
        return WorkoutSession(
            id = id,
            name = "Strength Day",
            startedAtTimestamp = start,
            completedAtTimestamp = end,
            actualDurationMinutes = 35,
            status = SessionStatus.COMPLETED
        )
    }
}

internal class FakeHealthConnectGateway(
    var currentAvailability: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE,
    var hasPermission: Boolean = true,
    var nextWriteError: HealthConnectExportError? = null,
    var nextDeleteError: HealthConnectExportError? = null
) : HealthConnectGateway {

    val writtenPayloads = mutableListOf<HealthConnectExportPayload>()
    val deletedRecordIds = mutableListOf<String>()
    val deletedClientRecordIds = mutableListOf<String>()

    override val requiredPermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class)
    )

    override fun availability(): HealthConnectAvailability = currentAvailability

    override suspend fun hasWritePermission(): Boolean =
        currentAvailability == HealthConnectAvailability.AVAILABLE && hasPermission

    override suspend fun upsertExerciseSession(
        payload: HealthConnectExportPayload
    ): HealthConnectWriteResult {
        if (currentAvailability != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectWriteResult.Failure(HealthConnectExportError.PROVIDER_UNAVAILABLE)
        }
        if (!hasPermission) {
            return HealthConnectWriteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        }
        nextWriteError?.let { return HealthConnectWriteResult.Failure(it) }
        writtenPayloads += payload
        return HealthConnectWriteResult.Success(recordId = "hc-${payload.sessionId}")
    }

    override suspend fun deleteExerciseSessions(
        recordIds: List<String>,
        clientRecordIds: List<String>
    ): HealthConnectDeleteResult {
        if (recordIds.isEmpty() && clientRecordIds.isEmpty()) {
            return HealthConnectDeleteResult.NothingToDelete
        }
        if (currentAvailability != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectDeleteResult.Failure(HealthConnectExportError.PROVIDER_UNAVAILABLE)
        }
        if (!hasPermission) {
            return HealthConnectDeleteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        }
        nextDeleteError?.let { return HealthConnectDeleteResult.Failure(it) }
        deletedRecordIds += recordIds
        deletedClientRecordIds += clientRecordIds
        return HealthConnectDeleteResult.Success(maxOf(recordIds.size, clientRecordIds.size))
    }
}

internal class FakeHealthConnectPreferencesStore(
    enabled: Boolean = false
) : HealthConnectPreferencesStore {
    private val state = MutableStateFlow(enabled)
    override val exportEnabled: Flow<Boolean> = state
    override suspend fun isExportEnabled(): Boolean = state.value
    override suspend fun setExportEnabled(enabled: Boolean) { state.value = enabled }
    override suspend fun clear() { state.value = false }
}

internal class FakeHealthConnectExportStore : HealthConnectExportStore {
    private val rows = MutableStateFlow<Map<String, HealthConnectExportRecord>>(emptyMap())

    fun snapshot(): List<HealthConnectExportRecord> = rows.value.values.toList()

    override fun observeAll(): Flow<List<HealthConnectExportRecord>> =
        rows.map { it.values.toList() }

    override suspend fun getBySessionId(sessionId: String): HealthConnectExportRecord? =
        rows.value[sessionId]

    override suspend fun getTrackedExternalRecords(): List<HealthConnectExportRecord> =
        rows.value.values.filter {
            it.status == HealthConnectExportStatus.EXPORTED || it.healthConnectRecordId != null
        }

    override suspend fun countTrackedExternalRecords(): Int = getTrackedExternalRecords().size

    override suspend fun getRetryableExports(): List<HealthConnectExportRecord> =
        rows.value.values.filter { it.status != HealthConnectExportStatus.EXPORTED }

    override suspend fun upsert(record: HealthConnectExportRecord) {
        rows.value = rows.value + (record.sessionId to record)
    }

    override suspend fun deleteBySessionIds(sessionIds: List<String>) {
        rows.value = rows.value - sessionIds.toSet()
    }

    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }
}
