package org.nanokvm.video

import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NanoKvmDecoderReleaseInstrumentedTest {
    @Test fun ordinaryCloseWaitsForDecoder() = withBlockedDecoder {
        val close = session.closeAndAwaitDecoderRelease()
        session.close()
        assertFalse(close.isDone)
        resume.countDown()
        close.get(8, TimeUnit.SECONDS)
    }

    @Test fun connectingListenerCanCloseAndAwaitBeforeSocketStarts() {
        MockWebServer().use { server ->
            server.start()
            ImageReader.newInstance(64, 64, ImageFormat.PRIVATE, 2).use { target ->
                val closed = CountDownLatch(1)
                lateinit var session: NanoKvmVideoSession
                session = NanoKvmVideoSession(OkHttpClient(), server.url("/"), "fixture", object : NanoKvmVideoListener {
                    override fun onStatusChanged(status: NanoKvmVideoStatus) {
                        if (status == NanoKvmVideoStatus.Connecting(NanoKvmVideoTransport.H264)) {
                            session.closeAndAwaitDecoderRelease().get(5, TimeUnit.SECONDS)
                            closed.countDown()
                        }
                    }
                })
                try {
                    session.start(target.surface)
                    assertTrue("Connecting callback could not await close", closed.await(1, TimeUnit.SECONDS))
                    assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
                } finally {
                    session.closeAndAwaitDecoderRelease().get(5, TimeUnit.SECONDS)
                }
            }
        }
    }

    @Test fun twoClosesDuringAutoFallbackWaitForReleaseAndSuppressMjpeg() = withBlockedDecoder {
        failH264()
        val first = session.closeAndAwaitDecoderRelease()
        val second = session.closeAndAwaitDecoderRelease()
        assertFalse(first.isDone)
        assertFalse(second.isDone)
        resume.countDown()
        first.get(8, TimeUnit.SECONDS)
        second.get(8, TimeUnit.SECONDS)
        codec.join(5000)
        assertFalse(codec.isAlive)
        assertNull("Retired AUTO fallback opened MJPEG", server.takeRequest(250, TimeUnit.MILLISECONDS))
    }

    @Test fun replacementWaitsForFallbackDecoderOnTheSameSurface() = withBlockedDecoder {
        failH264()
        session.start(target.surface, NanoKvmVideoConfig(preference = NanoKvmVideoPreference.H264))
        assertNull("Replacement started before release", server.takeRequest(250, TimeUnit.MILLISECONDS))
        resume.countDown()
        assertEquals("/api/stream/h264/direct", server.takeRequest(8, TimeUnit.SECONDS)?.path)
        codec.join(5000)
        assertNull("Stale AUTO fallback opened MJPEG", server.takeRequest(250, TimeUnit.MILLISECONDS))
    }

    private fun withBlockedDecoder(check: Fixture.() -> Unit) {
        Fixture().use { fixture ->
            fixture.start()
            fixture.check()
        }
    }

    private class Fixture : AutoCloseable {
        val target = ImageReader.newInstance(1920, 1080, ImageFormat.PRIVATE, 2)
        val resume = CountDownLatch(1)
        val server = MockWebServer()
        private val allowReply = CountDownLatch(1)
        private val fallback = CountDownLatch(1)
        private val client = OkHttpClient()
        lateinit var codec: HandlerThread
        val session: NanoKvmVideoSession

        init {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    check(allowReply.await(25, TimeUnit.SECONDS))
                    return MockResponse().setResponseCode(503)
                }
            }
            server.start()
            session = NanoKvmVideoSession(client, server.url("/"), "fixture", object : NanoKvmVideoListener {
                override fun onStatusChanged(status: NanoKvmVideoStatus) {
                    if (status is NanoKvmVideoStatus.FallingBack) fallback.countDown()
                }
            })
        }

        fun start() {
            val existing = Thread.getAllStackTraces().keys
            session.start(target.surface, NanoKvmVideoConfig(h264FirstFrameTimeoutMillis = 30_000))
            codec = Thread.getAllStackTraces().keys.filterIsInstance<HandlerThread>()
                .single { it !in existing && it.name == "NanoKVM-H264-decoder" }
            val paused = CountDownLatch(1)
            assertTrue(Handler(codec.looper).post {
                paused.countDown()
                resume.await(25, TimeUnit.SECONDS)
            })
            assertTrue(paused.await(8, TimeUnit.SECONDS))
            assertEquals("/api/stream/h264/direct", server.takeRequest(5, TimeUnit.SECONDS)?.path)
        }

        fun failH264() {
            allowReply.countDown()
            assertTrue("AUTO did not claim fallback", fallback.await(8, TimeUnit.SECONDS))
        }

        override fun close() {
            resume.countDown()
            allowReply.countDown()
            try {
                session.closeAndAwaitDecoderRelease().get(8, TimeUnit.SECONDS)
            } finally {
                target.close()
                server.close()
                client.connectionPool.evictAll()
            }
        }
    }
}
