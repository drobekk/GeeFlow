@file:Suppress("TooManyFunctions", "LongParameterList")

package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.core.presentation.toUserMessage
import app.geeflow.data.brew.model.BrewMode
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewSession
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.device.model.DeviceState
import app.geeflow.domain.brew.usecase.BindProfileUseCase
import app.geeflow.domain.brew.usecase.GetProfileEditAccessUseCase
import app.geeflow.domain.brew.usecase.ObserveBrewDataUseCase
import app.geeflow.domain.brew.usecase.ProfileEditAccess
import app.geeflow.domain.brew.usecase.SaveBrewProfileUseCase
import app.geeflow.domain.device.usecase.GetProfileSupportUseCase
import app.geeflow.domain.device.usecase.ObserveDeviceBrewingSettingsUseCase
import app.geeflow.domain.device.usecase.ObserveDeviceStateUseCase
import app.geeflow.domain.device.usecase.RunSingleDoseGrinderUseCase
import app.geeflow.domain.device.usecase.StartProfileBrewingUseCase
import app.geeflow.domain.device.usecase.StopBrewingUseCase
import app.geeflow.domain.exception.DeviceNotConnectedException
import app.geeflow.domain.user.usecase.GetVisibleChartsUseCase
import app.geeflow.domain.user.usecase.ToggleChartVisibilityUseCase
import app.geeflow.navigation.NavEvent
import app.geeflow.presentation.feature.device.dashboard.EditProfileDetails
import app.geeflow.presentation.feature.device.dashboard.EditStep
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewState.Brew
import app.geeflow.presentation.feature.device.dashboard.model.displayDescription
import app.geeflow.presentation.feature.device.dashboard.model.toChartData
import app.geeflow.presentation.feature.device.dashboard.model.toDashboard
import app.geeflow.presentation.feature.device.dashboard.model.toDomain
import app.geeflow.presentation.feature.device.dashboard.model.toTargetData
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.AddStepClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.BackClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.DialogDismissed
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.EditDetailsClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.FinishTargetClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.FinishTargetConfirmed
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.SaveClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.StepClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.StepRemoved
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.StepsReordered
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.StopClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.TestClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorEvent.ToggleChartVisibility
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorViewModelEvent.ShowSnackbar
import co.touchlab.kermit.Logger
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_bound_requires_connection
import geeflow.shared.feature.device.dashboard.generated.resources.profile_experimental_info
import geeflow.shared.feature.device.dashboard.generated.resources.profile_remote_pin
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock

