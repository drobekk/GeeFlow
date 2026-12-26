package app.geeflow.domain.device

import app.geeflow.data.brew.BrewHistoryRepository
import app.geeflow.data.brew.model.BrewDataPoint
import app.geeflow.data.brew.model.BrewHistoryEntry
import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.BrewPhase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.PhaseControl
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.data.device.DeviceController
import app.geeflow.data.device.DeviceControllerProvider
import app.geeflow.data.device.DeviceProfileControl
import app.geeflow.data.device.LiveBrewSession
import app.geeflow.data.device.impl.controller.DemoDeviceController
import app.geeflow.data.device.model.DeviceError
import app.geeflow.data.device.model.DeviceState
import app.geeflow.data.device.model.pumpTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

class ProfileExecutionCoordinatorTest {
    @Test
    fun `when first telemetry resets previous shot volume then exit condition advances without stopping`() = runBlocking {
        val fixture = Fixture()
        fixture.device.update { it.copy(volume = 133f) }
        fixture.telemetryDelayMillis = 500
        fixture.firstTelemetryVolume = 0f
        val first = BrewPhase(
            "first",
            control = PhaseControl.Pressure(3f),
            maximumDurationMillis = 10000,
            exitConditions = listOf(ExitCondition(BrewMetric.PumpedVolume, ThresholdComparison.Above, 1f)),
        )
        val profile = fixture.profile.copy(
            finishCondition = Condition.Volume(33f),
            program = BrewProgram.Phases(listOf(first, first.copy(id = "last", control = PhaseControl.Pressure(6f)))),
        )

        try {
            fixture.coordinator.start(1, profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            val initialTarget = fixture.writes.value.first()
            withTimeout(4000) { fixture.device.first { it.telemetryTime != null } }
            fixture.device.update { it.copy(volume = 1f, telemetryTime = Clock.System.now()) }
            withTimeout(4000) { fixture.writes.first { PhaseControl.Pressure(6f) in it } }
            val advanced = fixture.coordinator.state.value.active
            val prematureStops = fixture.stops
            fixture.device.update { it.copy(volume = 33f, telemetryTime = Clock.System.now()) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            val completed = fixture.coordinator.state.value

            assertEquals(PhaseControl.Pressure(3f), initialTarget)
            assertTrue(advanced)
            assertEquals(0, prematureStops)
            assertEquals("global_goal", completed.trace?.endReason)
            assertEquals(1, fixture.stops)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun `when last phase expires before global volume then keeps brewing and stops once at the goal`() = runBlocking {
        val fixture = Fixture()
        val profile = fixture.profile.copy(finishCondition = Condition.Volume(40f))

        try {
            fixture.coordinator.start(1, profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            fixture.device.update { it.copy(volume = 35f) }
            delay(600)
            val waiting = fixture.coordinator.state.value.active
            val prematureStops = fixture.stops
            fixture.device.update { it.copy(volume = 40f, telemetryTime = Clock.System.now()) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            val completed = fixture.coordinator.state.value

            assertTrue(waiting)
            assertEquals(0, prematureStops)
            assertEquals("global_goal", completed.trace?.endReason)
            assertEquals(1, fixture.stops)
            assertFalse(completed.stopPending)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun `when tank shortage appears mid shot then continues control and stops at the global goal`() = runBlocking {
        val fixture = Fixture(continuous = true)
        val profile = fixture.profile.copy(finishCondition = Condition.Volume(40f))

        try {
            fixture.coordinator.start(1, profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            val writesBeforeAlarm = fixture.writes.value.size
            fixture.device.update {
                it.copy(error = DeviceError(1), waterLevelAlarm = true, volume = 10f, telemetryTime = Clock.System.now())
            }
            withTimeout(4000) { fixture.writes.first { it.size >= writesBeforeAlarm + 2 } }
            val activeAtAlarm = fixture.coordinator.state.value.active
            val stopsAtAlarm = fixture.stops
            fixture.device.update { it.copy(volume = 40f, telemetryTime = Clock.System.now()) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            val completed = fixture.coordinator.state.value

            assertTrue(activeAtAlarm)
            assertEquals(0, stopsAtAlarm)
            assertEquals("global_goal", completed.trace?.endReason)
            assertEquals(1, fixture.stops)
            assertFalse(completed.stopPending)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun `when a fault occurs during live profile then stops the session`() = runBlocking {
        val fixture = Fixture(continuous = true)

        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            fixture.device.update { it.copy(error = DeviceError(8)) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }

            assertEquals(1, fixture.stops)
            assertEquals(DeviceState.BrewStatus.Idle, fixture.device.value.brewStatus)
            assertTrue(fixture.coordinator.state.value.message.orEmpty().contains("reports an active error: 8"))
        } finally {
            fixture.scope.cancel()
        }
    }

    private class Fixture(val continuous: Boolean = false) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val device = MutableStateFlow(
            DeviceState(
                connectionStatus = DeviceState.ConnectionStatus.Connected,
                pressure = 0f,
                flowRate = 0f,
                volume = 0f
            )
        )
        var failWrite = false
        var failStart = false
        var stopFailures = 0
        var telemetryDelayMillis = 0L
        var firstTelemetryVolume: Float? = null
        var stops = 0
        val writes = MutableStateFlow<List<PhaseControl>>(emptyList())
        val saved = MutableStateFlow<List<BrewHistoryEntry>>(emptyList())
        val recorder = ProfileExecutionRecorder(object : BrewHistoryRepository {
            override fun addBrew(entry: BrewHistoryEntry, dataPoints: Map<Float, BrewDataPoint>) {
                saved.update { it + entry }
            }
            override fun getBrews(userId: Long, query: String, limit: Int, offset: Int) = saved.value
            override fun getBrewDataPoints(id: Long): Map<Float, BrewDataPoint> = emptyMap()
            override fun deleteBrew(id: Long) = Unit
        })
        val controller = object : DeviceController by DemoDeviceController(scope) {
            override val deviceState = device
            override val profiles = object : DeviceProfileControl by DemoDeviceController(scope).profiles {
                override fun telemetry() = device.value.pumpTelemetry()
                override suspend fun stopLiveSession() {
                    stops++
                    if (stopFailures-- > 0) error("stop_failed")
                    device.update {
                        it.copy(statusTime = Clock.System.now(), brewStatus = DeviceState.BrewStatus.Idle)
                    }
                }
                override suspend fun openLiveSession(initial: PhaseControl): LiveBrewSession {
                    device.update {
                        it.copy(
                            statusTime = Clock.System.now(),
                            brewStatus = DeviceState.BrewStatus.FreeVariable,
                            telemetryTime = if (telemetryDelayMillis == 0L) Clock.System.now() else null
                        )
                    }
                    if (failStart) error("start_acknowledgement_lost")
                    scope.launch {
                        delay(telemetryDelayMillis)
                        firstTelemetryVolume?.let { volume ->
                            device.update { it.copy(volume = volume) }
                        }
                        while (device.value.brewStatus != DeviceState.BrewStatus.Idle) {
                            delay(50)
                            device.update { it.copy(telemetryTime = Clock.System.now()) }
                        }
                    }
                    return object : LiveBrewSession {
                        override val requiresContinuousUpdates = continuous
                        override suspend fun applyTarget(target: PhaseControl): PhaseControl {
                            if (failWrite) error("write_failed")
                            delay(10)
                            writes.update { it + target }
                            return if (continuous) PhaseControl.Pressure(bar = writes.value.size.toFloat()) else target
                        }
                        override suspend fun stop() {
                            stopLiveSession()
                        }
                    }
                }
            }
        }
        val coordinator = ProfileExecutionCoordinator(
            object : DeviceControllerProvider {
                override fun observeController(deviceId: Long) = flowOf(getController(deviceId))
                override val currentDeviceId = MutableStateFlow<Long?>(1L)
                override fun getController(deviceId: Long) = controller
                override suspend fun disconnectCurrent() = Unit
            },
            scope,
            recorder,
        )
        val profile = BrewProfile(
            userId = 1,
            name = "App",
            description = "",
            program = BrewProgram.Phases(
                listOf(
                    BrewPhase(
                        "phase",
                        control = PhaseControl.Pressure(6.24f),
                        maximumDurationMillis = 300,
                        exitConditions = listOf(ExitCondition(BrewMetric.PumpedVolume, ThresholdComparison.Above, 100f))
                    )
                )
            )
        )
    }

    @Test fun completionSendsQuantizedTargetAndStopsExactlyOnce() = runBlocking {
        val fixture = Fixture()
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertEquals(listOf(PhaseControl.Pressure(6.2f)), fixture.writes.value)
            assertEquals(1, fixture.stops)
            assertFalse(fixture.coordinator.state.value.stopPending)
            assertEquals(1, fixture.coordinator.state.value.trace?.transitions?.size)
            withTimeout(4000) { fixture.saved.first { it.isNotEmpty() } }
            assertEquals("App", fixture.saved.value.single().profileName)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun feedbackSessionReceivesConstantTargetsAndRecordsActualCommands() = runBlocking {
        val fixture = Fixture(continuous = true)
        val program = fixture.profile.program as BrewProgram.Phases
        val profile = fixture.profile.copy(
            program = BrewProgram.Phases(program.phases.map { it.copy(maximumDurationMillis = 900) }),
        )
        try {
            fixture.coordinator.start(1, profile)
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertTrue(fixture.writes.value.size >= 2)
            assertTrue(fixture.writes.value.all { it == PhaseControl.Pressure(6.2f) })
            assertEquals(PhaseControl.Pressure(1f), fixture.coordinator.state.value.trace?.targets?.first()?.target)
            assertEquals(1, fixture.stops)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test fun backgroundCancelsCommandsAndStops() = runBlocking {
        val fixture = Fixture()
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            fixture.coordinator.setForeground(false)
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertEquals(1, fixture.stops)
            assertEquals(1, fixture.writes.value.size)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test fun failedWriteStillStops() = runBlocking {
        val fixture = Fixture()
        fixture.failWrite = true
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertEquals(1, fixture.stops)
            assertEquals("write_failed", fixture.coordinator.state.value.trace?.endReason)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun initialPressureIsSentBeforeTelemetryConfirmsStart() = runBlocking {
        val fixture = Fixture()
        fixture.telemetryDelayMillis = 1000L
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(500) { fixture.writes.first { it.isNotEmpty() } }
            assertEquals(PhaseControl.Pressure(6.2f), fixture.writes.value.first())
            assertEquals(null, fixture.device.value.telemetryTime)
            fixture.coordinator.stop(1)
            assertEquals(1, fixture.stops)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun initialRampDoesNotJumpStraightToFinalPressure() = runBlocking {
        val fixture = Fixture()
        fixture.telemetryDelayMillis = 1000L
        val program = fixture.profile.program as BrewProgram.Phases
        val profile = fixture.profile.copy(
            program = BrewProgram.Phases(
                program.phases.map {
                    it.copy(
                        maximumDurationMillis = 5000,
                        ramp = PhaseRamp(style = RampStyle.Linear, durationMillis = 2000),
                    )
                },
            ),
        )
        try {
            fixture.coordinator.start(1, profile)
            withTimeout(500) { fixture.writes.first { it.isNotEmpty() } }
            assertEquals(PhaseControl.Pressure(0f), fixture.writes.value.first())
            fixture.coordinator.stop(1)
            assertEquals(1, fixture.stops)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun partialStartStillStopsWithoutALiveSession() = runBlocking {
        val fixture = Fixture()
        fixture.failStart = true
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertEquals(1, fixture.stops)
            assertFalse(fixture.coordinator.state.value.stopPending)
            assertEquals(DeviceState.BrewStatus.Idle, fixture.device.value.brewStatus)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun failedStopIsRetriedWithoutSendingMoreTargets() = runBlocking {
        val fixture = Fixture()
        fixture.stopFailures = 2
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.coordinator.state.first { it.stopPending } }
            val targets = fixture.writes.value
            withTimeout(4000) { fixture.coordinator.state.first { !it.active && !it.stopPending } }
            assertEquals(3, fixture.stops)
            assertEquals(targets, fixture.writes.value)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test
    fun reconnectWithRunningPumpAutomaticallyStops() = runBlocking {
        val fixture = Fixture()
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            fixture.device.update { it.copy(connectionStatus = DeviceState.ConnectionStatus.Disconnected) }
            withTimeout(4000) { fixture.coordinator.state.first { it.stopPending } }
            val targets = fixture.writes.value
            fixture.device.update { it.copy(connectionStatus = DeviceState.ConnectionStatus.Connected) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.stopPending } }
            assertEquals(1, fixture.stops)
            assertEquals(targets, fixture.writes.value)
            assertEquals(DeviceState.BrewStatus.Idle, fixture.device.value.brewStatus)
        } finally {
            fixture.scope.cancel()
        }
    }

    @Test fun disconnectKeepsStopPendingAndReconnectNeverResumes() = runBlocking {
        val fixture = Fixture()
        try {
            fixture.coordinator.start(1, fixture.profile)
            withTimeout(4000) { fixture.writes.first { it.isNotEmpty() } }
            fixture.device.update { it.copy(connectionStatus = DeviceState.ConnectionStatus.Disconnected) }
            withTimeout(4000) { fixture.coordinator.state.first { !it.active } }
            assertTrue(fixture.coordinator.state.value.stopPending)
            assertEquals(0, fixture.stops)
            fixture.device.update {
                it.copy(
                    connectionStatus = DeviceState.ConnectionStatus.Connected,
                    statusTime = Clock.System.now(),
                    brewStatus = DeviceState.BrewStatus.Idle
                )
            }
            withTimeout(4000) { fixture.coordinator.state.first { !it.stopPending } }
            assertFalse(fixture.coordinator.state.value.active)
            assertEquals(1, fixture.writes.value.size)
        } finally {
            fixture.scope.cancel()
        }
    }
}
