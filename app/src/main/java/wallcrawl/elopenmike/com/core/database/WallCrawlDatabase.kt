package wallcrawl.elopenmike.com.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import wallcrawl.elopenmike.com.core.database.repository.ConditionContextCodec
import wallcrawl.elopenmike.com.core.database.converter.RoomTypeConverters
import wallcrawl.elopenmike.com.core.database.dao.ProgramDao
import wallcrawl.elopenmike.com.core.database.entity.ProgramEnrollmentEntity
import wallcrawl.elopenmike.com.core.database.entity.ProgramSessionAssociationEntity
import wallcrawl.elopenmike.com.core.database.dao.CompletedWorkoutHistoryDao
import wallcrawl.elopenmike.com.core.database.dao.ConditionReassessmentDao
import wallcrawl.elopenmike.com.core.database.dao.CustomExerciseDao
import wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity
import wallcrawl.elopenmike.com.core.database.entity.CustomExerciseEntity
import wallcrawl.elopenmike.com.core.database.dao.DeloadPreferencesDao
import wallcrawl.elopenmike.com.core.database.dao.HealthConnectExportDao
import wallcrawl.elopenmike.com.core.database.entity.DeloadPreferencesEntity
import wallcrawl.elopenmike.com.core.database.entity.HealthConnectExportEntity
import wallcrawl.elopenmike.com.core.database.dao.LocalDataBackupDao
import wallcrawl.elopenmike.com.core.database.dao.UserProfileDao
import wallcrawl.elopenmike.com.core.database.dao.WeeklyDoseLedgerStateDao
import wallcrawl.elopenmike.com.core.database.dao.WorkoutExerciseDao
import wallcrawl.elopenmike.com.core.database.dao.WorkoutSessionDao
import wallcrawl.elopenmike.com.core.database.dao.WorkoutSetDao
import wallcrawl.elopenmike.com.core.database.dao.WorkoutTemplateDao
import wallcrawl.elopenmike.com.core.database.entity.UserProfileEntity
import wallcrawl.elopenmike.com.core.database.entity.WeeklyDoseLedgerStateEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutRecommendationRecordEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateExerciseEntity

/**
 * Current Room schema version.
 *
 * Exposed as a constant so provenance recorded in an export names the same number the
 * database is actually built with, rather than a copy that can drift after a migration.
 */
const val WALLCRAWL_SCHEMA_VERSION = 25

