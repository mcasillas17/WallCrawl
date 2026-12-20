package wallcrawl.elopenmike.com.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import wallcrawl.elopenmike.com.core.database.entity.HealthConnectExportEntity

@Dao
interface HealthConnectExportDao {
    @Query("SELECT * FROM health_connect_exports ORDER BY lastAttemptAtTimestamp DESC, sessionId ASC")
    fun observeAll(): Flow<List<HealthConnectExportEntity>>

    @Query("SELECT * FROM health_connect_exports ORDER BY lastAttemptAtTimestamp DESC, sessionId ASC")
    suspend fun getAll(): List<HealthConnectExportEntity>

    @Query("SELECT * FROM health_connect_exports WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getBySessionId(sessionId: String): HealthConnectExportEntity?

    @Query(
        "SELECT * FROM health_connect_exports " +
            "WHERE status = 'EXPORTED' OR healthConnectRecordId IS NOT NULL " +
            "ORDER BY sessionId ASC"
    )
    suspend fun getTrackedExternalRecords(): List<HealthConnectExportEntity>

    @Query(
        "SELECT COUNT(*) FROM health_connect_exports " +
            "WHERE status = 'EXPORTED' OR healthConnectRecordId IS NOT NULL"
    )
    suspend fun countTrackedExternalRecords(): Int

    @Query(
        "SELECT * FROM health_connect_exports " +
            "WHERE status != 'EXPORTED' " +
            "ORDER BY lastAttemptAtTimestamp ASC, sessionId ASC"
    )
    suspend fun getRetryableExports(): List<HealthConnectExportEntity>

    @Upsert
    suspend fun upsert(entity: HealthConnectExportEntity)

    @Query("DELETE FROM health_connect_exports WHERE sessionId IN (:sessionIds)")
    suspend fun deleteBySessionIds(sessionIds: List<String>)

    @Query("DELETE FROM health_connect_exports")
    suspend fun deleteAll()
}
