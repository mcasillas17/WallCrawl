package wallcrawl.elopenmike.com.core.model

/**
 * Prospective and completed exposure for one approved direct-primary muscle.
 *
 * The two counts stay separate on purpose. [completedSets] is reconstructed from completed
 * history by `ORDINARY_PRIMARY_ONLY_V2`; [proposedSets] is what a not-yet-performed plan would add.
 * Summing them into one stored number would let a proposal that was never performed look
 * like work the user did, which is the thing weekly accounting must never do.
 *
 * [allowanceSets] is the configured product allowance for the adaptation state the plan was
 * built under, or null when that state configures no dose guidance. It is a versioned
 * WallCrawl choice, not a physiological ceiling.
 */
data class MuscleDoseAccounting(
    val muscle: String,
    val completedSets: Int,
    val proposedSets: Int,
    val allowanceSets: Int?
) {
    init {
        require(muscle.isNotBlank() && muscle.length <= MAX_MUSCLE_LENGTH) {
            "Dose accounting needs a non-blank muscle of at most $MAX_MUSCLE_LENGTH characters."
        }
        require(muscle.none(Char::isISOControl)) {
            "A dose accounting muscle cannot contain control characters."
        }
        require(completedSets >= 0 && proposedSets >= 0) {
            "Dose accounting counts cannot be negative."
        }
        require(allowanceSets == null || allowanceSets > 0) {
            "A configured allowance is positive when it exists at all."
        }
    }

    companion object {
        const val MAX_MUSCLE_LENGTH: Int = 64
    }
}

/**
 * The stored, immutable provenance of one started session's recommendation.
 *
 * ## Why the version fields are text
 *
 * Every version-like field is a string rather than a converted enum, for the same reason
 * the weekly-ledger cache stores its policy version as text: a value written by a future
 * build has to read back as something this build does not recognise, instead of being
 * coerced into a meaning it never had. History interprets explicitly supported versions;
 * unknown identities remain opaque in the recorded technical details.
 *
 * ## What it deliberately omits
 *
 * The plan's own exercises and prescriptions are not duplicated — a started session already
 * stores them under the same [sessionId]. Raw names, notes, loads, repetitions, effort and
 * body measurements are not duplicated here. [contextIdentity] summarizes consumed history
 * projections for local freshness detection, not anonymization.
 *
 * ## What it does not claim
 *
 * [contextIdentity] detects that the generation inputs changed; it does not reconstruct
 * them, and WallCrawl keeps only one current profile row, so a byte-exact re-derivation of
 * a past candidate set is not promised. Recording a validation outcome is software
 * provenance, never scientific or clinical validation of the algorithm.
 */
