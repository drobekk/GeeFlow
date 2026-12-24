package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorDefaults
import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_threshold_flow
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_threshold_pressure
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_threshold_time
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_threshold_volume
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_threshold_weight
import geeflow.shared.feature.device.dashboard.generated.resources.step_unit_flow
import geeflow.shared.feature.device.dashboard.generated.resources.step_unit_pressure
import geeflow.shared.feature.device.dashboard.generated.resources.step_unit_time
import org.jetbrains.compose.resources.StringResource
import kotlin.math.ceil

internal val Step.timeCondition: ExitCondition
    get() = exitConditions.firstOrNull { it.metric == BrewMetric.PhaseTime }
        ?: ExitCondition(BrewMetric.PhaseTime, ThresholdComparison.Above, timeSec.toFloat())

internal fun Step.toDraft() = StepDraft(
    type = type,
    name = phaseName,
    pressure = if (type == StepType.Pressure) value else ProfileEditorDefaults.PressureBar,
    flow = if (type == StepType.Flow) value else ProfileEditorDefaults.FlowMlPerSec,
    ramp = if (ramp.style == RampStyle.Instant) ramp.copy(durationMillis = DefaultRampMillis) else ramp,
    timeLimit = timeCondition.threshold,
    conditionOperator = conditionOperator,
    conditions = exitConditions.filterNot { it.metric == BrewMetric.PhaseTime }.mapIndexed { index, condition ->
        ConditionDraft(
            id = index + 1L,
            measure = ConditionMeasure(condition.metric, condition.scope),
            comparison = condition.comparison,
            value = condition.threshold,
        )
    },
)

internal fun StepDraft.toViewState(rules: StepEditorRules): StepEditorViewState {
    val measures = rules.availableMeasures
    val time = rules.timeMeasure
    return StepEditorViewState(
        stepNumber = rules.stepNumber,
        name = name,
        canSave = rules.canSave(this),
        isExperimental = rules.isExperimental(this),
        type = type,
        availableControls = StepType.entries.filter { it == type || rules.controlAvailable(it) },
        target = target.takeIf { it.isFinite() } ?: rules.targetRange(type).start,
        targetRange = rules.targetRange(type),
        ramp = RampViewState(
            style = ramp.style,
            start = ramp.start,
            seconds = (ramp.durationMillis / MillisecondsPerSecond).displayValue(),
            supported = RampStyle.entries.filter { rules.rampSupported(type, it) },
            experimental = rules.experimentalRamps,
        ),
        timeLimit = ConditionViewState(
            id = TimeLimitId,
            measure = time,
            availableMeasures = listOf(time),
            comparison = null,
            label = time.metric.thresholdLabel(),
            value = timeLimit.displayValue(),
            canRemove = false,
        ),
        conditions = conditions.map { it.toViewState(measures) },
        conditionOperator = conditionOperator,
        canAddCondition = measures.isNotEmpty(),
        experimentalMeasures = (measures + conditions.map { it.measure } + time)
            .filterTo(mutableSetOf(), rules::conditionExperimental),
    )
}

internal fun StepDraft.toStep(source: Step): Step {
    val time = source.timeCondition.copy(comparison = ThresholdComparison.Above, threshold = timeLimit)
    val exits = conditions.map {
        ExitCondition(metric = it.metric, scope = it.measure.scope, comparison = it.comparison, threshold = it.value)
    }
    return source.copy(
        type = type,
        phaseName = name,
        value = target,
        timeSec = ceil(timeLimit).toInt(),
        minimumDurationMillis = 0,
        ramp = if (usesRamp) ramp else PhaseRamp(),
        exitConditions = listOf(time) + exits,
        conditionOperator = conditionOperator,
    )
}

internal fun StepDraft.inputDialog(input: StepInput, rules: StepEditorRules): StepEditorDialog.Input? {
    return when (input) {
        StepInput.Target -> {
            val label = if (type == StepType.Pressure) Res.string.step_unit_pressure else Res.string.step_unit_flow
            StepEditorDialog.Input(input, label, rules.targetRange(type))
        }
        StepInput.RampDuration -> StepEditorDialog.Input(input, Res.string.step_unit_time, rules.rampRange(timeLimit))
        is StepInput.Condition -> {
            val metric = if (input.id == TimeLimitId) {
                BrewMetric.PhaseTime
            } else {
                conditions.find { it.id == input.id }?.metric ?: return null
            }
            StepEditorDialog.Input(input, metric.thresholdLabel(), rules.conditionRange(metric))
        }
    }
}

private fun ConditionDraft.toViewState(measures: List<ConditionMeasure>) = ConditionViewState(
    id = id,
    measure = measure,
    availableMeasures = measures,
    comparison = comparison.takeIf { metric in PressureAndFlowMetrics },
    label = metric.thresholdLabel(),
    value = value.displayValue(),
    canRemove = true,
)

private fun BrewMetric.thresholdLabel(): StringResource = when (this) {
    BrewMetric.PhaseTime -> Res.string.step_editor_threshold_time
    BrewMetric.PumpedVolume -> Res.string.step_editor_threshold_volume
    BrewMetric.CupWeight -> Res.string.step_editor_threshold_weight
    BrewMetric.PumpFlow -> Res.string.step_editor_threshold_flow
    else -> Res.string.step_editor_threshold_pressure
}

private fun Float.displayValue() = toString().removeSuffix(".0")

private const val DefaultRampMillis = 2000L
