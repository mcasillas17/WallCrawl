package wallcrawl.elopenmike.com.core.health

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import wallcrawl.elopenmike.com.core.database.dao.HealthConnectExportDao
import wallcrawl.elopenmike.com.core.database.entity.HealthConnectExportEntity

interface HealthConnectExportStore {
    fun observeAll(): Flow<List<HealthConnectExportRecord>>
    suspend fun getBySessionId(sessionId: String): HealthConnectExportRecord?
    suspend fun getTrackedExternalRecords(): List<HealthConnectExportRecord>
    suspend fun countTrackedExternalRecords(): Int
    suspend fun getRetryableExports(): List<HealthConnectExportRecord>
    suspend fun upsert(record: HealthConnectExportRecord)
    suspend fun deleteBySessionIds(sessionIds: List<String>)
    suspend fun deleteAll()
}

class RoomHealthConnectExportStore(
    private val dao: HealthConnectExportDao
) : HealthConnectExportStore {

    override fun observeAll(): Flow<List<HealthConnectExportRecord>> =
        dao.observeAll().map { rows -> rows.map(HealthConnectExportEntity::toModel) }

    override suspend fun getBySessionId(sessionId: String): HealthConnectExportRecord? =
        dao.getBySessionId(sessionId)?.toModel()

    override suspend fun getTrackedExternalRecords(): List<HealthConnectExportRecord> =
        dao.getTrackedExternalRecords().map(HealthConnectExportEntity::toModel)

    override suspend fun countTrackedExternalRecords(): Int =
        dao.countTrackedExternalRecords()

    override suspend fun getRetryableExports(): List<HealthConnectExportRecord> =
        dao.getRetryableExports().map(HealthConnectExportEntity::toModel)

    override suspend fun upsert(record: HealthConnectExportRecord) {
        dao.upsert(record.toEntity())
    }

    override suspend fun deleteBySessionIds(sessionIds: List<String>) {
        if (sessionIds.isEmpty()) return
        sessionIds.chunked(500).forEach { chunk -> dao.deleteBySessionIds(chunk) }
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}

private fun HealthConnectExportEntity.toModel(): HealthConnectExportRecord =
    HealthConnectExportRecord(
        sessionId = sessionId,
        clientRecordId = clientRecordId,
        clientRecordVersion = clientRecordVersion,
        healthConnectRecordId = healthConnectRecordId,
        status = HealthConnectExportStatus.entries.firstOrNull { it.name == status }
            ?: HealthConnectExportStatus.FAILED,
        lastAttemptAtTimestamp = lastAttemptAtTimestamp,
        lastExportedAtTimestamp = lastExportedAtTimestamp,
        lastError = lastErrorCode?.let { code ->
            HealthConnectExportError.entries.firstOrNull { it.name == code }
        }
    )

private fun HealthConnectExportRecord.toEntity(): HealthConnectExportEntity =
    HealthConnectExportEntity(
        sessionId = sessionId,
        clientRecordId = clientRecordId,
        clientRecordVersion = clientRecordVersion,
        healthConnectRecordId = healthConnectRecordId,
        status = status.name,
        lastAttemptAtTimestamp = lastAttemptAtTimestamp,
        lastExportedAtTimestamp = lastExportedAtTimestamp,
        lastErrorCode = lastError?.name
    )
