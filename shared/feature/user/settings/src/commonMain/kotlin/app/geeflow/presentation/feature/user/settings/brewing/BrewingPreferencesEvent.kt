package app.geeflow.presentation.feature.user.settings.brewing

import app.geeflow.data.user.model.TemperatureUnit

sealed interface BrewingPreferencesEvent {
    data object BackClicked : BrewingPreferencesEvent
    data class AutoConnectChanged(val enabled: Boolean) : BrewingPreferencesEvent
    data object TemperatureUnitClicked : BrewingPreferencesEvent
    data class TemperatureUnitChanged(val unit: TemperatureUnit) : BrewingPreferencesEvent
    data object RestoreProfilesClicked : BrewingPreferencesEvent
    data object DeleteProfilesClicked : BrewingPreferencesEvent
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
