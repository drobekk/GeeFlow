package app.geeflow.presentation.feature.device.dashboard.profileeditor

import androidx.compose.runtime.Composable
import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.MeasurementScope
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_boiler
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_flow
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_group
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_pump
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_step_volume
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_step_weight
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_water
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_metric_weight
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_required_time
import org.jetbrains.compose.resources.stringResource

internal data class ConditionMeasure(val metric: BrewMetric, val scope: MeasurementScope = MeasurementScope.Total)

@Composable
internal fun BrewMetric.conditionLabel(): String = stringResource(
    when (this) {
        BrewMetric.PhaseTime -> Res.string.step_editor_required_time
        BrewMetric.PumpedVolume -> Res.string.step_editor_metric_water
        BrewMetric.CupWeight -> Res.string.step_editor_metric_weight
        BrewMetric.PumpFlow -> Res.string.step_editor_metric_flow
        BrewMetric.PumpPressure -> Res.string.step_editor_metric_pump
        BrewMetric.GroupPressure -> Res.string.step_editor_metric_group
        BrewMetric.BoilerPressure -> Res.string.step_editor_metric_boiler
    },
)

@Composable
internal fun ConditionMeasure.conditionLabel(): String = when (scope) {
    MeasurementScope.Total -> metric.conditionLabel()
    MeasurementScope.Step -> when (metric) {
        BrewMetric.PumpedVolume -> stringResource(Res.string.step_editor_metric_step_volume)
        BrewMetric.CupWeight -> stringResource(Res.string.step_editor_metric_step_weight)
        else -> metric.conditionLabel()
    }
}
