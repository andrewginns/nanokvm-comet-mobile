package org.nanokvm.mobile.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.ApprovedCoreDestination
import org.nanokvm.mobile.runtime.MicrophoneControls
import org.nanokvm.mobile.runtime.MicrophoneMeter
import org.nanokvm.mobile.runtime.MicrophoneState
import org.nanokvm.mobile.runtime.MicrophoneState.Failure
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

internal class MicrophoneAction(
    val active: Boolean,
    val meter: MicrophoneMeter?,
    val destination: String,
    val label: String,
    val status: String,
    val onClick: () -> Unit,
    val skipConfirmation: Boolean,
    val onSkipConfirmationChange: (Boolean) -> Unit,
    val keysEnabled: Boolean,
    val onKey: (RemoteKey) -> Unit,
) {
    val icon: ImageVector get() = if (active) Icons.Default.MicOff else Icons.Default.Mic
}

/** Consent is specific to the visible, authenticated target. A remembered Android grant alone never starts audio. */
@Composable
internal fun microphoneAction(
    controls: MicrophoneControls,
    destination: ApprovedCoreDestination,
    name: String,
    connected: Boolean,
    skipConfirmation: Boolean,
    onSkipConfirmationChange: (Boolean) -> Unit,
    pasteInProgress: Boolean,
    onKey: (RemoteKey) -> Unit,
    closePanel: () -> Unit,
): MicrophoneAction {
    val current by controls.state.collectAsStateWithLifecycle()
    val state = current
    val meter = (state as? MicrophoneState.Live)?.meter
    val active = state != MicrophoneState.Off && state !is Failure
    var confirm by remember(controls, destination, connected) { mutableStateOf(false) }
    val target = name.ifBlank { destination.authority }
    if (confirm && connected) {
        // Cancelling or switching sessions discards the checkbox along with the dialog.
        var skipNextTime by remember(controls, destination) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.mic_confirm_title, target)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.mic_confirm_body, destination.authority))
                    Row(
                        Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("microphone-skip-confirmation")
                            .toggleable(skipNextTime, role = Role.Checkbox) { skipNextTime = it },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = skipNextTime, onCheckedChange = null)
                        Text(stringResource(R.string.mic_dont_show_again), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = false
                        controls.start(destination)
                        if (skipNextTime) onSkipConfirmationChange(true)
                    },
                    modifier = Modifier.testTag("microphone-confirm"),
                ) { Text(stringResource(R.string.mic_start)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.console_cancel)) }
            },
        )
    }
    if (state is MicrophoneState.PermissionRequest) key(state) {
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            controls.permissionResult(state, it)
        }
        var launched by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(state) {
            if (!launched && controls.state.value === state) {
                launched = true
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    if (state is Failure) {
        val context = LocalContext.current
        val message = when (state) {
            Failure.UsbDisabled -> R.string.mic_usb_disabled
            Failure.UsbApplying -> R.string.mic_usb_applying
            Failure.UsbUnavailable -> R.string.mic_usb_unavailable
            Failure.PermissionDenied -> R.string.mic_permission_denied
            Failure.Capture -> R.string.mic_capture_error
            Failure.Connection -> R.string.mic_connection_error
            Failure.TimedOut -> R.string.mic_timeout
        }
        AlertDialog(
            onDismissRequest = controls::stop,
            title = { Text(stringResource(R.string.mic_off)) },
            text = { Text(stringResource(message), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                if (state == Failure.PermissionDenied) {
                    TextButton(onClick = {
                        // Returning from Android settings must still require a fresh tap.
                        controls.stop()
                        try {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        } catch (_: ActivityNotFoundException) {
                            // The dialog also gives the manual path for custom Android builds.
                        }
                    }) { Text(stringResource(R.string.mic_open_settings)) }
                } else {
                    TextButton(onClick = controls::stop) { Text(stringResource(R.string.console_ok)) }
                }
            },
            dismissButton = {
                if (state == Failure.PermissionDenied) {
                    TextButton(onClick = controls::stop) { Text(stringResource(R.string.console_cancel)) }
                }
            },
        )
    }
    return MicrophoneAction(
        active = active,
        meter = meter,
        destination = target,
        label = stringResource(when {
            meter != null -> R.string.mic_stop
            active -> R.string.mic_cancel
            else -> R.string.mic_send
        }),
        status = stringResource(when (state) {
            is MicrophoneState.Live -> R.string.mic_live
            MicrophoneState.Checking -> R.string.mic_checking
            is MicrophoneState.PermissionRequest -> R.string.mic_permission
            MicrophoneState.Connecting -> R.string.mic_connecting
            else -> R.string.mic_off
        }),
        onClick = {
            closePanel()
            when {
                active -> controls.stop()
                connected && skipConfirmation -> controls.start(destination)
                connected -> confirm = true
            }
        },
        skipConfirmation = skipConfirmation,
        onSkipConfirmationChange = onSkipConfirmationChange,
        keysEnabled = connected && !pasteInProgress,
        onKey = { key ->
            // A completed tap belongs to this exact live sender, even during a quick restart.
            if (meter != null && controls.state.value === state && connected && !pasteInProgress) onKey(key)
        },
    )
}

/** The same quick action becomes a dedicated Stop target while the pan bar stays interactive. */
@Composable
internal fun MicrophoneShortcut(action: MicrophoneAction, showLabel: Boolean) {
    if (!action.active) {
        ConsoleQuickAction(
            icon = action.icon,
            visibleLabel = stringResource(R.string.mic_short).takeIf { showLabel },
            actionDescription = action.label,
            state = action.status,
            onClick = action.onClick,
            tag = "microphone-quick-action",
        )
        return
    }
    MicrophoneControl(action, expanded = showLabel, floating = false)
}

/** Keep the keys out of the pan gesture area and the Stop hit target. */
@Composable
internal fun MicrophoneControl(
    action: MicrophoneAction,
    modifier: Modifier = Modifier,
    expanded: Boolean,
    floating: Boolean = true,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (action.meter != null) MicrophoneKeys(action)
        MicrophoneStop(action, expanded, floating)
    }
}

@Composable
private fun MicrophoneKeys(action: MicrophoneAction) {
    val colors = LocalConsoleColorScheme.current
    Surface(
        shape = CircleShape,
        color = colors.controlSurfaceElevated,
        border = BorderStroke(1.dp, colors.outline),
        shadowElevation = 4.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { action.onKey(RemoteKey.Backspace) },
                enabled = action.keysEnabled,
                modifier = Modifier.size(48.dp).testTag("microphone-backspace"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Backspace,
                    stringResource(R.string.mic_backspace),
                    tint = if (action.keysEnabled) colors.onSurface else colors.onSurfaceMuted,
                )
            }
            VerticalDivider(Modifier.height(20.dp), color = colors.outline)
            IconButton(
                onClick = { action.onKey(RemoteKey.Enter) },
                enabled = action.keysEnabled,
                modifier = Modifier.size(48.dp).testTag("microphone-enter"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardReturn,
                    stringResource(R.string.mic_enter),
                    tint = if (action.keysEnabled) colors.active else colors.onSurfaceMuted,
                )
            }
        }
    }
}

