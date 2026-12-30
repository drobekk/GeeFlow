@file:Suppress("TooManyFunctions", "LongParameterList")

package app.geeflow.presentation.feature.device.dashboard.profiles

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.core.presentation.profileTransferMessage
import app.geeflow.core.presentation.toUserMessage
import app.geeflow.data.brew.model.BrewHistoryEntry
import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.BrewMode
import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.toProgram
import app.geeflow.data.device.model.requiredMetrics
import app.geeflow.domain.brew.ProfileSyncCoordinator
import app.geeflow.domain.brew.SyncResult
import app.geeflow.domain.brew.usecase.BindProfileUseCase
import app.geeflow.domain.brew.usecase.DeleteProfileUseCase
import app.geeflow.domain.brew.usecase.DuplicateProfileUseCase
import app.geeflow.domain.brew.usecase.ExportBrewProfileUseCase
import app.geeflow.domain.brew.usecase.GetBrewHistoryDataUseCase
import app.geeflow.domain.brew.usecase.GetBrewHistoryUseCase
import app.geeflow.domain.brew.usecase.GetProfileEditAccessUseCase
import app.geeflow.domain.brew.usecase.ImportBrewProfileUseCase
import app.geeflow.domain.brew.usecase.ObserveProfileListUseCase
import app.geeflow.domain.brew.usecase.ProfileEditAccess
import app.geeflow.domain.brew.usecase.ProfileExport
import app.geeflow.domain.brew.usecase.ProfileListEntry
import app.geeflow.domain.brew.usecase.UpdateBrewProfilesPositionsUseCase
import app.geeflow.domain.device.usecase.GetProfileSupportUseCase
import app.geeflow.domain.device.usecase.ObserveDeviceStateUseCase
import app.geeflow.domain.device.usecase.RunSingleDoseGrinderUseCase
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import app.geeflow.navigation.destination.DeviceDashboard
import app.geeflow.presentation.feature.device.dashboard.EditSavedProfileDetails
import app.geeflow.presentation.feature.device.dashboard.ProfileEditor
import app.geeflow.presentation.feature.device.dashboard.model.ChartData
import app.geeflow.presentation.feature.device.dashboard.model.displayDescription
import app.geeflow.presentation.feature.device.dashboard.model.toTargetData
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.AddProfileClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.BindProfileClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.DuplicateProfileClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.EditProfileClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.HistoryBrewSelected
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.HistoryClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.LoadMoreHistory
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.ProfileSelected
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.Removal
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.Reordered
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.SearchQueryChanged
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListEvent.SetGrinderClicked
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListViewModelEvent.SelectProfile
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListViewModelEvent.ShowHistoryBrew
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListViewModelEvent.ShowSnackbar
import co.touchlab.kermit.Logger
import geeflow.shared.core.ui.generated.resources.dav_error
import geeflow.shared.core.ui.generated.resources.profile_limit_exceeded
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.brew_history_description
import geeflow.shared.feature.device.dashboard.generated.resources.brew_history_freehand
import geeflow.shared.feature.device.dashboard.generated.resources.brew_history_manual
import geeflow.shared.feature.device.dashboard.generated.resources.brew_history_profile
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_bound_requires_connection
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_duplicate_name
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_grinder_settings_sent
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_imported
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.Factory
import org.koin.core.annotation.InjectedParam
import kotlin.time.Clock
import kotlin.time.Instant
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Factory
internal class ProfileListViewModel(
    @InjectedParam private val args: DeviceDashboard,
    private val editAccess: GetProfileEditAccessUseCase,
    private val observeProfileList: ObserveProfileListUseCase,
    private val observeDeviceStateUseCase: ObserveDeviceStateUseCase,
    private val getProfileSupport: GetProfileSupportUseCase,
    private val bindProfileUseCase: BindProfileUseCase,
    private val deleteProfileUseCase: DeleteProfileUseCase,
    private val sync: ProfileSyncCoordinator,
    private val getSelectedUser: GetSelectedUserUseCase,
    private val importBrewProfile: ImportBrewProfileUseCase,
    private val exportBrewProfile: ExportBrewProfileUseCase,
    private val duplicateProfileUseCase: DuplicateProfileUseCase,
    private val runSingleDoseGrinder: RunSingleDoseGrinderUseCase,
    private val updateBrewProfilesPositionsUseCase: UpdateBrewProfilesPositionsUseCase,
    private val getBrewHistoryUseCase: GetBrewHistoryUseCase,
    private val getBrewHistoryDataUseCase: GetBrewHistoryDataUseCase,
) : BaseViewModel<ProfileListViewState, ProfileListViewModelEvent>(ProfileListViewState()) {

    private var currentDomainProfiles: List<BrewProfile> = emptyList()
    private var historyEntries: List<BrewHistoryEntry> = emptyList()
    private var historyEndReached = false
    private var searchQuery = ""
    private var transferJob: Job? = null
    private var historyJob: Job? = null
    private var lastGrinderRequestMillis = 0L

    init {
        launch {
            getSelectedUser().collectLatest { user ->
                modify {
                    copy(
                        syncAvailable = false,
                        lastSyncMillis = null,
                        syncStatus = null,
                    )
                }

                if (user == null) return@collectLatest

                sync.connection(user.id).collect { connection ->
                    modify {
                        copy(
                            syncAvailable = connection.account != null,
                            lastSyncMillis = connection.lastSyncMillis,
                            syncStatus = connection.status,
                        )
                    }
                }
            }
        }

        launch {
            observeProfileList(args.deviceId).collect { profilesChanged(it) }
        }
        launch {
            observeDeviceStateUseCase(args.deviceId).collect {
                modify {
                    copy(
                        smartScaleConnected = it.smartScale?.isConnected == true,
                        singleDoseGrinderConnected = it.singleDoseGrinder?.isConnected == true,
                    )
                }
            }
        }
    }

    fun handleEvent(event: ProfileListEvent) = when (event) {
        ProfileListEvent.Refresh -> refreshProfiles()
        is ProfileSelected -> setSelectedProfileId(event.id)
        is SetGrinderClicked -> setGrinder(event.id)
        is HistoryClicked -> toggleHistory()
        is HistoryBrewSelected -> showHistoryBrew(event.id)
        is LoadMoreHistory -> loadMoreHistory()
        is SearchQueryChanged -> searchQueryChanged(event.query)
        ProfileListEvent.ImportProfileClicked -> emitEvent(ProfileListViewModelEvent.PickProfileFile)
        is ProfileListEvent.ShareProfileClicked -> emitEvent(ProfileListViewModelEvent.ShareProfileFile(event.id))
        is AddProfileClicked -> navigateTo(ProfileEditor(args.deviceId))
        is BindProfileClicked -> bindProfile(event.id)
        is EditProfileClicked -> editProfile(event.id)
        is DuplicateProfileClicked -> duplicateProfile(event.id)
        is Removal -> handleRemoval(event)
        is Reordered -> reorderProfiles(event.from, event.to)
    }

    private fun refreshProfiles() {
        if (!viewState.value.syncAvailable || viewState.value.syncStatus == SyncResult.Running) return

        launchCatching({ showSyncError() }) {
            val userId = getSelectedUser().first()?.id ?: return@launchCatching
            val config = sync.account(userId).first() ?: return@launchCatching

            val result = sync.sync(userId, config)
            if (result != SyncResult.Success) showSyncError(result)
        }
    }

    private fun showSyncError(result: SyncResult? = null) = launch {
        val message = when (result) {
            SyncResult.TooLarge -> CoreRes.string.profile_limit_exceeded
            else -> CoreRes.string.dav_error
        }
        emitEvent(ShowSnackbar(getString(message)))
    }

    fun importProfile(pick: suspend () -> String?) = transfer {
        val userId = getSelectedUser().first()?.id ?: error("No user selected")
        val json = pick() ?: return@transfer
        val name = importBrewProfile(json, userId)
        emitEvent(ShowSnackbar(getString(Res.string.profile_list_imported, name)))
    }

    fun shareProfile(id: String, share: suspend (ProfileExport) -> Unit) = transfer {
        share(exportBrewProfile(id.toLong()))
    }

    private fun transfer(block: suspend () -> Unit) {
        if (transferJob?.isActive == true) return
        transferJob = launchCatching(::onTransferError) { block() }
    }

    private fun onTransferError(error: Throwable) {
        launch { emitEvent(ShowSnackbar(error.profileTransferMessage())) }
    }

    private fun editProfile(id: String) = launchCatching(::onError) {
        val profileId = id.toLongOrNull() ?: return@launchCatching
        when (editAccess(args.deviceId, profileId)) {
            ProfileEditAccess.ConnectionRequired ->
                emitEvent(ShowSnackbar(getString(Res.string.profile_editor_bound_requires_connection)))
            ProfileEditAccess.DetailsOnly ->
                navigateTo(EditSavedProfileDetails(profileId, args.deviceId, programLocked = true))
            ProfileEditAccess.Unpinned, ProfileEditAccess.Bound -> navigateTo(ProfileEditor(args.deviceId, profileId))
        }
    }

    private fun toggleHistory() {
        val showHistory = !viewState.value.showHistory
        modify { copy(showHistory = showHistory) }
        if (showHistory) reloadHistory() else clearHistory()
    }

    private fun searchQueryChanged(query: String) {
        if (query == searchQuery) return
        searchQuery = query
        if (viewState.value.showHistory) reloadHistory(debounce = true)
    }

    private fun clearHistory() {
        historyJob?.cancel()
        historyEntries = emptyList()
        historyEndReached = false
        modify { copy(history = emptyList(), historyLoading = false) }
    }

    private fun reloadHistory(debounce: Boolean = false) {
        historyJob?.cancel()
        historyEntries = emptyList()
        historyEndReached = false
        modify { copy(history = emptyList(), historyLoading = true) }
        historyJob = launchCatching(::onError) {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            loadHistoryPage()
        }
    }

    private fun loadMoreHistory() {
        if (historyEndReached || historyJob?.isActive == true) return
        modify { copy(historyLoading = true) }
        historyJob = launchCatching(::onError) { loadHistoryPage() }
    }

    private suspend fun loadHistoryPage() {
        val page = getBrewHistoryUseCase(searchQuery, HISTORY_PAGE_SIZE, historyEntries.size)
        historyEndReached = page.size < HISTORY_PAGE_SIZE
        historyEntries = historyEntries + page
        val brews = page.map { it.toHistoryBrew() }
        modify { copy(history = history + brews, historyLoading = false) }
    }

    private fun showHistoryBrew(id: String) = launchCatching(::onError) {
        val entry = historyEntries.find { it.id.toString() == id } ?: return@launchCatching
        modify { copy(history = history.map { it.copy(selected = it.id == id) }) }
        val data = getBrewHistoryDataUseCase(entry.id).mapValues { (_, point) ->
            ChartData(
                pressure = point.pressure,
                weight = point.weight,
                weightPerSecond = point.weightRate,
                volume = point.volume,
                volumePerSecond = point.flowRate,
            )
        }
        emitEvent(
            ShowHistoryBrew(
                name = entry.displayName(),
                durationSeconds = entry.durationSeconds,
                phaseProgram = entry.executionTrace?.profile?.program ?: entry.profileSteps.toProgram(),
                phaseTransitions = entry.executionTrace?.transitions.orEmpty(),
                data = data,
                targetData = entry.executionTrace?.toTargetData()
                    ?: entry.profileRecording?.toTargetData()
                    ?: entry.profileSteps.toTargetData(),
            ),
        )
    }

    private suspend fun BrewHistoryEntry.toHistoryBrew() = ProfileListViewState.HistoryBrew(
        id = id.toString(),
        name = displayName(),
        description = getString(Res.string.brew_history_description, startedAt.formatted(), durationSeconds),
    )

    private suspend fun BrewHistoryEntry.displayName(): String = profileName ?: getString(
        when (mode) {
            BrewMode.Manual -> Res.string.brew_history_manual
            BrewMode.Freehand -> Res.string.brew_history_freehand
            BrewMode.Profile -> Res.string.brew_history_profile
        },
    )

    private fun reorderProfiles(from: Int, to: Int) {
        val profiles = viewState.value.profiles.toMutableList()
        val source = profiles.getOrNull(from) ?: return
        val target = profiles.getOrNull(to) ?: return
        if (source.binding.onSelectedMachine || target.binding.onSelectedMachine) return

        val profile = profiles.removeAt(from)
        profiles.add(to, profile)
        modify { copy(profiles = profiles) }

        val byId = currentDomainProfiles.associateBy { it.id.toString() }
        launchCatching(::onError) {
            val userId = getSelectedUser().first()?.id ?: return@launchCatching
            val reordered = profiles.mapNotNull { row -> byId[row.id]?.takeIf { it.userId == userId } }
            updateBrewProfilesPositionsUseCase(reordered)
        }
    }

    private fun duplicateProfile(id: String) = launchCatching(::onError) {
        val profileId = id.toLongOrNull() ?: return@launchCatching
        val source = currentDomainProfiles.find { it.id == profileId } ?: return@launchCatching
        duplicateProfileUseCase(profileId, getString(Res.string.profile_list_duplicate_name, source.name))
    }

    private fun handleRemoval(event: Removal) {
        when (event) {
            is Removal.Request -> modify { copy(pendingRemovalId = event.id) }
            Removal.Dismiss -> modify { copy(pendingRemovalId = null) }
            Removal.Confirm -> {
                val id = viewState.value.pendingRemovalId?.toLongOrNull() ?: return
                modify { copy(pendingRemovalId = null) }
                launchCatching(::onError) { deleteProfileUseCase(id) }
            }
        }
    }

    private fun bindProfile(id: String) = launchCatching(::onError) {
        id.toLongOrNull()?.let { bindProfileUseCase(args.deviceId, it) }
    }

    private fun setGrinder(id: String) {
        if (viewState.value.profiles.none { it.id == id && it.selected && it.singleDoseEnabled }) return
        val settings = currentDomainProfiles.find { it.id.toString() == id }?.singleDoseSettings ?: return
        if (!settings.enabled) return
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - lastGrinderRequestMillis < GRINDER_REQUEST_DEBOUNCE_MS) return
        lastGrinderRequestMillis = now
        launchCatching(::onError) {
            runSingleDoseGrinder(args.deviceId, settings.grindingSize, settings.grindingSpeed)
            emitEvent(ShowSnackbar(getString(Res.string.profile_list_grinder_settings_sent)))
        }
    }

    private fun setSelectedProfileId(id: String?) {
        modify { copy(profiles = profiles.map { it.copy(selected = it.id == id) }) }
        emitEvent(SelectProfile(id))
    }

    private fun onError(throwable: Throwable) {
        Logger.e(throwable = throwable) { "Unknown error in ProfileListViewModel" }
        modify { copy(historyLoading = false) }
        launch { emitEvent(ShowSnackbar(throwable.toUserMessage())) }
    }

    private suspend fun profilesChanged(entries: List<ProfileListEntry>) {
        currentDomainProfiles = entries.map { it.profile }
        val previous = viewState.value.profiles
        val currentPin = entries.firstOrNull { it.binding.onSelectedMachine }?.profile?.id?.toString()
        val previousPin = previous.firstOrNull { it.binding.onSelectedMachine }?.id
        val selected = previous.find { it.selected }?.id
        val selectedProfileId = currentPin?.takeIf { it != previousPin }
            ?: selected?.takeIf { id -> entries.any { it.profile.id.toString() == id } }
            ?: entries.firstOrNull()?.profile?.id?.toString()
        val mappedProfiles = entries.mapIndexed { index, entry ->
            entry.mapToProfile(index, selected = selectedProfileId == entry.profile.id.toString())
        }
        modify { copy(profiles = mappedProfiles) }
        emitEvent(SelectProfile(selectedProfileId))
    }

    private suspend fun ProfileListEntry.mapToProfile(
        index: Int,
        selected: Boolean,
    ): ProfileListViewState.Profile {
        val support = getProfileSupport(args.deviceId, profile)
        return ProfileListViewState.Profile(
            id = profile.id.toString(),
            number = (index + 1).toString(),
            name = profile.name,
            description = profile.displayDescription(),
            brewByWeight = BrewMetric.CupWeight in profile.requiredMetrics(),
            singleDoseEnabled = profile.singleDoseSettings.enabled,
            experimental = support.experimental,
            canBind = !profile.pinnedRemotely && support.bindingAllowed,
            binding = binding,
            machineNames = machineNames,
            canDelete = canDelete,
            selected = selected,
            program = profile.program,
            finishCondition = profile.finishCondition,
            targetData = profile.toTargetData(),
        )
    }

    private companion object {
        private const val HISTORY_PAGE_SIZE = 20
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val GRINDER_REQUEST_DEBOUNCE_MS = 1_000L
    }
}

private val HistoryDateTimeFormat = LocalDateTime.Format {
    year()
    char('-')
    monthNumber()
    char('-')
    day()
    char(' ')
    hour()
    char(':')
    minute()
}

private fun Instant.formatted(): String =
    HistoryDateTimeFormat.format(toLocalDateTime(TimeZone.currentSystemDefault()))
