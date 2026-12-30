package org.nanokvm.mobile.ui.input

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import org.nanokvm.mobile.runtime.DesktopAction
import org.nanokvm.mobile.runtime.PinchSlot

class DesktopGesturesTest {
    @Test fun pinchStartsAreReservedForOppositeSidesAtSimilarHeights() {
        fun eligible(left: Float, right: Float, dy: Float = 0f) =
            thumbStart(Offset(left, 10f), Offset(right, 10f + dy), 1000f, 200f)
        assertTrue(eligible(120f, 860f, 70f))
        assertTrue(eligible(260f, 740f))
        assertFalse(eligible(380f, 620f))
        assertFalse(eligible(20f, 550f))
        assertFalse(eligible(100f, 830f, 230f))
    }

    @Test fun relativeSelectionHasADeadZoneHysteresisAndSeparateFullScreen() {
        fun select(x: Float, y: Float, last: DesktopChoice? = null, extended: Boolean = true) =
            pinchChoice(Offset(x, y), 30f, last, extended)
        for (slot in PinchSlot.entries) {
            assertEquals(DesktopChoice.Slot(slot), select(slot.x * 40f, slot.y * 40f))
        }
        val top = DesktopChoice.Slot(PinchSlot.Top)
        val full = DesktopChoice.Direct(DesktopAction.FullScreen)
        assertEquals(DesktopChoice.Slot(PinchSlot.Center), select(16f, -25f))
        assertEquals(top, select(16f, -25f, top))
        assertEquals(DesktopChoice.Slot(PinchSlot.Center), select(12f, -19f, top))
        assertEquals(full, select(0f, -90f, top))
        assertEquals(full, select(0f, -75f, full))
        assertEquals(top, select(0f, -69f, full))
        assertEquals(top, select(0f, -110f, top, false))
        val corner = DesktopChoice.Slot(PinchSlot.TopRight)
        assertEquals(full, select(48f, -120f, top))
        assertEquals(DesktopChoice.Slot(PinchSlot.Right), select(140f, -34f))
        assertEquals(corner, select(64f, -120f, top))
        assertEquals(corner, select(48f, -120f, corner))
        assertEquals(full, select(32f, -120f, corner))
    }

    @Test fun threeFingerTravelNeedsAConfidentAxisAndSufficientDistance() {
        fun swipe(x: Int, y: Int) = desktopSwipe(Offset(x.toFloat(), y.toFloat()), 56f)
        assertEquals(DesktopAction.Overview, swipe(2, -60))
        assertEquals(DesktopAction.ShowDesktop, swipe(-8, 80))
        assertEquals(DesktopAction.NextDesktop, swipe(-60, 14))
        assertEquals(DesktopAction.PreviousDesktop, swipe(90, 13))
        assertNull(swipe(-55, 12))
        assertNull(swipe(-60, 68))
        assertNull(swipe(100, 90))
        assertNull(swipe(0, 0))
    }
}
