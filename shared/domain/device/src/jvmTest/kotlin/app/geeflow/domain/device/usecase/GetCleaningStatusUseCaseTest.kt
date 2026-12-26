package app.geeflow.domain.device.usecase

import app.geeflow.data.device.DeviceController
import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.model.DeviceState
import app.geeflow.data.device.model.DeviceState.Config
import app.geeflow.data.device.model.DeviceState.HeatingMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GetCleaningStatusUseCaseTest {
    private val config = Config(130f, 93f, true, true, 30f, 9f, 5f, 3f, 3, HeatingMode.FullSpeed, true)
    private val state = MutableStateFlow(DeviceState(config = config, brewStatus = DeviceState.BrewStatus.Cleaning))

    @Test
    fun `when cleaning is idle then reports no progress`() = runTest {
        val controller = mockk<DeviceController>()
        val provider = mockk<DeviceControllerProvider>()
        state.value = state.value.copy(brewStatus = DeviceState.BrewStatus.Idle, time = 133)
        every { controller.deviceState } returns state
        every { provider.getController(9) } returns controller
        val useCase = GetCleaningStatusUseCase(provider)

        val result = useCase(9).first()

        assertFalse(result.inProgress)
        assertEquals(CleaningStatus.Progress(0, 5), result.flush)
        assertEquals(CleaningStatus.Progress(0, 3), result.rest)
        assertEquals(CleaningStatus.Progress(0, 3), result.cycle)
    }

    @Test
    fun `when raw device time starts at 133 then cleaning still starts at zero`() = runTest {
        state.value = state.value.copy(time = 133)

        val statuses = monitor()
        runCurrent()

        assertTrue(statuses.last().inProgress)
        assertEquals(CleaningStatus.Progress(0, 5), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(1, 3), statuses.last().cycle)
    }

    @Test
    fun `when three actual seconds elapse then device deciseconds cannot accelerate flushing`() = runTest {
        val statuses = monitor()
        runCurrent()

        advanceTimeBy(3000)
        state.value = state.value.copy(time = 30)
        runCurrent()

        assertEquals(CleaningStatus.Progress(3, 5), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(0, 3), statuses.last().rest)
        assertEquals(CleaningStatus.Progress(1, 3), statuses.last().cycle)
    }

    @Test
    fun `when seven actual seconds elapse without telemetry then local progress enters rest`() = runTest {
        val statuses = monitor()
        runCurrent()

        advanceTimeBy(7000)
        runCurrent()

        assertEquals(CleaningStatus.Progress(5, 5), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(2, 3), statuses.last().rest)
        assertEquals(CleaningStatus.Progress(1, 3), statuses.last().cycle)
    }

    @Test
    fun `when telemetry and unrelated settings update then cleaning clock is not restarted`() = runTest {
        val statuses = monitor()
        runCurrent()

        advanceTimeBy(3000)
        state.value = state.value.copy(time = 300, pressure = 4f, config = config.copy(targetBrewTemp = 94f))
        runCurrent()
        advanceTimeBy(6000)
        runCurrent()

        assertEquals(CleaningStatus.Progress(1, 5), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(2, 3), statuses.last().cycle)
    }

    @Test
    fun `when configured duration expires then holds final progress until the machine is idle`() = runTest {
        val statuses = monitor()
        runCurrent()

        advanceTimeBy(25000)
        runCurrent()
        val completed = statuses.last()
        state.value = state.value.copy(brewStatus = DeviceState.BrewStatus.Idle)
        runCurrent()
        val idle = statuses.last()

        assertTrue(completed.inProgress)
        assertEquals(CleaningStatus.Progress(5, 5), completed.flush)
        assertEquals(CleaningStatus.Progress(3, 3), completed.rest)
        assertEquals(CleaningStatus.Progress(3, 3), completed.cycle)
        assertFalse(idle.inProgress)
        assertEquals(CleaningStatus.Progress(0, 3), idle.cycle)
    }

    @Test
    fun `when another cleaning begins then it cannot inherit elapsed progress from the previous cycle`() = runTest {
        val statuses = monitor()
        runCurrent()

        advanceTimeBy(9000)
        runCurrent()
        state.value = state.value.copy(brewStatus = DeviceState.BrewStatus.Idle)
        runCurrent()
        state.value = state.value.copy(brewStatus = DeviceState.BrewStatus.Cleaning, time = 133)
        runCurrent()

        assertEquals(CleaningStatus.Progress(0, 5), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(1, 3), statuses.last().cycle)
    }

    @Test
    fun `when no cycles are configured then cleaning progress does not throw`() = runTest {
        state.value = state.value.copy(config = config.copy(cleaningCount = 0))

        val statuses = monitor()
        runCurrent()

        assertFalse(statuses.last().inProgress)
        assertEquals(CleaningStatus.Progress(0, 0), statuses.last().cycle)
    }

    @Test
    fun `when flush and rest durations are zero then cleaning progress stays inactive`() = runTest {
        state.value = state.value.copy(config = config.copy(cleaningTimeSec = 0f, cleaningStandbySec = 0f))

        val statuses = monitor()
        runCurrent()

        assertFalse(statuses.last().inProgress)
        assertEquals(CleaningStatus.Progress(0, 0), statuses.last().flush)
        assertEquals(CleaningStatus.Progress(0, 0), statuses.last().rest)
    }

    private fun TestScope.monitor(): List<CleaningStatus> {
        val results = mutableListOf<CleaningStatus>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            observeCleaningStatus(state, testScheduler.timeSource).collect { results += it }
        }
        return results
    }
}
