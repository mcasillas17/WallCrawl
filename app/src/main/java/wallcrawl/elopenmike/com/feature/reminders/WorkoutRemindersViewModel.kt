package wallcrawl.elopenmike.com.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.DayOfWeek
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderCoordinator
import wallcrawl.elopenmike.com.core.reminders.WorkoutReminderSchedule

data class WorkoutRemindersUiState(
    val schedule: WorkoutReminderSchedule = WorkoutReminderSchedule(),
    val notificationsAllowed: Boolean = true,
    val permissionDeniedNotice: Boolean = false
)

class WorkoutRemindersViewModel(
    private val coordinator: WorkoutReminderCoordinator
) : ViewModel() {

    private data class PermissionState(
        val notificationsAllowed: Boolean,
        val permissionDeniedNotice: Boolean = false
    )

    private val permissionState = MutableStateFlow(
        PermissionState(notificationsAllowed = coordinator.areNotificationsAllowed())
    )

    val uiState: StateFlow<WorkoutRemindersUiState> = combine(
        coordinator.schedule,
        permissionState
    ) { schedule, permission ->
        WorkoutRemindersUiState(
            schedule = schedule,
            notificationsAllowed = permission.notificationsAllowed,
            permissionDeniedNotice = permission.permissionDeniedNotice
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutRemindersUiState(
            notificationsAllowed = coordinator.areNotificationsAllowed()
        )
    )

    fun refreshPermissionState() {
        val allowed = coordinator.areNotificationsAllowed()
        permissionState.update { current ->
            current.copy(
                notificationsAllowed = allowed,
                permissionDeniedNotice = if (allowed) false else current.permissionDeniedNotice
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            coordinator.setEnabled(enabled)
            if (!enabled) {
                permissionState.update { it.copy(permissionDeniedNotice = false) }
            }
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        val allowed = granted && coordinator.areNotificationsAllowed()
        permissionState.update {
            it.copy(
                notificationsAllowed = allowed,
                permissionDeniedNotice = !allowed
            )
        }
        viewModelScope.launch {
            coordinator.setEnabled(allowed)
        }
    }

    fun toggleDay(day: DayOfWeek) {
        viewModelScope.launch {
            coordinator.toggleDay(day)
        }
    }

    fun setTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            coordinator.setTime(hour, minute)
        }
    }

    companion object {
        fun provideFactory(
            coordinator: WorkoutReminderCoordinator
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WorkoutRemindersViewModel(coordinator) as T
            }
        }
    }
}
