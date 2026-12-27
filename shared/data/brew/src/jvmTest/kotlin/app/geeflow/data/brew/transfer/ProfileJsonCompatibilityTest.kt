package app.geeflow.data.brew.transfer

import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.RoastLevel
import app.geeflow.data.brew.model.SingleDoseSettings
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ProfileJsonCompatibilityTest {
    @Test
    fun `when importing v1 phases then the recipe and coffee details are preserved`() {
        val file = fixture("phases")

        val profile = ProfileJsonCodec.decode(file, userId = 7)

        val program = assertIs<BrewProgram.Phases>(profile.program)
        assertEquals(listOf("first", "pause", "last"), program.phases.map { it.id })
        assertEquals(RoastLevel.UltraLight, profile.coffee.roastLevel)
        assertEquals(4.5, profile.coffee.rating)
        assertEquals(SingleDoseSettings(true, 202, 800), profile.singleDoseSettings)
    }

    @Test
    fun `when importing a v1 recording then original sample times and default settings are preserved`() {
        val file = fixture("recording")

        val profile = ProfileJsonCodec.decode(file, userId = 7)

        val program = assertIs<BrewProgram.Recording>(profile.program)
        assertEquals(listOf(0L, 735L), program.recording.samples.map { it.elapsedMillis })
        assertEquals(CoffeeMetadata(), profile.coffee)
        assertEquals(SingleDoseSettings(), profile.singleDoseSettings)
    }

    @Test
    fun `when exporting v1 profiles then the JSON matches the published structure`() {
        for (name in listOf("phases", "recording")) {
            val file = fixture(name)
            val profile = ProfileJsonCodec.decode(file, userId = 7)

            val exported = ProfileJsonCodec.encode(profile)

            assertEquals(Json.parseToJsonElement(file), Json.parseToJsonElement(exported), name)
        }
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/profiles/v1/$name.json")).readText()
}
