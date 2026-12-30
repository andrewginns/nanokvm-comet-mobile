package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import org.nanokvm.mobile.R
import org.nanokvm.mobile.runtime.DesktopBinding
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.request
import org.nanokvm.mobile.runtime.DesktopSettings
import org.nanokvm.mobile.runtime.PinchSlot
import org.nanokvm.mobile.ui.input.DesktopChoice
import org.nanokvm.mobile.ui.input.detectDesktopGestures

internal class DesktopTools(
    val settings: DesktopSettings,
    val enabled: Boolean,
    val open: () -> Unit,
    val send: (DesktopRequest) -> Unit,
)

@Composable
internal fun Modifier.quickOpenOnHold(tools: DesktopTools?, generation: Long): Modifier {
    if (tools?.enabled != true) return this
    val open by rememberUpdatedState(tools.open)
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.quick_open)
    // Leave the original IconButton/TextButton layout, ripple and short click intact.
    return semantics {
        onLongClick(label) {
            open()
            true
        }
    }.pointerInput(generation) {
        awaitEachGesture {
            awaitFirstDown(pass = PointerEventPass.Initial)
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation(PointerEventPass.Initial)
                true
            }
            if (ended == null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                open()
                waitForUpOrCancellation(PointerEventPass.Initial)?.consume()
            }
        }
    }
}

@Composable
internal fun Modifier.desktopTouch(
    tools: DesktopTools?,
    generation: Long,
    videoGeneration: Long,
    preview: (DesktopChoice?) -> Unit,
): Modifier {
    if (tools?.enabled != true || !tools.settings.gestures) return this
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(tools)
    val show by rememberUpdatedState(preview)
    return pointerInput(generation, videoGeneration, tools.settings) {
        var last: DesktopChoice? = null
        detectDesktopGestures(
            extendUp = PinchSlot.Top !in tools.settings.activeSlots,
            preview = { choice ->
                if (last != choice) {
                    if (choice != null) haptics.performHapticFeedback(
                        if (last == null) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    )
                    last = choice
                    show(choice)
                }
            },
            commit = { choice ->
                val actions = current
                if (actions.enabled) {
                    val binding = when (choice) {
                        is DesktopChoice.Slot -> actions.settings.at(choice.slot)
                        is DesktopChoice.Direct -> DesktopBinding.BuiltIn(choice.action)
                        DesktopChoice.Cancel -> return@detectDesktopGestures
                    }
                    if (binding == null) actions.open()
                    else actions.send(binding.request(actions.settings.launcher))
                }
            },
        )
    }
}
