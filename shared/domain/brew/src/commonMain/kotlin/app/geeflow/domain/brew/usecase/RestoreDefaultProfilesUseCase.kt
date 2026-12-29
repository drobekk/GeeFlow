package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.device.DeviceRepository
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Factory

@Factory
class RestoreDefaultProfilesUseCase(
    private val devices: DeviceRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
    private val brewProfileRepository: BrewProfileRepository,
) {
    suspend operator fun invoke() {
        val userId = getSelectedUser().first()?.id ?: return
        val pinned = devices.devices.value.mapNotNull { it.boundProfileId }.toSet()
        brewProfileRepository.resetProfilesForUser(userId, pinned)
    }
}
