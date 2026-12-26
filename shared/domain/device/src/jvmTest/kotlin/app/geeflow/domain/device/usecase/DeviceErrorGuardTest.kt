package app.geeflow.domain.device.usecase

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.ProfileStep
import app.geeflow.data.device.DeviceController
import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.MaintenanceSettingsRepository
import app.geeflow.data.device.model.DeviceError
import app.geeflow.data.device.model.DeviceState
import app.geeflow.data.user.UserRepository
import app.geeflow.domain.device.ProfileExecutionCoordinator
import app.geeflow.domain.device.ProfileExecutionRecorder
import app.geeflow.domain.exception.DeviceErrorException
import app.geeflow.domain.exception.DeviceNotConnectedException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DeviceErrorGuardTest {
    private val controller = mockk<DeviceController>(relaxed = true)
    private val provider = mockk<DeviceControllerProvider>()
    private val maintenance = mockk<MaintenanceSettingsRepository>(relaxUnitFun = true)
    private val users = mockk<UserRepository>()
    private val coordinator = mockk<ProfileExecutionCoordinator>(relaxUnitFun = true)
    private val state = MutableStateFlow(DeviceState(connectionStatus = DeviceState.ConnectionStatus.Connected))
    private val profile = BrewProfile(
        userId = 1,
        name = "Shot",
        description = "",
        finishCondition = null,
        steps = listOf(ProfileStep.Pressure(30, 9f)),
    )

    init {
        every { controller.deviceState } returns state
        every { provider.getController(9) } returns controller
        coEvery { coordinator.withUnownedControl<Unit>(9, any()) } coAnswers {
            secondArg<suspend () -> Unit>().invoke()
        }
    }

    @Test
    fun `when a known or unknown fault is active then rejects starts and live targets without side effects`() = runTest {
        val operations: List<suspend () -> Unit> = listOf(
            { StartManualBrewingUseCase(coordinator, provider)(9) },
            { StartFreeVariableBrewingUseCase(coordinator, provider)(9, true) },
            { StartFreeVariableBrewingUseCase(coordinator, provider)(9, false) },
            { StartProfileBrewingUseCase(provider, users, coordinator)(9, profile) },
            { StartCleaningUseCase(coordinator, maintenance, provider)(9) },
            { SetFreeBrewFlowUseCase(coordinator, provider)(9, 2f) },
            { SetFreeBrewPressureUseCase(coordinator, provider)(9, 9f) },
        )

        for (code in (1..8) + 258) {
            state.value = state.value.copy(error = DeviceError(code))

            for (operation in operations) {
                val result = runCatching { operation() }

                val error = assertIs<DeviceErrorException>(result.exceptionOrNull())
                assertEquals(9L, error.deviceId)
                assertEquals(code, error.errorCode)
            }
        }

        coVerify(exactly = 0) {
            controller.brewing.startManualBrewing()
            controller.brewing.startFreeVariableBrewing(any())
            coordinator.start(any(), any())
            controller.maintenance.setCleaningSettings(any(), any(), any())
            controller.maintenance.startCleaning()
            controller.brewing.setFreeBrewFlowTarget(any())
            controller.brewing.setFreeBrewPressureTarget(any())
            maintenance.postpone(any(), any(), any())
        }
    }

    @Test
    fun `when tank shortage appears during freehand then live targets remain available`() = runTest {
        state.value = state.value.copy(
            brewStatus = DeviceState.BrewStatus.FreeVariable,
            error = DeviceError(1),
            waterLevelAlarm = true,
        )
        val brewing = controller.brewing

        SetFreeBrewPressureUseCase(coordinator, provider)(9, 6f)
        SetFreeBrewFlowUseCase(coordinator, provider)(9, 3f)

        coVerify(exactly = 1) { brewing.setFreeBrewPressureTarget(6f) }
        coVerify(exactly = 1) { brewing.setFreeBrewFlowTarget(3f) }
    }

    @Test
    fun `when tank shortage is active before a shot then starting and purge remain blocked`() = runTest {
        state.value = state.value.copy(error = DeviceError(1), waterLevelAlarm = true)

        val starts = listOf(
            runCatching { StartManualBrewingUseCase(coordinator, provider)(9) },
            runCatching { StartFreeVariableBrewingUseCase(coordinator, provider)(9, false) },
            runCatching { StartProfileBrewingUseCase(provider, users, coordinator)(9, profile) },
            runCatching { StartCleaningUseCase(coordinator, maintenance, provider)(9) },
        )

        starts.forEach { assertIs<DeviceErrorException>(it.exceptionOrNull()) }
        coVerify(exactly = 0) {
            controller.brewing.startManualBrewing()
            controller.brewing.startFreeVariableBrewing(any())
            coordinator.start(any(), any())
            controller.maintenance.startCleaning()
        }
    }

    @Test
    fun `when live brew has another fault or an unclassified water alarm then control stays blocked`() = runTest {
        val faults = ((2..8) + 258).map { DeviceError(it) } + null
        state.value = state.value.copy(brewStatus = DeviceState.BrewStatus.FreeVariable, waterLevelAlarm = true)

        val failures = faults.map { fault ->
            state.value = state.value.copy(error = fault)
            runCatching { SetFreeBrewPressureUseCase(coordinator, provider)(9, 6f) }
        }

        failures.forEach { assertIs<DeviceErrorException>(it.exceptionOrNull()) }
        coVerify(exactly = 0) { controller.brewing.setFreeBrewPressureTarget(any()) }
    }

    @Test
    fun `when tank shortage occurs outside freehand then live control does not bypass the alarm`() {
        val statuses = DeviceState.BrewStatus.entries.filterNot { it == DeviceState.BrewStatus.FreeVariable }

        val failures = statuses.map { status ->
            state.value = state.value.copy(brewStatus = status, error = DeviceError(1), waterLevelAlarm = true)
            runCatching { controller.requireBrewControlReady(9) }
        }

        failures.forEach { assertIs<DeviceErrorException>(it.exceptionOrNull()) }
    }

    @Test
    fun `when disconnected with tank shortage then continuing control still rejects the connection`() {
        state.value = state.value.copy(
            connectionStatus = DeviceState.ConnectionStatus.Disconnected,
            brewStatus = DeviceState.BrewStatus.FreeVariable,
            error = DeviceError(1),
        )

        val result = runCatching { controller.requireBrewControlReady(9) }

        assertIs<DeviceNotConnectedException>(result.exceptionOrNull())
    }

    @Test
    fun `when legacy water alarm is cleared then allows previously blocked operation`() = runTest {
        state.value = state.value.copy(waterLevelAlarm = true)

        val result = runCatching { StartManualBrewingUseCase(coordinator, provider)(9) }

        assertIs<DeviceErrorException>(result.exceptionOrNull())

        state.value = state.value.copy(waterLevelAlarm = false)

        StartManualBrewingUseCase(coordinator, provider)(9)

        coVerify(exactly = 1) { controller.brewing.startManualBrewing() }
    }

    @Test
    fun `when device is disconnected and has a fault then connection error takes precedence`() {
        state.value = state.value.copy(
            connectionStatus = DeviceState.ConnectionStatus.Disconnected,
            error = DeviceError(8),
        )

        val result = runCatching { controller.requireReady(9) }

        assertIs<DeviceNotConnectedException>(result.exceptionOrNull())
    }

    @Test
    fun `when a fault is active then stop commands remain available`() = runTest {
        state.value = state.value.copy(error = DeviceError(6), brewStatus = DeviceState.BrewStatus.Manual)
        coEvery { coordinator.stop(9) } returns false
        val brewing = controller.brewing
        val cleaning = controller.maintenance

        StopBrewingUseCase(provider, coordinator)(9)
        StopCleaningUseCase(provider)(9)
        StopFreeVariableBrewingUseCase(coordinator, provider)(9)

        coVerify(exactly = 1) {
            brewing.stopManualBrewing()
            cleaning.stopCleaning()
            brewing.stopFreeVariableBrewing()
        }
    }

    @Test
    fun `when a fault is active then direct profile coordinator start rejects it`() = runTest {
        val execution = ProfileExecutionCoordinator(provider, backgroundScope, mockk<ProfileExecutionRecorder>())
        state.value = state.value.copy(error = DeviceError(258))

        val result = runCatching { execution.start(9, profile) }

        assertIs<DeviceErrorException>(result.exceptionOrNull())
        coVerify(exactly = 0) {
            controller.profiles.startProfileBrewing(any())
            controller.profiles.openLiveSession(any())
        }
    }
}
