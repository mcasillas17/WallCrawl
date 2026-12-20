package wallcrawl.elopenmike.com.feature.profile

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.database.repository.FakeUserProfileDao
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfilePreset
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.test.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEquipmentProfilesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun createEditSwitchAndDeleteEquipmentProfilesWithPerProfileDumbbellRack() = runTest {
        val repository = OfflineUserProfileRepository(FakeUserProfileDao())
        repository.saveProfile(
            UserProfile(
                onboardingCompleted = true,
                preferredUnit = WeightUnit.LBS,
                availableEquipment = listOf(StandardEquipment.BODYWEIGHT)
            )
        )
        val viewModel = ProfileViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Create Home Gym from preset + add per-profile dumbbell rack.
        viewModel.startNewEquipmentProfile(EquipmentProfilePreset.HOME_GYM, "Home Gym")
        assertThat(viewModel.equipmentProfileEditor.value.isOpen).isTrue()
        viewModel.updateEquipmentProfileRackInput("15")
        viewModel.addEquipmentProfileRackWeight()
        viewModel.updateEquipmentProfileRackInput("25")
        viewModel.addEquipmentProfileRackWeight()
        viewModel.saveEquipmentProfile()
        advanceUntilIdle()

        assertThat(viewModel.equipmentProfileEditor.value.isOpen).isFalse()
        val afterHome = repository.getProfileOnce()
        val homeId = requireNotNull(afterHome.activeEquipmentProfileId)
        assertThat(afterHome.equipmentProfiles).hasSize(1)
        assertThat(afterHome.activeEquipmentProfile?.name).isEqualTo("Home Gym")
        assertThat(afterHome.dumbbellRack).isEqualTo(DumbbellRack(WeightUnit.LBS, listOf(15.0, 25.0)))

        // Create Travel (Bodyweight) profile without a dumbbell rack.
        viewModel.startNewEquipmentProfile(EquipmentProfilePreset.TRAVEL_BODYWEIGHT, "Travel")
        viewModel.saveEquipmentProfile()
        advanceUntilIdle()

        val afterTravel = repository.getProfileOnce()
        val travelId = requireNotNull(afterTravel.activeEquipmentProfileId)
        assertThat(travelId).isNotEqualTo(homeId)
        assertThat(afterTravel.availableEquipment).containsExactly(StandardEquipment.BODYWEIGHT)
        assertThat(afterTravel.dumbbellRack).isNull()

        // Switch back to Home Gym restores Home Gym equipment + rack.
        viewModel.selectEquipmentProfile(homeId)
        advanceUntilIdle()
        val backHome = repository.getProfileOnce()
        assertThat(backHome.activeEquipmentProfileId).isEqualTo(homeId)
        assertThat(backHome.dumbbellRack).isEqualTo(DumbbellRack(WeightUnit.LBS, listOf(15.0, 25.0)))

        // Edit Home Gym name and rack.
        viewModel.startEditingEquipmentProfile(homeId)
        viewModel.updateEquipmentProfileName("Garage Gym")
        viewModel.updateEquipmentProfileRackInput("35")
        viewModel.addEquipmentProfileRackWeight()
        viewModel.saveEquipmentProfile()
        advanceUntilIdle()

        val afterEdit = repository.getProfileOnce()
        assertThat(afterEdit.activeEquipmentProfile?.name).isEqualTo("Garage Gym")
        assertThat(afterEdit.dumbbellRack).isEqualTo(DumbbellRack(WeightUnit.LBS, listOf(15.0, 25.0, 35.0)))

        // Delete Travel profile keeps Garage Gym active.
        viewModel.deleteEquipmentProfile(travelId)
        advanceUntilIdle()
        val afterDelete = repository.getProfileOnce()
        assertThat(afterDelete.equipmentProfiles.map { it.id }).containsExactly(homeId)
        assertThat(afterDelete.activeEquipmentProfileId).isEqualTo(homeId)
    }

    @Test
    fun editorValidatesBlankNameEmptyEquipmentAndPendingRackInput() = runTest {
        val repository = OfflineUserProfileRepository(FakeUserProfileDao())
        repository.saveProfile(
            UserProfile(
                onboardingCompleted = true,
                availableEquipment = listOf(StandardEquipment.DUMBBELL)
            )
        )
        val viewModel = ProfileViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.startNewEquipmentProfile()
        viewModel.saveEquipmentProfile()
        assertThat(viewModel.equipmentProfileEditor.value.error).isEqualTo(R.string.equipment_profiles_error_name_required)

        viewModel.updateEquipmentProfileName("My Gym")
        viewModel.toggleEquipmentProfileEquipment(StandardEquipment.DUMBBELL)
        viewModel.saveEquipmentProfile()
        assertThat(viewModel.equipmentProfileEditor.value.error).isEqualTo(R.string.equipment_profiles_error_equipment_required)

        viewModel.toggleEquipmentProfileEquipment(StandardEquipment.DUMBBELL)
        viewModel.updateEquipmentProfileRackInput("20")
        viewModel.saveEquipmentProfile()
        assertThat(viewModel.equipmentProfileEditor.value.rackError).isEqualTo(R.string.rack_pending)
    }

    @Test
    fun clearingEquipmentProfileRackCanBeUndone() = runTest {
        val repository = OfflineUserProfileRepository(FakeUserProfileDao())
        repository.saveProfile(
            UserProfile(
                onboardingCompleted = true,
                preferredUnit = WeightUnit.LBS,
                availableEquipment = listOf(StandardEquipment.DUMBBELL)
            )
        )
        val viewModel = ProfileViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.startNewEquipmentProfile()
        viewModel.updateEquipmentProfileRackInput("15")
        viewModel.addEquipmentProfileRackWeight()
        viewModel.updateEquipmentProfileRackInput("30")
        viewModel.addEquipmentProfileRackWeight()
        viewModel.clearEquipmentProfileRack()

        assertThat(viewModel.equipmentProfileEditor.value.dumbbellRackWeights).isEmpty()
        assertThat(viewModel.equipmentProfileEditor.value.pendingRackClearUndo).isNotNull()

        viewModel.undoClearEquipmentProfileRack()
        assertThat(viewModel.equipmentProfileEditor.value.dumbbellRackWeights).containsExactly(15.0, 30.0).inOrder()
        assertThat(viewModel.equipmentProfileEditor.value.pendingRackClearUndo).isNull()
    }
}
