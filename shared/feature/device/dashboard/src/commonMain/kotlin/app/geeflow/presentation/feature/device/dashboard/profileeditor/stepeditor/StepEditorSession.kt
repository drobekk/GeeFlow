package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step

internal interface StepEditorSession {
    suspend fun createStepEditorContext(id: Long?): StepEditorContext?
    fun saveStep(step: Step)
}
