package app.geeflow.presentation.feature.device.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.DialogSceneStrategy
import app.geeflow.data.device.model.CleaningType
import app.geeflow.navigation.LocalNavViewModelStores
import app.geeflow.navigation.NavEvent
import app.geeflow.navigation.NavFeature
import app.geeflow.navigation.Navigator
import app.geeflow.navigation.destination.DeviceDashboard
import app.geeflow.navigation.destination.DeviceList
import app.geeflow.navigation.destination.FreeControl
import app.geeflow.platform.permissions.BindEffect
import app.geeflow.platform.permissions.PermissionsControllerFactory
import app.geeflow.platform.permissions.rememberPermissionsControllerFactory
import app.geeflow.presentation.feature.device.dashboard.freecontrol.FreeControlScreen
import app.geeflow.presentation.feature.device.dashboard.freecontrol.FreeControlViewModel
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardScreen
import app.geeflow.presentation.feature.device.dashboard.main.DeviceDashboardViewModel
import app.geeflow.presentation.feature.device.dashboard.main.DeviceModelGate
import app.geeflow.presentation.feature.device.dashboard.profiledetails.ProfileDetailsScreen
import app.geeflow.presentation.feature.device.dashboard.profiledetails.ProfileDetailsSource
import app.geeflow.presentation.feature.device.dashboard.profileeditor.EditorScopeName
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorScreen
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorSession
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorViewModel
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorScreen
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorViewModel
import app.geeflow.presentation.feature.device.dashboard.profiles.ProfileListViewModel
import app.geeflow.presentation.feature.device.dashboard.quickmaintenance.QuickMaintenanceScreen
import app.geeflow.presentation.feature.device.dashboard.quickmaintenance.QuickMaintenanceViewModel
import app.geeflow.presentation.feature.device.dashboard.quicksettings.QuickSettingsScreen
import app.geeflow.presentation.feature.device.dashboard.quicksettings.QuickSettingsViewModel
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_default_name
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.Koin
import org.koin.core.annotation.Single
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import kotlin.uuid.Uuid

internal typealias Main = DeviceDashboard

@Serializable
internal data class QuickSettings(val deviceId: Long) : NavKey

@Serializable
internal data class QuickMaintenance(
    val deviceId: Long,
    val type: CleaningType = CleaningType.Daily,
    // A reopening must not reuse the saveable-state scope of a dialog that is still being disposed.
    val instanceId: String = Uuid.random().toString(),
) : NavKey

@Serializable
internal data class ProfileEditor(
    val deviceId: Long,
    val profileId: Long? = null,
    val sessionId: String = Uuid.random().toString(),
) : NavKey

@Serializable
internal data class EditProfileDetails(val editor: ProfileEditor) : NavKey

@Serializable
internal data class EditSavedProfileDetails(
    val profileId: Long,
    val deviceId: Long,
    val programLocked: Boolean = false,
) : NavKey

@Serializable
internal data class EditStep(val editor: ProfileEditor, val stepId: Long? = null) : NavKey

@Single
internal class DeviceDashboardNavFeature : NavFeature {
    override fun EntryProviderScope<NavKey>.provideEntries(navigator: Navigator) {
        entry<Main> {
            DeviceModelGate(it.deviceId, onClose = { navigator.navigate(NavEvent.To(DeviceList)) }) { modelId ->
                val factory: PermissionsControllerFactory = rememberPermissionsControllerFactory()
                val viewModel =
                    koinViewModel<DeviceDashboardViewModel>(
                        key = "dashboard-$modelId"
                    ) { parametersOf(it, factory.createPermissionsController()) }
                val profileListViewModel = koinViewModel<ProfileListViewModel>(key = "profiles-$modelId") {
                    parametersOf(it)
                }
                BindEffect(viewModel.permissionsController)
                DeviceDashboardScreen(viewModel, profileListViewModel, navigator)
            }
        }
        entry<QuickSettings>(metadata = DialogSceneStrategy.dialog(DialogProperties())) {
            val viewModel = koinViewModel<QuickSettingsViewModel> { parametersOf(it) }
            QuickSettingsScreen(viewModel, navigator)
        }
        entry<QuickMaintenance>(metadata = DialogSceneStrategy.dialog(DialogProperties())) {
            val viewModel = koinViewModel<QuickMaintenanceViewModel> { parametersOf(it) }
            QuickMaintenanceScreen(viewModel, navigator)
        }
        entry<FreeControl> {
            val viewModel = koinViewModel<FreeControlViewModel> { parametersOf(it) }
            FreeControlScreen(viewModel, navigator)
        }
        entry<ProfileEditor>(clazzContentKey = { it.sessionId }) {
            val session = editorSession(it)
            val viewModel = koinViewModel<ProfileEditorViewModel> { parametersOf(session) }
            ProfileEditorScreen(viewModel, navigator)
        }
        entry<EditProfileDetails> {
            val source = ProfileDetailsSource.Draft(editorSession(it.editor))
            ProfileDetailsScreen(koinViewModel { parametersOf(source) }, navigator)
        }
        entry<EditSavedProfileDetails> {
            val source = ProfileDetailsSource.Saved(it.profileId, it.deviceId)
            ProfileDetailsScreen(koinViewModel { parametersOf(source) }, navigator, programLocked = it.programLocked)
        }
        entry<EditStep> { route ->
            val session = editorSession(route.editor)
            val viewModel = koinViewModel<StepEditorViewModel> { parametersOf(session, route) }
            StepEditorScreen(viewModel, navigator)
        }
    }

    override val serializerModule: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(DeviceDashboard::class, DeviceDashboard.serializer())
            subclass(QuickSettings::class, QuickSettings.serializer())
            subclass(QuickMaintenance::class, QuickMaintenance.serializer())
            subclass(FreeControl::class, FreeControl.serializer())
            subclass(ProfileEditor::class, ProfileEditor.serializer())
            subclass(EditProfileDetails::class, EditProfileDetails.serializer())
            subclass(EditSavedProfileDetails::class, EditSavedProfileDetails.serializer())
            subclass(EditStep::class, EditStep.serializer())
        }
    }
}

@Composable
internal fun editorSession(editor: ProfileEditor): ProfileEditorSession {
    val owner = rememberViewModelStoreOwner(key = editor.sessionId, provider = LocalNavViewModelStores.current)
    val koin = getKoin()
    val holder = viewModel(viewModelStoreOwner = owner) { ProfileEditorScope(koin, editor.sessionId) }
    val defaultName = stringResource(Res.string.profile_editor_default_name)
    return remember(holder) { holder.scope.get<ProfileEditorSession> { parametersOf(editor, defaultName) } }
}

// Owned by the editor back-stack entry, even when a child is restored before the editor.
private class ProfileEditorScope(koin: Koin, sessionId: String) : ViewModel() {
    val scope = koin.createScope(sessionId, named(EditorScopeName))

    override fun onCleared() {
        scope.close()
    }
}
