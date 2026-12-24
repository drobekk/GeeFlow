package app.geeflow.presentation.feature.device.dashboard.main

import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.PhaseTransition
import app.geeflow.data.device.model.DeviceError
import app.geeflow.presentation.feature.device.dashboard.components.BrewButtonState
import app.geeflow.presentation.feature.device.dashboard.model.ChartData

data class DeviceDashboardViewState(
    val user: User = User(),
    val device: Device = Device(),
    val brew: Brew = Brew(),
    val dialog: Dialog? = null,
    val visibleCharts: Set<DashboardChartType> = setOf(
        DashboardChartType.Pressure,
        DashboardChartType.FlowRate,
        DashboardChartType.WeightRate,
    ),
    val hotWaterSupported: Boolean = false,
    val brewButtonState: BrewButtonState = BrewButtonState.Idle,
) {
    enum class DashboardChartType {
        Pressure,
        FlowRate,
        WeightRate,
        Volume,
        Weight,
    }

    data class User(
        val id: String = "",
        val name: String = "",
        val photoFileName: String? = null,
    )

    data class Brew(
        val profileId: Long? = null,
        val name: String = "",
        val description: String = "",
        val time: Int = 0,
        val data: Map<Float, ChartData> = getEmptyChartData(),
        /**
         * Target curve of a recorded brew being replayed. Non-null only while a history entry is
         * shown, so the charts can overlay that brew's own profile instead of the selected one —
         * an empty map means the recorded brew had no profile.
         */
        val phaseProgram: BrewProgram? = null,
        val phaseTransitions: List<PhaseTransition> = emptyList(),
        val historyTarget: Map<Float, ChartData>? = null,
    ) {
        fun withProfile(id: Long, name: String, description: String): Brew =
            if (profileId == id) {
                copy(name = name, description = description)
            } else {
                Brew(profileId = id, name = name, description = description)
            }
    }

    data class Device(
        val id: Long = 0L,
        val name: String = "",
        val brewBoilerTemp: String? = null,
        val steamBoilerTemp: String? = null,
        val pressure: String? = null,
        val connectionStatus: ConnectionStatus = ConnectionStatus.Disconnected,
        val brewStatus: BrewStatus = BrewStatus.Idle,
        val dispensingHotWater: Boolean = false,
        val smartScaleConnected: Boolean = false,
        val singleDoseGrinderConnected: Boolean = false,
        val alarm: Boolean = false,
        val error: DeviceError? = null,
    ) {
        val isBrewing = brewStatus != BrewStatus.Idle

        enum class ConnectionStatus {
            Disconnected,
            Connecting,
            Synchronizing,
            Connected,
        }

        enum class BrewStatus {
            Manual,
            Profile,
            Idle,
        }
    }

    sealed interface Dialog {
        data object Errors : Dialog
        object BluetoothPermissionMissing : Dialog
    }
}

internal fun getEmptyChartData() = mapOf(
    0f to ChartData(
        pressure = 0.0f,
        weight = 0f,
        weightPerSecond = 0f,
        volume = 0f,
        volumePerSecond = 0f,
    ),
)
