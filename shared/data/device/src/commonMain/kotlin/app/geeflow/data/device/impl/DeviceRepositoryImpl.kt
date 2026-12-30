package app.geeflow.data.device.impl

import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import app.geeflow.data.device.model.SupportedDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.annotation.Singleton
import kotlin.time.Clock

@Singleton
class DeviceRepositoryImpl(
    private val devicesDao: DevicesDao,
) : DeviceRepository {

    private val _devices = MutableStateFlow<List<Device>>(emptyList())
    override val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    init {
        devicesDao.observeDevices(::refresh)
        refresh()
    }

    override fun addDevice(device: Device): Long = devicesDao.insertDevice(device)

    override fun getDeviceById(id: Long): Device? = devicesDao.getDeviceById(id)

    override fun getDeviceByBleMacAddress(macAddress: String): Device? = devicesDao.getDeviceByBleMac(macAddress)

    override fun updateModel(id: Long, model: SupportedDevice) {
        devicesDao.updateModel(id, model)
    }

    override fun renameDevice(id: Long, name: String) {
        devicesDao.updateName(id, name)
    }

    override fun removeDeviceById(id: Long) {
        devicesDao.deleteDevice(id)
    }

    override fun setLastUsedDevice(id: Long) {
        devicesDao.updateLastUsed(id)
    }

    override fun updateConnection(id: Long, connection: DeviceConnection) {
        devicesDao.updateConnection(id, connection)
    }

    override fun bindProfile(deviceId: Long, profileId: Long) {
        val previous = devicesDao.getDeviceById(deviceId)?.boundAt ?: 0L
        devicesDao.bindProfile(deviceId, profileId, maxOf(Clock.System.now().toEpochMilliseconds(), previous + 1))
    }

    override fun applySyncedBinding(device: Device, profileId: Long, pinnedAt: Long) {
        devicesDao.applySyncedBinding(device, profileId, pinnedAt)
    }

    override fun clearAll() {
        devicesDao.clearAll()
    }

    private fun refresh() {
        _devices.value = devicesDao.getAllDevices()
    }
}
