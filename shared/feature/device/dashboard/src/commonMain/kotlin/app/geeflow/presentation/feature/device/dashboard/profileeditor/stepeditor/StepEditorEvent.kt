package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.RampStart
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType

internal sealed interface StepEditorEvent {
    data class TypeChanged(val type: StepType) : StepEditorEvent
    data class NameChanged(val value: String) : StepEditorEvent
    data class TargetChanged(val value: Float) : StepEditorEvent
    data class RampChanged(val style: RampStyle) : StepEditorEvent
    data class RampStartChanged(val start: RampStart) : StepEditorEvent
    data object RenameClicked : StepEditorEvent
    data class ConditionMeasureSelected(val id: Long, val measure: ConditionMeasure) : StepEditorEvent
    data class ComparisonToggled(val id: Long) : StepEditorEvent
    data class ConditionRemoved(val id: Long) : StepEditorEvent
    data object ConditionAdded : StepEditorEvent
    data object ConditionOperatorToggled : StepEditorEvent
    data object ExperimentClicked : StepEditorEvent
    data class InputClicked(val target: StepInput) : StepEditorEvent
    data class InputConfirmed(val value: Float) : StepEditorEvent
    data object DialogDismissed : StepEditorEvent
    data object Save : StepEditorEvent
    data object Cancel : StepEditorEvent
}
