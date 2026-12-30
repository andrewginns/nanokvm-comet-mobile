package org.nanokvm.mobile

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.view.PixelCopy
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HeldCertificate
import okhttp3.tls.HandshakeCertificates
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.data.ProfileCatalogState
import org.nanokvm.protocol.CometHid
import org.nanokvm.video.CometMedia

/** Exercise the production Activity, TLS inspector, profile codec, both sockets and MediaCodec.
 * The loopback peer advertises a localhost-only certificate just like a stock RM1 on a LAN IP.
 */
class CometConsoleInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun signInRenderPointLoseHdmiAndExpire() {
        val app = ui.activity.application as NanoKvmApplication
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                app.packageName, android.Manifest.permission.ACCESS_LOCAL_NETWORK,
            )
        }
        val repository = app.container.profileRepository
        val leaf = HeldCertificate.Builder().commonName("localhost").build()
        val tls = HandshakeCertificates.Builder().heldCertificate(leaf).build()
        val control = AtomicReference<WebSocket>()
        val holdRetryMedia = AtomicBoolean()
        val loseHdmiOnSearch = AtomicBoolean()
        val pendingRetryMedia = AtomicReference<WebSocket>()
        val streams = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val expire = AtomicBoolean()
        val frames = CopyOnWriteArrayList<String>()
        val unexpected = CopyOnWriteArrayList<String>()
        val startedStreams = AtomicInteger()
        val usbReads = AtomicInteger()
        val speakerRequests = AtomicInteger()
        val speakerFrames = CopyOnWriteArrayList<String>()
        val holdNextMouseOutput = AtomicBoolean()
        val mouseOutputStarted = CountDownLatch(1)
        val finishMouseOutput = CountDownLatch(1)
        val replacementControl = CountDownLatch(1)
        val fixture = InstrumentationRegistry.getInstrumentation().context.assets
            .open("comet-green-64x64.h264").use { it.readBytes() }
        val picture = (byteArrayOf(1, 1) + fixture).toByteString()

        fun peer(media: Boolean) = object : WebSocketListener() {
            private var streaming = false

            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (media) {
                    if (holdRetryMedia.compareAndSet(true, false)) pendingRetryMedia.set(webSocket)
                    else advertiseH264(webSocket)
                } else {
                    control.set(webSocket)
                    if (mouseOutputStarted.count == 0L) replacementControl.countDown()
                    webSocket.send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":false}}}}""")
                    webSocket.send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":true},"source":{"resolution":{"width":64,"height":64}}}}}""")
                }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (media && text == CometMedia.START_H264) {
                    streaming = true
                    startedStreams.incrementAndGet()
                    // The RM1 streams continuously. Some AVC decoders buffer several pictures before output.
                    streams.launch { while (webSocket.send(picture)) delay(100) }
                } else unexpected.add("Unexpected socket text")
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                when {
                    bytes.hex() == "00" -> webSocket.send(byteArrayOf(-1).toByteString())
                    media && bytes.hex() == "01" && streaming -> webSocket.send(picture)
                    !media -> {
                        frames.add(bytes.hex())
                        if (bytes == CometHid.key("MetaLeft", false) && loseHdmiOnSearch.compareAndSet(true, false)) {
                            webSocket.send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":false}}}}""")
                        }
                    }
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
        }

        MockWebServer().use { server ->
            server.useHttps(tls.sslSocketFactory(), false)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.path == "/api/auth/login") {
                        return if (request.method == "POST" && request.body.readUtf8() == "user=admin&passwd=fixture012345")
                            MockResponse().addHeader("Set-Cookie", "auth_token=fixture; Path=/; Secure")
                        else MockResponse().setResponseCode(403)
                    }
                    if (request.getHeader("Cookie") != "auth_token=fixture" || expire.get()) {
                        return MockResponse().setResponseCode(403)
                    }
                    return when (request.path) {
                        "/api/ws" -> MockResponse().withWebSocketUpgrade(peer(false))
                        "/api/media/ws" -> MockResponse().withWebSocketUpgrade(peer(true))
                        "/pion/ws" -> {
                            speakerRequests.incrementAndGet()
                            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                                override fun onMessage(webSocket: WebSocket, text: String) {
                                    // Inspect the actual native offer, then refuse audio. Keep Direct live.
                                    if (speakerFrames.size < 2) speakerFrames.add(text)
                                    if (speakerFrames.size == 2) webSocket.close(1000, null)
                                }
                            })
                        }
                        "/api/system/otg_functions" -> {
                            if (request.method != "GET") unexpected.add("Unexpected USB write")
                            usbReads.incrementAndGet()
                            MockResponse().setBody("""{"ok":true,"result":{"enable_mic":false,"ready":true}}""")
                        }
                        "/api/hid/set_params?mouse_output=usb" -> {
                            if (holdNextMouseOutput.compareAndSet(true, false)) {
                                mouseOutputStarted.countDown()
                                if (!finishMouseOutput.await(12, TimeUnit.SECONDS)) return MockResponse().setResponseCode(504)
                            }
                            MockResponse()
                        }
                        "/api/streamer/set_params?gl_webrtc=false",
                        "/api/auth/check" -> MockResponse()
                        else -> { unexpected.add(request.path.orEmpty()); MockResponse().setResponseCode(404) }
                    }
                }
            }
            server.start()
            val profileName = "RM1 loopback ${server.port}"
            var createdProfileId: String? = null
            try {
                ui.waitUntil(5000) { ui.onAllNodesWithContentDescription("Add a Comet profile").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithContentDescription("Add a Comet profile").performClick()
                val editor = ui.onNodeWithTag("profile-editor-list")
                for ((label, value) in listOf("Name" to profileName, "Host or IP address" to "127.0.0.1", "Port" to server.port.toString())) {
                    ui.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(value)
                }
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                val totpLabel = "Ask for a verification code at sign-in"
                editor.performScrollToNode(hasText(totpLabel))
                ui.onNodeWithText(totpLabel).performClick()
                editor.performScrollToNode(hasText("Save connection"))
                ui.onNodeWithText("Save connection").performClick()
                ui.waitUntil(5000) { ui.onAllNodesWithContentDescription("Edit $profileName").fetchSemanticsNodes().isNotEmpty() }
                val catalog = runBlocking { repository.profiles.first() } as ProfileCatalogState.Ready
                val profile = catalog.profiles.single { it.name == profileName }
                createdProfileId = profile.id
                assertTrue(profile.requiresTotp)
                ui.onNodeWithTag("connect-profile-${profile.id}").performClick()
                waitText("Trust and remember")
                ui.onNodeWithText("Trust and remember").performScrollTo().performClick()
                waitText("Password")
                ui.onNode(hasSetTextAction()).performTextInput("fixture")
                ui.onNodeWithTag("password-connect").performClick()
                waitText("Six-digit verification code")
                ui.onNode(hasSetTextAction()).performTextInput("012345")
                ui.onAllNodesWithText("Connect").onLast().performClick()

                waitForGreenPicture()
                ui.onNodeWithTag("console-degraded-status").assertDoesNotExist()
                ui.onNodeWithTag("microphone-stop").assertDoesNotExist()
                exerciseQuickOpen(frames, control.get(), loseHdmiOnSearch)
                assertEquals(0, speakerRequests.get())
                ui.onNodeWithTag("console-controls-action").performClick()
                val speaker = ui.onNodeWithText("Host audio")
                speaker.performScrollTo().assertIsOff().performClick()
                waitText("Host audio off")
                ui.onNodeWithText("OK").performClick()
                speaker.assertIsOff()
                assertEquals(1, speakerRequests.get())
                assertReceiveOnlyOffer(speakerFrames)
                assertEquals(0, usbReads.get())
                assertEquals(1, startedStreams.get())
                ui.onNodeWithContentDescription("Close controls").performClick()
                waitForGreenPicture()
                val mic = ui.onNodeWithTag("microphone-quick-action").assertIsDisplayed()
                val actions = ui.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot
                assertTrue(actions.contains(mic.fetchSemanticsNode().boundsInRoot.center))
                mic.performClick()
                waitText("Send microphone to $profileName?")
                ui.onNodeWithText("Cancel").performClick()
                assertEquals(0, usbReads.get())
                ui.onNodeWithTag("microphone-stop").assertDoesNotExist()
                ui.onNodeWithTag("console-controls-action").performClick()
                ui.onNodeWithTag("console-microphone-action").performScrollTo().performClick()
                waitText("Send microphone to $profileName?")
                assertEquals(0, usbReads.get())
                ui.onNodeWithTag("microphone-confirm").performClick()
                waitText("Microphone off")
                ui.onNodeWithText("USB Devices", substring = true).assertExists()
                ui.onNodeWithText("OK").performClick()
                ui.onNodeWithTag("microphone-stop").assertDoesNotExist()
                assertEquals(1, usbReads.get())
                assertEquals(1, startedStreams.get())
                waitForGreenPicture()
                ui.onNodeWithTag("remote-input-layer").performTouchInput { click(center) }
                ui.waitUntil(5000) { "02006c656674" in frames }
                assertTrue(frames.indexOfFirst { it.startsWith("03") } in 0 until frames.indexOf("02016c656674"))
                assertTrue(frames.indexOf("02016c656674") < frames.indexOf("02006c656674"))
                ui.onNodeWithContentDescription("Show keyboard").performClick()
                commitWithKeyboard("z")
                ui.waitUntil(5000) { "01004b65795a" in frames }
                ui.onNodeWithText("Ctrl Alt Delete").performScrollTo().performClick()
                ui.waitUntil(5000) { "010044656c657465" in frames }
                val beforeRotation = ui.activity
                val wasPortrait = beforeRotation.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                ui.runOnIdle {
                    beforeRotation.requestedOrientation = if (wasPortrait) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                ui.waitUntil(10_000) { ui.activity !== beforeRotation }
                waitForGreenPicture()
                commitWithKeyboard("y")
                ui.waitUntil(5000) { "01004b657959" in frames }
                ui.onNodeWithTag("console-keyboard-action").assertIsDisplayed().performClick()
                frames.clear()

                val originalControl = control.get()
                originalControl.close(1001, "fixture interruption")
                waitText("Retry")
                holdNextMouseOutput.set(true)
                holdRetryMedia.set(true)
                ui.onNodeWithTag("retry-connection-action").performClick()
                ui.waitUntil(10_000) { pendingRetryMedia.get() != null }
                control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":false}}}}""")
                waitText("No HDMI signal", substring = true)
                ui.onNodeWithTag("stop-reconnect-action").assertIsDisplayed()
                control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":true}}}}""")
                ui.waitUntil(5000) { ui.onAllNodesWithText("No HDMI signal", substring = true).fetchSemanticsNodes().isEmpty() }
                ui.onNodeWithTag("stop-reconnect-action").assertIsDisplayed()
                advertiseH264(pendingRetryMedia.get())
                ui.waitUntil(15_000) {
                    control.get() !== originalControl && startedStreams.get() == 2 && mouseOutputStarted.count == 0L
                }
                val oldControl = control.get()
                ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                assertFalse("A new control socket opened before the old mouse-output POST finished",
                    replacementControl.await(700, TimeUnit.MILLISECONDS))
                finishMouseOutput.countDown()
                ui.waitUntil(15_000) { control.get() !== oldControl && startedStreams.get() == 3 }
                ui.runOnIdle {
                    val activity = ui.activity
                    val launcherIntent = activity.intent
                    InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity,
                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "draft"))
                    // ActivityScenario identifies lifecycle events by the original launcher intent.
                    // The app intentionally scrubs the delivered share and clears its intent.
                    activity.intent = launcherIntent
                }
                ui.waitUntil(10_000) { ui.onAllNodesWithTag("clipboard-editor").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithTag("clipboard-editor").performTextReplacement("K\nx")
                assertFalse(frames.any { it.startsWith("01") })
                ui.onNodeWithText("Send").performClick()
                ui.waitUntil(5000) { "01004b657958" in frames }
                assertTrue("010153686966744c656674" in frames && "0101456e746572" in frames)
                control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":false}}}}""")
                waitText("No HDMI signal", substring = true)
                control.get().send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":true}}}}""")
                ui.waitUntil(5000) { ui.onAllNodesWithText("No HDMI signal", substring = true).fetchSemanticsNodes().isEmpty() }
                ui.onNodeWithContentDescription("Open console controls").performClick()
                ui.onNodeWithContentDescription("Power controls").assertDoesNotExist()
                ui.onNodeWithContentDescription("More actions").performScrollTo().performClick()
                ui.onNodeWithText("Release keys and mouse buttons").assertExists()
                for (tag in listOf("phase3-virtual-media-action", "administration-action", "device-info-action")) {
                    ui.onNodeWithTag(tag).assertDoesNotExist()
                }
                ui.onNodeWithText("Close").performClick()
                expire.set(true)
                control.get().close(1000, null)
                waitText("login expired", substring = true)
                assertTrue(unexpected.toString(), unexpected.isEmpty())
            } finally {
                streams.cancel()
                finishMouseOutput.countDown()
                try {
                    ui.activityRule.scenario.close()
                } finally {
                    createdProfileId?.let { id -> runBlocking { repository.delete(id) } }
                }
            }
        }
    }

    private fun assertReceiveOnlyOffer(frames: List<String>) {
        assertEquals(2, frames.size)
        val config = JSONObject(frames[0])
        assertEquals("config", config.getString("type"))
        assertTrue(config.getBoolean("speaker") && config.getBoolean("offerer"))
        for (key in listOf("mic", "video", "hid")) assertFalse(config.getBoolean(key))
        val offer = JSONObject(frames[1])
        assertEquals("offer", offer.getString("type"))
        val description = JSONObject(Base64.getDecoder().decode(offer.getString("sdp")).decodeToString())
        assertEquals("offer", description.getString("type"))
        val sdp = description.getString("sdp").lines()
        assertTrue(sdp.single { it.startsWith("m=") }.startsWith("m=audio "))
        assertTrue("a=recvonly" in sdp)
        assertTrue(sdp.none { it == "a=sendonly" || it == "a=sendrecv" || it.startsWith("a=msid:") })
        assertTrue(sdp.any { it.startsWith("a=rtpmap:") && it.contains(" opus/48000", ignoreCase = true) })
    }

    private fun exerciseQuickOpen(
        frames: CopyOnWriteArrayList<String>,
        control: WebSocket,
        loseHdmiOnSearch: AtomicBoolean,
    ) {
        fun chord(vararg keys: String) =
            keys.map { CometHid.key(it, true).hex() } + keys.reversed().map { CometHid.key(it, false).hex() }
        fun expect(expected: List<String>) {
            ui.waitUntil(6_000) { frames.size >= expected.size }
            ui.waitForIdle()
            assertEquals(expected, frames.toList())
            frames.clear()
        }
        fun holdKeyboard() {
            ui.onNodeWithTag("console-keyboard-action").performTouchInput {
                longClick(durationMillis = android.view.ViewConfiguration.getLongPressTimeout() + 200L)
            }
            ui.onNodeWithTag("quick-query").assertIsDisplayed()
        }
        val layer = ui.onNodeWithTag("remote-input-layer")
        val originalBar = ui.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot
        frames.clear()
        holdKeyboard()
        ui.onNodeWithTag("quick-query").performTextInput("left")
        ui.onNodeWithTag("quick-best").assertTextContains("Left half")
        assertTrue(frames.isEmpty())
        ui.onNodeWithTag("quick-best").performClick()
        expect(chord("MetaLeft", "ArrowLeft"))
        ui.onNodeWithContentDescription("Show keyboard").assertExists()
        assertEquals(originalBar, ui.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot)

        fun pinch(dx: Float? = null, cancelled: Boolean = false) {
            layer.performTouchInput {
                val y = height * 0.37f
                down(0, Offset(width * 0.12f, y))
                down(1, Offset(width * 0.88f, y))
                updatePointerTo(0, Offset(width * 0.31f, y))
                updatePointerTo(1, Offset(width * 0.69f, y))
                move()
                if (dx != null) {
                    advanceEventTime(370)
                    updatePointerTo(0, Offset(width * (if (cancelled) 0.12f else 0.31f + dx), y))
                    updatePointerTo(1, Offset(width * (if (cancelled) 0.88f else 0.69f + dx), y))
                    move()
                }
                up(0)
                up(1)
            }
        }

        pinch(0f, cancelled = true)
        ui.onNodeWithTag("quick-open").assertDoesNotExist()
        pinch(0.16f)
        expect(chord("MetaLeft", "ArrowRight"))
        pinch()
        ui.onNodeWithTag("quick-query").assertIsDisplayed()
        ui.onNodeWithTag("quick-arrange").performClick()
        ui.onNodeWithTag("quick-slot-Top").performScrollTo().performClick()
        expect(chord("MetaLeft", "ArrowUp"))
        layer.performTouchInput {
            for (i in 0..2) down(i, Offset(width * (0.29f + i * 0.2f), height * 0.53f))
            for (i in 0..2) updatePointerTo(i, Offset(width * (0.29f + i * 0.2f), height * 0.32f))
            move()
            for (i in 0..2) up(i)
        }
        expect(chord("MetaLeft", "Tab"))
        layer.performTouchInput {
            pinch(
                start0 = Offset(width * 0.4f, height * 0.58f), start1 = Offset(width * 0.6f, height * 0.58f),
                end0 = Offset(width * 0.4f, height * 0.34f), end1 = Offset(width * 0.6f, height * 0.34f),
                durationMillis = 250,
            )
        }
        ui.waitUntil(5_000) { frames.isNotEmpty() }
        assertTrue(frames.all { it.startsWith("05") })
        ui.onNodeWithTag("quick-open").assertDoesNotExist()
        ui.onNodeWithTag("console-controls-action").performClick()
        ui.onNodeWithTag("console-quick-open").performScrollTo().performClick()
        ui.onNodeWithTag("quick-query").performTextInput("xy")
        frames.clear()
        ui.onNodeWithTag("quick-return").performClick()
        expect(chord("KeyX") + chord("KeyY") + chord("Enter"))
        holdKeyboard()
        ui.onNodeWithTag("quick-query").performTextInput("no")
        ui.onNodeWithTag("quick-best").assertTextContains("Notepad")
        ui.onNodeWithTag("quick-best").performClick()
        expect(chord("MetaLeft", "KeyS") + chord("ShiftLeft", "KeyN") + chord("KeyO") +
            chord("KeyT") + chord("KeyE") + chord("KeyP") + chord("KeyA") + chord("KeyD") + chord("Enter"))
        holdKeyboard()
        ui.onNodeWithTag("quick-query").performTextInput("xyz")
        ui.onNodeWithTag("quick-search-query").performClick()
        expect(chord("MetaLeft", "KeyS") + chord("KeyX") + chord("KeyY") + chord("KeyZ"))
        ui.onNodeWithTag("console-keyboard-action").performTouchInput { click() }
        ui.onNodeWithContentDescription("Show keyboard").assertExists()
        assertTrue(frames.isEmpty())

        fun verifyHdmiLossAndRestore() {
            waitText("No HDMI signal", substring = true)
            ui.onNodeWithTag("quick-open").assertDoesNotExist()
            control.send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":true}}}}""")
            ui.waitUntil(5000) { ui.onAllNodesWithText("No HDMI signal", substring = true).fetchSemanticsNodes().isEmpty() }
            waitForGreenPicture()
        }
        holdKeyboard()
        ui.onNodeWithTag("quick-query").performTextReplacement("unsent")
        control.send("""{"event_type":"streamer","event":{"streamer":{"hdmi":{"signal":false}}}}""")
        verifyHdmiLossAndRestore()
        assertTrue(frames.isEmpty())
        holdKeyboard()
        ui.onNodeWithTag("quick-host-search").assertExists()
        ui.onNodeWithTag("quick-query").performTextReplacement("Notepad")
        loseHdmiOnSearch.set(true)
        ui.onNodeWithTag("quick-best").performClick()
        verifyHdmiLossAndRestore()
        // A later key acts as an ordering barrier for the serial writer. No text or Enter from
        // the cancelled launcher may arrive after the picture returns.
        ui.onNodeWithContentDescription("Tab").performTouchInput { click() }
        expect(chord("MetaLeft", "KeyS") + chord("Tab"))
    }

    private fun advertiseH264(socket: WebSocket) {
        check(socket.send("""{"event_type":"media","event":{"video":{"h264":{}}}}"""))
    }

    private fun commitWithKeyboard(text: String) {
        ui.waitUntil(5000) { ui.activity.currentFocus?.onCheckIsTextEditor() == true }
        ui.runOnIdle {
            val editor = requireNotNull(ui.activity.currentFocus)
            val connection = requireNotNull(editor.onCreateInputConnection(android.view.inputmethod.EditorInfo()))
            assertTrue(connection.commitText(text, 1))
        }
    }

    private fun waitForGreenPicture() {
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        try {
            ui.waitUntil(30_000) {
                val copy = ui.runOnIdle {
                    val window = ui.activity.window
                    val view = findTexture(window.decorView) ?: return@runOnIdle null
                    if (!view.isAvailable || view.width == 0 || view.height == 0) return@runOnIdle null
                    // Sample a displayed pixel. Scaling the whole letterboxed view mixes in its black bars.
                    val origin = IntArray(2).also(view::getLocationInWindow)
                    val x = origin[0] + view.width / 2
                    val y = origin[1] + view.height / 2
                    CompletableFuture<Int>().also { done ->
                        PixelCopy.request(window, Rect(x, y, x + 1, y + 1), pixel, { done.complete(it) }, view.handler)
                    }
                }
                val color = if (copy?.get(5, TimeUnit.SECONDS) == PixelCopy.SUCCESS) pixel.getPixel(0, 0) else 0
                Color.green(color) > 150 && Color.red(color) < 80 && Color.blue(color) < 80
            }
        } finally {
            pixel.recycle()
        }
    }

    private fun waitText(value: String, substring: Boolean = false) {
        ui.waitUntil(15_000) { ui.onAllNodesWithText(value, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun findTexture(view: View): TextureView? = when (view) {
        is TextureView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findTexture(view.getChildAt(it)) }
        else -> null
    }
}
