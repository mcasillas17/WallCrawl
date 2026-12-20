package wallcrawl.elopenmike.com.core.backup

import java.io.EOFException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import wallcrawl.elopenmike.com.core.io.BoundedCharacterReader
import wallcrawl.elopenmike.com.core.model.EffortTarget
import wallcrawl.elopenmike.com.core.model.Exercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.RestClass
import wallcrawl.elopenmike.com.core.model.RestTargetSource
import wallcrawl.elopenmike.com.core.model.SupersetGrouping
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

/** Versioned standalone format for exporting and importing a single reusable routine. */
object WorkoutTemplateTransferFormat {
    const val FORMAT_VERSION: Int = 1
    const val CHECKSUM_ALGORITHM: String = "SHA-256"
    const val MIME_TYPE: String = "application/json"
    const val FILE_EXTENSION: String = ".wallcrawl-routine.json"
    const val MAX_CHARACTERS: Long = 512_000L
}

data class WorkoutTemplateTransferMetadata(
    val formatVersion: Int = WorkoutTemplateTransferFormat.FORMAT_VERSION,
    val createdAtEpochMillis: Long,
    val appVersionName: String,
    val catalogCommit: String? = null
)

data class PortableWorkoutTemplate(
    val metadata: WorkoutTemplateTransferMetadata,
    val template: WorkoutTemplate
)

enum class TemplateTransferRejection {
    UNSUPPORTED_VERSION,
    CHECKSUM_MISMATCH,
    TOO_LARGE,
    MALFORMED,
    INVALID_VALUE,
    UNCONFIRMED_UNIT,
    UNKNOWN_EXERCISE,
    EXERCISE_TYPE_MISMATCH
}

class WorkoutTemplateTransferException(
    val rejection: TemplateTransferRejection,
    message: String
) : IllegalArgumentException(message)

/**
 * Reads and writes standalone single-routine JSON documents with full validation and
 * canonical SHA-256 integrity checking.
 *
 * Unlike full-database [LocalDataArchiveCodec], importing a standalone routine adds one new
 * template (with a fresh UUID and local timestamps) to an existing library without wiping
 * user data. Every routine carrying loads must record an explicit [WeightUnit].
 */
object WorkoutTemplateTransferCodec {

    fun write(
        template: WorkoutTemplate,
        metadata: WorkoutTemplateTransferMetadata,
        openOutput: () -> OutputStream
    ) {
        validateMetadata(metadata)
        validateTemplateForTransfer(template)
        val checksum = canonicalChecksum(metadata, template)

        openOutput().use { output ->
            val writer = StrictJsonWriter(OutputStreamWriter(output, Charsets.UTF_8))
            writer.beginObject()
            writer.name(FIELD_METADATA)
            writer.writeMetadata(metadata)
            writer.name(FIELD_TEMPLATE)
            writer.writeTemplate(template)
            writer.name(FIELD_CHECKSUM)
            writer.beginObject()
            writer.name("algorithm").value(WorkoutTemplateTransferFormat.CHECKSUM_ALGORITHM)
            writer.name("value").value(checksum)
            writer.endObject()
            writer.endObject()
            writer.flush()
        }
    }

