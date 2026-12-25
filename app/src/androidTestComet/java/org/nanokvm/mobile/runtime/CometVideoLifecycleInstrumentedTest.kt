package org.nanokvm.mobile.runtime

import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.nanokvm.mobile.data.HostProfile
import org.nanokvm.protocol.CertificateFingerprint
import org.nanokvm.video.DecoderInputTooSmallException
import org.nanokvm.video.H264RendererListener
import org.nanokvm.video.H264RendererStatus
import org.nanokvm.video.NanoKvmVideoFailureReason

@RunWith(AndroidJUnit4::class)
class CometVideoLifecycleInstrumentedTest {
    @Test fun staleDestinationsAndRetiredSessionsCannotStartAudio() = runBlocking {
        Peer().use { peer ->
            val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                val profile = peer.connect(backend)
                val target = ApprovedCoreDestination(profile.id, profile.authority, backend.session.value.sessionGeneration)
                val mic = checkNotNull(backend.features.microphone)
                val speaker = checkNotNull(backend.features.speaker)
                fun assertAudioUnavailable(destination: ApprovedCoreDestination) {
                    mic.start(destination)
                    speaker.start(destination)
                    assertEquals(MicrophoneState.Off, mic.state.value)
                    assertEquals(SpeakerState.Off, speaker.state.value)
                }
                for (stale in listOf(
                    target.copy(profileId = "stale"), target.copy(authority = "other.local"),
                    target.copy(sessionGeneration = target.sessionGeneration + 1),
                )) assertAudioUnavailable(stale)
                mic.start(target)
                withTimeout(5000) { mic.state.first { it == MicrophoneState.Failure.UsbDisabled } }
                assertEquals(1, peer.usbReads.get())
                assertEquals(ConnectionState.Connected, backend.session.value.connection)
                speaker.start(target)
                withTimeout(5000) { speaker.state.first { it == SpeakerState.ConnectionFailed } }
                assertEquals(1, peer.audioRequests.get())
                backend.setForeground(false)
                assertAudioUnavailable(target)
                backend.setForeground(true)
                assertTrue(peer.secondMediaOpen.await(6, TimeUnit.SECONDS))
                peer.advertiseVideo()
                withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Connected } }
                assertAudioUnavailable(target)
                assertEquals(1, peer.usbReads.get())
                assertEquals(1, peer.audioRequests.get())
            } finally {
                backend.closeAndAwait()
            }
        }
    }

    @Test fun desktopActionsRequireTheCurrentApprovedForegroundSessionAndHdmi() = runBlocking {
        Peer().use { peer ->
            val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                val profile = peer.connect(backend)
                val target = ApprovedCoreDestination(profile.id, profile.authority, backend.session.value.sessionGeneration)
                val desktop = checkNotNull(backend.features.desktop)
                val request = DesktopRequest.Search(DesktopLauncher.WindowsSearch, "")
                fun send(to: ApprovedCoreDestination) = desktop.send(to, request, KeyboardLayout.Us)
                assertFalse(send(target.copy(profileId = "stale")))
                assertFalse(send(target.copy(authority = "other.local")))
                assertFalse(send(target.copy(sessionGeneration = target.sessionGeneration + 1)))
                peer.signal(false)
                withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Degraded } }
                assertFalse(send(target))
                peer.signal(true)
                withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Connected } }
                assertTrue(send(target))

                backend.setForeground(false)
                assertFalse(send(target))
                backend.setForeground(true)
                assertTrue(peer.secondMediaOpen.await(6, TimeUnit.SECONDS))
                assertFalse(send(target.copy(sessionGeneration = backend.session.value.sessionGeneration)))
                peer.advertiseVideo()
                val current = withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Connected } }
                assertFalse(send(target))
                assertTrue(send(target.copy(sessionGeneration = current.sessionGeneration)))
            } finally {
                backend.closeAndAwait()
            }
        }
    }

    @Test fun cancelWhileHdmiIsOff() = checkCancel(restore = false)

    @Test fun cancelAfterHdmiRestoresBeforeMedia() = checkCancel(restore = true)

    @Test fun cancelWithoutHdmiUpdate() = checkCancel(restore = null)

    private fun checkCancel(restore: Boolean?) = runBlocking {
        Peer().use { peer ->
            val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                peer.beginRetry(backend)
                if (restore != null) {
                    peer.signal(false)
                    val off = withTimeout(5000) { backend.session.first { it.status == ConsoleMessage.NoHdmiSignal } }
                    assertEquals(ConnectionState.Reconnecting, off.connection)
                    if (restore) {
                        peer.signal(true)
                        val on = withTimeout(5000) { backend.session.first { it.status is ConsoleMessage.ConnectingVideo } }
                        assertEquals(ConnectionState.Reconnecting, on.connection)
                    }
                }
                val retry = backend.session.value.sessionGeneration
                // Replay a callback already dispatched by OkHttp, even though cancel closes its socket.
                val media = backend.javaClass.getDeclaredField("media").apply { isAccessible = true }.get(backend) as WebSocket
                val listener = media.javaClass.declaredFields.single { WebSocketListener::class.java.isAssignableFrom(it.type) }
                    .apply { isAccessible = true }.get(media) as WebSocketListener
                backend.cancelReconnect()
                val stopped = backend.session.value
                assertEquals(ConsoleMessage.ReconnectCancelled, stopped.status)
                assertEquals(ConnectionState.Failed, stopped.connection)
                assertTrue(stopped.sessionGeneration > retry)
                listener.onMessage(object : WebSocket by media {
                    override fun send(text: String): Boolean = throw AssertionError("Retired listener sent " + text)
                }, CAPABILITIES)
                assertEquals(stopped, backend.session.value)
            } finally {
                backend.closeAndAwait()
            }
        }
    }

    @Test fun negotiationWhileHdmiIsOffIsDegraded() = runBlocking {
        Peer().use { peer ->
            val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                peer.beginRetry(backend)
                peer.signal(false)
                withTimeout(5000) { backend.session.first { it.status == ConsoleMessage.NoHdmiSignal } }
                peer.advertiseVideo()
                val ready = withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Degraded } }
                assertEquals(ConsoleMessage.NoHdmiSignal, ready.status)
                backend.cancelReconnect()
                assertEquals(ready, backend.session.value)
                peer.signal(true)
                withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Connected } }
                Unit
            } finally {
                backend.closeAndAwait()
            }
        }
    }

    @Test fun restorationAndResizeBeforeMediaRestartDecoderOnce() = checkRestoration(mediaFirst = false)

    @Test fun restorationAndResizeAfterMediaRestartDecoderOnce() = checkRestoration(mediaFirst = true)

    private fun checkRestoration(mediaFirst: Boolean) = runBlocking {
        Peer().use { peer ->
            ImageReader.newInstance(64, 64, ImageFormat.PRIVATE, 2).use { target ->
                val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
                try {
                    peer.beginRetry(backend)
                    backend.attachVideoSurface(target.surface)
                    assertEquals(Unit, peer.keyframes.poll(5, TimeUnit.SECONDS))
                    peer.signal(false)
                    withTimeout(5000) { backend.session.first { it.status == ConsoleMessage.NoHdmiSignal } }
                    if (mediaFirst) {
                        peer.advertiseVideo()
                        withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Degraded } }
                    }
                    peer.restoreAt64x64()
                    val restored = withTimeout(5000) {
                        backend.session.first { it.remoteWidth == 64 && it.status != ConsoleMessage.NoHdmiSignal }
                    }
                    assertEquals(if (mediaFirst) ConnectionState.Connected else ConnectionState.Reconnecting, restored.connection)
                    if (!mediaFirst) {
                        peer.advertiseVideo()
                        withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Connected } }
                    }
                    // Every decoder start requests exactly one fresh IDR on this socket.
                    assertEquals(Unit, peer.keyframes.poll(5, TimeUnit.SECONDS))
                    assertNull("One streamer update restarted twice", peer.keyframes.poll(350, TimeUnit.MILLISECONDS))
                } finally {
                    backend.closeAndAwait()
                }
            }
        }
    }

    @Test fun localDecoderFailureCanRequestOneFreshKeyframeBeforeReportingVideoFailure() =
        checkDecoderFailure(IllegalStateException("Decoder unavailable"), allowFallback = Build.VERSION.SDK_INT >= 29)

    @Test fun oversizedInputIsNotRetriedOrReportedAsACometProtocolFailure() =
        checkDecoderFailure(DecoderInputTooSmallException(1024, 512), allowFallback = false)

    private fun checkDecoderFailure(cause: Exception, allowFallback: Boolean) = runBlocking {
        Peer().use { peer ->
            ImageReader.newInstance(1920, 1080, ImageFormat.PRIVATE, 2).use { target ->
                val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
                try {
                    peer.connect(backend)
                    val generation = backend.session.value.sessionGeneration
                    backend.attachVideoSurface(target.surface)
                    assertEquals(Unit, peer.keyframes.poll(5, TimeUnit.SECONDS))
                    // Simulate platform codec failure without depending on a specific vendor's decoder.
                    val renderer = backend.javaClass.getDeclaredField("renderer").apply { isAccessible = true }.get(backend)
                    val listener = renderer.javaClass.getDeclaredField("listener").apply { isAccessible = true }
                        .get(renderer) as H264RendererListener
                    val executor = renderer.javaClass.getDeclaredField("callbackExecutor").apply { isAccessible = true }
                        .get(renderer) as java.util.concurrent.Executor
                    fun fail() = executor.execute { listener.onStatusChanged(H264RendererStatus.Error(cause, false)) }
                    fail()
                    if (allowFallback) {
                        assertEquals(Unit, peer.keyframes.poll(5, TimeUnit.SECONDS))
                        // A device without a second decoder may already have reported the terminal error.
                        if (backend.session.value.connection == ConnectionState.Connected) {
                            assertEquals(generation, backend.session.value.sessionGeneration)
                            fail()
                        }
                    }
                    val failed = withTimeout(5000) { backend.session.first { it.connection == ConnectionState.Failed } }
                    assertEquals(ConsoleMessage.VideoFailed(VideoTransportDescriptor.DirectH264,
                        NanoKvmVideoFailureReason.Decoder), failed.status)
                    assertTrue(generation < failed.sessionGeneration)
                    assertNull("Decoder retries must be bounded", peer.keyframes.poll(350, TimeUnit.MILLISECONDS))
                } finally {
                    backend.closeAndAwait()
                }
            }
        }
    }

    @Test fun closeAndAwaitWaitsForDecoder() = checkClose(detachFirst = false)

    @Test fun repeatedCloseAfterSurfaceDetachWaitsForDecoder() = checkClose(detachFirst = true)

    private fun checkClose(detachFirst: Boolean) = runBlocking {
        Peer().use { peer ->
            ImageReader.newInstance(1920, 1080, ImageFormat.PRIVATE, 2).use { target ->
                val backend = CometConsoleBackend(InstrumentationRegistry.getInstrumentation().targetContext)
                val resume = CountDownLatch(1)
                try {
                    peer.connect(backend)
                    val existing = Thread.getAllStackTraces().keys
                    backend.attachVideoSurface(target.surface)
                    val codec = Thread.getAllStackTraces().keys.filterIsInstance<HandlerThread>()
                        .single { it !in existing && it.name == "NanoKVM-H264-decoder" }
                    val paused = CountDownLatch(1)
                    assertTrue(Handler(codec.looper).post {
                        paused.countDown()
                        resume.await(20, TimeUnit.SECONDS)
                    })
                    assertTrue(paused.await(5, TimeUnit.SECONDS))
                    if (detachFirst) {
                        backend.detachVideoSurface(target.surface)
                        backend.close()
                        backend.close()
                    }
                    val closing = async(Dispatchers.IO) { backend.closeAndAwait() }
                    assertNull("Shutdown returned with the codec paused", withTimeoutOrNull(1500) { closing.await() })
                    resume.countDown()
                    withTimeout(8000) { closing.await() }
                } finally {
                    resume.countDown()
                    backend.closeAndAwait()
                }
            }
        }
    }

    private companion object {
        const val CAPABILITIES = """{"event_type":"media","event":{"video":{"h264":{}}}}"""
    }

    private class Peer : AutoCloseable {
        val usbReads = java.util.concurrent.atomic.AtomicInteger()
        val audioRequests = java.util.concurrent.atomic.AtomicInteger()
        val control = AtomicReference<WebSocket>()
        val secondMediaOpen = CountDownLatch(1)
        private val media = AtomicReference<WebSocket>()
        val keyframes = java.util.concurrent.LinkedBlockingQueue<Unit>()
        private val leaf = HeldCertificate.Builder().commonName("localhost").build()
        private val server = MockWebServer()

        init {
            server.useHttps(HandshakeCertificates.Builder().heldCertificate(leaf).build().sslSocketFactory(), false)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl?.encodedPath) {
                    "/api/auth/login" -> MockResponse().addHeader("Set-Cookie", "auth_token=fixture; Path=/; Secure")
                    "/api/streamer/set_params", "/api/auth/check" -> MockResponse()
                    "/api/ws" -> MockResponse().withWebSocketUpgrade(socket(false))
                    "/api/media/ws" -> MockResponse().withWebSocketUpgrade(socket(true))
                    "/pion/ws" -> {
                        audioRequests.incrementAndGet()
                        MockResponse().setResponseCode(503)
                    }
                    "/api/system/otg_functions" -> {
                        usbReads.incrementAndGet()
                        MockResponse().setBody("""{"ok":true,"result":{"enable_mic":false}}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
            server.start()
        }

        suspend fun connect(backend: CometConsoleBackend): HostProfile {
            val profile = HostProfile(host = "127.0.0.1", port = server.port,
                trustedCertificateSha256 = CertificateFingerprint.from(leaf.certificate).hex)
            assertEquals(ConnectOutcome.Connected, backend.connect(ConnectRequest(profile, "fixture".toCharArray())))
            withTimeout(8000) { backend.session.first { it.connection == ConnectionState.Connected } }
            return profile
        }

        suspend fun beginRetry(backend: CometConsoleBackend) {
            connect(backend)
            control.get().close(1001, "fixture interruption")
            withTimeout(6000) { backend.session.first { it.connection == ConnectionState.Failed } }
            backend.reconnect()
            assertTrue(secondMediaOpen.await(6, TimeUnit.SECONDS))
            assertEquals(ConnectionState.Reconnecting, backend.session.value.connection)
        }

        fun signal(on: Boolean) {
            check(control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":$on}}}}"""))
        }

        fun restoreAt64x64() {
            check(control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":true},"source":{"resolution":{"width":64,"height":64}}}}}"""))
        }

        fun advertiseVideo() {
            check(media.get().send(CAPABILITIES))
        }

        private fun socket(video: Boolean) = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!video) control.set(webSocket)
                else if (media.getAndSet(webSocket) == null) advertiseVideo()
                else secondMediaOpen.countDown()
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (bytes.hex() == "00") webSocket.send(byteArrayOf(-1).toByteString())
                if (video && bytes.hex() == "01") keyframes.add(Unit)
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }
        }

        override fun close() = server.close()
    }
}
