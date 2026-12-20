package wallcrawl.elopenmike.com.core.backup

import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SetStopReason
import wallcrawl.elopenmike.com.core.model.SetType
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutOrigin
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

class WorkoutCsvExporterTest {

    @Test
    fun write_exportsCompletedSessionsChronologicallyWithUnitsSupersetsNotesAndInjectionProtection() {
        val active = WorkoutSession(
            id = "active-1",
            name = "In Progress",
            startedAtTimestamp = 1_700_000_000_000L,
            status = SessionStatus.IN_PROGRESS
        )
        val completedKg = WorkoutSession(
            id = "session-kg",
            name = "=SUM(A1:A2), \"Power\"",
            startedAtTimestamp = 1_700_000_000_000L,
            completedAtTimestamp = 1_700_003_600_000L,
            actualDurationMinutes = 60,
            weightUnit = WeightUnit.KG,
            status = SessionStatus.COMPLETED,
            origin = WorkoutOrigin.CUSTOM_TEMPLATE,
            notes = "+Slept well\nReady to lift",
            exercises = listOf(
                WorkoutExercise(
                    id = "ex-1",
                    sessionId = "session-kg",
                    exerciseId = "barbell-bench-press",
                    orderIndex = 0,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 2,
                        repRange = RepRange(6, 8),
                        targetWeight = 80.0
                    ),
                    notes = "-Pause 1s",
                    supersetGroupId = "ss-1",
                    sets = listOf(
                        WorkoutSet(
                            id = "s-1",
                            workoutExerciseId = "ex-1",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            targetReps = 8,
                            completedReps = 8,
                            targetWeight = 80.0,
                            completedWeight = 82.5,
                            isCompleted = true,
                            rpe = 8.5f,
                            rir = 2,
                            feltManageable = true,
                            completedAtTimestamp = 1_700_001_000_000L,
                            type = SetType.NORMAL
                        ),
                        WorkoutSet(
                            id = "s-2",
                            workoutExerciseId = "ex-1",
                            setNumber = 2,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            targetReps = 8,
                            targetWeight = 80.0,
                            isCompleted = false,
                            stopReason = SetStopReason.TIME_CONSTRAINT,
                            stoppedAtTimestamp = 1_700_002_000_000L,
                            type = SetType.NORMAL
                        )
                    )
                ),
                WorkoutExercise(
                    id = "ex-2",
                    sessionId = "session-kg",
                    exerciseId = "barbell-row",
                    orderIndex = 1,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 1,
                        repRange = RepRange(8, 10),
                        targetWeight = 60.0
                    ),
                    supersetGroupId = "ss-1",
                    sets = listOf(
                        WorkoutSet(
                            id = "s-3",
                            workoutExerciseId = "ex-2",
                            setNumber = 1,
                            exerciseType = ExerciseType.WEIGHT_REPS,
                            targetReps = 10,
                            completedReps = 10,
                            targetWeight = 60.0,
                            completedWeight = 60.0,
                            isCompleted = true,
                            completedAtTimestamp = 1_700_001_200_000L,
                            type = SetType.NORMAL
                        )
                    )
                )
            )
        )

        val out = ByteArrayOutputStream()
        val result = WorkoutCsvExporter.write(
            sessions = listOf(active, completedKg),
            openOutput = { out },
            exerciseNameResolver = { id ->
                when (id) {
                    "barbell-bench-press" -> "Press de banca"
                    "barbell-row" -> "Remo con barra"
                    else -> id
                }
            }
        )

        assertThat(result).isEqualTo(CsvExportResult(sessionCount = 1, rowCount = 3))
        val csv = out.toString(Charsets.UTF_8.name())
        val lines = csv.split("\r\n").filter { it.isNotEmpty() }
        assertThat(lines.first()).isEqualTo(WorkoutCsvExporter.HEADERS.joinToString(","))
        assertThat(csv).contains("\"'=SUM(A1:A2), \"\"Power\"\"\"")
        assertThat(csv).contains("\"'+Slept well\nReady to lift\"")
        assertThat(csv).contains("'-Pause 1s")
        assertThat(csv).contains(",KG,")
        assertThat(csv).contains(",Press de banca,WEIGHT_REPS,ORDINARY,A1,")
        assertThat(csv).contains(",Remo con barra,WEIGHT_REPS,ORDINARY,A2,")
        assertThat(csv).contains(",COMPLETED,8,8,80,82.5,")
        assertThat(csv).contains(",STOPPED,8,,80,,,,,")
        assertThat(csv).contains(",TIME_CONSTRAINT,")
        assertThat(csv).doesNotContain("active-1")
    }

    @Test
    fun write_withNoCompletedSessionsWritesHeaderOnly() {
        val out = ByteArrayOutputStream()
        val result = WorkoutCsvExporter.write(emptyList(), { out })

        assertThat(result).isEqualTo(CsvExportResult(sessionCount = 0, rowCount = 0))
        assertThat(out.toString(Charsets.UTF_8.name()))
            .isEqualTo(WorkoutCsvExporter.HEADERS.joinToString(",") + "\r\n")
    }
}
