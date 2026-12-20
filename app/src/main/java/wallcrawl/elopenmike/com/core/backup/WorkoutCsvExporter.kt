package wallcrawl.elopenmike.com.core.backup

import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.time.Instant
import wallcrawl.elopenmike.com.core.model.SessionStatus
import wallcrawl.elopenmike.com.core.model.SupersetGrouping
import wallcrawl.elopenmike.com.core.model.WorkoutExercise
import wallcrawl.elopenmike.com.core.model.WorkoutSession
import wallcrawl.elopenmike.com.core.model.WorkoutSet

/** Summary returned once a CSV workout-log export has been flushed and closed. */
data class CsvExportResult(
    val sessionCount: Int,
    val rowCount: Int
)

/**
 * Offline RFC 4180 UTF-8 CSV exporter for completed workout logs.
 *
 * Each row represents one set belonging to a [SessionStatus.COMPLETED] workout session,
 * preserving every session's recorded weight unit without conversion, ISO-8601 UTC timestamps,
 * locale-neutral numeric formatting, superset labels, and workout/exercise notes.
 *
 * Free-text cells beginning with spreadsheet formula characters (`=`, `+`, `-`, `@`, tab, CR)
 * are prefixed with a single apostrophe to prevent formula execution in external spreadsheet
 * tools. Numeric and enum cells are never altered.
 */
object WorkoutCsvExporter {
    const val MIME_TYPE: String = "text/csv"
    const val FILE_EXTENSION: String = ".csv"

    val HEADERS: List<String> = listOf(
        "session_id",
        "workout_name",
        "started_at_utc",
        "completed_at_utc",
        "duration_minutes",
        "origin",
        "weight_unit",
        "session_notes",
        "exercise_order",
        "exercise_id",
        "exercise_name",
        "exercise_type",
        "purpose",
        "superset_group",
        "exercise_notes",
        "set_number",
        "set_type",
        "set_status",
        "target_reps",
        "completed_reps",
        "target_weight",
        "completed_weight",
        "target_assistance_weight",
        "completed_assistance_weight",
        "target_duration_seconds",
        "completed_duration_seconds",
        "target_distance_meters",
        "completed_distance_meters",
        "rpe",
        "rir",
        "felt_manageable",
        "stop_reason",
        "set_completed_at_utc",
        "set_stopped_at_utc"
    )

    fun write(
        sessions: List<WorkoutSession>,
        openOutput: () -> OutputStream,
        exerciseNameResolver: (String) -> String = { it }
    ): CsvExportResult {
        val completed = sessions
            .filter { it.status == SessionStatus.COMPLETED }
            .sortedWith(
                compareBy<WorkoutSession> { it.completedAtTimestamp ?: Long.MAX_VALUE }
                    .thenBy { it.startedAtTimestamp }
                    .thenBy { it.id }
            )

        var rowCount = 0
        openOutput().use { output ->
            val writer = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8))
            writer.writeRow(HEADERS)
            completed.forEach { session ->
                val orderedExercises = session.exercises.sortedWith(
                    compareBy<WorkoutExercise> { it.orderIndex }.thenBy { it.id }
                )
                val labels = SupersetGrouping.labelsFor(orderedExercises.map { it.supersetGroupId })
                orderedExercises.forEachIndexed { index, exercise ->
                    val supersetTag = labels[index]?.shortTag.orEmpty()
                    val exerciseName = exerciseNameResolver(exercise.exerciseId)
                    val orderedSets = exercise.sets.sortedWith(
                        compareBy<WorkoutSet> { it.setNumber }.thenBy { it.id }
                    )
                    orderedSets.forEach { set ->
                        writer.writeRow(
                            buildRow(
                                session = session,
                                exercise = exercise,
                                exerciseOrder = index + 1,
                                exerciseName = exerciseName,
                                supersetTag = supersetTag,
                                set = set
                            )
                        )
                        rowCount += 1
                    }
                }
            }
            writer.flush()
        }

        return CsvExportResult(sessionCount = completed.size, rowCount = rowCount)
    }

    private fun buildRow(
        session: WorkoutSession,
        exercise: WorkoutExercise,
        exerciseOrder: Int,
        exerciseName: String,
        supersetTag: String,
        set: WorkoutSet
    ): List<String> {
        val setStatus = when {
            set.isCompleted -> "COMPLETED"
            set.stopReason != null -> "STOPPED"
            else -> "UNLOGGED"
        }
        return listOf(
            escapeCell(session.id, neutralizeFormula = false),
            escapeCell(session.name, neutralizeFormula = true),
            escapeCell(formatTimestamp(session.startedAtTimestamp), neutralizeFormula = false),
            escapeCell(formatTimestamp(session.completedAtTimestamp), neutralizeFormula = false),
            session.actualDurationMinutes.toString(),
            session.origin.name,
            session.weightUnit.name,
            escapeCell(session.notes, neutralizeFormula = true),
            exerciseOrder.toString(),
            escapeCell(exercise.exerciseId, neutralizeFormula = false),
            escapeCell(exerciseName, neutralizeFormula = true),
            exercise.prescription.exerciseType.name,
            exercise.prescription.purpose.name,
            escapeCell(supersetTag, neutralizeFormula = true),
            escapeCell(exercise.notes, neutralizeFormula = true),
            set.setNumber.toString(),
            set.type.name,
            setStatus,
            set.targetReps?.toString().orEmpty(),
            set.completedReps?.toString().orEmpty(),
            formatDecimal(set.targetWeight),
            formatDecimal(set.completedWeight),
            formatDecimal(set.targetAssistanceWeight),
            formatDecimal(set.completedAssistanceWeight),
            set.targetDurationSeconds?.toString().orEmpty(),
            set.completedDurationSeconds?.toString().orEmpty(),
            formatDecimal(set.targetDistanceMeters),
            formatDecimal(set.completedDistanceMeters),
            set.rpe?.let { formatDecimal(it.toDouble()) }.orEmpty(),
            set.rir?.toString().orEmpty(),
            set.feltManageable?.toString().orEmpty(),
            set.stopReason?.name.orEmpty(),
            escapeCell(formatTimestamp(set.completedAtTimestamp), neutralizeFormula = false),
            escapeCell(formatTimestamp(set.stoppedAtTimestamp), neutralizeFormula = false)
        )
    }

    private fun BufferedWriter.writeRow(cells: List<String>) {
        write(cells.joinToString(","))
        write("\r\n")
    }

    internal fun escapeCell(raw: String, neutralizeFormula: Boolean): String {
        val safe = if (neutralizeFormula && raw.isNotEmpty() && raw[0] in FORMULA_PREFIX_CHARS) {
            "'$raw"
        } else {
            raw
        }
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    private fun formatTimestamp(epochMillis: Long?): String =
        epochMillis?.takeIf { it >= 0L }?.let { Instant.ofEpochMilli(it).toString() }.orEmpty()

    private fun formatDecimal(value: Double?): String {
        if (value == null || !value.isFinite()) return ""
        val normalized = BigDecimal.valueOf(value).stripTrailingZeros()
        return if (normalized.compareTo(BigDecimal.ZERO) == 0) "0" else normalized.toPlainString()
    }

    private val FORMULA_PREFIX_CHARS = setOf('=', '+', '-', '@', '\t', '\r')
}
