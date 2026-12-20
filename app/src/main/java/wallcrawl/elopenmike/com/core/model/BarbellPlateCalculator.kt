package wallcrawl.elopenmike.com.core.model

import java.math.BigDecimal
import java.math.RoundingMode

data class PlateCount(val weight: Double, val count: Int) {
    init {
        require(weight.isFinite() && weight > 0.0) { "Plate weight must be positive and finite." }
        require(count > 0) { "Plate count must be positive." }
    }
}

enum class PlateCalculationStatus {
    EXACT,
    BAR_ONLY,
    BELOW_BAR,
    APPROXIMATE
}

data class PlateBreakdown(
    val targetWeight: Double,
    val barWeight: Double,
    val unit: WeightUnit,
    val platesPerSide: List<PlateCount>,
    val achievedWeight: Double,
    val remainder: Double,
    val status: PlateCalculationStatus
)

/**
 * Deterministic, offline per-side plate loader for barbells and plate-loaded stations.
 *
 * Uses a bounded dynamic-programming solver to find exact solutions with the fewest plates
 * per side (preferring larger plates on ties), with a greedy fallback for extreme loads.
 */
object BarbellPlateCalculator {
    private const val MAX_DP_HUNDREDTHS = 50_000

    fun standardBarWeights(unit: WeightUnit): List<Double> = when (unit) {
        WeightUnit.LBS -> listOf(45.0, 35.0, 15.0, 0.0)
        WeightUnit.KG -> listOf(20.0, 15.0, 10.0, 0.0)
    }

    fun defaultBarWeight(unit: WeightUnit, exercise: Exercise? = null): Double {
        if (exercise != null && !usesBarbell(exercise)) return 0.0
        return when (unit) {
            WeightUnit.LBS -> 45.0
            WeightUnit.KG -> 20.0
        }
    }

