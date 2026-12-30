package app.geeflow.presentation.feature.user.settings.brewing

import app.geeflow.data.user.model.TemperatureUnit

data class BrewingPreferencesViewState(
    val transferring: Boolean = false,
    val autoConnect: Boolean = false,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val dialog: Dialog? = null,
) {
    sealed interface Dialog {
        data object TemperatureUnit : Dialog

        sealed interface Confirm : Dialog {
            data class Restore(val userId: Long) : Confirm
            data class Delete(val userId: Long) : Confirm
        }
    }
}
