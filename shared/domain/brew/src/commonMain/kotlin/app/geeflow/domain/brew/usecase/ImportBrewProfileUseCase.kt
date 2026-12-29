package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.transfer.ProfileArchive
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Factory

@Factory
class ImportBrewProfileUseCase(
    private val repository: BrewProfileRepository,
    private val settings: UserSettingsRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
) {
    @Suppress("InjectDispatcher")
    suspend operator fun invoke(json: String, expectedUserId: Long): String = withContext(Dispatchers.Default) {
        val profile = ProfileJsonCodec.decode(json, expectedUserId)
        append(listOf(profile), expectedUserId).single()
    }

    @Suppress("InjectDispatcher")
    suspend fun prepare(bytes: ByteArray, expectedUserId: Long): PreparedProfileImport = withContext(Dispatchers.Default) {
        val profiles = ProfileArchive.decode(bytes, expectedUserId)
        check(getSelectedUser().first()?.id == expectedUserId)
        PreparedProfileImport(expectedUserId, profiles, ProfileArchive.isArchive(bytes))
    }

    @Suppress("InjectDispatcher")
    suspend fun add(batch: PreparedProfileImport): Int = withContext(Dispatchers.Default) {
        append(batch.profiles, batch.userId).size
    }

    private suspend fun append(profiles: List<BrewProfile>, userId: Long): List<String> {
        val syncEnabled = settings.webDavSettings(userId).first() != null
        check(getSelectedUser().first()?.id == userId)
        return repository.appendProfiles(userId, profiles, checkSyncSize = syncEnabled)
    }
}

class PreparedProfileImport internal constructor(
    internal val userId: Long,
    internal val profiles: List<BrewProfile>,
    val isArchive: Boolean,
) {
    val count: Int get() = profiles.size
}
