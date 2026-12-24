package app.geeflow.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Shared save/apply action. Insets and placement belong to the surrounding scaffold. */
@Composable
fun GeeFlowActionFab(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    enabled: Boolean = true,
) = AnimatedVisibility(
    visible = visible,
    enter = slideInVertically { it } + fadeIn(),
    exit = slideOutVertically { it } + fadeOut(),
    modifier = modifier,
) {
    FloatingActionButton(
        onClick = { if (enabled && !loading) onClick() },
        modifier = Modifier
            .alpha(if (enabled) 1f else DisabledAlpha)
            .semantics { if (!enabled || loading) disabled() },
    ) {
        AnimatedContent(targetState = loading, label = "Action button") { isLoading ->
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(horizontal = 24.dp).size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    HorizontalSpacer(8.dp)
                    Text(text)
                }
            }
        }
    }
}

val GeeFlowActionFabPadding = 88.dp
private const val DisabledAlpha = 0.38f
