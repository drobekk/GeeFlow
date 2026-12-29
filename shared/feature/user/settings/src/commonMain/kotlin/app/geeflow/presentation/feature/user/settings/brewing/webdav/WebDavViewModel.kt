package app.geeflow.presentation.feature.user.settings.brewing.webdav

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.data.user.model.localWebDavHost
import app.geeflow.domain.brew.ProfileSyncCoordinator
import app.geeflow.domain.brew.SyncResult
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
internal class WebDavViewModel(
    private val coordinator: ProfileSyncCoordinator,
    selectedUser: GetSelectedUserUseCase,
) : BaseViewModel<WebDavViewState, Unit>(WebDavViewState()) {
    val form = WebDavForm()

    private var userId: Long? = null

    init {
        launch {
            selectedUser()
                .map { it?.id }
                .distinctUntilChanged()
                .collectLatest { id ->
                    userId = id
                    form.clear()
                    modify { WebDavViewState() }

                    if (id != null) observeConnection(id)
                }
        }
    }

    private suspend fun observeConnection(id: Long) {
        coordinator.connection(id).collect { (account, lastSync, status) ->
            if (account != null && account != viewState.value.account) {
                form.load(account)
            }

            modify {
                copy(
                    ready = true,
                    account = account,
                    lastSyncMillis = lastSync,
                    status = status,
                )
            }
        }
    }

    fun handleEvent(event: WebDavEvent) {
        if (event == WebDavEvent.Back) return navigateBack()

        val id = userId ?: return
        val state = viewState.value
        if (!state.ready || state.status == SyncResult.Running) return

        launchCatching({ modify { copy(status = SyncResult.Unavailable) } }) {
            when (event) {
                WebDavEvent.Back -> Unit
                WebDavEvent.PermissionDenied -> modify { copy(permissionDenied = true) }
                WebDavEvent.Sync -> {
                    modify { copy(permissionDenied = false) }
                    sync(id, state)
                }
                WebDavEvent.Disconnect -> disconnect(id)
                is WebDavEvent.Automatic -> setAutomatic(id, event.enabled)
            }
        }
    }

    private suspend fun sync(id: Long, state: WebDavViewState) {
        val config = state.account ?: WebDavSettings(
            folder = form.folder.text.toString().trim(),
            username = form.username.text.toString().trim(),
            automatic = state.automatic,
        )
        val secret = form.password.text.toString().ifEmpty { null }

        if (coordinator.sync(id, config, secret) == SyncResult.Success) {
            form.password.clearText()
        }
    }

    private suspend fun disconnect(id: Long) {
        coordinator.disconnect(id)
        form.clear()
        modify { WebDavViewState(ready = true) }
    }

    private suspend fun setAutomatic(id: Long, enabled: Boolean) {
        if (viewState.value.account == null) {
            modify { copy(automatic = enabled) }
        } else {
            coordinator.setAutomatic(id, enabled)
        }
    }
}

internal class WebDavForm(account: WebDavSettings? = null) {
    val folder = TextFieldState(account?.folder.orEmpty())
    val username = TextFieldState(account?.username.orEmpty())
    val password = TextFieldState()

    private val address get() = folder.text.toString().trim()
    val usesHttp get() = address.startsWith("http://", ignoreCase = true)
    val requiresNetworkAccess get() = localWebDavHost(address)?.startsWith("127.") == false

    fun isComplete(connected: Boolean): Boolean =
        (!usesHttp || localWebDavHost(address) != null) &&
            folder.text.isNotBlank() && username.text.isNotBlank() && (connected || password.text.isNotEmpty())

    fun load(account: WebDavSettings) {
        folder.setTextAndPlaceCursorAtEnd(account.folder)
        username.setTextAndPlaceCursorAtEnd(account.username)
    }

    fun clear() {
        password.clearText()
        username.clearText()
        folder.clearText()
    }
}

internal data class WebDavViewState(
    val permissionDenied: Boolean = false,
    val ready: Boolean = false,
    val account: WebDavSettings? = null,
    val automatic: Boolean = false,
    val lastSyncMillis: Long? = null,
    val status: SyncResult? = null,
)

internal sealed interface WebDavEvent {
    data object Back : WebDavEvent
    data object PermissionDenied : WebDavEvent
    data object Sync : WebDavEvent
    data object Disconnect : WebDavEvent
    data class Automatic(val enabled: Boolean) : WebDavEvent
}
