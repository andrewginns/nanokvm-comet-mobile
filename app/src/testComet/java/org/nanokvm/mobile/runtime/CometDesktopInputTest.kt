package org.nanokvm.mobile.runtime

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.nanokvm.mobile.ui.screens.HostClipboard
import org.nanokvm.protocol.CometHid

@OptIn(ExperimentalCoroutinesApi::class)
class CometDesktopInputTest {

    @Test fun clipboardShortcutsReleaseControlBetweenCommands() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        for (action in listOf(HostClipboard.Copy, HostClipboard.Paste)) {
            assertTrue(input.sendDesktop(action.request, KeyboardLayout.Us))
            advanceUntilIdle()
        }
        assertEquals(chord("ControlLeft", "KeyC") + chord("ControlLeft", "KeyV"), sent)
        input.retire()
    }

    private val windows = DesktopLauncher.WindowsSearch
    private fun chord(vararg codes: String) =
        codes.map { CometHid.key(it, true).hex() } + codes.reversed().map { CometHid.key(it, false).hex() }

    @Test fun launchesTypeOnlyAfterTheLauncherAndHoldNoKeyWhileWaitingForResults() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        assertTrue(input.sendDesktop(DesktopRequest.Launch(windows, "Ab"), KeyboardLayout.Us))
        input.tap(RemoteKey.Tab, RemoteTextEditContext())
        advanceTimeBy(499)
        val open = chord("MetaLeft", "KeyS")
        assertEquals(open, sent)
        advanceTimeBy(22)
        val query = open + chord("ShiftLeft", "KeyA") + chord("KeyB")
        assertEquals(query, sent)
        advanceUntilIdle()
        assertEquals(query + chord("Enter") + chord("Tab"), sent)
        input.retire()
    }

    @Test fun freeformSearchNeverSubmitsAndTextInsertionUsesTheSelectedKeyboardLayout() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        assertTrue(input.sendDesktop(DesktopRequest.Search(windows, "xy"), KeyboardLayout.Us))
        advanceUntilIdle()
        assertEquals(chord("MetaLeft", "KeyS") + chord("KeyX") + chord("KeyY"), sent)
        sent.clear()
        assertTrue(input.sendDesktop(DesktopRequest.Insert("#", false), KeyboardLayout.Uk))
        assertTrue(input.sendDesktop(DesktopRequest.Insert("#", true), KeyboardLayout.Us))
        advanceUntilIdle()
        assertEquals(chord("Backslash") + chord("ShiftLeft", "Digit3") + chord("Enter"), sent)
        sent.clear()
        assertTrue(input.sendDesktop(DesktopRequest.Search(DesktopLauncher.CommandPalette, ""), KeyboardLayout.Us))
        assertTrue(input.sendDesktop(DesktopRequest.Search(DesktopLauncher.PowerToysRun, ""), KeyboardLayout.Us))
        assertTrue(input.sendDesktop(DesktopRequest.Search(DesktopLauncher.Spotlight, ""), KeyboardLayout.Us))
        advanceUntilIdle()
        assertEquals(chord("MetaLeft", "AltLeft", "Space") + chord("AltLeft", "Space") +
            chord("MetaLeft", "Space"), sent)
        input.retire()
    }

    @Test fun snapAndSwitchUseWindowsKeyAndReleaseInReverseOrder() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        for (action in listOf(DesktopAction.Left, DesktopAction.Right, DesktopAction.Maximize, DesktopAction.Restore,
            DesktopAction.FullScreen, DesktopAction.Overview, DesktopAction.NextDesktop)) {
            assertTrue(input.sendDesktop(DesktopRequest.Keys(action.keys(windows)!!), KeyboardLayout.Us))
        }
        advanceUntilIdle()
        assertEquals(chord("MetaLeft", "ArrowLeft") + chord("MetaLeft", "ArrowRight") +
            chord("MetaLeft", "ArrowUp") + chord("MetaLeft", "ArrowDown") + chord("F11") +
            chord("MetaLeft", "Tab") + chord("ControlLeft", "MetaLeft", "ArrowRight"), sent)
        input.retire()
    }

    @Test fun releaseAndRetirementCancelTypingAndTheDeferredEnterAtEveryStage() = runTest {
        for (retire in listOf(false, true)) for (time in listOf(10L, 506L, 700L)) {
            val sent = mutableListOf<String>()
            val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
            assertTrue(input.sendDesktop(DesktopRequest.Launch(windows, "app"), KeyboardLayout.Us))
            advanceTimeBy(time)
            if (retire) input.retire() else input.release()
            val previous = sent.toList()
            advanceUntilIdle()
            assertEquals(previous, sent)
            assertFalse(CometHid.key("Enter", true).hex() in sent)
            assertEquals(0, sent.size % 2)
            if (time < 500) assertEquals(chord("MetaLeft", "KeyS"), sent)
            if (retire) assertFalse(input.sendDesktop(DesktopRequest.Search(windows, ""), KeyboardLayout.Us))
            input.retire()
        }
    }

    @Test fun invalidRequestsHeldInputAndPasteDoNotEmitALauncherOrAnyPartialText() = runTest {
        val sent = mutableListOf<String>()
        val input = CometInput(this, Any(), { sent.add(it.hex()) }, {}, { throw it }, {}, {})
        val launch = DesktopRequest.Launch(windows, "Calculator")
        for (request in listOf(
            DesktopRequest.Launch(windows, "calc /flag"), DesktopRequest.Search(windows, "a\nb"),
            DesktopRequest.Insert("test 🛰", true), DesktopRequest.Insert("", true),
            DesktopRequest.Insert("test".repeat(65), true), DesktopRequest.Keys(KeySequence.Empty),
        )) assertFalse(input.sendDesktop(request, KeyboardLayout.Us))
        runCurrent()
        assertTrue(sent.isEmpty())
        input.key(RemoteKey.Control, true)
        runCurrent()
        assertFalse(input.sendDesktop(launch, KeyboardLayout.Us))
        input.release()
        input.mouseButton(MouseButton.Left, true)
        runCurrent()
        assertFalse(input.sendDesktop(launch, KeyboardLayout.Us))
        input.release()
        input.type("test", KeyboardLayout.Us, true)
        assertFalse(input.sendDesktop(launch, KeyboardLayout.Us))
        advanceUntilIdle()
        assertFalse(CometHid.key("MetaLeft", true).hex() in sent)
        input.retire()
    }
}
