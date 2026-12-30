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

@OptIn(ExperimentalCoroutinesApi::class)
class CometSpeakerTest {
    private val target = ApprovedCoreDestination("one", "rm1.local", 1)

    private class Receiver : CometSpeakerStream {
        var calls = 0
        var muted = false
        var released = false
        var listen: suspend (() -> Unit, () -> Unit) -> Unit = { _, live -> live(); awaitCancellation() }
        override suspend fun listen(onWaiting: () -> Unit, onLive: () -> Unit) {
            calls++
            try { listen.invoke(onWaiting, onLive) } finally { released = true }
        }
        override fun mute() { muted = true }
    }

    @Test fun onlyTheSelectedForegroundSessionCanStartAndASecondTapCannotDuplicateTheStream() = runTest {
        val receiver = Receiver()
        val speaker = CometSpeaker(this, Any()) { if (it == target) receiver else null }
        assertEquals(SpeakerState.Off, speaker.state.value)
        speaker.start(target.copy(sessionGeneration = 2))
        speaker.start(target.copy(authority = "another.local"))
        runCurrent()
        assertEquals(0, receiver.calls)
        speaker.start(target)
        assertEquals(SpeakerState.Connecting, speaker.state.value)
        speaker.start(target)
        runCurrent()
        assertEquals(SpeakerState.Playing, speaker.state.value)
        assertEquals(1, receiver.calls)
        speaker.stop()
        assertTrue(receiver.muted)
        assertEquals(SpeakerState.Off, speaker.state.value)
        advanceUntilIdle()
        assertTrue(receiver.released)
        assertEquals(1, receiver.calls)
    }

    @Test fun aConnectedSilentPeerWaitsUntilTheFirstPacketAndCanBeCancelled() = runTest {
        for (cancel in listOf(false, true)) {
            val packet = CompletableDeferred<Unit>()
            val receiver = Receiver().apply {
                listen = { waiting, live -> waiting(); packet.await(); live(); awaitCancellation() }
            }
            val speaker = CometSpeaker(this, Any()) { receiver }
            speaker.start(target)
            runCurrent()
            assertEquals(SpeakerState.Waiting, speaker.state.value)
            if (cancel) speaker.stop()
            packet.complete(Unit)
            runCurrent()
            assertEquals(if (cancel) SpeakerState.Off else SpeakerState.Playing, speaker.state.value)
            speaker.stop()
        }
    }

    @Test fun cancellationMutesNowAndOldCallbacksCannotChangeTheNewSession() = runTest {
        val release = CompletableDeferred<Unit>()
        val old = Receiver().apply {
            listen = { waiting, live ->
                try {
                    live()
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { release.await(); waiting(); live() }
                }
            }
        }
        val next = Receiver()
        val speaker = CometSpeaker(this, Any()) { if (it == target) old else next }
        speaker.start(target)
        runCurrent()
        speaker.stop()
        assertTrue(old.muted)
        speaker.start(target.copy(sessionGeneration = 2))
        runCurrent()
        assertEquals(SpeakerState.Connecting, speaker.state.value)
        assertEquals(0, next.calls)
        release.complete(Unit)
        runCurrent()
        assertTrue(old.released)
        assertEquals(1, next.calls)
        assertEquals(SpeakerState.Playing, speaker.state.value)
        speaker.stop()
        advanceUntilIdle()
        assertTrue(next.released)
    }

    @Test fun setupAndPlaybackFailuresAreLocalAndNeverRestartTheSpeaker() = runTest {
        for (expected in listOf(
            SpeakerState.ConnectionFailed, SpeakerState.OutputFailed, SpeakerState.TimedOut, SpeakerState.Off,
        )) {
            val receiver = Receiver().apply {
                listen = { _, live ->
                    when (expected) {
                        SpeakerState.TimedOut -> withTimeout(50) { delay(100) }
                        SpeakerState.OutputFailed -> throw PlaybackFailure()
                        SpeakerState.Off -> { live(); throw PlaybackInterrupted() }
                        else -> { live(); throw IOException() }
                    }
                }
            }
            val speaker = CometSpeaker(this, Any()) { receiver }
            speaker.start(target)
            advanceUntilIdle()
            assertEquals(expected, speaker.state.value)
            assertEquals(1, receiver.calls)
            assertTrue(receiver.released)
            speaker.stop()
            assertEquals(SpeakerState.Off, speaker.state.value)
        }
    }
}
