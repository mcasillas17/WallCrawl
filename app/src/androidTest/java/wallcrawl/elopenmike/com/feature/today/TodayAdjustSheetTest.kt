package wallcrawl.elopenmike.com.feature.today

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.GeneratedExercise
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutRationaleSpec
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class TodayAdjustSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun englishAdjustTodaySheetAppliesOverridesAndOneTapResetWorks() =
        exerciseAdjustFlow(Locale.ENGLISH)

    @Test
    fun spanishAdjustTodaySheetRendersLocalizedControlsAndSwitchesEquipmentProfiles() =
        exerciseAdjustFlow(Locale.forLanguageTag("es-MX"))

    private fun exerciseAdjustFlow(locale: Locale) {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
        }
        val localized = context.createConfigurationContext(configuration)
        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
            dumbbellRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0))
        )
        val travel = EquipmentProfile(
            id = "travel",
            name = "Travel",
            equipment = listOf(StandardEquipment.BODYWEIGHT)
        )
        val profile = UserProfile(
            onboardingCompleted = true,
            preferredDurationMinutes = 50,
            availableEquipment = home.equipment,
            dumbbellRack = home.dumbbellRack,
            equipmentProfiles = listOf(home, travel),
            activeEquipmentProfileId = home.id
        )
        val workout = GeneratedWorkout(
            title = WorkoutTitleSpec(WorkoutSplit.PUSH, WorkoutEmphasis.HYPERTROPHY),
            focusMuscles = listOf("Chest"),
            estimatedDurationMinutes = 45,
            exercises = listOf(
                GeneratedExercise(
                    exerciseId = "push-up",
                    prescription = ExercisePrescription(ExerciseType.BODYWEIGHT_REPS, 3, RepRange(8, 12))
                )
            ),
            rationale = WorkoutRationaleSpec.GoalFocus(listOf(profile.primaryGoal), listOf("Chest"))
        )
        var appliedOverrides by mutableStateOf(TodaySessionOverrides.NONE)
        var switchedProfileId by mutableStateOf<String?>(null)
        var resetCount = 0

        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalConfiguration provides configuration
            ) {
                WallCrawlTheme {
                    TodayContent(
                        state = TodayUiState.Success(
                            userProfile = profile.copy(
                                activeEquipmentProfileId = switchedProfileId ?: home.id
                            ),
                            suggestedWorkout = workout,
                            sessionOverrides = appliedOverrides,
                            appliedOverrides = appliedOverrides,
                            fillableSplits = listOf(WorkoutSplit.PUSH, WorkoutSplit.LEGS, WorkoutSplit.FULL_BODY)
                        ),
                        onStartWorkout = {},
                        onResumeWorkout = {},
                        onRegenerate = {},
                        onOpenTemplates = {},
                        onApplyOverrides = { appliedOverrides = it },
                        onResetOverrides = {
                            resetCount++
                            appliedOverrides = TodaySessionOverrides.NONE
                        },
                        onSelectEquipmentProfile = { switchedProfileId = it }
                    )
                }
            }
        }

        // Switch gym profile directly from the Train screen bar.
        compose.onNodeWithTag("today-equipment-profile-bar").assertIsDisplayed()
        compose.onNodeWithText("Travel").performClick()
        assertThat(switchedProfileId).isEqualTo("travel")

        // Open Adjust today sheet.
        val adjustTitle = localized.getString(R.string.today_adjust_title)
        compose.onNodeWithTag("today-list").performScrollToNode(hasText(adjustTitle))
        compose.onNodeWithText(adjustTitle).performClick()
        compose.onNodeWithTag("today-adjust-sheet").assertIsDisplayed()

        // Verify clear distinction between immediate gym switch and session-only overrides.
        compose.onNodeWithText(localized.getString(R.string.guided_train_adjust_equipment_immediate))
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guided_train_adjust_today_only))
            .performScrollTo()
            .assertIsDisplayed()

        // Choose 30 min, Legs split, and toggle warm-up/cooldown via the whole Switch row.
        compose.onNodeWithText(localized.getString(R.string.profile_duration_value, "30"))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(localized.getString(R.string.split_legs))
            .performScrollTo()
            .performClick()
        val phasesRow = compose.onNodeWithTag("today-adjust-phases-switch")
        phasesRow.performScrollTo().assertIsOn()
        assertThat(phasesRow.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            .isEqualTo(Role.Switch)
        assertThat(phasesRow.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ToggleableState))
            .isEqualTo(ToggleableState.On)
        compose.onNodeWithText(localized.getString(R.string.today_adjust_phases))
            .performScrollTo()
            .performClick()
        phasesRow.assertIsOff()
        compose.onNodeWithText(localized.getString(R.string.today_adjust_apply)).performClick()

        assertThat(appliedOverrides).isEqualTo(
            TodaySessionOverrides(
                durationMinutes = 30,
                targetSplit = WorkoutSplit.LEGS,
                includePhases = false
            )
        )

        // Active override banner appears with 1-tap Reset.
        compose.onNodeWithTag("today-active-overrides-banner").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.today_adjust_reset_short)).performClick()
        assertThat(resetCount).isEqualTo(1)
        assertThat(appliedOverrides).isEqualTo(TodaySessionOverrides.NONE)
    }
}
