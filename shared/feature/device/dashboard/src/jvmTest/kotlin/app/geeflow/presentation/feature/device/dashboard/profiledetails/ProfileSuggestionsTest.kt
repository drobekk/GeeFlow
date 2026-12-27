package app.geeflow.presentation.feature.device.dashboard.profiledetails

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.geeflow.data.brew.model.CoffeeMetadata
import geeflow.shared.core.ui.generated.resources.common_save
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_grinder
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roaster
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_beans
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_brewing
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_general
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@OptIn(ExperimentalTestApi::class)
class ProfileSuggestionsTest {
    @Test
    fun `when saved names repeat then each field offers unique trimmed names in alphabetical order`() {
        val coffees = listOf(
            CoffeeMetadata(roaster = " Zen ", grinderModel = " Ode"),
            CoffeeMetadata(roaster = "ZEN", grinderModel = "ode "),
            CoffeeMetadata(roaster = "Atlas", grinderModel = "  "),
            CoffeeMetadata(),
        )

        val suggestions = coffees.toProfileSuggestions()

        assertEquals(listOf("Atlas", "Zen"), suggestions.roasters)
        assertEquals(listOf("Ode"), suggestions.grinders)
    }

    @Test
    fun `when a roaster is selected and a new grinder is typed then both are saved`() =
        runDesktopComposeUiTest(width = 400, height = 800) {
            val roaster = getString(Res.string.profile_details_roaster)
            val grinder = getString(Res.string.profile_details_grinder)
            val save = getString(CoreRes.string.common_save)
            var saved: ProfileDetails? = null
            setContent {
                MaterialTheme {
                    ProfileDetailsContent(
                        initial = ProfileDetails("Shot", "", CoffeeMetadata()),
                        onSave = { saved = it },
                        onClose = {},
                        snackbar = SnackbarHostState(),
                        suggestions = ProfileSuggestions(listOf("Atlas", "Zen"), listOf("Ode")),
                    )
                }
            }

            onNodeWithText(roaster).performScrollTo().performClick()
            onNodeWithText(roaster).performTextReplacement("tL")
            onNodeWithText("Zen").assertDoesNotExist()
            onNodeWithText("Atlas").performClick()
            onNodeWithText(grinder).performScrollTo().performClick()
            onNodeWithText("Ode").performClick()
            onNodeWithText(grinder).performTextReplacement("New grinder")
            onNodeWithText(save).performClick()

            runOnIdle {
                assertEquals("Atlas", saved?.coffee?.roaster)
                assertEquals("New grinder", saved?.coffee?.grinderModel)
            }
        }

    @Test
    fun `when the tablet has room for two columns then beans stay under general and brewing moves right`() =
        checkColumns(width = 760, threeColumns = false)

    @Test
    fun `when the pane is very wide then three sections start side by side`() =
        checkColumns(width = 1500, threeColumns = true)

    private fun checkColumns(width: Int, threeColumns: Boolean) = runDesktopComposeUiTest(width = width, height = 900) {
        val general = getString(Res.string.profile_details_section_general)
        val beans = getString(Res.string.profile_details_section_beans)
        val brewing = getString(Res.string.profile_details_section_brewing)
        setContent {
            MaterialTheme {
                ProfileDetailsContent(ProfileDetails("Shot", "", CoffeeMetadata()), {}, {}, SnackbarHostState())
            }
        }

        val first = onNodeWithText(general).fetchSemanticsNode().boundsInRoot
        val second = onNodeWithText(beans).fetchSemanticsNode().boundsInRoot
        val last = onNodeWithText(brewing).fetchSemanticsNode().boundsInRoot

        assertEquals(first.top, last.top)
        assertTrue(last.left > second.right)
        if (threeColumns) {
            assertEquals(first.top, second.top)
            assertTrue(second.left > first.right)
        } else {
            assertEquals(first.left, second.left)
            assertTrue(second.top > first.bottom)
        }
    }
}
