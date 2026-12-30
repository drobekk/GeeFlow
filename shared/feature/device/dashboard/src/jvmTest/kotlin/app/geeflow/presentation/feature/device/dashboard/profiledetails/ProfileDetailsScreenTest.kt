package app.geeflow.presentation.feature.device.dashboard.profiledetails

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.RoastLevel
import geeflow.shared.core.ui.generated.resources.common_confirm
import geeflow.shared.core.ui.generated.resources.common_go_back
import geeflow.shared.core.ui.generated.resources.common_save
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_coffee
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_discard_message
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_dose
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_notes
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_rating
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_level
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_light
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_ultra_light
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roast_unspecified
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_brewing
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_target_yield
import geeflow.shared.feature.device.dashboard.generated.resources.profile_remote_pin
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@OptIn(ExperimentalTestApi::class)
class ProfileDetailsScreenTest {
    @Test
    fun `when editing a locked profile then the reason is visible above the editable fields`() = runDesktopComposeUiTest {
        val message = getString(Res.string.profile_remote_pin)

        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    initial = ProfileDetails("Shot", "", CoffeeMetadata()),
                    onSave = {},
                    onClose = {},
                    snackbar = SnackbarHostState(),
                    programLocked = true,
                )
            }
        }

        onNodeWithText(message).assertIsDisplayed()
    }

    @Test
    fun `when dose or target yield changes then the displayed brew ratio follows the draft`() = runDesktopComposeUiTest {
        val doseLabel = getString(Res.string.profile_details_dose)
        val brewingLabel = getString(Res.string.profile_details_section_brewing)
        val yieldLabel = getString(Res.string.profile_details_target_yield)
        val coffee = CoffeeMetadata(doseGrams = 18.0, targetYieldGrams = 36.0)
        setContent {
            MaterialTheme {
                ProfileDetailsContent(ProfileDetails("Shot", "", coffee), {}, {}, SnackbarHostState())
            }
        }

        onNodeWithText(brewingLabel).performScrollTo()
        val title = onNodeWithText(brewingLabel).fetchSemanticsNode().boundsInRoot
        val ratio = onNodeWithText("1:2").fetchSemanticsNode().boundsInRoot

        assertTrue(ratio.left > title.right)
        assertEquals(title.center.y, ratio.center.y, 1f)

        onNodeWithText(doseLabel).performScrollTo().performTextReplacement("18,5")

        onNodeWithText("1:1.95").assertExists()

        onNodeWithText(yieldLabel).performScrollTo().performTextReplacement("46.25")

        onNodeWithText("1:2.5").assertExists()

        onNodeWithText(doseLabel).performScrollTo().performTextReplacement("0")

        onNodeWithText("1:2.5").assertDoesNotExist()
        onNodeWithText("—").assertExists()
    }

    @Test
    fun `when only dose formatting changes then save stays hidden`() = runDesktopComposeUiTest {
        val label = getString(Res.string.profile_details_dose)
        val save = getString(CoreRes.string.common_save)
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "", CoffeeMetadata(doseGrams = 18.0)),
                    {},
                    {},
                    SnackbarHostState(),
                )
            }
        }

        onNodeWithText(label).performScrollTo().performTextReplacement("18,0")

        onNodeWithText(save).assertDoesNotExist()
    }

    @Test
    fun `when coffee and comma dose are entered then save returns the edited details`() = runDesktopComposeUiTest {
        val coffeeLabel = runBlocking { getString(Res.string.profile_details_coffee) }
        val doseLabel = runBlocking { getString(Res.string.profile_details_dose) }
        val saveLabel = runBlocking { getString(CoreRes.string.common_save) }
        val ratingLabel = getString(Res.string.profile_details_rating)
        val confirmLabel = getString(CoreRes.string.common_confirm)
        var saved: ProfileDetails? = null
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "Description", CoffeeMetadata()),
                    { saved = it },
                    {},
                    SnackbarHostState()
                )
            }
        }

        onNodeWithText(coffeeLabel).performScrollTo().performTextReplacement("Guji")
        onNodeWithText(doseLabel).performScrollTo().performTextReplacement("18,5")
        onNodeWithText(ratingLabel).performScrollTo().performClick()
        onNodeWithText("4").performClick()
        onNodeWithText(".").performClick()
        onNodeWithText("5").performClick()
        onNodeWithContentDescription(confirmLabel).performClick()
        onNodeWithText(saveLabel).performClick()

        runOnIdle {
            assertEquals("Guji", saved?.coffee?.coffeeName)
            assertEquals(18.5, saved?.coffee?.doseGrams)
            assertEquals("Description", saved?.description)
            assertEquals(4.5, saved?.coffee?.rating)
        }
    }

    @Test
    fun `when roast level is chosen then save includes it`() = runDesktopComposeUiTest {
        val roastLabel = getString(Res.string.profile_details_roast_level)
        val lightLabel = getString(Res.string.profile_details_roast_light)
        val ultraLightLabel = getString(Res.string.profile_details_roast_ultra_light)
        val saveLabel = getString(CoreRes.string.common_save)
        var saved: ProfileDetails? = null
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "", CoffeeMetadata()),
                    { saved = it },
                    {},
                    SnackbarHostState(),
                )
            }
        }

        onNodeWithText(roastLabel).performScrollTo().performClick()
        onNodeWithText(lightLabel).assertIsDisplayed()
        onNodeWithText(ultraLightLabel).performClick()
        onNodeWithText(saveLabel).performClick()

        runOnIdle { assertEquals(RoastLevel.UltraLight, saved?.coffee?.roastLevel) }
    }

    @Test
    fun `when roast level is cleared then save removes it`() = runDesktopComposeUiTest {
        val roastLabel = getString(Res.string.profile_details_roast_level)
        val unspecified = getString(Res.string.profile_details_roast_unspecified)
        val saveLabel = getString(CoreRes.string.common_save)
        var saved: ProfileDetails? = null
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "", CoffeeMetadata(roastLevel = RoastLevel.Dark)),
                    { saved = it },
                    {},
                    SnackbarHostState(),
                )
            }
        }

        onNodeWithText(roastLabel).performScrollTo().performClick()
        onNodeWithText(unspecified).performClick()
        onNodeWithText(saveLabel).performClick()

        runOnIdle { assertEquals(CoffeeMetadata(), saved?.coffee) }
    }

    @Test
    fun `when rating is set to zero then save resets the rating`() = runDesktopComposeUiTest {
        val ratingLabel = getString(Res.string.profile_details_rating)
        val confirmLabel = getString(CoreRes.string.common_confirm)
        val saveLabel = getString(CoreRes.string.common_save)
        var saved: ProfileDetails? = null
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "", CoffeeMetadata(rating = 4.5)),
                    { saved = it },
                    {},
                    SnackbarHostState(),
                )
            }
        }

        onNodeWithText(ratingLabel).performScrollTo().performClick()
        onNode(hasText("0") and hasClickAction()).performClick()
        onNodeWithContentDescription(confirmLabel).performClick()
        onNodeWithText(saveLabel).performClick()

        runOnIdle { assertEquals(0.0, saved?.coffee?.rating) }
    }

    @Test
    fun `when edits are reverted then save FAB disappears`() = runDesktopComposeUiTest {
        val coffeeLabel = getString(Res.string.profile_details_coffee)
        val saveLabel = getString(CoreRes.string.common_save)
        setContent {
            MaterialTheme {
                ProfileDetailsContent(ProfileDetails("Shot", "", CoffeeMetadata()), {}, {}, SnackbarHostState())
            }
        }
        onNodeWithText(saveLabel).assertDoesNotExist()

        onNodeWithText(coffeeLabel).performScrollTo().performTextReplacement("Guji")
        waitForIdle()

        onNodeWithText(saveLabel).assertIsDisplayed()

        onNodeWithText(coffeeLabel).performTextReplacement("")
        waitForIdle()

        onNodeWithText(saveLabel).assertDoesNotExist()
    }

    @Test
    fun `when target yield is invalid then save is disabled`() = runDesktopComposeUiTest {
        val yieldLabel = runBlocking { getString(Res.string.profile_details_target_yield) }
        val saveLabel = runBlocking { getString(CoreRes.string.common_save) }
        setContent {
            MaterialTheme {
                ProfileDetailsContent(ProfileDetails("Shot", "", CoffeeMetadata()), {}, {}, SnackbarHostState())
            }
        }

        onNodeWithText(yieldLabel).performScrollTo().performTextReplacement("-5")

        onNodeWithText(saveLabel).assertIsNotEnabled()
    }

    @Test
    fun `when leaving edited details then user must confirm discarding before closing`() = runDesktopComposeUiTest {
        val coffeeLabel = runBlocking { getString(Res.string.profile_details_coffee) }
        val backLabel = runBlocking { getString(CoreRes.string.common_go_back) }
        val discardMessage = runBlocking { getString(Res.string.profile_details_discard_message) }
        var closed = false
        setContent {
            MaterialTheme {
                ProfileDetailsContent(
                    ProfileDetails("Shot", "", CoffeeMetadata()),
                    {},
                    { closed = true },
                    SnackbarHostState(),
                )
            }
        }

        onNodeWithText(coffeeLabel).performScrollTo().performTextReplacement("Guji")
        onNodeWithContentDescription(backLabel).performClick()

        onNodeWithText(discardMessage).assertExists()
        runOnIdle { assertEquals(false, closed) }
    }

    @Test
    fun `when compact form scrolls to the end then notes clear the FAB and content uses the full viewport`() =
        runDesktopComposeUiTest(width = 400, height = 800) {
            val notesLabel = getString(Res.string.profile_details_notes)
            val ratingLabel = getString(Res.string.profile_details_rating)
            val saveLabel = getString(CoreRes.string.common_save)
            setContent {
                MaterialTheme {
                    ProfileDetailsContent(
                        ProfileDetails("Shot", "", CoffeeMetadata(notes = "Sweet and balanced")),
                        {},
                        {},
                        SnackbarHostState(),
                    )
                }
            }
            onNodeWithText(notesLabel).performScrollTo().performTextReplacement("Updated note")
            val scroll = onNode(hasScrollAction() and hasAnyDescendant(hasText(ratingLabel)))
            val viewport = scroll.fetchSemanticsNode().boundsInRoot
            val root = onRoot().fetchSemanticsNode().boundsInRoot

            scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
            waitForIdle()
            val notes = onNodeWithText(notesLabel).fetchSemanticsNode().boundsInRoot
            val save = onNodeWithText(saveLabel).fetchSemanticsNode().boundsInRoot
            val ratingRow = onNodeWithText(ratingLabel).fetchSemanticsNode().boundsInRoot

            assertEquals(root.top, viewport.top)
            assertEquals(root.bottom, viewport.bottom)
            assertTrue(notes.bottom < save.top)
            assertTrue(ratingRow.bottom < save.top)
            assertEquals(notes.left, ratingRow.left)
            assertEquals(notes.right, ratingRow.right)
            onNodeWithText(notesLabel).assertIsDisplayed()
        }
}
