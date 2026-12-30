package org.nanokvm.mobile.runtime

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.nanokvm.protocol.CometHid

@OptIn(ExperimentalCoroutinesApi::class)
class CometInputTest {
    @Test fun shortcutsAreOrderedAndEscapesAreDistinctEvenWithMoreInputQueued() = runTest {
        val sent = mutableListOf<Pair<Long, String>>()
        val input = CometInput(this, Any(), { sent.add(testScheduler.currentTime to it.hex()) }, {}, { throw it }, {}, {})
        val keys = MinimalModeShortcuts.Default
        input.sendSequence(keys.enter)
        input.sendSequence(keys.exit)
        input.tap(RemoteKey.Tab, RemoteTextEditContext())
        runCurrent()
        fun key(code: String, down: Boolean, time: Long = 0) = time to CometHid.key(code, down).hex()
        val first = listOf(
            key("ControlLeft", true), key("ShiftLeft", true), key("Space", true),
            key("Space", false), key("ShiftLeft", false), key("ControlLeft", false),
            key("Escape", true), key("Escape", false),
        )
        assertEquals(first, sent)
        advanceTimeBy(179)
        runCurrent()
        assertEquals(first, sent)
        advanceUntilIdle()
        assertEquals(first + listOf(
            key("Escape", true, 180), key("Escape", false, 180),
            key("Tab", true, 180), key("Tab", false, 180),
        ), sent)
        input.retire()
    }

    @Test fun releaseOrRetirementBetweenTapsCancelsTheRemainder() = runTest {
        for (retire in listOf(false, true)) {
            val sent = mutableListOf<String>()
            val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
            input.sendSequence(MinimalModeShortcuts.Default.exit)
            advanceTimeBy(80)
            if (retire) input.retire() else input.release()
            advanceUntilIdle()
            assertEquals(listOf(CometHid.key("Escape", true).hex(), CometHid.key("Escape", false).hex()), sent)
            input.retire()
        }
    }

