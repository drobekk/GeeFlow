package app.geeflow.data.brew.model

import kotlinx.serialization.Serializable

/** Personal information about a profile; these values never control the brew program. */
@Serializable
data class CoffeeMetadata(
    val coffeeName: String = "",
    val roaster: String = "",
    val doseGrams: Double? = null,
    val targetYieldGrams: Double? = null,
    val targetTimeSeconds: Double? = null,
    val grinderSetting: String = "",
    val grinderModel: String = "",
    val rating: Double = 0.0,
    val notes: String = "",
    val roastLevel: RoastLevel? = null,
) {
    fun validate() {
        listOf(doseGrams, targetYieldGrams, targetTimeSeconds).forEach { value ->
            require(value == null || (value.isFinite() && value > 0)) { "Invalid coffee quantity" }
        }
        require(rating.isFinite() && rating in 0.0..MAX_COFFEE_RATING.toDouble()) { "Invalid coffee rating" }
    }
    fun withGrinderSettings(previous: SingleDoseSettings, updated: SingleDoseSettings): CoffeeMetadata =
        if (updated.enabled && (!previous.enabled || previous.grindingSize != updated.grindingSize)) {
            copy(grinderSetting = "${updated.grindingSize} µm")
        } else {
            this
        }

}

@Serializable
enum class RoastLevel {
    UltraLight,
    Light,
    MediumLight,
    Medium,
    MediumDark,
    Dark,
}

const val MAX_COFFEE_RATING = 5
