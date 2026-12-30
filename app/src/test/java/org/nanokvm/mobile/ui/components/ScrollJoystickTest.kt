package org.nanokvm.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollJoystickTest {
    @Test
    fun `reversal and small jitter must cross the activation zone`() {
        fun pull(dy: Float, previous: Float = 0f) = joystickPull(dy, previous, 8f, 64f)
        assertEquals(0f, pull(7f))
        val started = pull(8f)
        assertTrue(started > 0f)
        assertTrue(pull(6f, started) > 0f)
        assertEquals(0f, pull(4f, started))
        assertEquals(0f, pull(-6f, started))
        assertEquals(-started, pull(-8f, started))
        assertEquals(0f, joystickStepsPerSecond(0f, 3f))
    }

    @Test
    fun `speed rises progressively with distance and respects sensitivity in both directions`() {
        for (sensitivity in listOf(0.5f, 1f, 2f, 3f)) {
            fun speed(dy: Float) = joystickStepsPerSecond(joystickPull(dy, 0f, 8f, 64f), sensitivity)
            for (dy in 8..63) {
                assertEquals(speed(dy.toFloat()), speed(-dy.toFloat()))
                assertTrue(speed(dy + 1f) > speed(dy.toFloat()))
            }
            assertTrue(speed(20f) - speed(10f) < speed(60f) - speed(50f))
            assertEquals(speed(64f), speed(500f))
            assertTrue(speed(500f) <= 30f)
        }
        assertTrue(joystickStepsPerSecond(0.5f, 0.5f) < joystickStepsPerSecond(0.5f, 1f))
        assertTrue(joystickStepsPerSecond(0.5f, 1f) < joystickStepsPerSecond(0.5f, 3f))
    }

    @Test
    fun `a shorter throw near the window edge still reaches full speed`() {
        assertEquals(1f, joystickPull(24f, 0f, 8f, 24f))
        assertEquals(-1f, joystickPull(-24f, 0f, 8f, 24f))
        assertTrue(joystickPull(24f, 0f, 8f, 64f) < 0.5f)
    }
}