/** Floating fallback keeps the level and stop action available when the pad is hidden. */
@Composable
private fun MicrophoneStop(action: MicrophoneAction, expanded: Boolean, floating: Boolean) {
    val colors = LocalConsoleColorScheme.current
    val meter = action.meter
    val accent = if (meter != null) colors.critical else colors.warning
    val status = stringResource(R.string.mic_status_target, action.status, action.destination)
    val compact = !floating && !expanded
    Surface(
        onClick = action.onClick,
        modifier = Modifier
            .then(if (compact) Modifier.size(48.dp) else Modifier.heightIn(min = 48.dp))
            .testTag("microphone-stop")
            .semantics {
                role = Role.Button
                contentDescription = action.label
                stateDescription = status
                liveRegion = LiveRegionMode.Polite
            },
        shape = if (compact) CircleShape else RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.14f).compositeOver(colors.controlSurface),
        contentColor = accent,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = if (compact) Modifier else Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (floating && meter != null) {
                MicrophoneWaveform(meter, Modifier.width(84.dp).height(32.dp))
            }
            if (expanded) {
                Column(Modifier.weight(1f, fill = false).widthIn(max = 144.dp).clearAndSetSemantics {}) {
                    Text(action.status, style = MaterialTheme.typography.labelLarge, maxLines = 2)
                    Text(
                        action.destination, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface,
                    )
                }
            }
            Box(contentAlignment = Alignment.Center) {
                if (meter == null) {
                    CircularProgressIndicator(Modifier.size(30.dp), color = accent, strokeWidth = 2.dp)
                }
                Icon(
                    if (meter != null) Icons.Default.Stop else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(if (meter != null) 28.dp else 18.dp),
                )
            }
        }
    }
}
