package app.geeflow.data.device

import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import app.geeflow.data.device.model.SupportedDevice
import kotlinx.coroutines.flow.StateFlow

interface DeviceRepository {
    val devices: StateFlow<List<Device>>

    fun addDevice(device: Device): Long
    fun getDeviceById(id: Long): Device?
    fun getDeviceByBleMacAddress(macAddress: String): Device?
    fun updateModel(id: Long, model: SupportedDevice)
    fun renameDevice(id: Long, name: String)
    fun removeDeviceById(id: Long)
    fun setLastUsedDevice(id: Long)
    fun updateConnection(id: Long, connection: DeviceConnection)
    fun bindProfile(deviceId: Long, profileId: Long)
    fun applySyncedBinding(device: Device, profileId: Long, pinnedAt: Long)
    fun clearAll()
}
