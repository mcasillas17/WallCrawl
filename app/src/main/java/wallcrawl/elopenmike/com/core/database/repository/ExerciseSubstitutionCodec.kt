package wallcrawl.elopenmike.com.core.database.repository

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import wallcrawl.elopenmike.com.core.model.EffortTarget
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseSubstitutionProvenance
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.RestClass
import wallcrawl.elopenmike.com.core.model.RestTargetSource

/**
 * Strict, canonical, bounded JSON encoding for [ExerciseSubstitutionProvenance] persisted
 * on `workout_exercises.substitutionJson`.
 *
 * Unknown fields, unknown format versions, malformed numbers, and invalid prescriptions are
 * rejected rather than silently defaulted or dropped.
 */
object ExerciseSubstitutionCodec {
    const val FORMAT_VERSION: Int = 1
    private const val MAX_ENCODED_LENGTH: Int = 32_768

    private val ROOT_KEYS = setOf(
        "formatVersion",
        "plannedExerciseId",
        "plannedPrescription",
        "policyVersion",
        "reasonCodes",
        "replacedWorkoutExerciseId",
        "substitutedAtTimestamp"
    )

    private val PRESCRIPTION_KEYS = setOf(
        "exerciseType",
        "targetSets",
        "targetRepMin",
        "targetRepMax",
        "targetWeight",
        "targetAssistanceWeight",
        "targetDurationSeconds",
        "targetDistanceMeters",
        "restSeconds",
        "effortMinRir",
        "effortMaxRir",
        "restClass",
        "restTargetSource",
        "purpose",
        "holdSeconds"
    )

    fun encode(value: ExerciseSubstitutionProvenance): String {
        val sb = StringBuilder(256)
        sb.append('{')
        sb.append("\"formatVersion\":").append(FORMAT_VERSION)
        sb.append(",\"plannedExerciseId\":").append(quote(value.plannedExerciseId))
        sb.append(",\"plannedPrescription\":")
        appendPrescription(sb, value.plannedPrescription)
        sb.append(",\"policyVersion\":").append(quote(value.policyVersion))
        sb.append(",\"reasonCodes\":[")
        value.reasonCodes.forEachIndexed { index, code ->
            if (index > 0) sb.append(',')
            sb.append(quote(code))
        }
        sb.append(']')
        value.replacedWorkoutExerciseId?.let { id ->
            sb.append(",\"replacedWorkoutExerciseId\":").append(quote(id))
        }
        sb.append(",\"substitutedAtTimestamp\":").append(value.substitutedAtTimestamp)
        sb.append('}')
        val encoded = sb.toString()
        require(encoded.length <= MAX_ENCODED_LENGTH) {
            "Encoded exercise substitution exceeds maximum storage length."
        }
        return encoded
    }

    fun decode(raw: String): ExerciseSubstitutionProvenance {
        require(raw.isNotBlank() && raw.length <= MAX_ENCODED_LENGTH) {
            "Encoded exercise substitution must be non-blank and bounded."
        }
        val root = parseExactObject(raw)
        val keys = root.keys().asSequence().toSet()
        require(keys.all { it in ROOT_KEYS }) {
            "Encoded exercise substitution contains unsupported fields."
        }
        val version = root.requireExactInt("formatVersion")
        require(version == FORMAT_VERSION) {
            "Unsupported exercise substitution formatVersion: $version."
        }
        val plannedExerciseId = root.requireExactString("plannedExerciseId")
        val plannedPrescriptionObj = root.requireExactObject("plannedPrescription")
        val plannedPrescription = decodePrescription(plannedPrescriptionObj)
        val policyVersion = root.requireExactString("policyVersion")
        val reasonsArray = root.requireExactArray("reasonCodes")
        require(reasonsArray.length() <= ExerciseSubstitutionProvenance.MAX_REASON_CODES) {
            "Encoded exercise substitution reasonCodes exceeds bound."
        }
        val reasonCodes = (0 until reasonsArray.length()).map { index ->
            val element = reasonsArray.get(index)
            require(element is String) { "Substitution reason code must be a string." }
            element
        }
        val replacedId = if (root.has("replacedWorkoutExerciseId")) {
            root.requireExactString("replacedWorkoutExerciseId")
        } else {
            null
        }
        val substitutedAt = root.requireExactLong("substitutedAtTimestamp")
        return ExerciseSubstitutionProvenance(
            plannedExerciseId = plannedExerciseId,
            plannedPrescription = plannedPrescription,
            policyVersion = policyVersion,
            reasonCodes = reasonCodes,
            replacedWorkoutExerciseId = replacedId,
            substitutedAtTimestamp = substitutedAt
        )
    }

