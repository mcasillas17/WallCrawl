package wallcrawl.elopenmike.com.core.backup

import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.EffortTarget
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.RestClass
import wallcrawl.elopenmike.com.core.model.RestTargetSource
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

class WorkoutTemplateTransferCodecTest {

    private val metadata = WorkoutTemplateTransferMetadata(
        createdAtEpochMillis = 1_735_689_600_000L,
        appVersionName = "0.1.0-dev",
        catalogCommit = "abc123"
    )

    private val sampleTemplate = WorkoutTemplate(
        id = "original-id",
        name = "Upper Superset 💪",
        notes = "Alternating push & pull\nLine 2",
        createdAtTimestamp = 1_000L,
        updatedAtTimestamp = 2_000L,
        weightUnit = WeightUnit.KG,
        exercises = listOf(
            PlannedExercise(
                exerciseId = "barbell-bench-press",
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 4,
                    repRange = RepRange(6, 8),
                    targetWeight = 82.5,
                    restSeconds = 120,
                    effortTarget = EffortTarget(1, 2),
                    restClass = RestClass.MODERATE,
                    restTargetSource = RestTargetSource.USER_PREFERENCE
                ),
                notes = "Pause on chest",
                supersetGroupId = "ss-1"
            ),
            PlannedExercise(
                exerciseId = "barbell-row",
                prescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 4,
                    repRange = RepRange(8, 10),
                    targetWeight = 70.0,
                    restSeconds = 120
                ),
                notes = "Control eccentric",
                supersetGroupId = "ss-1"
            )
        )
    )

    @Test
    fun roundTrip_preservesAllFieldsAndAssignsFreshIdAndTimestampsOnRead() {
        val bytes = ByteArrayOutputStream().also { out ->
            WorkoutTemplateTransferCodec.write(sampleTemplate, metadata) { out }
        }.toByteArray()

        val imported = WorkoutTemplateTransferCodec.read(
            input = bytes.inputStream(),
            newTemplateId = { "imported-fresh-id" },
            nowTimestamp = { 9_000_000L }
        )

        assertThat(imported.metadata).isEqualTo(metadata)
        assertThat(imported.template.id).isEqualTo("imported-fresh-id")
        assertThat(imported.template.createdAtTimestamp).isEqualTo(9_000_000L)
        assertThat(imported.template.updatedAtTimestamp).isEqualTo(9_000_000L)
        assertThat(imported.template.name).isEqualTo(sampleTemplate.name)
        assertThat(imported.template.notes).isEqualTo(sampleTemplate.notes)
        assertThat(imported.template.weightUnit).isEqualTo(WeightUnit.KG)
        assertThat(imported.template.exercises).isEqualTo(sampleTemplate.exercises)
    }

    @Test
    fun write_refusesUnconfirmedLegacyLoadsBeforeOpeningDestination() {
        val unconfirmed = WorkoutTemplate(
            id = "legacy",
            name = "Legacy",
            weightUnit = null,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = "barbell-bench-press",
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 3,
                        repRange = RepRange(5, 8),
                        targetWeight = 100.0
                    )
                )
            )
        )
        var opened = false
        val error = assertThrows(WorkoutTemplateTransferException::class.java) {
            WorkoutTemplateTransferCodec.write(unconfirmed, metadata) {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertThat(error.rejection).isEqualTo(TemplateTransferRejection.UNCONFIRMED_UNIT)
        assertThat(opened).isFalse()
    }

    @Test
    fun read_rejectsTamperedChecksumUnsupportedVersionDuplicateFieldsAndTrailingContent() {
        val validJson = ByteArrayOutputStream().also { out ->
            WorkoutTemplateTransferCodec.write(sampleTemplate, metadata) { out }
        }.toString(Charsets.UTF_8.name())

        val tampered = validJson.replace("Pause on chest", "Tampered note!")
        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.read(tampered.byteInputStream())
            }.rejection
        ).isEqualTo(TemplateTransferRejection.CHECKSUM_MISMATCH)

        val futureVersion = validJson.replace("\"formatVersion\":1", "\"formatVersion\":99")
        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.read(futureVersion.byteInputStream())
            }.rejection
        ).isEqualTo(TemplateTransferRejection.UNSUPPORTED_VERSION)

        val trailing = "$validJson {}"
        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.read(trailing.byteInputStream())
            }.rejection
        ).isEqualTo(TemplateTransferRejection.MALFORMED)

        val duplicateField = validJson.replaceFirst("\"name\":", "\"name\":\"dup\",\"name\":")
        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.read(duplicateField.byteInputStream())
            }.rejection
        ).isEqualTo(TemplateTransferRejection.MALFORMED)
    }

    @Test
    fun validateAgainstCatalog_detectsUnknownExerciseAndTypeMismatch() {
        val bench = Exercise(id = "barbell-bench-press", name = "Bench", primaryMuscles = listOf("Chest"), listedEquipment = listOf("Barbell"), type = ExerciseType.WEIGHT_REPS)
        val wrongTypeRow = Exercise(id = "barbell-row", name = "Row", primaryMuscles = listOf("Back"), listedEquipment = listOf("Barbell"), type = ExerciseType.BODYWEIGHT_REPS)
        val rightRow = Exercise(id = "barbell-row", name = "Row", primaryMuscles = listOf("Back"), listedEquipment = listOf("Barbell"), type = ExerciseType.WEIGHT_REPS)

        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.validateAgainstCatalog(sampleTemplate, mapOf(bench.id to bench))
            }.rejection
        ).isEqualTo(TemplateTransferRejection.UNKNOWN_EXERCISE)

        assertThat(
            assertThrows(WorkoutTemplateTransferException::class.java) {
                WorkoutTemplateTransferCodec.validateAgainstCatalog(
                    sampleTemplate,
                    mapOf(bench.id to bench, wrongTypeRow.id to wrongTypeRow)
                )
            }.rejection
        ).isEqualTo(TemplateTransferRejection.EXERCISE_TYPE_MISMATCH)

        WorkoutTemplateTransferCodec.validateAgainstCatalog(
            sampleTemplate,
            mapOf(bench.id to bench, rightRow.id to rightRow)
        )
    }

    @Test
    fun suggestedFileName_producesSafeSlugWithRoutineExtension() {
        assertThat(WorkoutTemplateTransferCodec.suggestedFileName("Upper / Pull #1!"))
            .isEqualTo("upper-pull-1.wallcrawl-routine.json")
        assertThat(WorkoutTemplateTransferCodec.suggestedFileName("!!!"))
            .isEqualTo("routine.wallcrawl-routine.json")
    }
}
