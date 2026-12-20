package wallcrawl.elopenmike.com.feature.progress

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.ExerciseHistorySnapshot
import wallcrawl.elopenmike.com.core.database.repository.ProgressAnalyticsSnapshot
import wallcrawl.elopenmike.com.core.database.repository.ProgressRepository
import wallcrawl.elopenmike.com.core.database.repository.ProgressSnapshot
import wallcrawl.elopenmike.com.core.model.AnalyticsRange
import wallcrawl.elopenmike.com.core.model.AnalyticsScope
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.ProgressOverview
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class ExerciseProgressRouteTest {
    @get:Rule val compose = createComposeRule()
    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test fun tabsAndWorkoutHistoryAreDirectlyVisibleAndInvokeCallbacks() {
        val historyFlow = MutableStateFlow<ExerciseHistorySnapshot?>(
            ExerciseHistorySnapshot(
                exerciseOptions = emptyList(),
                catalogNames = emptyMap(),
                exerciseId = null,
                preferredUnit = WeightUnit.LBS,
                performance = emptyList()
            )
        )
        val week = TrainingWeek.containing(Instant.parse("2026-09-02T12:00:00Z"), ZoneId.of("UTC"))
        val ledger = WeeklyDoseLedger(
            LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
            week.startEpochDay,
            "UTC",
            "test",
            1,
            emptyMap(),
            emptyMap(),
            emptyMap()
        )
        val progressFlow = MutableStateFlow<ProgressSnapshot?>(
            ProgressSnapshot(
                overview = ProgressOverview(workoutsThisWeek = 2, weeklyGoal = 4),
                preferredUnit = WeightUnit.LBS,
                week = week,
                reviewedDose = ledger,
                previousReviewedDose = ledger
            )
        )
        val repository = object : ProgressRepository {
            override fun observeProgress(now: () -> Instant, zoneId: ZoneId): Flow<ProgressSnapshot?> = progressFlow
            override fun observeAnalytics(
                range: AnalyticsRange,
                scope: AnalyticsScope,
                now: () -> Instant,
                zoneId: ZoneId
            ): Flow<ProgressAnalyticsSnapshot?> = emptyFlow()
            override fun observeExerciseHistory(
                exerciseId: String?,
                now: () -> Instant
            ): Flow<ExerciseHistorySnapshot?> = historyFlow
        }
        val viewModel = ProgressViewModel(repository)
        val opened = mutableListOf<String>()

        compose.setContent {
            WallCrawlTheme {
                ExerciseProgressRoute(
                    viewModel = viewModel,
                    onOpenProfile = { opened += "profile" },
                    onOpenTrain = { opened += "train" },
                    onOpenHistory = { opened += "history" },
                    onOpenTrends = { opened += "trends" },
                    onOpenMuscles = { opened += "muscles" },
                    onOpenActivity = { opened += "activity" }
                )
            }
        }

        compose.onNodeWithText(resources.getString(R.string.progress_tab_lifts)).assertIsDisplayed()
        compose.onNodeWithText(resources.getString(R.string.progress_tab_activity)).assertIsDisplayed().performClick()
        compose.onNodeWithText(resources.getString(R.string.progress_tab_trends)).assertIsDisplayed().performClick()
        compose.onNodeWithText(resources.getString(R.string.progress_tab_muscles)).assertIsDisplayed().performClick()
        compose.onNodeWithText(resources.getString(R.string.history_title)).assertIsDisplayed().performClick()

        // Expanding the section directory reveals the full section links too.
        compose.onNodeWithContentDescription(resources.getString(R.string.progress_more_options)).performClick()
        compose.onNodeWithText(resources.getString(R.string.guided_progress_trends)).assertIsDisplayed().performClick()

        assertThat(opened).containsExactly("activity", "trends", "muscles", "history", "trends").inOrder()
    }

    @Test fun loadingHistoryShowsSkeletonPlaceholder() {
        val repository = object : ProgressRepository {
            override fun observeProgress(now: () -> Instant, zoneId: ZoneId): Flow<ProgressSnapshot?> = emptyFlow()
            override fun observeAnalytics(
                range: AnalyticsRange,
                scope: AnalyticsScope,
                now: () -> Instant,
                zoneId: ZoneId
            ): Flow<ProgressAnalyticsSnapshot?> = emptyFlow()
            override fun observeExerciseHistory(
                exerciseId: String?,
                now: () -> Instant
            ): Flow<ExerciseHistorySnapshot?> = emptyFlow()
        }
        val viewModel = ProgressViewModel(repository)

        compose.setContent {
            WallCrawlTheme {
                ExerciseProgressRoute(
                    viewModel = viewModel,
                    onOpenProfile = {},
                    onOpenTrain = {},
                    onOpenHistory = {},
                    onOpenTrends = {},
                    onOpenMuscles = {},
                    onOpenActivity = {}
                )
            }
        }

        compose.onNodeWithTag(PROGRESS_LOADING_SKELETON_TAG).assertIsDisplayed()
    }
}
