package wallcrawl.elopenmike.com.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.relation.toWorkoutSession
import wallcrawl.elopenmike.com.core.database.relation.toWorkoutTemplate
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.database.repository.toUserProfile
import wallcrawl.elopenmike.com.core.exercise.InMemoryExerciseCatalog
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

@RunWith(AndroidJUnit4::class)
class Migration22To23Test {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private var database: WallCrawlDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun v22DatabaseMigratesToV23PreservingRowsAndSupportingSupersetsAndLiveNotes() = runBlocking {
        context.deleteDatabase(DATABASE_NAME)
        context.openOrCreateDatabase(DATABASE_NAME, android.content.Context.MODE_PRIVATE, null).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            createFromRoomExport(db, 22)
            LegacyDatabaseFixtures.insertProfile(db, 11)
            LegacyDatabaseFixtures.insertHistoryAndTemplate(db)
            db.version = 22
        }

        val db = Room.databaseBuilder(context, WallCrawlDatabase::class.java, DATABASE_NAME)
            .addMigrations(*WallCrawlDatabase.ALL_MIGRATIONS)
            .build()
        database = db
        val sqlite = db.openHelper.writableDatabase

        assertThat(sqlite.version).isEqualTo(WALLCRAWL_SCHEMA_VERSION)
        sqlite.query("PRAGMA foreign_key_check").use { cursor ->
            assertThat(cursor.count).isEqualTo(0)
        }

        // Existing rows default supersetGroupId to NULL
        val migratedSession = db.workoutSessionDao().getSessionWithDetails("session-7")!!.toWorkoutSession()
        assertThat(migratedSession.exercises.single().supersetGroupId).isNull()
        val migratedTemplate = db.workoutTemplateDao().getTemplateWithExercises("template-7")!!.toWorkoutTemplate()
        assertThat(migratedTemplate.exercises.single().supersetGroupId).isNull()

        // Completed history remains strictly immutable against live note update queries
        assertThat(db.workoutSessionDao().updateSessionNotesIfActive("session-7", "mutated")).isEqualTo(0)
        assertThat(db.workoutSessionDao().updateExerciseNotesIfActive(migratedSession.exercises.single().id, "mutated")).isEqualTo(0)
        val untouched = db.workoutSessionDao().getSessionWithDetails("session-7")!!.toWorkoutSession()
        assertThat(untouched.notes).isEqualTo(migratedSession.notes)
        assertThat(untouched.exercises.single().notes).isEqualTo(migratedSession.exercises.single().notes)

        // New superset templates persist and start sessions with supersetGroupId + live note edits
        val catalog = InMemoryExerciseCatalog()
        val templateRepo = OfflineWorkoutTemplateRepository(db.workoutTemplateDao(), catalog)
        val supersetTemplate = WorkoutTemplate(
            id = "tpl-ss",
            name = "Superset Routine",
            weightUnit = WeightUnit.KG,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(6, 8), targetWeight = 80.0),
                    supersetGroupId = "ss-a"
                ),
                PlannedExercise(
                    exerciseId = "incline-dumbbell-press",
                    prescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 2, RepRange(8, 10), targetWeight = 60.0),
                    supersetGroupId = "ss-a"
                )
            )
        )
        templateRepo.saveTemplate(supersetTemplate)
        val loadedTemplate = templateRepo.getTemplate("tpl-ss")!!
        assertThat(loadedTemplate.exercises.map { it.supersetGroupId }).containsExactly("ss-a", "ss-a")

        val workoutRepo = OfflineWorkoutRepository(db.workoutSessionDao(), db.workoutSetDao(), exerciseCatalog = catalog)
        val profileRepo = OfflineUserProfileRepository(db.userProfileDao())
        val migratedProfile = db.userProfileDao().getProfile("default_user")!!.toUserProfile()
        val profile = migratedProfile.copy(
            trainingConstraints = emptySet(),
            availableEquipment = listOf(
                StandardEquipment.BODYWEIGHT,
                StandardEquipment.DUMBBELL,
                StandardEquipment.BARBELL,
                StandardEquipment.BENCH
            )
        )
        profileRepo.saveUserProfile(profile)
        val savedProfile = profileRepo.getProfileOnce()
        val activeSession = workoutRepo.startWorkoutFromTemplate(loadedTemplate, savedProfile)
        assertThat(activeSession.status).isEqualTo(SessionStatus.IN_PROGRESS)
        assertThat(activeSession.exercises.map { it.supersetGroupId }).containsExactly("ss-a", "ss-a")

        workoutRepo.updateSessionNotes(activeSession.id, "Live session cue")
        workoutRepo.updateExerciseNotes(activeSession.exercises.first().id, "Live bench cue")
        val updatedActive = workoutRepo.getSessionById(activeSession.id)!!
        assertThat(updatedActive.notes).isEqualTo("Live session cue")
        assertThat(updatedActive.exercises.first().notes).isEqualTo("Live bench cue")
    }

    private fun createFromRoomExport(db: SQLiteDatabase, version: Int) {
        val path = "${WallCrawlDatabase::class.java.name}/$version.json"
        val schema = instrumentation.context.assets.open(path).bufferedReader().use { JSONObject(it.readText()) }
            .getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
    }

    private companion object {
        const val DATABASE_NAME = "migration-22-23.db"
    }
}
