package wallcrawl.elopenmike.com

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.core.content.pm.PackageInfoCompat
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import wallcrawl.elopenmike.com.core.preferences.SharedPreferencesWorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.feature.workout.AndroidRestTimerNotificationBridge
import wallcrawl.elopenmike.com.feature.workout.AndroidTimerAlertFeedback
import wallcrawl.elopenmike.com.feature.workout.ElapsedRealtimeClock
import wallcrawl.elopenmike.com.feature.workout.RestTimerCoordinator
import wallcrawl.elopenmike.com.feature.workout.RestTimerNotificationBridge
import wallcrawl.elopenmike.com.feature.workout.TimerAlertFeedback
import wallcrawl.elopenmike.com.core.exercise.visual.ExercisePlayback
import wallcrawl.elopenmike.com.core.exercise.visual.IllustrationCatalog
import wallcrawl.elopenmike.com.core.ai.FakeWorkoutPlanner
import wallcrawl.elopenmike.com.core.ai.GeneratedWorkoutValidator
import wallcrawl.elopenmike.com.core.ai.PlannerFeatureFlags
import wallcrawl.elopenmike.com.core.ai.ProgramValidator
import wallcrawl.elopenmike.com.core.ai.TrainingProgramStateProvider
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.ai.WorkoutPlanner
import wallcrawl.elopenmike.com.core.database.WallCrawlDatabase
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.LocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineCustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineLocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineProgressRepository
import wallcrawl.elopenmike.com.core.database.repository.ProgressRepository
import wallcrawl.elopenmike.com.core.database.repository.UserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.DeloadRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineDeloadRepository
import wallcrawl.elopenmike.com.core.database.repository.WeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.BundledExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.ExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalizationSource
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalizationStore
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.exercise.visual.WorkoutGuideVisualProvider
import wallcrawl.elopenmike.com.core.exercise.workoutguide.AssetAttributionNoticeReader
import wallcrawl.elopenmike.com.core.exercise.workoutguide.AttributionNoticeSource
import wallcrawl.elopenmike.com.core.exercise.workoutguide.WorkoutGuideCatalogSource
import wallcrawl.elopenmike.com.core.exercise.workoutguide.WorkoutGuideCatalogStore
import wallcrawl.elopenmike.com.core.progress.ProgressCalculator
import wallcrawl.elopenmike.com.core.condition.ConditionSupportStore
import wallcrawl.elopenmike.com.core.condition.ConditionArtworkIdentity

/**
 * Dependency container providing core database, catalog, filter, and deterministic planner instances.
 */
interface AppContainer {
    val database: WallCrawlDatabase
    val userProfileRepository: UserProfileRepository
    val programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository
    val deloadRepository: DeloadRepository
    val workoutRepository: WorkoutRepository
    val workoutHistoryRepository: WorkoutHistoryRepository
    val weeklyDoseLedgerRepository: WeeklyDoseLedgerRepository
    val progressRepository: ProgressRepository
    val workoutTemplateRepository: WorkoutTemplateRepository
    val customExerciseRepository: CustomExerciseRepository
    val localDataBackupRepository: LocalDataBackupRepository
    val bundledExerciseCatalog: ExerciseCatalog
    val exerciseCatalog: ExerciseCatalog
    val exerciseLocalizationSource: ExerciseLocalizationSource
    val exerciseVisualProvider: ExerciseVisualProvider
    val exerciseFilter: ExerciseFilter
    val workoutPlanner: WorkoutPlanner
    val programValidator: ProgramValidator
    val workoutGenerationContextBuilder: WorkoutGenerationContextBuilder
    val workoutHistoryAnalyzer: WorkoutHistoryAnalyzer
    val progressCalculator: ProgressCalculator
    val workoutGuideCatalogSource: WorkoutGuideCatalogSource
    val attributionNoticeSource: AttributionNoticeSource
    val conditionSupportStore: ConditionSupportStore
    val workoutTimerPreferencesRepository: WorkoutTimerPreferencesRepository
    val restTimerCoordinator: RestTimerCoordinator
    val timerAlertFeedback: TimerAlertFeedback
    val restTimerNotificationBridge: RestTimerNotificationBridge
}

class DefaultAppContainer(private val context: Context) : AppContainer {
    /**
     * One gate shared by every repository that writes user-owned rows.
     *
     * Deleting or restoring all local data has to beat the ordinary writes it races, so the
     * destructive operations and the profile and template writers take the same lock rather
     * than each guarding only itself.
     */
    private val localDataWriteGate = Mutex()

