package wallcrawl.elopenmike.com.core.backup

import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.PendingConditionReassessment
import wallcrawl.elopenmike.com.core.model.ProgramEnrollment
import wallcrawl.elopenmike.com.core.model.ProgramAssociation
import wallcrawl.elopenmike.com.core.model.RecommendationRecord
import wallcrawl.elopenmike.com.core.model.DeloadPreferences
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

/**
 * The versioned contract for a user-owned WallCrawl export.
 *
 * ## What this is
 *
 * An archive is a plain JSON document the user owns and stores wherever they choose. It is
 * deliberately **not** a copy of the live SQLite database and its journal sidecars: those are
 * an implementation detail whose meaning changes with every Room migration, and copying them
 * while the app is running can capture a torn state.
 *
 * ## Versioning
 *
 * [ARCHIVE_VERSION] describes the document format and is independent of the Room schema
 * version, which is recorded separately as provenance. A reader accepts every version in
 * [SUPPORTED_ARCHIVE_VERSIONS] and writes only the newest. A higher version is refused
 * rather than partially understood, because a future format may attach meaning to fields
 * this build would drop.
 *
 * Version 2 added recommendation records. A version 1 document restores exactly as it
 * always did and simply carries none, and each version is read strictly: a version 1
 * document that uses a version 2 field is refused rather than quietly upgraded.
 *
 * Version 3 adds optional gender and preserves the initial preview's legacy illustration
 * preference. Only gender selects artwork; earlier archives retain their checksums.
 * Version 4 adds owned deload decisions; formats 1..3 retain their original checksums.
 * Version 5 adds owned program enrollment and frozen membership; formats 1..4 stay unchanged.
 * Version 6 records a template's weight unit when it has one. Formats 1..5 never carried
 * it, so their templates read back as unit-unknown and keep their checksums.
 * Two writers shipped version 7. One recorded reported condition IDs, exercise roles and
 * per-repetition holds. The other recorded condition selections, frozen session context,
 * prescription purpose, receipt binding, unresolved restrictions and reassessment markers.
 * Version 8 preserves both sets of facts, including the historical mobility role.
 * Version 9 preserves optional dumbbell racks in their source unit.
 * Version 10 preserves generated workout phases (warm-up and cooldown).
 * Version 11 preserves profile personalization completion state.
 * Version 12 preserves planned-versus-performed provenance for in-session exercise substitutions.
 * Version 13 preserves named multi-gym equipment profiles and the active equipment profile ID.
 * Version 14 preserves optional superset group identifiers on template and session exercises;
 * versions 1..13 omit them and keep their canonical checksums unchanged.
 * Version 15 preserves user-created custom exercises, including tombstones retained so
 * historical workouts keep readable names.
 *
 * ## What it contains
 *
 * Everything the user owns: the profile with its preferences and movement capabilities,
 * saved templates, and every workout session with its planned prescriptions, performed set
 * values, units, effort feedback, timestamps, stop reasons, and status, plus the
 * whole-program validation record for each session started from a recommendation. Derived
 * caches (currently the weekly dose ledger) are never exported; they are rebuilt from
 * restored history instead of being trusted. A recommendation record is not derived — it
 * cannot be reconstructed from history — so it travels with the archive rather than being
 * silently lost on restore.
 *
 * ## Sensitivity
 *
 * An archive is readable personal information: training history, physical capability
 * answers, condition selections and context, and body-adjacent preferences in clear text. The checksum detects corruption or
 * accidental modification. It is **not** encryption and **not** proof of authenticity;
 * anyone who edits an archive can recompute it. Users choose where an archive is written,
 * and a Storage Access Framework destination may be a cloud-backed provider.
 */
object LocalDataArchiveFormat {

    /** The only archive format this build writes. */
    const val ARCHIVE_VERSION: Int = 15

    /** Every archive format this build can read. */
    val SUPPORTED_ARCHIVE_VERSIONS: IntRange = 1..ARCHIVE_VERSION

    /** Checksum algorithm recorded in, and required by, every supported archive. */
    const val CHECKSUM_ALGORITHM: String = "SHA-256"

    /** MIME type used for both the created and the opened document. */
    const val MIME_TYPE: String = "application/json"

    /** Suffix of the suggested export filename. */
    const val FILE_EXTENSION: String = ".wallcrawl.json"
}

/**
 * Bounds every archive is read and written under.
 *
 * These are resource limits, not product rules. They exist so an untrusted document cannot
 * exhaust memory before validation runs, and they are set far above any plausible local
 * history so an honest export is never refused.
 *
 * [MAX_CHARACTERS] is the binding limit and the only one that can be reached first: the
 * record counts below are ceilings on shape, not a promise that a document of that many
 * records fits. A history large enough to exceed the character bound is refused at export
 * time, by the same check the reader applies, so an export never produces a document that
 * could not be read back.
 */
object LocalDataArchiveLimits {
    const val MAX_CHARACTERS: Long = 16_000_000L

    const val MAX_SESSIONS: Int = 20_000
    const val MAX_TEMPLATES: Int = 2_000
    const val MAX_CUSTOM_EXERCISES: Int = CustomExercise.MAX_CUSTOM_EXERCISES
    const val MAX_EXERCISES_PER_SESSION: Int = 100
    const val MAX_SETS_PER_EXERCISE: Int = 100
    const val MAX_TOTAL_SETS: Int = 50_000

