package app.geeflow.app.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.geeflow.data.brew.ProfileReset
import app.geeflow.data.brew.impl.BrewProfileRepositoryImpl
import app.geeflow.data.brew.impl.BrewsDao
import app.geeflow.data.brew.impl.ProfileBatchStore
import app.geeflow.data.brew.impl.ProfileSyncStore
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.provider.DefaultBrewProfileProvider
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfilePin
import app.geeflow.data.brew.sync.merge
import app.geeflow.data.brew.transfer.ProfileJsonCodec
import app.geeflow.data.device.impl.DeviceRepositoryImpl
import app.geeflow.data.device.impl.DevicesDao
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import app.geeflow.domain.exception.ProfileLimitExceededException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileSyncStoreTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val defaults = DefaultBrewProfileProvider()
    private val repository: BrewProfileRepositoryImpl
    private val devices: DeviceRepositoryImpl
    private val shot = BrewProfile(
        userId = 1,
        name = "Espresso",
        description = "Original",
        finishCondition = null,
        steps = listOf(ProfileStep.Pressure(30, 9f)),
    )

    init {
        AppDatabase.Schema.create(driver)
        driver.execute(null, "INSERT INTO users (id, name) VALUES (1, 'A'), (2, 'B')", 0)
        val database = AppDatabaseModule().appDatabase(object : DatabaseDriverFactory {
            override fun createDriver() = driver
        })
        devices = DeviceRepositoryImpl(DevicesDao(database))
        val dao = BrewsDao(database, AppDatabaseModule().profileBindingCleaner(database))
        val store = ProfileSyncStore(database, dao, defaults)

        val batches = ProfileBatchStore(database, dao, store, defaults)
        repository = BrewProfileRepositoryImpl(store, dao, batches)
    }

    @AfterTest
    fun close() = driver.close()

    @Test
    fun `when a local machine changes profile then other machines keep their pins`() {
        repository.addBrewProfile(shot)
        val local = repository.syncSnapshot(1)
        val entry = local.entries.single()
        val id = checkNotNull(entry.profile).id
        val pins = mapOf("a" to ProfilePin(entry.syncId, 10, "phone"), "b" to ProfilePin(entry.syncId, 20, "tablet"))
        repository.applySync(1, local, ProfileCollection(local.entries, pins))

        repository.clearMachinePin("a")
        val remaining = checkNotNull(repository.getBrewProfileById(id))
        repository.clearMachinePin("b")
        val released = checkNotNull(repository.getBrewProfileById(id))

        assertEquals(setOf("b"), remaining.remoteMachineIds)
        assertFalse(released.pinnedRemotely)
    }

    @Test
    fun `when a deletion closes a position gap then only the deletion counts as a local edit`() = runTest {
        repository.addBrewProfile(shot)
        repository.addBrewProfile(shot.copy(name = "Second", position = 1))
        val first = repository.getBrewProfilesForUser(1).first()
        val before = repository.localChanges(1).first()

        repository.removeBrewProfile(first.id)
        val deleted = repository.localChanges(1).first()

        val snapshot = repository.syncSnapshot(1)
        val remote = ProfileCollection(emptyList(), emptyMap())
        val merged = snapshot.merge(remote, emptySet())
        val applied = repository.applySync(1, snapshot, merged)
        val after = repository.localChanges(1).first()

        assertTrue(applied)
        assertEquals(0, repository.getBrewProfilesForUser(1).single().position)
        assertNotEquals(before, deleted)
        assertEquals(deleted, after)
        assertEquals(0L, repository.localChanges(2).first())
    }

    @Test
    fun `when the same collection reaches two devices then edits and deletions follow the stable ID`() {
        repository.addBrewProfile(shot)
        val original = repository.syncSnapshot(1).entries.single()
        copyCollection(1, 2)
        val copy = repository.getBrewProfilesForUser(2).single()

        repository.updateDetails(copy.id, 2, "Renamed", "New", shot.coffee)
        copyCollection(2, 1)
        val updated = repository.syncSnapshot(1).entries.single()

        repository.removeBrewProfile(copy.id)
        copyCollection(2, 1)
        repository.seedDefaultProfilesIfEmpty(1)

        assertNotEquals(original.profile?.id, copy.id)
        assertEquals(original.syncId, updated.syncId)
        assertEquals(original.profile?.id, updated.profile?.id)
        assertEquals("Renamed", updated.profile?.name)
        assertNull(repository.syncSnapshot(1).entries.single().profile)
        assertTrue(repository.getBrewProfilesForUser(1).isEmpty())
    }

    @Test
    fun `when a profile changes during upload then stale results cannot overwrite the edit`() {
        repository.addBrewProfile(shot)
        val before = repository.syncSnapshot(1)
        val profile = repository.getBrewProfilesForUser(1).single()
        repository.addBrewProfile(profile.copy(name = "Edited"))

        val applied = repository.applySync(1, before, ProfileCollection(before.entries, emptyMap()))

        assertFalse(applied)
        assertEquals("Edited", repository.getBrewProfilesForUser(1).single().name)
    }

    @Test
    fun `when both devices have factory profiles then synchronization keeps one set`() {
        repository.seedDefaultProfilesIfEmpty(1)
        repository.seedDefaultProfilesIfEmpty(2)

        copyCollection(1, 2)

        assertEquals(defaults.getDefaultProfiles(2).size, repository.getBrewProfilesForUser(2).size)
    }

    @Test
    fun `when the other device releases a pin then program edits become available again`() {
        repository.addBrewProfile(shot)
        val local = repository.syncSnapshot(1)
        val pin = mapOf("machine" to ProfilePin(local.entries.single().syncId, 1, "other"))
        val profile = repository.getBrewProfilesForUser(1).single()
        val changed = profile.copy(finishCondition = Condition.Weight(30f))
        repository.applySync(1, local, ProfileCollection(local.entries, pin))

        val modifyProgram = runCatching { repository.addBrewProfile(changed) }
        repository.updateDetails(profile.id, 1, profile.name, "Edited", profile.coffee)
        val edited = checkNotNull(repository.getBrewProfileById(profile.id))
        val next = repository.syncSnapshot(1)
        repository.applySync(1, next, ProfileCollection(next.entries, emptyMap()))
        repository.addBrewProfile(changed)

        assertTrue(modifyProgram.isFailure)
        assertTrue(edited.pinnedRemotely)
        assertTrue(edited.isPinnedRemotelyTo("machine"))
        assertFalse(edited.isPinnedRemotelyTo("other"))
        assertEquals("Edited", edited.description)
        assertEquals(changed, repository.getBrewProfileById(profile.id))
    }

    @Test
    fun `when deleting a profile bound to several machines then local and remote references are cleared`() {
        repository.addBrewProfile(shot)
        val snapshot = repository.syncSnapshot(1)
        val entry = snapshot.entries.single()
        val id = checkNotNull(entry.profile).id
        val remote = mapOf("remote" to ProfilePin(entry.syncId, 20, "phone"))
        repository.applySync(1, snapshot, ProfileCollection(snapshot.entries, remote))
        bindMachine(id, "A")
        bindMachine(id, "B")

        repository.removeBrewProfile(id)

        assertNull(repository.getBrewProfileById(id))
        assertTrue(devices.devices.value.size == 2)
        assertTrue(devices.devices.value.all { it.boundProfileId == null && it.boundAt == 0L })
        assertNull(repository.syncSnapshot(1).entries.single().profile)
        assertNoPins()
    }

    @Test
    fun `when WebDAV deletes a bound profile then the device list releases the binding`() {
        repository.addBrewProfile(shot)
        copyCollection(1, 2)
        val local = repository.getBrewProfilesForUser(2).single()
        bindMachine(local.id, "A")
        repository.removeBrewProfile(repository.getBrewProfilesForUser(1).single().id)

        copyCollection(1, 2)

        assertNull(devices.devices.value.single().boundProfileId)
        assertNull(repository.getBrewProfileById(local.id))
    }

    @Test
    fun `when a reorder races a recipe edit then both changes survive on both devices`() {
        repository.addBrewProfile(shot)
        repository.addBrewProfile(shot.copy(name = "Second", position = 1))
        copyCollection(1, 2)
        val local = repository.getBrewProfilesForUser(1)
        val other = repository.getBrewProfilesForUser(2).first()
        val before = repository.syncSnapshot(1)

        repository.updateDetails(other.id, 2, "Edited", "New", shot.coffee)
        repository.updateBrewProfilesPositions(local.reversed())
        val reordered = repository.syncSnapshot(1)
        copyCollection(1, 2)
        copyCollection(2, 1)

        assertEquals(before.entries.map { it.revision }.reversed(), reordered.entries.map { it.revision })
        assertEquals(listOf("Second", "Edited"), repository.getBrewProfilesForUser(1).map { it.name })
        assertEquals(listOf("Second", "Edited"), repository.getBrewProfilesForUser(2).map { it.name })
        assertEquals(reordered.order, repository.syncSnapshot(2).order)
    }

    @Test
    fun `when importing a batch then names fill gaps and WebDAV receives one ordered change`() = runTest {
        repository.addBrewProfile(shot)
        repository.addBrewProfile(shot.copy(name = "Espresso (3)", position = 8))
        val before = repository.localChanges(1).first()

        val names = repository.appendProfiles(1, listOf(shot, shot))
        val local = repository.getBrewProfilesForUser(1)
        copyCollection(1, 2)

        assertEquals(listOf("Espresso (2)", "Espresso (4)"), names)
        assertEquals(listOf(9, 10), local.takeLast(2).map { it.position })
        assertEquals(before + 1, repository.localChanges(1).first())
        assertEquals(local.map { it.name }, repository.getBrewProfilesForUser(2).map { it.name })
    }

    @Test
    fun `when the second insert fails then profiles and sync records roll back together`() = runTest {
        val before = repository.syncSnapshot(1)
        driver.execute(
            null,
            """CREATE TRIGGER reject_second BEFORE INSERT ON brew_profiles
                WHEN NEW.name = 'Second' BEGIN SELECT RAISE(ABORT, 'rejected'); END""",
            0,
        )

        val result = runCatching { repository.appendProfiles(1, listOf(shot, shot.copy(name = "Second"))) }

        assertTrue(result.isFailure)
        assertTrue(repository.getBrewProfilesForUser(1).isEmpty())
        assertEquals(before, repository.syncSnapshot(1))
        assertEquals(0L, repository.localChanges(1).first())
    }

    @Test
    fun `when an offline device imports profiles then a remote reorder wins and copies stay ordered`() {
        repository.addBrewProfile(shot)
        repository.addBrewProfile(shot.copy(name = "Second", position = 1))
        copyCollection(1, 2)
        repository.updateBrewProfilesPositions(repository.getBrewProfilesForUser(1).reversed())
        val order = repository.syncSnapshot(1).order
        val imports = listOf(shot.copy(userId = 2, name = "Third"), shot.copy(userId = 2, name = "Fourth"))

        repository.appendProfiles(2, imports, checkSyncSize = true)
        copyCollection(2, 1)
        copyCollection(1, 2)

        val expected = listOf("Second", "Espresso", "Third", "Fourth")
        assertEquals(expected, repository.getBrewProfilesForUser(1).map { it.name })
        assertEquals(expected, repository.getBrewProfilesForUser(2).map { it.name })
        assertEquals(order, repository.syncSnapshot(2).order)
    }

    @Test
    fun `when the duplicate suffix makes a profile too large then no copies are saved`() {
        repository.addBrewProfile(shot)
        val before = repository.syncSnapshot(1)
        val full = maximumSizeProfile()

        val result = runCatching { repository.appendProfiles(1, listOf(shot.copy(name = "Other"), full)) }

        assertIs<ProfileLimitExceededException>(result.exceptionOrNull())
        assertEquals(before, repository.syncSnapshot(1))
    }

    @Test
    fun `when existing profiles and imports together exceed the WebDAV limit then the import rolls back`() {
        repository.addBrewProfile(shot.copy(name = "Existing", description = "x".repeat(1024)))
        val before = repository.syncSnapshot(1)
        val full = maximumSizeProfile()
        val copies = List(4) { full.copy(name = "New $it") }

        val result = runCatching { repository.appendProfiles(1, copies, checkSyncSize = true) }

        assertIs<ProfileLimitExceededException>(result.exceptionOrNull())
        assertEquals(before, repository.syncSnapshot(1))
    }

    @Test
    fun `when deleting all profiles then deletion syncs and defaults stay deleted on restart`() = runTest {
        repository.seedDefaultProfilesIfEmpty(1)
        copyCollection(1, 2)
        val before = repository.localChanges(1).first()

        repository.resetProfilesForUser(1, ProfileReset.DeleteAll)
        repository.seedDefaultProfilesIfEmpty(1)
        copyCollection(1, 2)
        repository.seedDefaultProfilesIfEmpty(2)

        assertTrue(repository.getBrewProfilesForUser(1).isEmpty())
        assertTrue(repository.getBrewProfilesForUser(2).isEmpty())
        assertEquals(before + 1, repository.localChanges(1).first())
    }

    @Test
    fun `when deleting profiles then local and remote pins are cleared and only one change is published`() = runTest {
        repository.appendProfiles(1, listOf(shot, shot.copy(name = "Remote"), shot.copy(name = "Remove")))
        val current = repository.syncSnapshot(1)
        val remote = mapOf("machine" to ProfilePin(current.entries[1].syncId, 1, "other"))
        repository.applySync(1, current, ProfileCollection(current.entries, remote))
        val original = repository.getBrewProfilesForUser(1)
        val before = repository.localChanges(1).first()

        bindMachine(original.first().id, "A")
        val count = repository.resetProfilesForUser(1, ProfileReset.DeleteAll)

        assertEquals(3, count)
        assertTrue(repository.getBrewProfilesForUser(1).isEmpty())
        assertNull(devices.devices.value.single().boundProfileId)
        assertNoPins()
        assertEquals(before + 1, repository.localChanges(1).first())
    }

    @Test
    fun `when merging a ZIP twice then changed recipes are numbered once and duplicates never trigger sync`() = runTest {
        repository.addBrewProfile(shot)
        val before = repository.localChanges(1).first()
        val changed = shot.copy(description = "Changed")
        val archive = listOf(shot, changed, changed, shot.copy(name = "New"))

        val first = repository.appendProfiles(1, archive, checkSyncSize = true, skipDuplicates = true)
        val second = repository.appendProfiles(1, archive, checkSyncSize = true, skipDuplicates = true)

        assertEquals(listOf("Espresso (2)", "New"), first)
        assertTrue(second.isEmpty())
        val profiles = repository.getBrewProfilesForUser(1)
        assertEquals(listOf("Espresso", "Espresso (2)", "New"), profiles.map { it.name })
        assertEquals(shot.description, profiles.first().description)
        assertEquals(changed.description, profiles[1].description)
        assertEquals(before + 1, repository.localChanges(1).first())
    }

    @Test
    fun `when restoring defaults with a moved pin then all positions are contiguous and unique`() {
        repository.seedDefaultProfilesIfEmpty(1)
        repository.addBrewProfile(shot.copy(position = 20, name = "Pinned"))
        val pinned = repository.getBrewProfilesForUser(1).last()

        bindMachine(pinned.id, "A")

        repository.resetProfilesForUser(1, ProfileReset.RestoreDefaults)
        val result = repository.getBrewProfilesForUser(1)

        assertNull(devices.devices.value.single().boundProfileId)
        assertEquals(result.indices.toList(), result.map { it.position })
        assertEquals(defaults.getDefaultProfiles(1).map { it.name }, result.map { it.name })
    }

    @Test
    fun `when merging an existing profile then its ID position and local settings stay unchanged`() {
        repository.addBrewProfile(shot.copy(autoLinkOpen = true, position = 7))
        val pinned = repository.getBrewProfilesForUser(1).single()
        val incoming = ProfileJsonCodec.decode(ProfileJsonCodec.encode(pinned), 1)

        val added = repository.appendProfiles(1, listOf(incoming), checkSyncSize = true, skipDuplicates = true)

        assertTrue(added.isEmpty())
        assertEquals(pinned, repository.getBrewProfilesForUser(1).single())
    }

    private fun bindMachine(profileId: Long, name: String) {
        val id = devices.addDevice(Device(name = name, connection = DeviceConnection.Ble(name, name)))
        devices.bindProfile(id, profileId)
        assertEquals(profileId, devices.getDeviceById(id)?.boundProfileId)
    }

    private fun assertNoPins() {
        val pins = driver.executeQuery(
            null,
            "SELECT count(*) FROM profile_machine_pins",
            { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0))
            },
            0,
        ).value
        assertEquals(0L, pins)
    }

    private fun maximumSizeProfile(): BrewProfile {
        val empty = shot.copy(description = "")
        val overhead = ProfileJsonCodec.encode(empty).encodeToByteArray().size
        return empty.copy(description = "x".repeat(ProfileJsonCodec.MAX_FILE_BYTES - overhead))
    }

    private fun copyCollection(source: Long, target: Long) {
        val sourceSnapshot = repository.syncSnapshot(source)
        val remote = ProfileCollection(
            entries = sourceSnapshot.entries,
            pins = emptyMap(),
            order = sourceSnapshot.order,
        )

        val local = repository.syncSnapshot(target)
        check(repository.applySync(target, local, local.merge(remote, emptySet())))
    }
}