@KoinViewModel
internal class ProfileEditorViewModel(
    @InjectedParam private val session: ProfileEditorSession,
    private val getProfileSupport: GetProfileSupportUseCase,
    private val bindProfile: BindProfileUseCase,
    private val saveBrewProfile: SaveBrewProfileUseCase,
    private val startProfileBrewing: StartProfileBrewingUseCase,
    private val stopBrewing: StopBrewingUseCase,
    private val runSingleDoseGrinder: RunSingleDoseGrinderUseCase,
    private val toggleChartVisibility: ToggleChartVisibilityUseCase,
    observeBrewData: ObserveBrewDataUseCase,
    observeDeviceState: ObserveDeviceStateUseCase,
    getVisibleCharts: GetVisibleChartsUseCase,
    private val editAccess: GetProfileEditAccessUseCase,
    observeDeviceBrewingSettings: ObserveDeviceBrewingSettingsUseCase,
) : BaseViewModel<ProfileEditorViewState, ProfileEditorViewModelEvent>(
    ProfileEditorViewState(),
) {

    private val args = session.args
    private var skipManualBrews = true
    private var lastGrindRequestMillis = 0L

    init {
        launch { session.draft.collectLatest(::showDraft) }
        launch { observeDeviceBrewingSettings(args.deviceId).collect { skipManualBrews = it.treatManualAsFlush } }
        launch { observeBrewData(args.deviceId).collect(::updateBrew) }
        launch {
            observeDeviceState(args.deviceId).collect { state ->
                modify {
                    copy(
                        isBrewing = state.brewStatus == DeviceState.BrewStatus.Profile ||
                            state.brewStatus == DeviceState.BrewStatus.FreeVariable,
                        singleDoseGrinderReady = state.singleDoseGrinder?.let {
                            it.isConnected && it.standing != null && (it.operationStatus == null || it.operationStatus == 0)
                        } == true,
                    )
                }
            }
        }
        launch { getVisibleCharts().collect { charts -> modify { copy(visibleCharts = charts.toDashboard()) } } }
    }

    private suspend fun showConnectionRequired() {
        emitEvent(ShowSnackbar(getString(Res.string.profile_editor_bound_requires_connection)))
    }

    private suspend fun showDraft(draft: ProfileDraft) {
        val profile = session.editedProfile(draft)
        modify {
            val stepsChanged = steps != draft.steps
            val resetChart = stepsChanged || finishTarget.type != draft.finishTarget.type ||
                finishTarget.target != draft.finishTarget.target
            copy(
                profileName = draft.details.name,
                steps = draft.steps,
                experimental = draft.experimental,
                supportIssues = draft.supportIssues,
                isRecording = session.isRecording,
                finishTarget = draft.finishTarget,
                singleDoseSettings = draft.singleDoseSettings,
                targetData = if (stepsChanged || session.isRecording) profile.toTargetData() else targetData,
                brew = if (resetChart) Brew() else brew,
            )
        }
        val description = profile.displayDescription()
        modify { copy(displayDescription = description) }
    }

    private fun updateBrew(session: BrewSession) {
        if (session.mode == BrewMode.Manual && skipManualBrews) return
        modify {
            copy(
                brew = brew.copy(
                    time = session.elapsedSeconds,
                    data = session.toChartData(),
                    phaseProgram = if (isBrewing) {
                        session.executionTrace?.profile?.program
                    } else {
                        brew.phaseProgram
                    },
                    phaseTransitions = if (isBrewing) {
                        session.executionTrace?.transitions.orEmpty()
                    } else {
                        brew.phaseTransitions
                    },
                ),
                targetData = if (isBrewing) {
                    session.executionTrace?.let {
                        it.profile.program.toTargetData(it.transitions)
                    } ?: targetData
                } else {
                    targetData
                },
            )
        }
    }

    @Suppress("CyclomaticComplexMethod")
    fun handleEvent(event: ProfileEditorEvent) = when (event) {
        is ProfileEditorEvent.ExperimentClicked -> launch {
            emitEvent(ShowSnackbar(getString(Res.string.profile_experimental_info), persistent = true))
        }

        is ProfileEditorEvent.ToggleGlobalGoal -> {
            val target = session.draft.value.finishTarget
            session.updateFinishTarget(target.copy(enabled = !target.enabled))
        }

        is ProfileEditorEvent.StepDuplicated -> session.duplicateStep(event.id)
        is BackClicked -> navigate(NavEvent.Back)
        is SaveClicked -> saveProfile()
        is TestClicked -> testProfile()
        is ProfileEditorEvent.SingleDoseClicked -> modify {
            copy(dialog = ProfileEditorDialog.SingleDose(singleDoseSettings))
        }

        is ProfileEditorEvent.SingleDoseToggled -> updateSingleDoseDraft { copy(enabled = event.enabled) }
        is ProfileEditorEvent.GrindingSizeChanged -> updateSingleDoseDraft {
            copy(grindingSize = event.size.coerceInGrindingSizeRange())
        }

        is ProfileEditorEvent.GrindingSpeedChanged -> updateSingleDoseDraft {
            copy(grindingSpeed = event.speed.coerceInGrindingSpeedRange())
        }

        is ProfileEditorEvent.SingleDoseSaved -> saveSingleDoseDraft()
        is ProfileEditorEvent.SetGrinderClicked -> setGrinder()
        is StopClicked -> launchCatching(::onError) { stopBrewing(args.deviceId) }
        is ToggleChartVisibility -> launch { toggleChartVisibility(event.type.toDomain()) }
        is EditDetailsClicked -> launchCatching(::onError) {
            if (editAccess(args.deviceId, args.profileId) == ProfileEditAccess.ConnectionRequired) {
                showConnectionRequired()
            } else {
                navigateTo(EditProfileDetails(args))
            }
        }

        is AddStepClicked -> navigateTo(EditStep(args))
        is StepClicked -> navigateTo(EditStep(args, event.id))
        is StepRemoved -> session.updateSteps { filterNot { it.id == event.id } }
        is StepsReordered -> reorderSteps(event.from, event.to)
        is FinishTargetClicked -> finishTargetClicked(event.type)
        is FinishTargetConfirmed -> confirmFinishTarget(event.target)
        is DialogDismissed -> modify { copy(dialog = null) }
    }

    private fun finishTargetClicked(type: FinishTargetType) {
        val target = session.draft.value.finishTarget
        if (target.type == type) {
            modify { copy(dialog = ProfileEditorDialog.FinishTargetValue(type, target.target)) }
        } else {
            session.updateFinishTarget(target.copy(type = type))
        }
    }

    private fun confirmFinishTarget(value: Float) {
        val dialog = viewState.value.dialog as? ProfileEditorDialog.FinishTargetValue ?: return
        val target = session.draft.value.finishTarget
        val updated = when (dialog.type) {
            FinishTargetType.Volume -> target.copy(volume = value)
            FinishTargetType.Weight -> target.copy(weight = value)
        }
        session.updateFinishTarget(updated)
        modify { copy(dialog = null, brew = Brew()) }
    }

    private fun reorderSteps(from: Int, to: Int) = session.updateSteps {
        toMutableList().apply { add(to, removeAt(from)) }
    }

    private fun testProfile() = launchCatching(::onError) {
        startProfileBrewing(args.deviceId, session.editedProfile())
    }

    private fun setGrinder() {
        val state = viewState.value
        val settings = (state.dialog as? ProfileEditorDialog.SingleDose)?.settings ?: return
        if (!settings.enabled || !state.singleDoseGrinderReady) return
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - lastGrindRequestMillis < GRINDER_REQUEST_DEBOUNCE_MS) return
        lastGrindRequestMillis = now
        launchCatching(::onError) {
            runSingleDoseGrinder(
                args.deviceId,
                settings.grindingSize,
                settings.grindingSpeed,
            )
        }
    }

    private fun updateSingleDoseDraft(update: SingleDoseSettings.() -> SingleDoseSettings) = modify {
        val current = dialog as? ProfileEditorDialog.SingleDose ?: return@modify this
        copy(dialog = current.copy(settings = current.settings.update()))
    }

    private fun saveSingleDoseDraft() {
        val dialog = viewState.value.dialog as? ProfileEditorDialog.SingleDose ?: return
        session.updateSingleDose(dialog.settings)
        modify { copy(dialog = null) }
    }

    private fun saveProfile() = launchCatching(::onError) {
        var profile = session.editedProfile()
        val original = session.sourceProfile
        val machineSettingsChanged = original == null || profile.program != original.program ||
            profile.finishCondition != original.finishCondition || profile.singleDoseSettings != original.singleDoseSettings
        val access = editAccess(args.deviceId, args.profileId)
        if (access == ProfileEditAccess.ConnectionRequired) {
            showConnectionRequired()
            return@launchCatching
        }
        if (machineSettingsChanged && access == ProfileEditAccess.DetailsOnly) {
            emitEvent(ShowSnackbar(getString(Res.string.profile_remote_pin)))
            return@launchCatching
        }
        val rebind = machineSettingsChanged && access == ProfileEditAccess.Bound
        if (rebind && !getProfileSupport(args.deviceId, profile).bindingAllowed) {
            profile = profile.copy(id = BrewProfile.NEW_ID)
        }
        // A bound profile has to reach the machine before the change is stored, so that a failed
        // rebind leaves neither the device nor the database on a half-applied version.
        if (rebind && profile.id != BrewProfile.NEW_ID) {
            try {
                bindProfile(args.deviceId, profile)
            } catch (_: DeviceNotConnectedException) {
                showConnectionRequired()
                return@launchCatching
            }
        }
        saveBrewProfile(
            id = profile.id,
            name = profile.name,
            description = profile.description,
            finishCondition = profile.finishCondition,
            program = profile.program,
            singleDoseSettings = profile.singleDoseSettings,
            coffee = profile.coffee,
        )
        navigate(NavEvent.Back)
    }

    private fun onError(throwable: Throwable) {
        Logger.e(throwable = throwable) { "${this::class.simpleName}" }
        launch { emitEvent(ShowSnackbar(throwable.toUserMessage())) }
    }
}

private const val GRINDER_REQUEST_DEBOUNCE_MS = 1_000L

private fun Int.coerceInGrindingSizeRange() = coerceIn(
    SingleDoseSettings.MIN_GRINDING_SIZE,
    SingleDoseSettings.MAX_GRINDING_SIZE,
)

private fun Int.coerceInGrindingSpeedRange() = coerceIn(
    SingleDoseSettings.MIN_GRINDING_SPEED,
    SingleDoseSettings.MAX_GRINDING_SPEED,
)
