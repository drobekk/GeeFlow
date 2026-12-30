package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.DeviceState
import org.koin.core.annotation.Factory

@Factory
class GetProfileEditAccessUseCase(
    private val devices: DeviceRepository,
    private val profiles: BrewProfileRepository,
    private val controllers: DeviceControllerProvider,
) {
    operator fun invoke(deviceId: Long, profileId: Long?): ProfileEditAccess {
        if (profileId == null) return ProfileEditAccess.Unpinned
        val profile = checkNotNull(profiles.brewProfiles.value.find { it.id == profileId })
        val binding = ProfileBindings(devices.devices.value, deviceId).bindingOf(profile)
        if (binding == ProfileBinding.None) return ProfileEditAccess.Unpinned
        if (!binding.onSelectedMachine) return ProfileEditAccess.ConnectionRequired

        val state = controllers.getController(deviceId).deviceState.value
        return when {
            state.connectionStatus != DeviceState.ConnectionStatus.Connected -> ProfileEditAccess.ConnectionRequired
            binding == ProfileBinding.Shared -> ProfileEditAccess.DetailsOnly
            else -> ProfileEditAccess.Bound
        }
    }
}

enum class ProfileEditAccess {
    Unpinned,
    Bound,
    DetailsOnly,
    ConnectionRequired,
}
