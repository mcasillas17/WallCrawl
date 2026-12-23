package wallcrawl.elopenmike.com.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import wallcrawl.elopenmike.com.feature.progress.ProgressSection
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.feature.program.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlWordmark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import wallcrawl.elopenmike.com.AppContainer
import wallcrawl.elopenmike.com.feature.backup.LocalDataOutcomeEffect
import wallcrawl.elopenmike.com.feature.backup.LocalDataSection
import wallcrawl.elopenmike.com.feature.backup.LocalDataViewModel
import wallcrawl.elopenmike.com.feature.backup.RestoreFromArchiveButton
import wallcrawl.elopenmike.com.feature.credits.CreditsScreen
import wallcrawl.elopenmike.com.feature.credits.CreditsViewModel
import wallcrawl.elopenmike.com.feature.conditions.ConditionReferenceScreen
import wallcrawl.elopenmike.com.feature.exercises.CustomExerciseEditorScreen
import wallcrawl.elopenmike.com.feature.exercises.CustomExerciseEditorViewModel
import wallcrawl.elopenmike.com.feature.exercises.ExercisesScreen
import wallcrawl.elopenmike.com.feature.exercises.ExercisesViewModel
import wallcrawl.elopenmike.com.feature.health.HealthConnectSection
import wallcrawl.elopenmike.com.feature.health.HealthConnectViewModel
import wallcrawl.elopenmike.com.feature.onboarding.OnboardingScreen
import wallcrawl.elopenmike.com.feature.onboarding.OnboardingViewModel
import wallcrawl.elopenmike.com.feature.personalize.PersonalizeScreen
import wallcrawl.elopenmike.com.feature.personalize.PersonalizeViewModel
import wallcrawl.elopenmike.com.feature.reminders.WorkoutRemindersSection
import wallcrawl.elopenmike.com.feature.reminders.WorkoutRemindersViewModel
import wallcrawl.elopenmike.com.feature.welcome.SplashHandoff
import wallcrawl.elopenmike.com.feature.welcome.WelcomeScreen
import wallcrawl.elopenmike.com.feature.profile.ProfileScreen
import wallcrawl.elopenmike.com.feature.profile.ProfileViewModel
import wallcrawl.elopenmike.com.feature.progress.ExerciseProgressRoute
import wallcrawl.elopenmike.com.feature.progress.ProgressScreen
import wallcrawl.elopenmike.com.feature.progress.ProgressViewModel
import wallcrawl.elopenmike.com.feature.today.TodayScreen
import wallcrawl.elopenmike.com.feature.today.TodayViewModel
import wallcrawl.elopenmike.com.feature.templates.TemplateEditorScreen
import wallcrawl.elopenmike.com.feature.templates.TemplateEditorViewModel
import wallcrawl.elopenmike.com.feature.templates.WorkoutTemplatesScreen
import wallcrawl.elopenmike.com.feature.templates.WorkoutTemplatesViewModel
import wallcrawl.elopenmike.com.feature.workout.ActiveWorkoutScreen
import wallcrawl.elopenmike.com.feature.workout.ActiveWorkoutViewModel
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryDetailScreen
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryDetailViewModel
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryListScreen
import wallcrawl.elopenmike.com.feature.history.WorkoutHistoryListViewModel

import androidx.compose.material3.MaterialTheme
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.illustrationVariant
import wallcrawl.elopenmike.com.core.model.IllustrationVariant
import wallcrawl.elopenmike.com.core.ui.adaptive.ADAPTIVE_CONTENT_MAX_WIDTH
import wallcrawl.elopenmike.com.core.ui.adaptive.AdaptiveContentContainer
import wallcrawl.elopenmike.com.core.ui.adaptive.LocalWindowWidthClass
import wallcrawl.elopenmike.com.core.ui.adaptive.WallCrawlWidthClass
import wallcrawl.elopenmike.com.core.ui.components.LocalIllustrationVariant
import wallcrawl.elopenmike.com.core.ui.components.LocalSnackbarHostState
import wallcrawl.elopenmike.com.core.ui.localization.LocalExerciseVocabulary
import wallcrawl.elopenmike.com.core.ui.localization.rememberExerciseVocabulary
import wallcrawl.elopenmike.com.core.widget.AppLaunchRequest

