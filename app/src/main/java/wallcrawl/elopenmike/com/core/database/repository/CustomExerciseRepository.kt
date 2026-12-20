package wallcrawl.elopenmike.com.core.database.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import wallcrawl.elopenmike.com.core.database.WallCrawlDatabase
import wallcrawl.elopenmike.com.core.database.entity.toCustomExercise
import wallcrawl.elopenmike.com.core.database.entity.toEntity
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.CustomExerciseUsage

interface CustomExerciseRepository {
    fun observeActiveExercises(): Flow<List<CustomExercise>>
    fun observeAllExercisesIncludingDeleted(): Flow<List<CustomExercise>>
    suspend fun getActiveExerciseById(id: String): CustomExercise?
    suspend fun getExerciseIncludingDeleted(id: String): CustomExercise?
    suspend fun getAllExercisesIncludingDeleted(): List<CustomExercise>
    suspend fun getUsage(exerciseId: String): CustomExerciseUsage

    /**
     * Persists [exercise]. With [mustExist], the write is an edit of an existing active
     * custom exercise and throws [MissingCustomExerciseException] if it was deleted or wiped,
     * and [CustomExerciseTypeLockedException] if its tracking type changed while referenced
     * by a saved template or workout session.
     */
    suspend fun saveCustomExercise(exercise: CustomExercise, mustExist: Boolean = false)

    /**
     * Removes [exerciseId] from active browsing and templates.
     *
     * If any workout session (active or completed) references [exerciseId], the row is marked
     * deleted with a tombstone timestamp so historical workout detail and progress charts
     * retain the user's exercise name. Otherwise the row is hard-deleted immediately.
     */
    suspend fun deleteCustomExercise(exerciseId: String)
}

class MissingCustomExerciseException(exerciseId: String) :
    IllegalStateException("Custom exercise '$exerciseId' no longer exists.")

class CustomExerciseTypeLockedException(exerciseId: String) :
    IllegalStateException("Custom exercise '$exerciseId' cannot change tracking type while used in templates or workouts.")

class CustomExerciseLimitReachedException(limit: Int) :
    IllegalStateException("Cannot store more than $limit custom exercises.")

class OfflineCustomExerciseRepository(
    private val database: WallCrawlDatabase,
    private val localDataWriteGate: Mutex = Mutex(),
    private val nowTimestamp: () -> Long = System::currentTimeMillis
) : CustomExerciseRepository {

    private val dao get() = database.customExerciseDao()

    override fun observeActiveExercises(): Flow<List<CustomExercise>> =
        dao.observeActive().map { rows -> rows.map { it.toCustomExercise() } }

    override fun observeAllExercisesIncludingDeleted(): Flow<List<CustomExercise>> =
        dao.observeAllIncludingDeleted().map { rows -> rows.map { it.toCustomExercise() } }

    override suspend fun getActiveExerciseById(id: String): CustomExercise? {
        if (!CustomExercise.isValidId(id)) return null
        return dao.getActiveById(id)?.toCustomExercise()
    }

    override suspend fun getExerciseIncludingDeleted(id: String): CustomExercise? {
        if (!CustomExercise.isValidId(id)) return null
        return dao.getByIdIncludingDeleted(id)?.toCustomExercise()
    }

    override suspend fun getAllExercisesIncludingDeleted(): List<CustomExercise> =
        dao.getAllIncludingDeleted().map { it.toCustomExercise() }

    override suspend fun getUsage(exerciseId: String): CustomExerciseUsage {
        require(CustomExercise.isValidId(exerciseId)) { "Invalid custom exercise id." }
        return database.withTransaction {
            CustomExerciseUsage(
                templateCount = dao.countTemplateReferences(exerciseId),
                workoutCount = dao.countWorkoutReferences(exerciseId)
            )
        }
    }

    override suspend fun saveCustomExercise(exercise: CustomExercise, mustExist: Boolean) {
        require(!exercise.isDeleted) { "Cannot save a deleted custom exercise." }
        localDataWriteGate.withLock {
            database.withTransaction {
                val existing = dao.getByIdIncludingDeleted(exercise.id)
                if (mustExist) {
                    if (existing == null || existing.deletedAtTimestamp != null) {
                        throw MissingCustomExerciseException(exercise.id)
                    }
                    if (existing.exerciseType != exercise.type.name) {
                        val referenced = dao.countTemplateReferences(exercise.id) > 0 ||
                            dao.countWorkoutReferences(exercise.id) > 0
                        if (referenced) {
                            throw CustomExerciseTypeLockedException(exercise.id)
                        }
                    }
                } else {
                    if (existing != null) {
                        if (existing.deletedAtTimestamp != null) {
                            throw MissingCustomExerciseException(exercise.id)
                        }
                        if (existing.exerciseType != exercise.type.name) {
                            val referenced = dao.countTemplateReferences(exercise.id) > 0 ||
                                dao.countWorkoutReferences(exercise.id) > 0
                            if (referenced) {
                                throw CustomExerciseTypeLockedException(exercise.id)
                            }
                        }
                    } else if (dao.countAll() >= CustomExercise.MAX_CUSTOM_EXERCISES) {
                        throw CustomExerciseLimitReachedException(CustomExercise.MAX_CUSTOM_EXERCISES)
                    }
                }
                dao.upsert(exercise.toEntity())
            }
        }
    }

    override suspend fun deleteCustomExercise(exerciseId: String) {
        require(CustomExercise.isValidId(exerciseId)) { "Invalid custom exercise id." }
        localDataWriteGate.withLock {
            database.withTransaction {
                val existing = dao.getByIdIncludingDeleted(exerciseId) ?: return@withTransaction
                if (dao.countWorkoutReferences(exerciseId) > 0) {
                    val deletedAt = nowTimestamp().coerceAtLeast(existing.createdAtTimestamp)
                    dao.markDeleted(exerciseId, deletedAt)
                } else {
                    dao.hardDeleteById(exerciseId)
                }
            }
        }
    }
}
