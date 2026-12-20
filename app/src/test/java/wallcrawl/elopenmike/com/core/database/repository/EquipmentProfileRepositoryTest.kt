package wallcrawl.elopenmike.com.core.database.repository

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.WeightUnit

class EquipmentProfileRepositoryTest {

    private lateinit var fakeDao: FakeUserProfileDao
    private lateinit var repository: OfflineUserProfileRepository

    @Before
    fun setup() {
        fakeDao = FakeUserProfileDao()
        repository = OfflineUserProfileRepository(fakeDao)
    }

    @Test
    fun switchingEquipmentProfilesSwapsEquipmentAndPerProfileDumbbellRackWithoutChangingGoalsOrFrequency() = runTest {
        repository.updateGoals(setOf(FitnessGoal.STRENGTH, FitnessGoal.BUILD_MUSCLE))
        repository.updateDaysPerWeek(4)

        val homeRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 35.0))
        val gymRack = DumbbellRack(WeightUnit.KG, listOf(5.0, 10.0, 25.0, 40.0))
        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH),
            dumbbellRack = homeRack
        )
        val commercial = EquipmentProfile(
            id = "commercial",
            name = "Commercial Gym",
            equipment = StandardEquipment.FULL_GYM,
            dumbbellRack = gymRack
        )
        val travel = EquipmentProfile(
            id = "travel",
            name = "Travel",
            equipment = listOf(StandardEquipment.BODYWEIGHT),
            dumbbellRack = null
        )

        repository.saveEquipmentProfile(home, activate = true)
        repository.saveEquipmentProfile(commercial, activate = false)
        repository.saveEquipmentProfile(travel, activate = false)

        val atHome = repository.getProfileOnce()
        assertThat(atHome.activeEquipmentProfileId).isEqualTo("home")
        assertThat(atHome.availableEquipment).isEqualTo(home.equipment)
        assertThat(atHome.dumbbellRack).isEqualTo(homeRack)
        assertThat(atHome.goals).containsExactly(FitnessGoal.STRENGTH, FitnessGoal.BUILD_MUSCLE)
        assertThat(atHome.daysPerWeek).isEqualTo(4)

        // Switching to Commercial Gym swaps both equipment and rack.
        repository.selectEquipmentProfile("commercial")
        val atGym = repository.getProfileOnce()
        assertThat(atGym.activeEquipmentProfileId).isEqualTo("commercial")
        assertThat(atGym.availableEquipment).isEqualTo(commercial.equipment)
        assertThat(atGym.dumbbellRack).isEqualTo(gymRack)
        assertThat(atGym.goals).containsExactly(FitnessGoal.STRENGTH, FitnessGoal.BUILD_MUSCLE)
        assertThat(atGym.daysPerWeek).isEqualTo(4)

        // Selecting an already-active profile does not bump revision.
        val revBeforeNoOp = atGym.revision
        repository.selectEquipmentProfile("commercial")
        assertThat(repository.getProfileOnce().revision).isEqualTo(revBeforeNoOp)

        // Switching to Travel clears active dumbbell rack while retaining Home/Commercial racks.
        repository.selectEquipmentProfile("travel")
        val onTravel = repository.getProfileOnce()
        assertThat(onTravel.activeEquipmentProfileId).isEqualTo("travel")
        assertThat(onTravel.availableEquipment).containsExactly(StandardEquipment.BODYWEIGHT)
        assertThat(onTravel.dumbbellRack).isNull()
        assertThat(onTravel.equipmentProfiles.first { it.id == "home" }.dumbbellRack).isEqualTo(homeRack)
        assertThat(onTravel.equipmentProfiles.first { it.id == "commercial" }.dumbbellRack).isEqualTo(gymRack)
    }

    @Test
    fun directEquipmentAndRackEditsStaySyncedWithActiveEquipmentProfile() = runTest {
        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
            dumbbellRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0))
        )
        repository.saveEquipmentProfile(home, activate = true)

        repository.updateEquipment(listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH))
        val afterEquipment = repository.getProfileOnce()
        assertThat(afterEquipment.activeEquipmentProfile?.equipment)
            .containsExactly(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH)

        val updatedRack = DumbbellRack(WeightUnit.LBS, listOf(10.0, 20.0, 30.0))
        assertThat(repository.updateDumbbellRackIfUnchanged(home.dumbbellRack, updatedRack)).isTrue()
        val afterRack = repository.getProfileOnce()
        assertThat(afterRack.dumbbellRack).isEqualTo(updatedRack)
        assertThat(afterRack.activeEquipmentProfile?.dumbbellRack).isEqualTo(updatedRack)

        // Emptying base equipment detaches active profile without corrupting the saved setup.
        repository.updateEquipment(emptyList())
        val detached = repository.getProfileOnce()
        assertThat(detached.activeEquipmentProfileId).isNull()
        assertThat(detached.equipmentProfiles.single().equipment)
            .containsExactly(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL, StandardEquipment.BENCH)
    }

    @Test
    fun deletingActiveProfileClearsActiveIdAndPreservesCurrentEquipmentAndRack() = runTest {
        val rack = DumbbellRack(WeightUnit.LBS, listOf(15.0, 25.0))
        val home = EquipmentProfile(
            id = "home",
            name = "Home Gym",
            equipment = listOf(StandardEquipment.BODYWEIGHT, StandardEquipment.DUMBBELL),
            dumbbellRack = rack
        )
        val travel = EquipmentProfile(
            id = "travel",
            name = "Travel",
            equipment = listOf(StandardEquipment.BODYWEIGHT)
        )
        repository.saveEquipmentProfile(home, activate = true)
        repository.saveEquipmentProfile(travel, activate = false)

        repository.deleteEquipmentProfile("home")
        val afterDelete = repository.getProfileOnce()
        assertThat(afterDelete.activeEquipmentProfileId).isNull()
        assertThat(afterDelete.equipmentProfiles).containsExactly(travel)
        assertThat(afterDelete.availableEquipment).isEqualTo(home.equipment)
        assertThat(afterDelete.dumbbellRack).isEqualTo(rack)
    }

    @Test
    fun rejectsUnknownEquipmentMaxLimitOverflowAndUnknownSelection() = runTest {
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                repository.saveEquipmentProfile(
                    EquipmentProfile("bad", "Bad", listOf("Magic Wand")),
                    activate = true
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                repository.selectEquipmentProfile("missing-id")
            }
        }
        repeat(EquipmentProfile.MAX_PROFILES) { index ->
            repository.saveEquipmentProfile(
                EquipmentProfile("p-$index", "Gym $index", listOf(StandardEquipment.BODYWEIGHT)),
                activate = false
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                repository.saveEquipmentProfile(
                    EquipmentProfile("overflow", "Overflow", listOf(StandardEquipment.BODYWEIGHT)),
                    activate = false
                )
            }
        }
    }
}