@Composable
fun WallCrawlApp(
    container: AppContainer,
    navController: NavHostController = rememberNavController(),
    profile: UserProfile? = null,
    splashHandoff: SplashHandoff? = null,
    launchRequest: AppLaunchRequest = AppLaunchRequest.None,
    onConsumeLaunchRequest: () -> Unit = {}
) {
    // The profile's onboarding status decides the start destination, so Today is never
    // reachable - and TodayViewModel is never constructed - until onboarding is confirmed
    // complete. A null first emission means the profile hasn't loaded yet.
    val profileState by container.userProfileRepository.getUserProfile().collectAsState(initial = profile)
    val effectiveProfile = profile ?: profileState

    // Catalog text is looked up by canonical id, so the vocabulary is provided once here and
    // re-derived whenever the configuration's locale changes.
    val vocabulary = rememberExerciseVocabulary(container.exerciseLocalizationSource)

    // The welcome screens open on every launch until onboarding is completed. Get Started, or
    // a profile that is already onboarded, moves past them for this session only (saveable, so
    // rotation keeps the user on onboarding). Deleting all data mid-session therefore goes
    // straight to onboarding; the next launch shows the welcome screens again.
    var introPending by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(effectiveProfile?.onboardingCompleted) {
        if (effectiveProfile?.onboardingCompleted == true) introPending = false
    }

    CompositionLocalProvider(
        LocalExerciseVocabulary provides vocabulary,
        LocalIllustrationVariant provides (effectiveProfile?.illustrationVariant ?: IllustrationVariant.MALE)
    ) {
        when (effectiveProfile) {
            null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            else -> {
                WallCrawlAppContent(
                    container = container,
                    navController = navController,
                    startDestination = when {
                        effectiveProfile.onboardingCompleted -> AppRoutes.TODAY
                        introPending -> AppRoutes.WELCOME
                        else -> AppRoutes.ONBOARDING
                    },
                    onIntroFinished = { introPending = false },
                    splashHandoff = splashHandoff,
                    launchRequest = launchRequest,
                    onConsumeLaunchRequest = onConsumeLaunchRequest
                )
            }
        }
    }
}

