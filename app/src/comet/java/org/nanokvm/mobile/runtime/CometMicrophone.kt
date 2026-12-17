package org.nanokvm.mobile.runtime

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.nanokvm.mobile.runtime.MicrophoneState.Failure
import org.nanokvm.protocol.CometUsbMicrophone

internal interface CometMicStream {
    suspend fun checkUsb(): CometUsbMicrophone
    fun hasPermission(): Boolean
    suspend fun send(onLive: (MicrophoneMeter) -> Unit)
    /** Immediate mute even if a native operation has yet to unwind on the IO worker. */
    fun mute()
}

internal class MicrophoneCaptureFailure : IOException()

/** Access to the active attempt shares the console retirement lock. Never stores a grant. */
internal class CometMicrophone(
    private val scope: CoroutineScope,
    private val lock: Any,
    private val newStream: (ApprovedCoreDestination) -> CometMicStream?,
) : MicrophoneControls {
    private val status = MutableStateFlow<MicrophoneState>(MicrophoneState.Off)
    override val state = status.asStateFlow()
    private val singleSender = Mutex()
    private var stream: CometMicStream? = null
    private var job: Job? = null
    private var permission: CompletableDeferred<Boolean>? = null

    override fun start(destination: ApprovedCoreDestination) = synchronized(lock) {
        if (stream != null) return@synchronized
        val attempt = newStream(destination) ?: return@synchronized
        stream = attempt
        status.value = MicrophoneState.Checking
        job = scope.launch {
            val result = try {
                // A rapid stop/start must wait for the previous AudioRecord to be released.
                singleSender.withLock { runAttempt(attempt) }
            } catch (_: TimeoutCancellationException) {
                Failure.TimedOut
            } catch (e: CancellationException) {
                throw e
            } catch (_: MicrophoneCaptureFailure) {
                Failure.Capture
            } catch (_: SecurityException) {
                Failure.PermissionDenied
            } catch (_: Exception) {
                if (status.value == MicrophoneState.Checking) Failure.UsbUnavailable else Failure.Connection
            } catch (_: LinkageError) {
                Failure.Capture
            }
            synchronized(lock) {
                if (stream === attempt) {
                    stream = null
                    permission = null
                    job = null
                    status.value = result
                }
            }
        }
    }

    private suspend fun runAttempt(attempt: CometMicStream): Failure {
        when (attempt.checkUsb()) {
            CometUsbMicrophone.Disabled -> return Failure.UsbDisabled
            CometUsbMicrophone.Applying -> return Failure.UsbApplying
            CometUsbMicrophone.Unavailable -> return Failure.UsbUnavailable
            CometUsbMicrophone.Ready -> Unit
        }
        currentCoroutineContext().ensureActive()
        if (!attempt.hasPermission()) {
            val answer = CompletableDeferred<Boolean>()
            synchronized(lock) {
                if (stream !== attempt) throw CancellationException()
                permission = answer
                status.value = MicrophoneState.PermissionRequest()
            }
            if (!answer.await() || !attempt.hasPermission()) return Failure.PermissionDenied
        }
        synchronized(lock) {
            if (stream !== attempt) throw CancellationException()
            status.value = MicrophoneState.Connecting
        }
        attempt.send { meter ->
            synchronized(lock) {
                if (stream === attempt) status.value = MicrophoneState.Live(meter)
            }
        }
        return Failure.Connection
    }

    override fun permissionResult(request: MicrophoneState.PermissionRequest, granted: Boolean) {
        synchronized(lock) {
            if (status.value === request) {
                permission?.complete(granted)
                permission = null
            }
        }
    }

    override fun stop() = synchronized(lock) {
        stream?.mute()
        stream = null
        permission = null
        job?.cancel()
        job = null
        status.value = MicrophoneState.Off
    }
}