data class RecommendationRecord(
    val sessionId: String,
    val validatorVersion: String,
    val durationEstimatorVersion: String,
    val outcome: String,
    val reviewedPathEnabled: Boolean,
    val catalogVersion: String?,
    val reviewPolicyVersion: Int,
    val trainingPolicyVersion: String?,
    val ledgerPolicyVersion: String?,
    val programStatePolicyVersion: String?,
    val adaptationState: String?,
    val weekStartEpochDay: Long?,
    val timeZoneId: String?,
    val profileRevision: Long,
    val contextIdentity: String,
    /** Ordered, deduplicated reason-code names. Empty when nothing was reported. */
    val reasonCodes: List<String>,
    val doseAccounting: List<MuscleDoseAccounting>,
    val recordedAtEpochMillis: Long,
    val programAssociationDigest: String? = null,
    val conditionContextDigest: String? = null
) {
    init {
        require(programAssociationDigest == null || programAssociationDigest.matches(Regex("[0-9a-f]{64}"))) { "Invalid program association digest." }
        require(conditionContextDigest == null || conditionContextDigest.matches(Regex("[0-9a-f]{64}"))) { "Invalid condition context digest." }
        requireToken(sessionId, "sessionId")
        requireToken(validatorVersion, "validatorVersion")
        requireToken(durationEstimatorVersion, "durationEstimatorVersion")
        requireToken(outcome, "outcome")
        catalogVersion?.let { requireToken(it, "catalogVersion") }
        trainingPolicyVersion?.let { requireToken(it, "trainingPolicyVersion") }
        ledgerPolicyVersion?.let { requireToken(it, "ledgerPolicyVersion") }
        programStatePolicyVersion?.let { requireToken(it, "programStatePolicyVersion") }
        adaptationState?.let { requireToken(it, "adaptationState") }
        timeZoneId?.let { requireToken(it, "timeZoneId") }
        requireToken(contextIdentity, "contextIdentity")

        require(reviewPolicyVersion >= 0) { "reviewPolicyVersion cannot be negative." }
        require(profileRevision >= 0) { "profileRevision cannot be negative." }
        require(recordedAtEpochMillis >= 0) { "recordedAtEpochMillis cannot be negative." }
        require(reasonCodes.size <= MAX_REASON_CODES) {
            "A record cannot carry more than $MAX_REASON_CODES reason codes."
        }
        require(reasonCodes.size == reasonCodes.distinct().size) {
            "Reason codes are deduplicated before they are recorded."
        }
        reasonCodes.forEach {
            requireToken(it, "reasonCode", MAX_REASON_TOKEN_LENGTH)
            require("|||" !in it) { "Reason codes cannot contain the persisted list separator." }
        }
        WorkoutRankingReasonCode.decode(reasonCodes)
        val progression = ProgressionReasonCode.decode(reasonCodes)
        val deload = DeloadReasonCode.decode(reasonCodes)
        SessionOverrideReasonCode.decode(reasonCodes)
        require(deload?.acceptedOfferId == null || progression.none { it.reason == ProgressionReason.ADVANCED }) {
            "An accepted deload cannot also advance a prescription."
        }
        require(doseAccounting.size <= MAX_DOSE_ENTRIES) {
            "A record cannot account for more than $MAX_DOSE_ENTRIES muscles."
        }
        require(doseAccounting.map { it.muscle }.distinct().size == doseAccounting.size) {
            "Each muscle is accounted for exactly once."
        }
        // Canonical order, for the same reason the weekly ledger has one: equal accounting
        // must serialize identically, so a stored row and an exported document round trip
        // to exactly the record they came from rather than to a reordered equivalent.
        require(doseAccounting == doseAccounting.sortedBy { it.muscle }) {
            "Dose accounting is recorded in muscle order."
        }
    }

    private fun requireToken(value: String, label: String, maximumLength: Int = MAX_TOKEN_LENGTH) {
        require(value.isNotBlank() && value.length <= maximumLength) {
            "$label must be non-blank and at most $maximumLength characters."
        }
        require(value.none(Char::isISOControl)) {
            "$label cannot contain control characters."
        }
    }

    companion object {
        const val MAX_TOKEN_LENGTH: Int = 200
        const val MAX_REASON_TOKEN_LENGTH: Int = 320
        // A six-exercise plan and its no-preference baseline can identify at most 36
        // source-target inversions. Each structured ranking reason uses four tokens, and a
        // persisted repaired recommendation adds one deduplicated repair reason.
        // Scheduling adds six six-token witnesses plus policy/replay tokens.
        // Progression adds six seven-token groups; a deload adds revision, offer and source;
        // ephemeral Today session overrides add up to three tokens.
        const val MAX_REASON_CODES: Int = 6 * 6 * 4 + 6 * 6 + 1 + 2 +
            ProgressionReasonCode.MAX_EXERCISES * ProgressionReasonCode.MAX_TOKENS_PER_EXERCISE +
            DeloadReasonCode.MAX_TOKENS + SessionOverrideReasonCode.MAX_TOKENS
        const val MAX_DOSE_ENTRIES: Int = 64
    }
}
