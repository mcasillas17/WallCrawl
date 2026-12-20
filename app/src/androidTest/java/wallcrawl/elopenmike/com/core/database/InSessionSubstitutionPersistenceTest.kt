package wallcrawl.elopenmike.com.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.ai.GeneratedWorkoutValidator
import wallcrawl.elopenmike.com.core.ai.PlannerFeatureFlags
import wallcrawl.elopenmike.com.core.ai.ProgramValidator
import wallcrawl.elopenmike.com.core.ai.TrainingProgramStateProvider
import wallcrawl.elopenmike.com.core.ai.WeeklyDoseLedgerCalculator
import wallcrawl.elopenmike.com.core.ai.WorkoutGenerationContextBuilder
import wallcrawl.elopenmike.com.core.ai.WorkoutHistoryAnalyzer
import wallcrawl.elopenmike.com.core.backup.ArchiveRejection
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveCodec
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveException
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveFormat
import wallcrawl.elopenmike.com.core.database.repository.OfflineLocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.exercise.ExerciseFilter
import wallcrawl.elopenmike.com.core.model.CapabilityLevel
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.GeneratedExercise
import wallcrawl.elopenmike.com.core.model.GeneratedWorkout
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditException
import wallcrawl.elopenmike.com.core.model.LiveWorkoutEditFailure
import wallcrawl.elopenmike.com.core.model.MovementCapabilities
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.SubstitutionCandidatesResult
import wallcrawl.elopenmike.com.core.model.TrainingWeek
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutEmphasis
import wallcrawl.elopenmike.com.core.model.WorkoutRationaleSpec
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec

@RunWith(AndroidJUnit4::class)
class InSessionSubstitutionPersistenceTest {

