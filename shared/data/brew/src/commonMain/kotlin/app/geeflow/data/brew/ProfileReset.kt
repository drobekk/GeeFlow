package app.geeflow.data.brew

sealed interface ProfileReset {
    data object RestoreDefaults : ProfileReset
    data object DeleteAll : ProfileReset
}