@Composable
private fun WallCrawlAppContent(
    container: AppContainer,
    navController: NavHostController,
    startDestination: String,
    onIntroFinished: () -> Unit,
    splashHandoff: SplashHandoff?,
    launchRequest: AppLaunchRequest,
    onConsumeLaunchRequest: () -> Unit
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    // The application context's resolver outlives any single screen, so an export or a
    // restore keeps running across a rotation instead of losing the document it opened.
    val contentResolver = LocalContext.current.applicationContext.contentResolver
    // Today's chosen mode and workout variant, kept across relaunches. It describes the
    // local data, so it is forgotten whenever that data is deleted or replaced.
    val appContext = LocalContext.current.applicationContext
    val todayPrefs = remember(appContext) { appContext.getSharedPreferences(TODAY_PREFS, android.content.Context.MODE_PRIVATE) }

    val personalizePrefs = remember(appContext) { appContext.getSharedPreferences("personalize_prompt", android.content.Context.MODE_PRIVATE) }
    fun openPersonalize() { navController.navigate(AppRoutes.PERSONALIZE) { launchSingleTop = true } }

    var savedWorkoutId by rememberSaveable { mutableStateOf<String?>(null) }
    var autoStartTodayWorkout by rememberSaveable { mutableStateOf(false) }

    fun openWorkout(sessionId: String) {
        val resume = savedWorkoutId == sessionId
        if (!resume && savedWorkoutId != null) navController.clearBackStack(AppRoutes.ACTIVE_WORKOUT)
        navController.navigate(AppRoutes.activeWorkout(sessionId)) {
            launchSingleTop = true
            restoreState = resume
        }
        savedWorkoutId = null
    }

    fun clearSavedDestinations() {
        (Screen.bottomNavItems + Screen.Profile).forEach { navController.clearBackStack(it.route) }
        navController.clearBackStack(AppRoutes.ACTIVE_WORKOUT)
        savedWorkoutId = null
        todayPrefs.edit().clear().apply()
        // A dismissal belongs to the data it was made on, so it goes with that data too.
        personalizePrefs.edit().clear().apply()
    }

    fun openRoot(screen: Screen) {
        navController.navigate(screen.route) {
            popUpTo(AppRoutes.TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /**
     * Returns to first-run onboarding with nothing behind it.
     *
     * The graph's start destination was chosen when the app launched, so after deleting
     * every local record the back stack has to be replaced rather than merely added to.
     */
    fun restartAtOnboarding() {
        clearSavedDestinations()
        navController.navigate(AppRoutes.ONBOARDING) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    LaunchedEffect(startDestination, currentRoute) {
        if (startDestination == AppRoutes.ONBOARDING &&
            currentRoute != null && currentRoute != AppRoutes.ONBOARDING && currentRoute != AppRoutes.WELCOME
        ) {
            restartAtOnboarding()
        }
    }

    fun openTodayAfterRestore() {
        clearSavedDestinations()
        navController.navigate(AppRoutes.TODAY) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    LaunchedEffect(launchRequest, startDestination) {
        if (launchRequest == AppLaunchRequest.None) return@LaunchedEffect
        onConsumeLaunchRequest()
        if (startDestination != AppRoutes.TODAY) return@LaunchedEffect
        val activeSession = runCatching { container.workoutRepository.getActiveSessionOnce() }.getOrNull()
        when (launchRequest) {
            is AppLaunchRequest.ResumeWorkout -> {
                if (activeSession != null) {
                    openWorkout(activeSession.id)
                } else {
                    openRoot(Screen.Today)
                }
            }

            AppLaunchRequest.StartTodayWorkout -> {
                if (activeSession != null) {
                    openWorkout(activeSession.id)
                } else {
                    autoStartTodayWorkout = true
                    openRoot(Screen.Today)
                }
            }

            AppLaunchRequest.None -> Unit
        }
    }

    val localDataViewModel: LocalDataViewModel = viewModel(
        key = "wallcrawl-local-data",
        factory = LocalDataViewModel.provideFactory(
            contentResolver = contentResolver,
            repository = container.localDataBackupRepository,
            healthConnectCoordinator = container.healthConnectCoordinator
        )
    )
    LocalDataOutcomeEffect(
        viewModel = localDataViewModel,
        onRestored = { completed ->
            if (completed) openTodayAfterRestore()
            else if (navController.currentDestination?.route != AppRoutes.ONBOARDING) restartAtOnboarding()
        },
        onDeleted = { restartAtOnboarding() }
    )

    val rootScreen = Screen.bottomNavItems.find { it.route == currentRoute }
    val libraryOwner = navBackStackEntry?.takeIf { currentRoute == AppRoutes.EXERCISES }
    val appVersionName = remember(appContext) {
        runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
    }
    val libraryTemplates = libraryOwner?.let { entry ->
        viewModel<WorkoutTemplatesViewModel>(
            viewModelStoreOwner = entry,
            factory = templatesFactory(container, contentResolver, appVersionName)
        )
    }
    val libraryLocked = libraryTemplates?.navigationLocked?.collectAsState()?.value == true
    val snackbarHostState = remember { SnackbarHostState() }
    val useReadableMaxWidth = currentRoute != AppRoutes.WELCOME && currentRoute != AppRoutes.ACTIVE_WORKOUT

    WallCrawlAdaptiveScaffold(
        rootScreen = rootScreen,
        currentRoute = currentRoute,
        navigationEnabled = !libraryLocked,
        useReadableMaxWidth = useReadableMaxWidth,
        snackbarHostState = snackbarHostState,
        onNavigateRoot = { if (libraryTemplates?.navigationLocked?.value != true) openRoot(it) },
        onOpenProfile = {
            if (libraryTemplates?.navigationLocked?.value != true) {
                navController.navigate(AppRoutes.PROFILE) { launchSingleTop = true }
            }
        }
    ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(AppRoutes.WELCOME) {
                WelcomeScreen(
                    onGetStarted = {
                        onIntroFinished()
                        navController.navigate(AppRoutes.ONBOARDING) {
                            popUpTo(AppRoutes.WELCOME) { inclusive = true }
                        }
                    },
                    splash = splashHandoff
                )
            }

            composable(AppRoutes.ONBOARDING) {
                val onboardingViewModel: OnboardingViewModel = viewModel(
                    factory = OnboardingViewModel.provideFactory(
                        userProfileRepository = container.userProfileRepository
                    )
                )
                val localDataState by localDataViewModel.uiState.collectAsState()
                OnboardingScreen(
                    viewModel = onboardingViewModel,
                    onCompleted = {
                        navController.navigate(AppRoutes.TODAY) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    restoreFromArchive = {
                        RestoreFromArchiveButton(viewModel = localDataViewModel)
                    },
                    isRestoreInFlight = localDataState.isBusy
                )
            }

            composable(AppRoutes.PERSONALIZE) {
                val personalizeViewModel: PersonalizeViewModel = viewModel(
                    factory = PersonalizeViewModel.provideFactory(
                        conditionSupport = { container.conditionSupportStore.load() },
                        userProfileRepository = container.userProfileRepository
                    )
                )
                PersonalizeScreen(
                    viewModel = personalizeViewModel,
                    onClose = { navController.popBackStack(AppRoutes.PERSONALIZE, inclusive = true) },
                    // openRoot alone would restore the state it just saved, Personalize included.
                    onFinished = { if (!navController.popBackStack(AppRoutes.TODAY, inclusive = false)) openRoot(Screen.Today) }
                )
            }

            composable(AppRoutes.TODAY) { entry ->
                val todayViewModel: TodayViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    extras = entry.defaultViewModelCreationExtras,
                    factory = TodayViewModel.provideFactory(
                        userProfileRepository = container.userProfileRepository,
                        workoutRepository = container.workoutRepository,
                        workoutGenerationContextBuilder = container.workoutGenerationContextBuilder,
                        workoutPlanner = container.workoutPlanner,
                        programValidator = container.programValidator,
                        deloadRepository = container.deloadRepository,
                        programRepository = container.programRepository,
                        prefs = todayPrefs,
                        personalizePrefs = personalizePrefs,
                        templateRepository = container.workoutTemplateRepository
                    )
                )
                val programViewModel: ProgramViewModel = viewModel(factory = ProgramViewModel.provideFactory(
                    container.programRepository, container.workoutRepository.observeActiveSession()))
                val programState = rememberProgramState(programViewModel)
                TodayScreen(
                    visualProvider = container.exerciseVisualProvider,
                    onOpenProfile = { navController.navigate(AppRoutes.PROFILE) },
                    onPersonalize = ::openPersonalize,
                    viewModel = todayViewModel,
                    onStartWorkout = ::openWorkout,
                    onResumeWorkout = ::openWorkout,
                    onOpenTemplates = { navController.navigate(AppRoutes.WORKOUT_TEMPLATES) },
                    programState = programState,
                    onManageProgram = { navController.navigate(AppRoutes.PROGRAM) },
                    onRetryProgram = programViewModel::retry,
                    onEditTemplate = { navController.navigate(AppRoutes.editTemplate(it)) },
                    autoStartRequested = autoStartTodayWorkout,
                    onAutoStartHandled = { autoStartTodayWorkout = false }
                )
            }

            composable(AppRoutes.PROGRESS) { entry ->
                val progressViewModel: ProgressViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = ProgressViewModel.provideFactory(container.progressRepository)
                )
                ExerciseProgressRoute(
                    viewModel = progressViewModel,
                    visualProvider = container.exerciseVisualProvider,
                    onOpenSession = { navController.navigate(AppRoutes.historyDetail(it)) },
                    onOpenProfile = { navController.navigate(AppRoutes.PROFILE) { launchSingleTop = true } },
                    onOpenTrain = { openRoot(Screen.Today) },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onOpenTrends = { navController.navigate(AppRoutes.TRENDS) },
                    onOpenMuscles = { navController.navigate(AppRoutes.MUSCLES) },
                    onOpenActivity = { navController.navigate(AppRoutes.PROGRESS_ACTIVITY) }
                )
            }

            listOf(
                AppRoutes.PROGRESS_ACTIVITY to ProgressSection.ACTIVITY,
                AppRoutes.TRENDS to ProgressSection.TRENDS,
                AppRoutes.MUSCLES to ProgressSection.MUSCLES
            ).forEach { (route, section) ->
                composable(route) { entry ->
                    val owner = remember(entry) { navController.getBackStackEntry(AppRoutes.PROGRESS) }
                    val progressViewModel: ProgressViewModel = viewModel(
                        viewModelStoreOwner = owner,
                        factory = ProgressViewModel.provideFactory(container.progressRepository)
                    )
                    ProgressScreen(
                        viewModel = progressViewModel,
                        section = section,
                        onBack = { navController.popBackStack() },
                        onOpenSession = { navController.navigate(AppRoutes.historyDetail(it)) },
                        onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                        onOpenTrain = { openRoot(Screen.Today) },
                        onOpenTrends = { navController.navigate(AppRoutes.TRENDS) },
                        onOpenMuscles = { navController.navigate(AppRoutes.MUSCLES) }
                    )
                }
            }

            composable(AppRoutes.PROGRAM) {
                val programViewModel: ProgramViewModel = viewModel(factory = ProgramViewModel.provideFactory(
                    container.programRepository, container.workoutRepository.observeActiveSession()))
                ProgramScreen(programViewModel, onBack = { navController.popBackStack() },
                    onEditProfile = { navController.navigate(AppRoutes.PROFILE) },
                    onResume = ::openWorkout,
                    onOpenHistory = { navController.navigate(AppRoutes.historyDetail(it)) })
            }

            composable(AppRoutes.HISTORY) {
                val historyViewModel: WorkoutHistoryListViewModel = viewModel(
                    factory = WorkoutHistoryListViewModel.provideFactory(container.workoutHistoryRepository)
                )
                WorkoutHistoryListScreen(
                    viewModel = historyViewModel,
                    onOpenSession = { navController.navigate(AppRoutes.historyDetail(it)) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = AppRoutes.HISTORY_DETAIL,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
            ) { entry ->
                val sessionId = requireNotNull(entry.arguments?.getString("sessionId"))
                val historyViewModel: WorkoutHistoryDetailViewModel = viewModel(
                    key = sessionId,
                    factory = WorkoutHistoryDetailViewModel.provideFactory(
                        sessionId, container.workoutHistoryRepository, container.workoutTemplateRepository
                    )
                )
                WorkoutHistoryDetailScreen(
                    viewModel = historyViewModel,
                    onBack = { navController.popBackStack() },
                    onEditTemplate = { navController.navigate(AppRoutes.editTemplate(it)) }
                )
            }

            composable(AppRoutes.EXERCISES) {
                val exercisesViewModel: ExercisesViewModel = viewModel(
                    factory = ExercisesViewModel.provideFactory(
                        exerciseCatalog = container.exerciseCatalog,
                        profile = container.userProfileRepository.getUserProfile(),
                        customExerciseRepository = container.customExerciseRepository
                    )
                )
                val templates: WorkoutTemplatesViewModel = viewModel(
                    factory = templatesFactory(container, contentResolver, appVersionName)
                )
                BackHandler {
                    if (!templates.navigationLocked.value) navController.popBackStack()
                }
                ExercisesScreen(
                    viewModel = exercisesViewModel,
                    visualProvider = container.exerciseVisualProvider,
                    onOpenConditionReference = { navController.navigate(AppRoutes.CONDITION_REFERENCE) },
                    onCreateCustomExercise = { navController.navigate(AppRoutes.CUSTOM_EXERCISE_NEW) },
                    onEditCustomExercise = { navController.navigate(AppRoutes.editCustomExercise(it)) },
                    templatesViewModel = templates,
                    onCreateTemplate = { navController.navigate(AppRoutes.TEMPLATE_NEW) },
                    onEditTemplate = { navController.navigate(AppRoutes.editTemplate(it)) },
                    onWorkoutStarted = ::openWorkout
                )
            }

            composable(AppRoutes.CUSTOM_EXERCISE_NEW) {
                val editorViewModel: CustomExerciseEditorViewModel = viewModel(
                    key = "new-custom-exercise",
                    factory = CustomExerciseEditorViewModel.provideFactory(
                        exerciseId = null,
                        customExerciseRepository = container.customExerciseRepository
                    )
                )
                CustomExerciseEditorScreen(
                    viewModel = editorViewModel,
                    onBack = { navController.popBackStack() },
                    onFinished = { navController.popBackStack() }
                )
            }

            composable(
                route = AppRoutes.CUSTOM_EXERCISE_EDIT,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType })
            ) { backStackEntry ->
                val exerciseId = backStackEntry.arguments?.getString("exerciseId").orEmpty()
                val editorViewModel: CustomExerciseEditorViewModel = viewModel(
                    key = "edit-custom-exercise-$exerciseId",
                    factory = CustomExerciseEditorViewModel.provideFactory(
                        exerciseId = exerciseId,
                        customExerciseRepository = container.customExerciseRepository
                    )
                )
                CustomExerciseEditorScreen(
                    viewModel = editorViewModel,
                    onBack = { navController.popBackStack() },
                    onFinished = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.CONDITION_REFERENCE) {
                ConditionReferenceScreen(container.bundledExerciseCatalog, container.exerciseVisualProvider, onBack = { navController.popBackStack() })
            }

            composable(AppRoutes.PROFILE) {
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.provideFactory(
                        conditionSupport = { container.conditionSupportStore.load() },
                        workoutRepository = container.workoutRepository,
                        userProfileRepository = container.userProfileRepository
                    )
                )
                val healthConnectViewModel: HealthConnectViewModel = viewModel(
                    factory = HealthConnectViewModel.provideFactory(
                        coordinator = container.healthConnectCoordinator
                    )
                )
                val remindersViewModel: WorkoutRemindersViewModel = viewModel(
                    factory = WorkoutRemindersViewModel.provideFactory(
                        coordinator = container.workoutReminderCoordinator
                    )
                )
                val healthConnectState by healthConnectViewModel.uiState.collectAsState()
                val remindersState by remindersViewModel.uiState.collectAsState()
                ProfileScreen(
                    viewModel = profileViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenCredits = { navController.navigate(AppRoutes.CREDITS) },
                    onPersonalize = ::openPersonalize,
                    healthConnectSummary = healthConnectState.status,
                    reminderSchedule = remindersState.schedule,
                    healthConnectSection = { HealthConnectSection(viewModel = healthConnectViewModel) },
                    remindersSection = { WorkoutRemindersSection(viewModel = remindersViewModel) },
                    localDataSection = { LocalDataSection(viewModel = localDataViewModel) },
                    timerPreferencesRepository = container.workoutTimerPreferencesRepository
                )
            }

            composable(AppRoutes.CREDITS) {
                val creditsViewModel: CreditsViewModel = viewModel(
                    factory = CreditsViewModel.provideFactory(
                        catalogSource = container.workoutGuideCatalogSource,
                        noticeSource = container.attributionNoticeSource
                    )
                )
                CreditsScreen(
                    viewModel = creditsViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = AppRoutes.ACTIVE_WORKOUT,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
            ) { backStackEntry ->
                val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
                val workoutViewModel: ActiveWorkoutViewModel = viewModel(
                    key = sessionId,
                    factory = ActiveWorkoutViewModel.provideFactory(
                        sessionId = sessionId,
                        workoutRepository = container.workoutRepository,
                        exerciseCatalog = container.exerciseCatalog,
                        workoutHistoryAnalyzer = container.workoutHistoryAnalyzer,
                        programRepository = container.programRepository,
                        userProfileRepository = container.userProfileRepository,
                        exerciseLocalizationSource = container.exerciseLocalizationSource,
                        timerPreferencesRepository = container.workoutTimerPreferencesRepository,
                        timerAlertFeedback = container.timerAlertFeedback,
                        restTimerCoordinator = container.restTimerCoordinator,
                        restNotificationBridge = container.restTimerNotificationBridge,
                        templateRepository = container.workoutTemplateRepository,
                        deletedCustomExerciseLookup = { id ->
                            container.customExerciseRepository.getExerciseIncludingDeleted(id)?.toExercise()
                        }
                    )
                )
                ActiveWorkoutScreen(
                    viewModel = workoutViewModel,
                    visualProvider = container.exerciseVisualProvider,
                    onNavigateBack = { navController.popBackStack() },
                    onLeaveForLater = {
                        if (navController.popBackStack(AppRoutes.activeWorkout(sessionId), inclusive = true, saveState = true)) {
                            savedWorkoutId = sessionId
                        }
                    },
                    onOpenHistory = { navController.navigate(AppRoutes.historyDetail(it)) },
                    onEditTemplate = { navController.navigate(AppRoutes.editTemplate(it)) },
                    onPersonalize = ::openPersonalize,
                    onWorkoutFinished = {
                        navController.popBackStack()
                        openRoot(Screen.Progress)
                    }
                )
            }

            composable(AppRoutes.WORKOUT_TEMPLATES) {
                val templatesViewModel: WorkoutTemplatesViewModel = viewModel(
                    factory = templatesFactory(container, contentResolver, appVersionName)
                )
                WorkoutTemplatesScreen(
                    viewModel = templatesViewModel,
                    onBack = { navController.popBackStack() },
                    // The list takes these only while settled; see WorkoutTemplatesScreen.
                    onCreate = { navController.navigate(AppRoutes.TEMPLATE_NEW) },
                    onEdit = { navController.navigate(AppRoutes.editTemplate(it)) },
                    // Called by the list once it holds a started session, including one that
                    // finished while the app was paused or recreated; single-top keeps any
                    // repeat to one entry.
                    onWorkoutStarted = ::openWorkout
                )
            }

            composable(AppRoutes.TEMPLATE_NEW) {
                val editorViewModel: TemplateEditorViewModel = viewModel(
                    key = "new-template",
                    factory = TemplateEditorViewModel.provideFactory(
                        templateId = null,
                        templateRepository = container.workoutTemplateRepository,
                        userProfileRepository = container.userProfileRepository,
                        exerciseCatalog = container.exerciseCatalog,
                        localizationSource = container.exerciseLocalizationSource,
                        conditionContext = { container.workoutGenerationContextBuilder.build() },
                        historicalCustomNames = {
                            container.customExerciseRepository.getAllExercisesIncludingDeleted()
                                .associate { it.id to it.name }
                        }
                    )
                )
                TemplateEditorScreen(
                    viewModel = editorViewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(
                AppRoutes.TEMPLATE_EDIT,
                arguments = listOf(navArgument("templateId") { type = NavType.StringType })
            ) { backStackEntry ->
                val templateId = backStackEntry.arguments?.getString("templateId").orEmpty()
                val editorViewModel: TemplateEditorViewModel = viewModel(
                    key = "edit-template-$templateId",
                    factory = TemplateEditorViewModel.provideFactory(
                        templateId = templateId,
                        templateRepository = container.workoutTemplateRepository,
                        userProfileRepository = container.userProfileRepository,
                        exerciseCatalog = container.exerciseCatalog,
                        localizationSource = container.exerciseLocalizationSource,
                        conditionContext = { container.workoutGenerationContextBuilder.build() },
                        historicalCustomNames = {
                            container.customExerciseRepository.getAllExercisesIncludingDeleted()
                                .associate { it.id to it.name }
                        }
                    )
                )
                TemplateEditorScreen(
                    viewModel = editorViewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
internal fun WallCrawlAdaptiveScaffold(
    rootScreen: Screen?,
    currentRoute: String?,
    navigationEnabled: Boolean,
    useReadableMaxWidth: Boolean,
    snackbarHostState: SnackbarHostState,
    onNavigateRoot: (Screen) -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthClass = WallCrawlWidthClass.fromWidth(maxWidth)
        val showNavRail = rootScreen != null && widthClass.usesNavigationRail
        val showBottomBar = rootScreen != null && !widthClass.usesNavigationRail
        val constrainWidth = useReadableMaxWidth && widthClass != WallCrawlWidthClass.COMPACT

        CompositionLocalProvider(
            LocalWindowWidthClass provides widthClass,
            LocalSnackbarHostState provides snackbarHostState
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (showNavRail) {
                    WallCrawlNavigationRail(
                        currentRoute = currentRoute,
                        enabled = navigationEnabled,
                        onNavigate = onNavigateRoot,
                        onOpenProfile = onOpenProfile
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = if (showNavRail) {
                        ScaffoldDefaults.contentWindowInsets.only(
                            WindowInsetsSides.Vertical + WindowInsetsSides.End
                        )
                    } else {
                        ScaffoldDefaults.contentWindowInsets
                    },
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                actionColor = MaterialTheme.colorScheme.inversePrimary
                            )
                        }
                    },
                    topBar = {
                        if (rootScreen != null && rootScreen != Screen.Progress) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding(),
                                contentAlignment = Alignment.Center
                            ) {
                                val rowModifier = if (constrainWidth) {
                                    Modifier
                                        .widthIn(max = ADAPTIVE_CONTENT_MAX_WIDTH)
                                        .fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth()
                                }
                                Row(
                                    modifier = rowModifier
                                        .heightIn(min = 56.dp)
                                        .padding(start = 20.dp, end = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (rootScreen == Screen.Today) {
                                        WallCrawlWordmark(fontSize = 16.sp)
                                    } else {
                                        Text(
                                            stringResource(rootScreen.titleRes),
                                            style = MaterialTheme.typography.headlineMedium,
                                            modifier = Modifier.weight(1f).semantics { heading() }
                                        )
                                    }
                                    if (!showNavRail) {
                                        IconButton(
                                            enabled = navigationEnabled,
                                            onClick = onOpenProfile
                                        ) {
                                            Icon(
                                                Icons.Outlined.AccountCircle,
                                                stringResource(R.string.guided_profile_settings)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (showBottomBar) {
                            WallCrawlBottomBar(
                                currentRoute = currentRoute,
                                enabled = navigationEnabled,
                                onNavigate = onNavigateRoot
                            )
                        }
                    }
                ) { innerPadding ->
                    AdaptiveContentContainer(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            // Marks those insets spent. Plain padding does not, so a screen applying
                            // its own navigationBarsPadding()/imePadding() inside would otherwise end
                            // a navigation bar's height above where it should.
                            .consumeWindowInsets(innerPadding),
                        enabled = constrainWidth
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

private fun templatesFactory(
    container: AppContainer,
    contentResolver: android.content.ContentResolver,
    appVersionName: String
) = WorkoutTemplatesViewModel.provideFactory(
    templateRepository = container.workoutTemplateRepository,
    workoutRepository = container.workoutRepository,
    userProfileRepository = container.userProfileRepository,
    exerciseCatalog = container.exerciseCatalog,
    contentResolver = contentResolver,
    appVersionName = appVersionName,
    catalogCommit = { container.workoutGuideCatalogSource.currentSnapshot()?.catalogVersion }
)

internal const val WALL_CRAWL_BOTTOM_BAR_TEST_TAG = "wall_crawl_bottom_bar"
internal const val WALL_CRAWL_NAV_RAIL_TEST_TAG = "wall_crawl_nav_rail"

@Composable
internal fun WallCrawlNavigationRail(
    currentRoute: String?,
    onNavigate: (Screen) -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val itemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer
    )
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        windowInsets = NavigationRailDefaults.windowInsets,
        modifier = modifier
            .testTag(WALL_CRAWL_NAV_RAIL_TEST_TAG)
    ) {
        Screen.bottomNavItems.forEach { screen ->
            val isSelected = currentRoute == screen.route
            val title = stringResource(screen.titleRes)
            NavigationRailItem(
                selected = isSelected,
                enabled = enabled,
                onClick = { onNavigate(screen) },
                icon = {
                    Icon(
                        imageVector = screen.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = itemColors
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        NavigationRailItem(
            selected = currentRoute == AppRoutes.PROFILE,
            enabled = enabled,
            onClick = onOpenProfile,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            },
            label = {
                Text(
                    text = stringResource(Screen.Profile.titleRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (currentRoute == AppRoutes.PROFILE) FontWeight.Bold else FontWeight.Medium
                )
            },
            colors = itemColors
        )
    }
}

@Composable
internal fun WallCrawlBottomBar(
    currentRoute: String?,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .testTag(WALL_CRAWL_BOTTOM_BAR_TEST_TAG)
    ) {
        Screen.bottomNavItems.forEach { screen ->
            val isSelected = currentRoute == screen.route
            val title = stringResource(screen.titleRes)
            NavigationBarItem(
                selected = isSelected,
                enabled = enabled,
                onClick = { onNavigate(screen) },
                icon = {
                    Icon(
                        imageVector = screen.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}

/** SharedPreferences file holding the Today screen's remembered mode and workout variant. */
const val TODAY_PREFS = "today"

/** Whether this launch opens the welcome screens; the launch splash asks the same question. */
fun shouldShowIntro(profile: UserProfile): Boolean = !profile.onboardingCompleted
