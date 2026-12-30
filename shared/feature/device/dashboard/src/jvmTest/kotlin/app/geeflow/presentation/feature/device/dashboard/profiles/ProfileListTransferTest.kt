package app.geeflow.presentation.feature.device.dashboard.profiles

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.geeflow.domain.brew.SyncResult
import app.geeflow.domain.brew.usecase.ProfileBinding
import app.geeflow.presentation.feature.device.dashboard.main.getMockProfileListViewState
import geeflow.shared.core.ui.generated.resources.common_delete
import geeflow.shared.core.ui.generated.resources.dav_error
import geeflow.shared.core.ui.generated.resources.dav_refresh
import geeflow.shared.core.ui.generated.resources.dav_success
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_delete_pinned
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_add_profile
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_delete
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_import_hint
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_search
import geeflow.shared.feature.device.dashboard.generated.resources.profile_list_share
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@OptIn(ExperimentalTestApi::class)
class ProfileListTransferTest {
    @Test
    fun `when the mouse drags up then the list stays in place`() = runDesktopComposeUiTest {
        val events = mutableListOf<ProfileListEvent>()
        val state = ProfileListViewState(profiles = sampleProfiles())
        setContent { MaterialTheme { ProfileList(state, { events.add(it) }) } }

        onNode(hasScrollToIndexAction()).performMouseInput {
            moveTo(center)
            press()
            moveTo(center.copy(y = center.y - 60f))
            moveTo(center.copy(y = 1f))
            release()
        }
        waitForIdle()
        val scroll = onNode(hasScrollToIndexAction()).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]

        assertEquals(0f, scroll.value())
        assertEquals(0, events.count { it is ProfileListEvent.ProfileSelected })
    }

    @Test
    fun `when WebDAV is connected then refresh now requests one sync`() = runDesktopComposeUiTest {
        val events = mutableListOf<ProfileListEvent>()
        val state = ProfileListViewState(syncAvailable = true, lastSyncMillis = 1_798_480_000_000L)
        val refresh = getString(CoreRes.string.dav_refresh)
        setContent {
            MaterialTheme {
                ProfileList(state, { events.add(it) }, modifier = Modifier.width(235.dp))
            }
        }

        onNodeWithContentDescription(refresh).performClick()

        assertEquals(1, events.count { it == ProfileListEvent.Refresh })
    }

    @Test
    fun `when sync starts then the profile list stays in place`() = runDesktopComposeUiTest {
        val state = mutableStateOf(ProfileListViewState(syncAvailable = true, profiles = sampleProfiles()))
        val refresh = getString(CoreRes.string.dav_refresh)
        setContent { MaterialTheme { ProfileList(state.value, {}) } }
        val list = onNode(hasScrollToIndexAction())
        val initialBounds = list.fetchSemanticsNode().boundsInRoot

        runOnIdle { state.value = state.value.copy(syncStatus = SyncResult.Running) }
        val syncingBounds = list.fetchSemanticsNode().boundsInRoot

        assertEquals(initialBounds, syncingBounds)
        onNodeWithContentDescription(refresh).assertIsNotEnabled()
    }

    @Test
    fun `when sync finishes quickly then the icon spins before showing the result`() = runDesktopComposeUiTest {
        val status = mutableStateOf<SyncResult?>(null)
        val refresh = getString(CoreRes.string.dav_refresh)
        val success = getString(CoreRes.string.dav_success)
        val error = getString(CoreRes.string.dav_error)
        setContent {
            MaterialTheme {
                ProfileSyncBar(
                    lastSyncMillis = null,
                    status = status.value,
                    onRefresh = { status.value = SyncResult.Running },
                )
            }
        }

        val button = onNodeWithContentDescription(refresh)
        mainClock.autoAdvance = false

        button.performClick()
        mainClock.advanceTimeBy(100)
        status.value = SyncResult.Success
        mainClock.advanceTimeBy(400)

        button.assertIsNotEnabled()

        mainClock.advanceTimeBy(500)

        button
            .assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, success))

        button.performClick()
        mainClock.advanceTimeBy(100)
        status.value = SyncResult.Unavailable
        mainClock.advanceTimeBy(900)

        button.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, error))

        mainClock.advanceTimeBy(1600)

        button.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun `when pulling down on a connected list then sync is not requested`() = runDesktopComposeUiTest {
        val events = mutableListOf<ProfileListEvent>()
        val state = ProfileListViewState(profiles = sampleProfiles(), syncAvailable = true)
        setContent { MaterialTheme { ProfileList(state, { events.add(it) }) } }

        onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
        waitForIdle()

        assertEquals(0, events.count { it == ProfileListEvent.Refresh })
    }

    @Test
    fun `when WebDAV is disconnected then refresh is hidden`() = runDesktopComposeUiTest {
        val refresh = getString(CoreRes.string.dav_refresh)

        setContent { MaterialTheme { ProfileList(ProfileListViewState(), {}) } }

        onNodeWithContentDescription(refresh).assertDoesNotExist()
    }

    @Test
    fun `when profiles load after the import hint then the first profile stays visible`() = runDesktopComposeUiTest {
        val state = mutableStateOf(ProfileListViewState())
        val profiles = sampleProfiles()
        setContent { MaterialTheme { ProfileList(state.value, {}) } }
        waitForIdle()

        runOnIdle { state.value = ProfileListViewState(profiles = profiles) }

        onNodeWithText(profiles.first().name).assertIsDisplayed()
    }

    @Test
    fun `when profiles refresh after scrolling then the visible profile stays in view`() = runDesktopComposeUiTest {
        val profiles = sampleProfiles()
        val state = mutableStateOf(ProfileListViewState(profiles = profiles))
        setContent { MaterialTheme { ProfileList(state.value, {}) } }
        onNode(hasScrollToIndexAction()).performScrollToIndex(profiles.lastIndex)

        runOnIdle { state.value = state.value.copy(profiles = profiles.drop(1)) }

        onNodeWithText(profiles.last().name).assertIsDisplayed()
    }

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

    @Test
    fun `when deleting a pinned profile then confirmation names the machine and explains that its program stays`() =
        runDesktopComposeUiTest {
            val events = mutableListOf<ProfileListEvent>()
            val profile = sampleProfiles().first().copy(binding = ProfileBinding.Selected, machineNames = listOf("WDG Data"))
            val state = mutableStateOf(ProfileListViewState(profiles = listOf(profile)))
            val delete = getString(Res.string.profile_list_delete)
            val warning = getString(Res.string.profile_delete_pinned)
            val confirm = getString(CoreRes.string.common_delete)
            setContent { MaterialTheme { ProfileList(state.value, { events.add(it) }) } }
            waitForIdle()
            events.clear()

            onNodeWithText(profile.name).performTouchInput { swipeLeft() }
            waitForIdle()
            onNodeWithContentDescription(delete).assertIsEnabled().performClick()
            waitForIdle()

            assertEquals(listOf<ProfileListEvent>(ProfileListEvent.Removal.Request(profile.id)), events)
            state.value = state.value.copy(pendingRemovalId = profile.id)
            onNodeWithText("WDG Data").assertIsDisplayed()
            onNodeWithText(warning).assertIsDisplayed()
            onNodeWithText(confirm).performClick()
            waitForIdle()

            assertEquals<ProfileListEvent>(ProfileListEvent.Removal.Confirm, events.last())
        }

    private fun sampleProfiles(): List<ProfileListViewState.Profile> {
        val profile = getMockProfileListViewState().profiles.first()
        return List(24) { profile.copy(id = it.toString(), name = "Profile $it") }
    }
}
