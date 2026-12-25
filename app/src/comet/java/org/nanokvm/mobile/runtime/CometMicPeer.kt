package org.nanokvm.mobile.runtime

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.RtpTransceiver.RtpTransceiverDirection.SEND_ONLY
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import org.nanokvm.protocol.CometClient

internal class CometMicPeer(context: Context, client: CometClient) :
    CometAudioPeer(context, client, CometAudioRole.Microphone), CometMicStream {
    private val meter = MicrophoneMeter()
    private var source: AudioSource? = null
    private var track: AudioTrack? = null

    override suspend fun checkUsb() = client.usbMicrophone()

    override fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override suspend fun send(onLive: (MicrophoneMeter) -> Unit) = stream { onLive(meter) }

    override fun configure(builder: JavaAudioDeviceModule.Builder) {
        builder.setAudioBufferCallback { buffer, format, _, _, bytes, captureTimeNs ->
            if (format == AudioFormat.ENCODING_PCM_16BIT) meter.acceptPcm16(buffer, bytes)
            captureTimeNs
        }.setUseStereoInput(false)
            .setAudioRecordStateCallback(recording)
            .setAudioRecordErrorCallback(recording)
    }

    override fun addAudio(native: PeerConnectionFactory, connection: PeerConnection): RtpTransceiver {
        val constraints = MediaConstraints().apply {
            listOf("googEchoCancellation", "googAutoGainControl", "googNoiseSuppression").forEach {
                optional.add(MediaConstraints.KeyValuePair(it, "false"))
            }
        }
        val input = native.createAudioSource(constraints).also { source = it }
        val mic = native.createAudioTrack("microphone", input).also { track = it }
        check(mic.setEnabled(false))
        return checkNotNull(connection.addTransceiver(
            mic, RtpTransceiver.RtpTransceiverInit(SEND_ONLY, listOf("mic")),
        ))
    }

    override fun startDevice(connection: PeerConnection) {
        if (!hasPermission()) throw SecurityException()
        connection.setAudioRecording(true)
    }

    override fun enableTrack() {
        check(checkNotNull(track).setEnabled(true))
    }

    override fun releaseResources() {
        runCatching { track?.dispose() }
        runCatching { source?.dispose() }
    }

    private val recording = object : JavaAudioDeviceModule.AudioRecordStateCallback,
        JavaAudioDeviceModule.AudioRecordErrorCallback {
        override fun onWebRtcAudioRecordStart() = deviceStarted()
        override fun onWebRtcAudioRecordStop() = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordInitError(error: String) = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordStartError(
            code: JavaAudioDeviceModule.AudioRecordStartErrorCode,
            error: String,
        ) = fail(MicrophoneCaptureFailure())
        override fun onWebRtcAudioRecordError(error: String) = fail(MicrophoneCaptureFailure())
    }
}
