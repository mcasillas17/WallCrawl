package wallcrawl.elopenmike.com.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BarbellPlateCalculatorTest {

    @Test
    fun standardPoundsBreakdowns_areExactPerSide() {
        val barOnly = BarbellPlateCalculator.calculate(45.0, WeightUnit.LBS)
        assertThat(barOnly.status).isEqualTo(PlateCalculationStatus.BAR_ONLY)
        assertThat(barOnly.platesPerSide).isEmpty()
        assertThat(barOnly.achievedWeight).isEqualTo(45.0)
        assertThat(barOnly.remainder).isEqualTo(0.0)

        val onePlate = BarbellPlateCalculator.calculate(135.0, WeightUnit.LBS)
        assertThat(onePlate.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(onePlate.platesPerSide).containsExactly(PlateCount(45.0, 1)).inOrder()
        assertThat(onePlate.achievedWeight).isEqualTo(135.0)

        val oneEightyFive = BarbellPlateCalculator.calculate(185.0, WeightUnit.LBS)
        assertThat(oneEightyFive.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(oneEightyFive.platesPerSide)
            .containsExactly(PlateCount(45.0, 1), PlateCount(25.0, 1)).inOrder()

        val twoTwentyFive = BarbellPlateCalculator.calculate(225.0, WeightUnit.LBS)
        assertThat(twoTwentyFive.platesPerSide).containsExactly(PlateCount(45.0, 2)).inOrder()

        val mixed = BarbellPlateCalculator.calculate(205.0, WeightUnit.LBS)
        assertThat(mixed.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(mixed.platesPerSide)
            .containsExactly(PlateCount(45.0, 1), PlateCount(35.0, 1)).inOrder()
    }

    @Test
    fun standardKilogramBreakdowns_andMicroPlates() {
        val barOnly = BarbellPlateCalculator.calculate(20.0, WeightUnit.KG)
        assertThat(barOnly.status).isEqualTo(PlateCalculationStatus.BAR_ONLY)
        assertThat(barOnly.platesPerSide).isEmpty()

        val sixty = BarbellPlateCalculator.calculate(60.0, WeightUnit.KG)
        assertThat(sixty.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(sixty.platesPerSide).containsExactly(PlateCount(20.0, 1)).inOrder()

        val fractionalNoMicro = BarbellPlateCalculator.calculate(
            targetWeight = 61.0,
            unit = WeightUnit.KG,
            barWeight = 20.0,
            availablePlates = BarbellPlateCalculator.defaultPlates(WeightUnit.KG)
        )
        assertThat(fractionalNoMicro.status).isEqualTo(PlateCalculationStatus.APPROXIMATE)
        assertThat(fractionalNoMicro.achievedWeight).isEqualTo(60.0)
        assertThat(fractionalNoMicro.remainder).isEqualTo(1.0)

        val fractionalWithMicro = BarbellPlateCalculator.calculate(
            targetWeight = 61.0,
            unit = WeightUnit.KG,
            barWeight = 20.0,
            availablePlates = BarbellPlateCalculator.allConfigurablePlates(WeightUnit.KG)
        )
        assertThat(fractionalWithMicro.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(fractionalWithMicro.platesPerSide)
            .containsExactly(PlateCount(20.0, 1), PlateCount(0.5, 1)).inOrder()
        assertThat(fractionalWithMicro.achievedWeight).isEqualTo(61.0)
    }

    @Test
    fun nonGreedyExactCombinations_preferExactAndFewestPlates() {
        // 145 lb with 45 lb bar -> 50 lb per side; with only [45, 35, 25], greedy would pick 45 (short by 5/side).
        val exact = BarbellPlateCalculator.calculate(
            targetWeight = 145.0,
            unit = WeightUnit.LBS,
            barWeight = 45.0,
            availablePlates = listOf(45.0, 35.0, 25.0)
        )
        assertThat(exact.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(exact.platesPerSide).containsExactly(PlateCount(25.0, 2)).inOrder()
        assertThat(exact.achievedWeight).isEqualTo(145.0)

        // 185 lb with 45 lb bar -> 70 lb per side; without 25 lb plates, 2x35 uses 2 plates instead of 45+10+10+5 (4).
        val fewest = BarbellPlateCalculator.calculate(
            targetWeight = 185.0,
            unit = WeightUnit.LBS,
            barWeight = 45.0,
            availablePlates = listOf(45.0, 35.0, 10.0, 5.0, 2.5)
        )
        assertThat(fewest.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(fewest.platesPerSide).containsExactly(PlateCount(35.0, 2)).inOrder()
    }

    @Test
    fun belowBarZeroBarEmptyPlatesAndLargeWeights_behaveDeterministically() {
        val belowBar = BarbellPlateCalculator.calculate(30.0, WeightUnit.LBS, barWeight = 45.0)
        assertThat(belowBar.status).isEqualTo(PlateCalculationStatus.BELOW_BAR)
        assertThat(belowBar.platesPerSide).isEmpty()
        assertThat(belowBar.achievedWeight).isEqualTo(45.0)

        val sled = BarbellPlateCalculator.calculate(180.0, WeightUnit.LBS, barWeight = 0.0)
        assertThat(sled.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(sled.platesPerSide).containsExactly(PlateCount(45.0, 2)).inOrder()

        val noPlates = BarbellPlateCalculator.calculate(135.0, WeightUnit.LBS, barWeight = 45.0, availablePlates = emptyList())
        assertThat(noPlates.status).isEqualTo(PlateCalculationStatus.APPROXIMATE)
        assertThat(noPlates.achievedWeight).isEqualTo(45.0)
        assertThat(noPlates.remainder).isEqualTo(90.0)

        val huge = BarbellPlateCalculator.calculate(5000.0, WeightUnit.LBS, barWeight = 45.0)
        assertThat(huge.status).isEqualTo(PlateCalculationStatus.EXACT)
        assertThat(huge.achievedWeight).isEqualTo(5000.0)
    }

    @Test
    fun equipmentHelpers_identifyBarbellAndPlateSupportedExercises() {
        val barbellPress = Exercise(
            id = "barbell-bench-press", name = "Barbell Bench Press", primaryMuscles = listOf("Chest"),
            listedEquipment = listOf(StandardEquipment.BARBELL), type = ExerciseType.WEIGHT_REPS
        )
        val legPress = Exercise(
            id = "leg-press", name = "Leg Press", primaryMuscles = listOf("Quads"),
            listedEquipment = listOf(StandardEquipment.MACHINE), type = ExerciseType.WEIGHT_REPS
        )
        val dumbbellCurl = Exercise(
            id = "bicep-curl", name = "Bicep Curl", primaryMuscles = listOf("Biceps"),
            listedEquipment = listOf(StandardEquipment.DUMBBELL), type = ExerciseType.WEIGHT_REPS
        )
        val pushUp = Exercise(
            id = "push-up", name = "Push-up", primaryMuscles = listOf("Chest"),
            listedEquipment = listOf(StandardEquipment.BODYWEIGHT), type = ExerciseType.BODYWEIGHT_REPS
        )

        assertThat(BarbellPlateCalculator.usesBarbell(barbellPress)).isTrue()
        assertThat(BarbellPlateCalculator.supportsPlateHelper(barbellPress)).isTrue()
        assertThat(BarbellPlateCalculator.defaultBarWeight(WeightUnit.LBS, barbellPress)).isEqualTo(45.0)
        assertThat(BarbellPlateCalculator.defaultBarWeight(WeightUnit.KG, barbellPress)).isEqualTo(20.0)

        assertThat(BarbellPlateCalculator.usesBarbell(legPress)).isFalse()
        assertThat(BarbellPlateCalculator.supportsPlateHelper(legPress)).isTrue()
        assertThat(BarbellPlateCalculator.defaultBarWeight(WeightUnit.LBS, legPress)).isEqualTo(0.0)

        assertThat(BarbellPlateCalculator.supportsPlateHelper(dumbbellCurl)).isFalse()
        assertThat(BarbellPlateCalculator.supportsPlateHelper(pushUp)).isFalse()
        assertThat(BarbellPlateCalculator.supportsPlateHelper(null)).isFalse()
    }
}
