package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.device.model.ProfileIssueCode
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.Brew
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.DashboardChartType
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.DashboardChartType.FlowRate
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.DashboardChartType.Pressure
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.DashboardChartType.WeightRate
import app.geeflow.presentation.feature.device.dashboard.model.ChartData

internal data class ProfileEditorViewState(
    val experimental: Boolean = false,
    val supportIssues: List<ProfileIssueCode> = emptyList(),
    val isRecording: Boolean = false,
    val profileName: String = "",
    val displayDescription: String = "",
    val steps: List<Step> = emptyList(),
    val finishTarget: FinishTarget = FinishTarget(),
    val singleDoseSettings: SingleDoseSettings = SingleDoseSettings(),
    val singleDoseGrinderReady: Boolean = false,
    val targetData: Map<Float, ChartData> = emptyMap(),
    val brew: Brew = Brew(),
    val visibleCharts: Set<DashboardChartType> = setOf(Pressure, FlowRate, WeightRate),
    val isBrewing: Boolean = false,
    val dialog: ProfileEditorDialog? = null,
) {
    /** A profile made up of nothing but waits would never brew, so it can be neither tested nor saved. */
    private val hasProgram: Boolean = (isRecording && targetData.isNotEmpty()) || steps.any { it.type != StepType.Wait }
    val canTest: Boolean = supportIssues.isEmpty() && hasProgram
    val canSave: Boolean = profileName.isNotBlank() && hasProgram

    /** Both targets are kept so switching type does not lose the value entered for the other one. */
    data class FinishTarget(
        val enabled: Boolean = true,
        val type: FinishTargetType = FinishTargetType.Volume,
        val volume: Float = ProfileEditorDefaults.VolumeMl,
        val weight: Float = ProfileEditorDefaults.WeightG,
    ) {
        val target: Float = when (type) {
            FinishTargetType.Volume -> volume
            FinishTargetType.Weight -> weight
        }
    }
}

internal enum class FinishTargetType {
    Volume,
    Weight,
}

internal sealed interface ProfileEditorDialog {
    data class SingleDose(val settings: SingleDoseSettings) : ProfileEditorDialog

    data class FinishTargetValue(val type: FinishTargetType, val target: Float) : ProfileEditorDialog
}
