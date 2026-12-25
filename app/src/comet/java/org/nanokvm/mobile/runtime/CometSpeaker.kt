package org.nanokvm.mobile.runtime

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface CometSpeakerStream {
    suspend fun listen(onWaiting: () -> Unit, onLive: () -> Unit)
    fun mute()
}

internal class PlaybackFailure : IOException()
internal class PlaybackInterrupted : IOException()

/** The console lock ties a listen request to the authenticated foreground session. */
internal class CometSpeaker(
    private val scope: CoroutineScope,
    private val lock: Any,
    private val newStream: (ApprovedCoreDestination) -> CometSpeakerStream?,
) : SpeakerControls {
    private val status = MutableStateFlow(SpeakerState.Off)
    override val state = status.asStateFlow()
    private val singlePlayer = Mutex()
    private var stream: CometSpeakerStream? = null
    private var job: Job? = null

    override fun start(destination: ApprovedCoreDestination) = synchronized(lock) {
        if (stream != null) return@synchronized
        val attempt = newStream(destination) ?: return@synchronized
        stream = attempt
        status.value = SpeakerState.Connecting
        job = scope.launch {
            val result = try {
                // Wait for the old output and audio focus to be released on a fast restart.
                singlePlayer.withLock {
                    attempt.listen(
                        onWaiting = { update(attempt, SpeakerState.Waiting) },
                        onLive = { update(attempt, SpeakerState.Playing) },
                    )
                }
                SpeakerState.ConnectionFailed
            } catch (_: TimeoutCancellationException) {
                SpeakerState.TimedOut
            } catch (e: CancellationException) {
                throw e
            } catch (_: PlaybackInterrupted) {
                SpeakerState.Off
            } catch (_: PlaybackFailure) {
                SpeakerState.OutputFailed
            } catch (_: LinkageError) {
                SpeakerState.OutputFailed
            } catch (_: Exception) {
                SpeakerState.ConnectionFailed
            }
            synchronized(lock) {
                if (stream === attempt) {
                    stream = null
                    job = null
                    status.value = result
                }
            }
        }
    }

    private fun update(attempt: CometSpeakerStream, value: SpeakerState) = synchronized(lock) {
        if (stream === attempt) status.value = value
    }

    override fun stop() = synchronized(lock) {
        stream?.mute()
        stream = null
        job?.cancel()
        job = null
        status.value = SpeakerState.Off
    }
}
