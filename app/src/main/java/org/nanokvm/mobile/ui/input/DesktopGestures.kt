package org.nanokvm.mobile.ui.input

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass.Initial
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.nanokvm.mobile.runtime.DesktopAction
import org.nanokvm.mobile.runtime.PinchSlot

internal sealed interface DesktopChoice {
    data class Slot(val slot: PinchSlot) : DesktopChoice
    data class Direct(val action: DesktopAction) : DesktopChoice
    data object Cancel : DesktopChoice
}

/** Distances are relative to the two thumbs when the panel appears, not the centre
 * of the phone. A smaller exit radius prevents flicker at a cell boundary. */
internal fun pinchChoice(
    delta: Offset,
    step: Float,
    previous: DesktopChoice?,
    extendUp: Boolean,
): DesktopChoice {
    val last = (previous as? DesktopChoice.Slot)?.slot
    fun axis(travel: Float, cross: Float, old: Int?): Int {
        // A long, almost straight stroke should still select the cardinal direction. Give
        // an already-selected corner a slightly wider sector to avoid boundary chatter.
        val retained = old != null && travel * old > 0
        val threshold = if (retained) maxOf(step * 0.68f, abs(cross) * 0.34f)
            else maxOf(step, abs(cross) * 0.46f)
        return when {
            travel >= threshold -> 1
            travel <= -threshold -> -1
            else -> 0
        }
    }
    val x = axis(delta.x, delta.y, last?.x)
    val y = axis(delta.y, delta.x, last?.y)
    if (extendUp && x == 0 && delta.y <= -step * (if (previous is DesktopChoice.Direct) 2.4f else 2.8f)) {
        return DesktopChoice.Direct(DesktopAction.FullScreen)
    }
    return DesktopChoice.Slot(PinchSlot.entries.first { it.x == x && it.y == y })
}

internal fun desktopSwipe(delta: Offset, step: Float): DesktopAction? = when {
    abs(delta.x) >= step && abs(delta.x) > abs(delta.y) * 1.35f ->
        if (delta.x < 0) DesktopAction.NextDesktop else DesktopAction.PreviousDesktop
    abs(delta.y) >= step && abs(delta.y) > abs(delta.x) * 1.35f ->
        if (delta.y < 0) DesktopAction.Overview else DesktopAction.ShowDesktop
    else -> null
}

internal fun thumbStart(left: Offset, right: Offset, width: Float, maxVerticalGap: Float) =
    left.x in 0f..(width * 0.26f) && right.x in (width * 0.74f)..width &&
        abs(left.y - right.y) <= maxVerticalGap

private const val JOIN_MS = 260L
private const val HOLD_MS = 245L

/** Observe the initial pass only on the remote input layer. The floating pan bar,
 * key row and buttons retain their own gestures. No shortcut is sent until lift. */
