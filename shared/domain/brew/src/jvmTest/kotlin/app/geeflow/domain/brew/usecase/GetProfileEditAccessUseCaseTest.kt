package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import app.geeflow.data.device.model.DeviceState
import app.geeflow.domain.brew.profileMachineId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

class GetProfileEditAccessUseCaseTest {
    private val devices = mockk<DeviceRepository>()
    private val profiles = mockk<BrewProfileRepository>()
    private val controllers = mockk<DeviceControllerProvider>()
    private val access = GetProfileEditAccessUseCase(devices, profiles, controllers)
    private val machine = Device(1, "WDG", DeviceConnection.Ble("one", "AA:BB:CC:DD:EE:FF"), boundProfileId = 3)
    private val recipe = BrewProfile(3, 7, "Shot", "", program = BrewProgram.Phases(emptyList()))
    private val state = MutableStateFlow(DeviceState())

    init {
        every { devices.devices } returns MutableStateFlow(listOf(machine))
        every { profiles.brewProfiles } returns MutableStateFlow(listOf(recipe, recipe.copy(id = 4)))
        every { controllers.getController(1).deviceState } returns state
    }

    @Test
    fun `when the bound machine connects and disconnects then editing follows the connection`() {
        val offline = access(1, 3)
        state.value = DeviceState(connectionStatus = DeviceState.ConnectionStatus.Connected)
        val connected = access(1, 3)
        state.value = DeviceState(connectionStatus = DeviceState.ConnectionStatus.Synchronizing)
        val syncing = access(1, 3)

        assertEquals(ProfileEditAccess.ConnectionRequired, offline)
        assertEquals(ProfileEditAccess.Bound, connected)
        assertEquals(ProfileEditAccess.ConnectionRequired, syncing)
    }

    @Test
    fun `when the machine is offline then new and unpinned profiles stay editable`() {
        val new = access(1, null)
        val existing = access(1, 4)

        assertEquals(ProfileEditAccess.Unpinned, new)
        assertEquals(ProfileEditAccess.Unpinned, existing)
    }

    @Test
    fun `when a synced pin is offline then even its details require the correct machine`() {
        val synced = recipe.copy(remoteMachineIds = setOf(checkNotNull(machine.profileMachineId)))
        every { devices.devices } returns MutableStateFlow(listOf(machine.copy(boundProfileId = null)))
        every { profiles.brewProfiles } returns MutableStateFlow(listOf(synced))

        val offline = access(1, 3)
        state.value = DeviceState(connectionStatus = DeviceState.ConnectionStatus.Connected)
        val connected = access(1, 3)
        val other = access(2, 3)

        assertEquals(ProfileEditAccess.ConnectionRequired, offline)
        assertEquals(ProfileEditAccess.DetailsOnly, connected)
        assertEquals(ProfileEditAccess.ConnectionRequired, other)
    }
}
