package org.nanokvm.mobile.ui.input

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import org.nanokvm.mobile.runtime.MouseButton

/**
 * One recognizer owns the whole contact sequence. A second finger takes over the local view
 * until both fingers lift. Neither a pinch nor the last remaining finger can click or scroll.
 * Observe before the waveform button so a short tap can reach it but a slide anywhere works.
 */
internal suspend fun PointerInputScope.detectMinimalTrackpadGestures(
    onMove: (Int, Int) -> Unit,
    onHold: (position: Offset, button: MouseButton) -> Unit,
    onTransform: (focus: Offset, pan: Offset, zoom: Float) -> Unit,
) {
    val slop = viewConfiguration.touchSlop
    val timeout = viewConfiguration.longPressTimeoutMillis
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial)
        if (down.type == PointerType.Mouse) return@awaitEachGesture
        val motion = RelativeMotionAccumulator()
        var firstOrigin = down.position
        var secondOrigin: Offset? = null
        var moving = false
        var transforming = false
        var deadline = down.uptimeMillis + timeout
        while (true) {
            val event = if (moving || transforming) {
                awaitPointerEvent(PointerEventPass.Initial)
            } else {
                // Measure from the last finger down. Small involuntary movements do not reset it.
                withTimeoutOrNull(deadline - currentEvent.changes.first().uptimeMillis) {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
            }
            if (event == null) {
                // Anchor at contact so small movements within touch slop cannot shift the target.
                val second = secondOrigin
                if (second == null) onHold(firstOrigin, MouseButton.Left)
                else onHold((firstOrigin + second) / 2f, MouseButton.Right)
                do {
                    val next = awaitPointerEvent(PointerEventPass.Initial)
                    next.changes.forEach { it.consume() }
                } while (next.changes.any { it.pressed })
                return@awaitEachGesture
            }
            val changes = event.changes
            if (changes.any { it.isConsumed || !it.pressed }) return@awaitEachGesture
            if (changes.size > 2) {
                changes.forEach { it.consume() }
                return@awaitEachGesture
            }
            val first = changes.first()
            if (changes.size == 1) {
                val travel = first.position - firstOrigin
                val distance = travel.getDistance()
                if (!moving && distance <= slop) continue
                val delta = if (moving) first.position - first.previousPosition else travel * (1f - slop / distance)
                moving = true
                first.consume()
                motion.add(delta.x, delta.y).forEach { onMove(it.x, it.y) }
                continue
            }

            changes.forEach { it.consume() }
            val second = changes[1]
            val start = secondOrigin
            if (start == null) {
                firstOrigin = first.position
                secondOrigin = second.position
                deadline = second.uptimeMillis + timeout
                continue
            }
            if (!transforming && (first.position - firstOrigin).getDistance() <= slop &&
                (second.position - start).getDistance() <= slop
            ) continue
            val a = if (transforming) first.previousPosition else firstOrigin
            val b = if (transforming) second.previousPosition else start
            val focus = (a + b) / 2f
            val pan = (first.position + second.position) / 2f - focus
            val span = (a - b).getDistance()
            val zoom = if (span > 0.5f) (first.position - second.position).getDistance() / span else 1f
            transforming = true
            onTransform(focus, pan, zoom)
        }
    }
}
