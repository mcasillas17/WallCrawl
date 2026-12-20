package wallcrawl.elopenmike.com.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.entity.toEntity
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles

@RunWith(AndroidJUnit4::class)
class Migration23To24Test {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var database: WallCrawlDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun exportedSchema23MigratesToCurrentAndSupportsCustomExercises() = runBlocking {
        context.deleteDatabase(DATABASE_NAME)
        val schemaJson = instrumentation.context.assets
            .open("${WallCrawlDatabase::class.java.name}/23.json")
            .bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("database") }

        context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null).use { sqlite ->
            val entities = schemaJson.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (i in 0 until indices.length()) {
                        sqlite.execSQL(
                            indices.getJSONObject(i).getString("createSql")
                                .replace("\${TABLE_NAME}", table)
                        )
                    }
                }
            }
            sqlite.execSQL(
                """
                INSERT INTO user_profiles (
                    id, revision, name, primaryGoal, experienceLevel, preferredDurationMinutes,
                    daysPerWeek, availableEquipmentJson, preferredUnit, musclePrioritiesJson,
                    excludedExerciseIdsJson, onboardingCompleted, personalizationCompleted
                ) VALUES (
                    'default_user', 3, 'Migrated Lifter', 'BUILD_MUSCLE', 'INTERMEDIATE', 45,
                    4, 'Barbell|||Dumbbell', 'KG', '', '', 1, 1
                )
                """.trimIndent()
            )
            sqlite.version = 23
        }

        database = Room.databaseBuilder(context, WallCrawlDatabase::class.java, DATABASE_NAME)
            .addMigrations(*WallCrawlDatabase.ALL_MIGRATIONS)
            .build()
        val db = checkNotNull(database)
        val sqlite = db.openHelper.writableDatabase

        assertThat(sqlite.version).isEqualTo(WALLCRAWL_SCHEMA_VERSION)
        sqlite.query("PRAGMA foreign_key_check").use { assertThat(it.count).isEqualTo(0) }
        assertThat(db.userProfileDao().getProfile("default_user")?.name).isEqualTo("Migrated Lifter")
        assertThat(db.customExerciseDao().getActive()).isEmpty()

        val custom = CustomExercise(
            id = CustomExercise.newId(),
            name = "Belt Squat",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS),
            secondaryMuscles = listOf(StandardMuscles.GLUTES),
            listedEquipment = listOf(StandardEquipment.MACHINE),
            setupNotes = "Pause at depth",
            createdAtTimestamp = 1_000L,
            updatedAtTimestamp = 1_000L
        )
        db.customExerciseDao().upsert(custom.toEntity())
        val loaded = db.customExerciseDao().getActiveById(custom.id)
        assertThat(loaded?.name).isEqualTo("Belt Squat")
    }

    private companion object {
        const val DATABASE_NAME = "migration-23-24.db"
    }
}