internal suspend fun PointerInputScope.detectDesktopGestures(
    extendUp: Boolean,
    preview: (DesktopChoice?) -> Unit,
    commit: (DesktopChoice) -> Unit,
) {
    val slop = viewConfiguration.touchSlop
    val step = 28.dp.toPx()
    val swipeStep = 56.dp.toPx()
    val maxGap = 128.dp.toPx()
    awaitEachGesture {
        val first = awaitFirstDown(pass = Initial)
        if (first.type != PointerType.Touch) return@awaitEachGesture
        val width = size.width.toFloat()
        val trigger = (width * 0.16f).coerceIn(48.dp.toPx(), 112.dp.toPx())
        var pair: List<PointerInputChange>? = null
        var eligible = false
        var pinching = false
        var result: DesktopChoice? = null
        try {
            while (true) {
                val changes = awaitPointerEvent(Initial).changes
                if (changes.any { !it.pressed || it.isConsumed || it.type != PointerType.Touch }) break
                val elapsed = changes.first().uptimeMillis - first.uptimeMillis
                if (changes.size == 1) {
                    if (elapsed > JOIN_MS || (changes.first().position - first.position).getDistance() > slop) break
                    continue
                }
                if (changes.size == 3 && elapsed <= JOIN_MS && !pinching) {
                    changes.forEach { it.consume() }
                    result = trackSwipe(changes, swipeStep, preview)
                    break
                }
                if (changes.size != 2) break
                val start = pair
                if (start == null) {
                    if (elapsed > JOIN_MS) break
                    pair = changes.sortedBy { it.position.x }
                    eligible = thumbStart(pair[0].position, pair[1].position, width, maxGap)
                    continue
                }
                val left = changes.firstOrNull { it.id == start[0].id }?.position ?: break
                val right = changes.firstOrNull { it.id == start[1].id }?.position ?: break
                val dl = left - start[0].position
                val dr = right - start[1].position
                // Parallel travel is normal scrolling. Never reinterpret it as a pinch later.
                if (!eligible || dl.x < -slop || dr.x > slop ||
                    abs(dl.y) > slop + abs(dl.x) || abs(dr.y) > slop + abs(dr.x)
                ) {
                    eligible = false
                    if (elapsed > JOIN_MS || maxOf(dl.getDistance(), dr.getDistance()) > slop) break
                    continue
                }
                val shrink = dl.x - dr.x
                if (!pinching && shrink > slop && dl.x >= 0 && dr.x <= 0) pinching = true
                if (!pinching) continue
                changes.forEach { it.consume() }
                if (shrink >= trigger && minOf(dl.x, -dr.x) >= trigger * 0.22f) {
                    val span = start[1].position.x - start[0].position.x
                    result = trackPinch(changes, span - trigger * 0.35f, step, extendUp, preview)
                    break
                }
            }
        } finally {
            preview(null)
        }
        if (result != null && result != DesktopChoice.Cancel) commit(result)
    }
}

private fun List<PointerInputChange>.middle() = (this[0].position + this[1].position) / 2f

private suspend fun AwaitPointerEventScope.trackPinch(
    start: List<PointerInputChange>,
    cancelSpan: Float,
    step: Float,
    extendUp: Boolean,
    preview: (DesktopChoice?) -> Unit,
): DesktopChoice? {
    var anchor = start.middle()
    val quick = DesktopChoice.Slot(PinchSlot.Center)
    var choice: DesktopChoice = quick
    var shown = false
    val deadline = start[0].uptimeMillis + HOLD_MS
    while (true) {
        val event = if (shown) awaitPointerEvent(Initial) else {
            withTimeoutOrNull((deadline - currentEvent.changes[0].uptimeMillis).coerceAtLeast(1L)) {
                awaitPointerEvent(Initial)
            }
        }
        if (event == null) {
            shown = true
            preview(choice)
            continue
        }
        val changes = event.changes
        val invalid = changes.size != 2 || changes.any { it.isConsumed || it.type != PointerType.Touch }
        changes.forEach { it.consume() }
        if (invalid) return null
        if (changes.any { !it.pressed }) return choice.takeIf { event.type == PointerEventType.Release }
        val spread = abs(changes[0].position.x - changes[1].position.x)
        if (spread >= cancelSpan) {
            if (shown) preview(DesktopChoice.Cancel)
            return null
        }
        if (!shown && changes[0].uptimeMillis < deadline) {
            anchor = changes.middle()
            continue
        }
        shown = true
        choice = pinchChoice(changes.middle() - anchor, step, choice, extendUp)
        preview(choice)
    }
}

private suspend fun AwaitPointerEventScope.trackSwipe(
    start: List<PointerInputChange>,
    step: Float,
    preview: (DesktopChoice?) -> Unit,
): DesktopChoice? {
    var choice: DesktopChoice? = null
    while (true) {
        val event = awaitPointerEvent(Initial)
        val changes = event.changes
        val invalid = changes.size != 3 || changes.any { it.isConsumed || it.type != PointerType.Touch }
        changes.forEach { it.consume() }
        if (invalid) return null
        if (changes.any { !it.pressed }) return choice.takeIf { event.type == PointerEventType.Release }
        val travel = changes.map { change ->
            change.position - (start.firstOrNull { it.id == change.id }?.position ?: return null)
        }
        val delta = travel.reduce(Offset::plus) / 3f
        // One travelling finger and two resting fingers are not a desktop swipe.
        val action = desktopSwipe(delta, step)?.takeIf { direction ->
            travel.all { desktopSwipe(it, step * 0.45f) == direction }
        }
        choice = action?.let(DesktopChoice::Direct)
        preview(choice)
    }
}
