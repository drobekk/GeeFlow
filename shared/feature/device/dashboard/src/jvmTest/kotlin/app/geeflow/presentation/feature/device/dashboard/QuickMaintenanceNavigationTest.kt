package app.geeflow.presentation.feature.device.dashboard

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.ui.NavDisplay
import app.geeflow.navigation.destination.DeviceDashboard
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class QuickMaintenanceNavigationTest {
    @Test
    fun `when maintenance is opened twice then each dialog has its own entry`() = runDesktopComposeUiTest {
        val backStack = mutableStateListOf<NavKey>(DeviceDashboard(1))
        setContent { MaintenanceNavDisplay(backStack) }

        runOnIdle { backStack.add(QuickMaintenance(1)) }
        waitForIdle()
        runOnIdle { backStack.add(QuickMaintenance(1)) }
        waitForIdle()

        onAllNodesWithText("Maintenance").assertCountEquals(2)
    }

    @Test
    fun `when maintenance is reopened during dismissal then the new dialog remains visible`() = runDesktopComposeUiTest {
        val backStack = mutableStateListOf<NavKey>(DeviceDashboard(1))
        setContent { MaintenanceNavDisplay(backStack) }
        runOnIdle { backStack.add(QuickMaintenance(1)) }
        waitForIdle()
        mainClock.autoAdvance = false

        repeat(10) {
            runOnUiThread { backStack.removeLast() }
            mainClock.advanceTimeByFrame()
            runOnUiThread { backStack.add(QuickMaintenance(1)) }
            mainClock.advanceTimeByFrame()
        }
        mainClock.autoAdvance = true
        waitForIdle()

        onNodeWithText("Maintenance").assertIsDisplayed()
        onAllNodesWithText("Maintenance").assertCountEquals(1)
    }
}

@Composable
private fun MaintenanceNavDisplay(backStack: MutableList<NavKey>) {
    NavDisplay(
        backStack = backStack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        sceneStrategies = listOf(DialogSceneStrategy()),
        entryProvider = entryProvider {
            entry<DeviceDashboard> { Text("Dashboard") }
            entry<QuickMaintenance>(metadata = DialogSceneStrategy.dialog()) { Text("Maintenance") }
        },
    )
}
