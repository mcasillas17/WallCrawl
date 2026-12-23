package wallcrawl.elopenmike.com.feature.today

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class TodayScreenUxTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun conditionAwareHeroKeepsStartAboveTheFoldAndMovesExecutionDetailsToPreview() {
        val selected = SelectedCondition("fictional", 1, mapOf("side" to "left"))
        val instruction = ConditionText("Use slow controlled tempo.", "Usa un ritmo lento y controlado.")
        val exercises = (1..4).map { index ->
            val identity = ConditionExerciseIdentity(
                exerciseId = "exercise-$index",
                contentSha256 = "a".repeat(64),
                exerciseType = ExerciseType.BODYWEIGHT_REPS,
                artworkSha256 = "b".repeat(64)
            )
            val purpose = if (index == 1) PrescriptionPurpose.SUPPORTIVE else PrescriptionPurpose.ORDINARY
            val planned = PlannedExercise(
                exerciseId = identity.exerciseId,
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.BODYWEIGHT_REPS,
                    targetSets = 3,
                    repRange = RepRange(8, 12),
                    purpose = purpose
                ),
                notes = "Keep shoulders steady."
            )
            val rule = AppliedConditionRule(
                reference = ConditionRuleReference("fictional", "v1", "case", "rule-$index", 1),
                exerciseIdentity = identity,
                executionIdentity = "exec-$index",
                purpose = purpose,
                explanation = instruction
            )
            planned to rule
        }
        val frozen = SessionConditionContext(
            formatVersion = 1,
            policyVersion = 1,
            selectedConditions = listOf(selected),
            sourceSupportVersions = mapOf("fictional" to "v1"),
            appliedRules = exercises.map { it.second },
            consumedScheduleEvidence = emptyList(),
            consumedReassessmentEventIds = emptyList()
        )
        val workout = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.UPPER_BODY, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf("Chest"),
            estimatedDurationMinutes = 35,
            exercises = exercises.map { it.first },
            rationale = WorkoutRationaleSpec.GoalFocus(emptyList(), listOf("Chest"))
        )

        compose.setContent {
            WallCrawlTheme {
                TodayContent(
                    state = TodayUiState.Success(
                        userProfile = UserProfile(onboardingCompleted = true, daysPerWeek = 4),
                        suggestedWorkout = workout,
                        completedThisWeek = 2,
                        conditionContext = frozen
                    ),
                    onStartWorkout = {},
                    onResumeWorkout = {},
                    onRegenerate = {},
                    onOpenTemplates = {}
                )
            }
        }

        // Concise summary callout appears while Start workout stays within the first viewport.
        compose.onNodeWithTag("today-condition-summary").assertIsDisplayed()
        compose.onNodeWithText(instruction.en).assertIsDisplayed()
        val start = compose.onNodeWithText(context.getString(R.string.today_action_start))
        start.assertIsDisplayed()
        val listBounds = compose.onNodeWithTag("today-viewport").getUnclippedBoundsInRoot()
        val startBounds = start.getUnclippedBoundsInRoot()
        assertThat(startBounds.bottom.value).isAtMost(listBounds.bottom.value)

        // Weekly progress indicator exposes accessible range info and description.
        val progressBar = compose.onNodeWithTag("today-weekly-progress-bar").fetchSemanticsNode()
        assertThat(progressBar.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo))
            .isEqualTo(ProgressBarRangeInfo(current = 2f, range = 0f..4f, steps = 3))
        assertThat(progressBar.config.getOrNull(SemanticsProperties.ContentDescription))
            .contains(context.getString(R.string.guided_train_weekly_progress_bar, "2", "4"))

        // View exercises opens WorkoutPreviewSheet with full per-exercise condition notes and expand semantics.
        compose.onNodeWithTag("today-list").performScrollToNode(hasText(context.getString(R.string.today_view_exercises)))
        assertThat(start.getUnclippedBoundsInRoot()).isEqualTo(startBounds)
        compose.onNodeWithText(context.getString(R.string.today_view_exercises)).performClick()
        compose.onNodeWithTag("workout-preview-sheet").assertIsDisplayed()
        val expectedFact = context.getString(R.string.condition_execution_fact, "fictional", "v1", "exec-1", 1)
        compose.onNodeWithText(expectedFact).assertIsDisplayed()

        val firstExerciseRow = compose.onNode(
            hasText("Exercise 1") and hasAnyAncestor(hasTestTag("workout-preview-sheet"))
        )
        assertThat(firstExerciseRow.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
            .isEqualTo(context.getString(R.string.guided_train_state_collapsed))
        firstExerciseRow.performClick()
        assertThat(firstExerciseRow.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
            .isEqualTo(context.getString(R.string.guided_train_state_expanded))
        compose.onNodeWithText("Keep shoulders steady.").assertIsDisplayed()
    }

    @Test
    fun sourceAndOptionsSheetsDeduplicateTopLevelTrainActions() {
        val workout = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.PUSH, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf("Chest"),
            estimatedDurationMinutes = 30,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "push-up",
                    prescription = ExercisePrescription(ExerciseType.BODYWEIGHT_REPS, 3, RepRange(8, 12))
                )
            ),
            rationale = WorkoutRationaleSpec.GoalFocus(emptyList(), listOf("Chest"))
        )

        compose.setContent {
            WallCrawlTheme {
                TodayContent(
                    state = TodayUiState.Success(
                        userProfile = UserProfile(onboardingCompleted = true),
                        suggestedWorkout = workout
                    ),
                    onStartWorkout = {},
                    onResumeWorkout = {},
                    onRegenerate = {},
                    onOpenTemplates = {}
                )
            }
        }

        // Source sheet does not duplicate My workouts or Explore programs.
        compose.onNodeWithText(context.getString(R.string.guided_train_change)).performClick()
        compose.onNodeWithTag("today-source-sheet").assertIsDisplayed()
        compose.onNodeWithTag("planning-ORDINARY").assertIsDisplayed()
        compose.onNode(
            hasText(context.getString(R.string.today_my_workouts_title)) and
                hasAnyAncestor(hasTestTag("today-source-sheet"))
        ).assertDoesNotExist()
        compose.onNode(
            hasText(context.getString(R.string.guided_train_explore)) and
                hasAnyAncestor(hasTestTag("today-source-sheet"))
        ).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.action_close)).performClick()

        // Options sheet does not duplicate Adjust today.
        val optionsTitle = context.getString(R.string.guided_train_options)
        compose.onNodeWithTag("today-list").performScrollToNode(hasText(optionsTitle))
        compose.onNodeWithText(optionsTitle).performClick()
        compose.onNodeWithTag("today-options-sheet").assertIsDisplayed()
        compose.onNode(
            hasText(context.getString(R.string.today_adjust_title)) and
                hasAnyAncestor(hasTestTag("today-options-sheet"))
        ).assertDoesNotExist()
    }

    @Test
    fun trainAndPreviewCountEveryMovementButOnlyWorkingSets() {
        fun phase(id: String, purpose: PrescriptionPurpose) = PlannedExercise(
            id, ExercisePrescription(ExerciseType.DURATION, 1, targetDurationSeconds = 30, purpose = purpose)
        )
        val workout = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.PUSH, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf("Chest"),
            estimatedDurationMinutes = 20,
            exercises = listOf(
                phase("arm-circles", PrescriptionPurpose.WARMUP),
                PlannedExercise("push-up", ExercisePrescription(ExerciseType.BODYWEIGHT_REPS, 2, RepRange(6, 10))),
                phase("cross-body-shoulder-stretch", PrescriptionPurpose.COOLDOWN)
            ),
            rationale = WorkoutRationaleSpec.GoalFocus(emptyList(), listOf("Chest"))
        )
        compose.setContent {
            WallCrawlTheme {
                TodayContent(
                    state = TodayUiState.Success(userProfile = UserProfile(onboardingCompleted = true), suggestedWorkout = workout),
                    onStartWorkout = {}, onResumeWorkout = {}, onRegenerate = {}, onOpenTemplates = {}
                )
            }
        }
        val exercises = context.resources.getQuantityString(R.plurals.count_exercises, 3, "3")
        val sets = context.resources.getQuantityString(R.plurals.train_working_sets, 2, "2")
        compose.onNodeWithText(exercises).assertIsDisplayed()
        compose.onNodeWithText(sets).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.today_view_exercises)).performClick()
        compose.onNode(hasAnyAncestor(hasTestTag("workout-preview-sheet")) and
            hasText(exercises, substring = true) and hasText(sets, substring = true)).assertIsDisplayed()
    }

    @Test
    fun loadingStateRendersSkeletonWithPreparingTagAndLoadingText() {
        compose.setContent {
            WallCrawlTheme {
                TodayContent(
                    state = TodayUiState.Loading,
                    onStartWorkout = {},
                    onResumeWorkout = {},
                    onRegenerate = {},
                    onOpenTemplates = {}
                )
            }
        }

        compose.onNodeWithTag("today-preparing").assertIsDisplayed()
        compose.onNodeWithTag("today-loading-skeleton").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.today_loading)).assertIsDisplayed()
        compose.onNodeWithTag("today-list").assertDoesNotExist()
    }
}
