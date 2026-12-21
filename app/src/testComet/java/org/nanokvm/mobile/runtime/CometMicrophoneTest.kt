package org.nanokvm.mobile.runtime

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.nanokvm.mobile.runtime.MicrophoneState.Failure
import org.nanokvm.protocol.CometUsbMicrophone

@OptIn(ExperimentalCoroutinesApi::class)
class CometMicrophoneTest {
    private val target = ApprovedCoreDestination("one", "rm1.local", 1)

    private class Sender(
        var usb: CometUsbMicrophone = CometUsbMicrophone.Ready,
        var allowed: Boolean = false,
    ) : CometMicStream {
        var checks = 0
        var sends = 0
        var muted = false
        var released = false
        val meter = MicrophoneMeter()
        var preflight: suspend () -> Unit = {}
        var transmit: suspend (() -> Unit) -> Unit = { live -> live(); awaitCancellation() }
        override suspend fun checkUsb(): CometUsbMicrophone {
            checks++
            preflight()
            return usb
        }
        override fun hasPermission() = allowed
        override suspend fun send(onLive: (MicrophoneMeter) -> Unit) {
            sends++
            try { transmit { onLive(meter) } } finally { released = true }
        }
        override fun mute() { muted = true }
    }

    @Test fun enterOnlyOnceWhenLiveAndExitOnlyOnAnExplicitMatchingGesture() = runTest {
        val events = mutableListOf<String>()
        val sender = Sender().apply { transmit = { live -> live(); live(); awaitCancellation() } }
        val mic = CometMicrophone(this, Any(), { events += it.label }) { sender }
        val defaults = MinimalModeShortcuts.Default
        mic.start(target, defaults)
        runCurrent()
        assertTrue(events.isEmpty())
        sender.allowed = true
        mic.permissionResult(mic.state.value as MicrophoneState.PermissionRequest, true)
        runCurrent()
        val live = mic.state.value as MicrophoneState.Live
        assertTrue(live.minimal)
        mic.enterMinimal(target, defaults)
        assertEquals(listOf("Ctrl+Shift+Space"), events)
        mic.exitMinimal(live, stopSharing = false)
        assertSame(sender.meter, (mic.state.value as MicrophoneState.Live).meter)
        assertFalse((mic.state.value as MicrophoneState.Live).minimal)
        mic.exitMinimal(live, stopSharing = true)
        mic.enterMinimal(target.copy(sessionGeneration = 2), defaults)
        assertEquals(listOf("Ctrl+Shift+Space", "Esc, Esc"), events)
        val custom = MinimalModeShortcuts(KeySequence.parse("F9")!!, KeySequence.parse("Alt+S")!!)
        mic.enterMinimal(target, custom)
        val again = mic.state.value as MicrophoneState.Live
        assertTrue(again.minimal)
        mic.exitMinimal(live, stopSharing = true)
        assertSame(again, mic.state.value)
        mic.exitMinimal(again, stopSharing = true)
        assertTrue(sender.muted)
        assertEquals(1, sender.sends)
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(listOf("Ctrl+Shift+Space", "Esc, Esc", "F9", "Alt+S"), events)
    }

    @Test fun ordinaryUseDeniedSetupAndCancelledSetupAreSilent() = runTest {
        val sender = Sender()
        val mic = CometMicrophone(this, Any(), { fail("Unrequested keys") }) { sender }
        val keys = MinimalModeShortcuts.Default
        mic.start(target, keys)
        runCurrent()
        mic.permissionResult(mic.state.value as MicrophoneState.PermissionRequest, false)
        runCurrent()
        assertEquals(Failure.PermissionDenied, mic.state.value)
        mic.stop()
        mic.start(target, keys)
        mic.stop()
        sender.allowed = true
        mic.start(target)
        runCurrent()
        assertFalse((mic.state.value as MicrophoneState.Live).minimal)
        mic.stop()
    }

    @Test fun requestingMinimalDuringSetupWaitsAndRetirementCannotSendExitToAnotherSession() = runTest {
        val events = mutableListOf<String>()
        val sender = Sender(allowed = true).apply { preflight = { delay(100) } }
        val mic = CometMicrophone(this, Any(), { events += it.label }) { sender }
        mic.start(target)
        mic.enterMinimal(target, MinimalModeShortcuts.Default)
        runCurrent()
        assertTrue(events.isEmpty())
        advanceUntilIdle()
        val live = mic.state.value as MicrophoneState.Live
        mic.stop()
        mic.start(target.copy(sessionGeneration = 2))
        advanceUntilIdle()
        mic.exitMinimal(live, stopSharing = true)
        assertFalse((mic.state.value as MicrophoneState.Live).minimal)
        mic.stop()
        assertEquals(listOf("Ctrl+Shift+Space"), events)
    }

