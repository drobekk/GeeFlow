package app.geeflow.presentation.feature.user.settings.brewing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.geeflow.data.brew.transfer.ProfileArchive
import app.geeflow.navigation.Navigator
import app.geeflow.navigation.NavigatorEffect
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.AutoConnectChanged
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.BackClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.DeleteProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ExportProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ImportProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.RestoreProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.TemperatureUnitClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.WebDavClicked
import app.geeflow.presentation.feature.user.settings.brewing.components.BrewingPreferencesDialogs
import app.geeflow.ui.components.GeeFlowDetailScaffold
import app.geeflow.ui.components.GeeFlowNavigationListItem
import app.geeflow.ui.components.GeeFlowToggleListItem
import app.geeflow.ui.components.VerticalSpacer
import app.geeflow.ui.files.pickFileBytes
import app.geeflow.ui.files.shareFile
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import app.geeflow.ui.theme.GeeFlowScreenPreview
import app.geeflow.ui.theme.GeeFlowTheme
import geeflow.shared.feature.user.settings.generated.resources.Res
import geeflow.shared.feature.user.settings.generated.resources.dav_profiles
import geeflow.shared.feature.user.settings.generated.resources.dav_title
import geeflow.shared.feature.user.settings.generated.resources.profiles_delete
import geeflow.shared.feature.user.settings.generated.resources.profiles_delete_description
import geeflow.shared.feature.user.settings.generated.resources.profiles_description
import geeflow.shared.feature.user.settings.generated.resources.profiles_export
import geeflow.shared.feature.user.settings.generated.resources.profiles_formats
import geeflow.shared.feature.user.settings.generated.resources.profiles_import
import geeflow.shared.feature.user.settings.generated.resources.profiles_restore_description
import geeflow.shared.feature.user.settings.generated.resources.profiles_title
import geeflow.shared.feature.user.settings.generated.resources.profiles_zip
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_auto_connect
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_auto_connect_description
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_preferences
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_preferences_description
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_restore_default_profiles
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_temperature_unit
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BrewingPreferencesScreen(
    viewModel: BrewingPreferencesViewModel,
    navigator: Navigator,
) {
    val viewState by viewModel.viewState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    NavigatorEffect(navigator, viewModel.navEvent)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { effect ->
            when (effect) {
                BrewingPreferencesEffect.ExportProfiles -> viewModel.exportArchive(::shareFile)
                BrewingPreferencesEffect.ImportProfiles -> viewModel.importFile {
                    pickFileBytes(ProfileArchive.MAX_BYTES, "json", "zip")
                }
                is BrewingPreferencesEffect.Message -> scope.launch { snackbar.showSnackbar(effect.text) }
            }
        }
    }

    Content(
        viewState = viewState,
        snackbar = snackbar,
        onEvent = viewModel::handleEvent,
    )

    BrewingPreferencesDialogs(
        dialog = viewState.dialog,
        currentTemperatureUnit = viewState.temperatureUnit,
        onEvent = viewModel::handleEvent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Content(
    viewState: BrewingPreferencesViewState,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onEvent: (BrewingPreferencesEvent) -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    GeeFlowDetailScaffold(
        title = stringResource(Res.string.user_settings_brewing_preferences),
        subtitle = stringResource(Res.string.user_settings_brewing_preferences_description),
        snackbarHost = { SnackbarHost(snackbar) },
        navIconClick = { onEvent(BackClicked) },
        scrollBehavior = scrollBehavior,
        modifier = Modifier,
        content = { paddingValues ->
            BrewingContent(
                viewState = viewState,
                onEvent = onEvent,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(paddingValues)
                    .padding(vertical = GeeFlowTheme.spacing.contentVertical),
            )
        },
    )
}

@Composable
private fun BrewingContent(
    viewState: BrewingPreferencesViewState,
    onEvent: (BrewingPreferencesEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        GeeFlowToggleListItem(
            title = stringResource(Res.string.user_settings_brewing_auto_connect),
            subtitle = stringResource(Res.string.user_settings_brewing_auto_connect_description),
            checked = viewState.autoConnect,
            onCheckedChanged = { onEvent(AutoConnectChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.user_settings_brewing_temperature_unit),
            subtitle = stringResource(viewState.temperatureUnit.titleRes),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEvent(TemperatureUnitClicked) },
        )
        VerticalSpacer(GeeFlowTheme.spacing.contentVertical)
        Text(
            text = stringResource(Res.string.profiles_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = GeeFlowTheme.spacing.contentHorizontal),
        )
        VerticalSpacer(8.dp)
        Text(
            text = stringResource(Res.string.profiles_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().padding(horizontal = GeeFlowTheme.spacing.contentHorizontal),
        )
        VerticalSpacer(16.dp)
        if (viewState.transferring) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = GeeFlowTheme.spacing.contentHorizontal),
            )
        }
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.profiles_export),
            subtitle = stringResource(Res.string.profiles_zip),
            enabled = !viewState.transferring,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !viewState.transferring) { onEvent(ExportProfilesClicked) },
        )
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.profiles_import),
            subtitle = stringResource(Res.string.profiles_formats),
            enabled = !viewState.transferring,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !viewState.transferring) { onEvent(ImportProfilesClicked) },
        )
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.dav_title),
            subtitle = stringResource(Res.string.dav_profiles),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEvent(WebDavClicked) },
        )
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.user_settings_brewing_restore_default_profiles),
            subtitle = stringResource(Res.string.profiles_restore_description),
            enabled = !viewState.transferring,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !viewState.transferring) { onEvent(RestoreProfilesClicked) },
        )
        GeeFlowNavigationListItem(
            title = stringResource(Res.string.profiles_delete),
            subtitle = stringResource(Res.string.profiles_delete_description),
            enabled = !viewState.transferring,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !viewState.transferring) { onEvent(DeleteProfilesClicked) },
        )
    }
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowScreenPreview
private fun Preview() {
    Content(viewState = BrewingPreferencesViewState())
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowScreenPreview
private fun TransferPreview() {
    Content(viewState = BrewingPreferencesViewState(transferring = true))
}
