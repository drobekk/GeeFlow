package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.transfer.ProfileArchive
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.brew.transfer.profileFileName
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.Factory
import kotlin.time.Clock

@Factory
class ExportBrewProfileUseCase(
    private val repository: BrewProfileRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
) {
    @Suppress("InjectDispatcher")
    suspend operator fun invoke(id: Long): ProfileExport {
        val userId = getSelectedUser().first()?.id ?: error("No user selected")
        val profile = requireNotNull(repository.getBrewProfileById(id))
        require(profile.userId == userId)
        val data = withContext(Dispatchers.Default) { ProfileJsonCodec.encode(profile).encodeToByteArray() }
        check(getSelectedUser().first()?.id == userId)
        return ProfileExport(profile.name.profileFileName(), data)
    }

    @Suppress("InjectDispatcher")
    suspend fun exportAll(): ProfileExport? {
        val userId = getSelectedUser().first()?.id ?: error("No user selected")
        val archive = withContext(Dispatchers.Default) {
            repository.getBrewProfilesForUser(userId).takeIf { it.isNotEmpty() }?.let(ProfileArchive::encode)
        }
        check(getSelectedUser().first()?.id == userId)
        val date = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        return archive?.let { ProfileExport("GeeFlow-profiles-$date.zip", it) }
    }
}

class ProfileExport(val fileName: String, val data: ByteArray)
