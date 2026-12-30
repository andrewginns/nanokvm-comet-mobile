package org.nanokvm.mobile

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.DesktopSettings
import org.nanokvm.mobile.ui.screens.ClipboardGestures
import org.nanokvm.mobile.ui.screens.DesktopTools

class ClipboardGesturesInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val button get() = ui.onNodeWithTag("clipboard")
    private val events = mutableListOf<String>()
    private val generation = mutableStateOf(1L)
    private val stop = mutableStateOf(false)
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events.add("tick")
        }
    }

    private fun show(movable: Boolean = false) {
        ui.setContent {
            val tools = DesktopTools(DesktopSettings(), enabled = true, open = {}, send = {
                events.add((it as DesktopRequest.Keys).sequence.label)
            })
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                Box(Modifier.fillMaxSize(), contentAlignment = if (movable) Alignment.TopCenter else Alignment.Center) {
                    ClipboardGestures(tools.takeUnless { stop.value }, generation.value, 1L, movable) { gestures ->
                        IconButton(
                            onClick = { events.add(if (stop.value) "stop" else "phone") },
                            modifier = gestures.size(48.dp).testTag("clipboard"),
                        ) { Text("Clip") }
                    }
                }
            }
        }
    }

    @Test fun tapAndStopKeepTheirOriginalActions() {
        show()
        button.performTouchInput { click() }
        ui.runOnIdle { stop.value = true }
        button.performTouchInput { click() }
        button.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
        ui.runOnIdle { assertEquals(listOf("phone", "stop"), events) }
    }

    @Test fun swipeArmsOnceAndSendsOnlyOnRelease() {
        show()
        button.performTouchInput {
            down(center)
            moveBy(Offset(0f, -height.toFloat()))
        }
        ui.onNodeWithText("Host copy · Ctrl+C").assertIsDisplayed()
        ui.runOnIdle { assertEquals(listOf("tick"), events) }
        button.performTouchInput { up() }
        ui.runOnIdle { assertEquals(listOf("tick", "Ctrl+C"), events) }
    }

    @Test fun holdShowsHintThenArmsPasteWithoutReadingPhone() {
        show()
        button.performTouchInput { down(center) }
        ui.mainClock.advanceTimeBy(220)
        ui.onNodeWithText("↑ Swipe to copy · Hold to paste").assertIsDisplayed()
        ui.mainClock.advanceTimeBy(1000)
        ui.onNodeWithText("Host paste · Ctrl+V").assertIsDisplayed()
        ui.runOnIdle { assertEquals(listOf("tick"), events) }
        button.performTouchInput { up() }
        ui.runOnIdle { assertEquals(listOf("tick", "Ctrl+V"), events) }
    }

    @Test fun retreatDriftAndInterruptedGesturesNeverFallThrough() {
        show()
        button.performTouchInput {
            down(center)
            moveBy(Offset(0f, -height.toFloat()))
            moveTo(center)
            up()
            swipeRight()
            swipeDown()
            down(center)
            moveBy(Offset(0f, -height.toFloat()))
            cancel()
        }
        button.performTouchInput { down(center) }
        ui.mainClock.advanceTimeBy(1100)
        button.performTouchInput { moveBy(Offset(width.toFloat(), 0f)); up() }
        ui.runOnIdle { assertEquals(emptyList<String>(), events.filterNot { it == "tick" }) }
    }

    @Test fun shortSwipeWorksOnMovableToolbarNearTopEdge() {
        show(movable = true)
        button.performTouchInput {
            down(center)
            moveBy(Offset(0f, -height * 0.45f))
            up()
        }
        ui.runOnIdle { assertEquals(listOf("tick", "Ctrl+C"), events) }
    }

    @Test fun reconnectWhileArmedDiscardsRelease() {
        show()
        button.performTouchInput { down(center); moveBy(Offset(0f, -height.toFloat())) }
        ui.runOnIdle { generation.value++ }
        button.performTouchInput { up() }
        ui.runOnIdle { assertEquals(listOf("tick"), events) }
    }

    @Test fun accessibilityActionsSendTheSameShortcuts() {
        show()
        button.performSemanticsAction(SemanticsActions.OnLongClick)
        val copy = button.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        ui.runOnIdle { copy.action() }
        ui.runOnIdle { assertEquals(listOf("Ctrl+V", "Ctrl+C"), events) }
    }
}
