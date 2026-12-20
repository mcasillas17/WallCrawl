package wallcrawl.elopenmike.com.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import wallcrawl.elopenmike.com.core.backup.LocalDataRestoreRefusedException
import wallcrawl.elopenmike.com.core.backup.LocalDataArchiveException
import wallcrawl.elopenmike.com.core.backup.ArchiveRejection
import wallcrawl.elopenmike.com.core.database.entity.ConditionReassessmentPendingEntity
import wallcrawl.elopenmike.com.core.database.entity.CustomExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.ProgramEnrollmentEntity
import wallcrawl.elopenmike.com.core.database.entity.ProgramSessionAssociationEntity
import wallcrawl.elopenmike.com.core.database.entity.UserProfileEntity
import wallcrawl.elopenmike.com.core.database.entity.DeloadPreferencesEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutExerciseEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutRecommendationRecordEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSessionEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutSetEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateEntity
import wallcrawl.elopenmike.com.core.database.entity.WorkoutTemplateExerciseEntity

/** Every user-owned row, in a deterministic order, as one consistent read. */
data class LocalDataRows(
    val profiles: List<UserProfileEntity>,
    val templates: List<WorkoutTemplateEntity>,
    val templateExercises: List<WorkoutTemplateExerciseEntity>,
    val sessions: List<WorkoutSessionEntity>,
    val sessionExercises: List<WorkoutExerciseEntity>,
    val sets: List<WorkoutSetEntity>,
    val recommendationRecords: List<WorkoutRecommendationRecordEntity>,
    val deloadPreferences: List<DeloadPreferencesEntity> = emptyList(),
    val programEnrollments: List<ProgramEnrollmentEntity> = emptyList(),
    val programAssociations: List<ProgramSessionAssociationEntity> = emptyList(),
    val pendingConditionReassessments: List<ConditionReassessmentPendingEntity> = emptyList(),
    val customExercises: List<CustomExerciseEntity> = emptyList()
)

/**
 * Whole-database reads and writes for user-owned export, restore, and deletion.
 *
 * This DAO deliberately sits beside the feature repositories rather than inside them:
 * export needs one consistent view across every table, and restore and deletion have to
 * span every table in a single transaction. Ordinary feature code keeps using its own
 * repository, which cannot reach any of the statements here.
 *
 * The derived weekly-ledger cache is never read into an archive and never restored from
 * one. It is cleared whenever the history it summarises changes, and rebuilt on demand
 * from restored completed history. Recommendation records are the opposite case: they
 * cannot be reconstructed from history, so they are exported and restored with the sessions
 * they belong to.
 */
@Dao
interface LocalDataBackupDao {

    @Query("SELECT * FROM user_profiles ORDER BY id ASC")
    suspend fun selectProfiles(): List<UserProfileEntity>

    @Query("SELECT * FROM workout_templates ORDER BY id ASC")
    suspend fun selectTemplates(): List<WorkoutTemplateEntity>

