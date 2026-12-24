package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.RampStart
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import org.jetbrains.compose.resources.StringResource

internal data class StepEditorViewState(
    val stepNumber: Int,
    val name: String,
    val canSave: Boolean,
    val isExperimental: Boolean,
    val type: StepType,
    val availableControls: List<StepType>,
    val target: Float,
    val targetRange: ClosedFloatingPointRange<Float>,
    val ramp: RampViewState,
    val timeLimit: ConditionViewState,
    val conditions: List<ConditionViewState>,
    val conditionOperator: ConditionOperator,
    val canAddCondition: Boolean,
    val experimentalMeasures: Set<ConditionMeasure>,
    val dialog: StepEditorDialog? = null,
)

internal sealed interface StepEditorDialog {
    data object Rename : StepEditorDialog
    data class Input(
        val target: StepInput,
        val label: StringResource,
        val range: ClosedFloatingPointRange<Float>,
    ) : StepEditorDialog
}

internal data class RampViewState(
    val style: RampStyle,
    val start: RampStart,
    val seconds: String,
    val supported: List<RampStyle>,
    val experimental: List<RampStyle>,
)

internal data class ConditionViewState(
    val id: Long,
    val measure: ConditionMeasure,
    val availableMeasures: List<ConditionMeasure>,
    val comparison: ThresholdComparison?,
    val label: StringResource,
    val value: String,
    val canRemove: Boolean,
)
