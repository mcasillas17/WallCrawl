package wallcrawl.elopenmike.com.core.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.WallCrawlDatabase
import wallcrawl.elopenmike.com.core.database.repository.OfflineCustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineLocalDataBackupRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.UserProfile

@RunWith(AndroidJUnit4::class)
class LocalDataArchiveCustomExerciseTest {

    private lateinit var db: WallCrawlDatabase
    private val gate = Mutex()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WallCrawlDatabase::class.java
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roundTripPreservesActiveAndDeletedCustomExercisesAcrossExportDeleteAllAndRestore() = runBlocking {
        val active = CustomExercise(
            id = CustomExercise.newId(),
            name = "Belt Squat",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS, StandardMuscles.GLUTES),
            secondaryMuscles = listOf(StandardMuscles.CORE),
            listedEquipment = listOf(StandardEquipment.MACHINE),
            setupNotes = "Pause 1s at bottom",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 2_000L
        )
        val deleted = CustomExercise(
            id = CustomExercise.newId(),
            name = "Retired Meadow Row",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.LATS),
            listedEquipment = listOf(StandardEquipment.BARBELL),
            setupNotes = "",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 3_000L,
            deletedAtTimestamp = 3_000L
        )

        val profileRepo = OfflineUserProfileRepository(db.userProfileDao(), gate)
        profileRepo.saveUserProfile(UserProfile(onboardingCompleted = true))
        val customRepo = OfflineCustomExerciseRepository(db, gate)
        customRepo.saveCustomExercise(active)
        db.localDataBackupDao().insertCustomExercises(listOf(wallcrawl.elopenmike.com.core.database.entity.CustomExerciseEntity(
            id = deleted.id,
            name = deleted.name,
            exerciseType = deleted.type.name,
            primaryMusclesJson = deleted.primaryMuscles.joinToString("|||"),
            secondaryMusclesJson = "",
            listedEquipmentJson = deleted.listedEquipment.joinToString("|||"),
            setupNotes = deleted.setupNotes,
            createdAtTimestamp = deleted.createdAtTimestamp,
            updatedAtTimestamp = deleted.updatedAtTimestamp,
            deletedAtTimestamp = deleted.deletedAtTimestamp
        )))

        val backupRepo = OfflineLocalDataBackupRepository(
            backupDao = db.localDataBackupDao(),
            appVersionName = "test",
            appVersionCode = 1L,
            catalogCommit = { "test-commit" },
            localDataWriteGate = gate,
            currentTimeMillis = { 10_000L }
        )

        assertThat(backupRepo.isRestoreAllowed()).isFalse()
        val exported = ByteArrayOutputStream()
        backupRepo.exportTo { exported }

        // Delete-all removes both active and tombstoned custom exercises.
        backupRepo.deleteAllLocalData()
        assertThat(customRepo.getAllExercisesIncludingDeleted()).isEmpty()
        assertThat(backupRepo.isRestoreAllowed()).isTrue()

        // A device with only a custom exercise blocks restore until deleted.
        customRepo.saveCustomExercise(active)
        assertThat(backupRepo.isRestoreAllowed()).isFalse()
        backupRepo.deleteAllLocalData()
        assertThat(backupRepo.isRestoreAllowed()).isTrue()

        // Restore brings back both active and deleted custom exercises identically.
        backupRepo.restoreFrom(ByteArrayInputStream(exported.toByteArray()))
        val restored = customRepo.getAllExercisesIncludingDeleted().sortedBy { it.id }
        assertThat(restored).containsExactly(active, deleted)
        assertThat(customRepo.getActiveExerciseById(active.id)).isEqualTo(active)
        assertThat(customRepo.getActiveExerciseById(deleted.id)).isNull()
        assertThat(customRepo.getExerciseIncludingDeleted(deleted.id)).isEqualTo(deleted)
    }

    @Test
    fun version14RejectsCustomExercisesAndInvalidCustomPayloadsFailStrictly() {
        val custom = CustomExercise(
            id = CustomExercise.newId(),
            name = "Belt Squat",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS),
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 1_000L
        )
        val v15 = LocalDataArchiveFixtures.archive(
            metadata = LocalDataArchiveFixtures.metadata(archiveVersion = 15),
            snapshot = LocalDataArchiveFixtures.snapshot().copy(customExercises = listOf(custom))
        )
        val bytes = ByteArrayOutputStream().also { out ->
            LocalDataArchiveCodec.write(v15) { out }
        }.toByteArray()

        // Cannot write custom exercises into version 14.
        var opened = false
        assertThrows(IllegalArgumentException::class.java) {
            LocalDataArchiveCodec.write(v15.copy(metadata = v15.metadata.copy(archiveVersion = 14))) {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertThat(opened).isFalse()

        // A v14 archive carrying customExercises is rejected as MALFORMED.
        val downgraded = bytes.decodeToString().replace("\"archiveVersion\":15", "\"archiveVersion\":14")
        val v14Error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(downgraded.encodeToByteArray()))
        }
        assertThat(v14Error.rejection).isEqualTo(ArchiveRejection.MALFORMED)

        // Duplicate custom exercise IDs are rejected as INCONSISTENT.
        val dupArchive = v15.copy(snapshot = v15.snapshot.copy(customExercises = listOf(custom, custom)))
        val dupError = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.write(dupArchive) { ByteArrayOutputStream() }
        }
        assertThat(dupError.rejection).isEqualTo(ArchiveRejection.INCONSISTENT)

        // Tampered non-custom id inside customExercises is rejected on read as INVALID_VALUE.
        val badId = bytes.decodeToString().replace(custom.id, "barbell-bench-press")
        val badIdError = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(badId.encodeToByteArray()))
        }
        assertThat(badIdError.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)

        // Custom exercises without an owning profile are rejected as INCONSISTENT.
        val orphanArchive = v15.copy(
            snapshot = LocalDataSnapshot(
                profile = null,
                templates = emptyList(),
                sessions = emptyList(),
                customExercises = listOf(custom)
            )
        )
        val orphanError = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.write(orphanArchive) { ByteArrayOutputStream() }
        }
        assertThat(orphanError.rejection).isEqualTo(ArchiveRejection.INCONSISTENT)
    }
}
