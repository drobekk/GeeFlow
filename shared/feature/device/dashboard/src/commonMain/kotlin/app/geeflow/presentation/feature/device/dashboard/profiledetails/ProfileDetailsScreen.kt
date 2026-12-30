package app.geeflow.presentation.feature.device.dashboard.profiledetails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.geeflow.data.brew.model.CoffeeMetadata
import app.geeflow.data.brew.model.MAX_COFFEE_RATING
import app.geeflow.data.brew.model.RoastLevel
import app.geeflow.navigation.Navigator
import app.geeflow.navigation.NavigatorEffect
import app.geeflow.ui.EventsDispatcher
import app.geeflow.ui.components.GeeFlowActionFab
import app.geeflow.ui.components.GeeFlowActionFabPadding
import app.geeflow.ui.components.GeeFlowOutlinedTextField
import app.geeflow.ui.components.GeeFlowScaffold
import app.geeflow.ui.components.GeeFlowValueListItem
import app.geeflow.ui.theme.GeeFlowTheme
import geeflow.shared.core.ui.generated.resources.common_apply
import geeflow.shared.core.ui.generated.resources.common_cancel
import geeflow.shared.core.ui.generated.resources.common_save
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_brew_ratio
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_coffee
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_discard
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_discard_message
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_dose
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_grinder
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_grinder_setting
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_notes
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_positive_number
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_rating
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_rating_description
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_roaster
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_beans
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_brewing
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_general
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_grinding
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_section_taste
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_target_time
import geeflow.shared.feature.device.dashboard.generated.resources.profile_details_target_yield
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_details_description
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_details_name
import geeflow.shared.feature.device.dashboard.generated.resources.profile_editor_details_title
import geeflow.shared.feature.device.dashboard.generated.resources.profile_remote_pin
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Composable
internal fun ProfileDetailsScreen(
    viewModel: ProfileDetailsViewModel,
    navigator: Navigator,
    programLocked: Boolean = false,
) {
    val state by viewModel.viewState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    NavigatorEffect(navigator, viewModel.navEvent)
    EventsDispatcher(viewModel.events) { message ->
        scope.launch { snackbar.showSnackbar(message) }
    }
    state.initial?.let { initial ->
        ProfileDetailsContent(
            initial = initial,
            onSave = viewModel::save,
            onClose = viewModel::navigateBack,
            snackbar = snackbar,
            saving = state.saving,
            isNewProfile = state.isNewProfile,
            suggestions = state.suggestions,
            programLocked = programLocked,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileDetailsContent(
    initial: ProfileDetails,
    onSave: (ProfileDetails) -> Unit,
    onClose: () -> Unit,
    snackbar: SnackbarHostState,
    saving: Boolean = false,
    isNewProfile: Boolean = false,
    suggestions: ProfileSuggestions = ProfileSuggestions(),
    programLocked: Boolean = false,
) {
    val name = rememberTextFieldState(initial.name)
    val description = rememberTextFieldState(initial.description)
    val coffee = rememberTextFieldState(initial.coffee.coffeeName)
    val roaster = rememberTextFieldState(initial.coffee.roaster)
    val dose = rememberTextFieldState(initial.coffee.doseGrams.coffeeQuantityText())
    val targetYield = rememberTextFieldState(initial.coffee.targetYieldGrams.coffeeQuantityText())
    val time = rememberTextFieldState(initial.coffee.targetTimeSeconds.coffeeQuantityText())
    val grinder = rememberTextFieldState(initial.coffee.grinderModel)
    val setting = rememberTextFieldState(initial.coffee.grinderSetting)
    val notes = rememberTextFieldState(initial.coffee.notes)
    var roastLevelName by rememberSaveable { mutableStateOf(initial.coffee.roastLevel?.name) }
    val roastLevel = RoastLevel.entries.firstOrNull { it.name == roastLevelName }
    var rating by rememberSaveable { mutableStateOf(initial.coffee.rating) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val numericFields = listOf(dose, targetYield, time)
    val valid = name.text.isNotBlank() && numericFields.all {
        it.text.isBlank() || it.text.toString().coffeeQuantity() != null
    }
    val draft = ProfileDetails(
        name = name.text.toString().trim(),
        description = description.text.toString(),
        coffee = CoffeeMetadata(
            coffeeName = coffee.text.toString(),
            roaster = roaster.text.toString(),
            doseGrams = dose.text.toString().coffeeQuantity(),
            targetYieldGrams = targetYield.text.toString().coffeeQuantity(),
            targetTimeSeconds = time.text.toString().coffeeQuantity(),
            grinderModel = grinder.text.toString(),
            grinderSetting = setting.text.toString(),
            rating = rating,
            notes = notes.text.toString(),
            roastLevel = roastLevel,
        ),
    )
    val dirty = !valid || draft != initial
    val close = {
        if (!saving) {
            if (dirty) confirmDiscard = true else onClose()
        }
    }
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { close() }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(Res.string.profile_details_discard)) },
            text = { Text(stringResource(Res.string.profile_details_discard_message)) },
            confirmButton = {
                TextButton(onClick = onClose) { Text(stringResource(Res.string.profile_details_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(CoreRes.string.common_cancel)) }
            },
        )
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    GeeFlowScaffold(
        title = stringResource(Res.string.profile_editor_details_title),
        navIconClick = close,
        snackbarHost = { SnackbarHost(snackbar) },
        scrollBehavior = scrollBehavior,
        floatingActionButton = {
            GeeFlowActionFab(
                text = stringResource(if (isNewProfile) CoreRes.string.common_apply else CoreRes.string.common_save),
                loading = saving,
                visible = dirty || saving,
                enabled = valid,
                onClick = { onSave(draft) },
            )
        },
        modifier = Modifier.imePadding(),
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(bottom = GeeFlowActionFabPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileSections(
                general = {
                    DetailsSection(stringResource(Res.string.profile_details_section_general)) {
                        if (programLocked) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null)
                                    Text(
                                        text = stringResource(Res.string.profile_remote_pin),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                        DetailsField(name, stringResource(Res.string.profile_editor_details_name), saving)
                        DetailsField(
                            description,
                            stringResource(Res.string.profile_editor_details_description),
                            saving,
                            multiline = true,
                        )
                    }
                },
                beans = {
                    DetailsSection(stringResource(Res.string.profile_details_section_beans)) {
                        DetailsField(coffee, stringResource(Res.string.profile_details_coffee), saving)
                        ProfileSuggestionField(
                            state = roaster,
                            label = stringResource(Res.string.profile_details_roaster),
                            suggestions = suggestions.roasters,
                            enabled = !saving,
                        )
                        RoastLevelPicker(roastLevel, enabled = !saving, onSelected = { roastLevelName = it?.name })
                    }
                },
                brewing = {
                    DetailsSection(
                        title = stringResource(Res.string.profile_details_section_brewing),
                        trailingContent = { BrewRatio(draft.coffee.brewRatioText()) },
                    ) {
                        DetailsField(dose, stringResource(Res.string.profile_details_dose), saving, numeric = true)
                        DetailsField(targetYield, stringResource(Res.string.profile_details_target_yield), saving, numeric = true)
                        DetailsField(time, stringResource(Res.string.profile_details_target_time), saving, numeric = true)
                    }
                },
                grinding = {
                    DetailsSection(stringResource(Res.string.profile_details_section_grinding)) {
                        ProfileSuggestionField(
                            state = grinder,
                            label = stringResource(Res.string.profile_details_grinder),
                            suggestions = suggestions.grinders,
                            enabled = !saving,
                        )
                        DetailsField(setting, stringResource(Res.string.profile_details_grinder_setting), saving)
                    }
                },
                taste = {
                    DetailsSection(stringResource(Res.string.profile_details_section_taste)) {
                        DetailsField(notes, stringResource(Res.string.profile_details_notes), saving, multiline = true)
                        CoffeeRating(rating, enabled = !saving, onRating = { rating = it })
                    }
                },
            )
        }
    }
}

@Composable
private fun ProfileSections(
    general: @Composable () -> Unit,
    beans: @Composable () -> Unit,
    brewing: @Composable () -> Unit,
    grinding: @Composable () -> Unit,
    taste: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.widthIn(max = 1440.dp).fillMaxWidth()) {
        val paneWidth = maxWidth
        val horizontal = if (paneWidth < 720.dp) 24.dp else GeeFlowTheme.spacing.contentHorizontal
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal, GeeFlowTheme.spacing.contentVertical),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            when {
                paneWidth >= 1024.dp -> {
                    SectionColumn(Modifier.weight(1f), general, taste)
                    SectionColumn(Modifier.weight(1f), beans, grinding)
                    SectionColumn(Modifier.weight(1f), brewing)
                }
                paneWidth >= 600.dp -> {
                    SectionColumn(Modifier.weight(1f), general, beans, grinding)
                    SectionColumn(Modifier.weight(1f), brewing, taste)
                }
                else -> SectionColumn(Modifier.weight(1f), general, beans, brewing, grinding, taste)
            }
        }
    }
}

