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
import kotlinx.coroutines.delay
import org.nanokvm.mobile.runtime.MicrophoneMeter
import org.nanokvm.mobile.ui.theme.LocalConsoleColorScheme

// The newest peak rises in the centre. Older levels travel to both ends in under a second.
private const val HISTORY_SIZE = 22
private const val PEAK_INTERVAL_MS = 40L

@Composable
internal fun MicrophoneWaveform(meter: MicrophoneMeter, modifier: Modifier = Modifier) {
    val mint = LocalConsoleColorScheme.current.active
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
                0f to mint.copy(alpha = 0.2f),
                0.12f to mint,
                0.43f to Color(0xFF8CE6FF),
                0.72f to Color(0xFF97A9FF),
                0.9f to Color(0xFFC9A3FF),
                1f to Color(0xFFC9A3FF).copy(alpha = 0.2f),
            )
            val trace = Path()
            val echo = Path()
            val glow = Stroke(8.dp.toPx())
            val soft = Stroke(4.dp.toPx())
            val line = Stroke(1.8.dp.toPx())
            val fine = Stroke(1.25.dp.toPx())
            val half = HISTORY_SIZE - 1
            val step = size.width / (2 * half)
            val mid = size.height / 2
            // Two rounded contours with different crests. Only the captured signal supplies height.
            fun contour(halfPeriod: Double) = FloatArray(half + 1) { i ->
                val t = i.toFloat() / half
                mid * 0.94f * (1f - t * t) * cos(i * PI / halfPeriod).toFloat()
            }
            val crest = contour(3.8)
            val reflection = contour(4.6)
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
                    val y = mid - crest[age] * (peak * 0.8f + trailing * 0.2f)
                    val reflected = mid + reflection[age] * (peak * 0.26f + trailing * 0.42f)
                    // Midpoint joins give both segments the same tangent, even on a sharp peak.
                    trace.quadraticTo(x - step, lastY, midpoint, (lastY + y) * 0.5f)
                    echo.quadraticTo(x - step, lastEcho, midpoint, (lastEcho + reflected) * 0.5f)
                    lastY = y
                    lastEcho = reflected
                }
                trace.lineTo(size.width, mid)
                echo.lineTo(size.width, mid)
                drawPath(trace, light, alpha = 0.08f, style = glow)
                drawPath(trace, light, alpha = 0.2f, style = soft)
                drawPath(echo, light, alpha = 0.60f, style = fine)
                drawPath(trace, light, style = line)
            }
        },
    )
}
