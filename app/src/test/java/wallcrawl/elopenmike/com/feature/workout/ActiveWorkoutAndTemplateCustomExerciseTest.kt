package wallcrawl.elopenmike.com.feature.workout

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.feature.templates.TemplateEditorViewModel
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutAndTemplateCustomExerciseTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun activeWorkoutUsesDeletedCustomLookupAndDoesNotOfferAutomaticPainExclusion() = runTest {
        val deletedCustom = CustomExercise(
            id = CustomExercise.newId(),
            name = "Deleted Belt Squat",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS),
            listedEquipment = listOf(StandardEquipment.MACHINE),
            setupNotes = "Heels elevated",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 2_000L,
            deletedAtTimestamp = 2_000L
        )
        val setId = "set-1"
        val session = WorkoutSession(
            id = "session-custom",
            name = "Manual Session",
            startedAtTimestamp = 3_000L,
            status = SessionStatus.IN_PROGRESS,
            origin = WorkoutOrigin.CUSTOM_TEMPLATE,
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-1",
                    sessionId = "session-custom",
                    exerciseId = deletedCustom.id,
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 1,
                        repRange = RepRange(8, 10),
                        targetWeight = 60.0
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = setId,
                            workoutExerciseId = "ex-1",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            targetReps = 10,
                            targetWeight = 60.0,
                            isCompleted = false
                        )
                    )
                )
            )
        )
        val repo = FakeRepository(session)
        val catalog = CompositeExerciseCatalog(
            bundled = InMemoryExerciseCatalog(),
            observeCustomExercises = { flowOf(emptyList()) },
            getCustomExerciseById = { null }
        )
        val viewModel = ActiveWorkoutViewModel(
            sessionId = session.id,
            workoutRepository = repo,
            exerciseCatalog = catalog,
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            nowMillis = { 4_000L },
            userProfileRepository = FakeUserProfileRepository(UserProfile()),
            deletedCustomExerciseLookup = { id ->
                deletedCustom.takeIf { it.id == id }?.toExercise()
            }
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val active = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(active.currentCatalogExercise?.name).isEqualTo("Deleted Belt Squat")
        assertThat(active.currentCatalogExercise?.executionGuidance).isEqualTo("Heels elevated")

        // Stopping for pain on a custom exercise never offers excluding it from automatic plans.
        viewModel.skipSet(setId, SetStopReason.PAIN_STOP)
        advanceUntilIdle()
        val afterStop = viewModel.uiState.value as ActiveWorkoutUiState.Active
        assertThat(afterStop.painExclusionOffer).isNull()
    }

    @Test
    fun templateEditorOpensTemplateReferencingDeletedCustomExerciseFlagsItAndAllowsCleanup() = runTest {
        val deletedId = CustomExercise.newId()
        val bundled = InMemoryExerciseCatalog.SAMPLE_EXERCISES.first()
        val storedTemplate = WorkoutTemplate(
            id = "tpl-deleted-custom",
            name = "Mixed Routine",
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = deletedId,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(8, 10)
                    )
                ),
                PlannedExercise(
                    exerciseId = bundled.id,
                    prescription = ExercisePrescription(
                        exerciseType = bundled.type,
                        targetSets = 3,
                        repRange = RepRange(8, 10)
                    )
                )
            )
        )
        var savedTemplate: WorkoutTemplate? = null
        val templateRepo = object : WorkoutTemplateRepository {
            override fun observeTemplates() = flowOf(listOf(storedTemplate))
            override fun observeTemplate(templateId: String) = flowOf(storedTemplate.takeIf { it.id == templateId })
            override suspend fun getTemplate(templateId: String): WorkoutTemplate? =
                throw IllegalArgumentException("Deleted exercise rejected for workout start")
            override suspend fun getTemplateForEditing(templateId: String) =
                storedTemplate.takeIf { it.id == templateId }
            override suspend fun saveTemplate(template: WorkoutTemplate, mustExist: Boolean) {
                savedTemplate = template
            }
            override suspend fun deleteTemplate(templateId: String) = Unit
        }
        val editor = TemplateEditorViewModel(
            templateId = storedTemplate.id,
            templateRepository = templateRepo,
            userProfileRepository = FakeUserProfileRepository(UserProfile(preferredUnit = WeightUnit.KG)),
            exerciseCatalog = InMemoryExerciseCatalog(),
            historicalCustomNames = { mapOf(deletedId to "Retired Belt Squat") }
        )
        val loaded = editor.uiState.first { !it.isLoading }
        assertThat(loaded.hasLoadFailed).isFalse()
        assertThat(loaded.historicalCustomNames[deletedId]).isEqualTo("Retired Belt Squat")
        assertThat(loaded.unresolvedRowIds).hasSize(1)
        val deletedRowId = loaded.unresolvedRowIds.single()

        // Saving is blocked while the deleted custom exercise remains.
        editor.save()
        advanceUntilIdle()
        assertThat(savedTemplate).isNull()

        // Removing the flagged row unblocks saving the template.
        editor.removeExercise(deletedRowId)
        editor.save()
        advanceUntilIdle()
        assertThat(editor.uiState.value.isSaved).isTrue()
        assertThat(savedTemplate?.exercises?.map { it.exerciseId }).containsExactly(bundled.id)
    }

    private class FakeUserProfileRepository(private val profile: UserProfile) :
        wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository {
        override fun getUserProfile() = flowOf(profile)
        override suspend fun getProfileOnce() = profile
        override suspend fun saveUserProfile(profile: UserProfile) = Unit
        override suspend fun saveProfile(profile: UserProfile) = Unit
        override suspend fun updateGoals(goals: Set<wallcrawl.elopenmike.com.core.model.FitnessGoal>) = Unit
        override suspend fun updatePrimaryGoal(goal: wallcrawl.elopenmike.com.core.model.FitnessGoal) = Unit
        override suspend fun updateExperienceLevel(level: wallcrawl.elopenmike.com.core.model.ExperienceLevel) = Unit
        override suspend fun updatePreferredDuration(minutes: Int) = Unit
        override suspend fun updateDaysPerWeek(days: Int) = Unit
        override suspend fun updateEquipment(equipment: List<String>) = Unit
        override suspend fun updateUnit(unit: WeightUnit) = Unit
        override suspend fun updateMusclePriorities(priorities: Map<String, wallcrawl.elopenmike.com.core.model.PriorityLevel>) = Unit
        override suspend fun updateExcludedExercises(excludedIds: List<String>) = Unit
        override suspend fun setExerciseExcluded(exerciseId: String, excluded: Boolean) = Unit
        override suspend fun updateTrainingConstraints(constraints: Set<wallcrawl.elopenmike.com.core.model.TrainingConstraint>) = Unit
        override suspend fun updateReturningAfterBreakWeeks(weeks: Int) = Unit
        override suspend fun updateThemePreference(theme: wallcrawl.elopenmike.com.core.model.ThemePreference) = Unit
        override suspend fun updateGender(gender: wallcrawl.elopenmike.com.core.model.ProfileGender) = Unit
    }
}