    const val MAX_ID_LENGTH: Int = 200
    // Splitting a v17 joined report could attach up to two trailing pipe characters to the next ID.
    const val MAX_REPORTED_CONDITION_ID_LENGTH: Int = MAX_ID_LENGTH + 2
    const val MAX_NAME_LENGTH: Int = 500
    const val MAX_NOTES_LENGTH: Int = 10_000
    const val MAX_SHORT_TEXT_LENGTH: Int = 200
    const val MAX_COLLECTION_ITEMS: Int = 2_000

    /**
     * Upper bound for any archived weight, in the unit the archive already records.
     * It is deliberately looser than the logging limit so history logged under an older,
     * different bound still restores exactly as it was recorded.
     */
    const val MAX_WEIGHT: Double = 1_000_000.0
    const val MAX_DISTANCE_METERS: Double = 10_000_000.0
    const val MAX_DURATION_SECONDS: Int = 604_800
    const val MAX_REPETITIONS: Int = 100_000
    const val MAX_TIMESTAMP_MILLIS: Long = 4_102_444_800_000L // 2100-01-01T00:00:00Z

    /** At most one recommendation record per session, so the session bound is the ceiling. */
    const val MAX_RECOMMENDATION_RECORDS: Int = MAX_SESSIONS
}

/**
 * Provenance recorded with an archive.
 *
 * None of these fields decide whether an archive can be restored except [archiveVersion].
 * The rest exist so a user or a maintainer can tell what produced a document.
 */
data class LocalDataArchiveMetadata(
    val archiveVersion: Int,
    val createdAtEpochMillis: Long,
    val appVersionName: String,
    val appVersionCode: Long,
    val roomSchemaVersion: Int,
    /** Commit of the bundled catalog the archived exercise ids came from, when known. */
    val catalogCommit: String?
)

/**
 * The user-owned records in an archive.
 *
 * The profile is nullable because an archive may be written before onboarding completes.
 * Sessions carry their own exercises and sets, so the parent/child relationships are part
 * of the document structure rather than something a reader has to reassemble from
 * free-floating foreign keys.
 */
data class LocalDataSnapshot(
    val profile: UserProfile?,
    val templates: List<WorkoutTemplate>,
    val sessions: List<WorkoutSession>,
    /**
     * How each planner-started session's recommendation was validated.
     *
     * Kept beside the sessions rather than nested inside them because it is provenance
     * about a decision, not part of the session a user logged. Every record names an
     * existing session exactly once; sessions started before whole-program validation
     * existed, and sessions started from a manual template, simply have none.
     */
    val recommendationRecords: List<RecommendationRecord> = emptyList(),
    val deloadPreferences: DeloadPreferences? = null,
    val programEnrollment: ProgramEnrollment? = null,
    val programAssociations: List<ProgramAssociation> = emptyList(),
    val pendingConditionReassessments: List<PendingConditionReassessment> = emptyList(),
    val customExercises: List<CustomExercise> = emptyList()
)

/** Version 7 had two distinct canonical encodings under the same version number. */
enum class ArchiveV7Layout { CONDITION_CONTEXT, REPORTED_CONDITIONS }

/** A complete archive: its provenance and the records it carries. */
data class LocalDataArchive(
    val metadata: LocalDataArchiveMetadata,
    val snapshot: LocalDataSnapshot,
    /** Needed only to reproduce the source checksum when reading or rewriting version 7. */
    val version7Layout: ArchiveV7Layout = ArchiveV7Layout.CONDITION_CONTEXT
)

/**
 * An archive that cannot be trusted or understood.
 *
 * [rejection] is what the user is shown, through resource-backed copy. [message] names the
 * offending field and the rule it broke for logs and tests; it never reaches the screen, so
 * no parser's text — including the platform JSON reader's, which quotes the offending
 * literal — can carry an archived value out of the document.
 */
class LocalDataArchiveException(
    val rejection: ArchiveRejection,
    message: String
) : IllegalArgumentException(message)

/**
 * Why an archive was refused, in the terms a user can act on.
 *
 * The exception's message stays precise for logs and tests, but only this closed set
 * reaches the screen. That keeps rejection copy resource-backed and translatable, the way
 * typed planning failures already are in this codebase, and it means no message produced
 * deep in a parser — including one produced by the platform's JSON reader — can carry an
 * archived value out to the UI.
 */
enum class ArchiveRejection {
    /** Written by a newer WallCrawl than this build understands. */
    UNSUPPORTED_VERSION,

    /** The recorded checksum does not match the contents. */
    CHECKSUM_MISMATCH,

    /** A program policy needs a supporting app version to validate it. */
    UNSUPPORTED_PROGRAM,

    /** Larger than the reader will accept. */
    TOO_LARGE,

    /** Not a WallCrawl archive, or not well-formed JSON with the expected fields. */
    MALFORMED,

    /** Well-formed, but a value is outside what WallCrawl can represent. */
    INVALID_VALUE,

    /** Well-formed values that contradict each other, such as a reused identifier. */
    INCONSISTENT
}

/**
 * A restore refused because the destination still holds user-owned data.
 *
 * It is an [IllegalStateException] so that being thrown inside the restore transaction
 * rolls that transaction back, and a distinct type so the UI can explain the one thing the
 * user has to do first instead of showing a generic failure.
 */
class LocalDataRestoreRefusedException(message: String) : IllegalStateException(message)
