package app.geeflow.presentation.feature.device.dashboard.profiledetails

import app.geeflow.data.brew.model.BrewProfile
import app.geeflow.data.brew.model.BrewProgram
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.device.model.ProfileExecution
import app.geeflow.data.device.model.ProfileSupport
import app.geeflow.domain.brew.usecase.GetBrewProfileUseCase
import app.geeflow.domain.brew.usecase.GetProfileEditAccessUseCase
import app.geeflow.domain.brew.usecase.ObserveUserProfilesUseCase
import app.geeflow.domain.brew.usecase.ProfileEditAccess
import app.geeflow.domain.brew.usecase.SaveProfileDetailsUseCase
import app.geeflow.domain.device.usecase.GetProfileSupportUseCase
import app.geeflow.presentation.feature.device.dashboard.ProfileEditor
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ProfileEditorSession
import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileDetailsViewModelTest {
    private val saveDetails = mockk<SaveProfileDetailsUseCase>(relaxUnitFun = true)
    private val getProfile = mockk<GetBrewProfileUseCase>()
    private val support = mockk<GetProfileSupportUseCase>()
    private val profiles = mockk<ObserveUserProfilesUseCase>()
    private val details = ProfileDetails("Bloom", "Morning", CoffeeMetadata(roaster = "Zen", grinderModel = "Ode"))

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { profiles() } returns emptyFlow()
        every { support(any(), any()) } returns ProfileSupport(ProfileExecution.Native, emptyList())
        every { getProfile(3) } returns BrewProfile(3, 1, "Original", "", program = BrewProgram.Phases(emptyList()))
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `when editing an existing profile then saving details persists them and keeps pending steps`() {
        val session = session(3)
        val step = Step(0, StepType.Pressure, 10, 7f)
        session.saveStep(step)
        val editor = editor(session)

        editor.save(details)
        val draft = session.draft.value

        assertFalse(editor.viewState.value.isNewProfile)
        coVerify(exactly = 1) { saveDetails(3, details.name, details.description, details.coffee) }
        assertEquals(details, draft.details)
        assertEquals(listOf(step), draft.steps)
    }

    @Test
    fun `when creating a profile then applying details only updates the draft`() {
        val session = session(null)
        val editor = editor(session)

        editor.save(details)
        val draft = session.draft.value

        assertTrue(editor.viewState.value.isNewProfile)
        coVerify(exactly = 0) { saveDetails(any(), any(), any(), any()) }
        assertEquals(details, draft.details)
    }

    private fun session(id: Long?) = ProfileEditorSession(
        args = ProfileEditor(1, id),
        defaultName = "New",
        getBrewProfile = getProfile,
        getProfileSupport = support,
        getDeviceConstraints = mockk(),
        getProfilingCapabilities = mockk(),
    )

    private fun editor(session: ProfileEditorSession) = ProfileDetailsViewModel(
        source = ProfileDetailsSource.Draft(session),
        editAccess = mockk<GetProfileEditAccessUseCase> {
            every { this@mockk(any(), any()) } returns ProfileEditAccess.Unpinned
        },
        saveDetails = saveDetails,
        getSelectedUser = mockk(),
        getBrewProfile = getProfile,
        observeUserProfiles = profiles,
    )
}
