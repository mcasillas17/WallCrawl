package wallcrawl.elopenmike.com.feature.workout

import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.ai.RecommendationSnapshot
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisual
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetOutcomeRules
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.ThemePreference
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.preferences.InMemoryWorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences
import wallcrawl.elopenmike.com.core.ui.components.WorkoutTimerPreferencesCard
import wallcrawl.elopenmike.com.core.ui.localization.ExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

/**
 * Verifies the live in-set hold timer, unilateral side-switch cue, auto-fill on completion,
 * active-workout keep-screen-awake lifecycle, non-blocking notification permission denial,
 * and 320 dp / 1.8x Spanish accessibility layout.
 */
@RunWith(AndroidJUnit4::class)
class HoldTimerAndScreenAwakeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallCrawlApplication

    private fun text(id: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    @Test
    fun unilateralDurationSet_runsPrepMidpointSideSwitchAndAutoFillsCompletedSeconds() {
        val clock = ManualClock()
        val repository = HoldUiTestRepository(durationSession("side-plank", targetSeconds = 40, restSeconds = 45))
        val prefs = InMemoryWorkoutTimerPreferencesRepository()
        val vm = ActiveWorkoutViewModel(
            sessionId = SESSION_ID,
            workoutRepository = repository,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            nowMillis = { 1_000_000L },
            elapsedRealtimeClock = clock,
            timerPreferencesRepository = prefs
        )

        composeRule.setContent {
            WallCrawlTheme {
                ActiveWorkoutScreen(
                    viewModel = vm,
                    visualProvider = EmptyVisualProvider,
                    onNavigateBack = {},
                    onWorkoutFinished = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Start timer with default 3s prep and pre-selected unilateral side-switch.
        composeRule.onNodeWithText(text(R.string.hold_timer_start))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.hold_timer_preparing_status, "3")).assertIsDisplayed()

        // Skip prep directly into Side 1.
        composeRule.onNodeWithText(text(R.string.hold_timer_start_now))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.hold_timer_side_one)).assertIsDisplayed()

        // Advance to midpoint (20 s) -> Side 2 switch cue.
        clock.advance(20_000L)
        vm.onHoldTimerTick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.hold_timer_side_two_switch)).assertIsDisplayed()

        // Pause and finish early at 26 s -> auto-fills 26 into the duration field.
        clock.advance(6_000L)
        vm.onHoldTimerTick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.hold_timer_pause)).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.hold_timer_finish_use_time, "26"))
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("26").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.guided_log_set))
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        val savedSet = runBlocking { repository.getActiveSessionOnce() }!!.exercises.single().sets.first()
        assertThat(savedSet.isCompleted).isTrue()
        assertThat(savedSet.completedDurationSeconds).isEqualTo(26)
        composeRule.onNodeWithContentDescription("Rest remaining 0:45").assertIsDisplayed()
    }

    @Test
    fun keepScreenAwakeToggle_controlsKeepScreenOnOnlyWhileActiveWorkoutIsOpen() {
        val prefs = InMemoryWorkoutTimerPreferencesRepository(WorkoutTimerPreferences(keepScreenAwake = false))
        val repository = HoldUiTestRepository(durationSession("plank", targetSeconds = 45, restSeconds = 45))
        val vm = ActiveWorkoutViewModel(
            sessionId = SESSION_ID,
            workoutRepository = repository,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            elapsedRealtimeClock = ManualClock(),
            timerPreferencesRepository = prefs
        )
        var showWorkout by mutableStateOf(true)
        lateinit var hostView: View

        composeRule.setContent {
            hostView = LocalView.current
            WallCrawlTheme {
                if (showWorkout) {
                    ActiveWorkoutScreen(
                        viewModel = vm,
                        visualProvider = EmptyVisualProvider,
                        onNavigateBack = {},
                        onWorkoutFinished = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertThat(hostView.keepScreenOn).isFalse()

        // Open timer & screen dialog from the active workout top bar and enable Keep screen awake.
        composeRule.onNodeWithContentDescription(text(R.string.timer_settings_button_accessibility)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(text(R.string.timer_prefs_keep_screen_awake_title)).performClick()
        composeRule.waitForIdle()
        assertThat(prefs.preferences.value.keepScreenAwake).isTrue()
        assertThat(hostView.keepScreenOn).isTrue()

        // Leaving the active workout releases keepScreenOn immediately.
        composeRule.runOnIdle { showWorkout = false }
        composeRule.waitForIdle()
        assertThat(hostView.keepScreenOn).isFalse()
    }

    @Test
    fun denyingNotificationPermission_showsNonBlockingNoticeAndLeavesOtherPrefsUsable() {
        val prefs = InMemoryWorkoutTimerPreferencesRepository()

        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    WorkoutTimerPreferencesCard(
                        repository = prefs,
                        hasNotificationPermission = { false },
                        onRequestNotificationPermission = { callback -> callback(false) }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.timer_prefs_rest_notification_title)).performClick()
        composeRule.waitForIdle()

        assertThat(prefs.preferences.value.restNotificationEnabled).isFalse()
        composeRule.onNodeWithText(text(R.string.timer_prefs_notification_denied)).assertIsDisplayed()

        // Other opt-in toggles remain completely unaffected.
        composeRule.onNodeWithText(text(R.string.timer_prefs_haptic_title)).performClick()
        composeRule.onNodeWithText(text(R.string.timer_prefs_audio_title)).performClick()
        composeRule.waitForIdle()
        assertThat(prefs.preferences.value.hapticAlerts).isTrue()
        assertThat(prefs.preferences.value.audioAlerts).isTrue()
    }

    @Test
    fun spanishLargeTextAt320dp_keepsTimerPreferencesReachable() {
        val locale = Locale.forLanguageTag("es-MX")
        val localized = app.createConfigurationContext(
            Configuration(app.resources.configuration).apply { setLocale(locale) }
        )
        val vocabulary = ExerciseVocabulary(
            runBlocking { app.container.exerciseLocalizationSource.localization() },
            locale.toLanguageTag()
        )
        val prefs = InMemoryWorkoutTimerPreferencesRepository()

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalConfiguration provides localized.resources.configuration,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalExerciseVocabulary provides vocabulary,
                LocalDensity provides Density(baseDensity.density, fontScale = 1.8f)
            ) {
                WallCrawlTheme(themePreference = ThemePreference.DARK) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.requiredWidth(320.dp)
                    ) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            WorkoutTimerPreferencesCard(
                                repository = prefs,
                                hasNotificationPermission = { true }
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(localized.getString(R.string.timer_prefs_keep_screen_awake_title))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
        composeRule.onNodeWithText(localized.getString(R.string.timer_prefs_rest_notification_title))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
    }

    @Test
    fun spanishLargeTextAt320dp_keepsHoldTimerReachableInActiveWorkout() {
        val locale = Locale.forLanguageTag("es-MX")
        val localized = app.createConfigurationContext(
            Configuration(app.resources.configuration).apply { setLocale(locale) }
        )
        val vocabulary = ExerciseVocabulary(
            runBlocking { app.container.exerciseLocalizationSource.localization() },
            locale.toLanguageTag()
        )
        val prefs = InMemoryWorkoutTimerPreferencesRepository()
        val repository = HoldUiTestRepository(durationSession("side-plank", targetSeconds = 45, restSeconds = 45))
        val vm = ActiveWorkoutViewModel(
            sessionId = SESSION_ID,
            workoutRepository = repository,
            exerciseCatalog = InMemoryExerciseCatalog(),
            workoutHistoryAnalyzer = WorkoutHistoryAnalyzer(),
            elapsedRealtimeClock = ManualClock(),
            timerPreferencesRepository = prefs
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalConfiguration provides localized.resources.configuration,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalExerciseVocabulary provides vocabulary,
                LocalDensity provides Density(baseDensity.density, fontScale = 1.8f)
            ) {
                WallCrawlTheme(themePreference = ThemePreference.LIGHT) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.requiredWidth(320.dp)
                    ) {
                        ActiveWorkoutScreen(
                            viewModel = vm,
                            visualProvider = EmptyVisualProvider,
                            onNavigateBack = {},
                            onWorkoutFinished = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(localized.getString(R.string.hold_timer_start))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
        composeRule.onNodeWithText(localized.getString(R.string.guided_log_set))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("hold-timer-options-toggle")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(localized.getString(R.string.hold_timer_switch_sides_toggle))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
    }

    private fun durationSession(
        exerciseId: String,
        targetSeconds: Int,
        restSeconds: Int
    ): WorkoutSession = WorkoutSession(
        id = SESSION_ID,
        name = "Core",
        status = SessionStatus.IN_PROGRESS,
        exercises = listOf(
            WorkoutExercise(
                id = "ex-1",
                sessionId = SESSION_ID,
                exerciseId = exerciseId,
                orderIndex = 0,
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.DURATION,
                    targetSets = 2,
                    targetDurationSeconds = targetSeconds,
                    restSeconds = restSeconds
                ),
                sets = listOf(
                    WorkoutSet(
                        id = "set-1",
                        workoutExerciseId = "ex-1",
                        setNumber = 1,
                        exerciseType = ExerciseType.DURATION,
                        targetDurationSeconds = targetSeconds
                    ),
                    WorkoutSet(
                        id = "set-2",
                        workoutExerciseId = "ex-1",
                        setNumber = 2,
                        exerciseType = ExerciseType.DURATION,
                        targetDurationSeconds = targetSeconds
                    )
                )
            )
        )
    )

    private class ManualClock(private var now: Long = 0L) : ElapsedRealtimeClock {
        override fun elapsedRealtimeMillis(): Long = now
        fun advance(millis: Long) { now += millis }
    }

    private object EmptyVisualProvider : ExerciseVisualProvider {
        override fun framesFor(exerciseId: String): List<ExerciseVisual> = emptyList()
    }

    private class HoldUiTestRepository(initial: WorkoutSession) : WorkoutRepository {
        private val session = MutableStateFlow<WorkoutSession?>(initial)
        override suspend fun hasPendingConditionReassessment(profileId: String) = false
        override fun observeActiveSession(): Flow<WorkoutSession?> = session
        override suspend fun getActiveSessionOnce(): WorkoutSession? = session.value
        override suspend fun getSessionById(sessionId: String): WorkoutSession? = session.value
        override fun observeSession(sessionId: String): Flow<WorkoutSession?> = session
        override fun observeCompletedSessions(limit: Int): Flow<List<WorkoutSession>> = flowOf(emptyList())
        override fun observeCompletedWorkoutCount(): Flow<Int> = flowOf(0)
        override fun observeCompletedWorkoutCountInRange(startTimestamp: Long, endTimestampExclusive: Long): Flow<Int> = flowOf(0)
        override suspend fun getRecentCompletedSessions(limit: Int): List<WorkoutSession> = emptyList()
        override suspend fun getRecentSessions(limit: Int): List<WorkoutSession> = emptyList()
        override suspend fun getRecommendationRecords(sessionIds: List<String>) = emptyList<wallcrawl.elopenmike.com.core.model.RecommendationRecord>()
        override suspend fun getCompletedSessionsInRange(startTimestamp: Long, endTimestampExclusive: Long): List<WorkoutSession> = emptyList()
        override suspend fun startWorkoutFromGenerated(
            generated: GeneratedWorkout,
            displayName: String,
            displayRationale: String,
            userProfile: UserProfile,
            recommendation: RecommendationSnapshot?
        ): WorkoutSession = error("Not used")
        override suspend fun startWorkoutFromTemplate(template: WorkoutTemplate, userProfile: UserProfile): WorkoutSession = error("Not used")
        override suspend fun logSetCompletion(setId: String, performance: SetPerformanceInput) {
            SetOutcomeRules.requireValidOutcome(performance)
            val current = session.value ?: return
            session.value = current.copy(
                exercises = current.exercises.map { ex ->
                    ex.copy(
                        sets = ex.sets.map { set ->
                            if (set.id != setId) set else set.copy(
                                completedDurationSeconds = performance.durationSeconds,
                                completedAtTimestamp = performance.completedAtTimestamp,
                                stoppedAtTimestamp = performance.stoppedAtTimestamp,
                                stopReason = performance.stopReason,
                                isCompleted = performance.isCompleted
                            )
                        }
                    )
                }
            )
        }
        override suspend fun completeWorkout(sessionId: String, actualDurationMinutes: Int): WorkoutSummary =
            error("Not used")
        override suspend fun getWorkoutSummary(sessionId: String): WorkoutSummary? = null
        override suspend fun cancelWorkout(sessionId: String) = Unit
    }

    private companion object {
        const val SESSION_ID = "hold-timer-ui-session"
    }
}