    private fun appendPrescription(sb: StringBuilder, p: ExercisePrescription) {
        sb.append('{')
        sb.append("\"exerciseType\":").append(quote(p.exerciseType.name))
        sb.append(",\"targetSets\":").append(p.targetSets)
        p.repRange?.let { range ->
            sb.append(",\"targetRepMin\":").append(range.min)
            sb.append(",\"targetRepMax\":").append(range.max)
        }
        p.targetWeight?.let { sb.append(",\"targetWeight\":").append(formatFiniteDouble(it)) }
        p.targetAssistanceWeight?.let { sb.append(",\"targetAssistanceWeight\":").append(formatFiniteDouble(it)) }
        p.targetDurationSeconds?.let { sb.append(",\"targetDurationSeconds\":").append(it) }
        p.targetDistanceMeters?.let { sb.append(",\"targetDistanceMeters\":").append(formatFiniteDouble(it)) }
        sb.append(",\"restSeconds\":").append(p.restSeconds)
        p.effortTarget?.let { effort ->
            sb.append(",\"effortMinRir\":").append(effort.minRir)
            sb.append(",\"effortMaxRir\":").append(effort.maxRir)
        }
        p.restClass?.let { sb.append(",\"restClass\":").append(quote(it.name)) }
        p.restTargetSource?.let { sb.append(",\"restTargetSource\":").append(quote(it.name)) }
        sb.append(",\"purpose\":").append(quote(p.purpose.name))
        p.holdSeconds?.let { sb.append(",\"holdSeconds\":").append(it) }
        sb.append('}')
    }

    private fun decodePrescription(obj: JSONObject): ExercisePrescription {
        val keys = obj.keys().asSequence().toSet()
        require(keys.all { it in PRESCRIPTION_KEYS }) {
            "Encoded substitution prescription contains unsupported fields."
        }
        val typeName = obj.requireExactString("exerciseType")
        val exerciseType = ExerciseType.entries.firstOrNull { it.name == typeName }
            ?: throw IllegalArgumentException("Unknown substitution prescription exerciseType.")
        val targetSets = obj.requireExactInt("targetSets")
        val hasRepMin = obj.has("targetRepMin")
        val hasRepMax = obj.has("targetRepMax")
        require(hasRepMin == hasRepMax) {
            "Substitution prescription must include both rep bounds together."
        }
        val repRange = if (hasRepMin) {
            RepRange(obj.requireExactInt("targetRepMin"), obj.requireExactInt("targetRepMax"))
        } else {
            null
        }
        val targetWeight = obj.optionalExactDouble("targetWeight")
        val targetAssistanceWeight = obj.optionalExactDouble("targetAssistanceWeight")
        val targetDurationSeconds = obj.optionalExactInt("targetDurationSeconds")
        val targetDistanceMeters = obj.optionalExactDouble("targetDistanceMeters")
        val restSeconds = obj.requireExactInt("restSeconds")
        val hasEffortMin = obj.has("effortMinRir")
        val hasEffortMax = obj.has("effortMaxRir")
        require(hasEffortMin == hasEffortMax) {
            "Substitution prescription must include both effort bounds together."
        }
        val effortTarget = if (hasEffortMin) {
            EffortTarget(obj.requireExactInt("effortMinRir"), obj.requireExactInt("effortMaxRir"))
        } else {
            null
        }
        val restClass = if (obj.has("restClass")) {
            val name = obj.requireExactString("restClass")
            RestClass.entries.firstOrNull { it.name == name }
                ?: throw IllegalArgumentException("Unknown substitution restClass.")
        } else {
            null
        }
        val restTargetSource = if (obj.has("restTargetSource")) {
            val name = obj.requireExactString("restTargetSource")
            RestTargetSource.entries.firstOrNull { it.name == name }
                ?: throw IllegalArgumentException("Unknown substitution restTargetSource.")
        } else {
            null
        }
        val purposeName = obj.requireExactString("purpose")
        val purpose = PrescriptionPurpose.entries.firstOrNull { it.name == purposeName }
            ?: throw IllegalArgumentException("Unknown substitution purpose.")
        val holdSeconds = obj.optionalExactInt("holdSeconds")
        return ExercisePrescription(
            exerciseType = exerciseType,
            targetSets = targetSets,
            repRange = repRange,
            targetWeight = targetWeight,
            targetAssistanceWeight = targetAssistanceWeight,
            targetDurationSeconds = targetDurationSeconds,
            targetDistanceMeters = targetDistanceMeters,
            restSeconds = restSeconds,
            effortTarget = effortTarget,
            restClass = restClass,
            restTargetSource = restTargetSource,
            purpose = purpose,
            holdSeconds = holdSeconds
        )
    }

