package app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.geeflow.data.brew.model.BrewMetric
import app.geeflow.data.brew.model.ConditionOperator
import app.geeflow.data.brew.model.ExitCondition
import app.geeflow.data.brew.model.MeasurementScope
import app.geeflow.data.brew.model.PhaseRamp
import app.geeflow.data.brew.model.PressureLocation
import app.geeflow.data.brew.model.RampStart
import app.geeflow.data.brew.model.RampStyle
import app.geeflow.data.brew.model.ThresholdComparison
import app.geeflow.data.device.model.NativeProfilingCapabilities
import app.geeflow.data.device.model.ProfilingCapabilities
import app.geeflow.data.device.model.TargetRange
import app.geeflow.navigation.Navigator
import app.geeflow.navigation.NavigatorEffect
import app.geeflow.presentation.feature.device.dashboard.profileeditor.ExperimentButton
import app.geeflow.presentation.feature.device.dashboard.profileeditor.Step
import app.geeflow.presentation.feature.device.dashboard.profileeditor.StepType
import app.geeflow.presentation.feature.device.dashboard.profileeditor.color
import app.geeflow.presentation.feature.device.dashboard.profileeditor.conditionLabel
import app.geeflow.presentation.feature.device.dashboard.profileeditor.enumLabel
import app.geeflow.presentation.feature.device.dashboard.profileeditor.icon
import app.geeflow.presentation.feature.device.dashboard.profileeditor.label
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEffect.ExplainControlLock
import app.geeflow.presentation.feature.device.dashboard.profileeditor.stepeditor.StepEditorEffect.ExplainExperimental
import app.geeflow.ui.EventsDispatcher
import app.geeflow.ui.GeeFlowInsets
import app.geeflow.ui.components.GeeFlowSlider
import app.geeflow.ui.components.VerticalSpacer
import app.geeflow.ui.icons.GeeFlowIcon
import app.geeflow.ui.icons.LessThanOrEqual
import app.geeflow.ui.icons.MoreThanOrEqual
import app.geeflow.ui.isWidthExpanded
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import app.geeflow.ui.theme.GeeFlowScreenPreview
import geeflow.shared.core.ui.generated.resources.common_go_back
import geeflow.shared.core.ui.generated.resources.common_ok
import geeflow.shared.core.ui.generated.resources.common_save
import geeflow.shared.feature.device.dashboard.generated.resources.Res
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_add_condition
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_measurement
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_ramp
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_ramp_duration
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_remove_condition
import geeflow.shared.feature.device.dashboard.generated.resources.experimental_start_from
import geeflow.shared.feature.device.dashboard.generated.resources.profile_experimental_info
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_condition_and
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_condition_or
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_conditions
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_control_locked
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_default_name
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_pause_hint
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_pump_control
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_rename
import geeflow.shared.feature.device.dashboard.generated.resources.step_editor_time_limit
import geeflow.shared.feature.device.dashboard.generated.resources.step_unit_flow
import geeflow.shared.feature.device.dashboard.generated.resources.step_unit_pressure
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import geeflow.shared.core.ui.generated.resources.Res as CoreRes

@Composable
internal fun StepEditorScreen(
    viewModel: StepEditorViewModel,
    navigator: Navigator,
) {
    val state by viewModel.viewState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val explanation = stringResource(Res.string.profile_experimental_info)
    val lockExplanation = stringResource(Res.string.step_editor_control_locked)
    val ok = stringResource(CoreRes.string.common_ok)

    NavigatorEffect(navigator, viewModel.navEvent)
    EventsDispatcher(viewModel.events) { event ->
        when (event) {
            is ExplainExperimental -> scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(explanation, actionLabel = ok, duration = SnackbarDuration.Indefinite)
            }

            is ExplainControlLock -> scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(lockExplanation, actionLabel = ok, duration = SnackbarDuration.Indefinite)
            }
        }
    }
    state?.let { StepEditorContent(state = it, snackbar = snackbar, onEvent = viewModel::handleEvent) }
}

