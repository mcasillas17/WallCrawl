package wallcrawl.elopenmike.com.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Device-local tracking row for one WallCrawl workout session exported to Health Connect.
 *
 * Deliberately excluded from portable local-data archives: Health Connect record IDs and
 * opt-in export state belong to this device's Health Connect store, not portable workout
 * history. Removed by Delete all local data after optional external cleanup.
 */
@Entity(
    tableName = "health_connect_exports",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["clientRecordId"], unique = true)]
)
data class HealthConnectExportEntity(
    @PrimaryKey
    val sessionId: String,
    val clientRecordId: String,
    val clientRecordVersion: Long,
    val healthConnectRecordId: String? = null,
    val status: String,
    val lastAttemptAtTimestamp: Long? = null,
    val lastExportedAtTimestamp: Long? = null,
    val lastErrorCode: String? = null
)
