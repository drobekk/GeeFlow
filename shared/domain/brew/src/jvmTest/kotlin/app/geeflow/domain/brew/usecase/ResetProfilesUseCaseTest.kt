package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.ProfileReset
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.model.User
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import io.mockk.Called
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ResetProfilesUseCaseTest {
    private val profiles = mockk<BrewProfileRepository>(relaxUnitFun = true)
    private val users = mockk<UserRepository>(relaxUnitFun = true)
    private val selected = MutableStateFlow<User?>(User(id = 7, name = "Ada"))
    private val getSelected = GetSelectedUserUseCase(users)

    init {
        every { users.selectedUser } returns selected
        every { profiles.resetProfilesForUser(any(), any()) } returns 0
    }

    @Test
    fun `when user is selected then resets only selected user profiles`() = runTest {
        val useCase = ResetProfilesUseCase(getSelected, profiles)

        useCase.restoreDefaults(7)

        verify(exactly = 1) { profiles.resetProfilesForUser(7, ProfileReset.RestoreDefaults) }
    }

    @Test
    fun `when no user is selected then leaves profiles unchanged`() = runTest {
        selected.value = null
        val useCase = ResetProfilesUseCase(getSelected, profiles)

        val result = runCatching { useCase.deleteAll(7) }

        assertTrue(result.isFailure)
        verify { profiles wasNot Called }
    }

    @Test
    fun `when the selected user changes before confirmation then no profiles are replaced`() = runTest {
        val useCase = ResetProfilesUseCase(getSelected, profiles)
        selected.value = User(id = 8, name = "Other")

        val result = runCatching { useCase.restoreDefaults(7) }

        assertIs<IllegalStateException>(result.exceptionOrNull())
        verify { profiles wasNot Called }
    }
}
