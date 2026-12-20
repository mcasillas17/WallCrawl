package wallcrawl.elopenmike.com.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import wallcrawl.elopenmike.com.core.database.entity.CustomExerciseEntity

@Dao
interface CustomExerciseDao {

    @Query(
        "SELECT * FROM custom_exercises " +
            "WHERE deletedAtTimestamp IS NULL " +
            "ORDER BY name COLLATE NOCASE ASC, id ASC"
    )
    fun observeActive(): Flow<List<CustomExerciseEntity>>

    @Query(
        "SELECT * FROM custom_exercises " +
            "WHERE deletedAtTimestamp IS NULL " +
            "ORDER BY name COLLATE NOCASE ASC, id ASC"
    )
    suspend fun getActive(): List<CustomExerciseEntity>

    @Query("SELECT * FROM custom_exercises WHERE id = :id AND deletedAtTimestamp IS NULL LIMIT 1")
    suspend fun getActiveById(id: String): CustomExerciseEntity?

    @Query("SELECT * FROM custom_exercises ORDER BY id ASC")
    fun observeAllIncludingDeleted(): Flow<List<CustomExerciseEntity>>

    @Query("SELECT * FROM custom_exercises ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<CustomExerciseEntity>

    @Query("SELECT * FROM custom_exercises WHERE id = :id LIMIT 1")
    suspend fun getByIdIncludingDeleted(id: String): CustomExerciseEntity?

    @Query("SELECT COUNT(*) FROM custom_exercises")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM custom_exercises WHERE deletedAtTimestamp IS NULL")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(DISTINCT templateId) FROM workout_template_exercises WHERE exerciseId = :exerciseId")
    suspend fun countTemplateReferences(exerciseId: String): Int

    @Query("SELECT COUNT(DISTINCT sessionId) FROM workout_exercises WHERE exerciseId = :exerciseId")
    suspend fun countWorkoutReferences(exerciseId: String): Int

    @Upsert
    suspend fun upsert(entity: CustomExerciseEntity)

    @Query(
        "UPDATE custom_exercises " +
            "SET deletedAtTimestamp = :deletedAtTimestamp, " +
            "updatedAtTimestamp = CASE WHEN :deletedAtTimestamp > updatedAtTimestamp " +
            "THEN :deletedAtTimestamp ELSE updatedAtTimestamp END " +
            "WHERE id = :id AND deletedAtTimestamp IS NULL"
    )
    suspend fun markDeleted(id: String, deletedAtTimestamp: Long): Int

    @Query("DELETE FROM custom_exercises WHERE id = :id")
    suspend fun hardDeleteById(id: String): Int
}