    fun read(
        input: InputStream,
        newTemplateId: () -> String = { UUID.randomUUID().toString() },
        nowTimestamp: () -> Long = System::currentTimeMillis
    ): PortableWorkoutTemplate {
        val reader = StrictJsonReader(
            BoundedCharacterReader(
                InputStreamReader(input, Charsets.UTF_8),
                WorkoutTemplateTransferFormat.MAX_CHARACTERS
            ) { limit ->
                reject("The routine file exceeds the $limit-character limit.", TemplateTransferRejection.TOO_LARGE)
            }
        )
        var metadata: WorkoutTemplateTransferMetadata? = null
        var template: WorkoutTemplate? = null
        var checksum: String? = null
        val timestamp = nowTimestamp().coerceAtLeast(0L)

        try {
            reader.beginObject()
            val seen = mutableSetOf<String>()
            while (reader.hasNext()) {
                val field = reader.nextName()
                if (!seen.add(field)) reject("The routine file has a duplicate top-level field.")
                when (field) {
                    FIELD_METADATA -> metadata = reader.readMetadata()
                    FIELD_TEMPLATE -> {
                        if (metadata == null) {
                            reject("The routine file must declare '$FIELD_METADATA' first.")
                        }
                        template = reader.readTemplate(newTemplateId(), timestamp)
                    }
                    FIELD_CHECKSUM -> checksum = reader.readChecksum()
                    else -> reject("The routine file has an unsupported top-level field.")
                }
            }
            reader.endObject()
            if (reader.peek() != StrictJsonToken.END_DOCUMENT) {
                reject("The routine file has content after its root object.")
            }
        } catch (error: WorkoutTemplateTransferException) {
            throw error
        } catch (error: IllegalArgumentException) {
            reject(
                error.message ?: "The routine file contains an invalid value.",
                TemplateTransferRejection.INVALID_VALUE
            )
        } catch (error: IllegalStateException) {
            reject("The routine file is not valid JSON.")
        } catch (error: StrictJsonSyntaxException) {
            reject("The routine file is not valid JSON.")
        } catch (error: EOFException) {
            reject("The routine file ended unexpectedly.")
        }

        val readMetadata = metadata ?: reject("The routine file is missing '$FIELD_METADATA'.")
        val readTemplate = template ?: reject("The routine file is missing '$FIELD_TEMPLATE'.")
        val readChecksum = checksum ?: reject("The routine file is missing '$FIELD_CHECKSUM'.")

        validateMetadata(readMetadata)
        validateTemplateForTransfer(readTemplate)

        val expectedChecksum = canonicalChecksum(readMetadata, readTemplate)
        if (!expectedChecksum.equals(readChecksum, ignoreCase = true)) {
            reject(
                "The routine file checksum does not match its contents.",
                TemplateTransferRejection.CHECKSUM_MISMATCH
            )
        }

        return PortableWorkoutTemplate(metadata = readMetadata, template = readTemplate)
    }

    /** Verifies every imported exercise against the local catalog before persistence. */
    fun validateAgainstCatalog(template: WorkoutTemplate, catalogById: Map<String, Exercise>) {
        template.exercises.forEach { planned ->
            val catalogExercise = catalogById[planned.exerciseId]
                ?: reject(
                    "Exercise '${planned.exerciseId}' is not in this build's catalog.",
                    TemplateTransferRejection.UNKNOWN_EXERCISE
                )
            if (catalogExercise.type != planned.prescription.exerciseType) {
                reject(
                    "Exercise '${planned.exerciseId}' type does not match catalog.",
                    TemplateTransferRejection.EXERCISE_TYPE_MISMATCH
                )
            }
        }
    }

    /** Produces a filesystem-safe filename for exporting or sharing [templateName]. */
    fun suggestedFileName(templateName: String): String {
        val slug = templateName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(48)
            .ifBlank { "routine" }
        return "$slug${WorkoutTemplateTransferFormat.FILE_EXTENSION}"
    }

    private fun validateMetadata(metadata: WorkoutTemplateTransferMetadata) {
        if (metadata.formatVersion != WorkoutTemplateTransferFormat.FORMAT_VERSION) {
            reject(
                "Routine format version ${metadata.formatVersion} is not supported.",
                TemplateTransferRejection.UNSUPPORTED_VERSION
            )
        }
        if (metadata.createdAtEpochMillis !in 0L..LocalDataArchiveLimits.MAX_TIMESTAMP_MILLIS) {
            reject("Routine createdAtEpochMillis is out of range.", TemplateTransferRejection.INVALID_VALUE)
        }
        if (metadata.appVersionName.length > LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH) {
            reject("Routine appVersionName exceeds length limit.", TemplateTransferRejection.INVALID_VALUE)
        }
        metadata.catalogCommit?.let { commit ->
            if (commit.length > LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH) {
                reject("Routine catalogCommit exceeds length limit.", TemplateTransferRejection.INVALID_VALUE)
            }
        }
    }

