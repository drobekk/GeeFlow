package app.geeflow.presentation.feature.device.dashboard.profiledetails

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.geeflow.data.brew.model.RoastLevel
import app.geeflow.ui.components.GeeFlowSelectTextField
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_dark
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_level
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_light
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_medium
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_medium_dark
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_medium_light
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_ultra_light
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_unspecified
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RoastLevelPicker(selected: RoastLevel?, enabled: Boolean, onSelected: (RoastLevel?) -> Unit) {
    GeeFlowSelectTextField(
        selected = selected,
        options = listOf(null) + RoastLevel.entries,
        label = stringResource(Res.string.profile_details_roast_level),
        optionLabel = { it.roastLabel() },
        onSelected = onSelected,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RoastLevel?.roastLabel(): String = stringResource(
    when (this) {
        null -> Res.string.profile_details_roast_unspecified
        RoastLevel.UltraLight -> Res.string.profile_details_roast_ultra_light
        RoastLevel.Light -> Res.string.profile_details_roast_light
        RoastLevel.MediumLight -> Res.string.profile_details_roast_medium_light
        RoastLevel.Medium -> Res.string.profile_details_roast_medium
        RoastLevel.MediumDark -> Res.string.profile_details_roast_medium_dark
        RoastLevel.Dark -> Res.string.profile_details_roast_dark
    },
)
