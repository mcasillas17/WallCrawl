package wallcrawl.elopenmike.com.feature.health

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.core.health.HealthConnectDeleteResult
import wallcrawl.elopenmike.com.core.health.HealthConnectExportError
import wallcrawl.elopenmike.com.core.health.HealthConnectStatusSummary
import wallcrawl.elopenmike.com.core.health.HealthConnectSyncCoordinator

sealed interface HealthConnectUiMessage {
    val isError: Boolean

    data object ExportEnabled : HealthConnectUiMessage {
        override val isError: Boolean get() = false
    }

    data object ExportDisabled : HealthConnectUiMessage {
        override val isError: Boolean get() = false
    }

    data object PermissionDenied : HealthConnectUiMessage {
        override val isError: Boolean get() = true
    }

    data class RetrySucceeded(val exportedCount: Int) : HealthConnectUiMessage {
        override val isError: Boolean get() = false
    }

    data object RetryFailed : HealthConnectUiMessage {
        override val isError: Boolean get() = true
    }

    data class DeleteSucceeded(val deletedCount: Int) : HealthConnectUiMessage {
        override val isError: Boolean get() = false
    }

    data object DeleteNothingToRemove : HealthConnectUiMessage {
        override val isError: Boolean get() = false
    }

    data object DeletePermissionRevoked : HealthConnectUiMessage {
        override val isError: Boolean get() = true
    }

    data object DeleteProviderUnavailable : HealthConnectUiMessage {
        override val isError: Boolean get() = true
    }

    data object DeleteFailed : HealthConnectUiMessage {
        override val isError: Boolean get() = true
    }
}

data class HealthConnectUiState(
    val status: HealthConnectStatusSummary = HealthConnectStatusSummary(),
    val isBusy: Boolean = false,
    val isConfirmingDeleteExternal: Boolean = false,
    val message: HealthConnectUiMessage? = null
)

class HealthConnectViewModel(
    private val coordinator: HealthConnectSyncCoordinator
) : ViewModel() {

    private data class ControlState(
        val isBusy: Boolean = false,
        val isConfirmingDeleteExternal: Boolean = false,
        val message: HealthConnectUiMessage? = null
    )

    private val controls = MutableStateFlow(ControlState())

    val requiredPermissions: Set<String> get() = coordinator.requiredPermissions

    val uiState: StateFlow<HealthConnectUiState> = combine(
        coordinator.observeStatus(),
        controls
    ) { status, control ->
        HealthConnectUiState(
            status = status,
            isBusy = control.isBusy,
            isConfirmingDeleteExternal = control.isConfirmingDeleteExternal,
            message = control.message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HealthConnectUiState()
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { coordinator.refreshStatus() }
        }
    }

    fun managePermissionsIntent(): Intent? = coordinator.managePermissionsIntent()

    fun disableExport() {
        if (controls.value.isBusy) return
        controls.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            try {
                coordinator.setExportEnabled(false)
                controls.update {
                    it.copy(isBusy = false, message = HealthConnectUiMessage.ExportDisabled)
                }
            } catch (error: CancellationException) {
                controls.update { it.copy(isBusy = false) }
                throw error
            } catch (_: Exception) {
                controls.update { it.copy(isBusy = false) }
            }
        }
    }

    fun enableExportWhenPermitted() {
        if (controls.value.isBusy) return
        controls.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            try {
                coordinator.setExportEnabled(true)
                controls.update {
                    it.copy(isBusy = false, message = HealthConnectUiMessage.ExportEnabled)
                }
            } catch (error: CancellationException) {
                controls.update { it.copy(isBusy = false) }
                throw error
            } catch (_: Exception) {
                controls.update { it.copy(isBusy = false) }
            }
        }
    }

    fun onPermissionResult(grantedPermissions: Set<String>) {
        val grantedAll = requiredPermissions.all { it in grantedPermissions }
        if (!grantedAll) {
            controls.update { it.copy(message = HealthConnectUiMessage.PermissionDenied) }
            refresh()
            return
        }
        enableExportWhenPermitted()
    }

    fun retryPendingExports() {
        if (controls.value.isBusy) return
        controls.update { it.copy(isBusy = true, message = null) }
        viewModelScope.launch {
            try {
                val exported = coordinator.retryPendingExports()
                controls.update {
                    it.copy(
                        isBusy = false,
                        message = if (exported > 0) {
                            HealthConnectUiMessage.RetrySucceeded(exported)
                        } else {
                            HealthConnectUiMessage.RetryFailed
                        }
                    )
                }
            } catch (error: CancellationException) {
                controls.update { it.copy(isBusy = false) }
                throw error
            } catch (_: Exception) {
                controls.update {
                    it.copy(isBusy = false, message = HealthConnectUiMessage.RetryFailed)
                }
            }
        }
    }

    fun requestDeleteExportedRecords() {
        if (controls.value.isBusy) return
        controls.update { it.copy(isConfirmingDeleteExternal = true, message = null) }
    }

    fun cancelDeleteExportedRecords() {
        controls.update { it.copy(isConfirmingDeleteExternal = false) }
    }

    fun confirmDeleteExportedRecords() {
        if (controls.value.isBusy) return
        controls.update {
            it.copy(isBusy = true, isConfirmingDeleteExternal = false, message = null)
        }
        viewModelScope.launch {
            try {
                val message = when (val result = coordinator.deleteAllExportedRecords()) {
                    is HealthConnectDeleteResult.Success ->
                        HealthConnectUiMessage.DeleteSucceeded(result.deletedCount)

                    HealthConnectDeleteResult.NothingToDelete ->
                        HealthConnectUiMessage.DeleteNothingToRemove

                    is HealthConnectDeleteResult.Failure -> when (result.error) {
                        HealthConnectExportError.PERMISSION_DENIED ->
                            HealthConnectUiMessage.DeletePermissionRevoked

                        HealthConnectExportError.PROVIDER_UNAVAILABLE ->
                            HealthConnectUiMessage.DeleteProviderUnavailable

                        else -> HealthConnectUiMessage.DeleteFailed
                    }
                }
                controls.update { it.copy(isBusy = false, message = message) }
            } catch (error: CancellationException) {
                controls.update { it.copy(isBusy = false) }
                throw error
            } catch (_: Exception) {
                controls.update {
                    it.copy(isBusy = false, message = HealthConnectUiMessage.DeleteFailed)
                }
            }
        }
    }

    companion object {
        fun provideFactory(
            coordinator: HealthConnectSyncCoordinator
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HealthConnectViewModel(coordinator) as T
            }
        }
    }
}