    private fun validateTemplateForTransfer(template: WorkoutTemplate) {
        if (template.requiresUnitConfirmation) {
            reject(
                "A routine that carries loads must confirm its weight unit before transfer.",
                TemplateTransferRejection.UNCONFIRMED_UNIT
            )
        }
        template.exercises.forEach { exercise ->
            if (exercise.prescription.purpose.isWorkoutPhase) {
                reject(
                    "Templates cannot carry generated workout phases.",
                    TemplateTransferRejection.INVALID_VALUE
                )
            }
            if (exercise.prescription.holdSeconds != null) {
                reject(
                    "Templates cannot store per-repetition holds.",
                    TemplateTransferRejection.INVALID_VALUE
                )
            }
        }
    }

    private fun canonicalChecksum(
        metadata: WorkoutTemplateTransferMetadata,
        template: WorkoutTemplate
    ): String {
        val digest = MessageDigest.getInstance(WorkoutTemplateTransferFormat.CHECKSUM_ALGORITHM)
        val sink = CountingSink()
        val writer = StrictJsonWriter(OutputStreamWriter(DigestOutputStream(sink, digest), Charsets.UTF_8))
        writer.beginObject()
        writer.name(FIELD_METADATA)
        writer.writeMetadata(metadata)
        writer.name(FIELD_TEMPLATE)
        writer.writeTemplate(template)
        writer.endObject()
        writer.flush()
        if (sink.bytesWritten > MAX_CANONICAL_BYTES) {
            reject(
                "The routine file exceeds the ${WorkoutTemplateTransferFormat.MAX_CHARACTERS}-character limit.",
                TemplateTransferRejection.TOO_LARGE
            )
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun StrictJsonWriter.writeMetadata(metadata: WorkoutTemplateTransferMetadata) {
        beginObject()
        name("formatVersion").value(metadata.formatVersion.toLong())
        name("createdAtEpochMillis").value(metadata.createdAtEpochMillis)
        name("appVersionName").value(metadata.appVersionName)
        metadata.catalogCommit?.let { name("catalogCommit").value(it) }
        endObject()
    }

    private fun StrictJsonWriter.writeTemplate(template: WorkoutTemplate) {
        beginObject()
        name("name").value(template.name)
        name("notes").value(template.notes)
        template.weightUnit?.let { name("weightUnit").value(it.name) }
        name("exercises")
        beginArray()
        template.exercises.forEach { exercise ->
            beginObject()
            name("exerciseId").value(exercise.exerciseId)
            name("notes").value(exercise.notes)
            exercise.supersetGroupId?.let { name("supersetGroupId").value(it) }
            name("prescription")
            writePrescription(exercise.prescription)
            endObject()
        }
        endArray()
        endObject()
    }

    private fun StrictJsonWriter.writePrescription(prescription: ExercisePrescription) {
        beginObject()
        name("exerciseType").value(prescription.exerciseType.name)
        name("targetSets").value(prescription.targetSets.toLong())
        prescription.repRange?.let { range ->
            name("targetRepMin").value(range.min.toLong())
            name("targetRepMax").value(range.max.toLong())
        }
        prescription.targetWeight?.let { name("targetWeight").value(it) }
        prescription.targetAssistanceWeight?.let { name("targetAssistanceWeight").value(it) }
        prescription.targetDurationSeconds?.let { name("targetDurationSeconds").value(it.toLong()) }
        prescription.targetDistanceMeters?.let { name("targetDistanceMeters").value(it) }
        name("restSeconds").value(prescription.restSeconds.toLong())
        prescription.effortTarget?.let { effort ->
            name("effortMinRir").value(effort.minRir.toLong())
            name("effortMaxRir").value(effort.maxRir.toLong())
        }
        prescription.restClass?.let { name("restClass").value(it.name) }
        prescription.restTargetSource?.let { name("restTargetSource").value(it.name) }
        name("purpose").value(prescription.purpose.name)
        endObject()
    }

    private fun StrictJsonReader.readMetadata(): WorkoutTemplateTransferMetadata {
        var version: Int? = null
        var createdAt: Long? = null
        var appVersionName: String? = null
        var catalogCommit: String? = null
        readObject("routine metadata") { field ->
            when (field) {
                "formatVersion" -> {
                    version = nextBoundedInt("formatVersion", 0, 1_000_000)
                    if (version != WorkoutTemplateTransferFormat.FORMAT_VERSION) {
                        reject(
                            "Routine format version $version is not supported.",
                            TemplateTransferRejection.UNSUPPORTED_VERSION
                        )
                    }
                }
                "createdAtEpochMillis" ->
                    createdAt = nextBoundedLong("createdAtEpochMillis", 0L, LocalDataArchiveLimits.MAX_TIMESTAMP_MILLIS)
                "appVersionName" ->
                    appVersionName = nextBoundedString("appVersionName", LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH)
                "catalogCommit" ->
                    catalogCommit = nextBoundedString("catalogCommit", LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH)
                else -> reject("The routine metadata has an unsupported field.")
            }
        }
        return WorkoutTemplateTransferMetadata(
            formatVersion = version ?: reject("The routine metadata is missing 'formatVersion'."),
            createdAtEpochMillis = createdAt ?: reject("The routine metadata is missing 'createdAtEpochMillis'."),
            appVersionName = appVersionName ?: reject("The routine metadata is missing 'appVersionName'."),
            catalogCommit = catalogCommit
        )
    }

    private fun StrictJsonReader.readTemplate(newId: String, timestamp: Long): WorkoutTemplate {
        var name: String? = null
        var notes: String? = null
        var weightUnit: WeightUnit? = null
        var exercises: List<PlannedExercise>? = null

        readObject("template") { field ->
            when (field) {
                "name" -> name = nextBoundedString("template.name", WorkoutTemplate.MAX_NAME_LENGTH)
                "notes" -> notes = nextBoundedString("template.notes", WorkoutTemplate.MAX_NOTES_LENGTH)
                "weightUnit" -> weightUnit = nextEnum<WeightUnit>("template.weightUnit")
                "exercises" -> exercises = readArray("template.exercises", WorkoutTemplate.MAX_EXERCISES) {
                    readPlannedExercise()
                }
                else -> reject("The routine template has an unsupported field.")
            }
        }

        return WorkoutTemplate(
            id = newId,
            name = name ?: reject("The routine template is missing 'name'."),
            notes = notes ?: reject("The routine template is missing 'notes'."),
            createdAtTimestamp = timestamp,
            updatedAtTimestamp = timestamp,
            exercises = exercises ?: reject("The routine template is missing 'exercises'."),
            weightUnit = weightUnit
        )
    }

    private fun StrictJsonReader.readPlannedExercise(): PlannedExercise {
        var exerciseId: String? = null
        var notes: String? = null
        var supersetGroupId: String? = null
        var prescription: ExercisePrescription? = null

        readObject("template exercise") { field ->
            when (field) {
                "exerciseId" -> exerciseId = nextBoundedString("exerciseId", LocalDataArchiveLimits.MAX_ID_LENGTH)
                "notes" -> notes = nextBoundedString("notes", WorkoutTemplate.MAX_EXERCISE_NOTES_LENGTH)
                "supersetGroupId" ->
                    supersetGroupId = nextBoundedString("supersetGroupId", SupersetGrouping.MAX_GROUP_ID_LENGTH)
                "prescription" -> prescription = readPrescription()
                else -> reject("A routine exercise has an unsupported field.")
            }
        }

        return PlannedExercise(
            exerciseId = exerciseId ?: reject("A routine exercise is missing 'exerciseId'."),
            prescription = prescription ?: reject("A routine exercise is missing 'prescription'."),
            notes = notes ?: reject("A routine exercise is missing 'notes'."),
            supersetGroupId = supersetGroupId
        )
    }

    private fun StrictJsonReader.readPrescription(): ExercisePrescription {
        var exerciseType: ExerciseType? = null
        var targetSets: Int? = null
        var repMin: Int? = null
        var repMax: Int? = null
        var targetWeight: Double? = null
        var targetAssistanceWeight: Double? = null
        var targetDurationSeconds: Int? = null
        var targetDistanceMeters: Double? = null
        var restSeconds: Int? = null
        var effortMinRir: Int? = null
        var effortMaxRir: Int? = null
        var restClass: RestClass? = null
        var restTargetSource: RestTargetSource? = null
        var purpose: PrescriptionPurpose? = null

        readObject("prescription") { field ->
            when (field) {
                "exerciseType" -> exerciseType = nextEnum<ExerciseType>("prescription.exerciseType")
                "targetSets" -> targetSets = nextBoundedInt(
                    "prescription.targetSets",
                    ExercisePrescription.MIN_TARGET_SETS,
                    ExercisePrescription.MAX_TARGET_SETS
                )
                "targetRepMin" -> repMin = nextBoundedInt("prescription.targetRepMin", 1, ExercisePrescription.MAX_TARGET_REPS)
                "targetRepMax" -> repMax = nextBoundedInt("prescription.targetRepMax", 1, ExercisePrescription.MAX_TARGET_REPS)
                "targetWeight" -> targetWeight = nextBoundedDouble("prescription.targetWeight", 0.0, ExercisePrescription.MAX_WEIGHT)
                "targetAssistanceWeight" -> targetAssistanceWeight = nextBoundedDouble(
                    "prescription.targetAssistanceWeight",
                    0.0,
                    ExercisePrescription.MAX_WEIGHT
                )
                "targetDurationSeconds" -> targetDurationSeconds = nextBoundedInt(
                    "prescription.targetDurationSeconds",
                    ExercisePrescription.MIN_DURATION_SECONDS,
                    ExercisePrescription.MAX_DURATION_SECONDS
                )
                "targetDistanceMeters" -> targetDistanceMeters = nextBoundedDouble(
                    "prescription.targetDistanceMeters",
                    ExercisePrescription.MIN_DISTANCE_METERS,
                    ExercisePrescription.MAX_DISTANCE_METERS
                )
                "restSeconds" -> restSeconds = nextBoundedInt(
                    "prescription.restSeconds",
                    ExercisePrescription.MIN_REST_SECONDS,
                    ExercisePrescription.MAX_REST_SECONDS
                )
                "effortMinRir" -> effortMinRir = nextBoundedInt("prescription.effortMinRir", EffortTarget.MIN_RIR, EffortTarget.MAX_RIR)
                "effortMaxRir" -> effortMaxRir = nextBoundedInt("prescription.effortMaxRir", EffortTarget.MIN_RIR, EffortTarget.MAX_RIR)
                "restClass" -> restClass = nextEnum<RestClass>("prescription.restClass")
                "restTargetSource" -> restTargetSource = nextEnum<RestTargetSource>("prescription.restTargetSource")
                "purpose" -> purpose = nextEnum<PrescriptionPurpose>("prescription.purpose")
                else -> reject("A routine prescription has an unsupported field.")
            }
        }

        if ((repMin == null) != (repMax == null)) {
            reject("A routine repetition range must specify both bounds.", TemplateTransferRejection.INVALID_VALUE)
        }
        if ((effortMinRir == null) != (effortMaxRir == null)) {
            reject("A routine effort target must specify both bounds.", TemplateTransferRejection.INVALID_VALUE)
        }

        return ExercisePrescription(
            exerciseType = exerciseType ?: reject("A routine prescription is missing 'exerciseType'."),
            targetSets = targetSets ?: reject("A routine prescription is missing 'targetSets'."),
            repRange = repMin?.let { RepRange(it, requireNotNull(repMax)) },
            targetWeight = targetWeight,
            targetAssistanceWeight = targetAssistanceWeight,
            targetDurationSeconds = targetDurationSeconds,
            targetDistanceMeters = targetDistanceMeters,
            restSeconds = restSeconds ?: reject("A routine prescription is missing 'restSeconds'."),
            effortTarget = effortMinRir?.let { EffortTarget(it, requireNotNull(effortMaxRir)) },
            restClass = restClass,
            restTargetSource = restTargetSource,
            purpose = purpose ?: PrescriptionPurpose.ORDINARY
        )
    }

    private fun StrictJsonReader.readChecksum(): String {
        var algorithm: String? = null
        var value: String? = null
        readObject("checksum") { field ->
            when (field) {
                "algorithm" -> algorithm = nextBoundedString("checksum.algorithm", LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH)
                "value" -> value = nextBoundedString("checksum.value", LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH)
                else -> reject("The routine checksum has an unsupported field.")
            }
        }
        if (algorithm != WorkoutTemplateTransferFormat.CHECKSUM_ALGORITHM) {
            reject("The routine checksum algorithm is not ${WorkoutTemplateTransferFormat.CHECKSUM_ALGORITHM}.")
        }
        return value ?: reject("The routine checksum is missing its value.")
    }

    private inline fun StrictJsonReader.readObject(label: String, readField: (String) -> Unit) {
        beginObject()
        val seen = mutableSetOf<String>()
        while (hasNext()) {
            val field = nextName()
            if (!seen.add(field)) reject("The $label has a duplicate field.")
            readField(field)
        }
        endObject()
    }

    private inline fun <T> StrictJsonReader.readArray(label: String, maxItems: Int, readItem: () -> T): List<T> {
        beginArray()
        val result = mutableListOf<T>()
        while (hasNext()) {
            if (result.size >= maxItems) {
                reject("$label exceeds $maxItems entries.", TemplateTransferRejection.TOO_LARGE)
            }
            result += readItem()
        }
        endArray()
        return result
    }

    private fun StrictJsonReader.nextBoundedString(label: String, maxLength: Int): String {
        if (peek() != StrictJsonToken.STRING) reject("$label must be a string.")
        val value = nextString()
        if (value.length > maxLength) {
            reject("$label exceeds $maxLength characters.", TemplateTransferRejection.INVALID_VALUE)
        }
        return value
    }

    private fun StrictJsonReader.nextBoundedInt(label: String, min: Int, max: Int): Int {
        val value = nextBoundedLong(label, min.toLong(), max.toLong())
        return value.toInt()
    }

    private fun StrictJsonReader.nextBoundedLong(label: String, min: Long, max: Long): Long {
        if (peek() != StrictJsonToken.NUMBER) reject("$label must be a number.")
        val value = try {
            nextLong()
        } catch (error: NumberFormatException) {
            reject("$label must be a whole number.", TemplateTransferRejection.INVALID_VALUE)
        }
        if (value < min || value > max) {
            reject("$label is out of range.", TemplateTransferRejection.INVALID_VALUE)
        }
        return value
    }

    private fun StrictJsonReader.nextBoundedDouble(label: String, min: Double, max: Double): Double {
        if (peek() != StrictJsonToken.NUMBER) reject("$label must be a number.")
        val value = try {
            nextDouble()
        } catch (error: NumberFormatException) {
            reject("$label must be a finite number.", TemplateTransferRejection.INVALID_VALUE)
        }
        if (!value.isFinite() || value < min || value > max) {
            reject("$label is out of range.", TemplateTransferRejection.INVALID_VALUE)
        }
        return value
    }

    private inline fun <reified T : Enum<T>> StrictJsonReader.nextEnum(label: String): T {
        val raw = nextBoundedString(label, LocalDataArchiveLimits.MAX_SHORT_TEXT_LENGTH)
        return enumValues<T>().firstOrNull { it.name == raw }
            ?: reject("$label is not a supported value.", TemplateTransferRejection.INVALID_VALUE)
    }

    private fun reject(
        message: String,
        rejection: TemplateTransferRejection = TemplateTransferRejection.MALFORMED
    ): Nothing = throw WorkoutTemplateTransferException(rejection, message)

    private class CountingSink : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            bytesWritten += 1L
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            bytesWritten += len.toLong()
        }
    }

    private const val FIELD_METADATA = "wallcrawlTemplate"
    private const val FIELD_TEMPLATE = "template"
    private const val FIELD_CHECKSUM = "checksum"
    private const val MAX_CANONICAL_BYTES: Long = WorkoutTemplateTransferFormat.MAX_CHARACTERS - 128L
}
