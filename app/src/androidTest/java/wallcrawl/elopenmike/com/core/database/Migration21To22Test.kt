package wallcrawl.elopenmike.com.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.WeightUnit

@RunWith(AndroidJUnit4::class)
class Migration21To22Test {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private var database: WallCrawlDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun version21ExportMigratesTo22WithEmptyEquipmentProfilesAndSupportsMultiGymPersistence() = runBlocking {
        context.deleteDatabase(DATABASE_NAME)
        val schema21 = instrumentation.context.assets
            .open("${WallCrawlDatabase::class.java.name}/21.json")
            .bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("database") }

        context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null).use { sqlite ->
            val entities = schema21.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (idx in 0 until indices.length()) {
                        sqlite.execSQL(
                            indices.getJSONObject(idx).getString("createSql")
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
                    excludedExerciseIdsJson, onboardingCompleted, personalizationCompleted,
                    trainingConstraintsJson, returningAfterBreakWeeks, confirmedStartingLoadsJson,
                    fitnessGoalsJson, movementCapabilitiesJson, themePreference, gender,
                    illustrationPreference, activeConditionsJson, reportedConditionsJson, dumbbellRackJson
                ) VALUES (
                    'default_user', 5, 'Alex', 'BUILD_MUSCLE', 'INTERMEDIATE', 50,
                    4, 'Bodyweight|||Dumbbell', 'LBS', 'Chest:HIGH',
                    '', 1, 1, '', 0, '', 'BUILD_MUSCLE', '{}', 'SYSTEM', 'UNSPECIFIED',
                    'AUTOMATIC', '[]', '', '{"unit":"LBS","weights":[10.0,20.0]}'
                )
                """.trimIndent()
            )
            sqlite.version = 21
        }

        database = Room.databaseBuilder(context, WallCrawlDatabase::class.java, DATABASE_NAME)
            .addMigrations(*WallCrawlDatabase.ALL_MIGRATIONS)
            .build()
        val db = checkNotNull(database)
        val sqlite = db.openHelper.writableDatabase
        assertThat(sqlite.version).isEqualTo(WALLCRAWL_SCHEMA_VERSION)
        sqlite.query("PRAGMA foreign_key_check").use { assertThat(it.count).isEqualTo(0) }

        val repository = OfflineUserProfileRepository(db.userProfileDao())
        val migrated = repository.getProfileOnce()
        assertThat(migrated.name).isEqualTo("Alex")
        assertThat(migrated.equipmentProfiles).isEmpty()
        assertThat(migrated.activeEquipmentProfileId).isNull()
        assertThat(migrated.dumbbellRack).isEqualTo(DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0)))

        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
            dumbbellRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 35.0))
        )
        val travel = EquipmentProfile(
            id = "travel",
            name = "Travel",
            equipment = listOf(StandardEquipment.BODYWEIGHT),
            dumbbellRack = null
        )
        repository.saveEquipmentProfile(home, activate = true)
        repository.saveEquipmentProfile(travel, activate = false)
        repository.selectEquipmentProfile("travel")

        val afterSwitch = repository.getProfileOnce()
        assertThat(afterSwitch.activeEquipmentProfileId).isEqualTo("travel")
        assertThat(afterSwitch.availableEquipment).containsExactly(StandardEquipment.BODYWEIGHT)
        assertThat(afterSwitch.dumbbellRack).isNull()
        assertThat(afterSwitch.equipmentProfiles).containsExactly(home, travel).inOrder()
    }

    private companion object {
        const val DATABASE_NAME = "migration-21-22.db"
    }
}
