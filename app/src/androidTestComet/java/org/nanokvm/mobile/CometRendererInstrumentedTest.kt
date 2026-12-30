package org.nanokvm.mobile

import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.nanokvm.video.H264AccessUnit
import org.nanokvm.video.H264DecoderConfig
import org.nanokvm.video.H264RendererListener
import org.nanokvm.video.H264RendererStatus
import org.nanokvm.video.MediaCodecH264Renderer

@RunWith(AndroidJUnit4::class)
class CometRendererInstrumentedTest {
    @Test fun releaseWaitsForBothDecodersWhenNewerThreadFinishesFirst() {
        val renderer = MediaCodecH264Renderer(object : H264RendererListener {})
        val resume = CountDownLatch(1)
        ImageReader.newInstance(64, 64, ImageFormat.PRIVATE, 2).use { target ->
            fun startDecoder(): HandlerThread {
                val existing = Thread.getAllStackTraces().keys
                renderer.start(target.surface, H264DecoderConfig(64, 64))
                return Thread.getAllStackTraces().keys.filterIsInstance<HandlerThread>()
                    .single { it !in existing && it.name == "NanoKVM-H264-decoder" }
            }

            try {
                val first = startDecoder()
                val paused = CountDownLatch(1)
                assertTrue(Handler(first.looper).post {
                    paused.countDown()
                    resume.await(20, TimeUnit.SECONDS)
                })
                assertTrue(paused.await(5, TimeUnit.SECONDS))
                val firstRelease = renderer.stopAndAwaitRelease()
                val second = startDecoder()
                val secondRelease = renderer.stopAndAwaitRelease()
                second.join(5000)
                assertFalse("The newer decoder did not retire", second.isAlive)
                assertFalse(firstRelease.isDone)
                assertFalse(secondRelease.isDone)
                val repeated = renderer.stopAndAwaitRelease()
                assertFalse(repeated.isDone)
                renderer.stopAndAwaitRelease().cancel(false)
                resume.countDown()
                firstRelease.get(8, TimeUnit.SECONDS)
                secondRelease.get(8, TimeUnit.SECONDS)
                repeated.get(8, TimeUnit.SECONDS)
            } finally {
                resume.countDown()
                renderer.stopAndAwaitRelease().get(8, TimeUnit.SECONDS)
            }
        }
    }

    @Test fun rendersFirstPictureOfGreenFixtureStream() {
        val fixture = InstrumentationRegistry.getInstrumentation().context.assets
            .open("comet-green-64x64.h264").use { it.readBytes() }
        val configured = CompletableFuture<Unit>()
        val firstOutput = CompletableFuture<Long>()
        val renderer = MediaCodecH264Renderer(object : H264RendererListener {
            override fun onStatusChanged(status: H264RendererStatus) {
                when (status) {
                    H264RendererStatus.WaitingForKeyFrame -> configured.complete(Unit)
                    is H264RendererStatus.Error -> {
                        configured.completeExceptionally(status.cause)
                        firstOutput.completeExceptionally(status.cause)
                    }
                    else -> Unit
                }
            }
            override fun onFrameRendered(timestampUs: Long) {
                firstOutput.complete(timestampUs)
            }
        })
        ImageReader.newInstance(64, 64, ImageFormat.PRIVATE, 2).use { target ->
            try {
                renderer.start(target.surface, H264DecoderConfig(64, 64))
                configured.get(8, TimeUnit.SECONDS)
                val frame = H264AccessUnit(true, 123456L, fixture)
                assertTrue(renderer.offer(frame).accepted)
                val deadline = android.os.SystemClock.elapsedRealtime() + 8000
                while (renderer.snapshot().awaitingKeyFrame && !firstOutput.isDone &&
                    android.os.SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(10)
                }
                assertFalse("First keyframe was never submitted", renderer.snapshot().awaitingKeyFrame)
                // A live decoder can buffer pictures. Keep the fixture arriving with distinct PTS.
                for (i in 1..30) {
                    if (firstOutput.isDone) break
                    Thread.sleep(100)
                    assertTrue(renderer.offer(frame.copy(timestampUs = frame.timestampUs + i * 100_000L)).accepted)
                }
                assertEquals(frame.timestampUs, firstOutput.get(8, TimeUnit.SECONDS).toLong())
            } finally {
                renderer.stopAndAwaitRelease().get(8, TimeUnit.SECONDS)
            }
        }
    }
}