    private lateinit var database: WallCrawlDatabase
    private lateinit var profileRepo: OfflineUserProfileRepository
    private lateinit var workoutRepo: OfflineWorkoutRepository
    private lateinit var historyRepo: OfflineWorkoutHistoryRepository
    private lateinit var backupRepo: OfflineLocalDataBackupRepository
    private val app = ApplicationProvider.getApplicationContext<WallCrawlApplication>()
    private val gate = Mutex()
    private var now = 1_735_689_600_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(app, WallCrawlDatabase::class.java).build()
        profileRepo = OfflineUserProfileRepository(database.userProfileDao(), gate)
        val ledgerRepo = OfflineWeeklyDoseLedgerRepository(
            historyDao = database.completedWorkoutHistoryDao(),
            ledgerStateDao = database.weeklyDoseLedgerStateDao(),
            catalogSource = app.container.workoutGuideCatalogSource
        )
        val validator = ProgramValidator(GeneratedWorkoutValidator(app.container.exerciseCatalog))
        lateinit var contextBuilder: WorkoutGenerationContextBuilder
        workoutRepo = OfflineWorkoutRepository(
            sessionDao = database.workoutSessionDao(),
            setDao = database.workoutSetDao(),
            localDataWriteGate = gate,
            exerciseCatalog = app.container.exerciseCatalog,
            generationContext = { intent, index -> contextBuilder.build(intent, index) },
            validateGenerated = { workout, ctx -> validator.validate(workout, ctx, allowRepair = false) },
            programValidator = validator,
            nowTimestamp = { now }
        )
        contextBuilder = WorkoutGenerationContextBuilder(
            userProfileRepository = profileRepo,
            workoutRepository = workoutRepo,
            exerciseCatalog = app.container.exerciseCatalog,
            exerciseFilter = ExerciseFilter(),
            historyAnalyzer = WorkoutHistoryAnalyzer(),
            plannerFeatureFlags = PlannerFeatureFlags.PRODUCTION,
            trainingProgramStateProvider = TrainingProgramStateProvider(ledgerRepo),
            catalogVersion = { app.container.workoutGuideCatalogSource.currentSnapshot()?.catalogVersion },
            nowTimestamp = { now },
            zoneId = { ZoneId.of("UTC") }
        )
        historyRepo = OfflineWorkoutHistoryRepository(database, gate)
        backupRepo = OfflineLocalDataBackupRepository(
            backupDao = database.localDataBackupDao(),
            appVersionName = "test",
            appVersionCode = 1L,
            catalogCommit = { null },
            localDataWriteGate = gate,
            currentTimeMillis = { now }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun partialCompletionSwapPreservesCompletedSetsSplitsOpenWorkAndRoundTripsHistoryAndArchiveV12() = runBlocking {
        val profile = saveFullGymProfile()
        val session = workoutRepo.startWorkoutFromGenerated(
            generated = GeneratedWorkout(
                title = WorkoutTitleSpec(WorkoutSplit.PULL, WorkoutEmphasis.HYPERTROPHY),
                focusMuscles = listOf("Biceps"),
                estimatedDurationMinutes = 15,
                exercises = listOf(
                    GeneratedExercise(
                        exerciseId = "bicep-curl",
                        prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(8, 12), restSeconds = 60)
                    ),
                    GeneratedExercise(
                        exerciseId = "lat-pulldown",
                        prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 12), restSeconds = 90)
                    )
                ),
                rationale = WorkoutRationaleSpec.GoalFocus(listOf(FitnessGoal.BUILD_MUSCLE), listOf("Biceps"))
            ),
            displayName = "Pull · Hypertrophy",
            displayRationale = "Focus on biceps.",
            userProfile = profile
        )

        val curlInstance = session.exercises.first()
        val set1 = curlInstance.sets.first()
        now += 60_000L
        workoutRepo.logSetCompletion(
            setId = set1.id,
            performance = SetPerformanceInput(
                reps = 10,
                weight = 25.0,
                rpe = 7.5f,
                rir = 2,
                feltManageable = true,
                completedAtTimestamp = now,
                isCompleted = true
            )
        )

        val loaded = workoutRepo.loadSubstitutionCandidates(session.id, curlInstance.id)
            as SubstitutionCandidatesResult.Ready
        assertThat(loaded.preservedResolvedSetCount).isEqualTo(1)
        assertThat(loaded.openSetIds).hasSize(2)

        now += 30_000L
        val applied = workoutRepo.substituteExercise(
            sessionId = session.id,
            workoutExerciseId = curlInstance.id,
            expectedOpenSetIds = loaded.openSetIds,
            expectedProfileRevision = loaded.expectedProfileRevision,
            candidateExerciseId = "cable-curl"
        )

        // Original exercise preserves completed Set 1 only; substitute is inserted at index 1; lat-pulldown shifts to 2.
        assertThat(applied.activeExerciseIndex).isEqualTo(1)
        assertThat(applied.session.exercises.map { it.exerciseId })
            .containsExactly("bicep-curl", "cable-curl", "lat-pulldown")
            .inOrder()
        assertThat(applied.session.exercises[0].sets.map { it.id }).containsExactly(set1.id)
        assertThat(applied.session.exercises[0].sets.single().completedWeight).isEqualTo(25.0)
        val substituted = applied.session.exercises[1]
        assertThat(substituted.sets).hasSize(2)
        assertThat(substituted.substitution?.plannedExerciseId).isEqualTo("bicep-curl")
        assertThat(substituted.substitution?.replacedWorkoutExerciseId).isEqualTo(curlInstance.id)
        assertThat(substituted.substitution?.plannedPrescription?.targetSets).isEqualTo(3)

        // Log one set on the substitute and complete the workout.
        now += 60_000L
        workoutRepo.logSetCompletion(
            setId = substituted.sets.first().id,
            performance = SetPerformanceInput(
                reps = 11,
                weight = 30.0,
                completedAtTimestamp = now,
                isCompleted = true
            )
        )
        now += 60_000L
        workoutRepo.completeWorkout(session.id, actualDurationMinutes = 12)

        // History detail retains both original completed work and substitution provenance.
        val detail = checkNotNull(historyRepo.observeDetail(session.id).first())
        assertThat(detail.session.exercises.map { it.exerciseId })
            .containsExactly("bicep-curl", "cable-curl", "lat-pulldown")
            .inOrder()
        assertThat(detail.session.exercises[1].substitution?.plannedExerciseId).isEqualTo("bicep-curl")

        // Weekly dose ledger credits completed work strictly under performed exercises (1 + 1 = 2 Biceps sets).
        val allExercises = app.container.exerciseCatalog.getAllExercises().first()
        val week = TrainingWeek.containing(Instant.ofEpochMilli(now), ZoneId.of("UTC"))
        val ledger = WeeklyDoseLedgerCalculator().calculate(
            sessions = listOf(detail.session),
            exercisesById = allExercises.associateBy { it.id },
            policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
            week = week,
            catalogVersion = "test-catalog",
            reviewPolicyVersion = 2
        )
        assertThat(ledger.directPrimarySets["Biceps"]).isEqualTo(2)

        // Current archive export -> deleteAll -> restore preserves substitution provenance losslessly.
        val bytes = ByteArrayOutputStream().also { out -> backupRepo.exportTo { out } }.toByteArray()
        val exported = LocalDataArchiveCodec.read(bytes.inputStream())
        assertThat(exported.metadata.archiveVersion).isEqualTo(LocalDataArchiveFormat.ARCHIVE_VERSION)
        // Refuses writing substitution data to archive version 11.
        assertThrows(IllegalArgumentException::class.java) {
            LocalDataArchiveCodec.write(
                exported.copy(metadata = exported.metadata.copy(archiveVersion = 11))
            ) { ByteArrayOutputStream() }
        }
        // Rejects "substitution" field inside an archive claiming version 11.
        val downgraded = bytes.decodeToString().replace(
            "\"archiveVersion\":${LocalDataArchiveFormat.ARCHIVE_VERSION}",
            "\"archiveVersion\":11"
        )
        val rejection = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(downgraded.byteInputStream())
        }
        assertThat(rejection.rejection).isEqualTo(ArchiveRejection.MALFORMED)

        backupRepo.deleteAllLocalData()
        backupRepo.restoreFrom(bytes.inputStream())
        val restored = checkNotNull(historyRepo.observeDetail(session.id).first())
        assertThat(restored.session.exercises[1].substitution).isEqualTo(substituted.substitution)
    }

    @Test
    fun zeroCompletedSetsSwapReplacesInPlaceAndRejectsStaleOpenSets() = runBlocking {
        val profile = saveFullGymProfile()
        val session = workoutRepo.startWorkoutFromTemplate(
            template = WorkoutTemplate(
                id = "t1",
                name = "Arms",
                notes = "",
                createdAtTimestamp = 100L,
                updatedAtTimestamp = 100L,
                weightUnit = WeightUnit.LBS,
                exercises = listOf(
                    PlannedExercise("bicep-curl", ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 12)))
                )
            ),
            userProfile = profile
        )
        val ex = session.exercises.single()
        val loaded = workoutRepo.loadSubstitutionCandidates(session.id, ex.id) as SubstitutionCandidatesResult.Ready

        // Stale open set IDs are refused without mutating the database.
        val staleError = assertThrows(LiveWorkoutEditException::class.java) {
            runBlocking {
                workoutRepo.substituteExercise(
                    sessionId = session.id,
                    workoutExerciseId = ex.id,
                    expectedOpenSetIds = listOf("stale-id"),
                    expectedProfileRevision = loaded.expectedProfileRevision,
                    candidateExerciseId = "cable-curl"
                )
            }
        }
        assertThat(staleError.failure).isEqualTo(LiveWorkoutEditFailure.STALE_SESSION)

        // Fresh apply replaces in place while retaining planned identity and targets.
        val applied = workoutRepo.substituteExercise(
            sessionId = session.id,
            workoutExerciseId = ex.id,
            expectedOpenSetIds = loaded.openSetIds,
            expectedProfileRevision = loaded.expectedProfileRevision,
            candidateExerciseId = "cable-curl"
        )
        assertThat(applied.session.exercises).hasSize(1)
        val replaced = applied.session.exercises.single()
        assertThat(replaced.id).isEqualTo(ex.id)
        assertThat(replaced.exerciseId).isEqualTo("cable-curl")
        assertThat(replaced.substitution?.plannedExerciseId).isEqualTo("bicep-curl")
        assertThat(replaced.substitution?.replacedWorkoutExerciseId).isNull()
    }

    @Test
    fun liveWarmupWorkingSetAndManualExerciseAppendPreserveInvariants() = runBlocking {
        val profile = saveFullGymProfile()
        val session = workoutRepo.startWorkoutFromTemplate(
            template = WorkoutTemplate(
                id = "t-live",
                name = "Custom Upper",
                notes = "",
                createdAtTimestamp = 100L,
                updatedAtTimestamp = 100L,
                weightUnit = WeightUnit.LBS,
                exercises = listOf(
                    PlannedExercise(
                        "bicep-curl",
                        ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 12), targetWeight = 25.0)
                    )
                )
            ),
            userProfile = profile
        )
        val ex = session.exercises.single()

        // Quick warm-up before any set is resolved inserts at setNumber 1 and shifts open work sets.
        val warmup1 = workoutRepo.addWarmupSet(session.id, ex.id)
        val afterWarmup1 = warmup1.session.exercises.single()
        assertThat(afterWarmup1.prescription.targetSets).isEqualTo(2)
        assertThat(afterWarmup1.sets.map { it.setNumber to it.type })
            .containsExactly(1 to SetType.WARMUP, 2 to SetType.NORMAL, 3 to SetType.NORMAL)
            .inOrder()
        assertThat(afterWarmup1.sets.first().targetWeight).isNull()

        // Add an extra working set appends at the end with the prescription's planned weight.
        val extraWork = workoutRepo.addWorkingSet(session.id, ex.id)
        val afterWork = extraWork.session.exercises.single()
        assertThat(afterWork.sets.last().type).isEqualTo(SetType.NORMAL)
        assertThat(afterWork.sets.last().setNumber).isEqualTo(4)
        assertThat(afterWork.sets.last().targetWeight).isEqualTo(25.0)

        // Log set 1, then add another warm-up: resolved set 1 is never renumbered.
        now += 10_000L
        workoutRepo.logSetCompletion(
            afterWork.sets.first().id,
            SetPerformanceInput(reps = 8, weight = 10.0, completedAtTimestamp = now, isCompleted = true)
        )
        val warmup2 = workoutRepo.addWarmupSet(session.id, ex.id)
        assertThat(warmup2.session.exercises.single().sets.first().id).isEqualTo(afterWork.sets.first().id)
        assertThat(warmup2.session.exercises.single().sets.last().setNumber).isEqualTo(5)
        assertThat(warmup2.session.exercises.single().sets.last().type).isEqualTo(SetType.WARMUP)

        // Append an exercise in a manual/template session succeeds.
        val appended = workoutRepo.appendExercise(session.id, "cable-curl")
        assertThat(appended.exerciseIndex).isEqualTo(1)
        assertThat(appended.session.exercises.map { it.exerciseId })
            .containsExactly("bicep-curl", "cable-curl")
            .inOrder()
    }

    private suspend fun saveFullGymProfile(): UserProfile {
        val profile = UserProfile(
            id = UserProfile.DEFAULT_PROFILE_ID,
            name = "Tester",
            goals = linkedSetOf(FitnessGoal.BUILD_MUSCLE),
            preferredDurationMinutes = 50,
            daysPerWeek = 4,
            availableEquipment = StandardEquipment.FULL_GYM,
            preferredUnit = WeightUnit.LBS,
            onboardingCompleted = true,
            personalizationCompleted = true,
            movementCapabilities = MovementCapabilities.from(
                MovementCapabilityType.entries.associateWith { CapabilityLevel.COMFORTABLE }
            )
        )
        profileRepo.saveProfile(profile)
        return profileRepo.getProfileOnce()
    }
}