@Database(
    entities = [
        UserProfileEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        WorkoutTemplateEntity::class,
        WorkoutTemplateExerciseEntity::class,
        WeeklyDoseLedgerStateEntity::class,
        WorkoutRecommendationRecordEntity::class,
        DeloadPreferencesEntity::class,
        ProgramEnrollmentEntity::class,
        ProgramSessionAssociationEntity::class,
        ConditionReassessmentPendingEntity::class,
        CustomExerciseEntity::class,
        HealthConnectExportEntity::class
    ],
    version = WALLCRAWL_SCHEMA_VERSION,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class WallCrawlDatabase : RoomDatabase() {

    abstract fun programDao(): ProgramDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun workoutExerciseDao(): WorkoutExerciseDao
    abstract fun workoutSetDao(): WorkoutSetDao
    abstract fun workoutTemplateDao(): WorkoutTemplateDao
    abstract fun completedWorkoutHistoryDao(): CompletedWorkoutHistoryDao
    abstract fun weeklyDoseLedgerStateDao(): WeeklyDoseLedgerStateDao
    abstract fun localDataBackupDao(): LocalDataBackupDao
    abstract fun deloadPreferencesDao(): DeloadPreferencesDao
    abstract fun conditionReassessmentDao(): ConditionReassessmentDao
    abstract fun customExerciseDao(): CustomExerciseDao
    abstract fun healthConnectExportDao(): HealthConnectExportDao

    companion object {
        private const val DATABASE_NAME = "wallcrawl.db"

        @Volatile
        private var INSTANCE: WallCrawlDatabase? = null

        fun getInstance(context: Context): WallCrawlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WallCrawlDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_sessions " +
                        "ADD COLUMN weightUnit TEXT NOT NULL DEFAULT 'LBS'"
                )
                db.execSQL(
                    "UPDATE workout_sessions SET weightUnit = " +
                        "COALESCE((SELECT preferredUnit FROM user_profiles " +
                        "WHERE id = 'default_user' LIMIT 1), 'LBS')"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "index_workout_sessions_status_completedAtTimestamp " +
                        "ON workout_sessions (status, completedAtTimestamp)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN revision INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_sessions " +
                        "ADD COLUMN origin TEXT NOT NULL DEFAULT 'PLANNER'"
                )
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN sourceTemplateId TEXT")

                db.execSQL(
                    """
                    CREATE TABLE workout_exercises_new (
                        id TEXT NOT NULL,
                        sessionId TEXT NOT NULL,
                        exerciseId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        exerciseType TEXT NOT NULL,
                        targetSets INTEGER NOT NULL,
                        targetRepMin INTEGER,
                        targetRepMax INTEGER,
                        targetWeight REAL,
                        targetAssistanceWeight REAL,
                        targetDurationSeconds INTEGER,
                        targetDistanceMeters REAL,
                        restSeconds INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        PRIMARY KEY(id),
                        FOREIGN KEY(sessionId) REFERENCES workout_sessions(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO workout_exercises_new (
                        id, sessionId, exerciseId, orderIndex, exerciseType, targetSets,
                        targetRepMin, targetRepMax, targetWeight, targetAssistanceWeight,
                        targetDurationSeconds, targetDistanceMeters, restSeconds, notes
                    )
                    SELECT
                        id, sessionId, exerciseId, orderIndex, 'WEIGHT_REPS', targetSets,
                        targetRepMin, targetRepMax, targetWeight, NULL, NULL, NULL, 90, notes
                    FROM workout_exercises
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE workout_sets_new (
                        id TEXT NOT NULL,
                        workoutExerciseId TEXT NOT NULL,
                        setNumber INTEGER NOT NULL,
                        exerciseType TEXT NOT NULL,
                        targetReps INTEGER,
                        completedReps INTEGER,
                        targetWeight REAL,
                        completedWeight REAL,
                        targetAssistanceWeight REAL,
                        completedAssistanceWeight REAL,
                        targetDurationSeconds INTEGER,
                        completedDurationSeconds INTEGER,
                        targetDistanceMeters REAL,
                        completedDistanceMeters REAL,
                        isCompleted INTEGER NOT NULL,
                        rpe REAL,
                        rir INTEGER,
                        type TEXT NOT NULL,
                        PRIMARY KEY(id),
                        FOREIGN KEY(workoutExerciseId) REFERENCES workout_exercises(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO workout_sets_new (
                        id, workoutExerciseId, setNumber, exerciseType, targetReps,
                        completedReps, targetWeight, completedWeight, targetAssistanceWeight,
                        completedAssistanceWeight, targetDurationSeconds, completedDurationSeconds,
                        targetDistanceMeters, completedDistanceMeters, isCompleted, rpe, rir, type
                    )
                    SELECT
                        id, workoutExerciseId, setNumber, 'WEIGHT_REPS', targetReps,
                        completedReps, targetWeight, completedWeight, NULL, NULL, NULL, NULL,
                        NULL, NULL, isCompleted, rpe, rir, type
                    FROM workout_sets
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE workout_sets")
                db.execSQL("DROP TABLE workout_exercises")
                db.execSQL("ALTER TABLE workout_exercises_new RENAME TO workout_exercises")
                db.execSQL("ALTER TABLE workout_sets_new RENAME TO workout_sets")
                db.execSQL(
                    "CREATE INDEX index_workout_exercises_sessionId " +
                        "ON workout_exercises(sessionId)"
                )
                db.execSQL(
                    "CREATE INDEX index_workout_sets_workoutExerciseId " +
                        "ON workout_sets(workoutExerciseId)"
                )

                db.execSQL(
                    """
                    CREATE TABLE workout_templates (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAtTimestamp INTEGER NOT NULL,
                        updatedAtTimestamp INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE workout_template_exercises (
                        templateId TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        exerciseId TEXT NOT NULL,
                        exerciseType TEXT NOT NULL,
                        targetSets INTEGER NOT NULL,
                        targetRepMin INTEGER,
                        targetRepMax INTEGER,
                        targetWeight REAL,
                        targetAssistanceWeight REAL,
                        targetDurationSeconds INTEGER,
                        targetDistanceMeters REAL,
                        restSeconds INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        PRIMARY KEY(templateId, orderIndex),
                        FOREIGN KEY(templateId) REFERENCES workout_templates(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX index_workout_template_exercises_templateId " +
                        "ON workout_template_exercises(templateId)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only: existing rows keep every value they already had, and an
                // already-onboarded user's profile is left completely untouched below.
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN onboardingCompleted INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN trainingConstraintsJson TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN returningAfterBreakWeeks INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN confirmedStartingLoadsJson TEXT NOT NULL DEFAULT ''"
                )
                // A profile from before onboarding existed was never reviewed against the
                // new safety-relevant fields, so it must not be grandfathered in as onboarded.
                db.execSQL("UPDATE user_profiles SET onboardingCompleted = 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN fitnessGoalsJson TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL("UPDATE user_profiles SET fitnessGoalsJson = primaryGoal WHERE fitnessGoalsJson = ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN themePreference TEXT NOT NULL DEFAULT 'SYSTEM'"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE user_profiles " +
                        "ADD COLUMN movementCapabilitiesJson TEXT NOT NULL DEFAULT '{}'"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only. Every existing profile, capability, workout, template,
                // exercise, and set column keeps the value it already had; the four new
                // set-outcome columns are nullable with no default, so existing history
                // reads back as "outcome not recorded" instead of gaining a fabricated
                // completion timestamp or an assumed manageable answer.
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN feltManageable INTEGER")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN completedAtTimestamp INTEGER")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN stoppedAtTimestamp INTEGER")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN stopReason TEXT")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only. Nothing existing is read, rewritten, or dropped: every
                // profile, capability, template, workout, exercise, set, and typed set
                // outcome keeps exactly the value it already had.
                //
                // The new table starts empty and stays derived. It caches a weekly dose
                // ledger that is always reconstructable from completed history, so an
                // empty or deleted cache costs a recomputation and can never change a
                // result.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS weekly_dose_ledger_state (
                        profileId TEXT NOT NULL,
                        weekStartEpochDay INTEGER NOT NULL,
                        timeZoneId TEXT NOT NULL,
                        policyVersion TEXT NOT NULL,
                        catalogVersion TEXT NOT NULL,
                        reviewPolicyVersion INTEGER NOT NULL,
                        ledgerPayload TEXT NOT NULL,
                        sourceFingerprint TEXT NOT NULL,
                        generatedAtTimestamp INTEGER NOT NULL,
                        PRIMARY KEY(profileId, weekStartEpochDay, timeZoneId, policyVersion)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN effortMinRir INTEGER")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN effortMaxRir INTEGER")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN restClass TEXT")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN restTargetSource TEXT")
                db.execSQL(
                    "ALTER TABLE workout_template_exercises ADD COLUMN effortMinRir INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE workout_template_exercises ADD COLUMN effortMaxRir INTEGER"
                )
                db.execSQL("ALTER TABLE workout_template_exercises ADD COLUMN restClass TEXT")
                db.execSQL(
                    "ALTER TABLE workout_template_exercises ADD COLUMN restTargetSource TEXT"
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only. Nothing existing is read, rewritten, or dropped: every
                // profile, capability, template, workout, exercise, set, typed set outcome,
                // and cached ledger row keeps exactly the value it already had.
                //
                // The new table starts empty and stays that way for history recorded before
                // whole-program validation existed. A session with no row means its
                // provenance was never recorded, which is the honest answer; nothing here
                // fabricates a validation outcome for a workout nobody validated.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS workout_recommendation_records (
                        sessionId TEXT NOT NULL,
                        validatorVersion TEXT NOT NULL,
                        durationEstimatorVersion TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        reviewedPathEnabled INTEGER NOT NULL,
                        catalogVersion TEXT,
                        reviewPolicyVersion INTEGER NOT NULL,
                        trainingPolicyVersion TEXT,
                        ledgerPolicyVersion TEXT,
                        programStatePolicyVersion TEXT,
                        adaptationState TEXT,
                        weekStartEpochDay INTEGER,
                        timeZoneId TEXT,
                        profileRevision INTEGER NOT NULL,
                        contextIdentity TEXT NOT NULL,
                        reasonCodes TEXT NOT NULL,
                        doseAccounting TEXT NOT NULL,
                        recordedAtTimestamp INTEGER NOT NULL,
                        PRIMARY KEY(sessionId),
                        FOREIGN KEY(sessionId) REFERENCES workout_sessions(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN gender TEXT NOT NULL DEFAULT 'UNSPECIFIED'")
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN illustrationPreference TEXT NOT NULL DEFAULT 'AUTOMATIC'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Profile REPLACE and cancelled-session deletion must not discard the choice.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS deload_preferences (
                        profileId TEXT NOT NULL,
                        revision INTEGER NOT NULL,
                        offerId TEXT,
                        source TEXT,
                        policyVersion TEXT,
                        status TEXT,
                        decidedAtEpochMillis INTEGER,
                        sessionId TEXT,
                        lastHandledReturnKey TEXT,
                        PRIMARY KEY(profileId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_recommendation_records ADD COLUMN programAssociationDigest TEXT")
                db.execSQL("""CREATE TABLE IF NOT EXISTS program_enrollments (
                    profileId TEXT NOT NULL PRIMARY KEY, programId TEXT NOT NULL, revision INTEGER NOT NULL,
                    lifecyclePolicyVersion TEXT NOT NULL, configurationPolicyVersion TEXT NOT NULL,
                    primaryGoal TEXT NOT NULL, goals TEXT NOT NULL, sessionsPerWeek INTEGER NOT NULL,
                    status TEXT NOT NULL, createdAtTimestamp INTEGER NOT NULL, updatedAtTimestamp INTEGER NOT NULL)""")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_program_enrollments_programId ON program_enrollments(programId)")
                db.execSQL("""CREATE TABLE IF NOT EXISTS program_session_associations (
                    sessionId TEXT NOT NULL PRIMARY KEY, profileId TEXT NOT NULL, programId TEXT NOT NULL,
                    enrollmentRevision INTEGER NOT NULL, lifecyclePolicyVersion TEXT NOT NULL,
                    configurationPolicyVersion TEXT NOT NULL, primaryGoal TEXT NOT NULL, goals TEXT NOT NULL,
                    sessionsPerWeek INTEGER NOT NULL, slotOrdinal INTEGER NOT NULL, blockNumber INTEGER NOT NULL,
                    weekNumber INTEGER NOT NULL, sessionInWeek INTEGER NOT NULL, objective TEXT NOT NULL,
                    FOREIGN KEY(sessionId) REFERENCES workout_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_program_session_associations_programId_slotOrdinal ON program_session_associations(programId, slotOrdinal)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_program_session_associations_profileId ON program_session_associations(profileId)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Nullable on purpose: no existing template recorded which unit its loads
                // were entered in, and filling one in here would invent that history.
                db.execSQL("ALTER TABLE workout_templates ADD COLUMN weightUnit TEXT")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN reportedConditionsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN role TEXT NOT NULL DEFAULT 'MAIN'")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetHoldSeconds INTEGER")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN dumbbellRackJson TEXT")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing profiles already chose their setup, so they count as personalized.
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN personalizationCompleted INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive only: nullable with no SQL default. Sessions recorded before
                // in-session substitutions existed retain null provenance rather than
                // fabricating planned-versus-performed records.
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN substitutionJson TEXT")
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN equipmentProfilesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN activeEquipmentProfileId TEXT")
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_template_exercises ADD COLUMN supersetGroupId TEXT")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN supersetGroupId TEXT")
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_exercises` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `exerciseType` TEXT NOT NULL,
                        `primaryMusclesJson` TEXT NOT NULL,
                        `secondaryMusclesJson` TEXT NOT NULL,
                        `listedEquipmentJson` TEXT NOT NULL,
                        `setupNotes` TEXT NOT NULL,
                        `createdAtTimestamp` INTEGER NOT NULL,
                        `updatedAtTimestamp` INTEGER NOT NULL,
                        `deletedAtTimestamp` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_custom_exercises_deletedAtTimestamp_name` " +
                        "ON `custom_exercises` (`deletedAtTimestamp`, `name`)"
                )
            }
        }

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `health_connect_exports` (
                        `sessionId` TEXT NOT NULL,
                        `clientRecordId` TEXT NOT NULL,
                        `clientRecordVersion` INTEGER NOT NULL,
                        `healthConnectRecordId` TEXT,
                        `status` TEXT NOT NULL,
                        `lastAttemptAtTimestamp` INTEGER,
                        `lastExportedAtTimestamp` INTEGER,
                        `lastErrorCode` TEXT,
                        PRIMARY KEY(`sessionId`),
                        FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_health_connect_exports_clientRecordId` " +
                        "ON `health_connect_exports` (`clientRecordId`)"
                )
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // The released v17 and the condition-evidence preview used the same version number.
                val columns = db.query("PRAGMA table_info(workout_exercises)").use { rows ->
                    val name = rows.getColumnIndexOrThrow("name")
                    buildSet { while (rows.moveToNext()) add(rows.getString(name)) }
                }
                when {
                    "role" in columns && "purpose" !in columns -> {
                        addPreviewConditionTablesAndColumns(db)
                        db.execSQL("ALTER TABLE workout_exercises ADD COLUMN purpose TEXT NOT NULL DEFAULT 'ORDINARY'")
                        // An unknown role fails the NOT NULL check instead of quietly earning strength credit.
                        db.execSQL("""UPDATE workout_exercises SET purpose = CASE role WHEN 'MOBILITY' THEN 'SUPPORTIVE' END
                            WHERE role != 'MAIN'""")
                        db.query("SELECT id, reportedConditionsJson FROM user_profiles WHERE reportedConditionsJson != ''").use { rows ->
                            while (rows.moveToNext()) {
                                val reports = rows.getString(1).split(PERSISTED_LIST_SEPARATOR).filter { it.isNotBlank() }.toSet()
                                db.execSQL("UPDATE user_profiles SET reportedConditionsJson=? WHERE id=?",
                                    arrayOf(ConditionContextCodec.encodeReports(reports), rows.getString(0)))
                            }
                        }
                    }
                    "purpose" in columns && "role" !in columns -> {
                        db.execSQL("ALTER TABLE user_profiles ADD COLUMN reportedConditionsJson TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE workout_exercises ADD COLUMN role TEXT NOT NULL DEFAULT 'MAIN'")
                        db.execSQL("ALTER TABLE workout_exercises ADD COLUMN targetHoldSeconds INTEGER")
                    }
                    else -> error("Unrecognized Room v17 exercise layout.")
                }
            }
        }

        private fun addPreviewConditionTablesAndColumns(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE user_profiles ADD COLUMN activeConditionsJson TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE workout_sessions ADD COLUMN conditionContextJson TEXT")
            db.execSQL("ALTER TABLE workout_template_exercises ADD COLUMN purpose TEXT NOT NULL DEFAULT 'ORDINARY'")
            db.execSQL("ALTER TABLE workout_recommendation_records ADD COLUMN conditionContextDigest TEXT")
            db.execSQL("""CREATE TABLE IF NOT EXISTS condition_reassessment_pending (
                profileId TEXT NOT NULL, conditionId TEXT NOT NULL, exerciseId TEXT NOT NULL,
                eventId TEXT NOT NULL, stoppedContextIdentity TEXT NOT NULL,
                responsePolicyVersion INTEGER NOT NULL, stoppedAtTimestamp INTEGER NOT NULL,
                sourceSetId TEXT, PRIMARY KEY(profileId, conditionId, exerciseId))""")
        }

        val ALL_MIGRATIONS: Array<Migration>
            get() = arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
                MIGRATION_15_16,
                MIGRATION_16_17,
                MIGRATION_17_18,
                MIGRATION_18_19,
                MIGRATION_19_20,
                MIGRATION_20_21,
                MIGRATION_21_22,
                MIGRATION_22_23,
                MIGRATION_23_24,
                MIGRATION_24_25
            )
    }
}