@Composable
private fun SectionColumn(modifier: Modifier, vararg sections: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        sections.forEachIndexed { index, section ->
            if (index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            section()
        }
    }
}

@Composable
private fun DetailsSection(
    title: String,
    trailingContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            trailingContent?.invoke()
        }
        content()
    }
}

@Composable
private fun DetailsField(
    state: TextFieldState,
    label: String,
    saving: Boolean,
    numeric: Boolean = false,
    multiline: Boolean = false,
) {
    Column {
        GeeFlowOutlinedTextField(
            state = state,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !saving,
            lineLimits = if (multiline) {
                TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 8)
            } else {
                TextFieldLineLimits.SingleLine
            },
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
        )
        if (numeric && state.text.isNotBlank() && state.text.toString().coffeeQuantity() == null) {
            Text(
                stringResource(Res.string.profile_details_positive_number),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun BrewRatio(value: String?) {
    val label = stringResource(Res.string.profile_details_brew_ratio)
    val ratio = value ?: "—"
    Text(
        text = ratio,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { contentDescription = "$label $ratio" },
    )
}

@Composable
private fun CoffeeRating(rating: Double, enabled: Boolean, onRating: (Double) -> Unit) {
    GeeFlowValueListItem(
        title = stringResource(Res.string.profile_details_rating),
        subtitle = stringResource(Res.string.profile_details_rating_description),
        value = "${rating.coffeeQuantityText()} / $MAX_COFFEE_RATING",
        valueRange = 0f..MAX_COFFEE_RATING.toFloat(),
        allowDecimal = true,
        unit = "/ $MAX_COFFEE_RATING",
        enabled = enabled,
        onValueConfirmed = { onRating(it.toDouble()) },
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
