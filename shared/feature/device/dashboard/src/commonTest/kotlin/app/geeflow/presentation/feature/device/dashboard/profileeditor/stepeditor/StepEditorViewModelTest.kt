package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.MeasurementScope
import app.geeflow.data.brew.model.PressureLocation
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.data.device.model.NativeProfilingCapabilities
import app.geeflow.data.device.model.ProfilingCapabilities
import app.geeflow.data.device.model.TargetRange
import app.geeflow.presentation.feature.device.dashboard.EditStep
import app.geeflow.presentation.feature.device.dashboard.ProfileEditor
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ConditionMeasure
import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import app.geeflow.presentation.feature.device.dashboard.profileeditor.toPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StepEditorViewModelTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `when editing an existing or new step then numbering follows profile order`() {
        val first = Step(id = 9, type = StepType.Pressure, timeSec = 10, value = 9f)
        val second = first.copy(id = 4)
        val context = StepEditorContext(first, ProfilingCapabilities(), 0f..12f, 0f..8f, listOf(first, second))

        val existing = StepEditorFixture(context.copy(step = second.copy(phaseName = "Edited")))
        val added = StepEditorFixture(context.copy(step = first.copy(id = 12)))

        assertEquals(2, existing.state.stepNumber)
        assertEquals(3, added.state.stepNumber)
    }

    @Test
    fun `condition operator toggles and survives saving the step`() = runTest {
        val editor = editor()
        assertEquals(ConditionOperator.Or, editor.state.conditionOperator)
        editor.handleEvent(StepEditorEvent.ConditionOperatorToggled)
        val step = editor.saveStep()
        assertEquals(ConditionOperator.And, step.toPhase().conditionOperator)
        val reopened = StepEditorFixture(StepEditorContext(step, ProfilingCapabilities(), 0f..12f, 0f..8f)).state
        assertEquals(ConditionOperator.And, reopened.conditionOperator)
        editor.handleEvent(StepEditorEvent.ConditionOperatorToggled)
        assertEquals(ConditionOperator.Or, editor.state.conditionOperator)
    }

    @Test
    fun `volume and weight in this step remain available after saving and reopening`() = runTest {
        val capabilities = ProfilingCapabilities(
            native = NativeProfilingCapabilities(exitMetrics = setOf(BrewMetric.PhaseTime)),
            telemetry = setOf(BrewMetric.PumpedVolume, BrewMetric.CupWeight),
        )
        val editor = editor(capabilities)
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        val available = editor.state.conditions.single().availableMeasures
        assertTrue(ConditionMeasure(BrewMetric.PumpedVolume, MeasurementScope.Step) in available)
        assertTrue(ConditionMeasure(BrewMetric.CupWeight, MeasurementScope.Step) in available)
        val draft = editor.state.conditions.last()
        val measure = ConditionMeasure(draft.measure.metric, MeasurementScope.Step)
        editor.handleEvent(StepEditorEvent.ConditionMeasureSelected(draft.id, measure))
        val step = editor.saveStep()
        assertEquals(MeasurementScope.Step, step.exitConditions.last().scope)
        val reopened = StepEditorFixture(StepEditorContext(step, capabilities, 0f..12f, 0f..8f)).state
        assertEquals(MeasurementScope.Step, reopened.conditions.last().measure.scope)
        assertTrue(reopened.isExperimental)
    }

    @Test
    fun `when the time limit is shorter than the ramp then saving is blocked until the ramp fits`() = runTest {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.RampChanged(RampStyle.Linear))
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Condition(editor.state.timeLimit.id)))
        editor.handleEvent(StepEditorEvent.InputConfirmed(1.5f))

        val canSaveBeforeCorrection = editor.state.canSave
        editor.handleEvent(StepEditorEvent.Save)
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.RampDuration))
        editor.handleEvent(StepEditorEvent.InputConfirmed(1.25f))
        val saved = editor.saveStep()

        assertFalse(canSaveBeforeCorrection)
        assertEquals(1250L, saved.ramp.durationMillis)
        assertEquals(1.5f, saved.exitConditions.single().threshold)
        assertEquals(2, saved.timeSec)
    }

    @Test
    fun `when rename replaces numeric input then a stale confirmation cannot change the target`() {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Target))

        editor.handleEvent(StepEditorEvent.RenameClicked)
        editor.handleEvent(StepEditorEvent.InputConfirmed(5f))
        val state = editor.state

        assertEquals(StepEditorDialog.Rename, state.dialog)
        assertEquals(9f, state.target)
    }

    @Test
    fun `when a condition threshold is fractional then saving preserves its value`() = runTest {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        val condition = editor.state.conditions.single()

        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Condition(condition.id)))
        editor.handleEvent(StepEditorEvent.InputConfirmed(35.5f))
        val saved = editor.saveStep()

        assertEquals(35.5f, saved.exitConditions.last().threshold)
        assertEquals(null, editor.state.dialog)
    }

    @Test
    fun `when the time condition uses step scope then reopening preserves the scope and experimental flag`() = runTest {
        val time = ExitCondition(BrewMetric.PhaseTime, ThresholdComparison.Above, 7.5f, MeasurementScope.Step)
        val step = Step(1, StepType.Pressure, timeSec = 8, value = 9f, exitConditions = listOf(time))
        val capabilities = ProfilingCapabilities(
            native = NativeProfilingCapabilities(exitMetrics = setOf(BrewMetric.PhaseTime)),
        )
        val editor = StepEditorFixture(StepEditorContext(step, capabilities, 0f..12f, 0f..8f))

        val state = editor.state
        val saved = editor.saveStep()

        assertTrue(state.isExperimental)
        assertEquals(MeasurementScope.Step, state.timeLimit.measure.scope)
        assertEquals(time, saved.exitConditions.single())
    }

    private fun editor(
        capabilities: ProfilingCapabilities = ProfilingCapabilities(
            native = NativeProfilingCapabilities(
                pressureLocations = setOf(PressureLocation.Pump),
                flow = true,
                exitMetrics = setOf(BrewMetric.PhaseTime),
            ),
            livePressure = mapOf(PressureLocation.Pump to TargetRange(0f, 12f, 0.1f)),
            liveFlow = TargetRange(0f, 8f, 0.1f),
            telemetry = setOf(BrewMetric.PumpedVolume),
        ),
    ) = StepEditorFixture(
        StepEditorContext(
            step = Step(id = 1, type = StepType.Pressure, timeSec = 10, value = 9f),
            capabilities = capabilities,
            pressureRange = 0f..12f,
            flowRange = 0f..8f,
        ),
    )

    @Test
    fun unsupportedOptionsCannotBeSelected() {
        val editor = editor(capabilities = ProfilingCapabilities())
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        editor.handleEvent(StepEditorEvent.RampChanged(RampStyle.Linear))
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        assertEquals(StepType.Pressure, editor.state.type)
        assertEquals(RampStyle.Instant, editor.state.ramp.style)
        assertTrue(editor.state.conditions.isEmpty())
    }

    @Test
    fun addingConditionUsesAnAvailableSensor() {
        val editor = editor(capabilities = ProfilingCapabilities(telemetry = setOf(BrewMetric.CupWeight)))
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        assertEquals(BrewMetric.CupWeight, editor.state.conditions.last().measure.metric)
        assertEquals("36", editor.state.conditions.last().value)
    }

    @Test fun timeConditionCannotBeRemovedOrChangedToAnotherMetric() = runTest {
        val editor = editor()
        val time = editor.state.timeLimit
        editor.handleEvent(StepEditorEvent.ConditionRemoved(time.id))
        assertEquals(time, editor.state.timeLimit)
        editor.handleEvent(StepEditorEvent.ConditionMeasureSelected(time.id, ConditionMeasure(BrewMetric.CupWeight)))
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Condition(time.id)))
        editor.handleEvent(StepEditorEvent.InputConfirmed(20f))
        assertEquals(BrewMetric.PhaseTime, editor.state.timeLimit.measure.metric)
        assertEquals(20, editor.saveStep().timeSec)
    }

    @Test fun renameOnlyChangesNameWhenConfirmed() = runTest {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.RenameClicked)
        editor.handleEvent(StepEditorEvent.DialogDismissed)
        assertEquals("", editor.state.name)
        editor.handleEvent(StepEditorEvent.NameChanged(" Bloom "))
        assertEquals("Bloom", editor.saveStep().phaseName)
    }

    @Test fun numericDialogValidatesAndCanBeCancelled() = runTest {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Target))
        editor.handleEvent(StepEditorEvent.InputConfirmed(20f))
        assertEquals(9f, editor.saveStep().value)
        editor.handleEvent(StepEditorEvent.DialogDismissed)
        assertEquals(null, editor.state.dialog)
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Target))
        editor.handleEvent(StepEditorEvent.InputConfirmed(5.5f))
        assertEquals(5.5f, editor.saveStep().value)
        assertEquals(null, editor.state.dialog)
    }

    @Test fun switchingControlKeepsIndependentTargets() = runTest {
        val editor = editor()
        editor.handleEvent(StepEditorEvent.TargetChanged(6.5f))
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        editor.handleEvent(StepEditorEvent.TargetChanged(3f))
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Pressure))
        assertEquals(6.5f, editor.saveStep().value)
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        assertEquals(3f, editor.saveStep().value)
    }

    @Test fun removingConditionPreservesRemainingIdentity() {
        val editor = editor()
        assertEquals(BrewMetric.PhaseTime, editor.state.timeLimit.measure.metric)
        repeat(2) { editor.handleEvent(StepEditorEvent.ConditionAdded) }
        val last = editor.state.conditions.last()
        editor.handleEvent(StepEditorEvent.ConditionRemoved(1))
        assertEquals(listOf(last.id), editor.state.conditions.map { it.id })
        assertEquals(last, editor.state.conditions.last())
    }

    @Test
    fun `experimental flow step locks new steps to flow while wait remains available`() {
        val existing = Step(
            id = 1,
            type = StepType.Flow,
            timeSec = 10,
            value = 4f,
            experimental = true,
        )
        val editor = StepEditorFixture(
            StepEditorContext(
                step = Step(id = 2, type = StepType.Flow, timeSec = 10, value = 4f),
                capabilities = ProfilingCapabilities(
                    native = NativeProfilingCapabilities(
                        pressureLocations = setOf(PressureLocation.Pump),
                        flow = true,
                        pause = true,
                        exitMetrics = setOf(BrewMetric.PhaseTime),
                    ),
                ),
                pressureRange = 0f..12f,
                flowRange = 0f..8f,
                steps = listOf(existing),
            ),
        )

        assertTrue(StepType.Pressure in editor.state.availableControls)
        assertTrue(StepType.Wait in editor.state.availableControls)
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Pressure))
        assertEquals(StepType.Flow, editor.state.type)
    }

    @Test
    fun `first step can switch to flow before an experimental step exists`() {
        val editor = editor()

        editor.handleEvent(StepEditorEvent.ConditionAdded)
        editor.handleEvent(StepEditorEvent.TypeChanged(StepType.Flow))
        assertEquals(StepType.Flow, editor.state.type)
    }

    @Test
    fun `when a condition would make mixed controls experimental then it is rejected`() {
        val existing = Step(id = 1, type = StepType.Pressure, timeSec = 10, value = 9f)
        val editor = StepEditorFixture(
            StepEditorContext(
                step = Step(id = 2, type = StepType.Flow, timeSec = 10, value = 4f),
                capabilities = ProfilingCapabilities(
                    native = NativeProfilingCapabilities(
                        pressureLocations = setOf(PressureLocation.Pump),
                        flow = true,
                        exitMetrics = setOf(BrewMetric.PhaseTime),
                    ),
                    livePressure = mapOf(PressureLocation.Pump to TargetRange(0f, 12f, .1f)),
                    liveFlow = TargetRange(0f, 8f, .1f),
                    telemetry = setOf(BrewMetric.PumpedVolume),
                ),
                pressureRange = 0f..12f,
                flowRange = 0f..8f,
                steps = listOf(existing),
            ),
        )

        editor.handleEvent(StepEditorEvent.ConditionAdded)

        assertTrue(editor.state.conditions.isEmpty())
        assertTrue(editor.state.canSave)
        assertEquals(StepType.Flow, editor.state.type)
    }

    @Test
    fun `when time limit changes then ramp input uses the new limit`() {
        val editor = editor()
        val time = editor.state.timeLimit
        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.Condition(time.id)))
        editor.handleEvent(StepEditorEvent.InputConfirmed(7f))

        editor.handleEvent(StepEditorEvent.InputClicked(StepInput.RampDuration))
        val input = editor.state.dialog as? StepEditorDialog.Input

        assertEquals(0.1f..7f, input?.range)
    }

    @Test
    fun `when pressure comparison is toggled then the saved condition matches the view`() = runTest {
        val editor = editor(ProfilingCapabilities(telemetry = setOf(BrewMetric.PumpPressure)))
        editor.handleEvent(StepEditorEvent.ConditionAdded)
        val condition = editor.state.conditions.single()

        editor.handleEvent(StepEditorEvent.ComparisonToggled(condition.id))
        val saved = editor.saveStep()

        assertEquals(ThresholdComparison.Below, editor.state.conditions.single().comparison)
        assertEquals(ThresholdComparison.Below, saved.exitConditions.last().comparison)
    }
}

internal class StepEditorFixture(context: StepEditorContext) {
    private val saved = mutableListOf<Step>()
    private val session = object : StepEditorSession {
        override suspend fun createStepEditorContext(id: Long?) = context

        override fun saveStep(step: Step) {
            saved += step
        }
    }
    private val editor = StepEditorViewModel(session, EditStep(ProfileEditor(1), context.step.id))
    val state get() = requireNotNull(editor.viewState.value)
    val events = editor.events

    fun handleEvent(event: StepEditorEvent) = editor.handleEvent(event)

    fun saveStep(): Step {
        handleEvent(StepEditorEvent.Save)
        return saved.single().also { saved.clear() }
    }
}
