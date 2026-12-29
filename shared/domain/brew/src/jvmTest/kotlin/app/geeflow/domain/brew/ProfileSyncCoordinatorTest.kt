package app.geeflow.domain.brew

import app.geeflow.data.brew.ProfileSyncSource
import app.geeflow.data.brew.sync.ProfileCollection
import app.geeflow.data.brew.sync.ProfileSnapshot
import app.geeflow.data.brew.sync.WebDavClient
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.data.user.model.User
import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.domain.exception.ProfileLimitExceededException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileSyncCoordinatorTest {
    private val users = mockk<UserRepository>()
    private val settings = mockk<UserSettingsRepository>()
    private val profiles = mockk<ProfileSyncSource>()
    private val devices = mockk<DeviceRepository>()
    private val client = mockk<WebDavClient>()
    private val selected = MutableStateFlow<User?>(User(id = 7, name = "Ada"))
    private val account = WebDavSettings("https://example.org/dav", "Ada", true)
    private val config = MutableStateFlow<WebDavSettings?>(account)
    private val revision = MutableStateFlow(0L)
    private val coordinator = ProfileSyncCoordinator(users, settings, profiles, devices, client)

    init {
        every { users.selectedUser } returns selected
        every { profiles.localChanges(7) } returns revision
        every { devices.devices } returns MutableStateFlow(emptyList())
        every { settings.webDavSettings(7) } returns config

        coEvery { settings.recordWebDavSync(7, any()) } returns Unit
        coEvery { settings.webDavPassword(7, account) } returns "secret"

        every { profiles.syncSnapshot(7) } returns ProfileSnapshot("client", emptyList())
        every { profiles.applySync(7, any(), any()) } returns true
        coEvery { client.exchange(account, "secret", 7, any()) } returns
            ProfileCollection(emptyList(), emptyMap())
    }

    @Test
    fun `when one local change is applied then the coordinator does not repeat the exchange`() = runTest {
        backgroundScope.launch { coordinator.observe() }
        advanceTimeBy(2000)

        revision.value++
        advanceTimeBy(6000)

        verify(exactly = 2) { profiles.applySync(7, any(), any()) }
        coVerify(exactly = 2) { client.exchange(account, "secret", 7, any()) }
    }

    @Test
    fun `when automatic sync runs then initial load and a burst of edits trigger two exchanges`() = runTest {
        backgroundScope.launch { coordinator.observe() }
        advanceTimeBy(2000)

        revision.value++
        advanceTimeBy(500)
        revision.value++
        advanceTimeBy(2000)

        coVerify(exactly = 2) { settings.recordWebDavSync(7, any()) }
        coVerify(exactly = 2) { client.exchange(account, "secret", 7, any()) }
    }

    @Test
    fun `when automatic sync is off then profile changes stay local`() = runTest {
        config.value = account.copy(automatic = false)
        backgroundScope.launch { coordinator.observe() }

        revision.value++
        advanceTimeBy(5000)

        coVerify(exactly = 0) { client.exchange(any(), any(), any(), any()) }
    }

    @Test
    fun `when the user changes during a request then downloaded profiles are not applied`() = runTest {
        coEvery { client.exchange(account, "secret", 7, any()) } coAnswers {
            selected.value = null
            ProfileCollection(emptyList(), emptyMap())
        }

        val result = coordinator.sync(7, account)

        assertEquals(SyncResult.Unavailable, result)
        coVerify(exactly = 0) { settings.recordWebDavSync(7, any()) }
        verify(exactly = 0) { profiles.applySync(any(), any(), any()) }
    }

    @Test
    fun `when the merged collection is too large then sync reports the limit without recording success`() = runTest {
        coEvery { client.exchange(account, "secret", 7, any()) } throws ProfileLimitExceededException()

        val result = coordinator.sync(7, account)

        assertEquals(SyncResult.TooLarge, result)
        coVerify(exactly = 0) { settings.recordWebDavSync(7, any()) }
        verify(exactly = 0) { profiles.applySync(any(), any(), any()) }
    }
}
