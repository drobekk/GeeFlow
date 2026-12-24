package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.domain.brew.usecase.GetBrewProfileUseCase
import app.geeflow.domain.device.usecase.GetDeviceConstraintsUseCase
import app.geeflow.domain.device.usecase.GetProfileSupportUseCase
import app.geeflow.domain.device.usecase.GetProfilingCapabilitiesUseCase
import app.geeflow.presentation.feature.device.dashboard.ProfileEditor
import app.geeflow.presentation.feature.device.dashboard.profiledetails.ProfileDetails
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorViewState.FinishTarget
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorContext
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.Scope
import org.koin.core.annotation.Scoped
import kotlin.time.Clock

@Scope(name = EditorScopeName)
@Scoped
internal class ProfileEditorSession(
    @InjectedParam val args: ProfileEditor,
    @InjectedParam defaultName: String,
    getBrewProfile: GetBrewProfileUseCase,
    private val getProfileSupport: GetProfileSupportUseCase,
    private val getDeviceConstraints: GetDeviceConstraintsUseCase,
    private val getProfilingCapabilities: GetProfilingCapabilitiesUseCase,
) : StepEditorSession {
    val sourceProfile = args.profileId?.let { getBrewProfile(it) }
    val isRecording = sourceProfile?.recording != null
    private val initial = sourceProfile.toDraft(defaultName)
    private val sourcePhases = BrewProgram.Phases(initial.steps.map { it.toPhase() })
    private var nextStepId = initial.steps.size.toLong()
    private val mutableDraft = MutableStateFlow(initial.withSupport())
    val draft = mutableDraft.asStateFlow()

    fun updateDetails(details: ProfileDetails) = mutableDraft.update { it.copy(details = details) }

    fun updateSingleDose(settings: SingleDoseSettings) = mutableDraft.update { it.withSingleDose(settings) }

    fun updateFinishTarget(target: FinishTarget) = mutableDraft.update { it.copy(finishTarget = target).withSupport() }

    override fun saveStep(step: Step) {
        if (isRecording) return
        nextStepId = maxOf(nextStepId, step.id + 1)
        mutableDraft.update { it.withStep(step).withSupport() }
    }

    fun duplicateStep(id: Long) {
        val step = draft.value.steps.find { it.id == id } ?: return
        saveStep(step.copy(id = nextStepId, phaseId = "copy-$nextStepId-${Clock.System.now().toEpochMilliseconds()}"))
    }

    fun updateSteps(block: List<Step>.() -> List<Step>) {
        if (isRecording) return
        mutableDraft.update { it.copy(steps = it.steps.block()).withSupport() }
    }

    override suspend fun createStepEditorContext(id: Long?): StepEditorContext? {
        val parent = draft.value
        if (isRecording) return null
        val step = if (id == null) {
            val newId = nextStepId
            val type = parent.experimentalControlType ?: StepType.Pressure
            Step(
                id = newId,
                type = type,
                timeSec = ProfileEditorDefaults.InitialPhaseDurationSec,
                value = ProfileEditorDefaults.defaultValue(type),
                phaseId = "phase-$newId-${Clock.System.now().toEpochMilliseconds()}",
                exitConditions = listOf(
                    ExitCondition(
                        metric = BrewMetric.PhaseTime,
                        comparison = ThresholdComparison.Above,
                        threshold = ProfileEditorDefaults.defaultTimeSec(type).toFloat(),
                    ),
                ),
            )
        } else {
            parent.steps.find { it.id == id } ?: return null
        }
        val constraints = getDeviceConstraints(args.deviceId)
        return StepEditorContext(
            step = step,
            capabilities = getProfilingCapabilities(args.deviceId),
            pressureRange = constraints.pressureRange,
            flowRange = constraints.flowRange,
            steps = parent.steps,
        )
    }

    /** The profile as edited. Neither brewing nor binding persists it, so its user is left unset. */
    fun editedProfile(state: ProfileDraft = draft.value): BrewProfile = BrewProfile(
        id = args.profileId ?: BrewProfile.NEW_ID,
        userId = 0,
        name = state.details.name,
        description = state.details.description,
        coffee = state.details.coffee,
        autoLinkOpen = sourceProfile?.autoLinkOpen ?: false,
        singleDoseSettings = state.singleDoseSettings,
        program = state.steps.editedProgram(sourceProfile?.program, sourcePhases),
        finishCondition = state.finishTarget.toCondition(),
    )

    private fun ProfileDraft.withSupport(): ProfileDraft {
        val support = getProfileSupport(args.deviceId, editedProfile(this))
        return copy(
            experimental = support.experimental,
            supportIssues = support.issues.map { it.code }.distinct(),
            steps = steps.map { step ->
                step.copy(experimental = support.nativeIssues.any { it.phaseId == step.phaseId })
            },
        )
    }
}

internal const val EditorScopeName = "ProfileEditor"
