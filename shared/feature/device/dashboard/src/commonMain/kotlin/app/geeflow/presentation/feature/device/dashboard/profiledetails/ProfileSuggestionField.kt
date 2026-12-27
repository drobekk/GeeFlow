package app.geeflow.presentation.feature.device.dashboard.profiledetails

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.geeflow.ui.components.GeeFlowOutlinedTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSuggestionField(
    state: TextFieldState,
    label: String,
    suggestions: List<String>,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    var openedWith by remember { mutableStateOf("") }
    val text = state.text.toString()
    val matches = remember(text, openedWith, suggestions) {
        if (text == openedWith || text.isBlank()) {
            suggestions
        } else {
            suggestions.filter { it.contains(text.trim(), ignoreCase = true) }
        }
    }
    val visible = enabled && expanded && matches.isNotEmpty()
    ExposedDropdownMenuBox(
        expanded = visible,
        onExpandedChange = {
            openedWith = text
            expanded = it
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        GeeFlowOutlinedTextField(
            state = state,
            label = { Text(label) },
            lineLimits = TextFieldLineLimits.SingleLine,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
                .onFocusChanged { if (!it.hasFocus) expanded = false }
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled),
            trailingIcon = if (suggestions.isEmpty()) {
                null
            } else {
                {
                    ExposedDropdownMenuDefaults.TrailingIcon(
                        expanded = visible,
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable, enabled),
                    )
                }
            },
        )
        DropdownMenu(
            expanded = visible,
            onDismissRequest = { expanded = false },
            modifier = Modifier.exposedDropdownSize().heightIn(max = 240.dp),
            properties = PopupProperties(focusable = false),
        ) {
            matches.forEach { suggestion ->
                DropdownMenuItem(
                    text = { Text(suggestion) },
                    onClick = {
                        expanded = false
                        state.setTextAndPlaceCursorAtEnd(suggestion)
                    },
                )
            }
        }
    }
}
