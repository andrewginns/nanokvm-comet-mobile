package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.KeyboardTab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.BackendSession
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.runtime.isSessionUsable
import org.nanokvm.mobile.ui.input.KeyboardContextBoundary
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

/** These keys always target the current remote editor, even when the phone IME is closed. */
@Composable
internal fun ConsoleShortcutKeys(
    session: BackendSession,
    keyboard: KeyboardContextBoundary,
    keyWidth: Dp = 48.dp,
) {
    val colors = LocalConsoleColorScheme.current
    val enabled = session.connection.isSessionUsable && session.pasteProgress == null
    val accent = if (enabled) colors.active else colors.onSurfaceMuted
    val divider = accent.copy(alpha = 0.28f)
    // Cancel an in-flight press if its destination changes before the finger lifts.
    key(session.sessionGeneration, session.inputReleaseGeneration, enabled, keyboard) {
        Surface(
            modifier = Modifier.testTag("console-shortcut-keys"),
            shape = CircleShape,
            color = accent.copy(alpha = 0.10f).compositeOver(colors.controlSurface),
            contentColor = if (enabled) colors.onSurface else colors.onSurfaceMuted,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            shadowElevation = 4.dp,
        ) {
            Row(
                Modifier.drawBehind {
                    for (i in 1..2) {
                        val x = size.width * i / 3
                        drawLine(divider, Offset(x, size.height * 0.30f), Offset(x, size.height * 0.70f), 1.dp.toPx())
                    }
                },
            ) {
                IconButton(
                    onClick = { keyboard.sendToolbarKey(RemoteKey.Tab) },
                    enabled = enabled,
                    modifier = Modifier.size(keyWidth, 48.dp).testTag("console-key-tab"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardTab, stringResource(R.string.console_key_tab))
                }
                IconButton(
                    onClick = { keyboard.sendToolbarKey(RemoteKey.Backspace) },
                    enabled = enabled,
                    modifier = Modifier.size(keyWidth, 48.dp).testTag("console-key-backspace")
                        .handleKeyHold(RemoteKey.Backspace, keyboard, enabled),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.console_key_backspace))
                }
                IconButton(
                    onClick = { keyboard.sendToolbarKey(RemoteKey.Enter) },
                    enabled = enabled,
                    modifier = Modifier.size(keyWidth, 48.dp).testTag("console-key-enter")
                        .handleKeyHold(RemoteKey.Enter, keyboard, enabled),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, stringResource(R.string.console_key_enter), tint = accent)
                }
            }
        }
    }
}

private const val BACKSPACE_REPEAT_MILLIS = 80L

@Composable
private fun Modifier.handleKeyHold(key: RemoteKey, keyboard: KeyboardContextBoundary, enabled: Boolean): Modifier {
    if (!enabled) return this
    val haptics = LocalHapticFeedback.current
    val isEnter = key == RemoteKey.Enter
    val shiftEnter = stringResource(R.string.console_key_shift_enter)
    return semantics {
        if (isEnter) {
            onLongClick(label = shiftEnter) {
                keyboard.toolbar?.sendToolbarKey(RemoteKey.Enter, shifted = true)
                true
            }
        }
    }.pointerInput(key, keyboard) {
        coroutineScope {
            awaitEachGesture {
                // Observe before IconButton. Only short presses should reach its normal click.
                awaitFirstDown(pass = PointerEventPass.Initial)
                val editor = keyboard.toolbar ?: return@awaitEachGesture
                val token = editor.editContext
                fun current() = token.isValid && keyboard.toolbar === editor && editor.editContext === token
                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    val up = waitForUpOrCancellation(PointerEventPass.Initial)
                    if (!current()) up?.consume()
                    true
                }
                if (ended == true) return@awaitEachGesture

                if (current()) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    editor.sendToolbarKey(key, shifted = isEnter)
                }
                val repeats = if (isEnter) null else launch {
                    while (current()) {
                        delay(BACKSPACE_REPEAT_MILLIS)
                        if (current()) editor.repeatBackspace(token)
                    }
                }
                try {
                    // Consume the release even if the destination changed during a long press.
                    waitForUpOrCancellation(PointerEventPass.Initial)?.consume()
                } finally {
                    repeats?.cancel()
                }
            }
        }
    }
}
