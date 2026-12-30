package org.nanokvm.mobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MinimalModeShortcutsTest {
    @Test fun defaultsAreOneChordAndTwoSeparateTaps() {
        val defaults = MinimalModeShortcuts.Default
        assertEquals("Ctrl+Shift+Space", defaults.enter.label)
        assertEquals(listOf(listOf(RemoteKey.Control, RemoteKey.Shift, RemoteKey.Space)), defaults.enter.chords)
        assertEquals("Esc, Esc", defaults.exit.label)
        assertEquals(listOf(listOf(RemoteKey.Escape), listOf(RemoteKey.Escape)), defaults.exit.chords)
        assertEquals(KeySequence.Empty, KeySequence.parse("  "))
    }

    @Test fun validNamedKeysRoundTripWithCanonicalSpelling() {
        val custom = KeySequence.parse("  control + k, WIN + 0, alt+f10 , escape ")!!
        assertEquals("Ctrl+K, Super+0, Alt+F10, Esc", custom.label)
        assertEquals(custom, KeySequence.parse(custom.label))
        assertEquals("Ctrl, Ctrl", KeySequence.parse("Ctrl, Ctrl")?.label)
        assertEquals("Shift+Enter", KeySequence.parse("shift+return")?.label)
        assertEquals("Ctrl+Comma", KeySequence.parse("Ctrl+Comma")?.label)
    }

    @Test fun invalidOrUnboundedInputNeverBecomesAPartialCommand() {
        for (text in listOf(
            "Esc, ", ",Esc", "Ctrl++S", "Ctrl+S+", "Alt+F4,Missing", "Ctrl+Ctrl+K", "Ctrl+Control",
            "Esc+Alt", "A+B", "Space,Space,Space,Space,Space", "send this text", "A\nB", " ".repeat(300),
        )) assertNull(text, KeySequence.parse(text))
    }
}
