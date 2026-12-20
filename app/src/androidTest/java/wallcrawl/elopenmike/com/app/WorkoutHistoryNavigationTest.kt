package wallcrawl.elopenmike.com.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.AppContainer
import wallcrawl.elopenmike.com.DefaultAppContainer
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ai.PlannerFeatureFlags
import wallcrawl.elopenmike.com.core.ai.TrainingProgramStateProvider
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.database.WallCrawlDatabase
import wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.repository.OfflineDeloadRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineLocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineProgressRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.ThemePreference
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme
import wallcrawl.elopenmike.com.test.hasLiveRegion

@RunWith(AndroidJUnit4::class)
class WorkoutHistoryNavigationTest {
    private val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: WallCrawlDatabase
    private lateinit var container: AppContainer
    private lateinit var navigation: NavHostController
    private lateinit var restoration: StateRestorationTester
    // When set, a template start waits for it, so the library can be seen mid-start.
    private var startGate: CompletableDeferred<Unit>? = null
    // Starts the list accepted (its first act is reading the template, before it suspends),
    // and those the workout repository has answered.
    private val startsAccepted = java.util.concurrent.atomic.AtomicInteger()
    private val startsFinished = java.util.concurrent.atomic.AtomicInteger()

    // Compose and navigation ViewModels must stop observing Room before it is closed.
    @get:Rule val rules = RuleChain.outerRule(object : ExternalResource() {
        override fun after() {
            if (::database.isInitialized) database.close()
        }
    }).around(compose).around(object : ExternalResource() {
        // A test can end mid-transition; disposing a composition that is still recomposing
        // crashed Compose's slot table on CI, so each test settles before the screen is torn down.
        override fun after() = compose.waitForIdle()
    })

