package app.geeflow.presentation.feature.device.dashboard

import app.geeflow.data.device.model.CleaningType
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class QuickMaintenanceKeyTest {
    @Test
    fun `when maintenance navigation is restored then its instance identity is preserved`() {
        val original = QuickMaintenance(deviceId = 42, type = CleaningType.Deep)

        val encoded = Json.encodeToString(QuickMaintenance.serializer(), original)
        val restored = Json.decodeFromString(QuickMaintenance.serializer(), encoded)

        assertEquals(original, restored)
    }
}