    private val workoutGuideCatalogStore: WorkoutGuideCatalogStore by lazy {
        WorkoutGuideCatalogStore(context.assets)
    }

    override val workoutGuideCatalogSource: WorkoutGuideCatalogSource
        get() = workoutGuideCatalogStore

    override val conditionSupportStore: ConditionSupportStore by lazy {
        ConditionSupportStore(context.assets, bundledExerciseCatalog, prepareArtworkIdentity = { ids ->
            ConditionArtworkIdentity.prepare(ids, exerciseVisualProvider) { path ->
                context.assets.open(path).use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= 4 * 1024 * 1024) { "Oversized artwork asset." }
                    bytes
                }
            }
        })
    }

    override val attributionNoticeSource: AttributionNoticeSource by lazy {
        AssetAttributionNoticeReader(context.assets)
    }

    override val database: WallCrawlDatabase by lazy {
        WallCrawlDatabase.getInstance(context)
    }

    override val userProfileRepository: UserProfileRepository by lazy {
        OfflineUserProfileRepository(
            userProfileDao = database.userProfileDao(),
            localDataWriteGate = localDataWriteGate,
            conditionReassessmentDao = database.conditionReassessmentDao(),
            conditionSupport = { conditionSupportStore.load() },
            exerciseCatalog = bundledExerciseCatalog
        )
    }

    override val workoutRepository: WorkoutRepository by lazy {
        OfflineWorkoutRepository(
            sessionDao = database.workoutSessionDao(),
            setDao = database.workoutSetDao(),
            localDataWriteGate = localDataWriteGate,
            conditionSupport = { conditionSupportStore.load() },
            exerciseCatalog = exerciseCatalog,
            generationContext = { intent, index -> workoutGenerationContextBuilder.build(intent, index) },
            generationContextInTransaction = { intent, index, read, support ->
                workoutGenerationContextBuilder.buildInTransaction(intent, index, read, support)
            },
            generationContextWithOverrides = { intent, index, overrides ->
                workoutGenerationContextBuilder.build(intent, index, overrides)
            },
            generationContextInTransactionWithOverrides = { intent, index, overrides, read, support ->
                workoutGenerationContextBuilder.buildInTransaction(intent, index, read, support, overrides)
            },
            validateGenerated = { workout, generation -> programValidator.validate(workout, generation, allowRepair = false) },
            programValidator = programValidator
        )
    }

    override val workoutHistoryRepository: WorkoutHistoryRepository by lazy {
        OfflineWorkoutHistoryRepository(database, localDataWriteGate)
    }

    override val programRepository: wallcrawl.elopenmike.com.core.database.repository.ProgramRepository by lazy {
        wallcrawl.elopenmike.com.core.database.repository.OfflineProgramRepository(database, localDataWriteGate)
    }

    override val deloadRepository: DeloadRepository by lazy {
        OfflineDeloadRepository(
            deloadPreferencesDao = database.deloadPreferencesDao(),
            localDataWriteGate = localDataWriteGate
        )
    }

    /**
     * Reconstructs the weekly dose ledger from completed history for the production reviewed
     * eligibility, prescription, and validation path.
     */
    override val weeklyDoseLedgerRepository: WeeklyDoseLedgerRepository by lazy {
        OfflineWeeklyDoseLedgerRepository(
            historyDao = database.completedWorkoutHistoryDao(),
            ledgerStateDao = database.weeklyDoseLedgerStateDao(),
            catalogSource = workoutGuideCatalogSource
        )
    }

    override val progressRepository: ProgressRepository by lazy {
        OfflineProgressRepository(
            database = database,
            catalogSource = workoutGuideCatalogSource,
            ledgerRepository = weeklyDoseLedgerRepository,
            localDataWriteGate = localDataWriteGate,
            calculator = progressCalculator
        )
    }

    override val workoutTemplateRepository: WorkoutTemplateRepository by lazy {
        OfflineWorkoutTemplateRepository(
            templateDao = database.workoutTemplateDao(),
            exerciseCatalog = exerciseCatalog,
            localDataWriteGate = localDataWriteGate
        )
    }

    override val customExerciseRepository: CustomExerciseRepository by lazy {
        OfflineCustomExerciseRepository(
            database = database,
            localDataWriteGate = localDataWriteGate
        )
    }

    /**
     * Owns user-driven export, restore, and deletion across every table.
     *
     * Provenance is read from the installed package and the loaded catalog, so an archive
     * records the build and catalog that produced it without adding a build-time constant
     * that could drift. An unavailable catalog snapshot simply omits the commit; it never
     * blocks an export.
     */
    override val localDataBackupRepository: LocalDataBackupRepository by lazy {
        val packageInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        OfflineLocalDataBackupRepository(
            backupDao = database.localDataBackupDao(),
            appVersionName = packageInfo?.versionName ?: UNKNOWN_APP_VERSION,
            appVersionCode = packageInfo?.let(PackageInfoCompat::getLongVersionCode) ?: 0L,
            catalogCommit = {
                workoutGuideCatalogStore.currentSnapshot()?.catalogVersion
            },
            localDataWriteGate = localDataWriteGate
        )
    }

    override val exerciseLocalizationSource: ExerciseLocalizationSource by lazy {
        ExerciseLocalizationStore(context.assets)
    }

    override val bundledExerciseCatalog: ExerciseCatalog by lazy {
        BundledExerciseCatalog(workoutGuideCatalogStore, exerciseLocalizationSource)
    }

    override val exerciseCatalog: ExerciseCatalog by lazy {
        CompositeExerciseCatalog(
            bundled = bundledExerciseCatalog,
            observeCustomExercises = customExerciseRepository::observeActiveExercises,
            getCustomExerciseById = customExerciseRepository::getActiveExerciseById,
            localizationSource = exerciseLocalizationSource
        )
    }

    override val exerciseVisualProvider: ExerciseVisualProvider by lazy {
        WorkoutGuideVisualProvider(
            workoutGuideCatalogStore,
            IllustrationCatalog {
                withContext(Dispatchers.IO) {
                    context.assets.open("exercise-illustrations/index.json").bufferedReader().use { it.readText() }
                }
            },
            ExercisePlayback {
                context.assets.open("exercise-playback.json").bufferedReader().use { it.readText() }
            }
        )
    }

    override val exerciseFilter: ExerciseFilter by lazy {
        ExerciseFilter()
    }

    override val workoutPlanner: WorkoutPlanner by lazy {
        FakeWorkoutPlanner()
    }

    /**
     * Whole-program validation for every automatic recommendation.
     *
     * The structural validator is private: it exists only as the piece this composes, so
     * exposing it on the container would offer a second, weaker way to check a plan. The
     * defaults are the same `STATE_BASED_DOSE_EFFORT_REST_V2` values the prescription policy
     * uses, so the allowance a plan is checked against is the one it was built under.
     */
    override val programValidator: ProgramValidator by lazy {
        ProgramValidator(GeneratedWorkoutValidator(bundledExerciseCatalog))
    }

    override val workoutGenerationContextBuilder: WorkoutGenerationContextBuilder by lazy {
        WorkoutGenerationContextBuilder(
            userProfileRepository = userProfileRepository,
            workoutRepository = workoutRepository,
            exerciseCatalog = bundledExerciseCatalog,
            exerciseFilter = exerciseFilter,
            historyAnalyzer = workoutHistoryAnalyzer,
            plannerFeatureFlags = PlannerFeatureFlags.PRODUCTION,
            trainingProgramStateProvider = TrainingProgramStateProvider(
                weeklyDoseLedgerRepository = weeklyDoseLedgerRepository
            ),
            // Read from the already-loaded snapshot, so recording the catalog a plan was
            // built against never forces asset I/O on the generation path.
            catalogVersion = {
                workoutGuideCatalogStore.currentSnapshot()?.catalogVersion
            },
            deloadRepository = deloadRepository,
            programRepository = programRepository,
            conditionSupport = { conditionSupportStore.load() }
        )
    }

    override val workoutHistoryAnalyzer: WorkoutHistoryAnalyzer by lazy {
        WorkoutHistoryAnalyzer()
    }

    override val progressCalculator: ProgressCalculator by lazy {
        ProgressCalculator()
    }

    override val workoutTimerPreferencesRepository: WorkoutTimerPreferencesRepository by lazy {
        SharedPreferencesWorkoutTimerPreferencesRepository(context)
    }

    override val restTimerCoordinator: RestTimerCoordinator by lazy {
        RestTimerCoordinator(ElapsedRealtimeClock.System)
    }

    override val timerAlertFeedback: TimerAlertFeedback by lazy {
        AndroidTimerAlertFeedback(context)
    }

    override val restTimerNotificationBridge: RestTimerNotificationBridge by lazy {
        AndroidRestTimerNotificationBridge(context)
    }

    private companion object {
        const val UNKNOWN_APP_VERSION = "unknown"
    }
}

class WallCrawlApplication : Application() {
    lateinit var container: AppContainer

    private val startedActivities = AtomicInteger(0)

    /** True while at least one Activity of this process is in the started/foreground state. */
    val isAppInForeground: Boolean
        get() = startedActivities.get() > 0

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities.incrementAndGet()
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
