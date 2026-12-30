package org.nanokvm.mobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
            Canvas(
                Modifier
                    .fillMaxSize()
                    .testTag("scroll-joystick")
                    .graphicsLayer {
                        alpha = reveal
                        scaleX = 0.7f + reveal * 0.3f
                        scaleY = scaleX
                    },
            ) {
                val radius = size.minDimension / 2f
                val knob = center + Offset(0f, position * radius * 0.42f)
                val pull = stick.pull ?: 0f
                // The leading rim stays visible as the finger moves off the pad.
                val rim = radius * 0.9f
                for (side in -1..1 step 2) {
                    val selected = pull * side > 0f
                    val pulse = if (selected) (1f - cos(stick.phase * 2f * PI.toFloat())) / 2f else 0f
                    val arc = if (selected) 48f + 90f * abs(pull) else 42f
                    drawArc(
                        color = if (selected) colors.active.copy(alpha = 0.6f + 0.4f * pulse) else colors.outline,
                        startAngle = side * 90f - arc / 2f,
                        sweepAngle = arc,
                        useCenter = false,
                        topLeft = center - Offset(rim, rim),
                        size = Size(2f * rim, 2f * rim),
                        style = Stroke((if (selected) 2f + pulse else 1.5f).dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                val cap = radius * 0.43f
                drawCircle(colors.canvas.copy(alpha = 0.7f), cap + 1.dp.toPx(), knob + Offset(0f, 1.dp.toPx()))
                drawCircle(
                    Brush.verticalGradient(
                        listOf(lerp(colors.active, Color.White, 0.22f), lerp(colors.active, colors.onActive, 0.15f)),
                        startY = knob.y - cap,
                        endY = knob.y + cap,
                    ),
                    cap,
                    knob,
                )
                for (i in -1..1) {
                    val row = knob + Offset(0f, i * cap * 0.32f)
                    val half = Offset(cap * 0.4f, 0f)
                    drawLine(colors.onActive, row - half, row + half, 1.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
