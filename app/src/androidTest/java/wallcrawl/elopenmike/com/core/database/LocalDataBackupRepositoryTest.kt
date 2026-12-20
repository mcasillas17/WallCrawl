package wallcrawl.elopenmike.com.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveCodec
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveException
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveFixtures
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveFormat
import wallcrawl.elopenmike.com.core.backup.LocalDataRestoreRefusedException
import wallcrawl.elopenmike.com.core.database.entity.WeeklyDoseLedgerStateEntity
import wallcrawl.elopenmike.com.core.database.repository.LocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineLocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.toUserProfileEntity
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.CapabilityLevel
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.MovementCapabilities
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.hasRequiredEquipment
import wallcrawl.elopenmike.com.core.model.SelectedCondition
import wallcrawl.elopenmike.com.core.model.SessionConditionContext
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.database.repository.ConditionContextCodec
import wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity

/**
 * Export, restore, and deletion against a real Room database.
 *
 * The transaction, cascade, and foreign-key claims in this feature can only be checked
 * against real SQLite, so these cases run here rather than against a fake.
 */
@RunWith(AndroidJUnit4::class)
class LocalDataBackupRepositoryTest {
    @Test fun dumbbellRackSurvivesExportDeleteRestoreInItsSourceUnit() = runBlocking<Unit> {
        val profiles = OfflineUserProfileRepository(database.userProfileDao())
        val rack = wallcrawl.elopenmike.com.core.model.DumbbellRack(
            wallcrawl.elopenmike.com.core.model.WeightUnit.LBS, listOf(5.0, 12.5, 20.0))
        profiles.updateDumbbellRackIfUnchanged(null, rack)
        profiles.updateUnit(wallcrawl.elopenmike.com.core.model.WeightUnit.KG)
        val bytes = ByteArrayOutputStream().also { repository.exportTo { it } }.toByteArray()
        repository.deleteAllLocalData()
        repository.restoreFrom(bytes.inputStream())
        assertThat(profiles.getProfileOnce().dumbbellRack).isEqualTo(rack)
        assertThat(profiles.getProfileOnce().preferredUnit).isEqualTo(wallcrawl.elopenmike.com.core.model.WeightUnit.KG)
    }

    @Test fun historicalMobilityPreservesRepetitionsHoldAndOpaqueIdsAcrossRoom() = runBlocking<Unit> {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val bytes = assets.open("archives/v7-reported.json").use { it.readBytes() }
        val expected = LocalDataArchiveCodec.read(bytes.inputStream()).snapshot
        repository.restoreFrom(bytes.inputStream())
        assertThat(database.completedWorkoutHistoryDao().getCompletedTimestamps()).isEmpty()
        val output = ByteArrayOutputStream().also { repository.exportTo { it } }
        val exported = LocalDataArchiveCodec.read(output.toByteArray().inputStream())
        assertThat(exported.metadata.archiveVersion).isEqualTo(LocalDataArchiveFormat.ARCHIVE_VERSION)
        assertThat(exported.snapshot).isEqualTo(expected)

        // Version 8 also permits the old Room separator inside an opaque ID.
        val ids = linkedSetOf("one|", "two|||three", " four ")
        val updated = exported.copy(snapshot = expected.copy(profile = expected.profile!!.copy(reportedConditions = ids)))
        val current = ByteArrayOutputStream().also { LocalDataArchiveCodec.write(updated) { it } }
        repository.deleteAllLocalData()
        repository.restoreFrom(current.toByteArray().inputStream())
        val reexport = ByteArrayOutputStream().also { repository.exportTo { it } }
        assertThat(LocalDataArchiveCodec.read(reexport.toByteArray().inputStream()).snapshot).isEqualTo(updated.snapshot)
    }

