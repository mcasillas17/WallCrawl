package wallcrawl.elopenmike.com.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class EquipmentProfileTest {

    @Test
    fun validEquipmentProfileWithRackConstructsCleanly() {
        val rack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 35.0))
        val profile = EquipmentProfile(
            id = "home-gym",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH),
            dumbbellRack = rack
        )
        assertThat(profile.id).isEqualTo("home-gym")
        assertThat(profile.name).isEqualTo("Home Gym")
        assertThat(profile.dumbbellRack).isEqualTo(rack)
    }

    @Test
    fun invalidEquipmentProfilesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "  ", name = "Home", equipment = listOf(StandardEquipment.BODYWEIGHT))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "a|||b", name = "Home", equipment = listOf(StandardEquipment.BODYWEIGHT))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "home", name = "   ", equipment = listOf(StandardEquipment.BODYWEIGHT))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "home", name = "a".repeat(EquipmentProfile.MAX_NAME_LENGTH + 1), equipment = listOf(StandardEquipment.BODYWEIGHT))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "home", name = "Home\nGym", equipment = listOf(StandardEquipment.BODYWEIGHT))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "home", name = "Home", equipment = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            EquipmentProfile(id = "home", name = "Home", equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.BODYWEIGHT))
        }
    }

    @Test
    fun nameInputStripsLineBreaksAndEnforcesMaxLength() {
        val sanitized = EquipmentProfile.nameInput("Home\nGym\r" + "x".repeat(60))
        assertThat(sanitized).doesNotContain("\n")
        assertThat(sanitized).doesNotContain("\r")
        assertThat(sanitized.length).isEqualTo(EquipmentProfile.MAX_NAME_LENGTH)
    }

    @Test
    fun presetsNeverConfirmBandAnchorsOrSupportAssemblies() {
        val unconfirmedHardware = (StandardEquipment.BAND_SETUPS + StandardEquipment.SUPPORT_ASSEMBLY).toSet()
        EquipmentProfilePreset.entries.forEach { preset ->
            assertThat(preset.defaultEquipment).isNotEmpty()
            assertThat(preset.defaultEquipment.distinct()).hasSize(preset.defaultEquipment.size)
            assertThat(preset.defaultEquipment.intersect(unconfirmedHardware)).isEmpty()
        }
    }

    @Test
    fun todaySessionOverridesValidateDurationAndDefaultSemantics() {
        assertThat(TodaySessionOverrides.NONE.isDefault).isTrue()
        assertThat(TodaySessionOverrides.NONE.effectiveIncludePhases).isTrue()

        val overridden = TodaySessionOverrides(
            durationMinutes = 30,
            targetSplit = WorkoutSplit.LEGS,
            includePhases = false
        )
        assertThat(overridden.isDefault).isFalse()
        assertThat(overridden.effectiveIncludePhases).isFalse()

        assertThrows(IllegalArgumentException::class.java) {
            TodaySessionOverrides(durationMinutes = 19)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TodaySessionOverrides(durationMinutes = 121)
        }
    }

    @Test
    fun sessionOverrideReasonCodeRoundTripsAndRejectsMalformedTokens() {
        assertThat(SessionOverrideReasonCode.encode(TodaySessionOverrides.NONE)).isEmpty()
        assertThat(SessionOverrideReasonCode.decode(emptyList())).isNull()

        val overrides = TodaySessionOverrides(
            durationMinutes = 30,
            targetSplit = WorkoutSplit.UPPER_BODY,
            includePhases = false
        )
        val encoded = SessionOverrideReasonCode.encode(overrides)
        assertThat(encoded).containsExactly(
            "SESSION_OVERRIDE_V1.DURATION:30",
            "SESSION_OVERRIDE_V1.SPLIT:UPPER_BODY",
            "SESSION_OVERRIDE_V1.PHASES:false"
        ).inOrder()
        assertThat(SessionOverrideReasonCode.decode(listOf("OTHER_TOKEN") + encoded)).isEqualTo(overrides)

        listOf(
            listOf("SESSION_OVERRIDE_V1.DURATION:30", "SESSION_OVERRIDE_V1.DURATION:45"),
            listOf("SESSION_OVERRIDE_V1.DURATION:030"),
            listOf("SESSION_OVERRIDE_V1.DURATION:5"),
            listOf("SESSION_OVERRIDE_V1.SPLIT:NONEXISTENT"),
            listOf("SESSION_OVERRIDE_V1.PHASES:maybe"),
            listOf("SESSION_OVERRIDE_V1.UNKNOWN:1")
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                SessionOverrideReasonCode.decode(bad)
            }
        }
    }
}
