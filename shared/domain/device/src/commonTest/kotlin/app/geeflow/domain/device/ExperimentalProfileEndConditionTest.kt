package app.geeflow.domain.device

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.BrewPhase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.MeasurementScope
import app.geeflow.data.brew.model.PhaseControl
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.data.device.model.BrewTelemetry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExperimentalProfileEndConditionTest {
    @Test
    fun `when preparing a profile then previous shot weight cannot end the brew or skip its first phase`() {
        val first = phase(PhaseControl.Pressure(3f)).copy(
            exitConditions = listOf(ExitCondition(BrewMetric.CupWeight, ThresholdComparison.Above, 1f)),
        )
        val last = phase(PhaseControl.Pressure(6f)).copy(id = "last")
        val engine = engine(Condition.Weight(33f), first, last)

        val prepared = engine.initialTarget(telemetry(weight = 133f))
        val started = engine.tick(1000, telemetry(weight = 0f))
        val advanced = engine.tick(1100, telemetry(weight = 1f))
        val completed = engine.tick(1500, telemetry(weight = 33f))

        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(3f), first.id), prepared)
        assertEquals(prepared, started)
        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(6f), last.id), advanced)
        assertEquals("global_goal", completed.finish)
        assertEquals(listOf(first.id), engine.transitions.map { it.phaseId })
    }

    @Test
    fun `when preparing a profile then step volume baseline comes from fresh telemetry`() {
        val first = phase(PhaseControl.Pressure(3f)).copy(
            exitConditions = listOf(
                ExitCondition(BrewMetric.PumpedVolume, ThresholdComparison.Above, 1f, MeasurementScope.Step),
            ),
        )
        val last = phase(PhaseControl.Pressure(6f)).copy(id = "last")
        val engine = engine(Condition.Volume(33f), first, last)

        val prepared = engine.initialTarget(telemetry(volume = 133f))
        val started = engine.tick(1000, telemetry(volume = 0f))
        val advanced = engine.tick(1100, telemetry(volume = 1f))
        val waiting = engine.tick(1200, telemetry(volume = 2f))

        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(3f), first.id), prepared)
        assertEquals(prepared, started)
        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(6f), last.id), advanced)
        assertEquals(advanced, waiting)
        assertEquals(BrewMetric.PumpedVolume, engine.transitions.single().condition?.metric)
    }

    @Test
    fun `when last phase time passes before global weight then holds pressure until weight is reached`() {
        val phase = phase(PhaseControl.Pressure(6f))
        val engine = engine(Condition.Weight(40f), phase)
        engine.tick(0, telemetry(weight = 0f))

        val waiting = engine.tick(1000, telemetry(weight = 35f))
        val stillWaiting = engine.tick(2000, telemetry(weight = 39f))
        val completed = engine.tick(2500, telemetry(weight = 40f))

        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(6f), phase.id), waiting)
        assertEquals(waiting, stillWaiting)
        assertEquals("global_goal", completed.finish)
    }

    @Test
    fun `when global volume is enabled then holds flow beyond last phase time`() {
        val phase = phase(PhaseControl.Flow(4f))
        val engine = engine(Condition.Volume(40f), phase)
        engine.tick(0, telemetry())

        val waiting = engine.tick(1000, telemetry(volume = 35f))
        val completed = engine.tick(2000, telemetry(volume = 40f))

        assertEquals(ProfileProgramEngine.Output(PhaseControl.Flow(4f), phase.id), waiting)
        assertEquals("global_goal", completed.finish)
    }

    @Test
    fun `when last phase condition matches during ramp then continues ramp toward the global goal`() {
        val phase = phase(PhaseControl.Pressure(6f)).copy(
            ramp = PhaseRamp(RampStyle.Linear, 1000),
            exitConditions = listOf(ExitCondition(BrewMetric.PumpedVolume, ThresholdComparison.Above, 10f)),
        )
        val engine = engine(Condition.Volume(40f), phase)
        engine.tick(0, telemetry())

        val ramping = engine.tick(500, telemetry(volume = 10f))
        val waiting = engine.tick(1500, telemetry(volume = 35f))
        val completed = engine.tick(2000, telemetry(volume = 40f))

        assertEquals(PhaseControl.Pressure(3f), ramping.target)
        assertEquals(PhaseControl.Pressure(6f), waiting.target)
        assertNull(waiting.finish)
        assertEquals("global_goal", completed.finish)
    }

    @Test
    fun `when an intermediate phase ends then advances normally and holds the final phase`() {
        val first = phase(PhaseControl.Pressure(3f))
        val last = phase(PhaseControl.Pressure(6f)).copy(id = "last")
        val engine = engine(Condition.Weight(40f), first, last)
        engine.tick(0, telemetry())

        val next = engine.tick(1000, telemetry(weight = 10f))
        val waiting = engine.tick(2500, telemetry(weight = 35f))
        val transitions = engine.transitions.toList()

        assertEquals(ProfileProgramEngine.Output(PhaseControl.Pressure(6f), last.id), next)
        assertEquals(next, waiting)
        assertEquals(listOf(first.id), transitions.map { it.phaseId })
    }

    @Test
    fun `when global goal is reached in an earlier phase then stops without waiting for phase time`() {
        val first = phase(PhaseControl.Pressure(3f)).copy(minimumDurationMillis = 1000)
        val last = phase(PhaseControl.Pressure(6f)).copy(id = "last")
        val engine = engine(Condition.Weight(40f), first, last)
        engine.tick(0, telemetry())

        val completed = engine.tick(100, telemetry(weight = 40f))

        assertEquals("global_goal", completed.finish)
        assertNull(completed.target)
    }

    @Test
    fun `when global goal is disabled then last phase time still completes the program`() {
        val engine = engine(null, phase(PhaseControl.Pressure(6f)))
        engine.tick(0, telemetry())

        val completed = engine.tick(1000, telemetry())

        assertEquals("program_complete", completed.finish)
    }

    @Test
    fun `when global goal is disabled then matching the final phase condition still stops`() {
        val phase = phase(PhaseControl.Pressure(6f)).copy(
            exitConditions = listOf(ExitCondition(BrewMetric.PumpedVolume, ThresholdComparison.Above, 10f)),
        )
        val engine = engine(null, phase)
        engine.tick(0, telemetry())

        val completed = engine.tick(500, telemetry(volume = 10f))

        assertEquals("program_complete", completed.finish)
    }

    @Test
    fun `when short profile never reaches global goal then stops at the thirty second safety limit`() {
        val engine = engine(Condition.Weight(40f), phase(PhaseControl.Pressure(6f)))
        engine.tick(0, telemetry())

        val waiting = engine.tick(29999, telemetry(weight = 35f))
        val stopped = engine.tick(30000, telemetry(weight = 35f))

        assertNull(waiting.finish)
        assertEquals("program_timeout", stopped.finish)
    }

    @Test
    fun `when profile is longer then safety limit allows twice its maximum duration`() {
        val phase = phase(PhaseControl.Flow(4f)).copy(maximumDurationMillis = 40000)
        val engine = engine(Condition.Volume(200f), phase)
        engine.tick(0, telemetry())

        val waiting = engine.tick(79999, telemetry(volume = 150f))
        val stopped = engine.tick(80000, telemetry(volume = 150f))

        assertEquals(PhaseControl.Flow(4f), waiting.target)
        assertNull(waiting.finish)
        assertEquals("program_timeout", stopped.finish)
    }

    @Test
    fun `when goal is reached at the safety limit then reports successful global completion`() {
        val engine = engine(Condition.Weight(40f), phase(PhaseControl.Pressure(6f)))
        engine.tick(0, telemetry())

        val completed = engine.tick(30000, telemetry(weight = 40f))

        assertEquals("global_goal", completed.finish)
    }

    @Test
    fun `when maximum durations exceed long capacity then timeout calculation does not wrap`() {
        val phase = phase(PhaseControl.Pressure(6f)).copy(maximumDurationMillis = Long.MAX_VALUE)
        val engine = engine(Condition.Weight(40f), phase, phase.copy(id = "last"))
        engine.tick(0, telemetry())

        val running = engine.tick(60000, telemetry(weight = 35f))

        assertNull(running.finish)
        assertEquals(PhaseControl.Pressure(6f), running.target)
    }

    private fun phase(control: PhaseControl) = BrewPhase("phase", control = control, maximumDurationMillis = 1000)

    private fun engine(goal: Condition?, vararg phases: BrewPhase) = ProfileProgramEngine(
        BrewProfile(
            userId = 1,
            name = "Global goal",
            description = "",
            finishCondition = goal,
            program = BrewProgram.Phases(phases.toList()),
        ),
    )

    private fun telemetry(weight: Float = 0f, volume: Float = 0f) = BrewTelemetry(
        mapOf(BrewMetric.CupWeight to weight, BrewMetric.PumpedVolume to volume, BrewMetric.PumpPressure to 0f),
    )
}
