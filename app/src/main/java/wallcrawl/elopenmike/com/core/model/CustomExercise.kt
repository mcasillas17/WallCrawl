package wallcrawl.elopenmike.com.core.model

import java.util.Locale
import java.util.UUID

/**
 * A user-authored, local-only exercise stored in Room.
 *
 * Custom exercises live under the reserved `custom:<uuid>` namespace, which cannot collide
 * with bundled catalog IDs (`[a-z0-9]+(?:-[a-z0-9]+)*`). They are usable in manual browsing,
 * custom templates, active workouts, history detail, and per-exercise progress charts, and
 * are strictly excluded from automatic workout planning and reviewed weekly primary dose.
 *
 * When a custom exercise is deleted after being logged in at least one workout, a tombstone
 * row (`deletedAtTimestamp != null`) is retained so historical sessions and progress charts
 * preserve the user's exercise name instead of falling back to an opaque identifier.
 */
data class CustomExercise(
    val id: String = newId(),
    val name: String,
    val type: ExerciseType,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String> = emptyList(),
    val listedEquipment: List<String> = emptyList(),
    val setupNotes: String = "",
    val createdAtTimestamp: Long = System.currentTimeMillis(),
    val updatedAtTimestamp: Long = createdAtTimestamp,
    val deletedAtTimestamp: Long? = null
) {
    init {
        require(isValidId(id)) {
            "Custom exercise id must use the reserved '$ID_PREFIX<uuid>' format."
        }
        require(name.isNotBlank() && name.trim() == name && name.length <= MAX_NAME_LENGTH) {
            "Custom exercise name must be trimmed and contain 1 to $MAX_NAME_LENGTH characters."
        }
        require(name.none(Char::isISOControl)) {
            "Custom exercise name must not contain control characters."
        }
        require(primaryMuscles.size in 1..MAX_PRIMARY_MUSCLES) {
            "Custom exercise must declare between 1 and $MAX_PRIMARY_MUSCLES primary muscles."
        }
        require(primaryMuscles.distinct().size == primaryMuscles.size) {
            "Custom exercise primary muscles must be distinct."
        }
        require(primaryMuscles.all { it in VALID_MUSCLES }) {
            "Custom exercise primary muscles must belong to the canonical muscle vocabulary."
        }
        require(secondaryMuscles.size <= MAX_SECONDARY_MUSCLES) {
            "Custom exercise secondary muscles must not exceed $MAX_SECONDARY_MUSCLES items."
        }
        require(secondaryMuscles.distinct().size == secondaryMuscles.size) {
            "Custom exercise secondary muscles must be distinct."
        }
        require(secondaryMuscles.all { it in VALID_MUSCLES }) {
            "Custom exercise secondary muscles must belong to the canonical muscle vocabulary."
        }
        require(secondaryMuscles.none { it in primaryMuscles }) {
            "Custom exercise secondary muscles must not repeat primary muscles."
        }
        require(listedEquipment.size <= MAX_EQUIPMENT) {
            "Custom exercise listed equipment must not exceed $MAX_EQUIPMENT items."
        }
        require(listedEquipment.distinct().size == listedEquipment.size) {
            "Custom exercise listed equipment must be distinct."
        }
        require(listedEquipment.all { it in VALID_EQUIPMENT }) {
            "Custom exercise listed equipment must belong to the canonical equipment vocabulary."
        }
        require(setupNotes.length <= MAX_SETUP_NOTES_LENGTH) {
            "Custom exercise setup notes must not exceed $MAX_SETUP_NOTES_LENGTH characters."
        }
        require(setupNotes.none { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }) {
            "Custom exercise setup notes must not contain unsupported control characters."
        }
        require(createdAtTimestamp >= 0L) { "Created timestamp must not be negative." }
        require(updatedAtTimestamp >= createdAtTimestamp) {
            "Updated timestamp must not precede created timestamp."
        }
        if (deletedAtTimestamp != null) {
            require(deletedAtTimestamp >= createdAtTimestamp) {
                "Deleted timestamp must not precede created timestamp."
            }
        }
    }

    val isDeleted: Boolean get() = deletedAtTimestamp != null

    /** Projects this user-created exercise into the read-only catalog [Exercise] shape. */
    fun toExercise(): Exercise = Exercise(
        id = id,
        source = null,
        name = name,
        searchAliases = emptyList(),
        primaryMuscles = primaryMuscles,
        secondaryMuscles = secondaryMuscles,
        listedEquipment = listedEquipment,
        type = type,
        isStretch = false,
        programming = null,
        reviewedMetadata = null,
        executionGuidance = setupNotes.takeIf { it.isNotBlank() }
    )

    companion object {
        const val ID_PREFIX = "custom:"
        val ID_REGEX = Regex("^custom:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

        const val MAX_NAME_LENGTH = 120
        const val MAX_SETUP_NOTES_LENGTH = 2_000
        const val MAX_PRIMARY_MUSCLES = 5
        const val MAX_SECONDARY_MUSCLES = 10
        const val MAX_EQUIPMENT = 10
        const val MAX_CUSTOM_EXERCISES = 1_000

        private val VALID_MUSCLES: Set<String> = StandardMuscles.ALL.toSet()
        private val VALID_EQUIPMENT: Set<String> = StandardEquipment.ALL.toSet()

        fun newId(): String = "$ID_PREFIX${UUID.randomUUID().toString().lowercase(Locale.ROOT)}"

        /** True for any identifier in the reserved user-created custom exercise namespace. */
        fun isCustomId(id: String): Boolean =
            id.trim().startsWith(ID_PREFIX, ignoreCase = true)

        /** True only for a well-formed lowercase `custom:<uuid>` identifier. */
        fun isValidId(id: String): Boolean = ID_REGEX.matches(id)
    }
}

/** Counts of local templates and workout sessions referencing a custom exercise. */
data class CustomExerciseUsage(
    val templateCount: Int,
    val workoutCount: Int
) {
    val isInUse: Boolean get() = templateCount > 0 || workoutCount > 0
}
