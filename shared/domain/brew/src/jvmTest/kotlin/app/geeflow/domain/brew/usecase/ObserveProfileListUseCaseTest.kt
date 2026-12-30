package app.geeflow.domain.brew.usecase

import app.geeflow.data.brew.BrewProfileRepository
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.device.DeviceRepository
import app.geeflow.data.device.model.Device
import app.geeflow.data.device.model.DeviceConnection
import app.geeflow.data.user.UserRepository
import app.geeflow.data.user.model.User
import app.geeflow.domain.brew.profileMachineId
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ObserveProfileListUseCaseTest {
    private val users = mockk<UserRepository>()
    private val machines = mockk<DeviceRepository>()
    private val recipes = mockk<BrewProfileRepository>()
    private val observe = ObserveProfileListUseCase(machines, recipes, GetSelectedUserUseCase(users))
    private val selected = Device(1, "A", DeviceConnection.Ble("one", "AA:BB:CC:DD:EE:FF"))
    private val other = Device(2, "B", DeviceConnection.Ble("two", "AA:BB:CC:DD:EE:00"), boundProfileId = 3)
    private val profile = BrewProfile(
        id = 3,
        userId = 7,
        name = "Espresso",
        description = "",
        finishCondition = null,
        steps = listOf(ProfileStep.Pressure(30, 9f)),
    )

    init {
        every { users.selectedUser } returns MutableStateFlow(User(7, "Ada"))
        every { machines.devices } returns MutableStateFlow(listOf(selected, other))
    }

    @Test
    fun `when the selected machine has a remote pin then it comes first and the other machine stays protected`() = runTest {
        val pinned = profile.copy(id = 4, remoteMachineIds = setOf(checkNotNull(selected.profileMachineId)))
        every { recipes.brewProfiles } returns MutableStateFlow(listOf(profile, profile.copy(id = 5), pinned))

        val result = observe(1).first()

        assertEquals(listOf(4L, 3L, 5L), result.map { it.profile.id })
        assertTrue(result.first().binding.onSelectedMachine)
        assertEquals(ProfileBinding.Shared, result.first().binding)
        assertEquals(ProfileBinding.Other, result[1].binding)
        assertEquals(ProfileBinding.None, result.last().binding)
    }

    @Test
    fun `when multiple added machines use one profile then it stays locked until a different profile replaces it`() = runTest {
        val devices = MutableStateFlow(listOf(selected.copy(boundProfileId = 3), other))
        every { machines.devices } returns devices
        every { recipes.brewProfiles } returns MutableStateFlow(listOf(profile, profile.copy(id = 4)))

        val shared = observe(1).first()
        devices.value = listOf(selected.copy(boundProfileId = 3), other.copy(boundProfileId = 4))
        val changed = observe(1).first()

        assertEquals(ProfileBinding.Shared, shared.first().binding)
        assertEquals(ProfileBinding.Selected, changed.first().binding)
        assertEquals(ProfileBinding.Other, changed.last().binding)
    }
}
