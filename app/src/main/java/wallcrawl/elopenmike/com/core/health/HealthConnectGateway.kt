package wallcrawl.elopenmike.com.core.health

import android.content.Context
import android.content.Intent
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import kotlinx.coroutines.CancellationException

/**
 * Abstraction over Android's Health Connect SDK so export policy, idempotency, retry, and
 * deletion flows are completely unit-testable on the JVM without a device or provider installed.
 */
interface HealthConnectGateway {
    val requiredPermissions: Set<String>
    fun availability(): HealthConnectAvailability
    suspend fun hasWritePermission(): Boolean
    suspend fun upsertExerciseSession(payload: HealthConnectExportPayload): HealthConnectWriteResult
    suspend fun deleteExerciseSessions(
        recordIds: List<String>,
        clientRecordIds: List<String>
    ): HealthConnectDeleteResult
    fun managePermissionsIntent(): Intent? = null
}

class AndroidHealthConnectGateway(
    private val context: Context
) : HealthConnectGateway {

    override val requiredPermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class)
    )

    override fun availability(): HealthConnectAvailability {
        val status = runCatching { HealthConnectClient.getSdkStatus(context) }
            .getOrElse { return HealthConnectAvailability.NOT_SUPPORTED }
        return when (status) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED
            else -> HealthConnectAvailability.NOT_SUPPORTED
        }
    }

    override suspend fun hasWritePermission(): Boolean {
        if (availability() != HealthConnectAvailability.AVAILABLE) return false
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            requiredPermissions.all { it in granted }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun upsertExerciseSession(
        payload: HealthConnectExportPayload
    ): HealthConnectWriteResult {
        if (availability() != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectWriteResult.Failure(HealthConnectExportError.PROVIDER_UNAVAILABLE)
        }
        if (!hasWritePermission()) {
            return HealthConnectWriteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        }
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val record = HealthConnectSessionMapper.toHealthConnectRecord(payload)
            val response = client.insertRecords(listOf(record))
            HealthConnectWriteResult.Success(recordId = response.recordIdsList.firstOrNull())
        } catch (error: CancellationException) {
            throw error
        } catch (_: SecurityException) {
            HealthConnectWriteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        } catch (_: IllegalArgumentException) {
            HealthConnectWriteResult.Failure(HealthConnectExportError.INVALID_SESSION_TIMING)
        } catch (_: Exception) {
            HealthConnectWriteResult.Failure(HealthConnectExportError.WRITE_FAILED)
        }
    }

    override suspend fun deleteExerciseSessions(
        recordIds: List<String>,
        clientRecordIds: List<String>
    ): HealthConnectDeleteResult {
        val uniqueRecordIds = recordIds.filter { it.isNotBlank() }.distinct()
        val uniqueClientIds = clientRecordIds.filter { it.isNotBlank() }.distinct()
        if (uniqueRecordIds.isEmpty() && uniqueClientIds.isEmpty()) {
            return HealthConnectDeleteResult.NothingToDelete
        }
        if (availability() != HealthConnectAvailability.AVAILABLE) {
            return HealthConnectDeleteResult.Failure(HealthConnectExportError.PROVIDER_UNAVAILABLE)
        }
        if (!hasWritePermission()) {
            return HealthConnectDeleteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        }
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            client.deleteRecords(
                recordType = ExerciseSessionRecord::class,
                recordIdsList = uniqueRecordIds,
                clientRecordIdsList = uniqueClientIds
            )
            HealthConnectDeleteResult.Success(
                deletedCount = maxOf(uniqueRecordIds.size, uniqueClientIds.size)
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: SecurityException) {
            HealthConnectDeleteResult.Failure(HealthConnectExportError.PERMISSION_DENIED)
        } catch (_: Exception) {
            HealthConnectDeleteResult.Failure(HealthConnectExportError.DELETE_FAILED)
        }
    }

    override fun managePermissionsIntent(): Intent {
        return Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
    }
}
