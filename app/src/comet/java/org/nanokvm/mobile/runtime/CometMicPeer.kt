package org.nanokvm.mobile.runtime

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.DataChannel
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.MediaStream
import livekit.org.webrtc.MediaStreamTrack
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
import livekit.org.webrtc.SdpObserver
import livekit.org.webrtc.SessionDescription
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.nanokvm.protocol.CometClient
import org.nanokvm.video.NanoKvmWebRtcRuntime

/**
 * One foreground mic attempt. All peer calls and disposal run on the owning IO coroutine,
 * never on WebRTC's native callback threads. The Direct H.264 and HID sockets stay untouched.
 */
internal class CometMicPeer(
    private val context: Context,
    private val client: CometClient,
) : CometMicStream {
    private sealed interface Event {
        data object Open : Event
        data object Connected : Event
        data object Recording : Event
        class Remote(val text: String) : Event
        class Local(val text: String) : Event
    }

    private val events = Channel<Event>(96)
    private val captureLock = Any()
    private val meter = MicrophoneMeter()
    private var stopped = false
    private var audio: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private var peer: PeerConnection? = null
    private var transceiver: RtpTransceiver? = null
    private var answered = false
    private val earlyIce = mutableListOf<IceCandidate>()

    override suspend fun checkUsb() = client.usbMicrophone()

    override fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun mute() {
        synchronized(captureLock) {
            stopped = true
            audio?.setMicrophoneMute(true)
        }
    }

    override suspend fun send(onLive: (MicrophoneMeter) -> Unit) {
        currentCoroutineContext().ensureActive()
        val socket = client.openMicrophoneSocket(signalling)
        try {
            withTimeout(20_000) {
                check(events.receive() === Event.Open)
                socket.write(CometMicSignalling.CONFIG)
                val connection = createPeer()
                val offer = requireNotNull(sdp { connection.createOffer(it, MediaConstraints()) })
                sdp { connection.setLocalDescription(it, offer) }
                // Local ICE callbacks queue until the appliance has the offer.
                socket.write(CometMicSignalling.offer(offer.description))
                // Recording can be reported as early as setLocalDescription. Only unmute
                // once the recorder and a connected, negotiated send-only peer are both ready.
                var connected = false
                var recordingStarted = false
                while (!connected || !recordingStarted) {
                    val event = events.receive()
                    currentCoroutineContext().ensureActive()
                    when (event) {
                        Event.Connected -> if (!connected) {
                            check(answered && transceiver?.currentDirection == SEND_ONLY)
                            if (!hasPermission()) throw SecurityException()
                            connected = true
                            connection.setAudioRecording(true)
                        }
                        Event.Recording -> recordingStarted = true
                        else -> process(socket, connection, event)
                    }
                }
                currentCoroutineContext().ensureActive()
                check(checkNotNull(track).setEnabled(true))
                synchronized(captureLock) {
                    check(!stopped)
                    audio?.setMicrophoneMute(false)
                }
            }
            currentCoroutineContext().ensureActive()
            onLive(meter)
            while (true) {
                val event = events.receive()
                currentCoroutineContext().ensureActive()
                if (event != Event.Connected && event != Event.Recording) process(socket, checkNotNull(peer), event)
            }
        } finally {
            mute()
            events.cancel()
            runCatching { track?.setEnabled(false) }
            runCatching { peer?.setAudioRecording(false) }
            socket.close(1000, null)
            runCatching { peer?.close() }
            runCatching { peer?.dispose() }
            runCatching { track?.dispose() }
            runCatching { source?.dispose() }
            runCatching { factory?.dispose() }
            val device = synchronized(captureLock) { audio.also { audio = null } }
            device?.release()
        }
    }

    private fun createPeer(): PeerConnection {
        NanoKvmWebRtcRuntime.initializeNative(context)
        val device = JavaAudioDeviceModule.builder(context)
            .setSampleRate(48_000)
            .setAudioFormat(AudioFormat.ENCODING_PCM_16BIT)
            .setAudioBufferCallback { buffer, format, _, _, bytes, captureTimeNs ->
                if (format == AudioFormat.ENCODING_PCM_16BIT) meter.acceptPcm16(buffer, bytes)
                captureTimeNs
            }
            .setUseStereoInput(false)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .setAudioRecordStateCallback(recording)
            .setAudioRecordErrorCallback(recording)
            .createAudioDeviceModule()
        synchronized(captureLock) {
            audio = device
            device.setMicrophoneMute(true)
            check(!stopped)
        }
        val native = PeerConnectionFactory.builder().setAudioDeviceModule(device)
            .createPeerConnectionFactory().also { factory = it }
        // Direct LAN/VPN ICE. No external STUN service or relay is configured.
        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val connection = checkNotNull(native.createPeerConnection(config, observer)).also { peer = it }
        connection.setAudioPlayout(false)
        connection.setAudioRecording(false)
        val constraints = MediaConstraints().apply {
            listOf("googEchoCancellation", "googAutoGainControl", "googNoiseSuppression").forEach {
                optional.add(MediaConstraints.KeyValuePair(it, "false"))
            }
        }
        val input = native.createAudioSource(constraints).also { source = it }
        val mic = native.createAudioTrack("microphone", input).also { track = it }
        check(mic.setEnabled(false))
        val sender = checkNotNull(connection.addTransceiver(
            mic, RtpTransceiver.RtpTransceiverInit(SEND_ONLY, listOf("mic")),
        )).also { transceiver = it }
        val opus = native.getRtpSenderCapabilities(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)
            .codecs.filter { it.name.equals("opus", ignoreCase = true) && it.clockRate == 48_000 }
        check(opus.isNotEmpty() && sender.setCodecPreferences(opus).isSuccess)
        return connection
    }

    private suspend fun process(socket: WebSocket, connection: PeerConnection, event: Event) {
        when (event) {
            is Event.Local -> socket.write(event.text)
            is Event.Remote -> when (val message = CometMicSignalling.parse(event.text)) {
                is CometMicSignalling.Answer -> {
                    check(!answered)
                    val answer = SessionDescription(SessionDescription.Type.ANSWER, message.sdp)
                    sdp { connection.setRemoteDescription(it, answer) }
                    check(transceiver?.currentDirection == SEND_ONLY)
                    answered = true
                    earlyIce.forEach { connection.addIceCandidate(it) }
                    earlyIce.clear()
                }
                is CometMicSignalling.Candidate -> {
                    val candidate = IceCandidate(message.mid, message.index, message.value)
                    if (answered) {
                        connection.addIceCandidate(candidate)
                    } else {
                        check(earlyIce.size < 64)
                        earlyIce.add(candidate)
                    }
                }
                CometMicSignalling.Ignore -> Unit
            }
            else -> throw IOException()
        }
    }

    private fun WebSocket.write(message: String) {
        if (!send(message)) throw IOException()
    }

    private suspend fun sdp(start: (SdpObserver) -> Unit): SessionDescription? =
        suspendCancellableCoroutine { result ->
            start(object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription) = result.resume(description)
                override fun onSetSuccess() = result.resume(null)
                override fun onCreateFailure(reason: String) = result.resumeWithException(IOException())
                override fun onSetFailure(reason: String) = result.resumeWithException(IOException())
            })
        }

    private fun post(event: Event) {
        if (events.trySend(event).isFailure) fail()
    }

    private fun fail(error: IOException = IOException()) {
        mute()
        events.close(error)
    }

    private val signalling = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) = post(Event.Open)
        override fun onMessage(webSocket: WebSocket, text: String) {
            if (text.length > CometMicSignalling.MAX_MESSAGE) fail() else post(Event.Remote(text))
        }
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = fail()
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            fail()
            webSocket.close(1000, null)
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = fail()
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = fail()
    }

    private val recording = object : JavaAudioDeviceModule.AudioRecordStateCallback,
        JavaAudioDeviceModule.AudioRecordErrorCallback {
        override fun onWebRtcAudioRecordStart() = post(Event.Recording)
        override fun onWebRtcAudioRecordStop() = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordInitError(error: String) = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordStartError(
            code: JavaAudioDeviceModule.AudioRecordStartErrorCode,
            error: String,
        ) = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordError(error: String) = fail(MicrophoneCaptureFailure())
    }

    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            post(Event.Local(CometMicSignalling.candidate(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)))
        }

        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            if (state == PeerConnection.IceGatheringState.COMPLETE) post(Event.Local(CometMicSignalling.COMPLETE))
        }

        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
            when (state) {
                PeerConnection.PeerConnectionState.CONNECTED -> post(Event.Connected)
                PeerConnection.PeerConnectionState.DISCONNECTED,
                PeerConnection.PeerConnectionState.FAILED,
                PeerConnection.PeerConnectionState.CLOSED -> fail()
                else -> Unit
            }
        }

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            if (state == PeerConnection.IceConnectionState.FAILED) fail()
        }
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = fail()
        override fun onRenegotiationNeeded() = Unit
    }
}
