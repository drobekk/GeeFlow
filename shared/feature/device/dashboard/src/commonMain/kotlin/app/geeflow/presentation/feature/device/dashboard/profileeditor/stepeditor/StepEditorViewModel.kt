package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launchCatching
import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.presentation.feature.device.dashboard.EditStep
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.Cancel
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ComparisonToggled
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ConditionAdded
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ConditionMeasureSelected
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ConditionOperatorToggled
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ConditionRemoved
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.DialogDismissed
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.ExperimentClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.InputClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.InputConfirmed
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.NameChanged
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.RampChanged
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.RampStartChanged
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.RenameClicked
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.Save
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.TargetChanged
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEvent.TypeChanged
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
internal class StepEditorViewModel(
    @InjectedParam private val session: StepEditorSession,
    @InjectedParam args: EditStep,
) : BaseViewModel<StepEditorViewState?, StepEditorEffect>(null) {
    private var editor: Editor? = null

    init {
        launchCatching(onError = { navigateBack() }) {
            val context = session.createStepEditorContext(args.stepId) ?: return@launchCatching navigateBack()
            val initial = Editor(context)
            editor = initial
            modify { initial.draft.toViewState(initial.rules) }
        }
    }

    fun handleEvent(event: StepEditorEvent) {
        editor?.handle(event)
    }

    @Suppress("CyclomaticComplexMethod")
    private fun Editor.handle(event: StepEditorEvent) {
        when (event) {
            is RenameClicked -> modify { this?.copy(dialog = StepEditorDialog.Rename) }
            is InputClicked -> modify { this?.copy(dialog = draft.inputDialog(event.target, rules)) }
            is DialogDismissed -> modify { this?.copy(dialog = null) }
            is InputConfirmed -> confirmInput(event.value)
            is NameChanged -> edit { copy(name = event.value.trim()) }
            is TypeChanged -> changeType(event.type)
            is TargetChanged -> edit { withTarget(event.value) }
            is RampChanged -> if (rules.rampSupported(draft.type, event.style)) {
                edit { copy(ramp = ramp.copy(style = event.style)) }
            }

            is RampStartChanged -> edit { copy(ramp = ramp.copy(start = event.start)) }
            is ConditionAdded -> addCondition()
            is ConditionRemoved -> edit { copy(conditions = conditions.filterNot { it.id == event.id }) }
            is ConditionMeasureSelected -> selectMeasure(event.id, event.measure)
            is ComparisonToggled -> edit { updateCondition(event.id) { toggleComparison() } }
            is ConditionOperatorToggled -> edit {
                val operator = if (conditionOperator == ConditionOperator.Or) ConditionOperator.And else ConditionOperator.Or
                copy(conditionOperator = operator)
            }

            is ExperimentClicked -> emitEvent(StepEditorEffect.ExplainExperimental)
            is Save -> if (rules.canSave(draft)) {
                session.saveStep(draft.toStep(source))
                navigateBack()
            }

            is Cancel -> navigateBack()
        }
    }

    private fun Editor.edit(update: StepDraft.() -> StepDraft) {
        val candidate = draft.update()
        if (!rules.compatible(candidate)) {
            emitEvent(StepEditorEffect.ExplainControlLock)
            return
        }
        draft = candidate
        modify { candidate.toViewState(rules) }
    }

    private fun Editor.changeType(type: StepType) {
        if (type == draft.type && rules.controlsLocked(draft)) {
            emitEvent(StepEditorEffect.ExplainControlLock)
        } else if (rules.controlAvailable(type)) {
            edit { copy(type = type) }
        }
    }

    private fun Editor.confirmInput(value: Float) {
        val dialog = viewState.value?.dialog as? StepEditorDialog.Input ?: return
        if (!value.isFinite() || value !in dialog.range) return
        edit {
            when (val input = dialog.target) {
                StepInput.Target -> withTarget(value)
                StepInput.RampDuration -> copy(ramp = ramp.copy(durationMillis = (value * MillisecondsPerSecond).toLong()))
                is StepInput.Condition -> if (input.id == TimeLimitId) {
                    copy(timeLimit = value)
                } else {
                    updateCondition(input.id) { copy(value = value) }
                }
            }
        }
    }

    private fun StepDraft.withTarget(value: Float) =
        if (type == StepType.Flow) copy(flow = value) else copy(pressure = value)

    private fun Editor.addCondition() {
        val measure = rules.availableMeasures.firstOrNull { it.metric == BrewMetric.PumpedVolume }
            ?: rules.availableMeasures.firstOrNull()
            ?: return

        val value = when (measure.metric) {
            BrewMetric.PumpedVolume -> 40f
            BrewMetric.CupWeight -> 36f
            BrewMetric.PumpPressure, BrewMetric.PumpFlow -> rules.conditionRange(measure.metric).start
            else -> 1f
        }
        val condition = ConditionDraft(id = nextConditionId++, measure = measure, value = value)
        edit { copy(conditions = conditions + condition) }
    }

    private fun Editor.selectMeasure(id: Long, measure: ConditionMeasure) {
        if (measure !in rules.availableMeasures) return
        edit { updateCondition(id) { copy(measure = measure, comparison = ThresholdComparison.Above) } }
    }

    private fun StepDraft.updateCondition(id: Long, change: ConditionDraft.() -> ConditionDraft) =
        copy(conditions = conditions.map { if (it.id == id) it.change() else it })

    private fun ConditionDraft.toggleComparison(): ConditionDraft = when {
        metric !in PressureAndFlowMetrics -> this
        comparison == ThresholdComparison.Above -> copy(comparison = ThresholdComparison.Below)
        else -> copy(comparison = ThresholdComparison.Above)
    }

    private class Editor(context: StepEditorContext) {
        val source = context.step
        val rules = StepEditorRules(context)
        var draft = source.toDraft()
        var nextConditionId = draft.conditions.size + 1L
    }
}
