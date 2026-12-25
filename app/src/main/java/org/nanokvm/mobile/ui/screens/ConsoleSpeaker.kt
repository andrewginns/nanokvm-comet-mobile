package org.nanokvm.mobile.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.ApprovedCoreDestination
import org.nanokvm.mobile.runtime.SpeakerControls
import org.nanokvm.mobile.runtime.SpeakerState

internal class SpeakerAction(
    val state: SpeakerState,
    val enabled: Boolean,
    val description: String,
    val onClick: () -> Unit,
) {
    val icon get() = when (state) {
        SpeakerState.Playing -> Icons.AutoMirrored.Filled.VolumeUp
        SpeakerState.Waiting -> Icons.AutoMirrored.Filled.VolumeMute
        SpeakerState.Connecting -> Icons.Default.HourglassTop
        else -> Icons.AutoMirrored.Filled.VolumeOff
    }
}

@Composable
internal fun speakerAction(
    controls: SpeakerControls,
    destination: ApprovedCoreDestination,
    connected: Boolean,
): SpeakerAction {
    val current by controls.state.collectAsStateWithLifecycle()
    val state = current
    val error = when (state) {
        SpeakerState.OutputFailed -> R.string.speaker_output_failed
        SpeakerState.ConnectionFailed -> R.string.speaker_connection_failed
        SpeakerState.TimedOut -> R.string.speaker_timeout
        else -> null
    }
    if (error != null) {
        AlertDialog(
            onDismissRequest = controls::stop,
            title = { Text(stringResource(R.string.speaker_stopped)) },
            text = { Text(stringResource(error)) },
            confirmButton = {
                TextButton(onClick = controls::stop) { Text(stringResource(R.string.console_ok)) }
            },
        )
    }
    val description = stringResource(when (state) {
        SpeakerState.Connecting -> R.string.speaker_connecting
        SpeakerState.Waiting -> R.string.speaker_waiting
        SpeakerState.Playing -> R.string.speaker_playing
        else -> R.string.speaker_hint
    })
    return SpeakerAction(state, connected || state.active, description) {
        if (state.active) controls.stop() else if (connected) controls.start(destination)
    }
}
