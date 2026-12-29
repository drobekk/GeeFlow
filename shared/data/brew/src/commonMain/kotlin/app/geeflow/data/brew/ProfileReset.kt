package app.geeflow.data.brew

import app.geeflow.data.brew.model.BrewProfile

sealed interface ProfileReset {
    data object RestoreDefaults : ProfileReset
    data object DeleteAll : ProfileReset
    class Replace(val profiles: List<BrewProfile>, val checkSyncSize: Boolean) : ProfileReset {
        init {
            require(profiles.isNotEmpty())
        }
    }
}
