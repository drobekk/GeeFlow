package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.user.model.User
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

class DeleteProfileUseCaseTest {
    private val profiles = mockk<BrewProfileRepository>(relaxUnitFun = true)
    private val selected = mockk<GetSelectedUserUseCase>()
    private val delete = DeleteProfileUseCase(profiles, selected)

    init {
        val profile = BrewProfile(
            id = 3,
            userId = 7,
            name = "Shot",
            description = "",
            program = BrewProgram.Phases(emptyList()),
            remoteMachineIds = setOf("wdg"),
        )
        every { profiles.getBrewProfileById(3) } returns profile
    }

    @Test
    fun `when deleting a pinned profile then no machine connection is required`() = runTest {
        every { selected() } returns flowOf(User(7, "Ada"))

        delete(3)

        verify(exactly = 1) { profiles.removeBrewProfile(3) }
    }

    @Test
    fun `when the selected user changes before confirmation then the profile is kept`() = runTest {
        every { selected() } returns flowOf(User(8, "Other"))

        val result = runCatching { delete(3) }

        assertTrue(result.isFailure)
        verify(exactly = 0) { profiles.removeBrewProfile(any()) }
    }
}
