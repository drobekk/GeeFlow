package app.geeflow.app.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.geeflow.data.brew.impl.BrewProfileRepositoryImpl
import app.geeflow.data.brew.impl.BrewsDao
import app.geeflow.data.brew.impl.ProfileSyncStore
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.provider.DefaultBrewProfileProvider
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.merge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileSyncStoreTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val defaults = DefaultBrewProfileProvider()
    private val repository: BrewProfileRepositoryImpl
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
        val dao = BrewsDao(database)
        val store = ProfileSyncStore(database, dao, defaults)

        repository = BrewProfileRepositoryImpl(store, dao, defaults)
    }

    @AfterTest
    fun close() = driver.close()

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
        val pin = mapOf("other" to setOf(local.entries.single().syncId))
        val profile = repository.getBrewProfilesForUser(1).single()
        val changed = profile.copy(finishCondition = Condition.Weight(30f))
        repository.applySync(1, local, ProfileCollection(local.entries, pin))

        val modifyProgram = runCatching { repository.addBrewProfile(changed) }
        val remove = runCatching { repository.removeBrewProfile(profile.id) }
        repository.updateDetails(profile.id, 1, profile.name, "Edited", profile.coffee)
        val edited = checkNotNull(repository.getBrewProfileById(profile.id))
        val next = repository.syncSnapshot(1)
        repository.applySync(1, next, ProfileCollection(next.entries, emptyMap()))
        repository.addBrewProfile(changed)

        assertTrue(modifyProgram.isFailure)
        assertTrue(remove.isFailure)
        assertTrue(edited.pinnedRemotely)
        assertEquals("Edited", edited.description)
        assertEquals(changed, repository.getBrewProfileById(profile.id))
    }

    @Test
    fun `when resetting profiles then a local pin retains its ID and content`() {
        repository.addBrewProfile(shot)
        val original = repository.getBrewProfilesForUser(1).single()

        repository.resetProfilesForUser(1, setOf(original.id))

        assertEquals(original, repository.getBrewProfileById(original.id))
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
