package app.geeflow.presentation.feature.device.dashboard.profiles

import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import app.geeflow.domain.brew.usecase.ProfileBinding
import app.geeflow.ui.components.GeeFlowDialog
import app.geeflow.ui.components.GeeFlowDialogContent
import app.geeflow.ui.components.VerticalSpacer
import app.geeflow.ui.theme.GeeFlowComponentPreview
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import geeflow.shared.core.ui.generated.resources.common_delete
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_delete_confirm
import geeflow.shared.feature.device.dashboard.generated.resources.profile_delete_pinned
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_delete
import org.jetbrains.compose.resources.stringResource
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Composable
internal fun DeleteProfileDialog(
    profile: ProfileListViewState.Profile,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    GeeFlowDialog(onDismissRequest = onDismiss) {
        GeeFlowDialogContent(
            title = stringResource(Res.string.profile_list_delete),
            onCloseClick = onDismiss,
        ) {
            VerticalSpacer(24.dp)
            Text(profile.name, style = MaterialTheme.typography.titleMedium)
            if (profile.binding != ProfileBinding.None) {
                VerticalSpacer(8.dp)
                if (profile.machineNames.isNotEmpty()) {
                    Text(profile.machineNames.joinToString(), color = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(Res.string.profile_delete_pinned))
            }
            VerticalSpacer(8.dp)
            Text(stringResource(Res.string.profile_delete_confirm))
            VerticalSpacer(24.dp)
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(CoreRes.string.common_delete))
            }
        }
    }
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun DeleteProfilePreview() {
    DeleteProfileDialog(
        profile = ProfileListViewState.Profile(
            id = "1",
            number = "1",
            name = "Preinfusion",
            description = "",
            brewByWeight = false,
            binding = ProfileBinding.Selected,
            machineNames = listOf("WDG Data"),
        ),
        onConfirm = {},
        onDismiss = {},
    )
}
