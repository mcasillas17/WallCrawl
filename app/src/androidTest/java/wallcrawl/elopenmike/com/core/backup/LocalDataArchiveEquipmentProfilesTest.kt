package wallcrawl.elopenmike.com.core.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.SessionOverrideReasonCode
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutSplit

@RunWith(AndroidJUnit4::class)
class LocalDataArchiveEquipmentProfilesTest {

    @Test
    fun version12RoundTripsEquipmentProfilesWithPerProfileRacksAndOverrideProvenance() {
        val homeRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 35.0))
        val gymRack = DumbbellRack(WeightUnit.KG, listOf(5.0, 12.5, 25.0))
        val home = EquipmentProfile(
            id = "home-gym",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH),
            dumbbellRack = homeRack
        )
        val commercial = EquipmentProfile(
            id = "commercial-gym",
            name = "Gimnasio comercial",
            equipment = StandardEquipment.FULL_GYM,
            dumbbellRack = gymRack
        )
        val overrides = TodaySessionOverrides(
            durationMinutes = 30,
            targetSplit = WorkoutSplit.LEGS,
            includePhases = false
        )
        val baseProfile = LocalDataArchiveFixtures.profile().copy(
            availableEquipment = home.equipment,
            dumbbellRack = homeRack,
            equipmentProfiles = listOf(home, commercial),
            activeEquipmentProfileId = home.id
        )
        val records = LocalDataArchiveFixtures.recommendationRecords().mapIndexed { index, record ->
            if (index == 0) record.copy(reasonCodes = record.reasonCodes + SessionOverrideReasonCode.encode(overrides))
            else record
        }
        val archive = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                profile = baseProfile,
                recommendationRecords = records
            )
        )

        val bytes = write(archive)
        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(bytes))

        assertThat(restored.snapshot.profile?.equipmentProfiles).containsExactly(home, commercial).inOrder()
        assertThat(restored.snapshot.profile?.activeEquipmentProfileId).isEqualTo(home.id)
        assertThat(restored.snapshot.profile?.dumbbellRack).isEqualTo(homeRack)
        val restoredRecord = restored.snapshot.recommendationRecords.first { it.sessionId == records.first().sessionId }
        assertThat(SessionOverrideReasonCode.decode(restoredRecord.reasonCodes)).isEqualTo(overrides)
    }

    @Test
    fun refusesWritingEquipmentProfilesToArchiveVersion12() {
        val home = EquipmentProfile(
            id = "home-gym",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT)
        )
        val archive = LocalDataArchiveFixtures.archive(
            metadata = LocalDataArchiveFixtures.metadata(archiveVersion = 12),
            snapshot = LocalDataArchiveFixtures.snapshot(
                profile = LocalDataArchiveFixtures.profile().copy(
                    availableEquipment = home.equipment,
                    equipmentProfiles = listOf(home),
                    activeEquipmentProfileId = home.id
                )
            )
        )
        var opened = false
        assertThrows(IllegalArgumentException::class.java) {
            LocalDataArchiveCodec.write(archive) {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertThat(opened).isFalse()
    }

    @Test
    fun rejectsInconsistentActiveEquipmentProfileInVersion12Archive() {
        val home = EquipmentProfile(
            id = "home-gym",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
            dumbbellRack = DumbbellRack(WeightUnit.LBS, listOf(15.0))
        )
        val mismatched = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                profile = LocalDataArchiveFixtures.profile().copy(
                    availableEquipment = listOf(StandardEquipment.BODYWEIGHT),
                    dumbbellRack = null,
                    equipmentProfiles = listOf(home),
                    activeEquipmentProfileId = home.id
                )
            )
        )
        val failure = assertThrows(LocalDataArchiveException::class.java) {
            write(mismatched)
        }
        assertThat(failure.rejection).isEqualTo(ArchiveRejection.INCONSISTENT)
    }

    private fun write(archive: LocalDataArchive): ByteArray =
        ByteArrayOutputStream().also { out -> LocalDataArchiveCodec.write(archive) { out } }.toByteArray()
}
