package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Factory

@Factory
class DeleteProfileUseCase(
    private val brewProfileRepository: BrewProfileRepository,
    private val getSelectedUser: GetSelectedUserUseCase,
) {
    suspend operator fun invoke(profileId: Long) {
        val userId = getSelectedUser().first()?.id ?: return
        val profile = brewProfileRepository.getBrewProfileById(profileId) ?: return
        check(profile.userId == userId)
        brewProfileRepository.removeBrewProfile(profileId)
    }
}
