package wallcrawl.elopenmike.com.feature.templates

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.backup.ShareExportFiles
import wallcrawl.elopenmike.com.core.backup.TemplateTransferRejection
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferCodec
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferException
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferFormat
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferMetadata
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ConditionStartRefused
import wallcrawl.elopenmike.com.core.model.RoutineBuilder
import wallcrawl.elopenmike.com.core.model.UnconfirmedTemplateUnitException
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

sealed interface TemplateStatusMessage {
    data object Duplicated : TemplateStatusMessage
    data class Exported(val name: String) : TemplateStatusMessage
    data class Imported(val name: String) : TemplateStatusMessage
}

data class WorkoutTemplatesUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val templates: List<WorkoutTemplate> = emptyList(),
    val startingTemplateId: String? = null,
    val isTransferring: Boolean = false,
    /**
     * A session a start created, until the screen has navigated to it. State rather than a
     * callback held by the start, so a start that finishes after the activity is recreated
     * opens the workout through the current navigator, not the destroyed one.
     */
    val startedSessionId: String? = null,
    /**
     * How many exercises the bundled catalog holds, so the empty state can say so without
     * a number hard-coded into a translated sentence that would then need updating twice.
     */
    val catalogSize: Int = 0,
    @StringRes val errorMessage: Int? = null,
    val statusMessage: TemplateStatusMessage? = null,
    val conditionRefusal: ConditionStartRefused? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutTemplatesViewModel(
    private val templateRepository: WorkoutTemplateRepository,
    private val workoutRepository: WorkoutRepository,
    private val userProfileRepository: UserProfileRepository,
    private val exerciseCatalog: ExerciseCatalog,
    private val contentResolver: ContentResolver? = null,
    private val appVersionName: String = "0.1.0-dev",
    private val catalogCommit: () -> String? = { null },
    private val nowTimestamp: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {
    private val locked = MutableStateFlow(false)
    val navigationLocked = locked.asStateFlow()
    private val startingTemplateId = MutableStateFlow<String?>(null)
    private val isTransferring = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<Int?>(null)
    private val statusMessage = MutableStateFlow<TemplateStatusMessage?>(null)
    private val conditionRefusal = MutableStateFlow<ConditionStartRefused?>(null)
    private val startErrors = combine(errorMessage, conditionRefusal, statusMessage) { message, refusal, status ->
        Triple(message, refusal, status)
    }
    private val startedSessionId = MutableStateFlow<String?>(null)

    private val loadAttempt = MutableStateFlow(0)
    private val library = loadAttempt.flatMapLatest {
        combine(templateRepository.observeTemplates(), exerciseCatalog.getAllExercises()) { templates, catalog ->
            WorkoutTemplatesUiState(isLoading = false, templates = templates, catalogSize = catalog.size)
        }.catch { error ->
            if (error is CancellationException) throw error
            emit(WorkoutTemplatesUiState(isLoading = false, loadFailed = true))
        }
    }

    val uiState: StateFlow<WorkoutTemplatesUiState> = combine(
        library, startingTemplateId, isTransferring, startErrors, startedSessionId
    ) { loaded, startingId, transferring, feedback, startedId ->
        loaded.copy(
            startingTemplateId = startingId,
            isTransferring = transferring,
            startedSessionId = startedId,
            errorMessage = feedback.first,
            conditionRefusal = feedback.second,
            statusMessage = feedback.third
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutTemplatesUiState()
    )

    fun retryLoad() { loadAttempt.value++ }

    fun startTemplate(template: WorkoutTemplate) {
        if (!locked.compareAndSet(false, true)) return
        // Locked before launching, so a second call cannot pass the check whatever the
        // dispatcher, as the editor's save sets isSaving.
        startingTemplateId.value = template.id
        // A new attempt answers whatever the last one said, such as a unit to confirm.
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
        viewModelScope.launch {
            try {
                val currentTemplate = templateRepository.getTemplate(template.id)
                if (currentTemplate == null) {
                    errorMessage.value = R.string.template_error_missing
                    return@launch
                }
                val profile = userProfileRepository.getProfileOnce()
                startedSessionId.value = workoutRepository.startWorkoutFromTemplate(currentTemplate, profile).id
            } catch (error: CancellationException) {
                throw error
            } catch (error: ConditionStartRefused) {
                conditionRefusal.value = error
                errorMessage.value = R.string.template_error_start_failed
            } catch (error: UnconfirmedTemplateUnitException) {
                // Its loads were saved before templates recorded a unit, so it cannot start a
                // new workout without guessing one. (A workout in progress is resumed by the
                // repository instead, which copies nothing and needs no unit.)
                errorMessage.value = R.string.template_error_unit_unconfirmed
            } catch (error: Exception) {
                errorMessage.value = R.string.template_error_start_failed
            } finally {
                startingTemplateId.value = null
                if (startedSessionId.value == null) locked.value = false
            }
        }
    }

    /** The screen has navigated to [WorkoutTemplatesUiState.startedSessionId]. */
    fun onStartHandled() {
        startedSessionId.value = null
        locked.value = false
    }

    fun duplicateTemplate(template: WorkoutTemplate, duplicatedName: String) {
        if (locked.value || isTransferring.value) return
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
        isTransferring.value = true
        viewModelScope.launch {
            try {
                val currentTemplate = templateRepository.getTemplate(template.id)
                if (currentTemplate == null) {
                    errorMessage.value = R.string.template_error_missing
                    return@launch
                }
                val copy = RoutineBuilder.duplicate(
                    template = currentTemplate,
                    duplicatedName = duplicatedName,
                    nowTimestamp = nowTimestamp()
                )
                templateRepository.saveTemplate(copy, mustExist = false)
                statusMessage.value = TemplateStatusMessage.Duplicated
            } catch (error: CancellationException) {
                throw error
            } catch (_: UnconfirmedTemplateUnitException) {
                errorMessage.value = R.string.template_error_unit_unconfirmed
            } catch (_: Exception) {
                errorMessage.value = R.string.template_error_duplicate_failed
            } finally {
                isTransferring.value = false
            }
        }
    }

    fun suggestedExportFileName(templateName: String): String =
        WorkoutTemplateTransferCodec.suggestedFileName(templateName)

    fun exportTemplateTo(templateId: String, destination: Uri) {
        val resolver = contentResolver ?: return
        if (locked.value || isTransferring.value) return
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
        isTransferring.value = true
        viewModelScope.launch {
            var truncatedDocument = false
            try {
                val currentTemplate = templateRepository.getTemplate(templateId)
                if (currentTemplate == null) {
                    errorMessage.value = R.string.template_error_missing
                    return@launch
                }
                val metadata = WorkoutTemplateTransferMetadata(
                    createdAtEpochMillis = nowTimestamp().coerceAtLeast(0L),
                    appVersionName = appVersionName,
                    catalogCommit = catalogCommit()
                )
                withContext(ioDispatcher) {
                    WorkoutTemplateTransferCodec.write(currentTemplate, metadata) {
                        val output = resolver.openOutputStream(destination, "wt")
                            ?: throw IOException("The chosen document could not be opened for writing.")
                        truncatedDocument = true
                        output.buffered()
                    }
                }
                statusMessage.value = TemplateStatusMessage.Exported(currentTemplate.name)
            } catch (error: CancellationException) {
                if (truncatedDocument) {
                    withContext(NonCancellable + ioDispatcher) {
                        runCatching { DocumentsContract.deleteDocument(resolver, destination) }
                    }
                }
                throw error
            } catch (error: WorkoutTemplateTransferException) {
                if (truncatedDocument) {
                    withContext(ioDispatcher) {
                        runCatching { DocumentsContract.deleteDocument(resolver, destination) }
                    }
                }
                errorMessage.value = if (error.rejection == TemplateTransferRejection.UNCONFIRMED_UNIT) {
                    R.string.template_error_unit_unconfirmed
                } else {
                    R.string.template_export_failed
                }
            } catch (_: Exception) {
                if (truncatedDocument) {
                    withContext(ioDispatcher) {
                        runCatching { DocumentsContract.deleteDocument(resolver, destination) }
                    }
                }
                errorMessage.value = R.string.template_export_failed
            } finally {
                isTransferring.value = false
            }
        }
    }

    fun prepareShareTemplate(
        context: Context,
        templateId: String,
        chooserTitle: String,
        onShareReady: (Intent) -> Unit
    ) {
        if (locked.value || isTransferring.value) return
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
        isTransferring.value = true
        viewModelScope.launch {
            try {
                val currentTemplate = templateRepository.getTemplate(templateId)
                if (currentTemplate == null) {
                    errorMessage.value = R.string.template_error_missing
                    return@launch
                }
                val metadata = WorkoutTemplateTransferMetadata(
                    createdAtEpochMillis = nowTimestamp().coerceAtLeast(0L),
                    appVersionName = appVersionName,
                    catalogCommit = catalogCommit()
                )
                val intent = withContext(ioDispatcher) {
                    ShareExportFiles.prepareShareIntent(
                        context = context.applicationContext,
                        fileName = suggestedExportFileName(currentTemplate.name),
                        mimeType = WorkoutTemplateTransferFormat.MIME_TYPE,
                        chooserTitle = chooserTitle,
                        subject = currentTemplate.name
                    ) { openOutput ->
                        WorkoutTemplateTransferCodec.write(currentTemplate, metadata, openOutput)
                    }
                }
                onShareReady(intent)
            } catch (error: CancellationException) {
                throw error
            } catch (error: WorkoutTemplateTransferException) {
                errorMessage.value = if (error.rejection == TemplateTransferRejection.UNCONFIRMED_UNIT) {
                    R.string.template_error_unit_unconfirmed
                } else {
                    R.string.template_share_failed
                }
            } catch (_: Exception) {
                errorMessage.value = R.string.template_share_failed
            } finally {
                isTransferring.value = false
            }
        }
    }

    fun importTemplateFrom(source: Uri) {
        val resolver = contentResolver ?: return
        if (locked.value || isTransferring.value) return
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
        isTransferring.value = true
        viewModelScope.launch {
            try {
                val imported = withContext(ioDispatcher) {
                    val input = resolver.openInputStream(source)
                        ?: throw IOException("The chosen document could not be opened for reading.")
                    input.buffered().use { stream -> importFromStream(stream) }
                }
                statusMessage.value = TemplateStatusMessage.Imported(imported.name)
            } catch (error: CancellationException) {
                throw error
            } catch (error: WorkoutTemplateTransferException) {
                errorMessage.value = templateTransferRejectionRes(error.rejection)
            } catch (_: Exception) {
                errorMessage.value = R.string.template_import_failed
            } finally {
                isTransferring.value = false
            }
        }
    }

    /** Pure stream-based import path, shared by URI import and JVM unit tests. */
    suspend fun importFromStream(input: InputStream): WorkoutTemplate {
        val portable = WorkoutTemplateTransferCodec.read(input, nowTimestamp = nowTimestamp)
        val catalogById = exerciseCatalog.getAllExercises().first().associateBy { it.id }
        WorkoutTemplateTransferCodec.validateAgainstCatalog(portable.template, catalogById)
        templateRepository.saveTemplate(portable.template, mustExist = false)
        return portable.template
    }

    fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            try {
                templateRepository.deleteTemplate(templateId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                errorMessage.value = R.string.template_error_delete_failed
            }
        }
    }

    fun clearStatusMessage(expected: TemplateStatusMessage? = null) {
        if (expected == null || statusMessage.value == expected) {
            statusMessage.value = null
        }
    }

    fun clearError() {
        errorMessage.value = null
        statusMessage.value = null
        conditionRefusal.value = null
    }

    companion object {
        @StringRes
        fun templateTransferRejectionRes(rejection: TemplateTransferRejection): Int = when (rejection) {
            TemplateTransferRejection.UNSUPPORTED_VERSION -> R.string.template_import_rejected_version
            TemplateTransferRejection.CHECKSUM_MISMATCH -> R.string.template_import_rejected_checksum
            TemplateTransferRejection.TOO_LARGE -> R.string.template_import_rejected_too_large
            TemplateTransferRejection.MALFORMED -> R.string.template_import_rejected_malformed
            TemplateTransferRejection.INVALID_VALUE -> R.string.template_import_rejected_invalid_value
            TemplateTransferRejection.UNCONFIRMED_UNIT -> R.string.template_import_rejected_unconfirmed_unit
            TemplateTransferRejection.UNKNOWN_EXERCISE -> R.string.template_import_rejected_unknown_exercise
            TemplateTransferRejection.EXERCISE_TYPE_MISMATCH -> R.string.template_import_rejected_exercise_type
        }

        fun provideFactory(
            templateRepository: WorkoutTemplateRepository,
            workoutRepository: WorkoutRepository,
            userProfileRepository: UserProfileRepository,
            exerciseCatalog: ExerciseCatalog,
            contentResolver: ContentResolver? = null,
            appVersionName: String = "0.1.0-dev",
            catalogCommit: () -> String? = { null }
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WorkoutTemplatesViewModel(
                    templateRepository = templateRepository,
                    workoutRepository = workoutRepository,
                    userProfileRepository = userProfileRepository,
                    exerciseCatalog = exerciseCatalog,
                    contentResolver = contentResolver,
                    appVersionName = appVersionName,
                    catalogCommit = catalogCommit
                ) as T
        }
    }
}
