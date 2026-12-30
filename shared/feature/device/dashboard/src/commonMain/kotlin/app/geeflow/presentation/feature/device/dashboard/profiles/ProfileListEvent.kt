package app.geeflow.presentation.feature.device.dashboard.profiles

sealed interface ProfileListEvent {
    data object Refresh : ProfileListEvent
    data object ImportProfileClicked : ProfileListEvent
    data class ShareProfileClicked(val id: String) : ProfileListEvent
    data class ProfileSelected(val id: String) : ProfileListEvent
    data class SetGrinderClicked(val id: String) : ProfileListEvent
    data class EditProfileClicked(val id: String) : ProfileListEvent
    data class DuplicateProfileClicked(val id: String) : ProfileListEvent
    sealed interface Removal : ProfileListEvent {
        data class Request(val id: String) : Removal
        data object Confirm : Removal
        data object Dismiss : Removal
    }

    data class BindProfileClicked(val id: String) : ProfileListEvent
    data class Reordered(val from: Int, val to: Int) : ProfileListEvent
    data class SearchQueryChanged(val query: String) : ProfileListEvent
    data class HistoryBrewSelected(val id: String) : ProfileListEvent
    data object LoadMoreHistory : ProfileListEvent
    data object HistoryClicked : ProfileListEvent
    data object AddProfileClicked : ProfileListEvent
}
