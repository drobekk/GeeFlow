package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.MeasurementScope
import app.geeflow.data.brew.model.PressureLocation
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType

internal class StepEditorRules(context: StepEditorContext) {
    private val capabilities = context.capabilities
    private val pressureRange = context.pressureRange
    private val flowRange = context.flowRange
    private val otherSteps = context.steps.filterNot { it.id == context.step.id }
    private val otherControls = otherSteps.map { it.type }.filterNot { it == StepType.Wait }.toSet()
    private val hasExperimentalStep = otherSteps.any { it.experimental }

    val timeMeasure = ConditionMeasure(BrewMetric.PhaseTime, context.step.timeCondition.scope)
    val stepNumber = context.steps.indexOfFirst { it.id == context.step.id }
        .let { if (it < 0) context.steps.size + 1 else it + 1 }
    val experimentalRamps = RampStyle.entries.filterNot { it in capabilities.native?.ramps.orEmpty() }
    val availableMeasures = (capabilities.native?.exitMetrics.orEmpty() + capabilities.telemetry)
        .filterNot { it == BrewMetric.PhaseTime }
        .sortedBy { it.ordinal }
        .flatMap { metric ->
            if (metric in capabilities.telemetry && (metric == BrewMetric.PumpedVolume || metric == BrewMetric.CupWeight)) {
                listOf(ConditionMeasure(metric), ConditionMeasure(metric, MeasurementScope.Step))
            } else {
                listOf(ConditionMeasure(metric))
            }
        }

    fun isExperimental(draft: StepDraft): Boolean =
        conditionExperimental(timeMeasure) || (draft.type != StepType.Wait && draft.ramp.style in experimentalRamps) ||
            draft.conditions.any { conditionExperimental(it.measure) }

    fun controlsLocked(draft: StepDraft): Boolean =
        !capabilities.liveModeSwitch && otherControls.isNotEmpty() && (hasExperimentalStep || isExperimental(draft))

    fun compatible(draft: StepDraft): Boolean = !controlsLocked(draft) ||
        (otherControls.size == 1 && (draft.type == StepType.Wait || draft.type in otherControls))

    fun canSave(draft: StepDraft): Boolean = with(draft) {
        val validTarget = type == StepType.Wait || (target.isFinite() && target in targetRange(type))
        val validRamp = !usesRamp || (ramp.durationMillis > 0 && ramp.durationMillis <= timeLimit * MillisecondsPerSecond)
        val validTime = timeLimit > 0f && timeLimit <= Int.MAX_VALUE / MillisecondsPerSecond
        val validConditions = conditions.all { it.value.isFinite() && it.value >= 0f }
        validTarget && validRamp && validTime && validConditions && compatible(this)
    }

    fun targetRange(type: StepType) = if (type == StepType.Flow) flowRange else pressureRange

    fun rampRange(timeLimit: Float) = MinimumRampSeconds..timeLimit

    fun conditionRange(metric: BrewMetric) = when (metric) {
        BrewMetric.PhaseTime -> 1f..MaximumInputValue
        BrewMetric.PumpPressure -> pressureRange
        BrewMetric.PumpFlow -> flowRange
        else -> 0f..MaximumInputValue
    }

    fun conditionExperimental(measure: ConditionMeasure): Boolean =
        measure.scope == MeasurementScope.Step || measure.metric !in capabilities.native?.exitMetrics.orEmpty()

    private fun liveControlSupported(control: StepType): Boolean = when (control) {
        StepType.Pressure -> PressureLocation.Pump in capabilities.livePressure
        StepType.Flow -> capabilities.liveFlow != null
        StepType.Wait -> capabilities.livePause
    }

    fun controlAvailable(control: StepType): Boolean = liveControlSupported(control) || when (control) {
        StepType.Pressure -> PressureLocation.Pump in capabilities.native?.pressureLocations.orEmpty()
        StepType.Flow -> capabilities.native?.flow == true
        StepType.Wait -> capabilities.native?.pause == true
    }

    fun rampSupported(type: StepType, style: RampStyle): Boolean =
        style !in experimentalRamps || liveControlSupported(type)
}

private const val MinimumRampSeconds = 0.1f
private const val MaximumInputValue = 65535f

internal val PressureAndFlowMetrics = setOf(
    BrewMetric.PumpPressure,
    BrewMetric.GroupPressure,
    BrewMetric.BoilerPressure,
    BrewMetric.PumpFlow,
)