    private fun parseExactObject(raw: String): JSONObject {
        val trimmed = raw.trim()
        require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
            "Encoded exercise substitution must be a JSON object."
        }
        return try {
            val tokener = JSONTokener(trimmed)
            val parsed = tokener.nextValue()
            require(parsed is JSONObject && !tokener.more()) {
                "Encoded exercise substitution must contain a single JSON object."
            }
            parsed
        } catch (error: JSONException) {
            throw IllegalArgumentException("Malformed exercise substitution JSON.", error)
        }
    }

    private fun JSONObject.requireExactString(key: String): String {
        require(has(key)) { "Missing required string field '$key'." }
        val value = get(key)
        require(value is String) { "Field '$key' must be a string." }
        return value
    }

    private fun JSONObject.requireExactInt(key: String): Int {
        require(has(key)) { "Missing required integer field '$key'." }
        val value = get(key)
        require(value is Int || (value is Long && value in Int.MIN_VALUE..Int.MAX_VALUE)) {
            "Field '$key' must be an integer."
        }
        return (value as Number).toInt()
    }

    private fun JSONObject.optionalExactInt(key: String): Int? =
        if (has(key)) requireExactInt(key) else null

    private fun JSONObject.requireExactLong(key: String): Long {
        require(has(key)) { "Missing required long field '$key'." }
        val value = get(key)
        require(value is Int || value is Long) {
            "Field '$key' must be an integer timestamp."
        }
        return (value as Number).toLong()
    }

    private fun JSONObject.optionalExactDouble(key: String): Double? {
        if (!has(key)) return null
        val value = get(key)
        require(value is Number) { "Field '$key' must be a number." }
        val d = value.toDouble()
        require(d.isFinite()) { "Field '$key' must be finite." }
        return d
    }

    private fun JSONObject.requireExactObject(key: String): JSONObject {
        require(has(key)) { "Missing required object field '$key'." }
        val value = get(key)
        require(value is JSONObject) { "Field '$key' must be a JSON object." }
        return value
    }

    private fun JSONObject.requireExactArray(key: String): JSONArray {
        require(has(key)) { "Missing required array field '$key'." }
        val value = get(key)
        require(value is JSONArray) { "Field '$key' must be a JSON array." }
        return value
    }

    private fun formatFiniteDouble(value: Double): String {
        require(value.isFinite()) { "Non-finite numeric value cannot be encoded." }
        return if (value == -0.0) "0.0" else value.toString()
    }

    private fun quote(text: String): String = JSONObject.quote(text)
}
