package wallcrawl.elopenmike.com.core.health

import java.time.Instant
import java.time.ZoneOffset

enum class HealthConnectAvailability {
    AVAILABLE,
    PROVIDER_UPDATE_REQUIRED,
    NOT_SUPPORTED
}

enum class HealthConnectExportStatus {
    PENDING,
    EXPORTED,
    FAILED
}

enum class HealthConnectExportError {
    PROVIDER_UNAVAILABLE,
    PERMISSION_DENIED,
    INVALID_SESSION_TIMING,
    WRITE_FAILED,
    DELETE_FAILED
}

data class HealthConnectExportRecord(
    val sessionId: String,
    val clientRecordId: String,
    val clientRecordVersion: Long,
    val healthConnectRecordId: String?,
    val status: HealthConnectExportStatus,
    val lastAttemptAtTimestamp: Long?,
    val lastExportedAtTimestamp: Long?,
    val lastError: HealthConnectExportError?
)

data class HealthConnectExerciseSegment(
    val startTime: Instant,
    val endTime: Instant,
    val segmentType: Int,
    val repetitions: Int
)

data class HealthConnectExportPayload(
    val sessionId: String,
    val clientRecordId: String,
    val clientRecordVersion: Long,
    val startTime: Instant,
    val endTime: Instant,
    val startZoneOffset: ZoneOffset,
    val endZoneOffset: ZoneOffset,
    val exerciseType: Int,
    val title: String,
    val notes: String?,
    val segments: List<HealthConnectExerciseSegment>
)

sealed interface HealthConnectWriteResult {
    data class Success(val recordId: String?) : HealthConnectWriteResult
    data class Failure(val error: HealthConnectExportError) : HealthConnectWriteResult
}

sealed interface HealthConnectDeleteResult {
    data class Success(val deletedCount: Int) : HealthConnectDeleteResult
    data object NothingToDelete : HealthConnectDeleteResult
    data class Failure(val error: HealthConnectExportError) : HealthConnectDeleteResult
}

data class HealthConnectStatusSummary(
    val availability: HealthConnectAvailability = HealthConnectAvailability.NOT_SUPPORTED,
    val exportEnabled: Boolean = false,
    val hasWritePermission: Boolean = false,
    val exportedCount: Int = 0,
    val pendingOrFailedCount: Int = 0,
    val lastExportedAtTimestamp: Long? = null,
    val lastError: HealthConnectExportError? = null
) {
    val hasTrackedExternalRecords: Boolean get() = exportedCount > 0
}
