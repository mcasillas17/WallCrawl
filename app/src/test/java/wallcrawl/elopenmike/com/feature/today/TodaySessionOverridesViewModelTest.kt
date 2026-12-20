package wallcrawl.elopenmike.com.feature.today

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.core.ai.FakeWorkoutPlanner
import wallcrawl.elopenmike.com.core.ai.GeneratedWorkoutValidator
import wallcrawl.elopenmike.com.core.ai.MultiWeekProgramPolicy
import wallcrawl.elopenmike.com.core.ai.PlannerFeatureFlags
import wallcrawl.elopenmike.com.core.ai.PlannerFixtureContextFactory
import wallcrawl.elopenmike.com.core.ai.ProgramValidator
import wallcrawl.elopenmike.com.core.ai.RecommendationSnapshot
import wallcrawl.elopenmike.com.core.ai.TrainingProgramStateProvider
import wallcrawl.elopenmike.com.core.ai.WeeklyDoseLedgerCalculator
import wallcrawl.elopenmike.com.core.ai.WorkoutDurationEstimator
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.ai.asRecord
import wallcrawl.elopenmike.com.core.database.repository.FakeUserProfileDao
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.ProgramRepository
import wallcrawl.elopenmike.com.core.database.repository.WeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.WorkoutRepository
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.CapabilityLevel
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.ExperienceLevel
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.MovementCapabilities
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.ProgramAction
import wallcrawl.elopenmike.com.core.model.ProgramEnrollment
import wallcrawl.elopenmike.com.core.model.ProgramExpectation
import wallcrawl.elopenmike.com.core.model.ProgramHeader
import wallcrawl.elopenmike.com.core.model.ProgramHistoryAssociation
import wallcrawl.elopenmike.com.core.model.ProgramProgress
import wallcrawl.elopenmike.com.core.model.ProgramReadState
import wallcrawl.elopenmike.com.core.model.ProgramStatus
import wallcrawl.elopenmike.com.core.model.RecommendationRecord
import wallcrawl.elopenmike.com.core.model.SessionOverrideReasonCode
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutPlanningIntent
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutSummary
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.test.MainDispatcherRule
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TodaySessionOverridesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val catalogExercises = PlannerFixtureContextFactory().bundledCatalogProjection().exercises
    private val catalog = InMemoryExerciseCatalog(catalogExercises)
    private val now = 20L * 24 * 60 * 60 * 1_000L

    private fun baseProfile(): UserProfile {
        val homeRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 35.0))
        val gymRack = DumbbellRack(WeightUnit.KG, listOf(5.0, 15.0, 30.0))
        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH),
            dumbbellRack = homeRack
        )
        val commercial = EquipmentProfile(
            id = "commercial",
            name = "Commercial Gym",
            equipment = StandardEquipment.FULL_GYM,
            dumbbellRack = gymRack
        )
        val travel = EquipmentProfile(
            id = "travel",
            name = "Travel",
            equipment = listOf(StandardEquipment.BODYWEIGHT),
            dumbbellRack = null
        )
        return UserProfile(
            id = UserProfile.DEFAULT_PROFILE_ID,
            name = "Alex",
            goals = setOf(FitnessGoal.BUILD_MUSCLE),
            experienceLevel = ExperienceLevel.INTERMEDIATE,
            preferredDurationMinutes = 60,
            daysPerWeek = 4,
            availableEquipment = commercial.equipment,
            preferredUnit = WeightUnit.LBS,
            onboardingCompleted = true,
            personalizationCompleted = true,
            movementCapabilities = MovementCapabilities.from(
                MovementCapabilityType.entries.associateWith { CapabilityLevel.COMFORTABLE }
            ),
            dumbbellRack = gymRack,
            equipmentProfiles = listOf(commercial, home, travel),
            activeEquipmentProfileId = "commercial"
        )
    }

    private fun createViewModel(
        profileRepository: OfflineUserProfileRepository,
        workoutRepository: RecordingWorkoutRepository,
        programRepository: ProgramRepository? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle()
    ): TodayViewModel {
        val exercisesById = catalogExercises.associateBy { it.id }
        val ledgerRepository = object : WeeklyDoseLedgerRepository {
            override suspend fun weeklyLedgerAt(
                profileId: String,
                instant: Instant,
                zoneId: ZoneId
            ): WeeklyDoseLedger = WeeklyDoseLedgerCalculator().calculate(
                sessions = emptyList(),
                exercisesById = exercisesById,
                week = TrainingWeek.containing(instant, zoneId),
                catalogVersion = "test-catalog",
                reviewPolicyVersion = 2,
                policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2
            )

            override suspend fun currentWeeklyLedger(profileId: String, zoneId: ZoneId): WeeklyDoseLedger =
                weeklyLedgerAt(profileId, Instant.ofEpochMilli(now), zoneId)
        }
        val builder = WorkoutGenerationContextBuilder(
            userProfileRepository = profileRepository,
            workoutRepository = workoutRepository,
            exerciseCatalog = catalog,
            exerciseFilter = ExerciseFilter(),
            historyAnalyzer = WorkoutHistoryAnalyzer(),
            plannerFeatureFlags = PlannerFeatureFlags.PRODUCTION,
            trainingProgramStateProvider = TrainingProgramStateProvider(ledgerRepository),
            catalogVersion = { "test-catalog" },
            nowTimestamp = { now },
            zoneId = { ZoneId.of("UTC") },
            programRepository = programRepository
        )
        return TodayViewModel(
            userProfileRepository = profileRepository,
            workoutRepository = workoutRepository,
            workoutGenerationContextBuilder = builder,
            workoutPlanner = FakeWorkoutPlanner(),
            programValidator = ProgramValidator(GeneratedWorkoutValidator(catalog)),
            nowTimestamp = { now },
            clock = flowOf(now),
            zoneId = { ZoneId.of("UTC") },
            programRepository = programRepository,
            savedStateHandle = savedStateHandle
        )
    }

    @Test
    fun applyAndResetOverridesUpdatePlanWithoutMutatingProfileAndResetAfterStart() = runTest {
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(baseProfile())
        val initialProfile = profileRepo.getProfileOnce()
        val workoutRepo = RecordingWorkoutRepository()
        val vm = createViewModel(profileRepo, workoutRepo)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        val initial = vm.uiState.value as TodayUiState.Success
        assertThat(initial.fillableSplits).contains(WorkoutSplit.LEGS)
        assertThat(initial.suggestedWorkout.exercises.any { it.prescription.purpose.isWorkoutPhase }).isTrue()

        val overrides = TodaySessionOverrides(
            durationMinutes = 30,
            targetSplit = WorkoutSplit.LEGS,
            includePhases = false
        )
        vm.applySessionOverrides(overrides)
        advanceUntilIdle()

        val overridden = vm.uiState.value as TodayUiState.Success
        assertThat(overridden.sessionOverrides).isEqualTo(overrides)
        assertThat(overridden.appliedOverrides).isEqualTo(overrides)
        assertThat(overridden.suggestedWorkout.title.split).isEqualTo(WorkoutSplit.LEGS)
        assertThat(overridden.suggestedWorkout.exercises.none { it.prescription.purpose.isWorkoutPhase }).isTrue()
        assertThat(WorkoutDurationEstimator.estimateSeconds(overridden.suggestedWorkout.exercises)).isAtMost(30L * 60L)
        // Saved profile is untouched (duration, goals, frequency, revision unchanged).
        assertThat(profileRepo.getProfileOnce()).isEqualTo(initialProfile)

        // Start records override provenance and automatically resets ephemeral overrides for next session.
        var startedId: String? = null
        vm.startWorkout("Legs · Hypertrophy", "Test rationale", overridden.suggestedWorkout) { startedId = it }
        advanceUntilIdle()

        assertThat(startedId).isNotNull()
        val recorded = workoutRepo.started.single()
        val snapshot = requireNotNull(recorded.recommendation)
        assertThat(snapshot.sessionOverrides).isEqualTo(overrides)
        val record = snapshot.asRecord(recorded.session.id, now)
        assertThat(SessionOverrideReasonCode.decode(record.reasonCodes)).isEqualTo(overrides)
        assertThat(vm.sessionOverrides.value).isEqualTo(TodaySessionOverrides.NONE)
    }

    @Test
    fun resetSessionOverridesRestoresDefaultPlanInOneTap() = runTest {
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(baseProfile())
        val workoutRepo = RecordingWorkoutRepository()
        val vm = createViewModel(profileRepo, workoutRepo)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.applySessionOverrides(TodaySessionOverrides(durationMinutes = 20, targetSplit = WorkoutSplit.PULL, includePhases = false))
        advanceUntilIdle()
        val adjusted = vm.uiState.value as TodayUiState.Success
        assertThat(adjusted.suggestedWorkout.title.split).isEqualTo(WorkoutSplit.PULL)
        assertThat(adjusted.appliedOverrides.isDefault).isFalse()

        vm.resetSessionOverrides()
        advanceUntilIdle()
        val reset = vm.uiState.value as TodayUiState.Success
        assertThat(reset.sessionOverrides).isEqualTo(TodaySessionOverrides.NONE)
        assertThat(reset.appliedOverrides).isEqualTo(TodaySessionOverrides.NONE)
        assertThat(reset.suggestedWorkout.exercises.any { it.prescription.purpose.isWorkoutPhase }).isTrue()
    }

    @Test
    fun switchingEquipmentProfileFromTrainSwapsEquipmentAndRackAndKeepsMultiWeekProgramValid() = runTest {
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(baseProfile())
        val saved = profileRepo.getProfileOnce()
        val workoutRepo = RecordingWorkoutRepository()
        val config = MultiWeekProgramPolicy.configurationFromProfile(saved)
        val enrollment = ProgramEnrollment(
            profileId = saved.id,
            programId = "00000000-0000-0000-0000-000000000099",
            revision = 1,
            configuration = config,
            status = ProgramStatus.ACTIVE,
            createdAtEpochMillis = now - 10_000L,
            updatedAtEpochMillis = now - 10_000L
        )
        val header = ProgramHeader(saved.id, enrollment.programId, enrollment.revision, "b".repeat(64))
        val programRepo = object : ProgramRepository {
            override fun observe(profileId: String): Flow<ProgramReadState> = flowOf(readState())
            override fun observeHeader(profileId: String): Flow<ProgramHeader> = flowOf(header)
            override suspend fun get(profileId: String): ProgramReadState = readState()
            override suspend fun getHeader(profileId: String): ProgramHeader = header
            override fun observeAssociation(sessionId: String): Flow<ProgramHistoryAssociation?> = flowOf(null)
            override suspend fun act(
                action: ProgramAction,
                expected: ProgramExpectation,
                confirmed: Boolean,
                newProgramId: String?
            ) = error("unused")

            private fun readState(): ProgramReadState {
                val live = kotlinx.coroutines.runBlocking { profileRepo.getProfileOnce() }
                return ProgramReadState.Supported(
                    enrollment = enrollment,
                    sessions = emptyList(),
                    progress = ProgramProgress(0, MultiWeekProgramPolicy.position(config, 0), null),
                    header = header,
                    profile = live
                )
            }
        }
        val vm = createViewModel(profileRepo, workoutRepo, programRepository = programRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.selectPlanningIntent(WorkoutPlanningIntent.PROGRAM)
        advanceUntilIdle()
        vm.applySessionOverrides(TodaySessionOverrides(durationMinutes = 30, targetSplit = WorkoutSplit.PUSH, includePhases = false))
        advanceUntilIdle()

        val programAdjusted = vm.uiState.value as TodayUiState.Success
        assertThat(programAdjusted.planningIntent).isEqualTo(WorkoutPlanningIntent.PROGRAM)
        assertThat(programAdjusted.programSession).isNotNull()
        assertThat(programAdjusted.suggestedWorkout.title.split).isEqualTo(WorkoutSplit.PUSH)

        // Switch from Commercial Gym to Travel (Bodyweight) directly from Train while in Program mode.
        vm.selectEquipmentProfile("travel")
        advanceUntilIdle()

        val afterSwitch = vm.uiState.value as TodayUiState.Success
        assertThat(afterSwitch.userProfile.activeEquipmentProfileId).isEqualTo("travel")
        assertThat(afterSwitch.userProfile.availableEquipment).containsExactly(StandardEquipment.BODYWEIGHT)
        assertThat(afterSwitch.userProfile.dumbbellRack).isNull()
        assertThat(afterSwitch.planningIntent).isEqualTo(WorkoutPlanningIntent.PROGRAM)
        assertThat(afterSwitch.programSession).isNotNull()
    }

    @Test
    fun ephemeralOverridesSurviveSavedStateHandleRecreationWithoutTouchingProfile() = runTest {
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(baseProfile())
        val workoutRepo = RecordingWorkoutRepository()
        val handle = SavedStateHandle()

        val first = createViewModel(profileRepo, workoutRepo, savedStateHandle = handle)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { first.uiState.collect {} }
        advanceUntilIdle()

        val overrides = TodaySessionOverrides(durationMinutes = 45, targetSplit = WorkoutSplit.PULL, includePhases = false)
        first.applySessionOverrides(overrides)
        advanceUntilIdle()

        val recreated = createViewModel(profileRepo, workoutRepo, savedStateHandle = handle)
        assertThat(recreated.sessionOverrides.value).isEqualTo(overrides)
    }

    @Test
    fun switchingToEquipmentThatCannotFillOverriddenSplitClearsStaleSplitWithoutStranding() = runTest {
        val pullUpBarOnly = EquipmentProfile(
            id = "pull-bar-only",
            name = "Pull-up Bar Only",
            equipment = listOf(StandardEquipment.PULLUP_BAR)
        )
        val commercial = EquipmentProfile(
            id = "commercial",
            name = "Commercial Gym",
            equipment = StandardEquipment.FULL_GYM
        )
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(
            baseProfile().copy(
                availableEquipment = commercial.equipment,
                dumbbellRack = null,
                equipmentProfiles = listOf(commercial, pullUpBarOnly),
                activeEquipmentProfileId = commercial.id
            )
        )
        val workoutRepo = RecordingWorkoutRepository()
        val vm = createViewModel(profileRepo, workoutRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.applySessionOverrides(TodaySessionOverrides(durationMinutes = 30, targetSplit = WorkoutSplit.LEGS, includePhases = false))
        advanceUntilIdle()
        val legsState = vm.uiState.value as TodayUiState.Success
        assertThat(legsState.suggestedWorkout.title.split).isEqualTo(WorkoutSplit.LEGS)

        // Switching to Pull-up Bar only makes LEGS unfillable while PULL/UPPER_BODY/FULL_BODY stay fillable;
        // Today keeps duration/phase overrides and gracefully drops only the now-unfillable targetSplit override.
        vm.selectEquipmentProfile("pull-bar-only")
        advanceUntilIdle()
        val afterSwitch = vm.uiState.value as TodayUiState.Success
        assertThat(afterSwitch.fillableSplits).doesNotContain(WorkoutSplit.LEGS)
        assertThat(afterSwitch.fillableSplits).contains(WorkoutSplit.PULL)
        assertThat(afterSwitch.sessionOverrides).isEqualTo(
            TodaySessionOverrides(durationMinutes = 30, targetSplit = null, includePhases = false)
        )
        assertThat(afterSwitch.appliedOverrides).isEqualTo(afterSwitch.sessionOverrides)
    }

    @Test
    fun overridesWithJointRestrictionsStartCleanlyWithMatchingContextIdentity() = runTest {
        val profileRepo = OfflineUserProfileRepository(FakeUserProfileDao())
        profileRepo.saveProfile(
            baseProfile().copy(
                trainingConstraints = setOf(wallcrawl.elopenmike.com.core.model.TrainingConstraint.LOW_IMPACT_ONLY)
            )
        )
        val workoutRepo = RecordingWorkoutRepository()
        val vm = createViewModel(profileRepo, workoutRepo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        val overrides = TodaySessionOverrides(durationMinutes = 30, targetSplit = WorkoutSplit.UPPER_BODY, includePhases = false)
        vm.applySessionOverrides(overrides)
        advanceUntilIdle()

        val ready = vm.uiState.value as TodayUiState.Success
        assertThat(ready.suggestedWorkout.title.split).isEqualTo(WorkoutSplit.UPPER_BODY)
        var startedId: String? = null
        vm.startWorkout("Upper Body · Hypertrophy", "Restricted override test", ready.suggestedWorkout) { startedId = it }
        advanceUntilIdle()

        assertThat(startedId).isNotNull()
        assertThat(workoutRepo.started.single().recommendation?.sessionOverrides).isEqualTo(overrides)
    }

    private data class StartedCall(val session: WorkoutSession, val recommendation: RecommendationSnapshot?)

    private class RecordingWorkoutRepository : WorkoutRepository {
        val started = mutableListOf<StartedCall>()
        private val activeFlow = MutableStateFlow<WorkoutSession?>(null)

        override suspend fun hasPendingConditionReassessment(profileId: String): Boolean = false
        override fun observeActiveSession(): Flow<WorkoutSession?> = activeFlow
        override suspend fun getActiveSessionOnce(): WorkoutSession? = activeFlow.value
        override suspend fun getSessionById(sessionId: String): WorkoutSession? = null
        override fun observeSession(sessionId: String): Flow<WorkoutSession?> = flowOf(null)
        override fun observeCompletedSessions(limit: Int): Flow<List<WorkoutSession>> = flowOf(emptyList())
        override fun observeCompletedWorkoutCount(): Flow<Int> = flowOf(0)
        override fun observeCompletedWorkoutCountInRange(startTimestamp: Long, endTimestampExclusive: Long): Flow<Int> = flowOf(0)
        override suspend fun getRecentCompletedSessions(limit: Int): List<WorkoutSession> = emptyList()
        override suspend fun getRecentSessions(limit: Int): List<WorkoutSession> = emptyList()
        override suspend fun getRecommendationRecords(sessionIds: List<String>): List<RecommendationRecord> = emptyList()
        override suspend fun getCompletedSessionsInRange(startTimestamp: Long, endTimestampExclusive: Long): List<WorkoutSession> = emptyList()
        override suspend fun startWorkoutFromGenerated(
            generated: GeneratedWorkout,
            displayName: String,
            displayRationale: String,
            userProfile: UserProfile,
            recommendation: RecommendationSnapshot?
        ): WorkoutSession {
            val session = WorkoutSession(
                id = "started-${started.size + 1}",
                name = displayName,
                targetDurationMinutes = generated.estimatedDurationMinutes,
                weightUnit = userProfile.preferredUnit,
                status = SessionStatus.IN_PROGRESS,
                focusMuscles = generated.focusMuscles,
                notes = displayRationale
            )
            started += StartedCall(session, recommendation)
            activeFlow.value = session
            return session
        }
        override suspend fun startWorkoutFromTemplate(template: WorkoutTemplate, userProfile: UserProfile): WorkoutSession = error("unused")
        override suspend fun logSetCompletion(setId: String, performance: SetPerformanceInput) = error("unused")
        override suspend fun completeWorkout(sessionId: String, actualDurationMinutes: Int): WorkoutSummary = error("unused")
        override suspend fun getWorkoutSummary(sessionId: String): WorkoutSummary? = null
        override suspend fun cancelWorkout(sessionId: String) = Unit
    }
}