    @Test fun individualConditionEditsPreserveOpaqueReportsAndRoundTripThroughArchive() = runBlocking<Unit> {
        val profiles = OfflineUserProfileRepository(database.userProfileDao())
        val opaque = " future|||condition "
        profiles.saveProfile(UserProfile(reportedConditions = setOf(opaque)))
        val ids = setOf("piriformis_syndrome", "gluteal_tendinopathy", "lumbar_radiculopathy", "nonspecific_low_back_pain",
            "rotator_cuff_related_shoulder_pain", "lateral_elbow_tendinopathy", "carpal_tunnel_syndrome", "patellofemoral_pain")
        assertThat(wallcrawl.elopenmike.com.core.model.ReportedCondition.ids).containsExactlyElementsIn(ids)
        for (id in ids) profiles.setReportedCondition(id, true)
        val profile = profiles.getProfileOnce()
        assertThat(profile.reportedConditions).containsExactlyElementsIn(ids + opaque)
        assertThat(profile.activeConditions).isEmpty()
        profiles.setReportedCondition("piriformis_syndrome", true)
        assertThat(profiles.getProfileOnce().revision).isEqualTo(profile.revision)

        val bytes = ByteArrayOutputStream().also { repository.exportTo { it } }.toByteArray()
        repository.deleteAllLocalData()
        repository.restoreFrom(bytes.inputStream())
        assertThat(profiles.getProfileOnce().reportedConditions).containsExactlyElementsIn(ids + opaque)
        profiles.setReportedCondition(opaque, false)
        assertThat(profiles.getProfileOnce().reportedConditions).containsExactlyElementsIn(ids)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { profiles.setReportedCondition(opaque, true) } }
    }

    @Test fun conditionRowsSurviveExportDeleteAndRestore() = runBlocking<Unit> {
        seedFixtureData()
        val context = SessionConditionContext(1, 1,
            listOf(SelectedCondition("z-future", 2, mapOf("q" to "unknown")), SelectedCondition("a-future", 1, emptyMap())),
            mapOf("z-future" to "v1", "a-future" to "v1"), emptyList(), emptyList(), listOf("z-event", "a-event"))
        val db = database.openHelper.writableDatabase
        val sessionId = database.localDataBackupDao().selectRecommendationRecords().first().sessionId
        db.execSQL("UPDATE user_profiles SET activeConditionsJson = ?, trainingConstraintsJson = ?", arrayOf(
            ConditionContextCodec.encodeSelections(context.selectedConditions), "KNEE_SENSITIVE|||FUTURE_SENSITIVE"))
        db.execSQL("UPDATE workout_sessions SET conditionContextJson = ? WHERE id = ?", arrayOf(ConditionContextCodec.encodeSession(context), sessionId))
        db.execSQL("UPDATE workout_recommendation_records SET conditionContextDigest = ? WHERE sessionId = ?", arrayOf(context.canonicalDigest, sessionId))
        db.execSQL("UPDATE workout_exercises SET purpose = ?", arrayOf("SUPPORTIVE"))
        db.execSQL("UPDATE workout_template_exercises SET purpose = ?", arrayOf("SUPPORTIVE"))
        val before = database.localDataBackupDao().readAll()
        val output = ByteArrayOutputStream()
        repository.exportTo { output }
        repository.deleteAllLocalData()
        repository.restoreFrom(ByteArrayInputStream(output.toByteArray()))
        assertThat(database.localDataBackupDao().readAll()).isEqualTo(before)
    }

    @Test fun pendingMarkerRoundTripsAndSurvivesUntilExplicitDeleteAll() = runBlocking<Unit> {
        val marker = ConditionReassessmentPendingEntity("default_user", "future-condition", "future-exercise", "event-1",
            "a".repeat(64), 99, 100, "deleted-set-id")
        database.conditionReassessmentDao().upsertIfNewer(marker)
        val output = ByteArrayOutputStream()
        repository.exportTo { output }
        assertThat(repository.isRestoreAllowed()).isFalse()
        assertThrows(LocalDataRestoreRefusedException::class.java) {
            runBlocking { repository.restoreFrom(ByteArrayInputStream(output.toByteArray())) }
        }
        assertThat(database.conditionReassessmentDao().forProfile("default_user")).containsExactly(marker)
        repository.deleteAllLocalData()
        assertThat(database.conditionReassessmentDao().forProfile("default_user")).isEmpty()
        repository.restoreFrom(ByteArrayInputStream(output.toByteArray()))
        assertThat(database.conditionReassessmentDao().forProfile("default_user")).containsExactly(marker)
    }

    @Test fun directArchiveWriterRefusesEveryConditionCarrier() {
        val original = LocalDataArchiveFixtures.snapshot()
        val context = SessionConditionContext(1, 1, emptyList(), emptyMap(), emptyList(), emptyList(), emptyList())
        val session = original.sessions.first()
        val template = original.templates.first()
        val snapshots = listOf(
            original.copy(profile = original.profile!!.copy(activeConditions = listOf(SelectedCondition("future", 1, emptyMap())))),
            original.copy(sessions = listOf(session.copy(conditionContext = context))),
            original.copy(recommendationRecords = listOf(original.recommendationRecords.first().copy(conditionContextDigest = context.canonicalDigest))),
            original.copy(sessions = listOf(session.copy(exercises = session.exercises.map {
                it.copy(prescription = it.prescription.copy(purpose = PrescriptionPurpose.SUPPORTIVE))
            }))),
            original.copy(templates = listOf(template.copy(exercises = template.exercises.map {
                it.copy(prescription = it.prescription.copy(purpose = PrescriptionPurpose.SUPPORTIVE))
            })))
        )
        snapshots.forEach { snapshot ->
            var opened = false
            val failure = assertThrows(IllegalArgumentException::class.java) {
                LocalDataArchiveCodec.write(LocalDataArchiveFixtures.archive(snapshot = snapshot).let { it.copy(metadata = it.metadata.copy(archiveVersion = 6)) }) {
                    opened = true; ByteArrayOutputStream()
                }
            }
            assertThat(failure).hasMessageThat().contains("Condition-aware data")
            assertThat(opened).isFalse()
        }
    }

    @Test fun unresolvedLegacyConstraintsRefuseExportBeforeDestinationOpens() = runBlocking {
        val profile = LocalDataArchiveFixtures.profile().copy(
            unresolvedTrainingConstraintsRaw = "KNEE_SENSITIVE|||FUTURE_SENSITIVE")
        database.userProfileDao().insertOrUpdate(profile.toUserProfileEntity())
        val archive = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(profile = profile)).let { it.copy(metadata = it.metadata.copy(archiveVersion = 6)) }
        var opened = false
        assertThrows(IllegalArgumentException::class.java) {
            LocalDataArchiveCodec.write(archive) {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertThat(opened).isFalse()
        assertThat(database.userProfileDao().getProfile(profile.id)?.trainingConstraintsJson)
            .isEqualTo("KNEE_SENSITIVE|||FUTURE_SENSITIVE")
    }

    private lateinit var database: WallCrawlDatabase
    private lateinit var repository: LocalDataBackupRepository

    /** The gate production shares between the destructive path and ordinary writers. */
    private val writeGate = Mutex()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WallCrawlDatabase::class.java
        ).build()
        repository = OfflineLocalDataBackupRepository(
            backupDao = database.localDataBackupDao(),
            appVersionName = "test",
            appVersionCode = 1L,
            catalogCommit = { "test-commit" },
            localDataWriteGate = writeGate
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exportDeleteImport_reproducesTheSameLogicalState() = runBlocking {
        seedFixtureData()
        val beforeRows = database.localDataBackupDao().readAll()

        val document = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()
        repository.deleteAllLocalData()
        assertThat(database.localDataBackupDao().readAll().sessions).isEmpty()

        val result = repository.restoreFrom(ByteArrayInputStream(document))

        assertThat(result.sessionCount).isEqualTo(beforeRows.sessions.size)
        assertThat(result.templateCount).isEqualTo(beforeRows.templates.size)
        assertThat(result.onboardingCompleted).isTrue()
        val afterRows = database.localDataBackupDao().readAll()
        assertThat(afterRows).isEqualTo(beforeRows)
        // Recommendation provenance cannot be rebuilt from history, so the round trip has
        // to carry it rather than quietly dropping it on restore.
        assertThat(afterRows.recommendationRecords.map { it.sessionId })
            .containsExactly("session-1", "session-2")
        assertThat(afterRows.recommendationRecords.single { it.sessionId == "session-2" }.outcome)
            .isEqualTo("REPAIRED")
    }

    @Test
    fun restoreOldVersions_keepsTheNineteenItemInventoryWithoutBandDefaults() = runBlocking {
        listOf(1, 2).forEach { version ->
            val archive = LocalDataArchiveFixtures.archive(
                metadata = LocalDataArchiveFixtures.metadata(archiveVersion = version),
                snapshot = LocalDataArchiveFixtures.snapshot(
                    profile = LocalDataArchiveFixtures.profile().copy(availableEquipment = StandardEquipment.FULL_GYM),
                    recommendationRecords = emptyList()
                )
            )
            val document = ByteArrayOutputStream().also { sink ->
                LocalDataArchiveCodec.write(archive) { sink }
            }.toByteArray()
            repository.restoreFrom(ByteArrayInputStream(document))
            val saved = OfflineUserProfileRepository(database.userProfileDao()).getProfileOnce()
            assertThat(saved.availableEquipment).containsExactlyElementsIn(StandardEquipment.FULL_GYM).inOrder()
            repository.deleteAllLocalData()
        }
    }

    @Test
    fun explicitBandSetupsAndUnknownToken_surviveExportRestoreIntoProfileRepository() = runBlocking {
        val equipment = StandardEquipment.FULL_GYM + StandardEquipment.BAND_SETUPS + "Future band anchor"
        val archive = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                profile = LocalDataArchiveFixtures.profile().copy(availableEquipment = equipment)
            )
        )
        val initial = ByteArrayOutputStream().also { sink ->
            LocalDataArchiveCodec.write(archive) { sink }
        }.toByteArray()
        repository.restoreFrom(ByteArrayInputStream(initial))
        val exported = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()
        assertThat(LocalDataArchiveCodec.read(ByteArrayInputStream(exported)).snapshot.profile?.availableEquipment)
            .containsExactlyElementsIn(equipment).inOrder()
        repository.deleteAllLocalData()
        repository.restoreFrom(ByteArrayInputStream(exported))

        val saved = OfflineUserProfileRepository(database.userProfileDao()).getProfileOnce()
        assertThat(saved.availableEquipment).containsExactlyElementsIn(equipment).inOrder()
        val facePull = Exercise(
            id = "banded-face-pull", name = "Banded Face Pull",
            primaryMuscles = listOf("Back"), listedEquipment = listOf(StandardEquipment.RESISTANCE_BAND),
            type = ExerciseType.WEIGHT_REPS
        )
        assertThat(facePull.hasRequiredEquipment(saved.availableEquipment)).isTrue()
        assertThat(facePull.hasRequiredEquipment(saved.availableEquipment - StandardEquipment.BAND_SETUPS.toSet()))
            .isFalse()
    }

    @Test
    fun export_keepsTheActiveWorkoutAndItsOneActiveInvariant() = runBlocking {
        seedFixtureData()

        val document = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()
        val archive = LocalDataArchiveCodec.read(ByteArrayInputStream(document))

        val active = archive.snapshot.sessions.filter { it.status == SessionStatus.IN_PROGRESS }
        assertThat(active).hasSize(1)
        assertThat(active.single().id).isEqualTo("session-4")

        repository.deleteAllLocalData()
        repository.restoreFrom(ByteArrayInputStream(document))
        assertThat(database.workoutSessionDao().getActiveSession()?.session?.id)
            .isEqualTo("session-4")
    }

    @Test
    fun restore_isRefusedWhenTheDestinationStillHoldsData() = runBlocking {
        seedFixtureData()
        val document = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()

        assertThat(repository.isRestoreAllowed()).isFalse()
        assertThrows(LocalDataRestoreRefusedException::class.java) {
            runBlocking { repository.restoreFrom(ByteArrayInputStream(document)) }
        }

        // Nothing was replaced or merged: the existing history is untouched.
        assertThat(database.localDataBackupDao().countSessions()).isEqualTo(4)
    }

    @Test
    fun restore_isAllowedOverABootstrapProfileButNotACompletedOne() = runBlocking {
        val profileRepository = OfflineUserProfileRepository(database.userProfileDao())
        // Reading the profile before onboarding finishes creates the bootstrap row.
        profileRepository.getProfileOnce()
        assertThat(repository.isRestoreAllowed()).isTrue()

        profileRepository.saveUserProfile(
            UserProfile(onboardingCompleted = true)
        )
        assertThat(repository.isRestoreAllowed()).isFalse()
    }

    @Test
    fun restore_replacesTheBootstrapProfileRatherThanCollidingWithIt() = runBlocking {
        val document = exportedFixtureDocument()
        OfflineUserProfileRepository(database.userProfileDao()).getProfileOnce()

        repository.restoreFrom(ByteArrayInputStream(document))

        val profiles = database.localDataBackupDao().selectProfiles()
        assertThat(profiles).hasSize(1)
        assertThat(profiles.single().revision).isEqualTo(7L)
        assertThat(profiles.single().name).isEqualTo("Crawler")
    }

    @Test
    fun restore_writesNothingWhenTheArchiveIsRejected() = runBlocking {
        val damaged = String(exportedFixtureDocument(), Charsets.UTF_8)
            .replace("\"completedReps\":8", "\"completedReps\":88")

        assertThrows(LocalDataArchiveException::class.java) {
            runBlocking { repository.restoreFrom(damaged.byteInputStream()) }
        }

        val rows = database.localDataBackupDao().readAll()
        assertThat(rows.profiles).isEmpty()
        assertThat(rows.sessions).isEmpty()
        assertThat(rows.templates).isEmpty()
        assertThat(rows.sets).isEmpty()
    }

    @Test
    fun restore_clearsTheDerivedLedgerCacheInsteadOfTrustingIt() = runBlocking {
        val document = exportedFixtureDocument()
        database.weeklyDoseLedgerStateDao().upsertCachedLedger(staleLedgerRow())

        repository.restoreFrom(ByteArrayInputStream(document))

        val cached = database.weeklyDoseLedgerStateDao().findCachedLedger(
            profileId = UserProfile.DEFAULT_PROFILE_ID,
            weekStartEpochDay = 20_000L,
            timeZoneId = "UTC",
            policyVersion = "PRIMARY_ONLY_V1"
        )
        assertThat(cached).isNull()
    }

    @Test
    fun deleteAll_removesEveryUserOwnedRowAndTheDerivedCache() = runBlocking {
        seedFixtureData()
        database.weeklyDoseLedgerStateDao().upsertCachedLedger(staleLedgerRow())

        repository.deleteAllLocalData()

        val rows = database.localDataBackupDao().readAll()
        assertThat(rows.profiles).isEmpty()
        assertThat(rows.templates).isEmpty()
        assertThat(rows.templateExercises).isEmpty()
        assertThat(rows.sessions).isEmpty()
        assertThat(rows.sessionExercises).isEmpty()
        assertThat(rows.sets).isEmpty()
        assertThat(rows.recommendationRecords).isEmpty()
        assertThat(
            database.weeklyDoseLedgerStateDao().findCachedLedger(
                profileId = UserProfile.DEFAULT_PROFILE_ID,
                weekStartEpochDay = 20_000L,
                timeZoneId = "UTC",
                policyVersion = "PRIMARY_ONLY_V1"
            )
        ).isNull()
        assertThat(repository.isRestoreAllowed()).isTrue()
    }

    @Test
    fun deleteAll_isSafeToRunTwice() = runBlocking {
        seedFixtureData()

        repository.deleteAllLocalData()
        repository.deleteAllLocalData()

        assertThat(database.localDataBackupDao().countSessions()).isEqualTo(0)
    }

    @Test
    fun export_capturesAPointInTimeSnapshotOfParentsAndChildren() = runBlocking<Unit> {
        seedFixtureData()
        val workoutRepository = OfflineWorkoutRepository(
            sessionDao = database.workoutSessionDao(),
            setDao = database.workoutSetDao()
        )

        val document = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()
        workoutRepository.logSetCompletion(
            setId = "session-4-set-2",
            performance = SetPerformanceInput(
                reps = 12,
                isCompleted = true,
                completedAtTimestamp = 1_700_500_900_000L
            )
        )

        val archive = LocalDataArchiveCodec.read(ByteArrayInputStream(document))
        val archivedSet = archive.snapshot.sessions
            .flatMap { it.exercises }
            .flatMap { it.sets }
            .single { it.id == "session-4-set-2" }
        // The archive is the state at the moment it was read, not a later re-read.
        assertThat(archivedSet.isCompleted).isFalse()
        assertThat(database.workoutSetDao().getSetById("session-4-set-2")?.isCompleted).isTrue()

        // Every set in the archive still has the exercise it belongs to.
        val exerciseIds = archive.snapshot.sessions.flatMap { it.exercises }.map { it.id }.toSet()
        val parents = archive.snapshot.sessions
            .flatMap { it.exercises }
            .flatMap { it.sets }
            .map { it.workoutExerciseId }
            .toSet()
        assertThat(exerciseIds).containsAtLeastElementsIn(parents)
    }

    @Test
    fun exportDeleteImport_reproducesStateTheAppItselfWrote() = runBlocking {
        // The headline round trip, seeded through the production write paths rather than
        // through the archive, so the encodings only those paths produce are exercised too.
        val profileRepository = OfflineUserProfileRepository(
            userProfileDao = database.userProfileDao(),
            localDataWriteGate = writeGate
        )
        val templateRepository = OfflineWorkoutTemplateRepository(
            templateDao = database.workoutTemplateDao(),
            exerciseCatalog = InMemoryExerciseCatalog(CATALOG_EXERCISES),
            localDataWriteGate = writeGate
        )
        val workoutRepository = OfflineWorkoutRepository(
            sessionDao = database.workoutSessionDao(),
            setDao = database.workoutSetDao()
        )

        profileRepository.saveProfile(appWrittenProfile())
        profileRepository.updateThemePreference(
            wallcrawl.elopenmike.com.core.model.ThemePreference.LIGHT
        )
        val template = appWrittenTemplate()
        templateRepository.saveTemplate(template)
        val session = workoutRepository.startWorkoutFromTemplate(
            template = template,
            userProfile = profileRepository.getProfileOnce()
        )
        workoutRepository.logSetCompletion(
            setId = session.exercises.first().sets.first().id,
            performance = SetPerformanceInput(
                reps = 9,
                weight = 42.5,
                rpe = 8f,
                rir = 2,
                feltManageable = true,
                completedAtTimestamp = 1_700_600_000_000L,
                isCompleted = true
            )
        )

        val beforeRows = database.localDataBackupDao().readAll()
        val document = ByteArrayOutputStream().also { sink -> repository.exportTo { sink } }.toByteArray()
        repository.deleteAllLocalData()
        repository.restoreFrom(ByteArrayInputStream(document))

        assertThat(database.localDataBackupDao().readAll()).isEqualTo(beforeRows)
    }

    @Test
    fun deleteAll_cannotBeUndoneByAProfileWriteThatWasAlreadyInFlight() = runBlocking {
        val profileRepository = OfflineUserProfileRepository(
            userProfileDao = database.userProfileDao(),
            localDataWriteGate = writeGate
        )
        profileRepository.saveProfile(appWrittenProfile())

        // Both operations are launched together. Whichever order the gate grants them, the
        // deletion must be the last word: the shared gate makes each profile update one
        // atomic read-modify-write, so it can never read before a deletion and write after.
        coroutineScope {
            val write = async {
                repeat(20) {
                    profileRepository.updateThemePreference(
                        wallcrawl.elopenmike.com.core.model.ThemePreference.DARK
                    )
                }
            }
            val delete = async { repository.deleteAllLocalData() }
            write.await()
            delete.await()
        }

        // Asserted on exactly what the race left behind, with no second deletion to hide it.
        // A profile write that wins the gate after the deletion finds no row and starts from
        // the bootstrap default, so a row may exist — but the onboarded profile the user
        // erased must never come back, and the app must still accept a restore.
        val survivingProfile = database.localDataBackupDao().selectProfiles().singleOrNull()
        assertThat(survivingProfile?.onboardingCompleted ?: false).isFalse()
        assertThat(survivingProfile?.name ?: UserProfile().name).isEqualTo(UserProfile().name)
        assertThat(database.localDataBackupDao().countSessions()).isEqualTo(0)
        assertThat(database.localDataBackupDao().countTemplates()).isEqualTo(0)
        assertThat(repository.isRestoreAllowed()).isTrue()
    }

    private fun appWrittenProfile() = UserProfile(
        name = "Crawler",
        daysPerWeek = 4,
        preferredDurationMinutes = 55,
        availableEquipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
        onboardingCompleted = true,
        confirmedStartingLoads = mapOf("dumbbell-curl" to 12.5),
        movementCapabilities = MovementCapabilities.from(
            MovementCapabilityType.entries.associateWith { CapabilityLevel.COMFORTABLE }
        )
    )

    private fun appWrittenTemplate() = WorkoutTemplate(
        id = "app-written-template",
        name = "Arms",
        notes = "Written through the editor's repository",
        createdAtTimestamp = 1_700_000_000_000L,
        updatedAtTimestamp = 1_700_000_000_000L,
        weightUnit = wallcrawl.elopenmike.com.core.model.WeightUnit.LBS,
        exercises = listOf(
            PlannedExercise(
                exerciseId = "dumbbell-curl",
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 2,
                    repRange = RepRange(8, 10),
                    targetWeight = 42.5,
                    restSeconds = 90
                ),
                notes = "Slow eccentric"
            )
        )
    )

    private suspend fun seedFixtureData() {
        val document = ByteArrayOutputStream().also {
            LocalDataArchiveCodec.write(LocalDataArchiveFixtures.archive()) { it }
        }.toByteArray()
        repository.restoreFrom(ByteArrayInputStream(document))
    }

    private fun exportedFixtureDocument(): ByteArray = ByteArrayOutputStream().also { sink ->
        LocalDataArchiveCodec.write(LocalDataArchiveFixtures.archive()) { sink }
    }.toByteArray()

    private fun staleLedgerRow() = WeeklyDoseLedgerStateEntity(
        profileId = UserProfile.DEFAULT_PROFILE_ID,
        weekStartEpochDay = 20_000L,
        timeZoneId = "UTC",
        policyVersion = "PRIMARY_ONLY_V1",
        catalogVersion = "stale",
        reviewPolicyVersion = 1,
        ledgerPayload = "{}",
        sourceFingerprint = "stale",
        generatedAtTimestamp = 1L
    )

    private companion object {
        val CATALOG_EXERCISES = listOf(
            Exercise(
                id = "dumbbell-curl",
                name = "Dumbbell Curl",
                primaryMuscles = listOf("Biceps"),
                listedEquipment = listOf("Dumbbell"),
                type = ExerciseType.WEIGHT_REPS
            )
        )
    }
}