    fun defaultPlates(unit: WeightUnit): List<Double> = when (unit) {
        WeightUnit.LBS -> listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)
        WeightUnit.KG -> listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
    }

    fun allConfigurablePlates(unit: WeightUnit): List<Double> = when (unit) {
        WeightUnit.LBS -> listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5, 1.25)
        WeightUnit.KG -> listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
    }

    fun usesBarbell(exercise: Exercise?): Boolean {
        if (exercise == null || exercise.type != ExerciseType.WEIGHT_REPS || exercise.isStretch) return false
        return StandardEquipment.BARBELL in exercise.listedEquipment ||
            exercise.equipmentRequirements.any { StandardEquipment.BARBELL in it }
    }

    fun supportsPlateHelper(exercise: Exercise?): Boolean {
        if (exercise == null || exercise.type != ExerciseType.WEIGHT_REPS || exercise.isStretch) return false
        return usesBarbell(exercise) ||
            StandardEquipment.PLATE in exercise.listedEquipment ||
            StandardEquipment.MACHINE in exercise.listedEquipment
    }

    fun calculate(
        targetWeight: Double,
        unit: WeightUnit,
        barWeight: Double = defaultBarWeight(unit),
        availablePlates: List<Double> = defaultPlates(unit)
    ): PlateBreakdown {
        val safeTarget = targetWeight.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val safeBar = barWeight.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        if (MeasurementPrecision.sameEditableValue(safeTarget, safeBar)) {
            return PlateBreakdown(
                targetWeight = safeTarget,
                barWeight = safeBar,
                unit = unit,
                platesPerSide = emptyList(),
                achievedWeight = safeBar,
                remainder = 0.0,
                status = PlateCalculationStatus.BAR_ONLY
            )
        }
        if (safeTarget < safeBar) {
            return PlateBreakdown(
                targetWeight = safeTarget,
                barWeight = safeBar,
                unit = unit,
                platesPerSide = emptyList(),
                achievedWeight = safeBar,
                remainder = roundForEditing(safeBar - safeTarget),
                status = PlateCalculationStatus.BELOW_BAR
            )
        }

        val normalizedPlates = availablePlates
            .asSequence()
            .filter { it.isFinite() && it > 0.0 }
            .map { roundForEditing(it) }
            .distinct()
            .sortedDescending()
            .map { plate -> plate to toHundredths(plate) }
            .filter { (_, hundredths) -> hundredths > 0 }
            .toList()

        if (normalizedPlates.isEmpty()) {
            return PlateBreakdown(
                targetWeight = safeTarget,
                barWeight = safeBar,
                unit = unit,
                platesPerSide = emptyList(),
                achievedWeight = safeBar,
                remainder = roundForEditing(safeTarget - safeBar),
                status = PlateCalculationStatus.APPROXIMATE
            )
        }

        val totalDiffHundredths = BigDecimal.valueOf(safeTarget)
            .subtract(BigDecimal.valueOf(safeBar))
            .movePointRight(2)
            .setScale(0, RoundingMode.FLOOR)
        val perSideHundredthsLong = totalDiffHundredths
            .divideToIntegralValue(BigDecimal.valueOf(2))
            .toLong()
            .coerceAtLeast(0L)

        val counts = if (perSideHundredthsLong <= MAX_DP_HUNDREDTHS) {
            solveExactDp(perSideHundredthsLong.toInt(), normalizedPlates)
        } else {
            solveGreedy(perSideHundredthsLong, normalizedPlates)
        }

        val perSideAchievedHundredths = counts.sumOf { toHundredths(it.weight).toLong() * it.count }
        val achieved = BigDecimal.valueOf(safeBar)
            .add(BigDecimal.valueOf(perSideAchievedHundredths * 2L).movePointLeft(2))
            .toDouble()
            .let(::roundForEditing)
        val isExact = MeasurementPrecision.sameEditableValue(achieved, safeTarget)
        val remainder = if (isExact) 0.0 else roundForEditing((safeTarget - achieved).coerceAtLeast(0.0))

        return PlateBreakdown(
            targetWeight = safeTarget,
            barWeight = safeBar,
            unit = unit,
            platesPerSide = counts,
            achievedWeight = achieved,
            remainder = remainder,
            status = if (isExact) PlateCalculationStatus.EXACT else PlateCalculationStatus.APPROXIMATE
        )
    }

    private fun solveExactDp(
        perSideHundredths: Int,
        plates: List<Pair<Double, Int>>
    ): List<PlateCount> {
        val dpCount = IntArray(perSideHundredths + 1) { Int.MAX_VALUE }
        val dpHeaviestIndex = IntArray(perSideHundredths + 1) { Int.MAX_VALUE }
        val dpPlateIndex = IntArray(perSideHundredths + 1) { -1 }
        dpCount[0] = 0
        dpHeaviestIndex[0] = Int.MAX_VALUE

        plates.forEachIndexed { index, (_, weight) ->
            if (weight <= perSideHundredths) {
                for (sum in weight..perSideHundredths) {
                    val prevCount = dpCount[sum - weight]
                    if (prevCount != Int.MAX_VALUE) {
                        val candidateCount = prevCount + 1
                        val candidateHeaviest = minOf(dpHeaviestIndex[sum - weight], index)
                        val isBetter = candidateCount < dpCount[sum] ||
                            (candidateCount == dpCount[sum] && candidateHeaviest < dpHeaviestIndex[sum])
                        if (isBetter) {
                            dpCount[sum] = candidateCount
                            dpHeaviestIndex[sum] = candidateHeaviest
                            dpPlateIndex[sum] = index
                        }
                    }
                }
            }
        }

        var best = perSideHundredths
        while (best > 0 && dpCount[best] == Int.MAX_VALUE) {
            best--
        }
        if (best == 0) return emptyList()

        val tally = IntArray(plates.size)
        var cursor = best
        while (cursor > 0) {
            val idx = dpPlateIndex[cursor]
            if (idx < 0) break
            tally[idx] += 1
            cursor -= plates[idx].second
        }
        return plates.mapIndexedNotNull { index, (weight, _) ->
            tally[index].takeIf { it > 0 }?.let { PlateCount(weight, it) }
        }
    }

    private fun solveGreedy(
        perSideHundredths: Long,
        plates: List<Pair<Double, Int>>
    ): List<PlateCount> {
        var remaining = perSideHundredths
        return buildList {
            for ((weight, hundredths) in plates) {
                val qty = (remaining / hundredths.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                if (qty > 0) {
                    add(PlateCount(weight, qty))
                    remaining -= qty.toLong() * hundredths.toLong()
                }
            }
        }
    }

    private fun toHundredths(value: Double): Int =
        BigDecimal.valueOf(value)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .toInt()
}
