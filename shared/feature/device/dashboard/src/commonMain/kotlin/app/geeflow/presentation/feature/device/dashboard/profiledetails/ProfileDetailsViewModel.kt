package app.geeflow.presentation.feature.device.dashboard.profiledetails

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.core.presentation.toUserMessage
import app.geeflow.domain.brew.usecase.GetBrewProfileUseCase
import app.geeflow.domain.brew.usecase.ObserveUserProfilesUseCase
import app.geeflow.domain.brew.usecase.SaveProfileDetailsUseCase
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorSession
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
internal class ProfileDetailsViewModel(
    @InjectedParam private val source: ProfileDetailsSource,
    private val saveDetails: SaveProfileDetailsUseCase,
    getSelectedUser: GetSelectedUserUseCase,
    getBrewProfile: GetBrewProfileUseCase,
    observeUserProfiles: ObserveUserProfilesUseCase,
) : BaseViewModel<ProfileDetailsViewState, String>(ProfileDetailsViewState()) {
    init {
        launch {
            observeUserProfiles().collect { profiles ->
                val suggestions = profiles.map { it.coffee }.toProfileSuggestions()
                modify { copy(suggestions = suggestions) }
            }
        }
        when (source) {
            is ProfileDetailsSource.Draft -> modify { copy(initial = source.session.draft.value.details) }
            is ProfileDetailsSource.Saved -> launchCatching(onError = { navigateBack() }) {
                val userId = getSelectedUser().first()?.id
                val profile = getBrewProfile(source.profileId)
                if (profile == null || profile.userId != userId) {
                    navigateBack()
                } else {
                    modify { copy(initial = ProfileDetails(profile.name, profile.description, profile.coffee)) }
                }
            }
        }
    }

    fun save(details: ProfileDetails) {
        if (viewState.value.saving || viewState.value.initial == null) return
        modify { copy(saving = true) }
        launchCatching(onError = { error ->
            modify { copy(saving = false) }
            launch { emitEvent(error.toUserMessage()) }
        }) {
            when (source) {
                is ProfileDetailsSource.Draft -> source.session.updateDetails(details)
                is ProfileDetailsSource.Saved -> saveDetails(source.profileId, details.name, details.description, details.coffee)
            }
            navigateBack()
        }
    }
}

internal sealed interface ProfileDetailsSource {
    data class Saved(val profileId: Long) : ProfileDetailsSource
    data class Draft(val session: ProfileEditorSession) : ProfileDetailsSource
}

internal data class ProfileDetailsViewState(
    val initial: ProfileDetails? = null,
    val saving: Boolean = false,
    val suggestions: ProfileSuggestions = ProfileSuggestions(),
)
