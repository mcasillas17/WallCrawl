package wallcrawl.elopenmike.com.core.health

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneId
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

/**
 * Pure mapper from a committed WallCrawl [WorkoutSession] to a Health Connect strength-session
 * export payload.
 *
 * Data minimization: exports only the workout title, session start/end instants, time-zone
 * offsets, and non-overlapping segments derived from persisted completed-set timestamps. Never
 * exports free-text notes, condition selections, or planner rationale, and never fabricates
 * per-set timestamps for older history whose sets have null completion times.
 */
object HealthConnectSessionMapper {

    const val CLIENT_RECORD_ID_PREFIX = "wallcrawl-session-"
    private const val DEFAULT_WORKOUT_TITLE = "WallCrawl Workout"
    private const val MAX_TITLE_LENGTH = 200

    fun clientRecordId(sessionId: String): String = "$CLIENT_RECORD_ID_PREFIX$sessionId"

    fun map(
        session: WorkoutSession,
        zoneId: ZoneId = ZoneId.systemDefault(),
        clientRecordVersion: Long = 1L
    ): HealthConnectExportPayload? {
        if (session.status != SessionStatus.COMPLETED) return null
        val completedAt = session.completedAtTimestamp ?: return null
        if (session.startedAtTimestamp <= 0L || completedAt < session.startedAtTimestamp) return null

        val startInstant = Instant.ofEpochMilli(session.startedAtTimestamp)
        // Health Connect requires endTime strictly after startTime. If a session was started
        // and completed within the same millisecond, use a 1-second minimum window without
        // fabricating workout duration.
        val endInstant = if (completedAt > session.startedAtTimestamp) {
            Instant.ofEpochMilli(completedAt)
        } else {
            startInstant.plusSeconds(1)
        }

        val startOffset = zoneId.rules.getOffset(startInstant)
        val endOffset = zoneId.rules.getOffset(endInstant)
        val title = session.name.trim().take(MAX_TITLE_LENGTH).ifBlank { DEFAULT_WORKOUT_TITLE }
        val segments = buildSegments(
            session = session,
            startEpochMillis = startInstant.toEpochMilli(),
            endEpochMillis = endInstant.toEpochMilli()
        )

        return HealthConnectExportPayload(
            sessionId = session.id,
            clientRecordId = clientRecordId(session.id),
            clientRecordVersion = clientRecordVersion.coerceAtLeast(1L),
            startTime = startInstant,
            endTime = endInstant,
            startZoneOffset = startOffset,
            endZoneOffset = endOffset,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = title,
            notes = null,
            segments = segments
        )
    }

    fun toHealthConnectRecord(payload: HealthConnectExportPayload): ExerciseSessionRecord {
        return ExerciseSessionRecord(
            startTime = payload.startTime,
            startZoneOffset = payload.startZoneOffset,
            endTime = payload.endTime,
            endZoneOffset = payload.endZoneOffset,
            metadata = Metadata.manualEntry(
                clientRecordId = payload.clientRecordId,
                clientRecordVersion = payload.clientRecordVersion
            ),
            exerciseType = payload.exerciseType,
            title = payload.title,
            notes = payload.notes,
            segments = payload.segments.map { segment ->
                ExerciseSegment(
                    startTime = segment.startTime,
                    endTime = segment.endTime,
                    segmentType = segment.segmentType,
                    repetitions = segment.repetitions
                )
            }
        )
    }

    private data class TimestampedSet(
        val exercise: WorkoutExercise,
        val set: WorkoutSet,
        val completedAtMillis: Long
    )

    private fun buildSegments(
        session: WorkoutSession,
        startEpochMillis: Long,
        endEpochMillis: Long
    ): List<HealthConnectExerciseSegment> {
        val timestampedSets = session.exercises
            .flatMap { exercise ->
                exercise.sets.mapNotNull { set ->
                    val completedAt = set.completedAtTimestamp
                    if (!set.isCompleted || completedAt == null) return@mapNotNull null
                    if (completedAt <= startEpochMillis || completedAt > endEpochMillis) return@mapNotNull null
                    TimestampedSet(exercise = exercise, set = set, completedAtMillis = completedAt)
                }
            }
            .sortedWith(
                compareBy<TimestampedSet> { it.completedAtMillis }
                    .thenBy { it.exercise.orderIndex }
                    .thenBy { it.set.setNumber }
                    .thenBy { it.set.id }
            )

        if (timestampedSets.isEmpty()) return emptyList()

        val segments = ArrayList<HealthConnectExerciseSegment>(timestampedSets.size)
        var cursorMillis = startEpochMillis
        for (entry in timestampedSets) {
            val setEndMillis = entry.completedAtMillis
            if (setEndMillis <= cursorMillis) continue
            val durationSeconds = entry.set.completedDurationSeconds
            val setStartMillis = if (durationSeconds != null && durationSeconds > 0) {
                (setEndMillis - durationSeconds * 1_000L).coerceAtLeast(cursorMillis)
            } else {
                cursorMillis
            }
            if (setStartMillis >= setEndMillis) continue
            segments += HealthConnectExerciseSegment(
                startTime = Instant.ofEpochMilli(setStartMillis),
                endTime = Instant.ofEpochMilli(setEndMillis),
                segmentType = segmentTypeFor(entry.exercise),
                repetitions = (entry.set.completedReps ?: 0).coerceAtLeast(0)
            )
            cursorMillis = setEndMillis
        }
        return segments
    }

    internal fun segmentTypeFor(exercise: WorkoutExercise): Int {
        if (exercise.isLegacyMobility || exercise.prescription.purpose.isWorkoutPhase) {
            return ExerciseSegment.EXERCISE_SEGMENT_TYPE_STRETCHING
        }
        val id = exercise.exerciseId.lowercase()
        return when {
            "plank" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK
            "squat" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT
            "deadlift" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DEADLIFT
            "bench-press" in id || "bench_press" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
            "pull-up" in id || "pullup" in id || "chin-up" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_PULL_UP
            "lunge" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LUNGE
            "crunch" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_CRUNCH
            "sit-up" in id || "situp" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SIT_UP
            "shoulder-press" in id || "overhead-press" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS
            "lat-pulldown" in id || "lat_pulldown" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LAT_PULL_DOWN
            "leg-press" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_PRESS
            "leg-curl" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_CURL
            "leg-extension" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_EXTENSION
            "hip-thrust" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_HIP_THRUST
            "burpee" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BURPEE
            "mountain-climber" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_MOUNTAIN_CLIMBER
            "jumping-jack" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_JUMPING_JACK
            "kettlebell-swing" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_KETTLEBELL_SWING
            "lateral-raise" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LATERAL_RAISE
            "front-raise" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_FRONT_RAISE
            "back-extension" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BACK_EXTENSION
            "curl" in id -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL
            exercise.prescription.exerciseType in WEIGHTED_TYPES ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
            else -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
        }
    }

    private val WEIGHTED_TYPES = setOf(
        ExerciseType.WEIGHT_REPS,
        ExerciseType.ASSISTED_BODYWEIGHT
    )
}