    @Test fun noAutomaticStartAndNoPermissionBeforeUsbReadiness() = runTest {
        val sender = Sender()
        val mic = CometMicrophone(this, Any()) { if (it == target) sender else null }
        mic.start(target.copy(sessionGeneration = 2))
        runCurrent()
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(0, sender.checks)
        for ((status, failure) in listOf(
            CometUsbMicrophone.Disabled to Failure.UsbDisabled,
            CometUsbMicrophone.Applying to Failure.UsbApplying,
            CometUsbMicrophone.Unavailable to Failure.UsbUnavailable,
        )) {
            sender.usb = status
            mic.start(target)
            runCurrent()
            assertEquals(failure, mic.state.value)
            mic.stop()
        }
        sender.preflight = { throw IOException() }
        mic.start(target)
        runCurrent()
        assertEquals(Failure.UsbUnavailable, mic.state.value)
        assertEquals(0, sender.sends)
    }

    @Test fun cancellationDuringUsbReadDoesNotPromptOrSend() = runTest {
        val sender = Sender(allowed = true).apply { preflight = { delay(500) } }
        val mic = CometMicrophone(this, Any()) { sender }
        mic.start(target)
        runCurrent()
        assertEquals(MicrophoneState.Checking, mic.state.value)
        mic.stop()
        advanceUntilIdle()
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(0, sender.sends)
    }

    @Test fun staleOrDeniedResultAndUnconfirmedOsGrantCannotStartAudio() = runTest {
        val first = Sender()
        val second = Sender()
        var current = first
        val mic = CometMicrophone(this, Any()) { current }
        mic.start(target)
        runCurrent()
        val old = mic.state.value as MicrophoneState.PermissionRequest
        mic.stop()
        current = second
        mic.start(target.copy(sessionGeneration = 2))
        runCurrent()
        val request = mic.state.value as MicrophoneState.PermissionRequest
        mic.permissionResult(old, true)
        runCurrent()
        assertSame(request, mic.state.value)
        mic.permissionResult(request, false)
        runCurrent()
        assertEquals(Failure.PermissionDenied, mic.state.value)
        mic.stop()
        mic.start(target)
        runCurrent()
        mic.permissionResult(mic.state.value as MicrophoneState.PermissionRequest, true)
        runCurrent()
        assertEquals(Failure.PermissionDenied, mic.state.value)
        assertEquals(0, first.sends + second.sends)
    }

    @Test fun stopMutesImmediatelyAndANewAttemptWaitsForFullRelease() = runTest {
        val releasing = CompletableDeferred<Unit>()
        val old = Sender().apply {
            transmit = { live ->
                try { live(); awaitCancellation() } finally {
                    withContext(NonCancellable) { releasing.await(); live() }
                }
            }
        }
        val next = Sender(allowed = true)
        var current = old
        val mic = CometMicrophone(this, Any()) { current }
        mic.start(target)
        runCurrent()
        old.allowed = true
        mic.permissionResult(mic.state.value as MicrophoneState.PermissionRequest, true)
        runCurrent()
        assertSame(old.meter, (mic.state.value as MicrophoneState.Live).meter)
        mic.start(target)
        assertEquals(1, old.sends)
        mic.stop()
        assertTrue(old.muted)
        assertEquals(MicrophoneState.Off, mic.state.value)
        current = next
        mic.start(target)
        runCurrent()
        assertEquals(0, next.sends)
        releasing.complete(Unit)
        runCurrent()
        assertTrue(old.released)
        assertEquals(1, next.sends)
        assertSame(next.meter, (mic.state.value as MicrophoneState.Live).meter)
        mic.stop()
        advanceUntilIdle()
        assertTrue(next.released)
        assertEquals(MicrophoneState.Off, mic.state.value)
    }

    @Test fun negotiationTimeoutCaptureFailureAndConnectionLossNeverRetry() = runTest {
        for (reason in listOf(Failure.TimedOut, Failure.Capture, Failure.Connection)) {
            val sender = Sender(allowed = true).apply {
                transmit = { live ->
                    when (reason) {
                        Failure.TimedOut -> withTimeout(100) { awaitCancellation() }
                        Failure.Capture -> throw MicrophoneCaptureFailure()
                        else -> { live(); throw IOException() }
                    }
                }
            }
            val mic = CometMicrophone(this, Any()) { sender }
            mic.start(target)
            advanceUntilIdle()
            assertEquals(reason, mic.state.value)
            assertEquals(1, sender.sends)
            assertTrue(sender.released)
        }
    }
}
