package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.device.model.ProfileIssueCode
import app.geeflow.presentation.feature.device.dashboard.profiledetails.ProfileDetails
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorViewState.FinishTarget

internal data class ProfileDraft(
    val details: ProfileDetails,
    val steps: List<Step>,
    val finishTarget: FinishTarget,
    val singleDoseSettings: SingleDoseSettings,
    val experimental: Boolean = false,
    val supportIssues: List<ProfileIssueCode> = emptyList(),
) {
    val experimentalControlType: StepType? get() = if (steps.any { it.experimental }) {
        steps.firstOrNull { it.experimental && it.type != StepType.Wait }?.type
            ?: steps.firstOrNull { it.type != StepType.Wait }?.type
    } else {
        null
    }

    fun withStep(step: Step) = copy(
        steps = if (steps.none { it.id == step.id }) steps + step else steps.map { if (it.id == step.id) step else it },
    )

    fun withSingleDose(settings: SingleDoseSettings) = copy(
        details = details.copy(coffee = details.coffee.withGrinderSettings(singleDoseSettings, settings)),
        singleDoseSettings = settings,
    )
}

internal fun BrewProfile?.toDraft(defaultName: String) = ProfileDraft(
    details = ProfileDetails(this?.name ?: defaultName, this?.description.orEmpty(), this?.coffee ?: CoffeeMetadata()),
    steps = this?.editorSteps().orEmpty(),
    finishTarget = if (this == null) FinishTarget() else finishCondition.toFinishTarget(),
    singleDoseSettings = this?.singleDoseSettings ?: SingleDoseSettings(),
)

private fun BrewProfile.editorSteps() = steps.mapIndexed { index, step ->
    val phase = (program as BrewProgram.Phases).phases[index]
    step.toStep(index.toLong()).copy(
        phaseId = phase.id,
        phaseName = phase.name,
        ramp = phase.ramp,
        minimumDurationMillis = phase.minimumDurationMillis,
        timeSec = (phase.maximumDurationMillis / 1000).toInt(),
        exitConditions = phase.exitConditions,
        conditionOperator = phase.conditionOperator,
    )
}
