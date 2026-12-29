package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.transfer.ProfileArchive
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.data.user.model.User
import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.domain.exception.NewerProfileVersionException
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ProfileTransferTest {
    private val profiles = mockk<BrewProfileRepository>(relaxUnitFun = true)
    private val users = mockk<UserRepository>()
    private val selected = MutableStateFlow<User?>(User(id = 7, name = "Ada"))
    private val getSelected = GetSelectedUserUseCase(users)
    private val export = ExportBrewProfileUseCase(profiles, getSelected)
    private val settings = mockk<UserSettingsRepository>()
    private val importProfile = ImportBrewProfileUseCase(profiles, settings, getSelected)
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
        every { settings.webDavSettings(any()) } returns MutableStateFlow(null)
    }

    @Test
    fun `when importing one profile then the new name is returned and local fields are reset`() = runTest {
        every { profiles.appendProfiles(7, any()) } returns listOf("Shot 2 (2)")
        val json = ProfileJsonCodec.encode(profile)

        val name = importProfile(json, 7)

        assertEquals("Shot 2 (2)", name)
        verify {
            profiles.appendProfiles(7, match { it.single().id == BrewProfile.NEW_ID && !it.single().autoLinkOpen })
        }
    }

    @Test
    fun `when the selected user changes or a file is invalid then nothing is imported`() = runTest {
        val json = ProfileJsonCodec.encode(profile)
        selected.value = User(id = 8, name = "Other")

        val changed = runCatching { importProfile(json, 7) }
        val invalid = runCatching { importProfile("{}", 8) }

        assertTrue(changed.isFailure)
        assertTrue(invalid.isFailure)
        verify(exactly = 0) { profiles.appendProfiles(any(), any(), any()) }
    }

    @Test
    fun `when filename characters are unsafe then the original name stays in the file`() = runTest {
        val source = profile.copy(name = "../Shot?*")
        every { profiles.getBrewProfileById(3) } returns source

        val file = export(3)

        assertEquals("Shot.json", file.fileName)
        assertEquals(source.name, ProfileJsonCodec.decode(file.data.decodeToString(), 7).name)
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

    @Test
    fun `when exporting all profiles then standard ZIP readers see ordered standalone JSON files`() = runTest {
        val first = profile.copy(name = "Łódź?", position = 1)
        val last = profile.copy(name = "Łódź*")
        every { profiles.getBrewProfilesForUser(7) } returns listOf(last, first)

        val archive = requireNotNull(export.exportAll())
        val bytes = archive.data
        val files = ZipInputStream(bytes.inputStream()).use { input ->
            generateSequence { input.nextEntry }.map { it.name to input.readBytes().decodeToString() }.toList()
        }
        val restored = ProfileArchive.decode(bytes, 8)

        assertTrue(archive.fileName.matches(Regex("""GeeFlow-profiles-\d{4}-\d{2}-\d{2}\.zip""")))
        assertEquals(listOf("1 - Łódź.json", "2 - Łódź.json"), files.map { it.first })
        assertEquals(listOf(first, last).map(ProfileJsonCodec::encode), files.map { it.second })
        assertEquals(listOf(first.name, last.name), restored.map { it.name })
        assertTrue(restored.all { it.userId == 8L && it.id == BrewProfile.NEW_ID })
    }

    @Test
    fun `when importing duplicate names then all copies are appended in one batch`() = runTest {
        every { profiles.appendProfiles(7, any()) } returns listOf("Shot 2 (2)", "Shot 2 (3)")
        val json = ProfileJsonCodec.encode(profile)
        val archive = zip("first.json" to json, "second.json" to json)

        val count = importProfile.add(importProfile.prepare(archive, 7))

        assertEquals(2, count)
        verify(exactly = 1) { profiles.appendProfiles(7, match { it.size == 2 }) }
    }

    @Test
    fun `when importing standalone JSON in settings then one new copy is created`() = runTest {
        every { profiles.appendProfiles(7, any()) } returns listOf(profile.name)
        val json = ProfileJsonCodec.encode(profile).encodeToByteArray()

        val count = importProfile.add(importProfile.prepare(json, 7))

        assertEquals(1, count)
        verify { profiles.appendProfiles(7, match { it.single().name == profile.name }) }
    }

    @Test
    fun `when any entry is invalid or the archive is truncated then no profiles are stored`() = runTest {
        val valid = "one.json" to ProfileJsonCodec.encode(profile)
        val newer = zip(valid, "two.json" to """{"version":99}""")
        val invalid = listOf(
            zip(),
            zip(valid, "broken.json" to "{}"),
            zip(valid, "../two.json" to valid.second),
            zip(valid, "other.txt" to valid.second),
            zip(valid).dropLast(10).toByteArray(),
            zip("huge.json" to " ".repeat(ProfileJsonCodec.MAX_FILE_BYTES + 1)),
        )

        val errors = invalid.map { runCatching { importProfile.prepare(it, 7) } }
        val version = runCatching { importProfile.prepare(newer, 7) }.exceptionOrNull()

        assertTrue(errors.all { it.exceptionOrNull() is IllegalArgumentException })
        assertIs<NewerProfileVersionException>(version)
        verify(exactly = 0) { profiles.appendProfiles(any(), any(), any()) }
    }

    @Test
    fun `when the user has no profiles then no archive is shared`() = runTest {
        every { profiles.getBrewProfilesForUser(7) } returns emptyList()

        val result = export.exportAll()

        assertEquals(null, result)
    }

    @Test
    fun `when WebDAV is configured without automatic sync then import checks collection size`() = runTest {
        val account = WebDavSettings("https://example.org/dav", "Ada", automatic = false)
        every { settings.webDavSettings(7) } returns MutableStateFlow(account)
        every { profiles.appendProfiles(7, any(), true) } returns listOf(profile.name)
        val json = ProfileJsonCodec.encode(profile)

        importProfile(json, 7)
        importProfile.add(importProfile.prepare(json.encodeToByteArray(), 7))

        verify(exactly = 2) { profiles.appendProfiles(7, any(), checkSyncSize = true) }
    }

    @Test
    fun `when preparing a single entry ZIP then it still requires a choice and never saves on account change`() = runTest {
        val json = ProfileJsonCodec.encode(profile)
        val archive = zip("one.json" to json)

        val batch = importProfile.prepare(archive, 7)
        val single = importProfile.prepare(json.encodeToByteArray(), 7)
        selected.value = User(id = 8, name = "Other")
        val changed = runCatching { importProfile.add(batch) }

        assertTrue(batch.isArchive)
        assertEquals(1, batch.count)
        assertFalse(single.isArchive)
        assertTrue(changed.isFailure)
        verify(exactly = 0) { profiles.appendProfiles(any(), any(), any()) }
    }

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, json) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(json.encodeToByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
