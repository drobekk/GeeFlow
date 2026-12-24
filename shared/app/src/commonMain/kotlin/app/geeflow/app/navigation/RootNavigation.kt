package app.geeflow.app.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import app.geeflow.navigation.LocalNavViewModelStores
import app.geeflow.navigation.NavFeature
import app.geeflow.ui.animations.BackwardTransition
import app.geeflow.ui.animations.ForwardTransition
import kotlinx.serialization.modules.plus
import org.koin.compose.getKoin
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun RootNavigation(closeApp: () -> Unit) {
    val getInitialDestinationUseCase = koinInject<GetInitialDestinationUseCase>()
    val navFeatures: List<NavFeature> = getKoin().getAll<NavFeature>()
    val initialDestination = remember { getInitialDestinationUseCase() }
    val backStack = rememberNavBackStack(navFeatures.savedStateConfig(), initialDestination)
    val navigator = remember { AppNavigator(finish = { closeApp() }, backStack = backStack) }
    val dialogSceneStrategy = remember { DialogSceneStrategy<NavKey>() }
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>()

    val stores = rememberViewModelStoreProvider()
    CompositionLocalProvider(LocalNavViewModelStores provides stores) {
        NavDisplay(
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(stores),
            ),
            onBack = {
                if (backStack.isNotEmpty()) {
                    backStack.removeAt(backStack.lastIndex)
                }
            },
            sceneStrategies = listOf(listDetailStrategy, dialogSceneStrategy),
            backStack = backStack,
            transitionSpec = { ForwardTransition },
            popTransitionSpec = { BackwardTransition },
            predictivePopTransitionSpec = { fadeIn() togetherWith fadeOut() },
            entryProvider = entryProvider {
                navFeatures.forEach {
                    with(it) { provideEntries(navigator) }
                }
            },
        )
    }
}

private fun List<NavFeature>.savedStateConfig() = SavedStateConfiguration {
    serializersModule = this@savedStateConfig
        .map { it.serializerModule }
        .reduce { acc, module -> acc + module }
}
