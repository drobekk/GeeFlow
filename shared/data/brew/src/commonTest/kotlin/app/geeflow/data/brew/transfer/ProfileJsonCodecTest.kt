package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.BrewPhase
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.Condition
import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.PhaseControl
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.RoastLevel
import app.geeflow.data.brew.model.SingleDoseSettings
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.domain.exception.NewerProfileVersionException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ProfileJsonCodecTest {
    @Test
    fun `when sharing a complete recipe then only local properties are reset`() {
        val phase = BrewPhase(
            id = "first",
            control = PhaseControl.Pressure(9f),
            maximumDurationMillis = 30000,
            ramp = PhaseRamp(RampStyle.Linear, 500),
            exitConditions = listOf(ExitCondition(BrewMetric.CupWeight, ThresholdComparison.Above, 35f)),
            conditionOperator = ConditionOperator.And,
        )
        val profile = BrewProfile(
            id = 21,
            userId = 3,
            name = "Espresso",
            description = "18 in 36 out",
            finishCondition = Condition.Volume(45f),
            singleDoseSettings = SingleDoseSettings(true, 202, 800),
            program = BrewProgram.Phases(listOf(phase, phase.copy(id = "last", control = PhaseControl.Flow(2f)))),
            coffee = CoffeeMetadata("Geisha", "Ada", 18.0, 36.0, 30.0, "4.2", "Mini", 4.5, "Żółć", RoastLevel.UltraLight),
            position = 9,
            autoLinkOpen = true,
        )

        val json = ProfileJsonCodec.encode(profile)
        val copy = ProfileJsonCodec.decode(json, 7)

        assertEquals(profile.copy(id = BrewProfile.NEW_ID, userId = 7, position = 0, autoLinkOpen = false), copy)
        assertFalse(listOf("userId", "position", "autoLinkOpen").any { it in json })
    }

    @Test
    fun `when reading version one files then both program variants round trip`() {
        val phases = ProfileJsonCodec.decode(file(PHASES), 7)
        val recording = ProfileJsonCodec.decode(file(RECORDING), 7)

        val restoredPhases = ProfileJsonCodec.decode(ProfileJsonCodec.encode(phases), 7)
        val restoredRecording = ProfileJsonCodec.decode(ProfileJsonCodec.encode(recording), 7)

        assertEquals(phases, restoredPhases)
        assertEquals(recording, restoredRecording)
        assertEquals("a", (phases.program as BrewProgram.Phases).phases.single().id)
        assertEquals(2.5f, (recording.program as BrewProgram.Recording).recording.samples.single().data.flowRate)
    }

    @Test
    fun `when the file or program is newer then unknown fields do not hide the update message`() {
        val futureFile = """{"version":2,"unknown":true}"""
        val futureProgram = file("""{"version":2,"type":"future"}""")

        assertFailsWith<NewerProfileVersionException> { ProfileJsonCodec.decode(futureFile, 7) }
        assertFailsWith<NewerProfileVersionException> { ProfileJsonCodec.decode(futureProgram, 7) }
    }

    @Test
    fun `when a file is malformed or unsafe then decoding fails`() {
        val valid = file(PHASES)
        val invalid = listOf(
            "{}",
            "[$valid]",
            valid.replace("Shot", " "),
            file(PHASES.replace("\"version\":1,", "")),
            valid.replace("phases", "unknown"),
            valid.replace("30000", "-1"),
            valid.replace("\"coffee\":{}", "\"coffee\":{\"rating\":6}"),
            valid.replace("\"singleDoseSettings\":{}", "\"singleDoseSettings\":{\"grindingSize\":601}"),
            file(RECORDING.replace("Millis\":0", "Millis\":99999999999")),
        )

        invalid.forEach { assertFailsWith<IllegalArgumentException> { ProfileJsonCodec.decode(it, 7) } }
    }

    private fun file(program: String) = """
        {"version":1,"profile":{"name":"Shot","description":"","program":$program,
        "finishCondition":null,"singleDoseSettings":{},"coffee":{}}}
    """.trimIndent()
}

private const val PHASES = """
    {"type":"phases","version":1,"phases":[
    {"id":"a","control":{"type":"pressure","bar":9.0},"maximumDurationMillis":30000}]}
"""

private const val RECORDING = """
    {"type":"recording","version":1,"recording":{"controlMode":"Flow","samples":[
    {"elapsedMillis":0,"data":{"pressure":3.0,"weight":0.0,"volume":0.0,"flowRate":2.5,"weightRate":0.0}}]}}
"""
