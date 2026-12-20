package wallcrawl.elopenmike.com.feature.exercises

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryDetail
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisual
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.CustomExerciseUsage
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.LedgerOmissionReason
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.ProgressOverview
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryDetailScreen
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryDetailUiState
import wallcrawl.elopenmike.com.feature.progress.ProgressScreen
import wallcrawl.elopenmike.com.feature.progress.ProgressSection
import wallcrawl.elopenmike.com.feature.progress.ProgressUiState

@RunWith(AndroidJUnit4::class)
class CustomExerciseUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val spanishContext = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag("es")))
        }
    )

    private val noVisuals = object : ExerciseVisualProvider {
        override fun framesFor(exerciseId: String): List<ExerciseVisual> = emptyList()
    }

    @Test
    fun customExerciseEditorCreatesExerciseInEnglishAndLibraryShowsUnreviewedDisclosure() {
        val repo = FakeCustomExerciseRepository()
        val editorVm = CustomExerciseEditorViewModel(null, repo)
        var finished = false
        compose.setContent {
            WallCrawlTheme {
                CustomExerciseEditorScreen(editorVm, onBack = {}, onFinished = { finished = true })
            }
        }
        compose.onNodeWithText(context.getString(R.string.custom_exercise_unreviewed_badge)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.custom_exercise_field_name)).performTextInput("Belt Squat")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(StandardMuscles.QUADS))
        compose.onAllNodesWithText(StandardMuscles.QUADS).onFirst().performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(context.getString(R.string.editor_action_save)))
        compose.onNodeWithText(context.getString(R.string.editor_action_save)).performClick()
        compose.waitUntil(5_000) { finished }
        assertThat(repo.items.value.values.single().name).isEqualTo("Belt Squat")
    }

    @Test
    fun spanishLibraryDetailShowsUserNotesWithoutEnglishNoticeAndProgressShowsCustomOmission() {
        val custom = CustomExercise(
            id = CustomExercise.newId(),
            name = "Sentadilla con cinturón",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS),
            listedEquipment = listOf(StandardEquipment.MACHINE),
            setupNotes = "Pausa de un segundo abajo",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 1_000L
        )
        val repo = FakeCustomExerciseRepository(listOf(custom))
        val catalog = CompositeExerciseCatalog(
            bundled = InMemoryExerciseCatalog(),
            observeCustomExercises = repo::observeActiveExercises,
            getCustomExerciseById = repo::getActiveExerciseById
        )
        val vm = ExercisesViewModel(catalog, customExerciseRepository = repo)
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides spanishContext,
                LocalResources provides spanishContext.resources,
                LocalConfiguration provides spanishContext.resources.configuration
            ) {
                WallCrawlTheme {
                    ExercisesScreen(
                        viewModel = vm,
                        visualProvider = noVisuals,
                        onCreateCustomExercise = {},
                        onEditCustomExercise = {}
                    )
                }
            }
        }
        compose.onNodeWithText("Sentadilla con cinturón").assertIsDisplayed().performClick()
        compose.onNodeWithText(spanishContext.getString(R.string.custom_exercise_detail_disclosure))
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Pausa de un segundo abajo")
            .performScrollTo()
            .assertIsDisplayed()
        assertThat(
            compose.onAllNodesWithText(spanishContext.getString(R.string.exercise_detail_original_language))
                .fetchSemanticsNodes()
        ).isEmpty()
    }

    @Test
    fun historyDetailAndProgressDiscloseCustomExerciseNamesAndOmissions() {
        val customId = CustomExercise.newId()
        val session = WorkoutSession(
            id = "s-1",
            name = "Manual Lower",
            status = SessionStatus.COMPLETED,
            startedAtTimestamp = 1_000L,
            completedAtTimestamp = 2_000L,
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-1",
                    sessionId = "s-1",
                    exerciseId = customId,
                    orderIndex = 0,
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 10))
                )
            )
        )
        val detail = WorkoutHistoryDetail(
            session = session,
            summary = WorkoutSummary("s-1", "Manual Lower", 20, 2, 200.0),
            recommendation = null,
            previousPerformances = emptyMap(),
            progressionSources = emptyMap(),
            customExerciseNames = mapOf(customId to "Belt Squat"),
            deletedCustomExerciseIds = setOf(customId)
        )
        compose.setContent {
            WallCrawlTheme {
                WorkoutHistoryDetailScreen(WorkoutHistoryDetailUiState.Loaded(detail, null), {}, {})
            }
        }
        compose.onNodeWithTag("history-detail").performScrollToNode(hasText("Belt Squat"))
        compose.onNodeWithText("Belt Squat").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.custom_exercise_deleted_badge)).assertIsDisplayed()
    }

    @Test
    fun reviewedDoseCardDisclosesCustomExerciseOmissionReason() {
        val week = TrainingWeek.startingOn(LocalDate.of(2024, 9, 30).toEpochDay(), ZoneOffset.UTC)
        val ledger = WeeklyDoseLedger(
            policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
            weekStartEpochDay = week.startEpochDay,
            timeZoneId = week.zoneId.id,
            catalogVersion = "test",
            reviewPolicyVersion = 2,
            directPrimarySets = emptyMap(),
            secondaryInvolvement = emptyMap(),
            unattributedWorkSets = mapOf(LedgerOmissionReason.CUSTOM_EXERCISE to 4)
        )
        val state = ProgressUiState.Success(
            overview = ProgressOverview(
                workoutsThisWeek = 1,
                weeklyGoal = 3,
                currentStreakWeeks = 1,
                totalWorkoutsLogged = 1,
                totalVolumeThisWeek = 400.0,
                totalRepsThisWeek = 40,
                completedSetsThisWeek = 4,
                warmupSetsThisWeek = 0,
                recentPersonalRecords = emptyList(),
                legacyPrimaryActivity = emptyList(),
                strengthTrends = emptyList(),
                recentHistory = emptyList()
            ),
            preferredUnit = WeightUnit.KG,
            week = week,
            reviewedDose = ledger,
            previousReviewedDose = ledger.copy(unattributedWorkSets = emptyMap())
        )
        compose.setContent {
            WallCrawlTheme {
                ProgressScreen(
                    uiState = state,
                    onRetry = {},
                    section = ProgressSection.MUSCLES
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.progress_dose_details)).performClick()
        compose.onNodeWithText(context.getString(R.string.progress_omission_custom_exercise)).assertIsDisplayed()
    }

    private class FakeCustomExerciseRepository(initial: List<CustomExercise> = emptyList()) : CustomExerciseRepository {
        val items = MutableStateFlow(initial.associateBy { it.id })
        override fun observeActiveExercises(): Flow<List<CustomExercise>> =
            items.map { it.values.filterNot(CustomExercise::isDeleted) }
        override fun observeAllExercisesIncludingDeleted(): Flow<List<CustomExercise>> =
            items.map { it.values.toList() }
        override suspend fun getActiveExerciseById(id: String) = items.value[id]?.takeUnless(CustomExercise::isDeleted)
        override suspend fun getExerciseIncludingDeleted(id: String) = items.value[id]
        override suspend fun getAllExercisesIncludingDeleted() = items.value.values.toList()
        override suspend fun getUsage(exerciseId: String) = CustomExerciseUsage(0, 0)
        override suspend fun saveCustomExercise(exercise: CustomExercise, mustExist: Boolean) {
            items.value = items.value + (exercise.id to exercise)
        }
        override suspend fun deleteCustomExercise(exerciseId: String) {
            items.value = items.value - exerciseId
        }
    }
}
