package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    key(session.sessionGeneration, session.inputReleaseGeneration) {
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
                    modifier = Modifier.size(keyWidth, 48.dp).testTag("console-key-backspace"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.console_key_backspace))
                }
                IconButton(
                    onClick = { keyboard.sendToolbarKey(RemoteKey.Enter) },
                    enabled = enabled,
                    modifier = Modifier.size(keyWidth, 48.dp).testTag("console-key-enter"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, stringResource(R.string.console_key_enter), tint = accent)
                }
            }
        }
    }
}
