package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.*
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

@Composable
internal fun QuickSettings(
    settings: DesktopSettings,
    update: (DesktopSettings) -> Unit,
    edit: () -> Unit,
) {
    val mac = settings.launcher.mac
    val colors = LocalConsoleColorScheme.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(
            Modifier.fillMaxWidth().testTag("quick-gestures").toggleable(
                value = settings.gestures, role = Role.Switch,
                onValueChange = { update(settings.copy(gestures = it)) },
            ).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.quick_gestures), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(settings.gestures, onCheckedChange = null)
        }
        if (settings.gestures) {
            QuickNote(stringResource(R.string.quick_gesture_help))
            QuickNote(stringResource(R.string.quick_swipe_help,
                stringResource(DesktopAction.Overview.info(mac).title),
                stringResource(DesktopAction.ShowDesktop.info(mac).title)))
        }
        QuickNote(stringResource(R.string.quick_long_press))
        FilledTonalButton(onClick = edit, modifier = Modifier.fillMaxWidth().testTag("quick-customise")) {
            Icon(Icons.Rounded.GridView, null, Modifier.size(20.dp), tint = colors.active)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.quick_directions))
        }
        QuickSection(stringResource(R.string.quick_launch_title))
        Column(Modifier.selectableGroup()) {
            DesktopLauncher.entries.forEach { choice ->
                val selected = settings.launcher == choice
                Row(
                    Modifier.fillMaxWidth().testTag("quick-launcher-" + choice.name).selectable(
                        selected = selected, role = Role.RadioButton,
                        onClick = { if (!selected) update(settings.withLauncher(choice)) },
                    ).heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected, onClick = null)
                    Text(stringResource(choice.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(choice.shortcut.shortcutDisplay(choice.mac), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceMuted)
                }
            }
        }
        if (settings.launcher == DesktopLauncher.CommandPalette || settings.launcher == DesktopLauncher.PowerToysRun) {
            QuickNote(stringResource(R.string.quick_requires_powertoys), warning = true)
        }
        QuickNote(stringResource(if (mac) R.string.quick_mac_help else R.string.quick_win_help))
    }
}

private enum class Kind(val title: Int) {
    Action(R.string.quick_action), Shortcut(R.string.quick_shortcut), App(R.string.quick_app),
}

@Composable
internal fun EditDirection(
    slot: PinchSlot,
    settings: DesktopSettings,
    compact: Boolean,
    assign: (DesktopBinding?) -> Unit,
) {
    val colors = LocalConsoleColorScheme.current
    val current = settings.at(slot)
    val launcher = settings.launcher
    var kind by remember(slot) {
        mutableStateOf(when (current) {
            is DesktopBinding.App -> Kind.App
            is DesktopBinding.Shortcut -> Kind.Shortcut
            else -> Kind.Action
        })
    }
    val resources = LocalResources.current
    val otherActions = remember(launcher, resources) {
        DesktopAction.entries.map(DesktopBinding::BuiltIn)
            .filter { it.validFor(launcher) }
            .map { it.item(resources, launcher) }
    }
    var app by remember { mutableStateOf((current as? DesktopBinding.App)?.name.orEmpty()) }
    var name by remember { mutableStateOf((current as? DesktopBinding.Shortcut)?.name.orEmpty()) }
    var keys by remember { mutableStateOf((current as? DesktopBinding.Shortcut)?.keys.orEmpty()) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = if (compact) 0.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compact || kind == Kind.Action) Row(Modifier.fillMaxWidth().selectableGroup().background(colors.controlSurfaceElevated, RoundedCornerShape(14.dp))) {
            Kind.entries.forEach { option ->
                val selected = option == kind
                Box(
                    Modifier.weight(1f).testTag("quick-type-" + option.name).clip(RoundedCornerShape(14.dp))
                        .selectable(selected, role = Role.Tab) { kind = option }.heightIn(min = 46.dp)
                        .then(if (selected) Modifier.background(colors.active.copy(alpha = 0.15f)) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(option.title), style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.active else colors.onSurfaceMuted)
                }
            }
        }
        val hasOverride = slot in settings.activeSlots
        if (kind == Kind.Action) {
            LazyColumn(Modifier.fillMaxWidth().testTag("quick-action-list")) {
                if (hasOverride) item { ResetDirection { assign(null) } }
                items(otherActions) { item ->
                    QuickRow(item, selected = item.binding == current) { assign(item.binding) }
                }
            }
        } else {
            val isApp = kind == Kind.App
            val binding = if (isApp) DesktopBinding.App(app.trim()) else DesktopBinding.Shortcut(name.trim(), keys.trim())
            val valid = binding.validFor(launcher)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isApp) {
                    val invalid = app.isNotEmpty() && !valid
                    InputLine(app, R.string.quick_run_app, "quick-app", invalid) { app = it }
                    if (invalid) QuickNote(stringResource(R.string.quick_app_invalid), warning = true)
                    QuickNote(stringResource(R.string.quick_app_note, stringResource(launcher.title)))
                } else {
                    InputLine(name, R.string.quick_name, "quick-name",
                        name.length > DesktopBinding.MAX_NAME, ImeAction.Next) { name = it }
                    val invalid = keys.isNotEmpty() && parseDesktopShortcut(keys)?.chords?.isNotEmpty() != true
                    InputLine(keys, R.string.quick_keys, "quick-keys", invalid) { keys = it }
                    if (invalid) QuickNote(stringResource(R.string.quick_key_invalid), warning = true)
                    QuickNote(stringResource(R.string.quick_key_hint))
                }
                Button(onClick = { assign(binding) }, enabled = valid,
                    modifier = Modifier.fillMaxWidth().testTag("quick-save")) {
                    Text(stringResource(R.string.quick_save))
                }
                if (hasOverride) ResetDirection { assign(null) }
            }
        }
    }
}

@Composable
private fun ResetDirection(reset: () -> Unit) {
    TextButton(onClick = reset, modifier = Modifier.fillMaxWidth().testTag("quick-reset")) {
        Text(stringResource(R.string.quick_reset_slot))
    }
}

@Composable
private fun InputLine(
    value: String,
    title: Int,
    tag: String,
    invalid: Boolean,
    action: ImeAction = ImeAction.Done,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = change, modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(stringResource(title)) }, singleLine = true, isError = invalid,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = action),
        shape = RoundedCornerShape(14.dp),
    )
}
