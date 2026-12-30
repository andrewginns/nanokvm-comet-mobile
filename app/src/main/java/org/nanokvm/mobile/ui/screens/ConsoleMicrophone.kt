package org.nanokvm.mobile.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import org.nanokvm.mobile.runtime.MinimalModeShortcuts
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme
import org.nanokvm.mobile.ui.theme.microphoneGlass

internal class MicrophoneAction(
    val active: Boolean,
    val meter: MicrophoneMeter?,
    val minimal: Boolean,
    val destination: String,
    val label: String,
    val status: String,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val exitMinimal: () -> Unit,
    val skipConfirmation: Boolean,
    val onSkipConfirmationChange: (Boolean) -> Unit,
    val shortcuts: MinimalModeShortcuts,
    val onEditShortcuts: () -> Unit,
) {
    val icon: ImageVector get() = if (active) Icons.Default.MicOff else Icons.Default.Mic
}

private enum class MicPresentation { Standard, Minimal }

/** Consent is specific to the visible, authenticated target. A remembered Android grant alone never starts audio. */
@Composable
internal fun microphoneAction(
    controls: MicrophoneControls,
    destination: ApprovedCoreDestination,
    name: String,
    connected: Boolean,
    skipConfirmation: Boolean,
    onSkipConfirmationChange: (Boolean) -> Unit,
    shortcuts: MinimalModeShortcuts,
    onEditShortcuts: () -> Unit,
    closePanel: () -> Unit,
): MicrophoneAction {
    val current by controls.state.collectAsStateWithLifecycle()
    val state = current
    val live = state as? MicrophoneState.Live
    val meter = live?.meter
    val active = state != MicrophoneState.Off && state !is Failure
    var confirmation by remember(controls, destination, connected) { mutableStateOf<MicPresentation?>(null) }
    fun start(presentation: MicPresentation) {
        controls.start(destination, shortcuts.takeIf { presentation == MicPresentation.Minimal })
    }
    fun request(presentation: MicPresentation) {
        closePanel()
        when {
            live?.minimal == true && presentation == MicPresentation.Standard ->
                controls.exitMinimal(live, stopSharing = true)
            active && presentation == MicPresentation.Standard -> controls.stop()
            !connected -> return
            active -> controls.enterMinimal(destination, shortcuts)
            skipConfirmation -> start(presentation)
            else -> confirmation = presentation
        }
    }
    val target = name.ifBlank { destination.authority }
    confirmation?.let { presentation ->
        // Cancelling or switching sessions discards the checkbox along with the dialog.
        var skipNextTime by remember(controls, destination) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(stringResource(R.string.mic_confirm_title, target)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.mic_confirm_body, destination.authority))
                    if (presentation == MicPresentation.Minimal) {
                        Text(stringResource(R.string.mic_minimal_help), Modifier.padding(top = 12.dp))
                        if (shortcuts != MinimalModeShortcuts.Disabled) {
                            Text(
                                shortcutSummary(shortcuts),
                                Modifier.padding(top = 12.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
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
                        confirmation = null
                        start(presentation)
                        if (skipNextTime) onSkipConfirmationChange(true)
                    },
                    modifier = Modifier.testTag("microphone-confirm"),
                ) { Text(stringResource(R.string.mic_start)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text(stringResource(R.string.console_cancel)) }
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
        minimal = connected && live?.minimal == true,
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
        onClick = { request(MicPresentation.Standard) },
        onLongClick = { request(MicPresentation.Minimal) },
        exitMinimal = { if (live != null) controls.exitMinimal(live, stopSharing = false) },
        skipConfirmation = skipConfirmation,
        onSkipConfirmationChange = onSkipConfirmationChange,
        shortcuts = shortcuts,
        onEditShortcuts = onEditShortcuts,
    )
}

@Composable
internal fun MicrophoneShortcut(action: MicrophoneAction, showLabel: Boolean) {
    MicrophoneControl(action, expanded = showLabel, floating = false)
}

/** Shares a single tap/hold target across the toolbar, compact keyboard and floating fallback. */
@Composable
internal fun MicrophoneControl(
    action: MicrophoneAction,
    modifier: Modifier = Modifier,
    expanded: Boolean,
    floating: Boolean = true,
) = key(action.active) {
    val colors = LocalConsoleColorScheme.current
    val meter = action.meter
    val accent = if (meter != null) StopCoral else colors.warning
    val status = stringResource(R.string.mic_status_target, action.status, action.destination)
    val shape = if (floating && meter == null) RoundedCornerShape(16.dp) else CircleShape
    val buttonSize = when {
        floating -> Modifier.heightIn(min = 48.dp)
        expanded -> Modifier.size(84.dp, 56.dp)
        else -> Modifier.size(48.dp)
    }
    Row(
        modifier = modifier
            .then(buttonSize)
            .testTag(if (action.active) "microphone-stop" else "microphone-quick-action")
            .clip(shape)
            .then(
                when {
                    meter != null -> Modifier.microphoneGlass()
                    action.active -> Modifier
                        .background(accent.copy(alpha = 0.14f).compositeOver(colors.controlSurface))
                        .border(1.dp, accent.copy(alpha = 0.6f), shape)
                    else -> Modifier
                },
            )
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.mic_minimal),
                onLongClick = action.onLongClick,
                onClick = action.onClick,
            )
            .semantics {
                contentDescription = action.label
                stateDescription = status
                if (action.active) liveRegion = LiveRegionMode.Polite
            }
            .then(if (floating) Modifier.padding(horizontal = 12.dp, vertical = 6.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (floating && meter != null) {
            MicrophoneWaveform(meter, Modifier.size(82.dp, 28.dp))
        }
        if (expanded && floating) {
            Column(Modifier.weight(1f, fill = false).widthIn(max = 144.dp).clearAndSetSemantics {}) {
                Text(action.status, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 2)
                Text(
                    action.destination, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                !action.active -> Icon(Icons.Default.Mic, null, Modifier.size(22.dp), tint = colors.onSurface)
                meter != null -> MicrophoneStopGlyph()
                else -> Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = accent, strokeWidth = 2.dp)
                    Icon(Icons.Default.Close, null, Modifier.size(18.dp), tint = accent)
                }
            }
            if (expanded && !floating) {
                val label = when {
                    !action.active -> R.string.mic_short
                    meter == null -> R.string.console_cancel
                    else -> R.string.console_quick_stop
                }
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (action.active) accent else colors.onSurface,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

private val StopCoral = Color(0xFFFF8276)
private val stopGlow = Brush.radialGradient(listOf(StopCoral.copy(alpha = 0.32f), StopCoral.copy(alpha = 0f)))

@Composable
private fun MicrophoneStopGlyph(compact: Boolean = false) {
    Box(Modifier.size(28.dp).background(stopGlow), contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (compact) 10.dp else 14.dp).background(StopCoral, RoundedCornerShape(23)))
    }
}

/** Keep a one-tap stop within reach, with a 48 dp hit area around the smaller visible trace. */
@Composable
internal fun MinimalMicrophoneIndicator(action: MicrophoneAction) {
    val status = stringResource(R.string.mic_status_target, action.status, action.destination)
    Box(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .testTag("microphone-stop")
            .semantics {
                contentDescription = action.label
                stateDescription = status
                liveRegion = LiveRegionMode.Polite
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = action.onClick)
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.size(120.dp, 32.dp).microphoneGlass().padding(start = 7.dp, end = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MicrophoneWaveform(requireNotNull(action.meter), Modifier.size(84.dp, 22.dp))
            MicrophoneStopGlyph(compact = true)
        }
    }
}
