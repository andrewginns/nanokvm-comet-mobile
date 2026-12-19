package org.nanokvm.mobile.runtime

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.nanokvm.protocol.CometHid

@OptIn(ExperimentalCoroutinesApi::class)
class CometInputTest {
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
