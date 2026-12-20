package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.WeightUnit

class WarmupRampGeneratorTest {

    @Test
    fun twoSetBarbellRamp_inPoundsAndKilograms_rampsLoadUpAndRepsDown() {
        val lbsRamp = WarmupRampGenerator.generate(
            workingWeight = 185.0,
            workingReps = 8,
            unit = WeightUnit.LBS,
            count = 2,
            minimumBarWeight = 45.0
        )
        assertThat(lbsRamp).containsExactly(
            WarmupSetSpec(targetWeight = 95.0, targetReps = 8),
            WarmupSetSpec(targetWeight = 140.0, targetReps = 4)
        ).inOrder()

        val kgRamp = WarmupRampGenerator.generate(
            workingWeight = 100.0,
            workingReps = 6,
            unit = WeightUnit.KG,
            count = 2,
            minimumBarWeight = 20.0
        )
        assertThat(kgRamp).containsExactly(
            WarmupSetSpec(targetWeight = 50.0, targetReps = 6),
            WarmupSetSpec(targetWeight = 75.0, targetReps = 3)
        ).inOrder()
    }

    @Test
    fun oneSetRamp_producesSingleMidLoadSet() {
        val ramp = WarmupRampGenerator.generate(
            workingWeight = 100.0,
            workingReps = 10,
            unit = WeightUnit.KG,
            count = 1,
            minimumBarWeight = 20.0
        )
        assertThat(ramp).containsExactly(
            WarmupSetSpec(targetWeight = 60.0, targetReps = 6)
        )
    }

    @Test
    fun barbellMinimumFloor_clampsAndCollapsesDuplicates() {
        val lightBarbell = WarmupRampGenerator.generate(
            workingWeight = 60.0,
            workingReps = 8,
            unit = WeightUnit.LBS,
            count = 2,
            minimumBarWeight = 45.0
        )
        // 50% (30 -> 45) and 75% (45 -> 45) deduplicate to one 45 lb warm-up set.
        assertThat(lightBarbell).containsExactly(
            WarmupSetSpec(targetWeight = 45.0, targetReps = 6)
        )

        val emptyBarWorking = WarmupRampGenerator.generate(
            workingWeight = 45.0,
            workingReps = 8,
            unit = WeightUnit.LBS,
            count = 2,
            minimumBarWeight = 45.0
        )
        assertThat(emptyBarWorking).isEmpty()
    }

    @Test
    fun dumbbellRack_snapsWarmupLoadsToAvailableLighterDumbbells() {
        val rack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0))
        val ramp = WarmupRampGenerator.generate(
            workingWeight = 35.0,
            workingReps = 10,
            unit = WeightUnit.LBS,
            count = 2,
            dumbbellRack = rack
        )
        assertThat(ramp).containsExactly(
            WarmupSetSpec(targetWeight = 15.0, targetReps = 8),
            WarmupSetSpec(targetWeight = 25.0, targetReps = 5)
        ).inOrder()

        val oneLighterOnly = WarmupRampGenerator.generate(
            workingWeight = 15.0,
            workingReps = 10,
            unit = WeightUnit.LBS,
            count = 2,
            dumbbellRack = rack
        )
        assertThat(oneLighterOnly).containsExactly(
            WarmupSetSpec(targetWeight = 10.0, targetReps = 6)
        )

        val lightestOnRack = WarmupRampGenerator.generate(
            workingWeight = 10.0,
            workingReps = 10,
            unit = WeightUnit.LBS,
            count = 2,
            dumbbellRack = rack
        )
        assertThat(lightestOnRack).isEmpty()
    }

    @Test
    fun invalidInputs_returnEmpty() {
        assertThat(WarmupRampGenerator.generate(0.0, 8, WeightUnit.KG)).isEmpty()
        assertThat(WarmupRampGenerator.generate(-10.0, 8, WeightUnit.KG)).isEmpty()
        assertThat(WarmupRampGenerator.generate(Double.NaN, 8, WeightUnit.KG)).isEmpty()
        assertThat(WarmupRampGenerator.generate(50.0, 0, WeightUnit.KG)).isEmpty()
    }
}
