package wallcrawl.elopenmike.com.feature.program

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class ProgramAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun largeSpanishProgramStartLabelFitsInsideTheHouseButton() {
        val label = "Iniciar sesión del programa"
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.8f)) {
                WallCrawlTheme { Box(Modifier.width(288.dp)) { WallCrawlPrimaryButton(label, {}) } }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertThat(layouts).hasSize(1)
        assertThat(layouts.single().hasVisualOverflow).isFalse()
        compose.onNodeWithText(label).assertHasClickAction().assertIsEnabled()
    }

    @Test fun unavailableProgramOptionIsDisabledWhileOrdinaryChoiceStaysActionable() {
        var choice: WorkoutPlanningIntent? = null
        compose.setContent { WallCrawlTheme {
            ProgramPlanningChoice(WorkoutPlanningIntent.PROGRAM, false, true) { choice = it }
        } }
        compose.onNodeWithTag("planning-PROGRAM").assertIsSelected().assertIsNotEnabled()
        compose.onNodeWithTag("planning-ORDINARY").assertIsEnabled().performClick()
        assertThat(choice).isEqualTo(WorkoutPlanningIntent.ORDINARY)
    }

    @Test fun programScreenShowsSlotTrackerCompletedCardsAndFriendlyConfirmationWithoutUuid() {
        val runId = "11111111-1111-1111-1111-111111111111"
        val profile = UserProfile(
            onboardingCompleted = true,
            daysPerWeek = 2,
            goals = setOf(FitnessGoal.GENERAL_FITNESS)
        )
        val config = ProgramConfiguration(
            primaryGoal = FitnessGoal.GENERAL_FITNESS,
            goals = listOf(FitnessGoal.GENERAL_FITNESS),
            sessionsPerWeek = 2
        )
        val enrollment = ProgramEnrollment(
            profileId = profile.id,
            programId = runId,
            revision = 2L,
            configuration = config,
            status = ProgramStatus.ACTIVE,
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 2_000L
        )
        val completedPos = ProgramPosition(slotOrdinal = 0, blockNumber = 1, weekNumber = 1, sessionInWeek = 1)
        val nextPos = ProgramPosition(slotOrdinal = 3, blockNumber = 1, weekNumber = 2, sessionInWeek = 2)
        val completedSlot = ProgramSlotSession(
            association = ProgramAssociation(
                sessionId = "session-slot-1",
                profileId = profile.id,
                snapshot = ProgramSessionSnapshot(
                    programId = runId,
                    enrollmentRevision = 1L,
                    configuration = config,
                    position = completedPos,
                    objective = ProgramObjective.ESTABLISH_ROUTINE
                )
            ),
            status = SessionStatus.COMPLETED,
            completedAtEpochMillis = 1_700_000_000_000L
        )
        val readState = ProgramReadState.Supported(
            header = ProgramHeader(profile.id, runId, 2L, "a".repeat(64)),
            enrollment = enrollment,
            progress = ProgramProgress(completedSlots = 3, nextPosition = nextPos, activeSessionId = null),
            sessions = listOf(completedSlot),
            profile = profile
        )
        val uiState = ProgramUiState(
            loading = false,
            program = readState,
            confirmation = ProgramConfirmation(
                action = ProgramAction.RESTART,
                expected = ProgramExpectation(profile.id, profile.revision, runId, 2L)
            )
        )
        var openedSession: String? = null
        compose.setContent {
            WallCrawlTheme {
                ProgramScreen(
                    state = uiState,
                    onAction = {},
                    onConfirm = {},
                    onDismiss = {},
                    onRetry = {},
                    onBack = {},
                    onEditProfile = {},
                    onResume = {},
                    onOpenHistory = { openedSession = it }
                )
            }
        }
        compose.onNodeWithTag("program-slot-tracker").assertExists()
        compose.onNodeWithText("4-week program · 3 of 8 sessions finished").assertIsDisplayed()
        compose.onAllNodesWithText(runId, substring = true).assertCountEquals(0)
        assertThat(openedSession).isNull()
    }
}
