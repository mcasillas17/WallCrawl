package wallcrawl.elopenmike.com.feature.templates

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.backup.TemplateTransferRejection
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferCodec
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferException
import wallcrawl.elopenmike.com.core.backup.WorkoutTemplateTransferMetadata
import wallcrawl.elopenmike.com.core.database.repository.FakeUserProfileDao
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.feature.workout.FakeRepository
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateCraftAndTransferViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeTemplateRepo(initial: List<WorkoutTemplate> = emptyList()) : WorkoutTemplateRepository {
        val store = MutableStateFlow(initial)
        override fun observeTemplates() = store
        override fun observeTemplate(templateId: String) =
            store.map { list -> list.firstOrNull { it.id == templateId } }
        override suspend fun getTemplate(templateId: String) =
            store.value.firstOrNull { it.id == templateId }
        override suspend fun saveTemplate(template: WorkoutTemplate, mustExist: Boolean) {
            store.value = store.value.filterNot { it.id == template.id } + template
        }
        override suspend fun deleteTemplate(templateId: String) {
            store.value = store.value.filterNot { it.id == templateId }
        }
    }

    @Test
    fun templateEditor_pairsUnlinksNormalizesAndRecoversSupersetsFromSavedState() = runTest {
        val repo = FakeTemplateRepo()
        val catalog = InMemoryExerciseCatalog()
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        val handle = SavedStateHandle()
        val editor = TemplateEditorViewModel(
            templateId = null,
            templateRepository = repo,
            userProfileRepository = profileRepo,
            exerciseCatalog = catalog,
            savedStateHandle = handle
        )
        editor.uiState.first { !it.isLoading }

        val bench = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first { it.id == "barbell-bench-press" }
        val incline = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first { it.id == "incline-dumbbell-press" }
        val squat = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first { it.id == "barbell-back-squat" }

        editor.updateName("Paired Upper")
        editor.addExercise(bench)
        editor.addExercise(incline)
        editor.addExercise(squat)
        val rows = editor.uiState.value.selectedExercises
        editor.pairWithNext(rows[0].rowId)

        val paired = editor.uiState.value.selectedExercises
        assertThat(paired[0].supersetGroupId).isNotNull()
        assertThat(paired[0].supersetGroupId).isEqualTo(paired[1].supersetGroupId)
        assertThat(paired[2].supersetGroupId).isNull()

        // Recovering from SavedStateHandle restores the exact supersetGroupId!
        val restored = TemplateEditorViewModel(
            templateId = null,
            templateRepository = repo,
            userProfileRepository = profileRepo,
            exerciseCatalog = catalog,
            savedStateHandle = handle
        )
        val restoredState = restored.uiState.first { !it.isLoading }
        assertThat(restoredState.isDraftIncomplete).isFalse()
        assertThat(restoredState.selectedExercises[0].supersetGroupId)
            .isEqualTo(paired[0].supersetGroupId)
        assertThat(restoredState.selectedExercises[1].supersetGroupId)
            .isEqualTo(paired[0].supersetGroupId)

        // Saving persists supersetGroupId to repository
        restored.save()
        advanceUntilIdle()
        assertThat(restored.uiState.value.isSaved).isTrue()
        val saved = repo.store.value.single()
        assertThat(saved.exercises[0].supersetGroupId).isEqualTo(paired[0].supersetGroupId)
        assertThat(saved.exercises[1].supersetGroupId).isEqualTo(paired[0].supersetGroupId)
        assertThat(saved.exercises[2].supersetGroupId).isNull()

        // Unlinking clears both members of the pair
        editor.unlinkSuperset(paired[0].rowId)
        assertThat(editor.uiState.value.selectedExercises.map { it.supersetGroupId })
            .containsExactly(null, null, null)
    }

    @Test
    fun workoutTemplatesViewModel_duplicatesAndRefusesUnconfirmedLegacyUnit() = runTest {
        val valid = WorkoutTemplate(
            id = "tpl-1",
            name = "Push",
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(6, 8), targetWeight = 80.0),
                    supersetGroupId = "ss-1"
                ),
                PlannedExercise(
                    exerciseId = "incline-dumbbell-press",
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(8, 10), targetWeight = 60.0),
                    supersetGroupId = "ss-1"
                )
            )
        )
        val legacy = valid.copy(id = "tpl-legacy", name = "Legacy", weightUnit = null)
        val repo = FakeTemplateRepo(listOf(valid, legacy))
        val vm = WorkoutTemplatesViewModel(
            templateRepository = repo,
            workoutRepository = FakeRepository(null),
            userProfileRepository = OfflineUserProfileRepository(FakeUserProfileDao()),
            exerciseCatalog = InMemoryExerciseCatalog(),
            nowTimestamp = { 50_000L }
        )
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { it.templates.size == 2 }

        vm.duplicateTemplate(valid, "Push (Copy)")
        advanceUntilIdle()
        assertThat(repo.store.value).hasSize(3)
        val copy = repo.store.value.single { it.name == "Push (Copy)" }
        assertThat(copy.id).isNotEqualTo(valid.id)
        assertThat(copy.weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(copy.exercises.map { it.supersetGroupId }).containsExactly("ss-1", "ss-1")
        assertThat(vm.uiState.value.statusMessage).isEqualTo(TemplateStatusMessage.Duplicated)

        vm.duplicateTemplate(legacy, "Legacy (Copy)")
        advanceUntilIdle()
        assertThat(repo.store.value).hasSize(3)
        assertThat(vm.uiState.value.errorMessage).isEqualTo(R.string.template_error_unit_unconfirmed)
    }

    @Test
    fun workoutTemplatesViewModel_importFromStreamValidatesCatalogAndSavesFreshCopy() = runTest {
        val repo = FakeTemplateRepo()
        val vm = WorkoutTemplatesViewModel(
            templateRepository = repo,
            workoutRepository = FakeRepository(null),
            userProfileRepository = OfflineUserProfileRepository(FakeUserProfileDao()),
            exerciseCatalog = InMemoryExerciseCatalog(),
            nowTimestamp = { 77_000L }
        )
        val exported = WorkoutTemplate(
            id = "sender-id",
            name = "Shared Routine",
            weightUnit = WeightUnit.LBS,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(5, 8), targetWeight = 185.0)
                )
            )
        )
        val meta = WorkoutTemplateTransferMetadata(createdAtEpochMillis = 10_000L, appVersionName = "0.1.0-dev")
        val bytes = ByteArrayOutputStream().also { out ->
            WorkoutTemplateTransferCodec.write(exported, meta) { out }
        }.toByteArray()

        val imported = vm.importFromStream(bytes.inputStream())
        assertThat(imported.id).isNotEqualTo("sender-id")
        assertThat(imported.name).isEqualTo("Shared Routine")
        assertThat(repo.store.value).hasSize(1)

        // Unknown exercise fails catalog validation and saves nothing
        val unknown = exported.copy(
            exercises = listOf(exported.exercises.single().copy(exerciseId = "unknown-lift"))
        )
        val badBytes = ByteArrayOutputStream().also { out ->
            WorkoutTemplateTransferCodec.write(unknown, meta) { out }
        }.toByteArray()
        val err = assertThrows(WorkoutTemplateTransferException::class.java) {
            kotlinx.coroutines.runBlocking { vm.importFromStream(badBytes.inputStream()) }
        }
        assertThat(err.rejection).isEqualTo(TemplateTransferRejection.UNKNOWN_EXERCISE)
        assertThat(repo.store.value).hasSize(1)
    }
}
