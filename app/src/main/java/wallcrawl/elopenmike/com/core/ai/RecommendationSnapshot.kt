package wallcrawl.elopenmike.com.core.ai

import wallcrawl.elopenmike.com.core.model.AdaptationState
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.MuscleDoseAccounting
import wallcrawl.elopenmike.com.core.model.RecommendationRecord
import wallcrawl.elopenmike.com.core.model.TrainingProgramStatePolicyVersion
import wallcrawl.elopenmike.com.core.model.WorkoutRankingReason
import wallcrawl.elopenmike.com.core.model.WorkoutRankingReasonCode
import wallcrawl.elopenmike.com.core.model.ProgressionProvenance
import wallcrawl.elopenmike.com.core.model.ProgressionReasonCode
import wallcrawl.elopenmike.com.core.model.DeloadSource
import wallcrawl.elopenmike.com.core.model.DeloadReasonCode
import wallcrawl.elopenmike.com.core.model.DeloadRecommendationProvenance
import wallcrawl.elopenmike.com.core.model.SessionOverrideReasonCode
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides

/** The versioned whole-program validation contract a recommendation was checked under. */
enum class ProgramValidatorVersion {
    WHOLE_PROGRAM_V1,
    WHOLE_PROGRAM_V2
}

/**
 * What whole-program validation concluded about a proposal it accepted.
 *
 * There is no rejected value: a rejected proposal is never displayed and never persisted,
 * so no snapshot is built for one and no outcome is ever recorded for it.
 */
enum class RecommendationOutcome {
    /** Valid as proposed. */
    VALID,

    /** Valid after exactly one deterministic repair pass reduced sets. */
    REPAIRED
}

/**
 * The immutable evidence recorded with a validated recommendation.
 *
 * ## What it is for
 *
 * A completed session should be explainable later: which versioned inputs produced it, what
 * state it was built under, which week it was accounted against, what the validator
 * concluded, and why. Every field here exists to answer one of those questions without
 * re-running the planner.
 *
 * ## What it deliberately omits
 *
 * The plan's own exercises and prescriptions are not duplicated: a started session already
 * stores them. Raw names, notes, loads, repetitions, effort and body measurements are not
 * copied into this record. Its context digest does summarize consumed history projections
 * for freshness; that local change-detection provenance is not an anonymization guarantee.
 *
 * ## What it does not claim
 *
 * WallCrawl keeps one current profile row, so a byte-exact re-derivation of a past
 * candidate set is not possible and is not promised. [contextIdentity] detects that the
 * inputs changed; it does not reconstruct them. Recording a validation outcome is software
 * provenance and never scientific or clinical validation of the algorithm.
 */
data class RecommendationSnapshot(
    val validatorVersion: ProgramValidatorVersion,
    val durationEstimatorVersion: String,
    val outcome: RecommendationOutcome,
    /** Whether the reviewed rule set applied to this recommendation. */
    val reviewedPathEnabled: Boolean,
    val catalogVersion: String?,
    val reviewPolicyVersion: Int,
    /** Present only on the reviewed path, where a dose policy actually ran. */
    val trainingPolicyVersion: TrainingPolicyVersion?,
    val ledgerPolicyVersion: LedgerPolicyVersion?,
    val programStatePolicyVersion: TrainingProgramStatePolicyVersion?,
    val adaptationState: AdaptationState?,
    val weekStartEpochDay: Long?,
    val timeZoneId: String?,
    /**
     * Which revision of the profile produced the plan.
     *
     * The profile's identity is already inside [contextIdentity]; this is the part a reader
     * of a stored record can compare against the profile in front of them.
     */
    val profileRevision: Long,
    val contextIdentity: String,
    /** Ordered, deduplicated reason codes. Empty when nothing was reported. */
    val reasonCodes: List<ProgramViolationCode>,
    val rankingReasons: List<WorkoutRankingReason> = emptyList(),
    val doseAccounting: List<MuscleDoseAccounting>,
    val schedulingPolicyVersion: String? = null,
    val generationIndex: Int? = null,
    val deloadDecisionRevision: Long? = null,
    val acceptedDeloadOfferId: String? = null,
    val acceptedDeloadSource: DeloadSource? = null,
    val progression: List<ProgressionProvenance> = emptyList(),
    val expectedProgramHeader: wallcrawl.elopenmike.com.core.model.ProgramHeader? = null,
    val programSession: wallcrawl.elopenmike.com.core.model.ProgramSessionSnapshot? = null,
    val conditionContext: wallcrawl.elopenmike.com.core.model.SessionConditionContext? = null,
    val sessionOverrides: TodaySessionOverrides = TodaySessionOverrides.NONE
) {
    init {
        require(generationIndex == null || generationIndex >= 0)
        require(contextIdentity.isNotBlank()) { "A snapshot carries a context identity." }
        require(reasonCodes.size == reasonCodes.distinct().size) {
            "Reason codes are deduplicated before they are recorded."
        }
        require(rankingReasons.size == rankingReasons.distinct().size) {
            "Ranking reasons are deduplicated before they are recorded."
        }
        require(doseAccounting.map { it.muscle }.distinct().size == doseAccounting.size) {
            "Each muscle is accounted for exactly once."
        }
        require(outcome != RecommendationOutcome.VALID || reasonCodes.isEmpty()) {
            "A recommendation that needed no change carries no reason codes."
        }
    }
}

/**
 * The stored form of this snapshot for one started session.
 *
 * The mapping is deliberately name-based: every version becomes the enum constant's own
 * name, so a stored value never depends on an ordinal that a later build could renumber.
 */
fun RecommendationSnapshot.asRecord(
    sessionId: String,
    recordedAtEpochMillis: Long
): RecommendationRecord = RecommendationRecord(
    sessionId = sessionId,
    validatorVersion = validatorVersion.name,
    durationEstimatorVersion = durationEstimatorVersion,
    outcome = outcome.name,
    reviewedPathEnabled = reviewedPathEnabled,
    catalogVersion = catalogVersion,
    reviewPolicyVersion = reviewPolicyVersion,
    trainingPolicyVersion = trainingPolicyVersion?.name,
    ledgerPolicyVersion = ledgerPolicyVersion?.name,
    programStatePolicyVersion = programStatePolicyVersion?.name,
    adaptationState = adaptationState?.name,
    weekStartEpochDay = weekStartEpochDay,
    timeZoneId = timeZoneId,
    profileRevision = profileRevision,
    contextIdentity = contextIdentity,
    reasonCodes = reasonCodes.map { it.name } + WorkoutRankingReasonCode.encode(rankingReasons) +
        listOfNotNull(schedulingPolicyVersion, generationIndex?.let { "PLANNER_GENERATION_V1:$it" }) +
        ProgressionReasonCode.encode(progression) +
        DeloadReasonCode.encode(deloadDecisionRevision?.let {
            DeloadRecommendationProvenance(it, acceptedDeloadOfferId, acceptedDeloadSource)
        }) +
        SessionOverrideReasonCode.encode(sessionOverrides),
    doseAccounting = doseAccounting,
    recordedAtEpochMillis = recordedAtEpochMillis,
    conditionContextDigest = conditionContext?.canonicalDigest,
    programAssociationDigest = programSession?.let { snapshot ->
        val profileId = requireNotNull(expectedProgramHeader).profileId
        MultiWeekProgramPolicy.associationDigest(wallcrawl.elopenmike.com.core.model.ProgramAssociation(sessionId, profileId, snapshot))
    }
)
