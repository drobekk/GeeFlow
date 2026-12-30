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
    suspend fun importFile(bytes: ByteArray, expectedUserId: Long): ProfileImportResult = withContext(Dispatchers.Default) {
        val profiles = ProfileArchive.decode(bytes, expectedUserId)
        val names = append(profiles, expectedUserId, skipDuplicates = ProfileArchive.isArchive(bytes))
        ProfileImportResult(added = names.size, skipped = profiles.size - names.size)
    }

    private suspend fun append(
        profiles: List<BrewProfile>,
        userId: Long,
        skipDuplicates: Boolean = false,
    ): List<String> {
        val syncEnabled = settings.webDavSettings(userId).first() != null
        check(getSelectedUser().first()?.id == userId)
        return repository.appendProfiles(userId, profiles, checkSyncSize = syncEnabled, skipDuplicates = skipDuplicates)
    }
}

data class ProfileImportResult(val added: Int, val skipped: Int)
