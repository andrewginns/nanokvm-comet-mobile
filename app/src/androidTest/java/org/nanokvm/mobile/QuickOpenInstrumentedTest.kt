package org.nanokvm.mobile

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.Espresso
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.runtime.*
import org.nanokvm.mobile.ui.screens.DesktopTools
import org.nanokvm.mobile.ui.screens.QuickOpenDialog
import org.nanokvm.mobile.ui.screens.quickCatalog
import org.nanokvm.mobile.ui.screens.quickMatches
import java.util.concurrent.CopyOnWriteArrayList

/** Both apps share this panel. Each transport also tests the actual key frames. */
class QuickOpenInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    private val settings = mutableStateOf(DesktopSettings())
    private val sent = CopyOnWriteArrayList<DesktopRequest>()
    private val query get() = ui.onNodeWithTag("quick-query")
    private fun tag(value: String) = ui.onNodeWithTag("quick-$value")

    private fun show() {
        ui.setContent {
            QuickOpenDialog(
                DesktopTools(settings.value, enabled = true, open = {}, send = { sent.add(it) }),
                KeyboardLayout.Us,
                onSettings = { settings.value = it },
                dismiss = {},
            )
        }
        query.assertIsDisplayed()
    }

    @Test fun matchesOnlyRealTitlesAliasesAndShortcutsOnTheChosenPlatform() {
        val settings = DesktopSettings()
            .assign(PinchSlot.Left, DesktopBinding.BuiltIn(DesktopAction.SnapLayouts))
            .assign(PinchSlot.Right, DesktopBinding.Shortcut("Focus mode", "Ctrl+Shift+P"))
        val catalog = quickCatalog(settings, ui.activity.resources)
        fun matches(query: String) = quickMatches(catalog, query).map { it.title }
        assertEquals(listOf("Left half"), matches("SNAP left "))
        assertEquals("Visual Studio Code", matches("vs code").first())
        assertEquals("Notepad", matches("no").first())
        assertEquals("New tab", matches("new tab").first())
        assertEquals(listOf("Focus mode"), matches("ctrl+shift+p"))
        assertEquals(listOf("Left half"), matches("win+arrowleft"))
        assertEquals(listOf("Full screen"), matches("F11"))
        assertTrue(matches("win+s").isEmpty())
        assertTrue(matches("search").isEmpty())
        assertTrue(matches(" via windows ").isEmpty())
        assertEquals(1, matches("snap").count { it == "Snap layouts" })
        val mac = settings.withLauncher(DesktopLauncher.Spotlight)
        val macCatalog = quickCatalog(mac, ui.activity.resources)
        assertTrue(macCatalog.none { it.title == "Snap layouts" })
        assertTrue(macCatalog.any { it.title == "Mission Control" })
        assertEquals("Focus mode", quickMatches(macCatalog, "focus").first().title)
    }

    @Test fun arrowSelectionAndImeKeepDraftLocalUntilConfirmed() {
        show()
        query.performTextReplacement("snap left")
        tag("best").assertIsSelected().assertTextContains("Left half")
        query.performKeyInput { pressKey(Key.DirectionDown) }
        tag("search-query").assertIsSelected()
        assertTrue(sent.isEmpty())
        query.performKeyInput { pressKey(Key.Enter) }
        ui.waitForIdle()
        val search = sent.single() as DesktopRequest.Search
        assertEquals(DesktopLauncher.WindowsSearch, search.launcher)
        assertEquals("snap left", search.query)
        sent.clear()
        query.performTextReplacement("  type  me  ")
        tag("search-query").assertIsSelected()
        query.performKeyInput { pressKey(Key.DirectionDown) }
        tag("insert").assertIsSelected()
        query.performKeyInput { pressKey(Key.DirectionDown) }
        tag("return").assertIsSelected()
        query.performKeyInput { pressKey(Key.DirectionUp) }
        query.performImeAction()
        ui.waitForIdle()
        val insert = sent.single() as DesktopRequest.Insert
        assertEquals("  type  me  ", insert.text)
        assertFalse(insert.pressReturn)
        sent.clear()
        query.performTextReplacement("right")
        tag("best").assertIsSelected()
        query.performImeAction()
        ui.waitForIdle()
        assertEquals(DesktopRequest.Keys(KeySequence.parse("Win+ArrowRight")!!), sent.single())
    }

    @Test fun invalidOrOverlongTextCannotSendPartialResults() {
        show()
        for (text in listOf("x".repeat(DesktopRequest.MAX_TEXT + 1), "Notepad🛰", "left\t")) {
            query.performTextReplacement(text)
            tag("best").assertDoesNotExist()
            tag("search-query").assertDoesNotExist()
            tag("return").assertDoesNotExist()
            query.performImeAction()
            ui.waitForIdle()
            assertTrue(sent.isEmpty())
        }
        ui.onNodeWithContentDescription("Clear search").performClick()
        tag("arrange").assertExists()
        tag("host-search").performClick()
        ui.waitForIdle()
        assertEquals("", (sent.single() as DesktopRequest.Search).query)
    }

    @Test fun directionCanBeEditedByTouchAndResetWithoutSendingAnything() {
        show()
        tag("arrange").performClick()
        tag("slot-Right").performScrollTo().performTouchInput { longClick() }
        tag("type-Shortcut").performClick()
        tag("name").performTextReplacement("Focus")
        tag("keys").performTextReplacement("Ctrl+Bogus")
        tag("save").assertIsNotEnabled()
        tag("keys").performTextReplacement("Ctrl+Shift+P")
        Espresso.closeSoftKeyboard()
        tag("save").performScrollTo().assertIsEnabled().performClick()
        tag("slot-Right").assertTextContains("Focus")
        assertTrue(sent.isEmpty())
        tag("slot-Right").performClick()
        ui.waitForIdle()
        assertEquals(DesktopRequest.Keys(KeySequence.parse("Ctrl+Shift+P")!!), sent.single())
        sent.clear()
        tag("slot-Right").performTouchInput { longClick() }
        tag("reset").performScrollTo().performClick()
        tag("slot-Right").assertTextContains("Right half")
        assertEquals(DesktopSettings(), settings.value)
        assertTrue(sent.isEmpty())
    }

    @Test fun allSettingsAreReachableWithoutAnyGesture() {
        show()
        tag("settings").performClick()
        tag("gestures").performClick()
        tag("gestures").assertIsOff()
        tag("launcher-CommandPalette").performScrollTo().performClick()
        tag("launcher-CommandPalette").assertIsSelected()
        tag("customise").performScrollTo().performClick()
        tag("slot-BottomLeft").performScrollTo().performClick()
        tag("type-App").performClick()
        tag("app").performTextReplacement("run /bad")
        tag("save").assertIsNotEnabled()
        tag("app").performTextReplacement("Music Studio")
        Espresso.closeSoftKeyboard()
        tag("save").performScrollTo().performClick()
        tag("slot-BottomLeft").assertTextContains("Music Studio")
        tag("back").performClick()
        tag("back").performClick()
        assertFalse(settings.value.gestures)
        assertTrue(sent.isEmpty())
        query.performTextReplacement("Music")
        tag("best").performClick()
        ui.waitForIdle()
        val launch = sent.single() as DesktopRequest.Launch
        assertEquals("Music Studio", launch.app)
        assertEquals(DesktopLauncher.CommandPalette, launch.launcher)
    }
}
