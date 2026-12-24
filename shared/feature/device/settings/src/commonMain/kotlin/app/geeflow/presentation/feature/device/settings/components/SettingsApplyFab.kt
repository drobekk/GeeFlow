package app.geeflow.presentation.feature.device.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.geeflow.ui.components.GeeFlowActionFab
import app.geeflow.ui.components.GeeFlowActionFabPadding
import geeflow.shared.core.ui.generated.resources.Res
import geeflow.shared.core.ui.generated.resources.common_apply
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsApplyFab(
    loading: Boolean,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = GeeFlowActionFab(
    text = stringResource(Res.string.common_apply),
    loading = loading,
    visible = visible,
    onClick = onClick,
    modifier = modifier,
)

internal val SettingsApplyFabPadding = GeeFlowActionFabPadding
