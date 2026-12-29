package app.geeflow.presentation.feature.user.settings.brewing.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import app.geeflow.data.user.model.TemperatureUnit
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.AddProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ConfirmProfileAction
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.DialogDismissed
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.RequestConfirmation
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.TemperatureUnitChanged
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesViewState.Dialog
import app.geeflow.presentation.feature.user.settings.brewing.titleRes
import app.geeflow.ui.components.GeeFlowDialog
import app.geeflow.ui.components.GeeFlowDialogContent
import app.geeflow.ui.components.VerticalSpacer
import app.geeflow.ui.theme.GeeFlowComponentPreview
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import geeflow.shared.core.ui.generated.resources.common_delete
import geeflow.shared.feature.user.settings.generated.resources.Res
import geeflow.shared.feature.user.settings.generated.resources.profiles_add
import geeflow.shared.feature.user.settings.generated.resources.profiles_confirm
import geeflow.shared.feature.user.settings.generated.resources.profiles_count
import geeflow.shared.feature.user.settings.generated.resources.profiles_delete
import geeflow.shared.feature.user.settings.generated.resources.profiles_import
import geeflow.shared.feature.user.settings.generated.resources.profiles_replace
import geeflow.shared.feature.user.settings.generated.resources.profiles_replace_action
import geeflow.shared.feature.user.settings.generated.resources.profiles_reset
import geeflow.shared.feature.user.settings.generated.resources.profiles_restore_action
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_restore_default_profiles
import geeflow.shared.feature.user.settings.generated.resources.user_settings_brewing_temperature_unit
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Composable
internal fun BrewingPreferencesDialogs(
    dialog: Dialog?,
    currentTemperatureUnit: TemperatureUnit,
    onEvent: (BrewingPreferencesEvent) -> Unit,
) {
    when (dialog) {
        Dialog.TemperatureUnit -> TemperatureUnitDialog(
            currentUnit = currentTemperatureUnit,
            onUnitSelected = { onEvent(TemperatureUnitChanged(it)) },
            onDismiss = { onEvent(DialogDismissed) },
        )

        is Dialog.ResetProfiles -> ResetProfilesDialog(
            onRestore = { onEvent(RequestConfirmation(Dialog.Confirm.Restore(dialog.userId))) },
            onDelete = { onEvent(RequestConfirmation(Dialog.Confirm.Delete(dialog.userId))) },
            onDismiss = { onEvent(DialogDismissed) },
        )

        is Dialog.ImportArchive -> ImportProfilesDialog(
            count = dialog.archive.count,
            onAdd = { onEvent(AddProfilesClicked) },
            onReplace = { onEvent(RequestConfirmation(Dialog.Confirm.Replace(dialog.archive))) },
            onDismiss = { onEvent(DialogDismissed) },
        )

        is Dialog.Confirm.Restore -> ConfirmProfileDialog(
            title = Res.string.user_settings_brewing_restore_default_profiles,
            action = Res.string.profiles_restore_action,
            onEvent = onEvent,
        )

        is Dialog.Confirm.Delete -> ConfirmProfileDialog(
            title = Res.string.profiles_delete,
            action = CoreRes.string.common_delete,
            onEvent = onEvent,
        )

        is Dialog.Confirm.Replace -> ConfirmProfileDialog(
            title = Res.string.profiles_replace,
            action = Res.string.profiles_replace_action,
            onEvent = onEvent,
        )

        null -> {}
    }
}

@Composable
private fun TemperatureUnitDialog(
    currentUnit: TemperatureUnit,
    onUnitSelected: (TemperatureUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    GeeFlowDialog(onDismissRequest = onDismiss) {
        GeeFlowDialogContent(
            title = stringResource(Res.string.user_settings_brewing_temperature_unit),
            onCloseClick = onDismiss,
        ) {
            VerticalSpacer(16.dp)

            TemperatureUnit.entries.forEach { unit ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .selectable(
                            selected = unit == currentUnit,
                            onClick = { onUnitSelected(unit) },
                            role = Role.RadioButton,
                        )
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = unit == currentUnit, onClick = null)
                    Text(
                        text = stringResource(unit.titleRes),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
            VerticalSpacer(16.dp)
        }
    }
}

@Composable
private fun ImportProfilesDialog(
    count: Int,
    onAdd: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit,
) {
    GeeFlowDialog(onDismissRequest = onDismiss) {
        GeeFlowDialogContent(
            title = stringResource(Res.string.profiles_import),
            onCloseClick = onDismiss,
        ) {
            VerticalSpacer(16.dp)
            Text(stringResource(Res.string.profiles_count, count))
            VerticalSpacer(16.dp)

            TextButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.profiles_add))
            }
            TextButton(onClick = onReplace, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.profiles_replace), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ResetProfilesDialog(
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    GeeFlowDialog(onDismissRequest = onDismiss) {
        GeeFlowDialogContent(
            title = stringResource(Res.string.profiles_reset),
            onCloseClick = onDismiss,
        ) {
            VerticalSpacer(16.dp)
            TextButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.user_settings_brewing_restore_default_profiles))
            }
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.profiles_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ConfirmProfileDialog(
    title: StringResource,
    action: StringResource,
    onEvent: (BrewingPreferencesEvent) -> Unit,
) {
    val dismiss = { onEvent(DialogDismissed) }
    GeeFlowDialog(onDismissRequest = dismiss) {
        GeeFlowDialogContent(
            title = stringResource(title),
            onCloseClick = dismiss,
        ) {
            VerticalSpacer(24.dp)
            Text(stringResource(Res.string.profiles_confirm))
            VerticalSpacer(24.dp)
            Button(
                onClick = { onEvent(ConfirmProfileAction) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(action))
            }
        }
    }
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun ImportOptionsPreview() {
    ImportProfilesDialog(count = 13, onAdd = {}, onReplace = {}, onDismiss = {})
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun ResetOptionsPreview() {
    ResetProfilesDialog(onRestore = {}, onDelete = {}, onDismiss = {})
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun ConfirmProfilePreview() {
    ConfirmProfileDialog(
        title = Res.string.profiles_replace,
        action = Res.string.profiles_replace_action,
        onEvent = {},
    )
}
