package app.geeflow.presentation.feature.user.settings.brewing.webdav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.geeflow.data.user.model.WebDavSettings
import app.geeflow.domain.brew.SyncResult
import app.geeflow.navigation.Navigator
import app.geeflow.navigation.NavigatorEffect
import app.geeflow.ui.LastSync
import app.geeflow.ui.components.GeeFlowDialogContent
import app.geeflow.ui.components.GeeFlowListItem
import app.geeflow.ui.components.GeeFlowOutlinedTextField
import app.geeflow.ui.components.GeeFlowSwitch
import app.geeflow.ui.components.VerticalSpacer
import app.geeflow.ui.theme.GeeFlowComponentPreview
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import geeflow.shared.core.ui.generated.resources.common_disconnect
import geeflow.shared.core.ui.generated.resources.common_user_name
import geeflow.shared.core.ui.generated.resources.dav_error
import geeflow.shared.core.ui.generated.resources.profile_limit_exceeded
import geeflow.shared.feature.user.settings.generated.resources.Res
import geeflow.shared.feature.user.settings.generated.resources.dav_access
import geeflow.shared.feature.user.settings.generated.resources.dav_auto
import geeflow.shared.feature.user.settings.generated.resources.dav_etag
import geeflow.shared.feature.user.settings.generated.resources.dav_folder
import geeflow.shared.feature.user.settings.generated.resources.dav_http_warning
import geeflow.shared.feature.user.settings.generated.resources.dav_invalid
import geeflow.shared.feature.user.settings.generated.resources.dav_password
import geeflow.shared.feature.user.settings.generated.resources.dav_permission
import geeflow.shared.feature.user.settings.generated.resources.dav_sync
import geeflow.shared.feature.user.settings.generated.resources.dav_title
import geeflow.shared.feature.user.settings.generated.resources.dav_update
import geeflow.shared.feature.user.settings.generated.resources.dav_when
import org.jetbrains.compose.resources.stringResource
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Composable
internal fun WebDavDialog(
    viewModel: WebDavViewModel,
    navigator: Navigator,
) {
    val state by viewModel.viewState.collectAsStateWithLifecycle()

    NavigatorEffect(navigator, viewModel.navEvent)

    val requestAccess = rememberNetworkAccess { granted ->
        viewModel.handleEvent(if (granted) WebDavEvent.Sync else WebDavEvent.PermissionDenied)
    }

    WebDavContent(
        state = state,
        form = viewModel.form,
        onEvent = { event ->
            if (event == WebDavEvent.Sync && viewModel.form.requiresNetworkAccess) {
                requestAccess()
            } else {
                viewModel.handleEvent(event)
            }
        },
    )
}

@Composable
internal expect fun rememberNetworkAccess(onResult: (Boolean) -> Unit): () -> Unit

@Composable
private fun WebDavContent(
    state: WebDavViewState,
    form: WebDavForm,
    onEvent: (WebDavEvent) -> Unit,
) {
    val idle = state.ready && state.status != SyncResult.Running
    val connected = state.account != null

    Surface(shape = MaterialTheme.shapes.large) {
        GeeFlowDialogContent(
            title = stringResource(Res.string.dav_title),
            onCloseClick = { onEvent(WebDavEvent.Back) },
        ) {
            VerticalSpacer(16.dp)

            AccountFields(
                form = form,
                state = state,
                idle = idle,
            )

            VerticalSpacer(16.dp)

            GeeFlowListItem(
                title = stringResource(Res.string.dav_auto),
                subtitle = stringResource(Res.string.dav_when),
                contentPadding = PaddingValues(0.dp),
            )

            VerticalSpacer(8.dp)

            GeeFlowSwitch(
                checked = state.account?.automatic ?: state.automatic,
                onCheckedChange = { onEvent(WebDavEvent.Automatic(it)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = idle,
            )

            if (state.status == SyncResult.Running) {
                VerticalSpacer(12.dp)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            SyncError(state)

            VerticalSpacer(24.dp)

            SyncActions(
                connected = connected,
                idle = idle,
                canSync = form.isComplete(connected),
                onEvent = onEvent,
            )

            if (connected) {
                VerticalSpacer(8.dp)

                LastSync(
                    timestampMillis = state.lastSyncMillis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SyncActions(
    connected: Boolean,
    idle: Boolean,
    canSync: Boolean,
    onEvent: (WebDavEvent) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        if (connected) {
            TextButton(
                enabled = idle,
                onClick = { onEvent(WebDavEvent.Disconnect) },
            ) {
                Text(stringResource(CoreRes.string.common_disconnect))
            }
        }

        Button(
            enabled = idle && canSync,
            onClick = { onEvent(WebDavEvent.Sync) },
        ) {
            Text(stringResource(Res.string.dav_sync))
        }
    }
}

@Composable
private fun AccountFields(
    form: WebDavForm,
    state: WebDavViewState,
    idle: Boolean,
) {
    GeeFlowOutlinedTextField(
        state = form.folder,
        label = { Text(stringResource(Res.string.dav_folder)) },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        enabled = idle,
        readOnly = state.account != null,
        lineLimits = TextFieldLineLimits.SingleLine,
    )

    if (form.usesHttp) {
        VerticalSpacer(8.dp)
        Text(
            text = stringResource(Res.string.dav_http_warning),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    VerticalSpacer(16.dp)

    GeeFlowOutlinedTextField(
        state = form.username,
        label = { Text(stringResource(CoreRes.string.common_user_name)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = idle,
        readOnly = state.account != null,
        lineLimits = TextFieldLineLimits.SingleLine,
    )

    if (state.account == null || state.status == SyncResult.Access) {
        VerticalSpacer(16.dp)

        OutlinedSecureTextField(
            state = form.password,
            label = { Text(stringResource(Res.string.dav_password)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = idle,
            shape = MaterialTheme.shapes.large,
        )
    }
}

@Composable
private fun SyncError(state: WebDavViewState) {
    val message = when {
        state.permissionDenied -> Res.string.dav_permission
        state.status == SyncResult.Access -> Res.string.dav_access
        state.status == SyncResult.TooLarge -> CoreRes.string.profile_limit_exceeded
        state.status == SyncResult.Invalid -> Res.string.dav_invalid
        state.status == SyncResult.Update -> Res.string.dav_update
        state.status == SyncResult.NoETag -> Res.string.dav_etag
        state.status == SyncResult.Unavailable -> CoreRes.string.dav_error
        else -> return
    }

    VerticalSpacer(12.dp)

    Text(
        text = stringResource(message),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun SetupPreview() {
    WebDavContent(
        state = WebDavViewState(ready = true),
        form = remember { WebDavForm() },
        onEvent = {},
    )
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun LocalHttpPreview() {
    AccountPreview(status = SyncResult.Success, folder = "http://192.168.1.10/dav")
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun ConnectedPreview() {
    AccountPreview(status = SyncResult.Success)
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun AccessErrorPreview() {
    AccountPreview(status = SyncResult.Access)
}

@Composable
private fun AccountPreview(status: SyncResult, folder: String = "https://example.org/dav/coffee") {
    val account = WebDavSettings(
        folder = folder,
        username = "Alex",
        automatic = true,
    )

    WebDavContent(
        state = WebDavViewState(
            ready = true,
            account = account,
            lastSyncMillis = 1_798_480_000_000L,
            status = status,
        ),
        form = remember { WebDavForm(account) },
        onEvent = {},
    )
}
