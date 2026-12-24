package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

internal sealed interface StepEditorEffect {
    data object ExplainExperimental : StepEditorEffect
    data object ExplainControlLock : StepEditorEffect
}
