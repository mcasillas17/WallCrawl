package wallcrawl.elopenmike.com.core.health

import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import wallcrawl.elopenmike.com.core.model.WorkoutSession

/**
 * Coordinates opt-in Health Connect exports, idempotent retries, and explicit external deletion.
 *
 * Privacy and ownership guarantees (ROADMAP.md Open Decision #8 & Package 22):
 * - Room stays authoritative; WallCrawl never reads or imports external Health Connect records.
 * - Export runs strictly opt-in and uses deterministic `clientRecordId` values so retries never
 *   create duplicates.
 * - Provider absence, permission denial/revocation, or write failures are captured as visible
 *   retry state and never throw out to block or roll back a completed local workout.
 * - Disabling export stops future writes without silently deleting external records or local IDs.
 * - Deleting exported records removes them from Health Connect BEFORE clearing local export IDs;
 *   if revoked permission or an error blocks external deletion, local IDs are preserved so the
 *   user can re-grant permission and retry.
 */
class HealthConnectSyncCoordinator(
    private val gateway: HealthConnectGateway,
    private val exportStore: HealthConnectExportStore,
    private val preferencesStore: HealthConnectPreferencesStore,
    private val loadSession: suspend (String) -> WorkoutSession?,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault
) {
    private val syncGate = Mutex()
    private val gatewaySnapshot = MutableStateFlow(
        GatewayState(
            availability = gateway.availability(),
            hasWritePermission = false
        )
    )

    val requiredPermissions: Set<String> get() = gateway.requiredPermissions

    fun observeStatus(): Flow<HealthConnectStatusSummary> = combine(
        preferencesStore.exportEnabled,
        exportStore.observeAll(),
        gatewaySnapshot
    ) { enabled, records, gw ->
        val exported = records.filter { it.status == HealthConnectExportStatus.EXPORTED }
        val pendingOrFailed = records.filter { it.status != HealthConnectExportStatus.EXPORTED }
        val latestError = pendingOrFailed
            .sortedByDescending { it.lastAttemptAtTimestamp ?: Long.MIN_VALUE }
            .firstNotNullOfOrNull { it.lastError }
        HealthConnectStatusSummary(
            availability = gw.availability,
            exportEnabled = enabled,
            hasWritePermission = gw.hasWritePermission,
            exportedCount = exported.size,
            pendingOrFailedCount = pendingOrFailed.size,
            lastExportedAtTimestamp = exported.mapNotNull { it.lastExportedAtTimestamp }.maxOrNull(),
            lastError = latestError
        )
    }

    suspend fun refreshStatus(): HealthConnectStatusSummary {
        val availability = gateway.availability()
        val hasPermission = if (availability == HealthConnectAvailability.AVAILABLE) {
            gateway.hasWritePermission()
        } else {
            false
        }
        gatewaySnapshot.value = GatewayState(availability, hasPermission)
        return HealthConnectStatusSummary(
            availability = availability,
            exportEnabled = preferencesStore.isExportEnabled(),
            hasWritePermission = hasPermission,
            exportedCount = exportStore.countTrackedExternalRecords()
        )
    }

    /**
     * Enables or disables future exports.
     *
     * Disabling ONLY stops future writes; it never deletes external Health Connect records or
     * clears local tracking IDs.
     */
    suspend fun setExportEnabled(enabled: Boolean) {
        syncGate.withLock {
            preferencesStore.setExportEnabled(enabled)
        }
        refreshStatus()
    }

    /**
     * Attempts an idempotent export of [sessionId] when opt-in export is enabled.
     *
     * Never throws for provider, permission, or transport errors so local workout completion
     * remains unaffected.
     */
    suspend fun exportCompletedSessionIfEnabled(sessionId: String): HealthConnectWriteResult? {
        if (!preferencesStore.isExportEnabled()) return null
        return exportSessionInternal(sessionId)
    }

    /**
     * Retries every pending or failed export record idempotently using its stored clientRecordId.
     * Returns the count of records successfully exported during this retry pass.
     */
    suspend fun retryPendingExports(): Int {
        if (!preferencesStore.isExportEnabled()) return 0
        val retryable = exportStore.getRetryableExports()
        var succeeded = 0
        for (record in retryable) {
            val result = exportSessionInternal(record.sessionId)
            if (result is HealthConnectWriteResult.Success) {
                succeeded++
            }
        }
        refreshStatus()
        return succeeded
    }

    /**
     * Explicitly deletes all WallCrawl-exported records from Health Connect BEFORE clearing their
     * local export IDs.
     *
     * If Health Connect is unavailable, permission was revoked, or deletion fails, local export
     * IDs remain intact and the failure is returned honestly.
     */
    suspend fun deleteAllExportedRecords(): HealthConnectDeleteResult {
        val result = syncGate.withLock {
            val tracked = exportStore.getTrackedExternalRecords()
            if (tracked.isEmpty()) {
                return@withLock HealthConnectDeleteResult.NothingToDelete
            }
            val recordIds = tracked.mapNotNull { it.healthConnectRecordId }
            val clientRecordIds = tracked.map { it.clientRecordId }
            val deleteResult = gateway.deleteExerciseSessions(
                recordIds = recordIds,
                clientRecordIds = clientRecordIds
            )
            if (deleteResult is HealthConnectDeleteResult.Success) {
                exportStore.deleteBySessionIds(tracked.map { it.sessionId })
            }
            deleteResult
        }
        refreshStatus()
        return result
    }

    suspend fun countTrackedExternalRecords(): Int = exportStore.countTrackedExternalRecords()

    /**
     * Resets the device-local opt-in toggle after local data deletion.
     *
     * Does NOT touch external Health Connect records: any external deletion must happen
     * explicitly beforehand via [deleteAllExportedRecords].
     */
    suspend fun clearLocalPreference() {
        syncGate.withLock {
            preferencesStore.clear()
        }
        refreshStatus()
    }

    fun managePermissionsIntent() = gateway.managePermissionsIntent()

    private suspend fun exportSessionInternal(sessionId: String): HealthConnectWriteResult {
        val result = syncGate.withLock {
            val existing = exportStore.getBySessionId(sessionId)
            if (existing?.status == HealthConnectExportStatus.EXPORTED) {
                return@withLock HealthConnectWriteResult.Success(existing.healthConnectRecordId)
            }
            val session = try {
                loadSession(sessionId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            } ?: return@withLock HealthConnectWriteResult.Failure(
                HealthConnectExportError.INVALID_SESSION_TIMING
            )

            val attemptTime = nowMillis()
            val clientRecordId = existing?.clientRecordId
                ?: HealthConnectSessionMapper.clientRecordId(session.id)
            val version = existing?.clientRecordVersion ?: 1L

            val payload = HealthConnectSessionMapper.map(
                session = session,
                zoneId = zoneId(),
                clientRecordVersion = version
            )
            if (payload == null) {
                exportStore.upsert(
                    HealthConnectExportRecord(
                        sessionId = session.id,
                        clientRecordId = clientRecordId,
                        clientRecordVersion = version,
                        healthConnectRecordId = existing?.healthConnectRecordId,
                        status = HealthConnectExportStatus.FAILED,
                        lastAttemptAtTimestamp = attemptTime,
                        lastExportedAtTimestamp = existing?.lastExportedAtTimestamp,
                        lastError = HealthConnectExportError.INVALID_SESSION_TIMING
                    )
                )
                return@withLock HealthConnectWriteResult.Failure(
                    HealthConnectExportError.INVALID_SESSION_TIMING
                )
            }

            exportStore.upsert(
                HealthConnectExportRecord(
                    sessionId = session.id,
                    clientRecordId = clientRecordId,
                    clientRecordVersion = version,
                    healthConnectRecordId = existing?.healthConnectRecordId,
                    status = HealthConnectExportStatus.PENDING,
                    lastAttemptAtTimestamp = attemptTime,
                    lastExportedAtTimestamp = existing?.lastExportedAtTimestamp,
                    lastError = null
                )
            )

            when (val writeResult = gateway.upsertExerciseSession(payload)) {
                is HealthConnectWriteResult.Success -> {
                    exportStore.upsert(
                        HealthConnectExportRecord(
                            sessionId = session.id,
                            clientRecordId = clientRecordId,
                            clientRecordVersion = version,
                            healthConnectRecordId = writeResult.recordId ?: existing?.healthConnectRecordId,
                            status = HealthConnectExportStatus.EXPORTED,
                            lastAttemptAtTimestamp = attemptTime,
                            lastExportedAtTimestamp = attemptTime,
                            lastError = null
                        )
                    )
                    writeResult
                }

                is HealthConnectWriteResult.Failure -> {
                    exportStore.upsert(
                        HealthConnectExportRecord(
                            sessionId = session.id,
                            clientRecordId = clientRecordId,
                            clientRecordVersion = version,
                            healthConnectRecordId = existing?.healthConnectRecordId,
                            status = HealthConnectExportStatus.FAILED,
                            lastAttemptAtTimestamp = attemptTime,
                            lastExportedAtTimestamp = existing?.lastExportedAtTimestamp,
                            lastError = writeResult.error
                        )
                    )
                    writeResult
                }
            }
        }
        refreshStatus()
        return result
    }

    private data class GatewayState(
        val availability: HealthConnectAvailability,
        val hasWritePermission: Boolean
    )
}
