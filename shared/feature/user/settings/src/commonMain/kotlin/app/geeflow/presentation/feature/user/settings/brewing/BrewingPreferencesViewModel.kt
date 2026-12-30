package app.geeflow.presentation.feature.user.settings.brewing

import app.geeflow.core.presentation.BaseViewModel
import app.geeflow.core.presentation.launch
import app.geeflow.core.presentation.launchCatching
import app.geeflow.core.presentation.profileTransferMessage
import app.geeflow.domain.brew.usecase.ExportBrewProfileUseCase
import app.geeflow.domain.brew.usecase.ImportBrewProfileUseCase
import app.geeflow.domain.brew.usecase.ResetProfilesUseCase
import app.geeflow.domain.user.usecase.GetBrewingPreferencesUseCase
import app.geeflow.domain.user.usecase.GetSelectedUserUseCase
import app.geeflow.domain.user.usecase.SetAutoConnectUseCase
import app.geeflow.domain.user.usecase.SetTemperatureUnitUseCase
import app.geeflow.presentation.feature.user.settings.WebDavConfiguration
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.AutoConnectChanged
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.BackClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ConfirmProfileAction
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.DeleteProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.DialogDismissed
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ExportProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.ImportProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.RestoreProfilesClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.TemperatureUnitChanged
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.TemperatureUnitClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesEvent.WebDavClicked
import app.geeflow.presentation.feature.user.settings.brewing.BrewingPreferencesViewState.Dialog
import geeflow.shared.feature.user.settings.generated.resources.Res
import geeflow.shared.feature.user.settings.generated.resources.profiles_deleted
import geeflow.shared.feature.user.settings.generated.resources.profiles_empty
import geeflow.shared.feature.user.settings.generated.resources.profiles_imported
import geeflow.shared.feature.user.settings.generated.resources.profiles_restored
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
internal class BrewingPreferencesViewModel(
    private val getBrewingPreferences: GetBrewingPreferencesUseCase,
    private val setAutoConnect: SetAutoConnectUseCase,
    private val resetProfiles: ResetProfilesUseCase,
    private val getSelectedUser: GetSelectedUserUseCase,
    private val exportProfiles: ExportBrewProfileUseCase,
    private val importProfiles: ImportBrewProfileUseCase,
    private val setTemperatureUnit: SetTemperatureUnitUseCase,
) : BaseViewModel<BrewingPreferencesViewState, BrewingPreferencesEffect>(BrewingPreferencesViewState()) {

    init {
        launch {
            getBrewingPreferences().collect { settings ->
                modify {
                    copy(
                        autoConnect = settings.autoConnect,
                        temperatureUnit = settings.temperatureUnit,
                    )
                }
            }
        }
    }

    fun exportArchive(share: suspend (String, ByteArray) -> Unit) = transfer {
        val archive = exportProfiles.exportAll()
        if (archive == null) {
            emitEvent(BrewingPreferencesEffect.Message(getString(Res.string.profiles_empty)))
        } else {
            share(archive.fileName, archive.data)
        }
    }

    fun importFile(pick: suspend () -> ByteArray?) = transfer {
        val userId = getSelectedUser().first()?.id ?: return@transfer
        val bytes = pick() ?: return@transfer
        val result = importProfiles.importFile(bytes, userId)
        val message = getString(Res.string.profiles_imported, result.added, result.skipped)
        emitEvent(BrewingPreferencesEffect.Message(message))
    }

    private fun dismissDialog() = modify { copy(dialog = null) }

    private fun requestReset(confirmation: (Long) -> Dialog.Confirm) {
        launch {
            val userId = getSelectedUser().first()?.id ?: return@launch
            modify { copy(dialog = confirmation(userId)) }
        }
    }

    private fun confirmProfileAction() {
        val action = viewState.value.dialog as? Dialog.Confirm ?: return
        dismissDialog()

        transfer {
            when (action) {
                is Dialog.Confirm.Restore -> {
                    resetProfiles.restoreDefaults(action.userId)
                    emitEvent(BrewingPreferencesEffect.Message(getString(Res.string.profiles_restored)))
                }
                is Dialog.Confirm.Delete -> {
                    val count = resetProfiles.deleteAll(action.userId)
                    emitEvent(BrewingPreferencesEffect.Message(getString(Res.string.profiles_deleted, count)))
                }
            }
        }
    }

    private fun transfer(block: suspend () -> Unit) {
        if (viewState.value.transferring) return
        modify { copy(transferring = true) }
        launchCatching(::onTransferError) {
            try {
                block()
            } finally {
                modify { copy(transferring = false) }
            }
        }
    }

    private fun onTransferError(error: Throwable) {
        launch { emitEvent(BrewingPreferencesEffect.Message(error.profileTransferMessage())) }
    }

    fun handleEvent(event: BrewingPreferencesEvent) {
        when (event) {
            is BackClicked -> navigateBack()
            is AutoConnectChanged -> launch { setAutoConnect(event.enabled) }
            is TemperatureUnitClicked -> modify { copy(dialog = Dialog.TemperatureUnit) }
            is TemperatureUnitChanged -> launch {
                modify { copy(dialog = null) }
                setTemperatureUnit(event.unit)
            }
            ExportProfilesClicked -> emitEvent(BrewingPreferencesEffect.ExportProfiles)
            ImportProfilesClicked -> emitEvent(BrewingPreferencesEffect.ImportProfiles)
            is WebDavClicked -> navigateTo(WebDavConfiguration)
            RestoreProfilesClicked -> requestReset { Dialog.Confirm.Restore(it) }
            DeleteProfilesClicked -> requestReset { Dialog.Confirm.Delete(it) }
            ConfirmProfileAction -> confirmProfileAction()
            DialogDismissed -> dismissDialog()
        }
    }
}
