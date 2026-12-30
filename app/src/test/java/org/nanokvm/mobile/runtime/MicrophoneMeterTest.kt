package org.nanokvm.mobile.runtime

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicrophoneMeterTest {
    private val meter = MicrophoneMeter()

    private fun block(sample: Int): ByteBuffer =
        ByteBuffer.allocateDirect(960).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(480) { putShort(sample.toShort()) }
            // Match a capture buffer whose position and byte order aren't ours to change.
            order(ByteOrder.BIG_ENDIAN)
        }

    @Test
    fun silenceAndMissingOrInvalidFramesStayQuiet() {
        val data = block(0)
        meter.acceptPcm16(data, 960)
        assertEquals(0f, meter.takeLevel(), 0f)
        for (count in listOf(-1, 0, 1, 3, 962)) meter.acceptPcm16(block(32767), count)
        assertEquals(0f, meter.takeLevel(), 0f)
        meter.acceptPcm16(block(10), 960)
        assertEquals(0f, meter.takeLevel(), 0f)
    }

    @Test
    fun loudestBlockWinsOnceAndFullScaleCannotOverflow() {
        meter.acceptPcm16(block(1024), 960)
        meter.acceptPcm16(block(-32768), 960)
        meter.acceptPcm16(block(0), 960)
        assertEquals(1f, meter.takeLevel(), 0f)
        assertEquals(0f, meter.takeLevel(), 0f)
        meter.acceptPcm16(block(1024), 960)
        val quiet = meter.takeLevel()
        assertEquals(0.5f, quiet, 0.01f)
        meter.acceptPcm16(block(-1024), 960)
        assertEquals(quiet, meter.takeLevel(), 0f)
        meter.acceptPcm16(block(8192), 960)
        assertTrue(meter.takeLevel() > quiet)
    }

    @Test
    fun meterOnlyReadsReportedBytesAndPreservesTheSenderBuffer() {
        val bytes = byteArrayOf(0, 4, 0, -4, -1, 127)
        val original = bytes.copyOf()
        val data = ByteBuffer.wrap(bytes).apply { position(2) }
        meter.acceptPcm16(data, 4)
        assertEquals(0.5f, meter.takeLevel(), 0.01f)
        assertEquals(2, data.position())
        assertEquals(6, data.limit())
        assertEquals(ByteOrder.BIG_ENDIAN, data.order())
        assertArrayEquals(original, bytes)
    }
}
