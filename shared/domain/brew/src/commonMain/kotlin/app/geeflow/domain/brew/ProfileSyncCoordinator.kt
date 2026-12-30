package app.geeflow.domain.brew

import app.geeflow.data.brew.ProfileSyncSource
import app.geeflow.data.brew.sync.WebDavClient
import app.geeflow.data.brew.sync.WebDavError
import app.geeflow.data.brew.sync.WebDavException
import app.geeflow.data.brew.sync.merge
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.domain.exception.NewerProfileVersionException
import app.geeflow.domain.exception.ProfileLimitExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single
import kotlin.time.Clock

@Single
class ProfileSyncCoordinator(
    private val users: UserRepository,
    private val settings: UserSettingsRepository,
    private val profiles: ProfileSyncSource,
    private val devices: DeviceRepository,
    private val client: WebDavClient,
) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<SyncState?>(null)
    val status = state.asStateFlow()

    fun account(userId: Long) = settings.webDavSettings(userId)

    fun connection(userId: Long) = combine(
        account(userId),
        settings.lastWebDavSync(userId),
        status,
    ) { config, last, sync ->
        SyncConnection(
            account = config,
            lastSyncMillis = last.takeIf { config != null },
            status = sync?.takeIf { it.userId == userId }?.result,
        )
    }

    suspend fun observe() {
        users.selectedUser
            .map { it?.id }
            .distinctUntilChanged()
            .collectLatest { userId ->
                if (userId != null) observeAccount(userId)
            }
    }

    private suspend fun observeAccount(userId: Long) {
        account(userId).collectLatest { config ->
            if (config?.automatic == true) {
                syncOnChanges(userId, config)
            }
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun syncOnChanges(userId: Long, config: WebDavSettings) {
        val changes = combine(profiles.localChanges(userId), devices.devices) { revision, machines ->
            revision to machines.profilePins()
        }

        changes
            .distinctUntilChanged()
            .debounce(DEBOUNCE_MS)
            .conflate()
            .collect {
                while (sync(userId, config) == SyncResult.Unavailable) {
                    delay(RETRY_MS)
                }
            }
    }

    suspend fun disconnect(userId: Long) = mutex.withLock {
        requireSelected(userId)
        settings.setWebDavSettings(userId, null)
        profiles.clearRemotePins(userId)
        state.value = null
    }

    @Suppress("TooGenericExceptionCaught")
    suspend fun sync(
        userId: Long,
        config: WebDavSettings,
        password: String? = null,
    ): SyncResult = mutex.withLock {
        state.value = SyncState(userId, SyncResult.Running)

        val result = try {
            requireSelected(userId)
            val secret = password ?: loadPassword(userId, config)
            exchange(userId, config, secret)

            if (password != null) {
                settings.setWebDavSettings(userId, config, password)
            }

            settings.recordWebDavSync(userId, Clock.System.now().toEpochMilliseconds())
            SyncResult.Success
        } catch (cancelled: CancellationException) {
            state.value = null
            throw cancelled
        } catch (error: Exception) {
            error.result()
        }

        state.value = SyncState(userId, result)
        result
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun loadPassword(userId: Long, config: WebDavSettings): String = try {
        settings.webDavPassword(userId, config)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        throw WebDavException(WebDavError.Access)
    }

    suspend fun setAutomatic(userId: Long, enabled: Boolean) = mutex.withLock {
        requireSelected(userId)
        val config = checkNotNull(account(userId).first())
        settings.setWebDavSettings(userId, config.copy(automatic = enabled))
    }

    private suspend fun exchange(userId: Long, config: WebDavSettings, password: String) {
        repeat(MAX_ATTEMPTS) {
            val snapshot = profiles.syncSnapshot(userId)
            val machines = devices.devices.value
            val pins = machines.profilePins(snapshot.clientId)
            val merged = client.exchange(config, password, userId) { remote ->
                snapshot.merge(remote, pins)
            }

            requireSelected(userId)
            if (machines == devices.devices.value && profiles.applySync(userId, snapshot, merged)) {
                if (merged.pins.isNotEmpty() && machines.isNotEmpty()) {
                    devices.applySyncedBindings(machines, merged.pins, profiles.syncSnapshot(userId))
                }
                return
            }
        }

        throw WebDavException(WebDavError.Conflict)
    }

    private suspend fun requireSelected(userId: Long) = check(users.selectedUser.first()?.id == userId)

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val DEBOUNCE_MS = 1500L
        const val RETRY_MS = 60000L
    }
}

data class SyncConnection(
    val account: WebDavSettings?,
    val lastSyncMillis: Long?,
    val status: SyncResult?,
)

data class SyncState(
    val userId: Long,
    val result: SyncResult,
)

enum class SyncResult {
    Running,
    Success,
    Access,
    Invalid,
    TooLarge,
    Update,
    NoETag,
    Unavailable,
}

private fun Exception.result() = when (this) {
    is ProfileLimitExceededException -> SyncResult.TooLarge
    is NewerProfileVersionException -> SyncResult.Update
    is IllegalArgumentException -> SyncResult.Invalid
    is WebDavException -> when (reason) {
        WebDavError.Access -> SyncResult.Access
        WebDavError.NoETag -> SyncResult.NoETag
        else -> SyncResult.Unavailable
    }
    else -> SyncResult.Unavailable
}
