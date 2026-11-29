package app.geeflow.presentation.feature.device.dashboard.profileeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.MeasurementScope
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.PressureLocation
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.device.model.NativeProfilingCapabilities
import app.geeflow.data.device.model.ProfilingCapabilities
import app.geeflow.data.device.model.TargetRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StepEditorControlCompatibilityTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `when a ramp would make mixed controls experimental then it is rejected`() = runTest {
        val editor = editor(otherSteps = listOf(step(2, StepType.Flow)))

        editor.handleEvent(StepEditorEvent.RampChanged(RampStyle.Linear))
        val effect = editor.events.first()

        assertEquals(RampStyle.Instant, editor.viewState.value.rampStyle)
        assertNotNull(editor.viewState.value.toStep())
        assertEquals(StepEditorEffect.ExplainControlLock(StepType.Flow), effect)
    }

    @Test
    fun `when native steps mix controls then they can still be saved`() {
        val editor = editor(otherSteps = listOf(step(2, StepType.Flow)))

        val result = editor.viewState.value.toStep()

        assertNotNull(result)
        assertNull(editor.viewState.value.lockedControlType)
    }

    @Test
    fun `when a draft becomes experimental then the other native steps lock its control`() {
        val editor = editor(otherSteps = listOf(step(2, StepType.Pressure)))

        editor.handleEvent(StepEditorEvent.ConditionAdded)
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        val result = editor.viewState.value.toStep()

        assertEquals(StepType.Pressure, editor.viewState.value.lockedControlType)
        assertTrue(editor.viewState.value.isExperimental)
        assertEquals(StepType.Pressure, result?.type)
    }

    @Test
    fun `when a condition change would make mixed controls experimental then it is rejected`() {
        val editor = editor(
            otherSteps = listOf(step(2, StepType.Flow)),
            nativeExitMetrics = setOf(BrewMetric.PhaseTime, BrewMetric.PumpedVolume),
        )
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        val condition = editor.viewState.value.conditions.last()

        editor.handleEvent(StepEditorEvent.ConditionChanged(condition.copy(scope = MeasurementScope.Step)))

        assertEquals(condition, editor.viewState.value.conditions.last())
        assertNotNull(editor.viewState.value.toStep())
    }

    @Test
    fun `when editing the only experimental step then its saved version does not lock the draft`() {
        val source = step(1, StepType.Pressure).copy(
            ramp = PhaseRamp(style = RampStyle.Linear, durationMillis = 2000),
            experimental = true,
        )
        val editor = editor(source = source, otherSteps = listOf(source))

        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        val result = editor.viewState.value.toStep()

        assertNull(editor.viewState.value.lockedControlType)
        assertEquals(StepType.Flow, result?.type)
    }

    @Test
    fun `when live mode switching is supported then mixed experimental controls remain available`() {
        val editor = editor(otherSteps = listOf(step(2, StepType.Flow)), liveModeSwitch = true)

        editor.handleEvent(StepEditorEvent.RampChanged(RampStyle.Linear))
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        val result = editor.viewState.value.toStep()

        assertEquals(RampStyle.Linear, result?.ramp?.style)
        assertEquals(2, result?.exitConditions?.size)
        assertNull(editor.viewState.value.lockedControlType)
    }

    @Test
    fun `when other controls conflict then an experimental wait cannot be saved`() {
        val editor = editor(
            source = step(1, StepType.Wait),
            otherSteps = listOf(step(2, StepType.Flow), step(3, StepType.Pressure)),
        )
        val state = editor.viewState.value
        val invalidDraft = state.copy(conditions = state.conditions + ConditionDraft(1, BrewMetric.PumpedVolume, value = "40"))

        val result = invalidDraft.toStep()

        assertNull(result)
    }

    @Test
    fun `when the experimental feature is removed then native control mixing is available again`() {
        val editor = editor(otherSteps = listOf(step(2, StepType.Pressure)))

        editor.handleEvent(StepEditorEvent.ConditionAdded)
        editor.handleEvent(StepEditorEvent.ConditionRemoved(editor.viewState.value.conditions.last().id))
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        val result = editor.viewState.value.toStep()

        assertNull(editor.viewState.value.lockedControlType)
        assertEquals(StepType.Flow, result?.type)
    }

    private fun step(id: Long, type: StepType) = ProfileEditorViewState.Step(id, type, timeSec = 10, value = 4f)

    private fun editor(
        source: ProfileEditorViewState.Step = step(1, StepType.Pressure),
        otherSteps: List<ProfileEditorViewState.Step>,
        liveModeSwitch: Boolean = false,
        nativeExitMetrics: Set<BrewMetric> = setOf(BrewMetric.PhaseTime),
    ) = StepEditorViewModel(
        step = source,
        capabilities = ProfilingCapabilities(
            native = NativeProfilingCapabilities(
                pressureLocations = setOf(PressureLocation.Pump),
                flow = true,
                pause = true,
                exitMetrics = nativeExitMetrics,
            ),
            livePressure = mapOf(PressureLocation.Pump to TargetRange(0f, 12f, 0.1f)),
            liveFlow = TargetRange(0f, 12f, 0.1f),
            livePause = true,
            liveModeSwitch = liveModeSwitch,
            telemetry = setOf(BrewMetric.PumpedVolume),
        ),
        pressureRange = 0f..12f,
        flowRange = 0f..12f,
        profileSteps = otherSteps,
    )
}
