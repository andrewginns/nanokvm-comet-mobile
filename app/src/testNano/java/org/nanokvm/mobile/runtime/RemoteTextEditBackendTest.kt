package org.nanokvm.mobile.runtime

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.Request
import okhttp3.WebSocket
import okio.ByteString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nanokvm.mobile.ui.screens.HostClipboard
import org.nanokvm.protocol.AbsoluteMouseReport
import org.nanokvm.protocol.HidKeyboardReport
import org.nanokvm.protocol.HidModifier
import org.nanokvm.protocol.HidUsage
import org.nanokvm.protocol.InputConnectionState
import org.nanokvm.protocol.NanoKvmClient
import org.nanokvm.protocol.NanoKvmEndpoint
import org.nanokvm.protocol.NanoKvmInputSocket
import org.nanokvm.protocol.VmInfo
import org.nanokvm.video.NanoKvmVideoListener
import org.nanokvm.video.NanoKvmVideoStatus
import org.nanokvm.video.NanoKvmVideoTransport

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteTextEditBackendTest {

    @Test
    fun clipboardShortcutsReleaseControlBetweenCommands() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            for (action in listOf(HostClipboard.Copy, HostClipboard.Paste)) {
                assertTrue(desktop.send(fixture.target, action.request, KeyboardLayout.Us))
                advanceUntilIdle()
            }
            fixture.assertPair(0, HidUsage.C, HidModifier.LEFT_CONTROL)
            fixture.assertPair(1, HidUsage.V, HidModifier.LEFT_CONTROL)
            assertEquals(4, fixture.socket.frames.size)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `mixed case replacement sends shifted letters before the following Enter`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(2, "He ", KeyboardLayout.Us, context)
            }
            fixture.backend.tapKey(RemoteKey.Enter, context)
            advanceUntilIdle()
            assertEquals(RemoteTextEditResult.Submitted, edit.await())
            val expected = listOf(
                HidUsage.BACKSPACE, HidUsage.BACKSPACE, HidUsage.H, HidUsage.E, HidUsage.SPACE, HidUsage.ENTER,
            )
            assertEquals(expected.size * 2, fixture.socket.frames.size)
            expected.forEachIndexed { index, key ->
                val modifiers = if (key == HidUsage.H) setOf(HidModifier.LEFT_SHIFT) else emptySet()
                assertArrayEquals(
                    HidKeyboardReport.create(modifiers, listOf(key)).toWireFrame(),
                    fixture.socket.frames[index * 2],
                )
                assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames[index * 2 + 1])
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `toolbar holds do not release physical keys or add another Shift`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            fixture.backend.key(RemoteKey.Backspace, true)
            repeat(3) { fixture.backend.tapKey(RemoteKey.Backspace, context) }
            fixture.backend.key(RemoteKey.Backspace, false)
            fixture.backend.key(RemoteKey.RightShift, true)
            fixture.backend.tapKey(RemoteKey.Enter, context, shifted = true)
            fixture.backend.key(RemoteKey.RightShift, false)
            advanceUntilIdle()
            val held = setOf(HidModifier.RIGHT_SHIFT)
            val expected = listOf(
                HidKeyboardReport.create(keys = listOf(HidUsage.BACKSPACE)),
                HidKeyboardReport.released(),
                HidKeyboardReport.create(held),
                HidKeyboardReport.create(held, listOf(HidUsage.ENTER)),
                HidKeyboardReport.create(held),
                HidKeyboardReport.released(),
            )
            assertEquals(expected.size, fixture.socket.frames.size)
            expected.forEachIndexed { index, report ->
                assertArrayEquals(report.toWireFrame(), fixture.socket.frames[index])
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `shifted Enter follows composition and leaves the next Enter plain`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(0, "x", KeyboardLayout.Us, context)
            }
            fixture.backend.tapKey(RemoteKey.Enter, context, shifted = true)
            fixture.backend.tapKey(RemoteKey.Enter, context)
            advanceUntilIdle()
            assertEquals(RemoteTextEditResult.Submitted, edit.await())
            val expected = listOf(
                HidKeyboardReport.create(keys = listOf(HidUsage.X)),
                HidKeyboardReport.released(),
                HidKeyboardReport.create(setOf(HidModifier.LEFT_SHIFT), listOf(HidUsage.ENTER)),
                HidKeyboardReport.released(),
                HidKeyboardReport.create(keys = listOf(HidUsage.ENTER)),
                HidKeyboardReport.released(),
            )
            assertEquals(expected.size, fixture.socket.frames.size)
            expected.forEachIndexed { index, report ->
                assertArrayEquals(report.toWireFrame(), fixture.socket.frames[index])
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `shifted Enter restores held modifiers even when its context ends during the press`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            fixture.backend.key(RemoteKey.Shift, true)
            fixture.backend.key(RemoteKey.Control, true)
            advanceUntilIdle()
            fixture.socket.afterSend = context::invalidate
            fixture.backend.tapKey(RemoteKey.Enter, context, shifted = true)
            fixture.backend.tapKey(RemoteKey.Backspace, context)
            advanceUntilIdle()
            val held = setOf(HidModifier.LEFT_SHIFT, HidModifier.LEFT_CONTROL)
            assertEquals(4, fixture.socket.frames.size)
            assertArrayEquals(
                HidKeyboardReport.create(held, listOf(HidUsage.ENTER)).toWireFrame(), fixture.socket.frames[2],
            )
            assertArrayEquals(HidKeyboardReport.create(held).toWireFrame(), fixture.socket.frames[3])
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `unsupported replacement invalidates dependent queued edits before any deletion`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val unsupported = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(4, "don’t", KeyboardLayout.Us, context)
            }
            val dependent = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(5, "don't ", KeyboardLayout.Us, context)
            }
            fixture.backend.tapKey(RemoteKey.Enter, context)
            fixture.backend.tapKey(RemoteKey.Enter, context, shifted = true)
            fixture.backend.tapKey(RemoteKey.Backspace, context)
            advanceUntilIdle()
            assertEquals(
                RemoteTextEditResult.Rejected(RemoteTextEditRejection.UnsupportedText), unsupported.await(),
            )
            assertEquals(RemoteTextEditResult.Stale, dependent.await())
            assertFalse(context.isValid)
            assertTrue(fixture.socket.frames.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `invalidated context and replaced command epoch cannot dispatch queued edits`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "x", KeyboardLayout.Us, context)
            }
            context.invalidate()
            advanceUntilIdle()
            assertEquals(RemoteTextEditResult.Stale, edit.await())

            val freshContext = RemoteTextEditContext()
            val oldEpoch = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "x", KeyboardLayout.Us, freshContext)
            }
            fixture.backend.setField("commandAcceptanceEpoch", 1L)
            advanceUntilIdle()
            assertEquals(RemoteTextEditResult.Stale, oldEpoch.await())
            assertFalse(freshContext.isValid)
            assertTrue(fixture.socket.frames.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `partial send reports unknown and never replays or starts its dependent correction`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            fixture.socket.rejectAttempt = 2
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "word", KeyboardLayout.Us, context)
            }
            val dependent = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(4, "words", KeyboardLayout.Us, context)
            }
            advanceUntilIdle()
            assertEquals(RemoteTextEditResult.Unknown, edit.await())
            assertEquals(RemoteTextEditResult.Stale, dependent.await())
            assertFalse(context.isValid)
            assertEquals(3, fixture.socket.frames.size)
            assertArrayEquals(
                HidKeyboardReport.create(keys = listOf(HidUsage.BACKSPACE)).toWireFrame(), fixture.socket.frames[0],
            )
            assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames[2])
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `intentional Ctrl remains held and cannot modify a text replacement`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            fixture.backend.key(RemoteKey.Control, true)
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "word", KeyboardLayout.Us, context)
            }
            advanceUntilIdle()
            assertEquals(
                RemoteTextEditResult.Rejected(RemoteTextEditRejection.ModifierConflict), edit.await(),
            )
            assertEquals(1, fixture.socket.frames.size)
            assertArrayEquals(
                HidKeyboardReport.create(setOf(HidModifier.LEFT_CONTROL)).toWireFrame(), fixture.socket.frames[0],
            )
            assertFalse(context.isValid)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `canceling caller invalidates queued edit synchronously`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "x", KeyboardLayout.Us, context)
            }
            edit.cancel()
            assertFalse(context.isValid)
            advanceUntilIdle()
            assertTrue(fixture.socket.frames.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `closed command acceptance returns stale without leaving caller suspended`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            fixture.backend.setField("acceptingCommands", false)
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(1, "x", KeyboardLayout.Us, context)
            }
            assertTrue("No queue slot should mean an immediate result", edit.isCompleted)
            assertEquals(RemoteTextEditResult.Stale, edit.await())
            assertFalse(context.isValid)
            assertTrue(fixture.socket.frames.isEmpty())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `soft key always releases after its down even when context invalidates during send`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            fixture.socket.afterSend = { context.invalidate() }
            fixture.backend.tapKey(RemoteKey.Enter, context)
            advanceUntilIdle()
            assertEquals(2, fixture.socket.frames.size)
            assertArrayEquals(
                HidKeyboardReport.create(keys = listOf(HidUsage.ENTER)).toWireFrame(), fixture.socket.frames[0],
            )
            assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames[1])
        } finally {
            fixture.close()
        }
    }

    @Test
    fun `physical Enter down cannot overtake rejected composition but up still releases`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val context = RemoteTextEditContext()
            val edit = async(start = CoroutineStart.UNDISPATCHED) {
                fixture.backend.applyTextEdit(2, "café", KeyboardLayout.Us, context)
            }
            fixture.backend.key(RemoteKey.Enter, true, context)
            fixture.backend.key(RemoteKey.Enter, false, context)
            advanceUntilIdle()
            assertEquals(
                RemoteTextEditResult.Rejected(RemoteTextEditRejection.UnsupportedText), edit.await(),
            )
            assertEquals(1, fixture.socket.frames.size)
            assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames.single())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun queuedDirectClicksPreserveTheirOwnCoordinatesAndDropAfterSessionChange() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            fixture.backend.clickAbsolute(123, 456, MouseButton.Left)
            fixture.backend.clickAbsolute(789, 321, MouseButton.Right)
            fixture.backend.pressAbsolute(333, 444, MouseButton.Left)
            fixture.backend.moveAbsolute(400, 500, setOf(MouseButton.Left))
            fixture.backend.mouseButton(MouseButton.Left, false)
            assertTrue(fixture.socket.frames.isEmpty())
            advanceUntilIdle()
            val first = AbsoluteMouseReport.create(x = 123, y = 456)
            val second = AbsoluteMouseReport.create(x = 789, y = 321)
            val reports = listOf(
                first,
                AbsoluteMouseReport.create(setOf(org.nanokvm.protocol.MouseButton.LEFT), 123, 456),
                first,
                second,
                AbsoluteMouseReport.create(setOf(org.nanokvm.protocol.MouseButton.RIGHT), 789, 321),
                second,
                AbsoluteMouseReport.create(x = 333, y = 444),
                AbsoluteMouseReport.create(setOf(org.nanokvm.protocol.MouseButton.LEFT), 333, 444),
                AbsoluteMouseReport.create(setOf(org.nanokvm.protocol.MouseButton.LEFT), 400, 500),
                AbsoluteMouseReport.create(x = 400, y = 500),
            )
            assertEquals(reports.size, fixture.socket.frames.size)
            reports.forEachIndexed { index, report ->
                assertArrayEquals(report.toWireFrame(), fixture.socket.frames[index])
            }
            fixture.backend.clickAbsolute(321, 654, MouseButton.Left)
            fixture.backend.setField("commandAcceptanceEpoch", 1L)
            advanceUntilIdle()
            assertEquals(reports.size, fixture.socket.frames.size)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun desktopLaunchKeepsClicksAndFollowingTypingBehindTheFinalRelease() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            assertTrue(desktop.send(fixture.target, DesktopRequest.Launch(DesktopLauncher.WindowsSearch, "A1"), KeyboardLayout.Us))
            fixture.backend.typeCommittedText("b", KeyboardLayout.Us)
            fixture.backend.clickAbsolute(12, 34, MouseButton.Left)
            advanceTimeBy(500)
            fixture.assertPair(0, HidUsage.S, HidModifier.LEFT_SUPER)
            assertEquals(2, fixture.socket.frames.size)
            advanceTimeBy(12)
            fixture.assertPair(1, HidUsage.A, HidModifier.LEFT_SHIFT)
            advanceTimeBy(480)
            fixture.assertPair(2, HidUsage.DIGIT_1)
            assertEquals(6, fixture.socket.frames.size)
            advanceUntilIdle()
            fixture.assertPair(3, HidUsage.ENTER)
            fixture.assertPair(4, HidUsage.B)
            assertEquals(13, fixture.socket.frames.size)
            assertArrayEquals(AbsoluteMouseReport.create(x = 12, y = 34).toWireFrame(), fixture.socket.frames.last())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun searchNeverSubmitsAndInsertUsesTheRequestedLayout() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            assertTrue(desktop.send(fixture.target, DesktopRequest.Search(DesktopLauncher.Spotlight, "a"), KeyboardLayout.Us))
            assertTrue(desktop.send(fixture.target, DesktopRequest.Search(DesktopLauncher.PowerToysRun, ""), KeyboardLayout.Us))
            assertTrue(desktop.send(fixture.target, DesktopRequest.Insert("@£", pressReturn = true), KeyboardLayout.Uk))
            advanceUntilIdle()
            fixture.assertPair(0, HidUsage.SPACE, HidModifier.LEFT_SUPER)
            fixture.assertPair(1, HidUsage.A)
            fixture.assertPair(2, HidUsage.SPACE, HidModifier.LEFT_ALT)
            fixture.assertPair(3, HidUsage.APOSTROPHE, HidModifier.LEFT_SHIFT)
            fixture.assertPair(4, HidUsage.DIGIT_3, HidModifier.LEFT_SHIFT)
            fixture.assertPair(5, HidUsage.ENTER)
            assertEquals(12, fixture.socket.frames.size)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun snapDesktopAndCustomChordsUseCompleteBootReports() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            val keys = checkNotNull(parseDesktopShortcut("Win+Left, Ctrl+Win+Right, Ctrl+K, Ctrl+S"))
            assertTrue(desktop.send(fixture.target, DesktopRequest.Keys(keys), KeyboardLayout.Us))
            advanceTimeBy(KeySequence.INTERVAL_MS)
            assertEquals(2, fixture.socket.frames.size)
            advanceUntilIdle()
            fixture.assertPair(0, HidUsage.ARROW_LEFT, HidModifier.LEFT_SUPER)
            fixture.assertPair(1, HidUsage.ARROW_RIGHT, HidModifier.LEFT_CONTROL, HidModifier.LEFT_SUPER)
            fixture.assertPair(2, HidUsage.K, HidModifier.LEFT_CONTROL)
            fixture.assertPair(3, HidUsage.S, HidModifier.LEFT_CONTROL)
            assertEquals(8, fixture.socket.frames.size)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun badQueriesHeldInputAndStaleDestinationsCannotStartDesktopShortcuts() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            val target = fixture.target
            val launcher = DesktopLauncher.WindowsSearch
            val open = DesktopRequest.Search(launcher, "ab")
            for (wrong in listOf(target.copy(profileId = "other"), target.copy(authority = "other.invalid"),
                target.copy(sessionGeneration = 1))) {
                assertFalse(desktop.send(wrong, open, KeyboardLayout.Us))
            }
            for (bad in listOf(
                DesktopRequest.Keys(KeySequence.Empty), DesktopRequest.Search(launcher, "a\nb"),
                DesktopRequest.Insert("", true), DesktopRequest.Launch(launcher, "a/b"),
                DesktopRequest.Search(launcher, "a".repeat(257)), DesktopRequest.Search(launcher, "a£"),
            )) {
                assertFalse(desktop.send(target, bad, KeyboardLayout.Us))
            }
            val active = fixture.session.value
            fixture.session.value = active.copy(videoFirstFrameMillis = null)
            assertFalse(desktop.send(target, open, KeyboardLayout.Us))
            fixture.session.value = active.copy(connection = ConnectionState.Degraded)
            assertFalse(desktop.send(target, open, KeyboardLayout.Us))
            fixture.session.value = active
            advanceUntilIdle()
            assertTrue(fixture.socket.frames.isEmpty())
            for (key in listOf(RemoteKey.RightAlt, RemoteKey.X)) {
                fixture.backend.key(key, true)
                advanceUntilIdle()
                assertFalse(desktop.send(target, open, KeyboardLayout.Us))
                fixture.backend.key(key, false)
            }
            fixture.backend.mouseButton(MouseButton.Left, true)
            advanceUntilIdle()
            assertFalse(desktop.send(target, open, KeyboardLayout.Us))
            fixture.backend.mouseButton(MouseButton.Left, false)
            advanceUntilIdle()
            assertEquals(6, fixture.socket.frames.size)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun changingSessionLosingVideoOrReleasingInputCancelsDeferredTypingAndEnter() = runTest {
        for (stop in 0..5) {
            val fixture = Fixture(StandardTestDispatcher(testScheduler))
            try {
                val desktop = fixture.bindDesktop()
                val action = DesktopRequest.Launch(DesktopLauncher.WindowsSearch, "Ab")
                assertTrue(desktop.send(fixture.target, action, KeyboardLayout.Us))
                advanceTimeBy(if (stop % 2 == 0) 100 else 750)
                val before = fixture.socket.frames.size
                assertEquals(if (stop % 2 == 0) 2 else 6, before)
                when (stop) {
                    0 -> fixture.session.value = fixture.session.value.copy(sessionGeneration = 99)
                    1 -> fixture.backend.setField("commandAcceptanceEpoch", 99L)
                    2 -> fixture.backend.setField("foreground", false)
                    3 -> fixture.backend.releaseAllInput()
                    4 -> fixture.session.value = fixture.session.value.copy(connection = ConnectionState.Degraded)
                    5 -> {
                        val listener = fixture.backend.field("videoListener") as NanoKvmVideoListener
                        listener.onStatusChanged(NanoKvmVideoStatus.Connecting(NanoKvmVideoTransport.H264))
                        listener.onStatusChanged(NanoKvmVideoStatus.Streaming(NanoKvmVideoTransport.H264))
                    }
                }
                advanceUntilIdle()
                assertEquals("interruption $stop", before + if (stop == 3) 2 else 0, fixture.socket.frames.size)
                assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames[before - 1])
            } finally {
                fixture.close()
            }
        }
    }

    @Test
    fun stoppedVideoRefusesNewCommandsAndRecoveryNeverSubmitsAnOldAppName() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        try {
            val desktop = fixture.bindDesktop()
            val listener = fixture.backend.field("videoListener") as NanoKvmVideoListener
            val launch = DesktopRequest.Launch(DesktopLauncher.WindowsSearch, "A")
            assertTrue(desktop.send(fixture.target, launch, KeyboardLayout.Us))
            advanceTimeBy(550)
            fixture.assertPair(0, HidUsage.S, HidModifier.LEFT_SUPER)
            fixture.assertPair(1, HidUsage.A, HidModifier.LEFT_SHIFT)
            listener.onStatusChanged(NanoKvmVideoStatus.Stopped)
            assertEquals(ConnectionState.Connected, fixture.session.value.connection)
            assertFalse(desktop.send(fixture.target, launch, KeyboardLayout.Us))
            listener.onStatusChanged(NanoKvmVideoStatus.Streaming(NanoKvmVideoTransport.MJPEG))
            advanceUntilIdle()
            assertEquals(4, fixture.socket.frames.size)
            // A prior queued release must not suppress a fresh request on the recovered stream.
            fixture.backend.releaseAllInput()
            val snap = DesktopRequest.Keys(checkNotNull(parseDesktopShortcut("Win+Right")))
            assertTrue(desktop.send(fixture.target, snap, KeyboardLayout.Us))
            advanceUntilIdle()
            assertEquals(8, fixture.socket.frames.size)
            fixture.assertPair(3, HidUsage.ARROW_RIGHT, HidModifier.LEFT_SUPER)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun rejectedDesktopKeyOrReleaseStopsTheSequenceAndAttemptsOnlyASafetyRelease() = runTest {
        for (rejection in 1..4) {
            val fixture = Fixture(StandardTestDispatcher(testScheduler))
            try {
                val desktop = fixture.bindDesktop()
                fixture.socket.rejectAttempt = rejection
                val action = DesktopRequest.Launch(DesktopLauncher.WindowsSearch, "Ab")
                assertTrue(desktop.send(fixture.target, action, KeyboardLayout.Us))
                advanceUntilIdle()
                assertEquals(rejection + 1, fixture.socket.frames.size)
                assertArrayEquals(HidKeyboardReport.released().toWireFrame(), fixture.socket.frames.last())
            } finally {
                fixture.close()
            }
        }
    }

    private class Fixture(dispatcher: CoroutineDispatcher) {
        private val client = NanoKvmClient.create(NanoKvmEndpoint.parse("https://nanokvm.invalid"))
        private val input = client.newInputSocket()
        val socket = RecordingSocket()
        val backend = NanoKvmConsoleBackend(dispatcher, ReconnectPolicy(listOf(0L), jitterFraction = 0.0))

        val target = ApprovedCoreDestination("desktop", "nanokvm.invalid", 8L)
        @Suppress("UNCHECKED_CAST")
        val session = backend.field("mutableSession") as MutableStateFlow<BackendSession>

        fun bindDesktop(): DesktopControls {
            backend.setField(
                "authenticatedSession",
                AuthenticatedNanoKvmSession(
                    client, target.profileId, target.authority, VmInfo(application = "2.4.3"), reflectedEmptyCapabilities(),
                ),
            )
            session.value = session.value.copy(sessionGeneration = target.sessionGeneration, videoFirstFrameMillis = 30L)
            val listener = backend.field("videoListener") as NanoKvmVideoListener
            listener.onStatusChanged(NanoKvmVideoStatus.Streaming(NanoKvmVideoTransport.H264))
            return checkNotNull(backend.features.desktop)
        }

        fun assertPair(index: Int, usage: HidUsage, vararg modifiers: HidModifier) {
            assertArrayEquals(
                HidKeyboardReport.create(modifiers.toSet(), listOf(usage)).toWireFrame(),
                socket.frames[index * 2],
            )
            assertArrayEquals(HidKeyboardReport.released().toWireFrame(), socket.frames[index * 2 + 1])
        }

        init {
            input.setField("socket", socket)
            @Suppress("UNCHECKED_CAST")
            val inputState = input.field("mutableState") as MutableStateFlow<InputConnectionState>
            inputState.value = InputConnectionState.Connected
            backend.setField("input", input)
            backend.setField("acceptingCommands", true)
            session.value = BackendSession(connection = ConnectionState.Connected)
        }

        suspend fun close() {
            backend.closeAndAwait()
            input.close()
            client.close()
        }
    }

    private class RecordingSocket : WebSocket {
        val frames = mutableListOf<ByteArray>()
        var rejectAttempt: Int? = null
        var afterSend: () -> Unit = {}
        override fun request(): Request = Request.Builder().url("https://nanokvm.invalid").build()
        override fun queueSize(): Long = 0
        override fun send(text: String): Boolean = error("Expected binary HID reports")
        override fun send(bytes: ByteString): Boolean {
            frames += bytes.toByteArray()
            afterSend()
            return frames.size != rejectAttempt
        }
        override fun close(code: Int, reason: String?): Boolean = true
        override fun cancel() = Unit
    }
}

private fun Any.setField(name: String, value: Any?) {
    javaClass.getDeclaredField(name).apply { isAccessible = true }.set(this, value)
}

private fun Any.field(name: String): Any? =
    javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this)
