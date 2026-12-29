package app.geeflow.presentation.feature.user.settings.brewing

import app.geeflow.data.user.model.TemperatureUnit
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesViewState.Dialog

sealed interface BrewingPreferencesEvent {
    data object BackClicked : BrewingPreferencesEvent
    data class AutoConnectChanged(val enabled: Boolean) : BrewingPreferencesEvent
    data object TemperatureUnitClicked : BrewingPreferencesEvent
    data class TemperatureUnitChanged(val unit: TemperatureUnit) : BrewingPreferencesEvent
    data object ResetProfilesClicked : BrewingPreferencesEvent
    data object AddProfilesClicked : BrewingPreferencesEvent
    data class RequestConfirmation(val action: Dialog.Confirm) : BrewingPreferencesEvent
    data object ConfirmProfileAction : BrewingPreferencesEvent
    data object ExportProfilesClicked : BrewingPreferencesEvent
    data object ImportProfilesClicked : BrewingPreferencesEvent
    data object WebDavClicked : BrewingPreferencesEvent
    data object DialogDismissed : BrewingPreferencesEvent
}

internal sealed interface BrewingPreferencesEffect {
    data object ExportProfiles : BrewingPreferencesEffect
    data object ImportProfiles : BrewingPreferencesEffect
    data class Message(val text: String) : BrewingPreferencesEffect
}
