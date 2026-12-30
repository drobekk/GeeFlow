package app.geeflow.presentation.feature.device.dashboard.profiledetails

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.core.presentation.toUserMessage
import app.geeflow.domain.brew.usecase.GetBrewProfileUseCase
import app.geeflow.domain.brew.usecase.GetProfileEditAccessUseCase
import app.geeflow.domain.brew.usecase.ObserveUserProfilesUseCase
import app.geeflow.domain.brew.usecase.ProfileEditAccess
import app.geeflow.domain.brew.usecase.SaveProfileDetailsUseCase
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorSession
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_bound_requires_connection
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.InjectedParam
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
internal class ProfileDetailsViewModel(
    @InjectedParam private val source: ProfileDetailsSource,
    private val editAccess: GetProfileEditAccessUseCase,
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
            is ProfileDetailsSource.Draft -> modify {
                copy(initial = source.session.draft.value.details, isNewProfile = source.profileId == null)
            }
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
            if (editAccess(source.deviceId, source.profileId) == ProfileEditAccess.ConnectionRequired) {
                modify { copy(saving = false) }
                emitEvent(getString(Res.string.profile_editor_bound_requires_connection))
                return@launchCatching
            }
            source.profileId?.let { saveDetails(it, details.name, details.description, details.coffee) }
            if (source is ProfileDetailsSource.Draft) source.session.updateDetails(details)
            navigateBack()
        }
    }
}

internal sealed interface ProfileDetailsSource {
    val profileId: Long?
    val deviceId: Long

    data class Saved(override val profileId: Long, override val deviceId: Long) : ProfileDetailsSource
    data class Draft(val session: ProfileEditorSession) : ProfileDetailsSource {
        override val profileId: Long? = session.args.profileId
        override val deviceId: Long = session.args.deviceId
    }
}

internal data class ProfileDetailsViewState(
    val initial: ProfileDetails? = null,
    val isNewProfile: Boolean = false,
    val saving: Boolean = false,
    val suggestions: ProfileSuggestions = ProfileSuggestions(),
)
