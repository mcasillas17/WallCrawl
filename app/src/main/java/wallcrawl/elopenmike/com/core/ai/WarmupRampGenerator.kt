package wallcrawl.elopenmike.com.core.ai

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.MeasurementPrecision
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.convertWeightForEditing
import wallcrawl.elopenmike.com.core.model.roundForEditing

data class WarmupSetSpec(
    val targetWeight: Double,
    val targetReps: Int
) {
    init {
        require(targetWeight.isFinite() && targetWeight > 0.0 && targetWeight <= ExercisePrescription.MAX_WEIGHT) {
            "Warm-up target weight must be positive and within exercise prescription bounds."
        }
        require(targetReps in 1..ExercisePrescription.MAX_TARGET_REPS) {
            "Warm-up target reps must be within exercise prescription bounds."
        }
    }
}

/**
 * Deterministic 1–2 set progressive warm-up ramp generator for loaded working lifts.
 *
 * Generated warm-up sets are strictly lighter than the planned working load, snap to
 * available dumbbells when a [DumbbellRack] applies, and never drop below an empty barbell.
 * Persisted rows use `SetType.WARMUP`, which remains excluded from working dose and progression.
 */
object WarmupRampGenerator {

    fun generate(
        workingWeight: Double,
        workingReps: Int,
        unit: WeightUnit,
        count: Int = 2,
        dumbbellRack: DumbbellRack? = null,
        minimumBarWeight: Double? = null
    ): List<WarmupSetSpec> {
        if (!workingWeight.isFinite() || workingWeight <= 0.0 ||
            workingWeight > ExercisePrescription.MAX_WEIGHT ||
            workingReps !in 1..ExercisePrescription.MAX_TARGET_REPS ||
            count !in 1..2
        ) {
            return emptyList()
        }

        val percentages = if (count == 1) listOf(0.60) else listOf(0.50, 0.75)
        val loads = if (dumbbellRack != null) {
            selectRackLoads(workingWeight, unit, dumbbellRack, percentages)
        } else {
            selectIncrementalLoads(workingWeight, unit, minimumBarWeight, percentages)
        }

        return when (loads.size) {
            0 -> emptyList()
            1 -> listOf(WarmupSetSpec(loads[0], workingReps.coerceIn(4, 6)))
            else -> listOf(
                WarmupSetSpec(loads[0], workingReps.coerceIn(5, 8)),
                WarmupSetSpec(loads[1], (workingReps / 2).coerceIn(3, 5))
            )
        }
    }

    private fun selectRackLoads(
        workingWeight: Double,
        unit: WeightUnit,
        rack: DumbbellRack,
        percentages: List<Double>
    ): List<Double> {
        val lighter = rack.weights
            .map { convertWeightForEditing(it, rack.unit, unit) }
            .filter {
                it > 0.0 &&
                    it < workingWeight &&
                    it <= ExercisePrescription.MAX_WEIGHT &&
                    !MeasurementPrecision.sameEditableValue(it, workingWeight)
            }
            .distinct()
            .sorted()
        if (lighter.isEmpty()) return emptyList()

        return percentages
            .map { pct ->
                val target = workingWeight * pct
                lighter.minWith(compareBy<Double> { abs(it - target) }.thenBy { it })
            }
            .distinct()
            .sorted()
    }

    private fun selectIncrementalLoads(
        workingWeight: Double,
        unit: WeightUnit,
        minimumBarWeight: Double?,
        percentages: List<Double>
    ): List<Double> {
        val step = when (unit) {
            WeightUnit.LBS -> if (workingWeight < 40.0) 2.5 else 5.0
            WeightUnit.KG -> if (workingWeight < 20.0) 1.0 else 2.5
        }
        val floor = minimumBarWeight?.takeIf { it.isFinite() && it > 0.0 } ?: step
        if (workingWeight <= floor || MeasurementPrecision.sameEditableValue(workingWeight, floor)) {
            return emptyList()
        }

        return percentages
            .mapNotNull { pct ->
                val raw = workingWeight * pct
                val roundedSteps = BigDecimal.valueOf(raw / step)
                    .setScale(0, RoundingMode.HALF_UP)
                    .toDouble()
                var snapped = roundForEditing(roundedSteps * step).coerceAtLeast(floor)
                while (snapped >= workingWeight || MeasurementPrecision.sameEditableValue(snapped, workingWeight)) {
                    snapped = roundForEditing(snapped - step)
                    if (snapped < floor) return@mapNotNull null
                }
                snapped.takeIf { it > 0.0 && it <= ExercisePrescription.MAX_WEIGHT }
            }
            .distinct()
            .sorted()
    }
}
