package app.geeflow.domain.brew

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.brew.sync.ProfilePin
import app.geeflow.data.brew.sync.ProfileRevision
import app.geeflow.data.brew.sync.ProfileSnapshot
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class ProfileMachineTest {
    @Test
    fun `when the same machine receives a newer pin then the synced profile uses its local ID without binding hardware`() {
        val devices = mockk<DeviceRepository>(relaxUnitFun = true)
        val machine = Device(
            id = 1,
            name = "Lita",
            connection = DeviceConnection.Ble("one", "AA:BB:CC:DD:EE:FF"),
            boundProfileId = 3,
            boundAt = 10,
        )
        val profile = BrewProfile(
            id = 42,
            userId = 7,
            name = "Espresso",
            description = "",
            finishCondition = null,
            steps = listOf(ProfileStep.Pressure(30, 9f)),
        )
        val snapshot = ProfileSnapshot("phone", listOf(ProfileRevision("espresso", 1, "a", profile)))
        val pins = mapOf(checkNotNull(machine.profileMachineId) to ProfilePin("espresso", 20, "tablet"))

        devices.applySyncedBindings(listOf(machine, machine.copy(id = 2, boundAt = 30)), pins, snapshot)

        verify(exactly = 1) { devices.applySyncedBinding(machine, 42, 20) }
        verify(exactly = 0) { devices.applySyncedBinding(match { it.id == 2L }, any(), any()) }
        verify(exactly = 0) { devices.bindProfile(any(), any()) }
    }

    @Test
    fun `when the same machine is paired on two platforms then only the hardware address determines its identity`() {
        val phone = Device(1, "Kitchen", DeviceConnection.Ble("ios-uuid", "AA:BB:CC:DD:EE:FF"))
        val tablet = Device(2, "Lita", DeviceConnection.Ble("android", "aabbccddeeff"))
        val other = tablet.copy(connection = DeviceConnection.Ble("android", "AA:BB:CC:DD:EE:00"))

        val id = phone.profileMachineId

        assertNotNull(id)
        assertEquals(id, tablet.profileMachineId)
        assertNotEquals(id, other.profileMachineId)
    }

    @Test
    fun `when a machine has no hardware address then its pin has no matching identity`() {
        val machine = Device(1, "Lita", DeviceConnection.Ble("uuid", ""), boundProfileId = 7)

        val pin = listOf(machine).profilePins("phone").single()

        assertEquals(7L, pin.profileId)
        assertEquals("local:phone:1", pin.machineId)
    }
}