    @Query("SELECT * FROM workout_template_exercises ORDER BY templateId ASC, orderIndex ASC")
    suspend fun selectTemplateExercises(): List<WorkoutTemplateExerciseEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtTimestamp ASC, id ASC")
    suspend fun selectSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_exercises ORDER BY sessionId ASC, orderIndex ASC, id ASC")
    suspend fun selectSessionExercises(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_sets ORDER BY workoutExerciseId ASC, setNumber ASC, id ASC")
    suspend fun selectSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_recommendation_records ORDER BY sessionId ASC")
    suspend fun selectRecommendationRecords(): List<WorkoutRecommendationRecordEntity>

    @Query("SELECT * FROM deload_preferences ORDER BY profileId ASC")
    suspend fun selectDeloadPreferences(): List<DeloadPreferencesEntity>

    @Query("SELECT * FROM program_enrollments ORDER BY profileId ASC")
    suspend fun selectProgramEnrollments(): List<ProgramEnrollmentEntity>

    @Query("SELECT * FROM program_session_associations ORDER BY programId ASC, slotOrdinal ASC")
    suspend fun selectProgramAssociations(): List<ProgramSessionAssociationEntity>

    // Read raw text before Room's legacy enum converters can substitute valid defaults.
    @Query("""SELECT EXISTS(SELECT 1 FROM program_session_associations a
        LEFT JOIN workout_sessions s ON s.id = a.sessionId
        WHERE s.id IS NULL OR s.status NOT IN ('IN_PROGRESS', 'COMPLETED') OR s.origin != 'PLANNER')""")
    suspend fun hasInvalidProgramSessionHeaders(): Boolean

    @Query("SELECT COUNT(*) FROM program_enrollments")
    suspend fun countProgramEnrollments(): Int

    @Query("SELECT COUNT(*) FROM program_session_associations")
    suspend fun countProgramAssociations(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProgramEnrollments(enrollments: List<ProgramEnrollmentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProgramAssociations(associations: List<ProgramSessionAssociationEntity>)

    @Query("DELETE FROM program_session_associations")
    suspend fun deleteProgramAssociations()

    @Query("DELETE FROM program_enrollments")
    suspend fun deleteProgramEnrollments()

    @Query("DELETE FROM condition_reassessment_pending")
    suspend fun deleteConditionReassessmentPending()

    @Query("SELECT EXISTS(SELECT 1 FROM condition_reassessment_pending)")
    suspend fun hasConditionReassessmentPending(): Boolean

    @Query("SELECT * FROM condition_reassessment_pending ORDER BY profileId, conditionId, exerciseId")
    suspend fun selectPendingConditionReassessments(): List<ConditionReassessmentPendingEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPendingConditionReassessments(rows: List<ConditionReassessmentPendingEntity>)

    @Query("SELECT * FROM custom_exercises ORDER BY id ASC")
    suspend fun selectCustomExercises(): List<CustomExerciseEntity>

    @Query("SELECT COUNT(*) FROM custom_exercises")
    suspend fun countCustomExercises(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomExercises(exercises: List<CustomExerciseEntity>)

    @Query("DELETE FROM custom_exercises")
    suspend fun deleteCustomExercises()

    @Transaction
    suspend fun readAllForExport(): LocalDataRows = readAll()

    /**
     * One transactionally consistent snapshot of every user-owned table.
     *
     * Reading each table in its own statement would let a set logged between two of those
     * statements appear without its parent exercise, or a session appear with a set count
     * that no longer matches. The transaction makes the reads one point in time.
     */
    @Transaction
    suspend fun readAll(): LocalDataRows {
        if (hasInvalidProgramSessionHeaders()) throw LocalDataArchiveException(
            ArchiveRejection.INCONSISTENT, "An archived program session has an invalid raw status or origin.")
        return LocalDataRows(
            profiles = selectProfiles(),
            templates = selectTemplates(),
            templateExercises = selectTemplateExercises(),
            sessions = selectSessions(),
            sessionExercises = selectSessionExercises(),
            sets = selectSets(),
            recommendationRecords = selectRecommendationRecords(),
            deloadPreferences = selectDeloadPreferences(),
            programEnrollments = selectProgramEnrollments(),
            programAssociations = selectProgramAssociations(),
            pendingConditionReassessments = selectPendingConditionReassessments(),
            customExercises = selectCustomExercises()
        )
    }

    @Query("SELECT COUNT(*) FROM workout_sessions")
    suspend fun countSessions(): Int

    @Query("SELECT COUNT(*) FROM workout_templates")
    suspend fun countTemplates(): Int

    @Query("SELECT COUNT(*) FROM user_profiles WHERE onboardingCompleted = 1")
    suspend fun countOnboardedProfiles(): Int

    @Query("SELECT COUNT(*) FROM deload_preferences")
    suspend fun countDeloadPreferences(): Int

    /**
     * Whether this installation still looks like a fresh start.
     *
     * "Empty" means no workouts, no templates, and no completed onboarding. A profile row
     * that exists only because something read the profile before onboarding finished is a
     * bootstrap default, not user-owned data, so it does not block a restore.
     */
    @Transaction
    suspend fun isEmptyDestination(): Boolean =
        countSessions() == 0 && countTemplates() == 0 && countOnboardedProfiles() == 0 &&
            countDeloadPreferences() == 0 && countProgramEnrollments() == 0 && countProgramAssociations() == 0 &&
            !hasConditionReassessmentPending() && countCustomExercises() == 0

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProfile(profile: UserProfileEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDeloadPreferences(preferences: List<DeloadPreferencesEntity>)

    @Query("DELETE FROM deload_preferences")
    suspend fun deleteDeloadPreferences()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplates(templates: List<WorkoutTemplateEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplateExercises(exercises: List<WorkoutTemplateExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSessions(sessions: List<WorkoutSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSessionExercises(exercises: List<WorkoutExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecommendationRecords(
        records: List<WorkoutRecommendationRecordEntity>
    )

    @Query("DELETE FROM workout_recommendation_records")
    suspend fun deleteRecommendationRecords()

    @Query("DELETE FROM workout_sets")
    suspend fun deleteSets()

    @Query("DELETE FROM workout_exercises")
    suspend fun deleteSessionExercises()

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteSessions()

    @Query("DELETE FROM workout_template_exercises")
    suspend fun deleteTemplateExercises()

    @Query("DELETE FROM workout_templates")
    suspend fun deleteTemplates()

    @Query("DELETE FROM user_profiles")
    suspend fun deleteProfiles()

    @Query("DELETE FROM weekly_dose_ledger_state")
    suspend fun deleteLedgerCache()

    @Query("DELETE FROM health_connect_exports")
    suspend fun deleteHealthConnectExports()

    /**
     * Removes every user-owned row and every derived cache row in one transaction.
     *
     * Children are deleted before their parents so the outcome does not depend on cascade
     * configuration. Bundled catalog data and artwork are application assets and are not
     * reachable from here at all.
     */
    @Transaction
    suspend fun deleteAll() {
        deleteHealthConnectExports()
        deleteConditionReassessmentPending()
        deleteProgramAssociations()
        deleteProgramEnrollments()
        deleteDeloadPreferences()
        deleteRecommendationRecords()
        deleteSets()
        deleteSessionExercises()
        deleteSessions()
        deleteTemplateExercises()
        deleteTemplates()
        deleteCustomExercises()
        deleteProfiles()
        deleteLedgerCache()
    }

    /**
     * Restores validated rows into an empty destination, or changes nothing at all.
     *
     * Eligibility is rechecked here, inside the transaction, because the check a caller ran
     * earlier could have been invalidated by a concurrent write. Throwing rolls the whole
     * transaction back, so a refused or failed restore leaves the database exactly as it
     * was — never half a history.
     *
     * The bootstrap profile row, if one exists, is removed first: it is the placeholder this
     * restore replaces, and leaving it would collide with the archived profile.
     */
    @Transaction
    suspend fun restoreIntoEmptyDestination(rows: LocalDataRows) {
        if (!isEmptyDestination()) {
            throw LocalDataRestoreRefusedException(
                "Restoring needs an installation with no workouts, no templates, and " +
                    "no completed onboarding."
            )
        }
        deleteProfiles()
        deleteLedgerCache()

        rows.profiles.forEach { profile -> insertProfile(profile) }
        insertTemplates(rows.templates)
        insertTemplateExercises(rows.templateExercises)
        insertSessions(rows.sessions)
        insertSessionExercises(rows.sessionExercises)
        insertSets(rows.sets)
        // After the sessions they belong to, so the foreign key holds at every point in the
        // transaction rather than only at its end.
        insertRecommendationRecords(rows.recommendationRecords)
        insertDeloadPreferences(rows.deloadPreferences)
        insertProgramEnrollments(rows.programEnrollments)
        insertProgramAssociations(rows.programAssociations)
        insertPendingConditionReassessments(rows.pendingConditionReassessments)
        insertCustomExercises(rows.customExercises)
    }
}
