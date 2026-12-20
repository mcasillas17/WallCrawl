package wallcrawl.elopenmike.com.core.model

/**
 * A named equipment setup (e.g., Home Gym, Commercial Gym, Travel) with its own optional
 * per-dumbbell rack so users can switch locations without editing base equipment each time.
 */
data class EquipmentProfile(
    val id: String,
    val name: String,
    val equipment: List<String>,
    val dumbbellRack: DumbbellRack? = null
) {
    init { validate() }

    fun validate() {
        require(
            id.isNotBlank() &&
                id.length <= MAX_ID_LENGTH &&
                id.none(Char::isISOControl) &&
                "|||" !in id
        ) { "Equipment profile id must be a bounded identifier." }
        require(
            name.isNotBlank() &&
                name.length <= MAX_NAME_LENGTH &&
                name.none(Char::isISOControl)
        ) { "Equipment profile name must be 1..$MAX_NAME_LENGTH printable characters." }
        require(equipment.size in 1..MAX_EQUIPMENT_ITEMS) {
            "Equipment profile must contain 1..$MAX_EQUIPMENT_ITEMS items."
        }
        require(equipment.size == equipment.distinct().size) {
            "Equipment profile equipment must not contain duplicates."
        }
        require(
            equipment.all {
                it.isNotBlank() &&
                    it.length <= MAX_EQUIPMENT_TEXT_LENGTH &&
                    it.none(Char::isISOControl) &&
                    "|||" !in it
            }
        ) { "Equipment profile contains an invalid equipment identifier." }
        dumbbellRack?.validate()
    }

    companion object {
        const val MAX_PROFILES = 16
        const val MAX_ID_LENGTH = 100
        const val MAX_NAME_LENGTH = 40
        const val MAX_EQUIPMENT_ITEMS = 64
        const val MAX_EQUIPMENT_TEXT_LENGTH = 200

        fun nameInput(raw: String): String =
            raw.replace('\n', ' ').replace('\r', ' ').take(MAX_NAME_LENGTH)
    }
}

/**
 * Quick-start equipment setups for creating named profiles.
 *
 * Presets never confirm band anchor hardware or support assemblies, matching
 * [StandardEquipment.FULL_GYM].
 */
enum class EquipmentProfilePreset(val defaultEquipment: List<String>) {
    HOME_GYM(
        listOf(
            StandardEquipment.BODYWEIGHT,
            StandardEquipment.DUMBBELL,
            StandardEquipment.BENCH,
            StandardEquipment.PULLUP_BAR,
            StandardEquipment.RESISTANCE_BAND
        )
    ),
    COMMERCIAL_GYM(StandardEquipment.FULL_GYM),
    TRAVEL_BODYWEIGHT(listOf(StandardEquipment.BODYWEIGHT))
}