    @Test fun sequencesNeverStealAHeldKeyOrInheritAnExtraModifier() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        input.key(RemoteKey.RightAlt, true)
        input.sendSequence(MinimalModeShortcuts.Default.enter)
        input.sendSequence(MinimalModeShortcuts.Default.exit)
        input.key(RemoteKey.RightAlt, false)
        input.sendSequence(KeySequence.Empty)
        input.sendSequence(KeySequence.parse("Ctrl+1, Shift+F9")!!)
        advanceUntilIdle()
        assertEquals(listOf(
            "AltRight" to true, "AltRight" to false,
            "ControlLeft" to true, "Digit1" to true, "Digit1" to false, "ControlLeft" to false,
            "ShiftLeft" to true, "F9" to true, "F9" to false, "ShiftLeft" to false,
        ).map { (code, down) -> CometHid.key(code, down).hex() }, sent)
        input.retire()
    }

    @Test fun toolbarTapsSendOnePairAndNeverReleaseAPhysicallyHeldKey() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        val context = RemoteTextEditContext()
        for (key in listOf(RemoteKey.Backspace, RemoteKey.Enter)) {
            val down = CometHid.key(key.name, true).hex()
            val up = CometHid.key(key.name, false).hex()
            input.key(key, true)
            input.tap(key, context)
            runCurrent()
            assertEquals(listOf(down), sent)
            input.key(key, false)
            input.tap(key, context)
            input.tap(key, context)
            runCurrent()
            assertEquals(listOf(down, up, down, up, down, up), sent)
            sent.clear()
        }
        input.retire()
    }

    @Test fun shiftedEnterIsOneStrokeThatPreservesEitherHeldShift() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        val context = RemoteTextEditContext()
        val enter = listOf(CometHid.key("Enter", true).hex(), CometHid.key("Enter", false).hex())
        input.tap(RemoteKey.Enter, context, shifted = true)
        input.tap(RemoteKey.Enter, context)
        runCurrent()
        assertEquals(
            listOf(CometHid.key("ShiftLeft", true).hex()) + enter + CometHid.key("ShiftLeft", false).hex() + enter,
            sent,
        )
        for (key in listOf(RemoteKey.Shift, RemoteKey.RightShift)) {
            input.key(key, true)
            runCurrent()
            sent.clear()
            input.tap(RemoteKey.Enter, context, shifted = true)
            runCurrent()
            assertEquals(enter, sent)
            input.key(key, false)
        }
        input.retire()
    }

    @Test fun relativeSlidesAndPositionedHoldsSwitchOutputsInOrder() = runTest {
        val events = mutableListOf<String>()
        val input = CometInput(this, Any(), { events.add(it.hex()) },
            { events += if (it) "relative" else "absolute" }, { throw it }, {}, {})
        val slide = CometHid.delta(false, 23, -15)
        val target = CometHid.absolute(9102, 17703)
        input.pointer(true, slide)
        input.pointer(false, target, pressAfterMove = MouseButton.Right)
        input.pointer(true, slide)
        runCurrent()
        assertEquals(
            listOf(
                "relative", slide.hex(), "absolute", target.hex(),
                CometHid.button("right", true).hex(), CometHid.button("right", false).hex(),
                "relative", slide.hex(),
            ),
            events,
        )
        input.retire()
    }

    @Test fun queuedTapsKeepTheirTargetsAndReleaseBeforeTheNextMotion() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        val a = CometHid.absolute(123, 456)
        val b = CometHid.absolute(789, 321)
        input.pointer(false, a, pressAfterMove = MouseButton.Left)
        input.pointer(false, b, pressAfterMove = MouseButton.Left)
        assertTrue(sent.isEmpty())
        runCurrent()
        assertEquals(listOf(a.hex(), "02016c656674", "02006c656674", b.hex(), "02016c656674", "02006c656674"), sent)
        sent.clear()
        input.pointer(false, a, pressAfterMove = MouseButton.Left, releaseAfterPress = false)
        input.pointer(false, b, setOf(MouseButton.Left))
        input.mouseButton(MouseButton.Left, false)
        runCurrent()
        assertEquals(listOf(a.hex(), "02016c656674", b.hex(), "02006c656674"), sent)
        sent.clear()
        input.pointer(false, b, pressAfterMove = MouseButton.Left)
        input.release()
        runCurrent()
        assertTrue(sent.isEmpty())
        input.retire()
    }

    @Test fun releaseStopsPacedTextAndRetirementDropsQueuedKeys() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        input.key(RemoteKey.Shift, true)
        input.mouseButton(MouseButton.Left, true)
        runCurrent()
        input.key(RemoteKey.A, true)
        input.release()
        runCurrent()
        assertEquals(listOf("010153686966744c656674", "02016c656674", "02006c656674", "010053686966744c656674"), sent)
        sent.clear()
        input.type("ABCD", KeyboardLayout.Us, true)
        runCurrent()
        input.key(RemoteKey.F1, true)
        input.retire()
        advanceUntilIdle()
        assertEquals(listOf("010153686966744c656674", "01014b657941", "01004b657941", "010053686966744c656674"), sent)
    }

    @Test fun rejectedEditFencesTheFollowingSoftEnter() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        val context = RemoteTextEditContext()
        val result = input.edit(1, "🛰", KeyboardLayout.Us, context)
        assertEquals(RemoteTextEditResult.Rejected(RemoteTextEditRejection.UnsupportedText), result)
        input.tap(RemoteKey.Enter, context)
        input.tap(RemoteKey.Enter, context, shifted = true)
        input.tap(RemoteKey.Backspace, context)
        advanceUntilIdle()
        assertTrue(sent.isEmpty())
        input.retire()
    }

    @Test fun layoutAndNewlineMatchPreviewAndOutputSelectionPrecedesMotion() = runTest {
        val events = mutableListOf<String>()
        val input = CometInput(this, Any(), { events.add(it.hex()) }, { events.add("relative=$it") }, { throw it }, {}, {})
        input.pointer(true, org.nanokvm.protocol.CometHid.delta(false, 1, -1))
        input.type("#\r\n", KeyboardLayout.Uk, true)
        advanceUntilIdle()
        assertEquals(listOf("relative=true", "040001ff", "01014261636b736c617368", "01004261636b736c617368",
            "010153686966744c656674", "0101456e746572", "0100456e746572", "010053686966744c656674"), events)
        input.retire()
    }
}
