package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.domain.brew.profileMachineId
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.core.annotation.Factory

@Factory
class ObserveProfileListUseCase(
    private val devices: DeviceRepository,
    private val profiles: BrewProfileRepository,
    private val selectedUser: GetSelectedUserUseCase,
) {
    operator fun invoke(deviceId: Long): Flow<List<ProfileListEntry>> = combine(
        devices.devices,
        profiles.brewProfiles,
        selectedUser(),
    ) { machines, recipes, user ->
        val pins = ProfileBindings(machines, deviceId)
        recipes.filter { it.userId == user?.id || it.id == pins.current }
            .map { profile ->
                ProfileListEntry(
                    profile = profile,
                    binding = pins.bindingOf(profile),
                    machineNames = pins.namesFor(profile),
                    canDelete = profile.userId == user?.id,
                )
            }
            .sortedByDescending { it.binding.onSelectedMachine }
    }.distinctUntilChanged()
}

internal class ProfileBindings(machines: List<Device>, deviceId: Long) {
    private val known = machines.map { it to it.profileMachineId }
    private val selected = machines.find { it.id == deviceId }
    private val machineId = selected?.profileMachineId
    private val others = machines.filterNot { it.id == deviceId }.mapNotNull { it.boundProfileId }.toSet()
    val current = selected?.boundProfileId

    fun namesFor(profile: BrewProfile): List<String> = known.mapNotNull { (device, id) ->
        device.name.takeIf { device.boundProfileId == profile.id || profile.isPinnedRemotelyTo(id) }
    }.distinct()

    fun bindingOf(profile: BrewProfile): ProfileBinding {
        val here = profile.id == current || (current == null && profile.isPinnedRemotelyTo(machineId))
        val elsewhere = profile.id in others || profile.pinnedRemotely
        return when {
            here && elsewhere -> ProfileBinding.Shared
            here -> ProfileBinding.Selected
            elsewhere -> ProfileBinding.Other
            else -> ProfileBinding.None
        }
    }
}

data class ProfileListEntry(
    val profile: BrewProfile,
    val binding: ProfileBinding,
    val machineNames: List<String>,
    val canDelete: Boolean,
)

enum class ProfileBinding {
    None,
    Selected,
    Other,
    Shared;

    val onSelectedMachine: Boolean get() = this == Selected || this == Shared
}
