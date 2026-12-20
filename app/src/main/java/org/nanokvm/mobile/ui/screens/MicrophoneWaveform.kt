package org.nanokvm.mobile.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.nanokvm.mobile.runtime.MicrophoneMeter

// The newest peak rises in the centre. Older levels travel to both ends in under a second.
private const val HISTORY_SIZE = 22
private const val PEAK_INTERVAL_MS = 40L

@Composable
internal fun MicrophoneWaveform(meter: MicrophoneMeter, modifier: Modifier = Modifier) {
    var levels by remember(meter) { mutableStateOf(FloatArray(HISTORY_SIZE)) }
    LaunchedEffect(meter) {
        while (true) {
            val peak = meter.takeLevel()
            val previous = levels
            if (peak > 0f || previous.any { it > 0f }) {
                // Interpolate twice per sample. No redraws or history allocations during silence.
                val next = FloatArray(HISTORY_SIZE) { i -> if (i == 0) peak else previous[i - 1] }
                levels = FloatArray(HISTORY_SIZE) { i -> (previous[i] + next[i]) * 0.5f }
                delay(PEAK_INTERVAL_MS / 2)
                levels = next
                delay(PEAK_INTERVAL_MS / 2)
            } else {
                delay(PEAK_INTERVAL_MS)
            }
        }
    }

    Spacer(
        modifier.testTag("microphone-waveform").drawWithCache {
            val light = Brush.horizontalGradient(
                0f to Color(0x0082FFD1),
                0.13f to Color(0xFF82FFD1),
                0.5f to Color(0xFF8EEAFF),
                0.72f to Color(0xFF9DC0FF),
                0.88f to Color(0xFFB9A2FF),
                1f to Color(0x00B9A2FF),
            )
            val trace = Path()
            val echo = Path()
            // Feather the light close to the trace without blurring the video underneath.
            val halo = Array(6) { Stroke((12 - it * 1.8f).dp.toPx()) }
            val line = Stroke(1.4.dp.toPx())
            val fine = Stroke(0.85.dp.toPx())
            val half = HISTORY_SIZE - 1
            val step = size.width / (2 * half)
            val mid = size.height / 2
            // Two staggered crests taper into the ends. The signal alone supplies their height.
            val crest = FloatArray(half * 2 + 1)
            val reflection = FloatArray(half * 2 + 1)
            for (i in crest.indices) {
                val t = (i - half).toFloat() / half
                val amplitude = mid * 0.87f * (1f - t * t)
                crest[i] = amplitude * sin(t * 2 * PI).toFloat()
                reflection[i] = amplitude * cos(t * 2.25 * PI).toFloat()
            }
            onDrawBehind {
                // Read state in the draw phase so microphone activity never recomposes the console.
                val samples = levels
                trace.rewind()
                echo.rewind()
                trace.moveTo(0f, mid)
                echo.moveTo(0f, mid)
                var lastY = mid
                var lastEcho = mid
                for (i in 1..2 * half) {
                    val age = abs(i - half)
                    val x = i * step
                    val midpoint = x - step * 0.5f
                    val peak = samples[age]
                    val trailing = samples[(age + 1).coerceAtMost(half)]
                    val y = mid - crest[i] * (peak * 0.8f + trailing * 0.2f)
                    val reflected = mid + reflection[i] * (peak * 0.26f + trailing * 0.42f)
                    // Midpoint joins give both segments the same tangent, even on a sharp peak.
                    trace.quadraticTo(x - step, lastY, midpoint, (lastY + y) * 0.5f)
                    echo.quadraticTo(x - step, lastEcho, midpoint, (lastEcho + reflected) * 0.5f)
                    lastY = y
                    lastEcho = reflected
                }
                trace.lineTo(size.width, mid)
                echo.lineTo(size.width, mid)
                halo.forEachIndexed { i, stroke ->
                    drawPath(trace, light, alpha = 0.015f + i * i * 0.005f, style = stroke)
                }
                drawPath(echo, light, alpha = 0.11f, style = halo.last())
                drawPath(echo, light, alpha = 0.45f, style = fine)
                drawPath(trace, light, style = line)
            }
        },
    )
}
