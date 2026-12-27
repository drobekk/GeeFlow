package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Factory

@Factory
class ImportBrewProfileUseCase(
    private val repository: BrewProfileRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
) {
    @Suppress("InjectDispatcher")
    suspend operator fun invoke(json: String, expectedUserId: Long): String {
        val profile = withContext(Dispatchers.Default) { ProfileJsonCodec.decode(json, expectedUserId) }
        val userId = getSelectedUser().first()?.id ?: error("No user selected")
        check(userId == expectedUserId)
        val profiles = repository.getBrewProfilesForUser(userId)
        val names = profiles.mapTo(mutableSetOf()) { it.name }
        val name = if (profile.name in names) {
            generateSequence(2) { it + 1 }.map { "${profile.name} ($it)" }.first { it !in names }
        } else {
            profile.name
        }
        val position = (profiles.maxOfOrNull { it.position } ?: -1) + 1
        repository.addBrewProfile(profile.copy(name = name, position = position))
        return name
    }
}
