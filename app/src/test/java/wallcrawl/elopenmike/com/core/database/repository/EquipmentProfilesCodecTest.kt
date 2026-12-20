package wallcrawl.elopenmike.com.core.database.repository

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.WeightUnit

class EquipmentProfilesCodecTest {

    @Test
    fun roundTripsEmptyAndPopulatedProfilesWithRacksAndEscapedNames() {
        assertThat(EquipmentProfilesCodec.encode(emptyList())).isEqualTo("[]")
        assertThat(EquipmentProfilesCodec.decode("[]")).isEmpty()

        val profiles = listOf(
            EquipmentProfile(
                id = "home-1",
                name = "Casa \"Garaje\" \\ Nivel 2",
                equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH),
                dumbbellRack = DumbbellRack(WeightUnit.KG, listOf(2.5, 5.0, 12.5, 20.0))
            ),
            EquipmentProfile(
                id = "travel-2",
                name = "Viaje (hotel)",
                equipment = listOf(StandardEquipment.BODYWEIGHT),
                dumbbellRack = null
            )
        )
        val encoded = EquipmentProfilesCodec.encode(profiles)
        assertThat(EquipmentProfilesCodec.decode(encoded)).isEqualTo(profiles)
    }

    @Test
    fun rejectsMalformedNonCanonicalDuplicateOrOversizedPayloads() {
        val valid = EquipmentProfilesCodec.encode(
            listOf(
                EquipmentProfile(
                    id = "home",
                    name = "Home",
                    equipment = listOf(StandardEquipment.BODYWEIGHT)
                )
            )
        )
        listOf(
            "",
            "{}",
            "$valid ",
            valid.replace(",", ", "),
            """[{"id":"a","name":"A","equipment":["Bodyweight"]},{"id":"a","name":"B","equipment":["Bodyweight"]}]""",
            """[{"id":"a","name":"A","equipment":["Bodyweight"],"future":true}]""",
            """[{"id":"a","name":"A","equipment":[]}]""",
            """[{"id":"a","name":"A","equipment":["Bodyweight"],"dumbbellRack":{"unit":"KG","weights":[5,5]}}]"""
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                EquipmentProfilesCodec.decode(bad)
            }
        }
    }
}
