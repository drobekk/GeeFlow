package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType

internal data class StepDraft(
    val type: StepType,
    val name: String,
    val pressure: Float,
    val flow: Float,
    val ramp: PhaseRamp,
    val timeLimit: Float,
    val conditionOperator: ConditionOperator,
    val conditions: List<ConditionDraft>,
) {
    val target: Float get() = when (type) {
        StepType.Pressure -> pressure
        StepType.Flow -> flow
        StepType.Wait -> 0f
    }
    val usesRamp: Boolean get() = type != StepType.Wait && ramp.style != RampStyle.Instant
}

internal data class ConditionDraft(
    val id: Long,
    val measure: ConditionMeasure,
    val comparison: ThresholdComparison = ThresholdComparison.Above,
    val value: Float,
) {
    val metric: BrewMetric get() = measure.metric
}

internal const val TimeLimitId = 0L
internal const val MillisecondsPerSecond = 1000f
