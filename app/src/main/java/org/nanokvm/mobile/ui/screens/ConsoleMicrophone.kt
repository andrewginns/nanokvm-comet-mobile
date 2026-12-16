package org.nanokvm.mobile.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.ApprovedCoreDestination
import org.nanokvm.mobile.runtime.MicrophoneControls
import org.nanokvm.mobile.runtime.MicrophoneState
import org.nanokvm.mobile.runtime.MicrophoneState.Failure

internal class MicrophoneAction(
    val active: Boolean,
    val live: Boolean,
    val destination: String,
    val label: String,
    val status: String,
    val onClick: () -> Unit,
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
    closePanel: () -> Unit,
): MicrophoneAction {
    val current by controls.state.collectAsStateWithLifecycle()
    val state = current
    val live = state == MicrophoneState.Live
    val active = state != MicrophoneState.Off && state !is Failure
    var confirm by remember(controls, destination, connected) { mutableStateOf(false) }
    val target = name.ifBlank { destination.authority }
    if (confirm && connected) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.mic_confirm_title, target)) },
            text = {
                Text(
                    stringResource(R.string.mic_confirm_body, destination.authority),
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = false
                        controls.start(destination)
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
                TextButton(onClick = controls::stop) { Text(stringResource(R.string.console_ok)) }
            },
        )
    }
    return MicrophoneAction(
        active = active,
        live = live,
        destination = target,
        label = stringResource(when {
            live -> R.string.mic_stop
            active -> R.string.mic_cancel
            else -> R.string.mic_send
        }),
        status = stringResource(when (state) {
            MicrophoneState.Live -> R.string.mic_live
            MicrophoneState.Checking -> R.string.mic_checking
            is MicrophoneState.PermissionRequest -> R.string.mic_permission
            else -> R.string.mic_connecting
        }),
        onClick = {
            closePanel()
            if (active) controls.stop() else if (connected) confirm = true
        },
    )
}

/** A single tap ends both capture and transmission, including in immersive and typing layouts. */
@Composable
internal fun MicrophoneStatus(action: MicrophoneAction, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = action.onClick,
        modifier = modifier.heightIn(min = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("microphone-stop"),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (action.live) colors.errorContainer else colors.secondaryContainer,
            contentColor = if (action.live) colors.onErrorContainer else colors.onSecondaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (action.live) Icons.Default.Mic else Icons.Default.Close, contentDescription = action.label)
            Column(Modifier.widthIn(max = 160.dp)) {
                Text(action.status, style = MaterialTheme.typography.labelLarge)
                Text(
                    action.destination,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}