    @Before fun setup() = runBlocking {
        context.getSharedPreferences(wallcrawl.elopenmike.com.app.TODAY_PREFS, android.content.Context.MODE_PRIVATE).edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, WallCrawlDatabase::class.java).build()
        val gate = Mutex()
        val assets = DefaultAppContainer(context)
        container = object : AppContainer by assets {
            override val database = this@WorkoutHistoryNavigationTest.database
            override val userProfileRepository = OfflineUserProfileRepository(database.userProfileDao(), gate)
            private val offlineWorkouts = OfflineWorkoutRepository(
                database.workoutSessionDao(), database.workoutSetDao()
            )
            override val workoutRepository = object :
                wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository by offlineWorkouts {
                override suspend fun startWorkoutFromTemplate(
                    template: wallcrawl.elopenmike.com.core.model.WorkoutTemplate,
                    userProfile: UserProfile
                ): wallcrawl.elopenmike.com.core.model.WorkoutSession {
                    startGate?.await()
                    return offlineWorkouts.startWorkoutFromTemplate(template, userProfile)
                        .also { startsFinished.incrementAndGet() }
                }
            }
            override val workoutHistoryRepository = OfflineWorkoutHistoryRepository(database, gate)
            override val programRepository = wallcrawl.elopenmike.com.core.database.repository.OfflineProgramRepository(database, gate)
            override val deloadRepository = OfflineDeloadRepository(database.deloadPreferencesDao(), gate)
            // In-memory too, so the template tests below never read the device's own data.
            private val offlineTemplates = wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutTemplateRepository(
                database.workoutTemplateDao(), exerciseCatalog, gate
            )
            override val workoutTemplateRepository = object :
                wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository by offlineTemplates {
                override suspend fun getTemplate(templateId: String) =
                    offlineTemplates.getTemplate(templateId.also { startsAccepted.incrementAndGet() })
            }
            override val weeklyDoseLedgerRepository = OfflineWeeklyDoseLedgerRepository(
                database.completedWorkoutHistoryDao(), database.weeklyDoseLedgerStateDao(),
                workoutGuideCatalogSource
            )
            override val progressRepository = OfflineProgressRepository(
                database, workoutGuideCatalogSource, weeklyDoseLedgerRepository, gate
            )
            override val localDataBackupRepository = OfflineLocalDataBackupRepository(
                database.localDataBackupDao(), "test", 1L, { null }, gate
            )
            override val workoutGenerationContextBuilder = WorkoutGenerationContextBuilder(
                userProfileRepository, workoutRepository, exerciseCatalog, exerciseFilter,
                workoutHistoryAnalyzer, plannerFeatureFlags = PlannerFeatureFlags.PRODUCTION,
                trainingProgramStateProvider = TrainingProgramStateProvider(weeklyDoseLedgerRepository),
                deloadRepository = deloadRepository,
                programRepository = programRepository
            )
        }
        container.userProfileRepository.saveProfile(UserProfile(onboardingCompleted = true))
        repeat(25) { index -> seed("history-$index", index) }
    }

    @Test fun leavingAndResumingRestoresTheSetDraftAndLogsItOnce() = runBlocking {
        val profile = container.userProfileRepository.getUserProfile().first()
        assertThat(profile.preferredUnit).isEqualTo(WeightUnit.LBS)
        val template = WorkoutTemplate(
            name = "Upper body",
            weightUnit = WeightUnit.LBS,
            exercises = listOf(PlannedExercise("dumbbell-bench-press", ExercisePrescription(
                exerciseType = ExerciseType.WEIGHT_REPS, targetSets = 3,
                repRange = RepRange(8, 8), targetWeight = 70.0
            )))
        )
        val id = container.workoutRepository.startWorkoutFromTemplate(template, profile).id
        val resume = context.getString(R.string.guided_train_resume)
        val log = context.getString(R.string.guided_log_set)
        show()
        fun tap(label: String) {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty() }
            val button = compose.onNodeWithText(label)
            if (compose.onAllNodes(hasText(label) and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) {
                button.performScrollTo()
            }
            button.performClick()
        }
        tap(resume)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(log)).fetchSemanticsNodes().isNotEmpty() }
        val demo = context.getString(R.string.guided_expand_demo, "Dumbbell Bench Press")
        val inline = compose.onNodeWithContentDescription(demo)
        val inlineHeight = inline.fetchSemanticsNode().size.height
        val windowWidth = compose.onRoot().fetchSemanticsNode().size.width
        inline.performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Frame", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertThat(compose.onNode(isDialog()).fetchSemanticsNode().size.width).isEqualTo(windowWidth)
        val expanded = context.getString(R.string.illustration_content_description, "Dumbbell Bench Press")
        assertThat(compose.onNodeWithContentDescription(expanded).fetchSemanticsNode().size.height).isGreaterThan(inlineHeight)
        tap(context.getString(R.string.action_close))
        capture("guided-session")
        val plus = context.getString(R.string.set_field_increase_accessibility, context.getString(R.string.set_field_reps), "1")
        compose.onNodeWithContentDescription(plus).performScrollTo().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.guided_leave_workout)).performClick()
        tap(context.getString(R.string.guided_resume_later))
        compose.waitUntil { navigation.currentDestination?.route == AppRoutes.TODAY }
        restoration.emulateSavedInstanceStateRestore()
        tap(resume)
        tap(log)
        compose.waitUntil(10_000) {
            runBlocking { container.workoutRepository.getSessionById(id)?.completedSetsCount == 1 }
        }
        val sets = checkNotNull(container.workoutRepository.getSessionById(id)).exercises.single().sets
        assertThat(sets.first().completedReps).isEqualTo(9)
        assertThat(sets.first().completedWeight).isEqualTo(70.0)
        val unitLabel = context.getString(R.string.set_field_with_unit, context.getString(R.string.set_field_load), WeightUnit.LBS.symbol)
        listOf("2.5", "1").forEach { step ->
            compose.onNodeWithContentDescription(context.getString(R.string.guided_change_step, unitLabel, step))
                .performScrollTo().performClick()
        }
        val increaseLoad = context.getString(R.string.set_field_increase_accessibility, context.getString(R.string.set_field_load), "2")
        compose.onNodeWithContentDescription(increaseLoad).performScrollTo().performClick()
        compose.onNodeWithText("70.1").assertIsDisplayed()
        compose.onNodeWithText(log).performScrollTo().assertIsDisplayed()
        capture("guided-session-fine")
    }

    @Test fun databaseRemainsOpenUntilCompositionIsDisposed() {
        compose.setContent {
            DisposableEffect(Unit) {
                onDispose { assertThat(database.isOpen).isTrue() }
            }
        }
        compose.waitForIdle()
    }

    @Test fun aDoubleTapOnCreateWorkoutOpensOneEditor() {
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.WORKOUT_TEMPLATES }
        // The button belongs to the empty state, which appears once the library has loaded.
        val createLabel = context.getString(R.string.templates_action_create)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(createLabel)).fetchSemanticsNodes().size == 1
        }
        val create = compose.onNodeWithText(createLabel)
        // Both taps land before a frame, as a fast double tap does during the transition.
        compose.mainClock.autoAdvance = false
        create.performClick()
        create.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(navigation.currentBackStack.value.count { it.destination.route == AppRoutes.TEMPLATE_NEW })
                .isEqualTo(1)
        }
    }

    @Test fun aDoubleTapOnTheLibraryBackArrowLeavesOnce() {
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.WORKOUT_TEMPLATES }
        compose.waitForIdle()
        val back = compose.onNodeWithContentDescription(context.getString(R.string.action_back))
        // Both taps land before a frame, as a fast double tap does during the transition.
        compose.mainClock.autoAdvance = false
        back.performClick()
        back.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle { assertThat(navigation.currentDestination?.route).isEqualTo(AppRoutes.TODAY) }
    }

    @Test fun whileAStartIsInFlightNothingElseInTheLibraryOpens() {
        val gate = CompletableDeferred<Unit>()
        startGate = gate
        saveNavTemplate()
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.template_action_start)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.template_action_start)).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.template_action_starting)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.template_action_starting)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(context.getString(R.string.templates_create_content_description))
            .assertIsNotEnabled()
        compose.onNodeWithContentDescription(context.getString(R.string.action_edit)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(context.getString(R.string.template_action_more)).assertIsNotEnabled()
        // Leaving now would cancel a start that may already have written its session.
        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).assertIsNotEnabled()
        androidx.test.espresso.Espresso.pressBack()
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(navigation.currentDestination?.route).isEqualTo(AppRoutes.WORKOUT_TEMPLATES)
        }

        gate.complete(Unit)
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.ACTIVE_WORKOUT }
    }

    @Test fun aStartThatFinishesAfterRecreationOpensTheWorkoutThroughTheNewNavigator() {
        val gate = CompletableDeferred<Unit>()
        startGate = gate
        saveNavTemplate()
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.template_action_start)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.template_action_start)).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.template_action_starting)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // A rotation mid-start: the composition and its navigator are rebuilt, the list's
        // ViewModel and its running start are not.
        restoration.emulateSavedInstanceStateRestore()
        gate.complete(Unit)
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.ACTIVE_WORKOUT }
        compose.runOnIdle {
            assertThat(navigation.currentBackStack.value.count { it.destination.route == AppRoutes.ACTIVE_WORKOUT })
                .isEqualTo(1)
        }
    }

    @Test fun startingATemplateAgainDuringTheTransitionOpensOneWorkout() {
        saveNavTemplate()
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.WORKOUT_TEMPLATES }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.template_action_start)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val start = compose.onNodeWithText(context.getString(R.string.template_action_start))
        start.performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.ACTIVE_WORKOUT }
        // The list is still composed while the transition runs; its start button is enabled
        // again once the first start returned.
        // The second start is held until the list has left composition, the slowest case:
        // a start that finished then would have nobody on screen to consume it.
        val second = CompletableDeferred<Unit>()
        startGate = second
        compose.mainClock.autoAdvance = false
        // Flush the recomposition that unlocks the Start button after onStartHandled(), while
        // the list is still composed in its exit transition.
        repeat(5) {
            if (compose.onAllNodes(hasText(context.getString(R.string.template_action_start)) and isEnabled())
                    .fetchSemanticsNodes().isEmpty()
            ) {
                compose.mainClock.advanceTimeByFrame()
            }
        }
        start.assertIsEnabled()
        start.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        second.complete(Unit)
        // The repository answers off the main thread, where idling does not reach. A start
        // that got through was counted the moment it was tapped, so it is waited for here.
        compose.waitUntil(10_000) { startsFinished.get() == startsAccepted.get() }
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(navigation.currentBackStack.value.count { it.destination.route == AppRoutes.ACTIVE_WORKOUT })
                .isEqualTo(1)
        }
        // Back reaches the list and stays there: the tap during the transition left no
        // started session behind to send the user forward again.
        compose.runOnIdle { navigation.popBackStack() }
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(navigation.currentDestination?.route).isEqualTo(AppRoutes.WORKOUT_TEMPLATES)
        }
    }

    @Test fun aRefusedStartIsAnnouncedAndOpeningTheEditorClearsIt() {
        runBlocking {
            // Written beneath the repository, as a template saved before units were recorded.
            database.workoutTemplateDao().replaceTemplate(
                wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateEntity(
                    id = "legacy", name = "Legacy", notes = "",
                    createdAtTimestamp = 1L, updatedAtTimestamp = 1L, weightUnit = null
                ),
                listOf(
                    wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateExerciseEntity(
                        templateId = "legacy", orderIndex = 0, exerciseId = "barbell-back-squat",
                        exerciseType = wallcrawl.elopenmike.com.core.model.ExerciseType.WEIGHT_REPS,
                        targetSets = 3, targetRepMin = 5, targetRepMax = 8, targetWeight = 100.0,
                        targetAssistanceWeight = null, targetDurationSeconds = null,
                        targetDistanceMeters = null, restSeconds = 90, notes = ""
                    )
                )
            )
        }
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.WORKOUT_TEMPLATES) }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.WORKOUT_TEMPLATES }
        val startLabel = context.getString(R.string.template_action_start)
        // The list loads from Room after navigation settles.
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(startLabel)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(startLabel).performClick()
        val message = context.getString(R.string.template_error_unit_unconfirmed)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(message)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(
            hasText(message).and(hasLiveRegion())
        ).assertExists()

        compose.onNodeWithContentDescription(context.getString(R.string.action_edit)).performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.TEMPLATE_EDIT }
        compose.runOnIdle { navigation.popBackStack() }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.WORKOUT_TEMPLATES }
        compose.onAllNodes(hasText(message)).assertCountEquals(0)
    }

    @Test fun progressMenuOpensFullHistoryAndBackReturnsToCharts() {
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.PROGRESS) }
        openProgressMenu(context)
        compose.onNodeWithText(context.getString(R.string.history_title)).performClick()
        val name = "Recorded workout 24"
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(name))
        capture("history-progress-en")
        compose.onNodeWithText(name).performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == "history/{sessionId}" }
        assertThat(navigation.currentBackStackEntry?.arguments?.getString("sessionId"))
            .isEqualTo("history-24")
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 24")).fetchSemanticsNodes().isNotEmpty()
        }
        capture("history-detail-en")
        compose.runOnIdle { navigation.popBackStack() }
        assertThat(navigation.currentDestination?.route).isEqualTo(AppRoutes.HISTORY)
        compose.runOnIdle { navigation.popBackStack() }
        assertThat(navigation.currentDestination?.route).isEqualTo(AppRoutes.PROGRESS)
    }

    @Test fun progressChartDisplaysRecordedWorkingSets(): Unit = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val locale = if (arguments.getString("progressChartLocale") == "es") Locale.forLanguageTag("es-MX") else Locale.ENGLISH
        val theme = if (arguments.getString("progressChartTheme") == "light") ThemePreference.LIGHT else ThemePreference.DARK
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
        })
        val today = System.currentTimeMillis() - 60_000L
        // An all-time read includes an old session beyond the legacy Trends screen's 52 weeks.
        listOf(490 to 60.0, 340 to 65.0, 185 to 65.0, 90 to 70.0, 30 to 75.0, 0 to 80.0)
            .forEachIndexed { index, (daysAgo, pounds) ->
                seedWorkingSet("bench-$index", "Bench workout $index", today - daysAgo * DAY,
                    listOf(8, 8, 10, 9, 8, 10)[index], pounds)
            }
        show(locale, theme)
        compose.runOnIdle { navigation.navigate(AppRoutes.PROGRESS) }
        val chart = hasTestTag("exercise-history-chart")
        val allTime = localized.getString(R.string.history_chart_all)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(allTime)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(allTime).performClick()
        val count = localized.resources.getQuantityString(R.plurals.history_chart_sessions, 6, "6")
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(count)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("80 lb") and hasAnyAncestor(chart)).assertExists()
        capture("progress-chart-${locale.language}-${theme.name.lowercase(Locale.ROOT)}")
        compose.onNodeWithContentDescription(localized.getString(R.string.history_chart_previous)).performClick()
        compose.onNode(hasText("75 lb") and hasAnyAncestor(chart)).assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("75 lb") and hasAnyAncestor(chart)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun anAnalyticsObservationOpensThatExactWorkoutAndTheFilterSurvivesRecreation() = runBlocking {
        val now = System.currentTimeMillis()
        seedWorkingSet("analytics-older", "Analytics push older", now - 9 * DAY, 10)
        seedWorkingSet("analytics-newer", "Analytics push newer", now - 60_000L, 12)
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.PROGRESS) }
        openTrends(context)

        selectPushUpScope()
        restoration.emulateSavedInstanceStateRestore()
        // Bounded saved state: the selection, not the chart, returns after recreation.
        scrollProgressTo(hasText(context.getString(R.string.analytics_shape_bodyweight)))
        scrollProgressTo(hasText("Analytics push older", substring = true))
        compose.onNode(hasText("Analytics push older", substring = true)).performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.HISTORY_DETAIL }
        assertThat(navigation.currentBackStackEntry?.arguments?.getString("sessionId")).isEqualTo("analytics-older")
        compose.runOnIdle { navigation.popBackStack() }
        scrollProgressTo(hasText(context.getString(R.string.analytics_choose_exercise, "Push-up")))
    }

    @Test fun anAnalyticsWeekListsItsContributorsAndEachOpensItsOwnWorkout() = runBlocking {
        // Earlier weeks give the documentation screenshot a real chart; only this week is asserted.
        listOf(3 to 8, 2 to 10, 1 to 9).forEach { (weeksAgo, reps) ->
            seedWorkingSet("analytics-week-$weeksAgo", "Push-ups week $weeksAgo", insideWeek(weeksAgo), reps)
        }
        seedWorkingSet("analytics-this-week", "Analytics push this week", insideWeek(0), 12)
        show(theme = ThemePreference.LIGHT)
        compose.runOnIdle { navigation.navigate(AppRoutes.PROGRESS) }
        openTrends(context)

        scrollProgressTo(androidx.compose.ui.test.hasContentDescription("Bar chart of", substring = true))
        capture("progress-analytics-en")
        scrollProgressTo(hasText("(this week so far)", substring = true))
        compose.onNode(hasText("(this week so far)", substring = true)).performClick()
        scrollProgressTo(hasText("Analytics push this week", substring = true))
        capture("progress-analytics-week-en")
        compose.onNode(hasText("Analytics push this week", substring = true)).performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.HISTORY_DETAIL }
        assertThat(navigation.currentBackStackEntry?.arguments?.getString("sessionId")).isEqualTo("analytics-this-week")
    }

    @Test fun spanishDarkExercisePerformanceComparesRecordedWorkoutsFromRoom() = runBlocking {
        listOf(3 to 8, 2 to 10, 1 to 11).forEach { (weeksAgo, reps) ->
            seedWorkingSet("es-week-$weeksAgo", "Flexiones semana $weeksAgo", insideWeek(weeksAgo), reps)
        }
        seedWorkingSet("es-this-week", "Flexiones de hoy", insideWeek(0), 12)
        show(locale = Locale.forLanguageTag("es-MX"), theme = ThemePreference.DARK)
        compose.runOnIdle { navigation.navigate(AppRoutes.PROGRESS) }
        val spanish = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag("es-MX")))
        })
        openTrends(spanish)
        val chip = spanish.getString(R.string.analytics_scope_exercise)
        scrollProgressTo(hasText(chip))
        compose.onNodeWithText(chip).performClick()
        val item = androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isPopup()) and hasText("Flexión de brazos")
        compose.waitUntil(10_000) { compose.onAllNodes(item).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(item).performClick()
        scrollProgressTo(hasText(spanish.getString(R.string.analytics_shape_bodyweight)))
        // Earliest 8 reps against the latest 12: a recorded difference, never a percentage.
        scrollProgressTo(hasText("+4 reps", substring = true))
        capture("progress-analytics-performance-es")
    }

    /**
     * A completion inside the calendar week [weeksAgo] before the current one, independent of the
     * wall-clock time, so a Monday-morning or DST-week run cannot move a seed into another week.
     * In the current week it is a minute ago, or the week's first second if the week began under a minute ago.
     */
    private fun insideWeek(weeksAgo: Int): Long {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneId.systemDefault()
        val current = wallcrawl.elopenmike.com.core.model.TrainingWeek.containing(java.time.Instant.ofEpochMilli(now), zone)
        if (weeksAgo == 0) return maxOf(current.startEpochMillis + 1_000L, now - 60_000L)
        return wallcrawl.elopenmike.com.core.model.TrainingWeek
            .startingOn(current.startEpochDay - 7L * weeksAgo, zone).startEpochMillis + 12 * 3_600_000L
    }

    private fun openProgressMenu(localized: android.content.Context) {
        val label = localized.getString(R.string.progress_more_options)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(label).performClick()
    }

    private fun openTrends(localized: android.content.Context) {
        openProgressMenu(localized)
        compose.onNodeWithText(localized.getString(R.string.guided_progress_trends)).performClick()
        compose.waitUntil { navigation.currentDestination?.route == AppRoutes.TRENDS }
    }

    private fun selectPushUpScope() {
        val chip = context.getString(R.string.analytics_scope_exercise)
        scrollProgressTo(hasText(chip))
        compose.onNodeWithText(chip).performClick()
        val menuItem = androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isPopup()) and hasText("Push-up")
        compose.waitUntil(10_000) { compose.onAllNodes(menuItem).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(menuItem).performClick()
    }

    /** Lazy rows below the fold are not composed, so scroll until the (async) node exists. */
    private fun scrollProgressTo(matcher: androidx.compose.ui.test.SemanticsMatcher) {
        compose.waitUntil(10_000) {
            runCatching { compose.onNode(hasScrollAction()).performScrollToNode(matcher) }.isSuccess
        }
    }

    private suspend fun seedWorkingSet(id: String, name: String, completedAt: Long, reps: Int, pounds: Double? = null) {
        val type = if (pounds == null) ExerciseType.BODYWEIGHT_REPS else ExerciseType.WEIGHT_REPS
        database.workoutSessionDao().insertWorkout(
            WorkoutSessionEntity(
                id, name, completedAt - 600_000L, completedAt, 15, 10, WeightUnit.LBS,
                SessionStatus.COMPLETED, WorkoutOrigin.CUSTOM_TEMPLATE, null, "", ""
            ),
            listOf(WorkoutExerciseEntity(
                id = "$id-exercise", sessionId = id, exerciseId = if (pounds == null) "push-up" else "barbell-bench-press", orderIndex = 0,
                exerciseType = type,
                targetSets = 1, targetRepMin = 8, targetRepMax = 12, targetWeight = null, notes = ""
            )),
            listOf(WorkoutSetEntity(
                id = "$id-set", workoutExerciseId = "$id-exercise", setNumber = 1,
                exerciseType = type,
                targetReps = reps, completedReps = reps, targetWeight = pounds, completedWeight = pounds,
                isCompleted = true, rpe = null, rir = null, completedAtTimestamp = completedAt - 60_000L,
                type = SetType.NORMAL
            ))
        )
    }

    @Test fun directOldDetailSurvivesSavedStateRecreationAndDoesNotWrite() = runBlocking {
        val original = container.workoutRepository.getSessionById("history-0")
        val choice = container.deloadRepository.get()
        show()
        compose.runOnIdle { navigation.navigate("history/history-0") }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            navigation.currentBackStackEntry?.arguments?.getString("sessionId") == "history-0"
        }
        assertThat(container.workoutRepository.getSessionById("history-0")).isEqualTo(original)
        assertThat(container.deloadRepository.get()).isEqualTo(choice)
        assertThat(container.workoutRepository.getActiveSessionOnce()).isNull()
    }

    @Test fun routeKeepsSpecialCharactersInThePersistedId() = runBlocking {
        val id = "archived/session ?#%+á"
        seed(id, 26)
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.historyDetail(id)) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 26")).fetchSemanticsNodes().isNotEmpty()
        }
        assertThat(navigation.currentBackStackEntry?.arguments?.getString("sessionId")).isEqualTo(id)
        assertThat(AppRoutes::class.java.fields.map { it.name }).doesNotContain("WORKOUT_SUMMARY")
    }

    @Test fun listMakesOldWorkoutsReachableBeyondRecentOverview() {
        show()
        compose.runOnIdle { navigation.navigate("history") }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 24")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Older workouts"))
        compose.onNodeWithText("Older workouts").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 4")).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 4")).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Recorded workout 0"))
        capture("history-older-en")
        compose.onNodeWithText("Recorded workout 0").performClick()
        compose.waitUntil(10_000) {
            navigation.currentBackStackEntry?.arguments?.getString("sessionId") == "history-0"
        }
    }

    @Test fun spanishLargeTextDetailUsesRecordedTextInLightTheme() {
        show(Locale.forLanguageTag("es-MX"), ThemePreference.LIGHT, 1.8f)
        compose.runOnIdle { navigation.navigate(AppRoutes.historyDetail("history-0")) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        capture("history-detail-es-large-light")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Stored exercise note"))
        capture("history-exercise-es-large-light")
    }

    @Test fun spanishDetailInDarkThemeUsesTheRealRoomProjection() {
        show(Locale.forLanguageTag("es-MX"), ThemePreference.DARK)
        compose.runOnIdle { navigation.navigate(AppRoutes.historyDetail("history-0")) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        capture("history-detail-es-dark")
    }

    @Test fun deletionWhileDetailIsOpenClearsTheBackStackBeforeRestore() = runBlocking {
        val archive = ByteArrayOutputStream()
        container.localDataBackupRepository.exportTo { archive }
        show()
        compose.runOnIdle { navigation.navigate("history/history-0") }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnUiThread {
            runBlocking { container.localDataBackupRepository.deleteAllLocalData() }
        }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.ONBOARDING }
        assertThat(compose.onAllNodes(hasText("Recorded workout 0")).fetchSemanticsNodes()).isEmpty()
        compose.runOnUiThread {
            runBlocking {
                container.localDataBackupRepository.restoreFrom(ByteArrayInputStream(archive.toByteArray()))
            }
        }
        compose.waitForIdle()
        assertThat(navigation.currentDestination?.route).isNotEqualTo("history/{sessionId}")
    }

    @Test fun completedActiveRouteKeepsDoneFlowWithoutCompletingAgain() = runBlocking {
        val original = container.workoutRepository.getSessionById("history-0")
        show()
        compose.runOnIdle { navigation.navigate(AppRoutes.activeWorkout("history-0")) }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.summary_action_done)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("history-summary-en")
        compose.onNodeWithText(context.getString(R.string.summary_action_done))
            .performScrollTo()
        capture("history-summary-actions-en")
        compose.onNodeWithText(context.getString(R.string.summary_action_done)).performClick()
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.PROGRESS }
        assertThat(container.workoutRepository.getSessionById("history-0")).isEqualTo(original)
    }

    @Test fun archiveRoundTripKeepsLegacyDetailWithoutInventingProvenance() = runBlocking {
        val archive = ByteArrayOutputStream()
        container.localDataBackupRepository.exportTo { archive }
        val restoredDatabase = Room.inMemoryDatabaseBuilder(context, WallCrawlDatabase::class.java).build()
        try {
            val gate = Mutex()
            val backup = OfflineLocalDataBackupRepository(
                restoredDatabase.localDataBackupDao(), "test", 1L, { null }, gate
            )
            backup.restoreFrom(ByteArrayInputStream(archive.toByteArray()))
            val detail = OfflineWorkoutHistoryRepository(restoredDatabase, gate)
                .observeDetail("history-0").first()
            assertThat(detail?.session).isEqualTo(container.workoutRepository.getSessionById("history-0"))
            assertThat(detail?.recommendation).isNull()
        } finally {
            restoredDatabase.close()
        }

        // Explicit opt-in for installed-app lifecycle evidence on a dedicated empty emulator.
        if (InstrumentationRegistry.getArguments().getString("seedHistoryDemo") == "true") {
            val application = context.applicationContext as WallCrawlApplication
            val backup = application.container.localDataBackupRepository
            check(backup.isRestoreAllowed()) { "History demo requires a fresh destination." }
            backup.restoreFrom(ByteArrayInputStream(archive.toByteArray()))
        }
    }

    private fun saveNavTemplate() {
        runBlocking {
            container.workoutTemplateRepository.saveTemplate(
                wallcrawl.elopenmike.com.core.model.WorkoutTemplate(
                    id = "nav-template",
                    name = "Nav template",
                    exercises = listOf(
                        wallcrawl.elopenmike.com.core.model.PlannedExercise(
                            "push-up",
                            wallcrawl.elopenmike.com.core.model.ExercisePrescription(
                                exerciseType = wallcrawl.elopenmike.com.core.model.ExerciseType.BODYWEIGHT_REPS,
                                targetSets = 1,
                                repRange = wallcrawl.elopenmike.com.core.model.RepRange(5, 8)
                            )
                        )
                    )
                )
            )
        }
    }

    private fun show(
        locale: Locale = Locale.ENGLISH,
        theme: ThemePreference = ThemePreference.DARK,
        fontScale: Float = 1f
    ) {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
            this.fontScale = fontScale
        }
        val localized = context.createConfigurationContext(configuration)
        restoration = StateRestorationTester(compose)
        restoration.setContent {
            navigation = rememberNavController()
            CompositionLocalProvider(
                LocalContext provides localized, LocalResources provides localized.resources,
                LocalConfiguration provides configuration,
                LocalDensity provides Density(context.resources.displayMetrics.density, fontScale)
            ) {
                WallCrawlTheme(themePreference = theme) {
                    Box(if (fontScale > 1f) Modifier.width(320.dp) else Modifier) {
                        WallCrawlApp(container, navigation)
                    }
                }
            }
        }
        compose.waitUntil(10_000) { navigation.currentDestination?.route == AppRoutes.TODAY }
    }

    private companion object {
        const val DAY = 24 * 3_600_000L
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureHistoryScreenshots") != "true") return
        compose.waitForIdle()
        val directory = File(context.getExternalFilesDir(null), "history-screenshots")
        check(directory.isDirectory || directory.mkdirs())
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private suspend fun seed(id: String, index: Int) {
        val start = 1_700_000_000_000L + index * 3_600_000L
        val exerciseId = "$id-exercise"
        database.workoutSessionDao().insertWorkout(
            WorkoutSessionEntity(
                id, "Recorded workout $index", start, start + 600_000L,
                15, 10, WeightUnit.KG, SessionStatus.COMPLETED,
                WorkoutOrigin.CUSTOM_TEMPLATE, null, "", "Original notes"
            ),
            listOf(WorkoutExerciseEntity(
                id = exerciseId, sessionId = id, exerciseId = "missing-catalog-id",
                orderIndex = 0, targetSets = 1, targetRepMin = 8, targetRepMax = 12,
                targetWeight = 40.0, notes = "Stored exercise note"
            )),
            listOf(WorkoutSetEntity(
                id = "$id-set", workoutExerciseId = exerciseId, setNumber = 1,
                targetReps = 12, completedReps = 10, targetWeight = 40.0,
                completedWeight = 42.5, isCompleted = true, rpe = null, rir = 3,
                completedAtTimestamp = start + 60_000L, type = SetType.NORMAL
            ))
        )
    }
}
