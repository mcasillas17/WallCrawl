package wallcrawl.elopenmike.com.core.model

const val SESSION_OVERRIDE_POLICY_VERSION = "SESSION_OVERRIDE_V1"

/**
 * Ephemeral one-session overrides applied on the Train screen ("Adjust today").
 *
 * These adjustments apply only to the generated recommendation and never mutate persisted
 * [UserProfile] goals, training frequency, preferred duration, or equipment.
 *
 * - [durationMinutes]: optional one-session duration budget in minutes.
 * - [targetSplit]: optional explicit [WorkoutSplit], chosen from currently fillable splits.
 * - [includePhases]: whether general warm-up and cooldown phases are included. Null keeps
 *   the default behavior (included when eligible); false omits them for this session.
 */
data class TodaySessionOverrides(
    val durationMinutes: Int? = null,
    val targetSplit: WorkoutSplit? = null,
    val includePhases: Boolean? = null
) {
    init {
        require(durationMinutes == null || durationMinutes in MIN_DURATION_MINUTES..MAX_DURATION_MINUTES) {
            "Session override duration must be between $MIN_DURATION_MINUTES and $MAX_DURATION_MINUTES minutes."
        }
    }

    val isDefault: Boolean
        get() = durationMinutes == null && targetSplit == null && includePhases == null

    /** Effective phase inclusion: defaults to true unless explicitly turned off. */
    val effectiveIncludePhases: Boolean
        get() = includePhases != false

    companion object {
        const val MIN_DURATION_MINUTES = 20
        const val MAX_DURATION_MINUTES = 120
        val DURATION_PRESETS = listOf(20, 30, 45, 60, 75, 90)
        val NONE = TodaySessionOverrides()
    }
}

/** Structured provenance tokens recorded in [RecommendationRecord.reasonCodes] for session overrides. */
object SessionOverrideReasonCode {
    private const val PREFIX = "$SESSION_OVERRIDE_POLICY_VERSION."
    const val MAX_TOKENS = 3

    fun encode(overrides: TodaySessionOverrides?): List<String> =
        if (overrides == null || overrides.isDefault) emptyList() else buildList {
            overrides.durationMinutes?.let { add("${PREFIX}DURATION:$it") }
            overrides.targetSplit?.let { add("${PREFIX}SPLIT:${it.name}") }
            overrides.includePhases?.let { add("${PREFIX}PHASES:$it") }
        }

    fun decode(codes: List<String>): TodaySessionOverrides? {
        val known = codes.filter { it.startsWith(PREFIX) }
        if (known.isEmpty()) return null
        val fields = linkedMapOf<String, String>()
        known.forEach { code ->
            val field = code.removePrefix(PREFIX).substringBefore(':')
            val value = code.substringAfter(':', "")
            require(field in setOf("DURATION", "SPLIT", "PHASES") && value.isNotBlank()) {
                "Unsupported session override provenance token."
            }
            require(fields.putIfAbsent(field, value) == null) {
                "Duplicate session override provenance field."
            }
        }
        val duration = fields["DURATION"]?.let { text ->
            val parsed = requireNotNull(text.toIntOrNull()) { "Invalid session override duration." }
            require(text == parsed.toString()) { "Noncanonical session override duration." }
            parsed
        }
        val split = fields["SPLIT"]?.let(WorkoutSplit::valueOf)
        val includePhases = fields["PHASES"]?.let { text ->
            when (text) {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("Invalid session override phases flag.")
            }
        }
        return TodaySessionOverrides(
            durationMinutes = duration,
            targetSplit = split,
            includePhases = includePhases
        ).also { require(!it.isDefault) }
    }
}
