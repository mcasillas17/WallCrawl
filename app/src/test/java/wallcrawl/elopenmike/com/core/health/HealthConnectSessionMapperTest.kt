package wallcrawl.elopenmike.com.core.health

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneId
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class HealthConnectSessionMapperTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun mapsCompletedSessionWithPersistedSetTimestampsToValidHealthConnectRecord() {
        val start = Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()
        val set1End = Instant.parse("2026-12-10T18:05:00Z").toEpochMilli()
        val set2End = Instant.parse("2026-12-10T18:09:00Z").toEpochMilli()
        val plankEnd = Instant.parse("2026-12-10T18:15:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-10T18:20:00Z").toEpochMilli()

        val session = WorkoutSession(
            id = "sess-42",
            name = "Upper & Core",
            startedAtTimestamp = start,
            completedAtTimestamp = end,
            actualDurationMinutes = 20,
            status = SessionStatus.COMPLETED,
            notes = "Private rationale mentioning shoulder restriction should never be exported",
            exercises = listOf(
                WorkoutExercise(
                    id = "we-1",
                    sessionId = "sess-42",
                    exerciseId = "barbell-bench-press",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 2,
                        repRange = RepRange(6, 10)
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = "s-1",
                            workoutExerciseId = "we-1",
                            setNumber = 1,
                            completedReps = 8,
                            completedWeight = 135.0,
                            isCompleted = true,
                            completedAtTimestamp = set1End
                        ),
                        WorkoutSet(
                            id = "s-2",
                            workoutExerciseId = "we-1",
                            setNumber = 2,
                            completedReps = 8,
                            completedWeight = 135.0,
                            isCompleted = true,
                            completedAtTimestamp = set2End
                        )
                    )
                ),
                WorkoutExercise(
                    id = "we-2",
                    sessionId = "sess-42",
                    exerciseId = "front-plank",
                    orderIndex = 1,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 45
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = "s-3",
                            workoutExerciseId = "we-2",
                            setNumber = 1,
                            exerciseType = ExerciseType.DURATION,
                            completedDurationSeconds = 45,
                            isCompleted = true,
                            completedAtTimestamp = plankEnd
                        ),
                        // Stopped set must never become a completed segment.
                        WorkoutSet(
                            id = "s-4",
                            workoutExerciseId = "we-2",
                            setNumber = 2,
                            exerciseType = ExerciseType.DURATION,
                            isCompleted = false,
                            stoppedAtTimestamp = end - 1_000L,
                            stopReason = SetStopReason.TIME_CONSTRAINT
                        )
                    )
                )
            )
        )

        val payload = HealthConnectSessionMapper.map(session, zoneId = utc, clientRecordVersion = 2L)
        assertThat(payload).isNotNull()
        requireNotNull(payload)
        assertThat(payload.clientRecordId).isEqualTo("wallcrawl-session-sess-42")
        assertThat(payload.clientRecordVersion).isEqualTo(2L)
        assertThat(payload.title).isEqualTo("Upper & Core")
        assertThat(payload.notes).isNull()
        assertThat(payload.exerciseType).isEqualTo(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING)
        assertThat(payload.segments).hasSize(3)
        assertThat(payload.segments[0].segmentType).isEqualTo(ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS)
        assertThat(payload.segments[0].repetitions).isEqualTo(8)
        assertThat(payload.segments[2].segmentType).isEqualTo(ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK)
        assertThat(payload.segments[2].startTime).isEqualTo(Instant.ofEpochMilli(plankEnd - 45_000L))
        assertThat(payload.segments[2].endTime).isEqualTo(Instant.ofEpochMilli(plankEnd))

        // Instantiate the real Health Connect SDK record to prove SDK invariants accept our payload.
        val hcRecord = HealthConnectSessionMapper.toHealthConnectRecord(payload)
        assertThat(hcRecord.metadata.recordingMethod).isEqualTo(Metadata.RECORDING_METHOD_MANUAL_ENTRY)
        assertThat(hcRecord.metadata.clientRecordId).isEqualTo("wallcrawl-session-sess-42")
        assertThat(hcRecord.metadata.clientRecordVersion).isEqualTo(2L)
        assertThat(hcRecord.segments).hasSize(3)
        assertThat(hcRecord.notes).isNull()
    }

    @Test
    fun olderHistoryWithNullSetTimestampsProducesHonestEmptySegmentsWithoutFabrication() {
        val start = Instant.parse("2026-01-05T10:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-01-05T10:45:00Z").toEpochMilli()

        val legacySession = WorkoutSession(
            id = "legacy-1",
            name = "Full Body",
            startedAtTimestamp = start,
            completedAtTimestamp = end,
            actualDurationMinutes = 45,
            status = SessionStatus.COMPLETED,
            exercises = listOf(
                WorkoutExercise(
                    id = "we-legacy",
                    sessionId = "legacy-1",
                    exerciseId = "barbell-squat",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(5, 8)
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = "s-legacy",
                            workoutExerciseId = "we-legacy",
                            setNumber = 1,
                            completedReps = 5,
                            completedWeight = 185.0,
                            isCompleted = true,
                            completedAtTimestamp = null
                        )
                    )
                )
            )
        )

        val payload = HealthConnectSessionMapper.map(legacySession, zoneId = utc)
        assertThat(payload).isNotNull()
        assertThat(payload!!.segments).isEmpty()

        val hcRecord = HealthConnectSessionMapper.toHealthConnectRecord(payload)
        assertThat(hcRecord.segments).isEmpty()
        assertThat(hcRecord.startTime).isEqualTo(Instant.ofEpochMilli(start))
        assertThat(hcRecord.endTime).isEqualTo(Instant.ofEpochMilli(end))
    }

    @Test
    fun rejectsInProgressCancelledOrInvalidChronologySessions() {
        val now = Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()

        val active = WorkoutSession(
            id = "active",
            name = "Active",
            startedAtTimestamp = now,
            completedAtTimestamp = null,
            status = SessionStatus.IN_PROGRESS
        )
        val cancelled = WorkoutSession(
            id = "cancelled",
            name = "Cancelled",
            startedAtTimestamp = now,
            completedAtTimestamp = now + 60_000L,
            status = SessionStatus.CANCELLED
        )
        val inverted = WorkoutSession(
            id = "inverted",
            name = "Inverted",
            startedAtTimestamp = now + 60_000L,
            completedAtTimestamp = now,
            status = SessionStatus.COMPLETED
        )

        assertThat(HealthConnectSessionMapper.map(active, utc)).isNull()
        assertThat(HealthConnectSessionMapper.map(cancelled, utc)).isNull()
        assertThat(HealthConnectSessionMapper.map(inverted, utc)).isNull()
    }

    @Test
    fun handlesSameMillisecondCompletionWithMinimumOneSecondInterval() {
        val instant = Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()
        val fastSession = WorkoutSession(
            id = "fast-1",
            name = "Quick Session",
            startedAtTimestamp = instant,
            completedAtTimestamp = instant,
            actualDurationMinutes = 1,
            status = SessionStatus.COMPLETED
        )

        val payload = HealthConnectSessionMapper.map(fastSession, utc)
        assertThat(payload).isNotNull()
        assertThat(payload!!.endTime).isEqualTo(Instant.ofEpochMilli(instant).plusSeconds(1))

        val hcRecord = HealthConnectSessionMapper.toHealthConnectRecord(payload)
        assertThat(hcRecord.endTime.isAfter(hcRecord.startTime)).isTrue()
    }

    @Test
    fun mapsWarmupAndCooldownToStretchingSegmentsCompatibleWithStrengthSession() {
        val start = Instant.parse("2026-12-10T18:00:00Z").toEpochMilli()
        val warmupEnd = Instant.parse("2026-12-10T18:03:00Z").toEpochMilli()
        val mainEnd = Instant.parse("2026-12-10T18:10:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-10T18:15:00Z").toEpochMilli()

        val session = WorkoutSession(
            id = "phase-1",
            name = "Lower Body",
            startedAtTimestamp = start,
            completedAtTimestamp = end,
            actualDurationMinutes = 15,
            status = SessionStatus.COMPLETED,
            exercises = listOf(
                WorkoutExercise(
                    id = "w-1",
                    sessionId = "phase-1",
                    exerciseId = "hip-opener",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.DURATION,
                        targetSets = 1,
                        targetDurationSeconds = 60,
                        purpose = PrescriptionPurpose.WARMUP
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = "ws-1",
                            workoutExerciseId = "w-1",
                            setNumber = 1,
                            exerciseType = ExerciseType.DURATION,
                            completedDurationSeconds = 60,
                            isCompleted = true,
                            completedAtTimestamp = warmupEnd
                        )
                    )
                ),
                WorkoutExercise(
                    id = "m-1",
                    sessionId = "phase-1",
                    exerciseId = "goblet-squat",
                    orderIndex = 1,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 1,
                        repRange = RepRange(8, 12)
                    ),
                    sets = listOf(
                        WorkoutSet(
                            id = "ms-1",
                            workoutExerciseId = "m-1",
                            setNumber = 1,
                            completedReps = 10,
                            completedWeight = 40.0,
                            isCompleted = true,
                            completedAtTimestamp = mainEnd
                        )
                    )
                )
            )
        )

        val payload = HealthConnectSessionMapper.map(session, utc)!!
        assertThat(payload.segments[0].segmentType)
            .isEqualTo(ExerciseSegment.EXERCISE_SEGMENT_TYPE_STRETCHING)
        assertThat(payload.segments[1].segmentType)
            .isEqualTo(ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT)
        // Must pass Health Connect's own segment-compatibility check.
        val record = HealthConnectSessionMapper.toHealthConnectRecord(payload)
        assertThat(record.segments).hasSize(2)
    }
}
