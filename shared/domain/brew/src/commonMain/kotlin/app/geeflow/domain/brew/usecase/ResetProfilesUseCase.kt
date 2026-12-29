package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.ProfileReset
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Factory

@Factory
class ResetProfilesUseCase(
    private val settings: UserSettingsRepository,
    private val devices: DeviceRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
    private val brewProfileRepository: BrewProfileRepository,
) {
    suspend fun restoreDefaults(userId: Long) = reset(userId, ProfileReset.RestoreDefaults)

    suspend fun deleteAll(userId: Long) = reset(userId, ProfileReset.DeleteAll)

    suspend fun replace(batch: PreparedProfileImport): Int {
        require(batch.isArchive)
        val syncEnabled = settings.webDavSettings(batch.userId).first() != null
        return reset(batch.userId, ProfileReset.Replace(batch.profiles, syncEnabled))
    }

    @Suppress("InjectDispatcher")
    private suspend fun reset(userId: Long, action: ProfileReset) = withContext(Dispatchers.Default) {
        check(getSelectedUser().first()?.id == userId)
        val pinned = devices.devices.value.mapNotNull { it.boundProfileId }.toSet()
        brewProfileRepository.resetProfilesForUser(userId, pinned, action)
    }
}
