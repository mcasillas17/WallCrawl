package wallcrawl.elopenmike.com.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import wallcrawl.elopenmike.com.core.database.PERSISTED_LIST_SEPARATOR
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExerciseType

@Entity(
    tableName = "custom_exercises",
    indices = [Index(value = ["deletedAtTimestamp", "name"])]
)
data class CustomExerciseEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val exerciseType: String,
    val primaryMusclesJson: String,
    val secondaryMusclesJson: String,
    val listedEquipmentJson: String,
    val setupNotes: String,
    val createdAtTimestamp: Long,
    val updatedAtTimestamp: Long,
    val deletedAtTimestamp: Long? = null
)

internal fun CustomExerciseEntity.toCustomExercise(): CustomExercise = CustomExercise(
    id = id,
    name = name,
    type = ExerciseType.valueOf(exerciseType),
    primaryMuscles = decodePersistedList(primaryMusclesJson),
    secondaryMuscles = decodePersistedList(secondaryMusclesJson),
    listedEquipment = decodePersistedList(listedEquipmentJson),
    setupNotes = setupNotes,
    createdAtTimestamp = createdAtTimestamp,
    updatedAtTimestamp = updatedAtTimestamp,
    deletedAtTimestamp = deletedAtTimestamp
)

internal fun CustomExercise.toEntity(): CustomExerciseEntity = CustomExerciseEntity(
    id = id,
    name = name,
    exerciseType = type.name,
    primaryMusclesJson = primaryMuscles.joinToString(PERSISTED_LIST_SEPARATOR),
    secondaryMusclesJson = secondaryMuscles.joinToString(PERSISTED_LIST_SEPARATOR),
    listedEquipmentJson = listedEquipment.joinToString(PERSISTED_LIST_SEPARATOR),
    setupNotes = setupNotes,
    createdAtTimestamp = createdAtTimestamp,
    updatedAtTimestamp = updatedAtTimestamp,
    deletedAtTimestamp = deletedAtTimestamp
)

private fun decodePersistedList(raw: String): List<String> =
    if (raw.isBlank()) emptyList()
    else raw.split(PERSISTED_LIST_SEPARATOR).filter(String::isNotBlank)
