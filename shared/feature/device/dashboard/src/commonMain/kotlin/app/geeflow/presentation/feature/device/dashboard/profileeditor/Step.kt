package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.PhaseRamp

internal data class Step(
    val id: Long,
    val type: StepType,
    val timeSec: Int,
    val value: Float,
    val phaseId: String = id.toString(),
    val phaseName: String = "",
    val ramp: PhaseRamp = PhaseRamp(),
    val minimumDurationMillis: Long = 0,
    val exitConditions: List<ExitCondition> = emptyList(),
    val conditionOperator: ConditionOperator = ConditionOperator.Or,
    val experimental: Boolean = false,
)

internal enum class StepType {
    Flow,
    Pressure,
    Wait,
}
