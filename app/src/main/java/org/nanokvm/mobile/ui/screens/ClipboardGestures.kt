package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.KeySequence
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme
import kotlin.math.abs

// These are literal Control shortcuts, independent of the Quick Open launcher.
internal enum class HostClipboard(val label: Int, keys: String) {
    Copy(R.string.host_copy, "Ctrl+C"),
    Paste(R.string.host_paste, "Ctrl+V");

    val request = DesktopRequest.Keys(checkNotNull(KeySequence.parse(keys)))
}

private enum class Phase { Pending, Hint, Swiping, Copy, Paste, Cancelled }

@Composable
internal fun ClipboardGestures(
    tools: DesktopTools?,
    sessionKey: Any,
    videoGeneration: Long,
    movableToolbar: Boolean = false,
    button: @Composable (Modifier) -> Unit,
) {
    if (tools?.enabled != true) {
        button(Modifier)
        return
    }
    // Recreate the whole button on reconnect so a stale up cannot become a phone paste.
    key(sessionKey, videoGeneration, movableToolbar) {
        val send by rememberUpdatedState(tools.send)
        val haptic = LocalHapticFeedback.current
        var phase by remember { mutableStateOf(Phase.Pending) }
        val copy = stringResource(R.string.host_copy)
        val paste = stringResource(R.string.host_paste)
        Box {
            button(Modifier.semantics {
                onLongClick(paste) { send(HostClipboard.Paste.request); true }
                customActions = listOf(CustomAccessibilityAction(copy) {
                    send(HostClipboard.Copy.request)
                    true
                })
            }.pointerInput(haptic) {
                // A 48dp button can sit flush against the upper edge in navigation mode.
                val threshold = (if (movableToolbar) 20.dp else 32.dp).toPx()
                val slop = viewConfiguration.touchSlop
                val hold = viewConfiguration.longPressTimeoutMillis
                val hintDelay = minOf(160L, hold / 2)
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    var elapsed = 0L
                    try {
                        while (true) {
                            // Watch before the button. Only a short, stationary tap goes to onClick.
                            val deadline = when (phase) {
                                Phase.Pending -> hintDelay
                                Phase.Hint -> hold
                                else -> null
                            }
                            val wait = deadline?.let { it - elapsed }
                            val event = if (wait == null) awaitPointerEvent(PointerEventPass.Initial)
                            else withTimeoutOrNull(wait) { awaitPointerEvent(PointerEventPass.Initial) }
                            if (event == null) {
                                if (phase == Phase.Pending) {
                                    elapsed = hintDelay
                                    phase = Phase.Hint
                                } else {
                                    phase = Phase.Paste
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            elapsed = maxOf(elapsed, change.uptimeMillis - down.uptimeMillis)
                            val offset = change.position - down.position
                            val previous = phase
                            phase = when {
                                event.changes.size != 1 || change.isConsumed -> Phase.Cancelled
                                phase == Phase.Cancelled -> Phase.Cancelled
                                phase == Phase.Paste ->
                                    if (offset.getDistance() > threshold) Phase.Cancelled else phase
                                offset.getDistance() <= slop &&
                                    (phase == Phase.Pending || phase == Phase.Hint) -> phase
                                abs(offset.x) > maxOf(slop, -offset.y * 0.75f) || offset.y >= 0 -> Phase.Cancelled
                                -offset.y >= threshold -> Phase.Copy
                                phase == Phase.Copy -> if (-offset.y >= threshold * 0.7f) phase else Phase.Cancelled
                                else -> Phase.Swiping
                            }
                            if (phase == Phase.Copy && previous != phase) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (!change.pressed) {
                                if (phase != Phase.Pending && phase != Phase.Hint) change.consume()
                                when (phase) {
                                    Phase.Copy -> send(HostClipboard.Copy.request)
                                    Phase.Paste -> send(HostClipboard.Paste.request)
                                    else -> Unit
                                }
                                break
                            }
                            if (phase == Phase.Swiping || phase == Phase.Copy || phase == Phase.Paste) {
                                change.consume()
                            }
                        }
                    } finally {
                        phase = Phase.Pending
                    }
                }
            })
            val hint = when (phase) {
                Phase.Hint -> stringResource(R.string.host_clipboard_hint)
                Phase.Swiping -> stringResource(R.string.host_copy_hint)
                Phase.Copy -> copy
                Phase.Paste -> paste
                else -> null
            }
            if (hint != null) {
                val colors = LocalConsoleColorScheme.current
                Popup(popupPositionProvider = ClipboardHintPosition) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colors.controlSurfaceElevated,
                        contentColor = if (phase == Phase.Copy || phase == Phase.Paste) colors.active else colors.onSurface,
                        shadowElevation = 4.dp,
                    ) {
                        Text(hint, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private object ClipboardHintPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val above = anchorBounds.top - popupContentSize.height - anchorBounds.height
        return IntOffset(
            (anchorBounds.center.x - popupContentSize.width / 2)
                .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            if (above >= 0) above else anchorBounds.bottom,
        )
    }
}
