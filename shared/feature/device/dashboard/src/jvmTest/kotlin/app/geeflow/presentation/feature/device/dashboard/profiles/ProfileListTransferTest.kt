package app.geeflow.presentation.feature.device.dashboard.profiles

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.geeflow.presentation.feature.device.dashboard.main.getMockProfileListViewState
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_add_profile
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_import_hint
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_search
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_share
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ProfileListTransferTest {
    @Test
    fun `when using plus or the hint then each gesture has one action`() = runDesktopComposeUiTest {
        val events = mutableListOf<ProfileListEvent>()
        val add = getString(Res.string.profile_list_add_profile)
        val hint = getString(Res.string.profile_list_import_hint)
        setContent { MaterialTheme { ProfileList(ProfileListViewState(), { events.add(it) }) } }
        waitForIdle()
        events.clear()

        onNodeWithContentDescription(add).performClick()
        onNodeWithContentDescription(add).performSemanticsAction(SemanticsActions.OnLongClick)
        onNodeWithText(hint).performClick()

        assertEquals(
            listOf(
                ProfileListEvent.AddProfileClicked,
                ProfileListEvent.ImportProfileClicked,
                ProfileListEvent.ImportProfileClicked,
            ),
            events,
        )
    }

    @Test
    fun `when search returns no profiles then the hint can still import`() = runDesktopComposeUiTest {
        val state = getMockProfileListViewState()
        val events = mutableListOf<ProfileListEvent>()
        val search = getString(Res.string.profile_list_search)
        val hint = getString(Res.string.profile_list_import_hint)
        setContent { MaterialTheme { ProfileList(state, { events.add(it) }) } }

        onNodeWithContentDescription(search).performClick()
        onNode(hasSetTextAction()).performTextInput("no-match-123")
        onNodeWithText(hint).performClick()

        onNodeWithText(state.profiles.first().name).assertDoesNotExist()
        assertEquals(1, events.count { it == ProfileListEvent.ImportProfileClicked })
    }

    @Test
    fun `when showing history then profile import is hidden`() = runDesktopComposeUiTest {
        val add = getString(Res.string.profile_list_add_profile)
        val hint = getString(Res.string.profile_list_import_hint)

        setContent { MaterialTheme { ProfileList(ProfileListViewState(showHistory = true), {}) } }

        onNodeWithContentDescription(add).assertDoesNotExist()
        onNodeWithText(hint).assertDoesNotExist()
    }

    @Test
    fun `when swiping a profile then share targets that profile`() = runDesktopComposeUiTest {
        val events = mutableListOf<ProfileListEvent>()
        val state = getMockProfileListViewState()
        val profile = state.profiles.first()
        val share = getString(Res.string.profile_list_share)
        setContent { MaterialTheme { ProfileList(state.copy(profiles = listOf(profile)), { events.add(it) }) } }
        waitForIdle()
        events.clear()

        onNodeWithText(profile.name).performTouchInput { swipeLeft() }
        waitForIdle()
        onNodeWithContentDescription(share).performClick()
        waitForIdle()

        assertEquals(listOf<ProfileListEvent>(ProfileListEvent.ShareProfileClicked(profile.id)), events)
    }
}
