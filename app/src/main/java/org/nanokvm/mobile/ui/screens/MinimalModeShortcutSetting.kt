package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.KeySequence
import org.nanokvm.mobile.runtime.MinimalModeShortcuts

@Composable
internal fun shortcutSummary(shortcuts: MinimalModeShortcuts): String {
    val none = stringResource(R.string.mic_shortcuts_none)
    return stringResource(
        R.string.mic_shortcuts_summary,
        shortcuts.enter.label.ifEmpty { none },
        shortcuts.exit.label.ifEmpty { none },
    )
}

@Composable
internal fun MinimalModeShortcutSetting(mic: MicrophoneAction) {
    val title = stringResource(R.string.mic_shortcuts_title)
    Row(
        Modifier.fillMaxWidth().testTag("microphone-shortcuts")
            .clickable(role = Role.Button, onClick = mic.onEditShortcuts)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                shortcutSummary(mic.shortcuts),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun MinimalModeShortcutEditor(
    shortcuts: MinimalModeShortcuts,
    onSave: (MinimalModeShortcuts) -> Unit,
    dismiss: () -> Unit,
) {
    var entryText by rememberSaveable { mutableStateOf(shortcuts.enter.label) }
    var exitText by rememberSaveable { mutableStateOf(shortcuts.exit.label) }
    val enter = KeySequence.parse(entryText)
    val exit = KeySequence.parse(exitText)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.mic_shortcuts_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.mic_shortcuts_intro))
                SequenceField(entryText, entry = true, invalid = enter == null) { entryText = it }
                SequenceField(exitText, entry = false, invalid = exit == null) { exitText = it }
                Text(
                    pluralStringResource(
                        R.plurals.mic_shortcuts_format, KeySequence.MAX_CHORDS,
                        KeySequence.MAX_CHORDS, KeySequence.INTERVAL_MS,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = {
                    entryText = MinimalModeShortcuts.Default.enter.label
                    exitText = MinimalModeShortcuts.Default.exit.label
                }) { Text(stringResource(R.string.mic_shortcuts_reset)) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (enter != null && exit != null) {
                        onSave(MinimalModeShortcuts(enter, exit))
                        dismiss()
                    }
                },
                enabled = enter != null && exit != null,
                modifier = Modifier.testTag("microphone-shortcuts-save"),
            ) { Text(stringResource(R.string.mic_shortcuts_save)) }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.console_cancel)) }
        },
    )
}

@Composable
private fun SequenceField(text: String, entry: Boolean, invalid: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(stringResource(if (entry) R.string.mic_shortcuts_enter else R.string.mic_shortcuts_exit)) },
        placeholder = { Text(stringResource(R.string.mic_shortcuts_none)) },
        isError = invalid,
        supportingText = if (invalid) {
            { Text(pluralStringResource(R.plurals.mic_shortcuts_invalid, KeySequence.MAX_CHORDS, KeySequence.MAX_CHORDS)) }
        } else null,
        trailingIcon = if (text.isNotEmpty()) {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(
                        Icons.Default.Close,
                        stringResource(if (entry) R.string.mic_shortcuts_clear_entry else R.string.mic_shortcuts_clear_exit),
                    )
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            autoCorrectEnabled = false,
            imeAction = if (entry) ImeAction.Next else ImeAction.Done,
        ),
        modifier = Modifier.fillMaxWidth().testTag(if (entry) "microphone-shortcuts-entry" else "microphone-shortcuts-exit"),
    )
}
