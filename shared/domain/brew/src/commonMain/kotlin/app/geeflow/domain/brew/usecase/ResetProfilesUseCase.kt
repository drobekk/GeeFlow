package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.ProfileReset
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Factory

@Factory
class ResetProfilesUseCase(
    private val getSelectedUser: GetSelectedUserUseCase,
    private val brewProfileRepository: BrewProfileRepository,
) {
    suspend fun restoreDefaults(userId: Long) = reset(userId, ProfileReset.RestoreDefaults)

    suspend fun deleteAll(userId: Long) = reset(userId, ProfileReset.DeleteAll)

    @Suppress("InjectDispatcher")
    private suspend fun reset(userId: Long, action: ProfileReset) = withContext(Dispatchers.Default) {
        check(getSelectedUser().first()?.id == userId)
        brewProfileRepository.resetProfilesForUser(userId, action)
    }
}
