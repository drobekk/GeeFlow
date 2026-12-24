package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.device.model.ProfilingCapabilities
import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step

internal data class StepEditorContext(
    val step: Step,
    val capabilities: ProfilingCapabilities,
    val pressureRange: ClosedFloatingPointRange<Float>,
    val flowRange: ClosedFloatingPointRange<Float>,
    val steps: List<Step> = emptyList(),
)
