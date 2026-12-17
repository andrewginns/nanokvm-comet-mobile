package org.nanokvm.mobile.runtime

import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.log10

/**
 * One sender, one meter. The capture thread publishes only the loudest block's mean square
 * since the previous UI tick. Never retain or change WebRTC's PCM buffer, or wait for a draw.
 */
internal class MicrophoneMeter {
    private val peakPower = AtomicInteger()

    fun acceptPcm16(buffer: ByteBuffer, bytes: Int) {
        if (bytes < 2 || bytes > buffer.limit() || bytes % 2 != 0) return
        var sum = 0L
        var offset = 0
        while (offset < bytes) {
            // Android PCM16 is little endian. Use absolute reads independent of the buffer's order.
            val sample = (buffer.get(offset).toInt() and 0xff) or (buffer.get(offset + 1).toInt() shl 8)
            sum += sample * sample
            offset += 2
        }
        val power = (sum / (bytes / 2)).toInt()
        var previous = peakPower.get()
        while (power > previous && !peakPower.compareAndSet(previous, power)) {
            previous = peakPower.get()
        }
    }

    /** Logarithmic speech range, from a quiet floor of -54 dBFS to full bars at -6 dBFS. */
    fun takeLevel(): Float {
        val power = peakPower.getAndSet(0)
        if (power == 0) return 0f
        val db = 10 * log10(power / (32768.0 * 32768.0))
        return ((db + 54) / 48).toFloat().coerceIn(0f, 1f)
    }
}
