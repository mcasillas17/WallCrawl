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
import wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.relation.toWorkoutSession
import wallcrawl.elopenmike.com.core.database.repository.ExerciseSubstitutionCodec
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseSubstitutionProvenance
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin

@RunWith(AndroidJUnit4::class)
class Migration20To21Test {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var database: WallCrawlDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun authenticSchema20MigratesTo21PreservingPreExistingRowsAndSupportingSubstitutionProvenance() = runBlocking {
        context.deleteDatabase(DATABASE_NAME)
        val schema20 = instrumentation.context.assets
            .open("${WallCrawlDatabase::class.java.name}/20.json")
            .bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("database") }

        context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null).use { sqlite ->
            val entities = schema20.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (i in 0 until indices.length()) {
                        sqlite.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            sqlite.execSQL(
                """
                INSERT INTO workout_sessions (
                    id, name, startedAtTimestamp, completedAtTimestamp, targetDurationMinutes,
                    actualDurationMinutes, weightUnit, status, origin, sourceTemplateId,
                    focusMusclesJson, notes, conditionContextJson
                ) VALUES (
                    'legacy-session', 'Upper', 1000, 2000, 45, 40, 'LBS', 'COMPLETED',
                    'PLANNER', NULL, 'Chest', '', NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO workout_exercises (
                    id, sessionId, exerciseId, orderIndex, exerciseType, targetSets,
                    targetRepMin, targetRepMax, targetWeight, targetAssistanceWeight,
                    targetDurationSeconds, targetDistanceMeters, restSeconds, notes,
                    effortMinRir, effortMaxRir, restClass, restTargetSource, purpose,
                    targetHoldSeconds, role
                ) VALUES (
                    'legacy-ex', 'legacy-session', 'bicep-curl', 0, 'WEIGHT_REPS', 3,
                    8, 12, 25.0, NULL, NULL, NULL, 60, '', NULL, NULL, NULL, NULL,
                    'ORDINARY', NULL, 'MAIN'
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO workout_sets (
                    id, workoutExerciseId, setNumber, exerciseType, targetReps, completedReps,
                    targetWeight, completedWeight, targetAssistanceWeight, completedAssistanceWeight,
                    targetDurationSeconds, completedDurationSeconds, targetDistanceMeters,
                    completedDistanceMeters, isCompleted, rpe, rir, feltManageable,
                    completedAtTimestamp, stoppedAtTimestamp, stopReason, type
                ) VALUES (
                    'legacy-set', 'legacy-ex', 1, 'WEIGHT_REPS', 12, 10, 25.0, 25.0,
                    NULL, NULL, NULL, NULL, NULL, NULL, 1, 8.0, 2, 1, 1500, NULL, NULL, 'NORMAL'
                )
                """.trimIndent()
            )
            sqlite.version = 20
        }

        database = Room.databaseBuilder(context, WallCrawlDatabase::class.java, DATABASE_NAME)
            .addMigrations(*WallCrawlDatabase.ALL_MIGRATIONS)
            .build()
        val db = checkNotNull(database)
        val sqlite = db.openHelper.writableDatabase
        assertThat(sqlite.version).isEqualTo(WALLCRAWL_SCHEMA_VERSION)
        sqlite.query("PRAGMA foreign_key_check").use { cursor ->
            assertThat(cursor.count).isEqualTo(0)
        }

        val migratedSession = checkNotNull(db.workoutSessionDao().getSessionWithDetails("legacy-session"))
            .toWorkoutSession()
        assertThat(migratedSession.exercises.single().substitution).isNull()
        assertThat(migratedSession.exercises.single().sets.single().completedWeight).isEqualTo(25.0)

        val provenance = ExerciseSubstitutionProvenance(
            plannedExerciseId = "bicep-curl",
            plannedPrescription = ExercisePrescription(ExerciseType.WEIGHT_REPS, 3, RepRange(8, 12), restSeconds = 60),
            reasonCodes = listOf(SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE.name),
            substitutedAtTimestamp = 3_000L
        )
        db.workoutSessionDao().insertWorkout(
            session = WorkoutSessionEntity(
                id = "new-session",
                name = "Pull",
                startedAtTimestamp = 2_500L,
                completedAtTimestamp = null,
                targetDurationMinutes = 45,
                actualDurationMinutes = 0,
                weightUnit = WeightUnit.LBS,
                status = SessionStatus.IN_PROGRESS,
                origin = WorkoutOrigin.PLANNER,
                focusMusclesJson = "Biceps",
                notes = ""
            ),
            exercises = listOf(
                WorkoutExerciseEntity(
                    id = "new-ex",
                    sessionId = "new-session",
                    exerciseId = "cable-curl",
                    orderIndex = 0,
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 3,
                    targetRepMin = 8,
                    targetRepMax = 12,
                    targetWeight = null,
                    restSeconds = 60,
                    notes = "",
                    substitutionJson = ExerciseSubstitutionCodec.encode(provenance)
                )
            ),
            sets = listOf(
                WorkoutSetEntity(
                    id = "new-set-1",
                    workoutExerciseId = "new-ex",
                    setNumber = 1,
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetReps = 12,
                    completedReps = null,
                    targetWeight = null,
                    completedWeight = null,
                    isCompleted = false,
                    rpe = null,
                    rir = null,
                    type = SetType.NORMAL
                )
            )
        )

        val roundTripped = checkNotNull(db.workoutSessionDao().getSessionWithDetails("new-session"))
            .toWorkoutSession()
        assertThat(roundTripped.exercises.single().substitution).isEqualTo(provenance)
    }

    private companion object {
        const val DATABASE_NAME = "migration-20-21.db"
    }
}
