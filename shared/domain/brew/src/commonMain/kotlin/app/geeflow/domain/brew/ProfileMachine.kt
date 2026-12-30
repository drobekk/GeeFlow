package app.geeflow.domain.brew

import app.geeflow.data.brew.sync.LocalProfilePin
import app.geeflow.data.brew.sync.ProfilePin
import app.geeflow.data.brew.sync.ProfileSnapshot
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import okio.ByteString.Companion.encodeUtf8

// The advertised hardware address is shared across platforms, unlike the BLE peripheral ID.
val Device.profileMachineId: String?
    get() = when (val ble = connection) {
        is DeviceConnection.Ble -> ble.macAddress.machineId()
    }

private fun String.machineId(): String? {
    val mac = replace(":", "").replace("-", "").uppercase()
    if (mac.length != MAC_LENGTH || !mac.all { it in "0123456789ABCDEF" }) return null
    return mac.encodeUtf8().sha256().hex()
}

private fun Device.bindingKey(clientId: String): LocalProfilePin = LocalProfilePin(
    profileId = checkNotNull(boundProfileId),
    machineId = profileMachineId ?: "local:$clientId:$id",
    pinnedAt = boundAt,
)

internal fun List<Device>.profilePins(clientId: String = ""): Set<LocalProfilePin> =
    filter { it.boundProfileId != null }.mapTo(mutableSetOf()) { it.bindingKey(clientId) }

internal fun DeviceRepository.applySyncedBindings(
    machines: List<Device>,
    pins: Map<String, ProfilePin>,
    snapshot: ProfileSnapshot,
) {
    val synced = snapshot.entries.associateBy { it.syncId }
    machines.forEach { device ->
        val pin = device.profileMachineId?.let(pins::get) ?: return@forEach
        val profileId = synced[pin.syncId]?.profile?.id ?: return@forEach
        if (device.boundAt > pin.pinnedAt) return@forEach
        if (device.boundProfileId != profileId || device.boundAt != pin.pinnedAt) {
            applySyncedBinding(device, profileId, pin.pinnedAt)
        }
    }
}

private const val MAC_LENGTH = 12
