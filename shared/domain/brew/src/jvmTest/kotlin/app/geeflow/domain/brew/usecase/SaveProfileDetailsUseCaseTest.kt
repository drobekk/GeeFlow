package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.model.User
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

class SaveProfileDetailsUseCaseTest {
    private val profiles = mockk<BrewProfileRepository>(relaxUnitFun = true)
    private val users = mockk<UserRepository>()
    private val selected = MutableStateFlow<User?>(User(id = 7, name = "Ada"))
    private val profile = BrewProfile(
        id = 3,
        userId = 7,
        name = "Shot",
        description = "18 g in, 36 g out",
        finishCondition = Condition.Volume(45f),
        steps = listOf(ProfileStep.Pressure(30, 9f)),
        autoLinkOpen = true,
        singleDoseSettings = SingleDoseSettings(enabled = true),
        position = 4,
    )

    init {
        every { users.selectedUser } returns selected
        every { profiles.getBrewProfileById(3) } returns profile
    }

    @Test
    fun `when coffee targets are saved then volume condition and machine settings remain unchanged`() = runTest {
        val coffee = CoffeeMetadata(doseGrams = 18.0, targetYieldGrams = 36.0, targetTimeSeconds = 28.0, rating = 4.5)
        val useCase = SaveProfileDetailsUseCase(profiles, users)

        useCase(3, "New name", "Personal description", coffee)

        verify(exactly = 1) {
            profiles.updateDetails(3, 7, "New name", "Personal description", coffee)
        }
    }

    @Test
    fun `when selected user does not own profile then details are not saved`() = runTest {
        selected.value = User(id = 8, name = "Other")
        val useCase = SaveProfileDetailsUseCase(profiles, users)

        val result = runCatching { useCase(3, "Edited", "", CoffeeMetadata()) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(exactly = 0) { profiles.updateDetails(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `when a quantity is invalid then details are not saved`() = runTest {
        val useCase = SaveProfileDetailsUseCase(profiles, users)

        val result = runCatching { useCase(3, "Edited", "", CoffeeMetadata(targetYieldGrams = Double.NaN)) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(exactly = 0) { profiles.updateDetails(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `when optional details are cleared then they can all be saved empty`() = runTest {
        val useCase = SaveProfileDetailsUseCase(profiles, users)

        useCase(3, profile.name, profile.description, CoffeeMetadata())

        verify(exactly = 1) { profiles.updateDetails(3, 7, profile.name, profile.description, CoffeeMetadata()) }
    }
}
