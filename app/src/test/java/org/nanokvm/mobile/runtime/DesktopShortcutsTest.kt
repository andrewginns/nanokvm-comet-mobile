package org.nanokvm.mobile.runtime

import org.junit.Assert.*
import org.junit.Test

class DesktopShortcutsTest {
    @Test fun defaultsUseWindowsSearchAndMapEverySlotToAValidShortcutOnEveryLauncher() {
        val defaults = DesktopSettings()
        assertEquals(DesktopLauncher.WindowsSearch, defaults.launcher)
        assertTrue(defaults.gestures)
        assertEquals("Win+S", defaults.launcher.shortcut)
        assertEquals("Alt+Space", DesktopLauncher.PowerToysRun.shortcut)
        assertEquals("Win+Alt+Space", DesktopLauncher.CommandPalette.shortcut)
        assertEquals("Cmd+Space", DesktopLauncher.Spotlight.shortcut)
        for (launcher in DesktopLauncher.entries) {
            val current = defaults.withLauncher(launcher)
            assertEquals(1, KeySequence.parse(launcher.shortcut)!!.chords.size)
            assertNull(current.at(PinchSlot.Center))
            for (slot in PinchSlot.entries.filter { it != PinchSlot.Center }) {
                assertTrue(current.at(slot)!!.validFor(launcher))
            }
            for (action in DesktopAction.entries) {
                val sequence = action.keys(launcher) ?: continue
                assertEquals(1, sequence.chords.size)
                assertEquals(sequence, KeySequence.parse(sequence.label))
            }
        }
        assertEquals("Super+ArrowLeft", DesktopAction.Left.keys(defaults.launcher)!!.label)
        assertEquals("Super+Z", DesktopAction.SnapLayouts.keys(defaults.launcher)!!.label)
        assertEquals("Super+ArrowDown", DesktopAction.Restore.keys(defaults.launcher)!!.label)
        assertNull(DesktopAction.SnapLayouts.keys(DesktopLauncher.Spotlight))
        assertEquals("Ctrl+Alt+ArrowRight", DesktopAction.Right.keys(DesktopLauncher.Spotlight)!!.label)
    }

    @Test fun roundTripOnlySavesOverridesAndKeepsCentreFixed() {
        val defaults = DesktopSettings()
        val config = defaults.copy(gestures = false)
            .assign(PinchSlot.TopLeft, DesktopBinding.App("Visual Studio Code"))
            .assign(PinchSlot.Right, DesktopBinding.Shortcut("My shortcut", "Ctrl+K, Ctrl+S"))
            .assign(PinchSlot.Bottom, DesktopBinding.BuiltIn(DesktopAction.SnapLayouts))
            .assign(PinchSlot.Top, DesktopBinding.BuiltIn(DesktopAction.Maximize))
        assertEquals(3, config.slots.size)
        assertEquals(config, DesktopSettings.decode(config.encode()))
        assertEquals(config.slots, config.withLauncher(DesktopLauncher.PowerToysRun).slots)
        val mac = config.withLauncher(DesktopLauncher.Spotlight)
        assertEquals(2, mac.activeSlots.size)
        assertEquals(defaults.at(PinchSlot.Bottom), mac.at(PinchSlot.Bottom))
        val restored = checkNotNull(DesktopSettings.decode(mac.encode()))
        assertEquals(mac.activeSlots, restored.activeSlots)
        assertEquals(config, restored.withLauncher(DesktopLauncher.WindowsSearch))
        assertThrows(IllegalArgumentException::class.java) {
            mac.assign(PinchSlot.Left, DesktopBinding.BuiltIn(DesktopAction.SnapLayouts))
        }
        assertNull(DesktopSettings.decode(config.copy(
            slots = mapOf(PinchSlot.Bottom to DesktopBinding.App("bad\nname")),
        ).encode()))
        assertEquals(defaults, config.assign(PinchSlot.Bottom, null).assign(PinchSlot.TopLeft, null)
            .assign(PinchSlot.Right, null).copy(gestures = true))
        assertThrows(IllegalArgumentException::class.java) {
            config.assign(PinchSlot.Center, DesktopBinding.App("Calculator"))
        }
        val settings = DesktopSettings(slots = mapOf(PinchSlot.Center to DesktopBinding.App("Calculator")))
        assertNull(DesktopSettings.decode(settings.encode()))
        assertNull(DesktopSettings.decode("broken"))
        assertNull(DesktopSettings.decode("x".repeat(9000)))
    }

    @Test fun keycapsAndCommonSpellingsRoundTripThroughTheChordValidator() {
        assertEquals("Super+ArrowLeft", parseDesktopShortcut("Win + ←")?.label)
        assertEquals("Super+ArrowRight", parseDesktopShortcut("Windows + Right")?.label)
        assertEquals("Ctrl+Alt+ArrowUp", parseDesktopShortcut("Control+Opt+Up")?.label)
        assertEquals("Super+Alt+ArrowDown", parseDesktopShortcut("Cmd+Option+↓")?.label)
        assertEquals("Ctrl+K, Ctrl+S", parseDesktopShortcut("Ctrl+k, ctrl+s")?.label)
        assertNull(parseDesktopShortcut("Win+\nLeft"))
        assertNull(parseDesktopShortcut("Win+Win+Right"))
        assertNull(parseDesktopShortcut("R+Ctrl"))
        assertNull(parseDesktopShortcut("A,B,C,D,E"))
    }

    @Test fun appsAndCustomKeysAreBoundedAndTextCannotSmuggleAnEnter() {
        for (value in listOf("", "   ", "Notepad\n", "foo.exe /c", "https://site", "run; test", "C:\\tmp", "x".repeat(41))) {
            assertFalse(DesktopBinding.validAppName(value))
        }
        assertTrue(DesktopBinding.validAppName("Notepad++"))
        for (keys in listOf("", "Foo+K", "F9,F9,F9,F9,F9", "A+Alt", "Ctrl+Ctrl+A")) {
            assertFalse(DesktopBinding.Shortcut("Example", keys).validFor(DesktopLauncher.WindowsSearch))
        }
        assertFalse(DesktopRequest.canType("new\nline", KeyboardLayout.Us))
        assertFalse(DesktopRequest.canType("move\tfocus", KeyboardLayout.Us))
        assertFalse(DesktopRequest.canType("🛰", KeyboardLayout.Uk))
        assertFalse(DesktopRequest.canType("x".repeat(257), KeyboardLayout.Us))
        assertTrue(DesktopRequest.canType("x".repeat(256), KeyboardLayout.Us))
        assertTrue(DesktopRequest.canType("Hello, Windows!", KeyboardLayout.Us))
    }
}
