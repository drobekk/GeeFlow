package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.user.UserRepository
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Factory

/** Updates descriptive fields without binding or changing the machine's program. */
@Factory
class SaveProfileDetailsUseCase(
    private val profiles: BrewProfileRepository,
    private val users: UserRepository,
) {
    suspend operator fun invoke(id: Long, name: String, description: String, coffee: CoffeeMetadata) {
        require(name.isNotBlank()) { "Profile name is required" }
        coffee.validate()
        val userId = users.selectedUser.first()?.id ?: error("No user selected")
        val profile = profiles.getBrewProfileById(id) ?: error("Profile no longer exists")
        require(profile.userId == userId) { "Profile belongs to another user" }
        profiles.updateDetails(id, userId, name, description, coffee)
    }
}
