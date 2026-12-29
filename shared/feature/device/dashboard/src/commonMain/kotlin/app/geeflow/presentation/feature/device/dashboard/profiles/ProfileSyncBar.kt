package app.geeflow.presentation.feature.device.dashboard.profiles

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.geeflow.domain.brew.SyncResult
import app.geeflow.ui.LastSync
import app.geeflow.ui.theme.GeeFlowComponentPreview
import app.geeflow.ui.theme.GeeFlowPreviewWrapper
import geeflow.shared.core.ui.generated.resources.Res
import geeflow.shared.core.ui.generated.resources.dav_error
import geeflow.shared.core.ui.generated.resources.dav_refresh
import geeflow.shared.core.ui.generated.resources.dav_success
import geeflow.shared.core.ui.generated.resources.profile_limit_exceeded
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProfileSyncBar(
    lastSyncMillis: Long?,
    status: SyncResult?,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .syncBarBackground(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LastSync(
            timestampMillis = lastSyncMillis,
            modifier = Modifier.weight(1f),
            compact = true,
        )

        RefreshButton(
            status = status,
            onRefresh = onRefresh,
        )
    }
}

private fun Modifier.syncBarBackground(color: Color): Modifier = drawWithCache {
    val radius = 12.dp.toPx()
    val bottom = size.height
    val width = size.width

    val outline = Path().apply {
        moveTo(0f, 0f)
        lineTo(width, 0f)
        lineTo(width, bottom + radius)
        quadraticTo(width, bottom, width - radius, bottom)
        lineTo(radius, bottom)
        quadraticTo(0f, bottom, 0f, bottom + radius)
        close()
    }

    onDrawBehind { drawPath(outline, color) }
}

@Composable
private fun RefreshButton(
    status: SyncResult?,
    onRefresh: () -> Unit,
) {
    val currentStatus by rememberUpdatedState(status)
    var feedback by remember { mutableStateOf<SyncResult?>(null) }

    LaunchedEffect(status) {
        if (status == SyncResult.Running) feedback = status
    }

    LaunchedEffect(feedback) {
        when (feedback) {
            null -> Unit
            SyncResult.Running -> {
                delay(RotationMillis.toLong())
                feedback = snapshotFlow { currentStatus }.first { it != SyncResult.Running }
            }
            else -> {
                delay(ResultMillis)
                feedback = null
            }
        }
    }

    val spinning = feedback == SyncResult.Running || status == SyncResult.Running

    RefreshIconButton(
        spinning = spinning,
        result = feedback.takeUnless { spinning },
        onRefresh = {
            feedback = SyncResult.Running
            onRefresh()
        },
    )
}

@Composable
private fun RefreshIconButton(
    spinning: Boolean,
    result: SyncResult?,
    onRefresh: () -> Unit,
) {
    val description = when (result) {
        null -> null
        SyncResult.Success -> stringResource(Res.string.dav_success)
        SyncResult.TooLarge -> stringResource(Res.string.profile_limit_exceeded)
        else -> stringResource(Res.string.dav_error)
    }

    IconButton(
        onClick = onRefresh,
        enabled = !spinning,
        modifier = Modifier
            .size(36.dp)
            .semantics {
                if (description != null) stateDescription = description
            },
    ) {
        Icon(
            imageVector = when (result) {
                null -> Icons.Default.Refresh
                SyncResult.Success -> Icons.Default.Check
                else -> Icons.Default.Error
            },
            tint = when (result) {
                null -> LocalContentColor.current
                SyncResult.Success -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.error
            },
            contentDescription = stringResource(Res.string.dav_refresh),
            modifier = Modifier.size(20.dp).refreshRotation(spinning),
        )
    }
}

@Composable
private fun Modifier.refreshRotation(refreshing: Boolean): Modifier {
    if (!refreshing) return this

    val rotation = rememberInfiniteTransition(label = "Profile sync").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = RotationMillis, easing = LinearEasing)),
        label = "Refresh rotation",
    )

    return graphicsLayer { rotationZ = rotation.value }
}

private const val RotationMillis = 800
private const val ResultMillis = 1500L

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun ProfileSyncBarPreview() {
    Box(modifier = Modifier.width(235.dp).padding(bottom = 12.dp)) {
        ProfileSyncBar(
            lastSyncMillis = 1_798_480_000_000L,
            status = null,
            onRefresh = {},
        )
    }
}

@PreviewWrapper(GeeFlowPreviewWrapper::class)
@Composable
@GeeFlowComponentPreview
private fun RefreshResultsPreview() {
    Row {
        RefreshIconButton(spinning = false, result = SyncResult.Success, onRefresh = {})
        RefreshIconButton(spinning = false, result = SyncResult.Unavailable, onRefresh = {})
    }
}
