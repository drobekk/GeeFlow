package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.model.User
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileTransferTest {
    private val profiles = mockk<BrewProfileRepository>(relaxUnitFun = true)
    private val users = mockk<UserRepository>()
    private val selected = MutableStateFlow<User?>(User(id = 7, name = "Ada"))
    private val getSelected = GetSelectedUserUseCase(users)
    private val export = ExportBrewProfileUseCase(profiles, getSelected)
    private val importProfile = ImportBrewProfileUseCase(profiles, getSelected)
    private val profile = BrewProfile(
        id = 3,
        userId = 7,
        name = "Shot 2",
        description = "Recipe",
        finishCondition = null,
        steps = listOf(ProfileStep.Pressure(30, 9f)),
        autoLinkOpen = true,
        position = 4,
    )

    init {
        every { users.selectedUser } returns selected
    }

    @Test
    fun `when repeatedly importing then gaps are filled and copies are appended`() = runTest {
        val existing = mutableListOf(profile, profile.copy(id = 4, name = "Shot 2 (3)", position = 8))
        every { profiles.getBrewProfilesForUser(7) } returns existing
        every { profiles.addBrewProfile(any()) } answers { existing += firstArg<BrewProfile>() }
        val json = ProfileJsonCodec.encode(profile)

        val first = importProfile(json, 7)
        val second = importProfile(json, 7)

        assertEquals("Shot 2 (2)", first)
        assertEquals("Shot 2 (4)", second)
        assertEquals(profile.copy(id = BrewProfile.NEW_ID, name = first, position = 9, autoLinkOpen = false), existing[2])
        assertEquals(10, existing.last().position)
        assertEquals(profile, existing.first())
    }

    @Test
    fun `when the selected user changes or a file is invalid then nothing is imported`() = runTest {
        val json = ProfileJsonCodec.encode(profile)
        selected.value = User(id = 8, name = "Other")

        val changed = runCatching { importProfile(json, 7) }
        val invalid = runCatching { importProfile("{}", 8) }

        assertTrue(changed.isFailure)
        assertTrue(invalid.isFailure)
        verify(exactly = 0) { profiles.addBrewProfile(any()) }
    }

    @Test
    fun `when filename characters are unsafe then the original name stays in the file`() = runTest {
        val source = profile.copy(name = "../Shot?*")
        every { profiles.getBrewProfileById(3) } returns source

        val file = export(3)

        assertEquals("Shot.json", file.fileName)
        assertEquals(source.name, ProfileJsonCodec.decode(file.json, 7).name)
    }

    @Test
    fun `when profile is missing or belongs to someone else then export fails`() = runTest {
        every { profiles.getBrewProfileById(3) } returns profile.copy(userId = 8)
        every { profiles.getBrewProfileById(4) } returns null

        val foreign = runCatching { export(3) }
        val missing = runCatching { export(4) }
        selected.value = null
        val noUser = runCatching { export(3) }

        assertTrue(foreign.isFailure)
        assertTrue(missing.isFailure)
        assertTrue(noUser.isFailure)
    }
}