@Composable
internal fun StepEditorContent(
    state: StepEditorViewState,
    snackbar: SnackbarHostState,
    onEvent: (StepEditorEvent) -> Unit,
) {
    val title = state.name.ifBlank { stringResource(Res.string.step_editor_default_name, state.stepNumber) }
    when (val dialog = state.dialog) {
        is StepEditorDialog.Rename -> RenameStepDialog(name = title, onEvent = onEvent)
        is StepEditorDialog.Input -> StepInputDialog(input = dialog, onEvent = onEvent)
        null -> Unit
    }
    Scaffold(
        contentWindowInsets = GeeFlowInsets.content,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(GeeFlowInsets.top)
                    .padding(
                        horizontal = 12.dp,
                        vertical = 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = { onEvent(StepEditorEvent.Cancel) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(CoreRes.string.common_go_back),
                    )
                }
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { onEvent(StepEditorEvent.RenameClicked) }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(Res.string.step_editor_rename),
                        )
                    }
                }
                if (state.isExperimental) {
                    ExperimentButton(tonal = true, onClick = { onEvent(StepEditorEvent.ExperimentClicked) })
                }
                Button(onClick = { onEvent(StepEditorEvent.Save) }, enabled = state.canSave) {
                    Text(text = stringResource(CoreRes.string.common_save))
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) },
    ) { padding ->
        if (isWidthExpanded()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(2f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    item {
                        ControlPane(
                            state = state,
                            onEvent = onEvent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    conditionItems(
                        state = state,
                        onEvent = onEvent,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                item {
                    ControlPane(
                        state = state,
                        onEvent = onEvent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item { VerticalSpacer(10.dp) }
                conditionItems(
                    state = state,
                    onEvent = onEvent,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlPane(
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
    modifier: Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(Res.string.step_editor_pump_control),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VerticalSpacer(16.dp)
        val types = listOf(StepType.Pressure, StepType.Flow, StepType.Wait)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            types.forEachIndexed { index, type ->
                SegmentedButton(
                    selected = state.type == type,
                    enabled = type in state.availableControls,
                    onClick = { onEvent(StepEditorEvent.TypeChanged(type)) },
                    shape = SegmentedButtonDefaults.itemShape(index, types.size, baseShape = MaterialTheme.shapes.large),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = when (type) {
                            StepType.Pressure, StepType.Flow -> type.color()
                            StepType.Wait -> MaterialTheme.colorScheme.primary
                        },
                        activeContentColor = when (type) {
                            StepType.Pressure -> MaterialTheme.colorScheme.onError
                            StepType.Flow -> MaterialTheme.colorScheme.surface
                            StepType.Wait -> MaterialTheme.colorScheme.onPrimary
                        },
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        activeBorderColor = Color.Transparent,
                        inactiveBorderColor = Color.Transparent,
                    ),
                    border = BorderStroke(0.dp, Color.Transparent),
                    icon = {
                        Icon(
                            imageVector = type.icon(),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                ) {
                    Text(text = type.label())
                }
            }
        }
        VerticalSpacer(24.dp)
        if (state.type != StepType.Wait) {
            GeeFlowSlider(
                value = state.target,
                onValueChange = { onEvent(StepEditorEvent.TargetChanged(it)) },
                valueRange = state.targetRange,
                unit = stringResource(
                    if (state.type == StepType.Pressure) Res.string.step_unit_pressure else Res.string.step_unit_flow,
                ),
                color = state.type.color(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SliderHeight),
                onClick = { onEvent(StepEditorEvent.InputClicked(StepInput.Target)) },
            )
            VerticalSpacer(24.dp)

            RampPane(state, onEvent)
        } else {
            Text(
                text = stringResource(Res.string.step_editor_pause_hint),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
        VerticalSpacer(16.dp)
    }
}

@Composable
private fun RampPane(
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
) {
    Text(
        text = stringResource(Res.string.experimental_ramp),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    VerticalSpacer(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        RampSelector(state = state, onEvent = onEvent, modifier = Modifier.fillMaxWidth())
        AnimatedVisibility(visible = state.ramp.style != RampStyle.Instant) {
            Column {
                EditorField(
                    value = state.ramp.seconds,
                    label = stringResource(Res.string.experimental_ramp_duration),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    onClick = { onEvent(StepEditorEvent.InputClicked(StepInput.RampDuration)) },
                )
                VerticalSpacer(12.dp)
                EditorChoice(
                    title = stringResource(resource = Res.string.experimental_start_from),
                    values = RampStart.entries,
                    selected = state.ramp.start,
                    modifier = Modifier.padding(horizontal = 12.dp),
                    label = { enumLabel(it) },
                    onSelect = { onEvent(StepEditorEvent.RampStartChanged(it)) },
                )
                VerticalSpacer(12.dp)
            }
        }
    }
}

private fun LazyListScope.conditionItems(
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
) {
    item(key = "time-limit-heading") {
        Text(
            text = stringResource(Res.string.step_editor_time_limit),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VerticalSpacer(16.dp)
    }
    item(key = state.timeLimit.id) {
        ConditionTile(
            condition = state.timeLimit,
            state = state,
            onEvent = onEvent,
            modifier = Modifier.fillMaxWidth().animateItem(),
        )
        VerticalSpacer(24.dp)
    }
    item(key = "conditions-heading") {
        ConditionsHeading(state, onEvent)
        VerticalSpacer(24.dp)
    }
    items(items = state.conditions, key = { it.id }) { condition ->
        ConditionTile(
            condition = condition,
            state = state,
            onEvent = onEvent,
            modifier = Modifier.fillMaxWidth().animateItem(),
        )
        VerticalSpacer(16.dp)
    }
    item(key = "add-condition") {
        AddConditionButton(
            onEvent = onEvent,
            enabled = state.canAddCondition,
            modifier = Modifier
                .fillMaxWidth()
                .animateItem(),
        )
    }
}

@Composable
private fun ConditionsHeading(
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.step_editor_conditions),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        FilledTonalButton(
            onClick = { onEvent(StepEditorEvent.ConditionOperatorToggled) },
            modifier = Modifier
                .defaultMinSize(minHeight = 0.dp)
                .height(26.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(
                    if (state.conditionOperator == ConditionOperator.And) {
                        Res.string.step_editor_condition_and
                    } else {
                        Res.string.step_editor_condition_or
                    },
                ),
            )
        }
    }
}

@Composable
private fun ConditionTile(
    condition: ConditionViewState,
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
    modifier: Modifier,
) {
    if (condition.canRemove) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConditionContent(
                condition = condition,
                state = state,
                onEvent = onEvent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            IconButton(
                onClick = { onEvent(StepEditorEvent.ConditionRemoved(condition.id)) },
                modifier = Modifier.align(Alignment.CenterVertically),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.experimental_remove_condition),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    } else {
        ConditionContent(
            condition = condition,
            state = state,
            onEvent = onEvent,
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    }
}

@Composable
private fun ConditionContent(
    condition: ConditionViewState,
    state: StepEditorViewState,
    onEvent: (StepEditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        EditorChoice(
            title = stringResource(Res.string.experimental_measurement),
            values = condition.availableMeasures,
            selected = condition.measure,
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            label = { it.conditionLabel() },
            icon = { it.metric.icon() },
            experimental = { it in state.experimentalMeasures },
            onExplain = { onEvent(StepEditorEvent.ExperimentClicked) },
            onSelect = { onEvent(StepEditorEvent.ConditionMeasureSelected(condition.id, it)) },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (condition.comparison != null) {
                FilledTonalIconButton(
                    onClick = { onEvent(StepEditorEvent.ComparisonToggled(condition.id)) },
                    shape = MaterialTheme.shapes.large,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.fillMaxHeight().width(64.dp),
                ) {
                    AnimatedContent(
                        targetState = condition.comparison,
                        transitionSpec = {
                            (fadeIn() + scaleIn()).togetherWith(fadeOut() + scaleOut())
                        },
                    ) { comparison ->
                        Icon(
                            imageVector = when (comparison) {
                                ThresholdComparison.Above -> GeeFlowIcon.MoreThanOrEqual
                                ThresholdComparison.Below -> GeeFlowIcon.LessThanOrEqual
                            },
                            contentDescription = enumLabel(comparison),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            EditorField(
                value = condition.value,
                label = stringResource(condition.label),
                modifier = Modifier.weight(1f),
                onClick = { onEvent(StepEditorEvent.InputClicked(StepInput.Condition(condition.id))) },
            )
        }
        VerticalSpacer(12.dp)
    }
}

@Composable
private fun AddConditionButton(
    onEvent: (StepEditorEvent) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = { onEvent(StepEditorEvent.ConditionAdded) },
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(Res.string.experimental_add_condition),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowScreenPreview
internal fun StepEditorPreviewContent() {
    val step = Step(
        id = 1,
        type = StepType.Flow,
        timeSec = 10,
        value = 4f,
        phaseName = "Extraction",
        ramp = PhaseRamp(style = RampStyle.EaseIn, durationMillis = 2000),
        exitConditions = listOf(
            ExitCondition(BrewMetric.PhaseTime, ThresholdComparison.Above, 10f),
            ExitCondition(BrewMetric.CupWeight, ThresholdComparison.Above, 10f, MeasurementScope.Step),
        ),
    )
    val context = StepEditorContext(
        step = step,
        capabilities = ProfilingCapabilities(
            native = NativeProfilingCapabilities(
                pressureLocations = setOf(PressureLocation.Pump),
                flow = true,
                pause = true,
                ramps = setOf(RampStyle.Instant),
                exitMetrics = setOf(BrewMetric.PhaseTime),
            ),
            livePressure = mapOf(PressureLocation.Pump to TargetRange(0f, 12f, 0.1f)),
            liveFlow = TargetRange(0f, 12f, 0.1f),
            livePause = true,
            telemetry = setOf(BrewMetric.CupWeight, BrewMetric.PumpFlow, BrewMetric.PumpedVolume),
        ),
        pressureRange = 0f..12f,
        flowRange = 0f..12f,
    )
    StepEditorContent(
        state = step.toDraft().toViewState(StepEditorRules(context)),
        snackbar = remember { SnackbarHostState() },
        onEvent = {},
    )
}

private val SliderHeight = 64.dp
