package org.nanokvm.mobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import org.nanokvm.mobile.ui.theme.ConsoleColorScheme
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sqrt

internal class ScrollJoystick {
    var coordinates: LayoutCoordinates? = null
    var pull by mutableStateOf<Float?>(null)
    var phase by mutableFloatStateOf(0f)

    // Measure once at touch-down. A bottom-docked pad has less room to pull down.
    fun travel(downY: Float, fullTravel: Float, margin: Float): Pair<Float, Float> {
        val anchor = coordinates?.takeIf { it.isAttached } ?: return fullTravel to fullTravel
        val y = anchor.positionInRoot().y + downY
        val height = anchor.findRootCoordinates().size.height
        fun range(space: Float) = (space - margin).coerceIn(fullTravel * 0.375f, fullTravel)
        return range(y) to range(height - y)
    }
}

// Positive pull follows the finger down. Hysteresis prevents chatter near neutral.
internal fun joystickPull(deltaY: Float, previous: Float, slop: Float, travel: Float): Float {
    val magnitude = abs(deltaY)
    val neutral = slop * 0.5f
    if (magnitude <= neutral || (magnitude < slop && previous * deltaY <= 0f)) return 0f
    return sign(deltaY) * ((magnitude - neutral) / (travel - neutral).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

internal fun joystickStepsPerSecond(pull: Float, sensitivity: Float): Float {
    val amount = abs(pull).coerceAtMost(1f)
    if (amount == 0f) return 0f
    // Gentle near the origin, with more acceleration in the outer half of the throw.
    val slow = 3f * sensitivity
    val fast = (22f * sensitivity).coerceAtMost(30f)
    return slow + (fast - slow) * amount * sqrt(amount)
}

@Composable
internal fun ScrollJoystickIndicator(stick: ScrollJoystick) {
    val colors = LocalConsoleColorScheme.current
    val active = stick.pull != null
    val reveal by animateFloatAsState(if (active) 1f else 0f, tween(140), label = "Joystick reveal")
    val position by animateFloatAsState(
        stick.pull ?: 0f,
        spring(dampingRatio = 0.85f, stiffness = 1250f),
        label = "Joystick position",
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Default.OpenWith,
            contentDescription = null,
            tint = colors.active,
            modifier = Modifier.graphicsLayer { alpha = 1f - reveal },
        )
        if (active || reveal > 0f) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = reveal }) {
                val radius = size.minDimension * 0.32f
                val cap = center + Offset(0f, position * size.minDimension * 0.15f)
                drawCircle(colors.active, radius, cap)
                for (side in -1..1 step 2) {
                    val tip = cap + Offset(0f, side * radius * 0.5f)
                    val base = cap + Offset(0f, side * radius * 0.18f)
                    val half = Offset(radius * 0.33f, 0f)
                    drawLine(colors.onActive, base - half, tip, 2.dp.toPx(), StrokeCap.Round)
                    drawLine(colors.onActive, base + half, tip, 2.dp.toPx(), StrokeCap.Round)
                }
            }
            // Keep a magnified gauge beside the contact, visible even under a thumb.
            val gap = with(LocalDensity.current) { 12.dp.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap) { JoystickPosition(gap) },
                properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
            ) {
                Canvas(
                    Modifier
                        .testTag("scroll-joystick")
                        .size(48.dp, 168.dp)
                        .graphicsLayer {
                            alpha = reveal
                            scaleX = 0.85f + 0.15f * reveal
                            scaleY = 0.65f + 0.35f * reveal
                            shape = CircleShape
                            shadowElevation = 8.dp.toPx()
                        }
                        .background(colors.controlSurfaceElevated, CircleShape)
                        .border(1.dp, colors.outline, CircleShape),
                ) {
                    drawJoystick(colors, position, stick.pull ?: 0f, stick.phase)
                }
            }
        }
    }
}

private fun DrawScope.drawJoystick(colors: ConsoleColorScheme, position: Float, pull: Float, phase: Float) {
    val unit = size.height / 168f
    fun point(x: Float, y: Float) = center + Offset(x, y) * unit
    fun line(a: Offset, b: Offset, width: Float, color: Color) =
        drawLine(color, a, b, width * unit, StrokeCap.Round)

    val knob = point(0f, position * 46f)
    val muted = colors.onSurfaceMuted
    for (side in -1..1 step 2) {
        val selected = pull * side > 0f
        val color = if (selected) colors.active else muted
        // A small pulse makes a stationary hold visibly different from a paused stick.
        val pulse = if (selected) 1.5f * (1f - cos(phase * 2f * PI.toFloat())) else 0f
        val tip = side * (69f + pulse)
        line(point(-6f, tip - side * 6f), point(0f, tip), 2.5f, color)
        line(point(6f, tip - side * 6f), point(0f, tip), 2.5f, color)
        for (tick in 1..6) {
            val y = side * tick * 8.5f
            if (abs(y) > abs(position * 46f) || !selected) {
                line(point(-3.5f, y), point(3.5f, y), 1.5f, color.copy(alpha = if (selected) 0.9f else 0.55f))
            }
        }
    }
    line(point(-7f, 0f), point(7f, 0f), 1.5f, colors.active)
    line(center, knob, 3f, colors.active)
    drawCircle(colors.canvas.copy(alpha = 0.7f), 14.5f * unit, knob + Offset(0f, 1.5f * unit))
    val cap = Brush.verticalGradient(
        listOf(lerp(colors.active, Color.White, 0.24f), lerp(colors.active, colors.onActive, 0.17f)),
        startY = knob.y - 13f * unit,
        endY = knob.y + 13f * unit,
    )
    drawCircle(cap, 13f * unit, knob)
    for (i in -1..1) {
        val row = knob + Offset(0f, i * 4f * unit)
        val half = Offset(5f * unit, 0f)
        line(row - half, row + half, 1.5f, colors.onActive.copy(alpha = 0.8f))
    }
}

private class JoystickPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left = anchorBounds.left - popupContentSize.width - gap
        val x = if (left >= gap) left else anchorBounds.right + gap
        val y = anchorBounds.center.y - popupContentSize.height / 2
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(gap, (windowSize.height - popupContentSize.height - gap).coerceAtLeast(gap)),
        )
    }
}
