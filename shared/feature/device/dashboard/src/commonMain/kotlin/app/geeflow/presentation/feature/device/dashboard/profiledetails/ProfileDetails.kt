package app.geeflow.presentation.feature.device.dashboard.profiledetails

import app.geeflow.data.brew.model.CoffeeMetadata
import kotlin.math.floor

internal data class ProfileDetails(
    val name: String,
    val description: String,
    val coffee: CoffeeMetadata,
)

internal fun String.coffeeQuantity(): Double? = trim().replace(',', '.').toDoubleOrNull()
    ?.takeIf { it.isFinite() && it > 0 }

internal fun Double?.coffeeQuantityText(): String = this?.toString()?.removeSuffix(".0").orEmpty()

internal fun CoffeeMetadata.brewRatioText(): String? {
    val dose = doseGrams?.takeIf { it > 0.0 } ?: return null
    val target = targetYieldGrams?.takeIf { it > 0.0 } ?: return null
    val scaled = target / dose * RatioScale
    if (!scaled.isFinite()) return null
    val rounded = floor(scaled + 0.5) / RatioScale
    return if (rounded == 0.0) "1:<0.01" else "1:${rounded.coffeeQuantityText()}"
}

private const val RatioScale = 100.0
