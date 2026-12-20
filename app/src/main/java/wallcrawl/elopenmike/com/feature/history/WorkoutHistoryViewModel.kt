package wallcrawl.elopenmike.com.feature.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryDetail
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.model.RoutineBuilder
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutHistoryEntry
import wallcrawl.elopenmike.com.feature.workout.SaveRoutineState

sealed interface WorkoutHistoryDetailUiState {
    data object Loading : WorkoutHistoryDetailUiState
    data class Loaded(val detail: WorkoutHistoryDetail, val reasons: HistoryReasons?) : WorkoutHistoryDetailUiState
    data object Missing : WorkoutHistoryDetailUiState
    data class Unsupported(val session: WorkoutSession) : WorkoutHistoryDetailUiState
    data object ReadError : WorkoutHistoryDetailUiState
}

sealed interface WorkoutHistoryListUiState {
    data object Loading : WorkoutHistoryListUiState
    data class Loaded(
        val page: Int,
        val sessions: List<WorkoutHistoryEntry>,
        val hasOlder: Boolean,
        val isLoadingOlder: Boolean = false
    ) : WorkoutHistoryListUiState
    data class ReadError(val page: Int) : WorkoutHistoryListUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutHistoryDetailViewModel(
    sessionId: String,
    repository: WorkoutHistoryRepository,
    private val templateRepository: WorkoutTemplateRepository? = null,
    private val nowTimestamp: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private val retries = MutableStateFlow(0L)
    private val saveRoutineFlow = MutableStateFlow<SaveRoutineState>(SaveRoutineState.Idle)
    val saveRoutineState: StateFlow<SaveRoutineState> = saveRoutineFlow.asStateFlow()

    val uiState = retries.flatMapLatest {
        flow { emitAll(repository.observeDetail(sessionId)) }
            .map<WorkoutHistoryDetail?, WorkoutHistoryDetailUiState> { detail ->
                when {
                    detail == null -> WorkoutHistoryDetailUiState.Missing
                    detail.session.status != SessionStatus.COMPLETED ->
                        WorkoutHistoryDetailUiState.Unsupported(detail.session)
                    else -> {
                        requireNotNull(detail.summary) { "Completed history requires its coherent summary." }
                        WorkoutHistoryDetailUiState.Loaded(detail, detail.recommendation?.let(::decodeHistoryReasons))
                    }
                }
            }
            .onStart { emit(WorkoutHistoryDetailUiState.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(WorkoutHistoryDetailUiState.ReadError)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), WorkoutHistoryDetailUiState.Loading)

    fun retry() { retries.update { it + 1 } }

    /** Saves a new template from this immutable completed workout without modifying history. */
    fun saveAsRoutine(fallbackName: String) {
        val repository = templateRepository ?: return
        if (saveRoutineFlow.value is SaveRoutineState.Saving || saveRoutineFlow.value is SaveRoutineState.Saved) return
        val session = (uiState.value as? WorkoutHistoryDetailUiState.Loaded)?.detail?.session ?: return
        saveRoutineFlow.value = SaveRoutineState.Saving
        viewModelScope.launch {
            try {
                val template = try {
                    RoutineBuilder.fromWorkoutSession(
                        session = session,
                        fallbackName = fallbackName,
                        nowTimestamp = nowTimestamp()
                    )
                } catch (_: IllegalArgumentException) {
                    saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error_no_exercises)
                    return@launch
                }
                repository.saveTemplate(template, mustExist = false)
                saveRoutineFlow.value = SaveRoutineState.Saved(template.id)
            } catch (error: CancellationException) {
                throw error
            } catch (_: IllegalArgumentException) {
                saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error_catalog)
            } catch (_: Exception) {
                saveRoutineFlow.value = SaveRoutineState.Failed(R.string.routine_save_error)
            }
        }
    }

    companion object {
        fun provideFactory(
            sessionId: String,
            repository: WorkoutHistoryRepository,
            templateRepository: WorkoutTemplateRepository? = null
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkoutHistoryDetailViewModel(sessionId, repository, templateRepository)
                }
            }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutHistoryListViewModel(
    repository: WorkoutHistoryRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    init {
        if ((savedStateHandle.get<Int>(PAGE_KEY) ?: 0) < 0) savedStateHandle[PAGE_KEY] = 0
    }
    private val page = savedStateHandle.getStateFlow(PAGE_KEY, 0)
    private val retries = MutableStateFlow(0L)
    val uiState = retries.flatMapLatest {
        var lastLoaded: WorkoutHistoryListUiState.Loaded? = null
        page.flatMapLatest { maxPage ->
            val pageFlows = (0..maxPage).map { index ->
                flow { emitAll(repository.observeHistory(index)) }
            }
            combine(pageFlows) { pages ->
                val combined = pages.flatMap { it.sessions }.distinctBy { it.id }
                val hasOlder = pages.lastOrNull()?.hasOlder == true
                WorkoutHistoryListUiState.Loaded(
                    page = maxPage,
                    sessions = combined,
                    hasOlder = hasOlder,
                    isLoadingOlder = false
                ).also { lastLoaded = it }
            }
                .map<WorkoutHistoryListUiState.Loaded, WorkoutHistoryListUiState> { it }
                .onStart {
                    val previous = lastLoaded
                    if (previous != null && maxPage > previous.page) {
                        emit(previous.copy(isLoadingOlder = true))
                    } else {
                        emit(WorkoutHistoryListUiState.Loading)
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    lastLoaded = null
                    emit(WorkoutHistoryListUiState.ReadError(maxPage))
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), WorkoutHistoryListUiState.Loading)

    fun older() {
        val loaded = uiState.value as? WorkoutHistoryListUiState.Loaded ?: return
        if (loaded.hasOlder && !loaded.isLoadingOlder && loaded.page < Int.MAX_VALUE) {
            savedStateHandle[PAGE_KEY] = loaded.page + 1
        }
    }
    fun newer() { if (page.value > 0) savedStateHandle[PAGE_KEY] = page.value - 1 }
    fun retry() { retries.update { it + 1 } }

    companion object {
        private const val PAGE_KEY = "history_page"
        fun provideFactory(repository: WorkoutHistoryRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { WorkoutHistoryListViewModel(repository, createSavedStateHandle()) }
        }
    }
}
