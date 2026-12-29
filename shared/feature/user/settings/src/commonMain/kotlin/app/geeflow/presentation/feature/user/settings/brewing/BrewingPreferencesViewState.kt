package app.geeflow.presentation.feature.user.settings.brewing

import app.geeflow.data.user.model.TemperatureUnit
import app.geeflow.domain.brew.usecase.PreparedProfileImport

data class BrewingPreferencesViewState(
    val transferring: Boolean = false,
    val autoConnect: Boolean = false,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val dialog: Dialog? = null,
) {
    sealed interface Dialog {
        data object TemperatureUnit : Dialog
        data class ResetProfiles(val userId: Long) : Dialog
        data class ImportArchive(val archive: PreparedProfileImport) : Dialog

        sealed interface Confirm : Dialog {
            data class Restore(val userId: Long) : Confirm
            data class Delete(val userId: Long) : Confirm
            data class Replace(val archive: PreparedProfileImport) : Confirm
        }
    }
}
