package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Factory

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
        val json = withContext(Dispatchers.Default) { ProfileJsonCodec.encode(profile) }
        check(getSelectedUser().first()?.id == userId)
        return ProfileExport(profile.name.fileName(), json)
    }

    private fun String.fileName(): String {
        val name = filter { it !in FORBIDDEN_CHARACTERS && !it.isISOControl() }
            .take(MAX_NAME_LENGTH).trim { it.isWhitespace() || it == '.' }
            .removeSuffix(".json").ifBlank { "GeeFlow-profile" }
        return "$name.json"
    }
}

data class ProfileExport(val fileName: String, val json: String)

private const val FORBIDDEN_CHARACTERS = """<>:"/\|?*"""
private const val MAX_NAME_LENGTH = 60
