package org.nanokvm.mobile.runtime

import android.content.Context
import android.media.AudioFormat
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import livekit.org.webrtc.DataChannel
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.MediaStream
import livekit.org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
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
 * One foreground, one-way audio connection. Speaker and microphone each own a peer so
 * stopping one never renegotiates the other or touches the Direct video and HID sockets.
 * Native peer calls and disposal stay on the owning IO coroutine.
 */
internal abstract class CometAudioPeer(
    protected val context: Context,
    protected val client: CometClient,
    private val role: CometAudioRole,
) {
    private sealed interface Event {
        data object Open : Event
        data object Connected : Event
        data object Started : Event
        data object FirstPacket : Event
        class PacketCount(val count: Long) : Event
        class Remote(val text: String) : Event
        class Local(val text: String) : Event
    }

    private val direction = if (role == CometAudioRole.Speaker) RECV_ONLY else SEND_ONLY
    private val events = Channel<Event>(96)
    private val deviceLock = Any()
    private var stopped = false
    private var audio: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var transceiver: RtpTransceiver? = null
    private var answered = false
    private val earlyIce = mutableListOf<IceCandidate>()

    protected abstract fun configure(builder: JavaAudioDeviceModule.Builder)
    protected abstract fun addAudio(native: PeerConnectionFactory, connection: PeerConnection): RtpTransceiver
    protected abstract fun startDevice(connection: PeerConnection)
    protected open fun enableTrack() = Unit
    protected abstract fun releaseResources()

    /** Synchronous even if the worker is blocked in an SDP or native audio operation. */
    fun mute() {
        synchronized(deviceLock) {
            stopped = true
            audio?.setMicrophoneMute(true)
            audio?.setSpeakerMute(true)
        }
    }

    protected fun deviceStarted() = post(Event.Started)

    protected suspend fun stream(onWaiting: () -> Unit = {}, onLive: () -> Unit) {
        currentCoroutineContext().ensureActive()
        val socket = client.openAudioSocket(signalling)
        try {
            var firstPacket = false
            withTimeout(20_000) {
                check(events.receive() === Event.Open)
                socket.write(role.config)
                val connection = createPeer()
                val offer = requireNotNull(sdp { connection.createOffer(it, MediaConstraints()) })
                sdp { connection.setLocalDescription(it, offer) }
                // Local ICE callbacks queue until the appliance has the offer.
                socket.write(CometAudioSignalling.offer(offer.description))
                var connected = false
                var started = false
                while (!connected || !started) {
                    val event = events.receive()
                    currentCoroutineContext().ensureActive()
                    when (event) {
                        Event.Connected -> if (!connected) {
                            check(answered && transceiver?.currentDirection == direction)
                            startDevice(connection)
                            connected = true
                        }
                        Event.Started -> started = true
                        Event.FirstPacket -> firstPacket = true
                        else -> process(socket, connection, event)
                    }
                }
                currentCoroutineContext().ensureActive()
                enableTrack()
                synchronized(deviceLock) {
                    check(!stopped)
                    when (role) {
                        CometAudioRole.Microphone -> audio?.setMicrophoneMute(false)
                        CometAudioRole.Speaker -> audio?.setSpeakerMute(false)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            // HDMI may be silent for a long time. Don't mistake a successful ICE
            // handshake or the start of the output device for media from the host.
            val receiver = if (role == CometAudioRole.Speaker) checkNotNull(transceiver).receiver else null
            val connection = checkNotNull(peer)
            var waiting = receiver != null && !firstPacket
            if (waiting) onWaiting() else onLive()
            var lastCount: Long? = null
            while (true) {
                // The first packet callback fires only once. HDMI audio can then stop
                // and resume without any ICE or signalling change. Only sample the
                // receiver counter while listening, never the audio samples themselves.
                val event = if (receiver != null && firstPacket) {
                    withTimeoutOrNull(2_000) { events.receive() }
                } else events.receive()
                currentCoroutineContext().ensureActive()
                when (event) {
                    null -> connection.getStats(checkNotNull(receiver)) { report ->
                        val incoming = report.statsMap.values.firstOrNull { it.type == "inbound-rtp" }
                        val count = incoming?.members?.get("packetsReceived") as? Number
                        if (count != null) post(Event.PacketCount(count.toLong()))
                    }
                    is Event.PacketCount -> {
                        val stalled = lastCount == event.count
                        lastCount = event.count
                        if (stalled != waiting) {
                            waiting = stalled
                            if (waiting) onWaiting() else onLive()
                        }
                    }
                    Event.FirstPacket -> if (!firstPacket) {
                        firstPacket = true
                        waiting = false
                        onLive()
                    }
                    Event.Connected, Event.Started -> Unit
                    else -> process(socket, connection, event)
                }
            }
        } finally {
            mute()
            events.cancel()
            runCatching { peer?.setAudioPlayout(false) }
            runCatching { peer?.setAudioRecording(false) }
            socket.close(1000, null)
            runCatching { peer?.close() }
            runCatching { peer?.dispose() }
            releaseResources()
            runCatching { factory?.dispose() }
            val device = synchronized(deviceLock) { audio.also { audio = null } }
            device?.release()
        }
    }

    private fun createPeer(): PeerConnection {
        NanoKvmWebRtcRuntime.initializeNative(context)
        val device = JavaAudioDeviceModule.builder(context)
            .setSampleRate(48_000)
            .setAudioFormat(AudioFormat.ENCODING_PCM_16BIT)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .setEnableVolumeLogger(false)
            .also(::configure)
            .createAudioDeviceModule()
        synchronized(deviceLock) {
            audio = device
            device.setMicrophoneMute(true)
            device.setSpeakerMute(true)
            if (role == CometAudioRole.Speaker) device.setAudioRecordEnabled(false)
            check(!stopped)
        }
        val native = PeerConnectionFactory.builder().setAudioDeviceModule(device)
            .createPeerConnectionFactory().also { factory = it }
        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val connection = checkNotNull(native.createPeerConnection(config, observer)).also { peer = it }
        connection.setAudioPlayout(false)
        connection.setAudioRecording(false)
        val media = addAudio(native, connection).also { transceiver = it }
        val capabilities = if (role == CometAudioRole.Speaker) {
            media.receiver.SetObserver { if (it == MEDIA_TYPE_AUDIO) post(Event.FirstPacket) }
            native.getRtpReceiverCapabilities(MEDIA_TYPE_AUDIO)
        } else {
            native.getRtpSenderCapabilities(MEDIA_TYPE_AUDIO)
        }
        val opus = capabilities.codecs.filter { it.name.equals("opus", ignoreCase = true) && it.clockRate == 48_000 }
        check(opus.isNotEmpty() && media.setCodecPreferences(opus).isSuccess)
        return connection
    }

    private suspend fun process(socket: WebSocket, connection: PeerConnection, event: Event) {
        when (event) {
            is Event.Local -> socket.write(event.text)
            is Event.Remote -> when (val message = CometAudioSignalling.parse(event.text, role)) {
                is CometAudioSignalling.Answer -> {
                    check(!answered)
                    val answer = SessionDescription(SessionDescription.Type.ANSWER, message.sdp)
                    sdp { connection.setRemoteDescription(it, answer) }
                    check(transceiver?.currentDirection == direction)
                    answered = true
                    earlyIce.forEach { connection.addIceCandidate(it) }
                    earlyIce.clear()
                }
                is CometAudioSignalling.Candidate -> {
                    val candidate = IceCandidate(message.mid, message.index, message.value)
                    if (answered) {
                        connection.addIceCandidate(candidate)
                    } else {
                        check(earlyIce.size < 64)
                        earlyIce.add(candidate)
                    }
                }
                CometAudioSignalling.Ignore -> Unit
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

    protected fun fail(error: IOException = IOException()) {
        mute()
        events.close(error)
    }

    private val signalling = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) = post(Event.Open)
        override fun onMessage(webSocket: WebSocket, text: String) {
            if (text.length > CometAudioSignalling.MAX_MESSAGE) fail() else post(Event.Remote(text))
        }
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = fail()
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            fail()
            webSocket.close(1000, null)
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = fail()
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = fail()
    }

    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            post(Event.Local(CometAudioSignalling.candidate(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)))
        }

        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
            if (state == PeerConnection.IceGatheringState.COMPLETE) post(Event.Local(CometAudioSignalling.COMPLETE))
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
