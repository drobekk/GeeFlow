package app.geeflow.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.geeflow.app.autoflush.AutoFlushHost
import app.geeflow.app.navigation.RootNavigation
import app.geeflow.app.screensaver.ScreensaverContainer
import app.geeflow.app.theme.rememberAppColorScheme
import app.geeflow.app.theme.rememberAppearanceSettings
import app.geeflow.app.theme.toUiThemeMode
import app.geeflow.domain.brew.ProfileSyncCoordinator
import app.geeflow.platform.FullScreenEffect
import app.geeflow.platform.ThemeModeEffect
import app.geeflow.platform.isKeepScreenOnSupported
import app.geeflow.platform.rememberIsConnectedToPower
import app.geeflow.ui.theme.GeeFlowTheme
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import io.github.vinceglb.filekit.coil.addPlatformFileSupport
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.plugin.module.dsl.koinConfiguration
import app.geeflow.data.user.model.ThemeMode as UserThemeMode

@Composable
fun App(closeApp: () -> Unit) {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components { addPlatformFileSupport() }
            .build()
    }

    KoinApplication(koinConfiguration<GeeFlowApp>()) {
        val appearance by rememberAppearanceSettings()
        val darkMode = when (appearance.themeMode) {
            UserThemeMode.SYSTEM -> isSystemInDarkTheme()
            UserThemeMode.LIGHT -> false
            UserThemeMode.DARK -> true
        }

        GeeFlowTheme(
            darkMode = darkMode,
            colorScheme = rememberAppColorScheme(appearance, darkMode),
            modifier = Modifier.fillMaxSize(),
        ) {
            ThemeModeEffect(appearance.themeMode.toUiThemeMode())
            FullScreenEffect(appearance.fullScreenMode)
            ScreensaverContainer(
                enabled = appearance.screensaverEnabled && isKeepScreenOnSupported,
                timeoutMinutes = appearance.screensaverTimeoutMinutes,
            ) {
                RootNavigation(closeApp)
            }
            val connectedToPower = rememberIsConnectedToPower()
            ProfileExecutionEffect(
                appearance.keepScreenOn && (!appearance.keepScreenOnOnlyWhileCharging || connectedToPower),
            )
            AutoFlushHost()
            val sync = koinInject<ProfileSyncCoordinator>()
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(lifecycle, sync) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { sync.observe() }
            }
        }
    }
}
