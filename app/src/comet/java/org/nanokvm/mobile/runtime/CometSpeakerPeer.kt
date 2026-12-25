package org.nanokvm.mobile.runtime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat
import livekit.org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import org.nanokvm.protocol.CometClient

/** Receive HDMI sound through Android's normal media route, without opening a recorder. */
internal class CometSpeakerPeer(context: Context, client: CometClient) :
    CometAudioPeer(context, client, CometAudioRole.Speaker), CometSpeakerStream {

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()
    private val manager = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                fail(PlaybackInterrupted())
            }
        }
        .build()
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) fail(PlaybackInterrupted())
        }
    }
    private var registered = false
    private var focused = false

    override suspend fun listen(onWaiting: () -> Unit, onLive: () -> Unit) = stream(onWaiting, onLive)

    override fun configure(builder: JavaAudioDeviceModule.Builder) {
        builder.setAudioAttributes(attributes)
            .setUseStereoOutput(true)
            .setAudioTrackStateCallback(playback)
            .setAudioTrackErrorCallback(playback)
    }

    override fun addAudio(native: PeerConnectionFactory, connection: PeerConnection): RtpTransceiver =
        checkNotNull(connection.addTransceiver(MEDIA_TYPE_AUDIO, RtpTransceiver.RtpTransceiverInit(RECV_ONLY)))

    override fun startDevice(connection: PeerConnection) {
        ContextCompat.registerReceiver(
            context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
        focused = manager?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!focused) throw PlaybackFailure()
        connection.setAudioPlayout(true)
    }

    override fun releaseResources() {
        if (registered) runCatching { context.unregisterReceiver(unplugged) }
        if (focused) runCatching { manager?.abandonAudioFocusRequest(focus) }
    }

    private val playback = object : JavaAudioDeviceModule.AudioTrackStateCallback,
        JavaAudioDeviceModule.AudioTrackErrorCallback {
        override fun onWebRtcAudioTrackStart() = deviceStarted()
        override fun onWebRtcAudioTrackStop() = fail(PlaybackFailure())
        override fun onWebRtcAudioTrackInitError(error: String) = fail(PlaybackFailure())
        override fun onWebRtcAudioTrackStartError(
            code: JavaAudioDeviceModule.AudioTrackStartErrorCode,
            error: String,
        ) = fail(PlaybackFailure())
        override fun onWebRtcAudioTrackError(error: String) = fail(PlaybackFailure())
    }
}
