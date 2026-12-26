package app.geeflow.domain.device.usecase

import app.geeflow.data.device.DeviceController
import app.geeflow.data.device.model.DeviceError
import app.geeflow.data.device.model.DeviceState.BrewStatus
import app.geeflow.domain.exception.DeviceErrorException

/** Guards operations that start or control machine work; stopping remains available. */
fun DeviceController.requireReady(deviceId: Long) {
    requireConnected(deviceId)
    val state = deviceState.value
    if (state.hasError) throw DeviceErrorException(deviceId, state.error?.code)
}

/** Continue an active live brew through tank shortage; starting any new work still uses requireReady. */
fun DeviceController.requireBrewControlReady(deviceId: Long) {
    requireConnected(deviceId)
    val state = deviceState.value
    val finishesCurrentShot = state.brewStatus == BrewStatus.FreeVariable &&
        state.error?.type == DeviceError.Type.WaterShortage
    if (state.hasError && !finishesCurrentShot) throw DeviceErrorException(deviceId, state.error?.code)
}
