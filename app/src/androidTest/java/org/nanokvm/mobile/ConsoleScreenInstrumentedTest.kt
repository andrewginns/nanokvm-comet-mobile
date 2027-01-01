package org.nanokvm.mobile

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.util.Xml
import android.view.PixelCopy
import android.view.KeyEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.data.HostProfile
import org.nanokvm.mobile.data.ThemeMode
import org.nanokvm.mobile.clipboard.ClipboardGateway
import org.nanokvm.mobile.clipboard.ClipboardPayloadAnalyzer
import org.nanokvm.mobile.runtime.TrustPreflightOutcome
import org.nanokvm.mobile.clipboard.ClipboardReadResult
import org.nanokvm.mobile.runtime.BackendSession
import org.nanokvm.mobile.runtime.ApprovedCoreDestination
import org.nanokvm.mobile.runtime.ApprovedPasteRequest
import org.nanokvm.mobile.runtime.ConnectOutcome
import org.nanokvm.mobile.runtime.ConnectRequest
import org.nanokvm.mobile.runtime.ConnectionFailure
import org.nanokvm.mobile.runtime.ConnectionState
import org.nanokvm.mobile.runtime.ConsoleBackend
import org.nanokvm.mobile.runtime.NanoKvmApplianceControls
import org.nanokvm.mobile.runtime.ConsoleFeatureBundle
import org.nanokvm.mobile.runtime.ConsoleMessage
import org.nanokvm.mobile.runtime.DesktopControls
import org.nanokvm.mobile.runtime.DesktopRequest
import org.nanokvm.mobile.runtime.withActionFeedback
import org.nanokvm.mobile.runtime.KeyboardLayout
import org.nanokvm.mobile.runtime.MicrophoneControls
import org.nanokvm.mobile.runtime.MicrophoneMeter
import org.nanokvm.mobile.runtime.MicrophoneState
import org.nanokvm.mobile.runtime.MinimalModeShortcuts
import org.nanokvm.mobile.runtime.MouseButton
import org.nanokvm.mobile.runtime.NanoKvmDeviceStatus
import org.nanokvm.mobile.runtime.NanoKvmNetworkInterfaceStatus
import org.nanokvm.mobile.runtime.Phase3FeatureUiState
import org.nanokvm.mobile.runtime.Phase3HidModeSelection
import org.nanokvm.mobile.runtime.Phase3HidModeUiState
import org.nanokvm.mobile.runtime.Phase3MediaImageUiState
import org.nanokvm.mobile.runtime.Phase3Notice
import org.nanokvm.mobile.runtime.Phase3VirtualMediaUiState
import org.nanokvm.mobile.runtime.Phase3WakeOnLanTargetUiState
import org.nanokvm.mobile.runtime.ApprovedPicoClawDestination
import org.nanokvm.mobile.runtime.PicoClawManualInputUiState
import org.nanokvm.mobile.runtime.PicoClawSupport
import org.nanokvm.mobile.runtime.PicoClawUiState
import org.nanokvm.mobile.runtime.PowerAction
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.runtime.RemotePasteProgress
import org.nanokvm.mobile.runtime.RemoteTextEditContext
import org.nanokvm.mobile.runtime.RemoteTextEditResult
import org.nanokvm.mobile.runtime.VideoTransportDescriptor
import org.nanokvm.video.NanoKvmVideoFailureReason
import org.nanokvm.mobile.runtime.VideoSettings
import org.nanokvm.mobile.runtime.VideoStreamDescriptor
import org.nanokvm.mobile.runtime.VideoTransportPreference
import org.nanokvm.mobile.ui.screens.ConsoleScreen
import org.nanokvm.mobile.ui.screens.ConsoleSessionDraftOwner
import org.nanokvm.mobile.ui.components.PointerMode
import org.nanokvm.mobile.ui.components.RemoteViewport
import org.nanokvm.mobile.ui.theme.DarkConsoleColorScheme
import org.nanokvm.mobile.ui.theme.NanoKvmTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.io.File

/** Exercises the native console without requiring a reachable NanoKVM or stored credentials. */
class ConsoleScreenInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val backend = RecordingConsoleBackend()
    private val sessionDraftOwner = ConsoleSessionDraftOwner()
    private var requestedOrientationToRestore: Int? = null
    private var configurationOrientationToRestore: Int? = null
    private val profile = HostProfile(
        id = "instrumented-console",
        name = "Lab NanoKVM",
        host = "192.0.2.250",
    )

    @After
    fun dismissSystemIme() {
        composeRule.runOnIdle {
            WindowCompat.getInsetsController(
                composeRule.activity.window,
                composeRule.activity.window.decorView,
            ).hide(WindowInsetsCompat.Type.ime())
            composeRule.activity.currentFocus?.clearFocus()
        }
        composeRule.waitForIdle()
        requestedOrientationToRestore?.let { requestedOrientation ->
            val originalOrientation = checkNotNull(configurationOrientationToRestore)
            composeRule.runOnUiThread {
                composeRule.activity.requestedOrientation = requestedOrientation
            }
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                composeRule.activity.resources.configuration.orientation == originalOrientation
            }
        }
    }

    @Test
    fun videoStartingAndActionFeedbackAreVisibleWithoutOpeningControls() {
        renderConsole(
            connectedSession = BackendSession(
                connection = ConnectionState.Connected,
                status = ConsoleMessage.ConnectingVideo(VideoTransportDescriptor.DirectH264),
            ).withActionFeedback(ConsoleMessage.VideoSettingsNotApplied(ConnectionFailure.TimedOut)),
        )

        composeRule.onNodeWithTag("console-video-starting").assertIsDisplayed()
        composeRule.onNodeWithTag("console-action-feedback").assertIsDisplayed()
    }

    @Test
    fun nativeKeyboardUsesStandardImeModeAndForwardsCommittedText() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Show keyboard")
            .assertIsDisplayed()
            .performClick()

        var imeEditor: View? = null
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.currentFocus?.takeIf { it.onCheckIsTextEditor() }?.also {
                imeEditor = it
            } != null
        }

        composeRule.runOnIdle {
            val editor = imeEditor
            assertNotNull("The native IME sink should hold focus", editor)
            val editorInfo = EditorInfo()
            val connection = editor!!.onCreateInputConnection(editorInfo)
            assertNotNull("The native IME sink should expose an InputConnection", connection)
            assertEquals(
                InputType.TYPE_CLASS_TEXT,
                editorInfo.inputType and InputType.TYPE_MASK_CLASS,
            )
            assertEquals(
                "The native editor must not advertise a password variation, which disables voice input",
                InputType.TYPE_TEXT_VARIATION_NORMAL,
                editorInfo.inputType and InputType.TYPE_MASK_VARIATION,
            )
            assertEquals(0, editorInfo.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
            assertTrue(editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_FULLSCREEN != 0)
            assertEquals(
                "The native editor must not force IME incognito mode, which can hide voice input",
                0,
                editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            )
            assertTrue(connection!!.commitText("hello from Android", 1))
        }
        composeRule.waitUntil(timeoutMillis = 2_000) {
            backend.committedText == listOf("hello from Android" to KeyboardLayout.Us)
        }
    }

    @Test
    fun portraitShortcutsDriveImePointerModeAndDockedViewControls() {
        renderConsole()

        val previewBeforeKeyboard = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val defaultViewPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val quickActions = composeRule.onNodeWithTag("console-quick-actions")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("console-quick-actions-icons").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions-labelled").assertDoesNotExist()
        composeRule.onNodeWithText("Keyboard").assertDoesNotExist()
        composeRule.onNodeWithText("Clipboard").assertDoesNotExist()
        composeRule.onNodeWithText("Controls").assertDoesNotExist()
        assertTrue(
            "Shortcuts must remain inside the preview without reserving a side rail",
            quickActions.left >= previewBeforeKeyboard.left - 1f &&
                quickActions.right <= previewBeforeKeyboard.right + 1f,
        )
        assertViewPanelContained(previewBeforeKeyboard, defaultViewPanel)
        assertRectsDoNotOverlap(
            defaultViewPanel,
            quickActions,
            "Shortcuts must not cover the default full-width navigation strip",
        )
        assertTrue(
            "The default view pad must overlay the bottom of the full preview",
            defaultViewPanel.top >= previewBeforeKeyboard.top - 1f &&
                defaultViewPanel.bottom <= previewBeforeKeyboard.bottom + 1f &&
                kotlin.math.abs(defaultViewPanel.bottom - previewBeforeKeyboard.bottom) <= 1f,
        )
        composeRule.onNodeWithContentDescription("Pan view left").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Show view controls").assertIsDisplayed()

        // Exercise real pointer hit-testing on the relocated shortcut, not just its semantics action.
        performViewPadCustomAction("Move view pad up")
        performViewPadCustomAction("Move view pad up")
        assertViewPanelContained(
            previewBeforeKeyboard,
            composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot,
        )
        composeRule.onNodeWithContentDescription("Show keyboard")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performTouchInput { click(center) }
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()

        // The accessory row is app-owned and remains available above the Android keyboard.
        composeRule.onNodeWithText("Remote Esc").assertIsDisplayed()
        composeRule.onNodeWithText("Ctrl Alt Delete").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide native keyboard")
            .performScrollTo()
            .assertIsDisplayed()
        waitForBottomDockedViewPanelAndStablePreview(previewBeforeKeyboard.height)
        val previewWithKeyboard = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val viewPanelWithKeyboard = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val keyboardAccessory = composeRule.onNodeWithTag("keyboard-accessory")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(previewWithKeyboard, viewPanelWithKeyboard)
        assertTrue(
            "The view pad must snap to the preview bottom immediately above the keyboard accessory",
            kotlin.math.abs(viewPanelWithKeyboard.bottom - previewWithKeyboard.bottom) <= 1f &&
                viewPanelWithKeyboard.bottom <= keyboardAccessory.top + 1f,
        )
        assertTrue(
            "Opening the IME must move the preview upward instead of covering it",
            previewWithKeyboard.bottom < previewBeforeKeyboard.bottom,
        )
        val remoteInputCallsBeforeKeyboardPadGesture = backend.remoteInputCallCount
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            pinch(
                start0 = Offset(centerX - 20f, centerY),
                end0 = Offset(centerX - 48f, centerY),
                start1 = Offset(centerX + 20f, centerY),
                end1 = Offset(centerX + 48f, centerY),
                durationMillis = 350,
            )
        }
        assertEquals(
            "The movable view pad must stay usable without emitting remote input while the IME is open",
            remoteInputCallsBeforeKeyboardPadGesture,
            backend.remoteInputCallCount,
        )
        assertEquals(
            "Using the view pad while typing must preserve the IME-resized preview",
            previewWithKeyboard,
            composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot,
        )
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()
        composeRule.onNodeWithTag("view-navigation-controls").assertIsDisplayed()
        assertEquals(
            "Opening View controls while typing must preserve the IME-resized preview",
            previewWithKeyboard,
            composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot,
        )
        composeRule.onNodeWithContentDescription("Zoom in")
            .assertIsDisplayed()
            .performClick()
        var imeEditor: View? = null
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.currentFocus?.takeIf { it.onCheckIsTextEditor() }?.also {
                imeEditor = it
            } != null
        }

        // Verify the focused native text editor really forwards InputConnection commits.
        composeRule.runOnIdle {
            val editor = imeEditor
            assertNotNull("The native IME sink should hold focus", editor)
            val editorInfo = EditorInfo()
            val connection = editor!!.onCreateInputConnection(editorInfo)
            assertNotNull("The native IME sink should expose an InputConnection", connection)
            assertEquals(
                InputType.TYPE_CLASS_TEXT,
                editorInfo.inputType and InputType.TYPE_MASK_CLASS,
            )
            assertEquals(
                "The native editor must not advertise a password variation, which disables voice input",
                InputType.TYPE_TEXT_VARIATION_NORMAL,
                editorInfo.inputType and InputType.TYPE_MASK_VARIATION,
            )
            assertEquals(0, editorInfo.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
            assertTrue(editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_FULLSCREEN != 0)
            assertEquals(
                "The native editor must not force IME incognito mode, which can hide voice input",
                0,
                editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            )
            assertTrue(connection!!.commitText("hello from Android", 1))
        }
        composeRule.waitUntil(timeoutMillis = 2_000) {
            backend.committedText == listOf("hello from Android" to KeyboardLayout.Us)
        }

        composeRule.onNodeWithContentDescription("Hide view controls").performClick()
        composeRule.onNodeWithTag("console-quick-actions").assertIsDisplayed()
        val keyboardAction = composeRule.onNodeWithTag("console-keyboard-action")
        if (
            keyboardAction.fetchSemanticsNode().config[SemanticsProperties.StateDescription] ==
            "Visible"
        ) {
            keyboardAction.performClick()
        }
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open console controls")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performTouchInput { click(center) }
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()

        val releaseCallsBeforePointerChange = backend.releaseAllCalls
        composeRule.onNodeWithContentDescription("Trackpad pointer")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithContentDescription("Direct pointer")
            .performScrollTo()
            .assertIsDisplayed()
        assertEquals(
            "Changing pointer mode must release held input",
            releaseCallsBeforePointerChange + 1,
            backend.releaseAllCalls,
        )

        // The movable pad is a saved preference: the sheet can hide and restore it explicitly.
        composeRule.onNodeWithContentDescription("Hide view pad")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("view-navigation-pad").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Dock view pad")
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pan view left").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Show view controls")
            .assertIsDisplayed()
            .assertHasClickAction()

        val previewWithCompactViewPad = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val compactViewPadBounds = composeRule.onNodeWithTag("view-navigation-pad")
            .fetchSemanticsNode().boundsInRoot
        val remoteInputCallsBeforeViewGesture = backend.remoteInputCallCount
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            val gestureY = centerY
            pinch(
                start0 = Offset(centerX - 24f, gestureY),
                end0 = Offset(centerX - 88f, gestureY),
                start1 = Offset(centerX + 24f, gestureY),
                end1 = Offset(centerX + 88f, gestureY),
                durationMillis = 500,
            )
        }
        assertEquals(
            "Using the view pad must never send mouse or wheel input to the remote computer",
            remoteInputCallsBeforeViewGesture,
            backend.remoteInputCallCount,
        )

        // The secondary navigation buttons consume no height until explicitly expanded.
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithContentDescription("Hide view controls").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Pan view left")
            .assertIsDisplayed()
            .assertHasClickAction()
        assertEquals(
            "Opening view controls as a popup must not resize the preview",
            previewWithCompactViewPad,
            composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot,
        )
        assertEquals(
            "Opening view controls as a popup must not resize the gesture pad",
            compactViewPadBounds,
            composeRule.onNodeWithTag("view-navigation-pad").fetchSemanticsNode().boundsInRoot,
        )
        composeRule.onNodeWithContentDescription("Fit remote view")
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithContentDescription("Hide view controls").performClick()
        composeRule.onNodeWithTag("console-quick-actions").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pan view left").assertDoesNotExist()
        val previewAfterCollapsingViewControls = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(
            "Collapsing secondary view controls must restore the compact preview area",
            previewWithCompactViewPad,
            previewAfterCollapsingViewControls,
        )

        // Two-finger movement on the preview is always a remote wheel, even while zoomed.
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput {
            val startY = height * 0.68f
            val endY = height * 0.30f
            pinch(
                start0 = Offset(centerX - 28f, startY),
                end0 = Offset(centerX - 28f, endY),
                start1 = Offset(centerX + 28f, startY),
                end1 = Offset(centerX + 28f, endY),
                durationMillis = 500,
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) { backend.scrollSteps.isNotEmpty() }

        // The movable view pad remains present while the keyboard is shown and after it closes.
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide native keyboard")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
    }

    private fun renderCompactTyping(
        height: Dp = 192.dp,
        features: ConsoleFeatureBundle = backend.features,
    ): MutableStateFlow<BackendSession> {
        val flow = backend.session as MutableStateFlow<BackendSession>
        composeRule.setContent {
            val session by flow.collectAsState()
            NanoKvmTheme {
                // Model the space left after a landscape IME has consumed its insets.
                Box(Modifier.requiredSize(360.dp, height).consumeWindowInsets(WindowInsets.safeDrawing)) {
                    ConsoleScreen(
                        profile = profile,
                        session = session,
                        input = backend,
                        videoSurface = backend,
                        features = features,
                        onDisconnect = { backend.disconnectCalls++ },
                        sessionDraftOwner = sessionDraftOwner,
                        clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                        onSharedPasteConsumed = {},
                        onScrollSensitivityChange = {},
                        onMjpegFrameDetectionEnabledChange = {},
                        onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls > 0 }
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.currentFocus?.onCheckIsTextEditor() == true
        }
        return flow
    }

    @Test
    fun compactTypingKeepsImeAndVideoAttachedAndYieldsToRecovery() {
        val flow = renderCompactTyping()
        val editor = composeRule.runOnIdle { composeRule.activity.currentFocus!! }
        val extra = composeRule.onNodeWithTag("console-extra-keys")
        val preview = composeRule.onNodeWithTag("remote-preview")
        val fullHeight = preview.fetchSemanticsNode().boundsInRoot.height
        composeRule.onNodeWithTag("view-navigation-panel").assertDoesNotExist()
        assertRectsDoNotOverlap(
            extra.fetchSemanticsNode().boundsInRoot,
            composeRule.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot,
            "The compact keyboard controls must have separate hit targets",
        )
        extra.assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()
        composeRule.onNodeWithText("Ctrl").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Hide extra keys").performClick()
        assertEquals(fullHeight, preview.fetchSemanticsNode().boundsInRoot.height, 1f)
        composeRule.runOnIdle {
            assertSame(editor, composeRule.activity.currentFocus)
            assertTrue(editor.onCreateInputConnection(EditorInfo())!!.commitText("c", 1))
        }
        composeRule.waitUntil(timeoutMillis = 2_000) { backend.committedText.isNotEmpty() }
        composeRule.runOnIdle {
            assertEquals(listOf(RemoteKey.Control to true, RemoteKey.Control to false), backend.keyEvents)
            assertEquals(listOf("c" to KeyboardLayout.Us), backend.committedText)
            assertEquals(1, backend.attachSurfaceCalls)
            assertEquals(0, backend.detachSurfaceCalls)
            flow.value = flow.value.copy(connection = ConnectionState.Reconnecting, status = null)
        }
        extra.assertDoesNotExist()
        composeRule.onNodeWithTag("console-shortcut-keys").assertDoesNotExist()
        composeRule.onNodeWithTag("keyboard-accessory").assertDoesNotExist()
        composeRule.onNodeWithTag("remote-input-layer").assertDoesNotExist()
        composeRule.onNodeWithTag("stop-reconnect-action").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            flow.value = flow.value.copy(
                connection = ConnectionState.Failed,
                status = ConsoleMessage.ConnectionFailed(ConnectionFailure.Unreachable),
            )
        }
        composeRule.onNodeWithTag("retry-connection-action").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("transient-disconnect-action").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun keyboardShortcutsPrecedeViewAndZoomActions() {
        renderConsole()
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()

        fun labels(node: androidx.compose.ui.semantics.SemanticsNode): List<String> {
            val own = if (node.config.contains(SemanticsProperties.Text)) {
                node.config[SemanticsProperties.Text].map { it.text }
            } else {
                emptyList()
            }
            return own + node.children.flatMap(::labels)
        }
        val accessoryLabels = labels(
            composeRule.onNodeWithTag("keyboard-accessory").fetchSemanticsNode(),
        )
        composeRule.onNodeWithText("Ctrl").assertIsDisplayed()
        composeRule.onNodeWithText("Alt").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More keys").assertIsDisplayed()
        for (key in listOf("Tab", "Backspace", "Enter")) {
            composeRule.onNodeWithContentDescription(key).assertIsDisplayed()
            assertFalse("Pinned keys should not be duplicated in the accessory", key in accessoryLabels)
        }
        val shortcutIds = listOf(
            R.string.console_key_escape, R.string.console_key_delete, R.string.console_key_control,
            R.string.console_key_alt, R.string.console_key_shift, R.string.console_key_super,
            R.string.console_key_arrow_left, R.string.console_key_arrow_up,
            R.string.console_key_arrow_down, R.string.console_key_arrow_right,
            R.string.console_ctrl_alt_delete, R.string.console_function_keys,
        )
        val viewIds = listOf(
            R.string.console_view_top, R.string.console_view_centre, R.string.console_view_bottom,
            R.string.console_zoom_out_short, R.string.console_zoom_in_short,
        )
        val shortcutPositions = shortcutIds.map { accessoryLabels.indexOf(composeRule.activity.getString(it)) }
        val viewPositions = viewIds.map { accessoryLabels.indexOf(composeRule.activity.getString(it)) }
        assertTrue("All keyboard shortcuts remain in the accessory", shortcutPositions.all { it >= 0 })
        assertTrue("All view controls remain in the accessory", viewPositions.all { it >= 0 })
        assertTrue("View and zoom follow every keyboard shortcut", shortcutPositions.max() < viewPositions.min())

        viewIds.forEach { resource ->
            composeRule.onNodeWithText(composeRule.activity.getString(resource))
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
        }
        composeRule.runOnIdle {
            assertTrue("View actions must not type into the remote", backend.committedText.isEmpty())
        }
    }

    @Test
    fun hostClipboardGesturesAndControlsNeverReadPhoneText() {
        val sent = mutableListOf<String>()
        val desktop = DesktopControls { _, request, _ ->
            sent.add((request as DesktopRequest.Keys).sequence.label)
        }
        renderConsole(
            features = ConsoleFeatureBundle(core = backend, desktop = desktop),
            clipboardGateway = ClipboardGateway { error("Unexpected phone clipboard access") },
        )
        val button = composeRule.onNodeWithTag("console-clipboard-action")
        button.performTouchInput {
            down(center)
            moveBy(Offset(0f, -height.toFloat()))
            up()
        }
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1100)
        button.performTouchInput { up() }
        for (label in listOf("Host copy · Ctrl+C", "Host paste · Ctrl+V")) {
            composeRule.onNodeWithTag("console-controls-action").performClick()
            composeRule.onNodeWithText(label).performScrollTo().performClick()
        }
        composeRule.runOnIdle {
            assertEquals(listOf("Ctrl+C", "Ctrl+V", "Ctrl+C", "Ctrl+V"), sent)
        }
    }

    @Test
    fun phoneClipboardIsPreviewedBeforeTypingIntoTheBoundRemote() {
        val clipboard = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("safe remote text"),
            )
        }
        renderConsole(clipboardGateway = clipboard)

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithText("Type phone clipboard?").assertIsDisplayed()
        composeRule.onNodeWithText("safe remote text").assertIsDisplayed()
        composeRule.onNodeWithText("Tap Send to type into the focused remote field.").assertIsDisplayed()
        composeRule.onNodeWithText("UTF-8 bytes", substring = true).assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithTag("clipboard-confirm").performClick()

        composeRule.runOnIdle { assertEquals(listOf("safe remote text"), backend.pastedText) }
    }

    @Test
    fun clipboardUnsupportedMarkersStayEditableAndOnlyTheCorrectedTextIsTyped() {
        val path = "C:/example/ramp.html"
        val reference = "\uE200visualize\uE202{\"path\":\"$path\"}\uE201"
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText(reference))
        })

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        assertClipboardEditorText(reference)
        composeRule.onNodeWithText("3 characters, starting with U+E200 at character 1", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement(path)
        composeRule.onNodeWithText("Copy via remote browser").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }
        composeRule.onNodeWithTag("clipboard-confirm").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf(path), backend.pastedText) }
    }

    @Test
    fun sharedUnicodeTextHasAReversibleBrowserPreviewAndNeedsSeparateConfirmation() {
        val text = "\uE200visualize\uE202{\"path\":\"C:/ramp.html\"}\uE201"
        renderConsole(pendingSharedPaste = ClipboardPayloadAnalyzer.analyzeDirectPlainText(text))
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        composeRule.onNodeWithText("Copy via remote browser").performScrollTo().performClick()
        composeRule.onNodeWithText("Type browser address?").assertIsDisplayed()
        composeRule.onNodeWithText("Back to text").performScrollTo().performClick()
        assertClipboardEditorText(text)
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()

        // An oversized edit must block both ways of sending the previously valid draft.
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("a".repeat(65_537))
        composeRule.onNodeWithText("Copy via remote browser").assertDoesNotExist()
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()

        val edited = "$text\n⅓"
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement(edited)
        composeRule.onNodeWithText("Copy via remote browser").performScrollTo().performClick()
        composeRule.onNodeWithText("The address contains your text", substring = true)
            .performScrollTo().assertIsDisplayed()
        val address = composeRule.onNodeWithTag("clipboard-browser-address").fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
        assertTrue(address.startsWith("data:text/plain;charset=utf-8;base64,"))
        assertEquals(edited, java.util.Base64.getDecoder().decode(address.substringAfter(',')).decodeToString())
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            assertTrue(backend.committedText.isEmpty())
        }
        composeRule.onNodeWithText("Send address").performClick()
        composeRule.runOnIdle { assertEquals(listOf(address), backend.pastedText) }
    }

    @Test
    fun sensitiveClipboardHidesUnsupportedCodesAndNeverOffersABrowserAddress() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("secret\uE200", isSensitive = true),
            )
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithText("U+E200", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Copy via remote browser").assertDoesNotExist()
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        composeRule.onNodeWithText("Reveal text").performScrollTo().performClick()
        composeRule.onNodeWithText("U+E200 at character 7", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Copy via remote browser").assertDoesNotExist()
        composeRule.onNodeWithText("Hide text").performScrollTo().performClick()
        composeRule.onNodeWithText("U+E200", substring = true).assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }
    }

    @Test
    fun clipboardEditsAreLocalUntilExplicitSendAndRecalculateMultilineReview() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("original clipboard"),
            )
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()

        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("line one\r\nline two")
        assertClipboardEditorText("line one\nline two")
        composeRule.onNodeWithText("17 characters", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Line breaks will be typed as Shift+Enter", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            assertTrue(backend.committedText.isEmpty())
        }

        composeRule.onNodeWithTag("clipboard-confirm").performClick()
        composeRule.runOnIdle { assertEquals(listOf("line one\nline two"), backend.pastedText) }
        composeRule.onNodeWithTag("clipboard-editor").assertDoesNotExist()
    }

    @Test
    fun emptyClipboardEditCannotSendAndTypingCanResumeLocally() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText("original"))
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("")
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("replacement")
        composeRule.onNodeWithTag("clipboard-confirm").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf("replacement"), backend.pastedText) }
    }

    @Test
    fun clipboardEditorTakesKeyboardFocusWithoutTypingIntoTheRemote() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText("original"))
        })
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performClick().performTextReplacement("local")
        composeRule.onNodeWithTag("clipboard-editor").performTextInput("\nsecond line")
        assertClipboardEditorText("local\nsecond line")
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            assertTrue(backend.committedText.isEmpty())
        }
        exposeLiveClipboardEditorIfRequested()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithContentDescription("Show keyboard").assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            assertTrue(backend.committedText.isEmpty())
        }
    }

    @Test
    fun cancellingEditedClipboardAndOpeningAgainReadsFreshText() {
        var clipboardText = "first clipboard"
        var reads = 0
        renderConsole(clipboardGateway = ClipboardGateway {
            reads++
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText(clipboardText))
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("discard this draft")
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            clipboardText = "fresh clipboard"
        }

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        assertClipboardEditorText("fresh clipboard")
        composeRule.runOnIdle { assertEquals(2, reads) }
        composeRule.onNodeWithTag("clipboard-confirm").performClick()
        composeRule.runOnIdle { assertEquals(listOf("fresh clipboard"), backend.pastedText) }
    }

    @Test
    fun oversizedClipboardEditIsRejectedAndCannotSendStaleText() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText("original"))
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("é".repeat(32_769))
        assertClipboardEditorText("original")
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        // Older IMEs can echo the retained text while resynchronizing after rejection.
        // This is not a new edited draft and must not re-enable sending stale content.
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("original")
        assertClipboardEditorText("original")
        composeRule.onNodeWithTag("clipboard-confirm").assertIsNotEnabled()
        composeRule.onNodeWithText("That edit exceeds 65536 UTF-8 bytes", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("shortened")
        composeRule.onNodeWithTag("clipboard-confirm").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf("shortened"), backend.pastedText) }
    }

    @Test
    fun sensitiveClipboardEditorRequiresRevealAndCanHideEditedText() {
        renderConsole(clipboardGateway = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("sensitive sample", isSensitive = true),
            )
        })
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").assertDoesNotExist()
        composeRule.onNodeWithText("sensitive sample").assertDoesNotExist()
        composeRule.onNodeWithText("Reveal text").performScrollTo().performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("edited sensitive sample")
        composeRule.onNodeWithText("Hide text").performScrollTo().performClick()
        composeRule.onNodeWithTag("clipboard-editor").assertDoesNotExist()
        composeRule.onNodeWithText("edited sensitive sample").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithTag("clipboard-confirm").performClick()
        composeRule.runOnIdle { assertEquals(listOf("edited sensitive sample"), backend.pastedText) }
    }

    @Test
    fun clipboardEditorDoesNotRestoreAnEditedDraftOrApprovalAfterRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        val clipboard = ClipboardGateway {
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText("fresh sample"))
        }
        restorationTester.setContent {
            val session by backend.session.collectAsState()
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = session,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = {},
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = clipboard,
                    onSharedPasteConsumed = {},
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("discard on recreation")
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag("clipboard-editor").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        assertClipboardEditorText("fresh sample")
    }

    @Test
    fun clipboardDraftAndApprovalAreDiscardedAcrossRealActivityRotation() {
        var clipboardText = "before rotation"
        var clipboardReads = 0
        val clipboard = ClipboardGateway {
            clipboardReads++
            ClipboardReadResult.Available(ClipboardPayloadAnalyzer.analyzeDirectPlainText(clipboardText))
        }
        renderConsole(clipboardGateway = clipboard)
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("discard rotated draft")
        val originalActivity = composeRule.activity
        val originalOrientation = originalActivity.resources.configuration.orientation
        assertTrue(
            originalOrientation == Configuration.ORIENTATION_PORTRAIT ||
                originalOrientation == Configuration.ORIENTATION_LANDSCAPE,
        )
        requestedOrientationToRestore = originalActivity.requestedOrientation
        configurationOrientationToRestore = originalOrientation
        val rotatedOrientation = if (originalOrientation == Configuration.ORIENTATION_PORTRAIT) {
            Configuration.ORIENTATION_LANDSCAPE
        } else {
            Configuration.ORIENTATION_PORTRAIT
        }
        composeRule.runOnIdle {
            clipboardText = "fresh after rotation"
            originalActivity.requestedOrientation = if (rotatedOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            val currentActivity = composeRule.activity
            currentActivity !== originalActivity &&
                currentActivity.resources.configuration.orientation == rotatedOrientation
        }
        val replacementActivity = composeRule.activity
        assertTrue(replacementActivity !== originalActivity)
        assertEquals(rotatedOrientation, replacementActivity.resources.configuration.orientation)
        // Generic ComponentActivity does not reinstall the test content in onCreate. Reattach
        // this same ConsoleScreen fixture to exercise its actual restored Activity state.
        renderConsole(clipboardGateway = clipboard, activity = replacementActivity)
        composeRule.onNodeWithTag("clipboard-editor").assertDoesNotExist()
        composeRule.onNodeWithTag("clipboard-confirm").assertDoesNotExist()
        composeRule.onNodeWithText("discard rotated draft").assertDoesNotExist()
        composeRule.runOnIdle {
            assertTrue(backend.pastedText.isEmpty())
            assertTrue(backend.committedText.isEmpty())
        }

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        assertClipboardEditorText("fresh after rotation")
        composeRule.runOnIdle { assertEquals(2, clipboardReads) }
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }
    }

    @Test
    fun multiChunkClipboardShowsFullEditableTextAndShiftEnterDisclosure() {
        val text = "a".repeat(2_100) + "\nnext"
        val clipboard = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText(text),
            )
        }
        renderConsole(clipboardGateway = clipboard)

        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithText("3 chunks", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Line breaks will be typed as Shift+Enter",
            substring = true,
        ).performScrollTo().assertIsDisplayed()
        assertClipboardEditorText(text)
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }

        composeRule.onNodeWithTag("clipboard-confirm").performClick()

        composeRule.runOnIdle { assertEquals(listOf(text), backend.pastedText) }
    }

    @Test
    fun sharedPlainTextOpensTheSamePreviewWithoutAutomaticTyping() {
        val shared = ClipboardPayloadAnalyzer.analyzeDirectPlainText("shared remote text")
        var consumed = false
        renderConsole(
            pendingSharedPaste = shared,
            onSharedPasteConsumed = { consumed = it === shared },
        )

        composeRule.onNodeWithText("Type phone clipboard?").assertIsDisplayed()
        composeRule.onNodeWithText("shared remote text").assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(consumed)
            assertTrue(backend.pastedText.isEmpty())
        }
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }
    }

    @Test
    fun clipboardApprovalUsesTheKeyboardAccessoryTargetLayout() {
        val clipboard = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("symbol @"),
            )
        }
        renderConsole(clipboardGateway = clipboard)

        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.onNodeWithText("US").performClick()
        composeRule.onNodeWithText("UK").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithText("Target keyboard layout: UK").assertIsDisplayed()
        composeRule.onNodeWithTag("clipboard-confirm").performClick()

        composeRule.runOnIdle {
            assertEquals(KeyboardLayout.Uk, backend.pasteRequests.single().keyboardLayout)
        }
    }

    @Test
    fun backgroundSensitiveWorkGenerationClearsAnOpenClipboardPreview() {
        val sensitiveGeneration = mutableLongStateOf(0L)
        val clipboard = ClipboardGateway {
            ClipboardReadResult.Available(
                ClipboardPayloadAnalyzer.analyzeDirectPlainText("temporary preview"),
            )
        }
        composeRule.setContent {
            val session by backend.session.collectAsState()
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = session,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = {},
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = clipboard,
                    onSharedPasteConsumed = {},
                    sensitiveWorkGeneration = sensitiveGeneration.longValue,
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Type phone clipboard").performClick()
        composeRule.onNodeWithText("temporary preview").assertIsDisplayed()
        composeRule.onNodeWithTag("clipboard-editor").performTextReplacement("temporary edited preview")

        composeRule.runOnIdle { sensitiveGeneration.longValue++ }

        composeRule.onNodeWithText("Type phone clipboard?").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(backend.pastedText.isEmpty()) }
    }

    private fun assertClipboardEditorText(expected: String) {
        assertEquals(
            expected,
            composeRule.onNodeWithTag("clipboard-editor").fetchSemanticsNode()
                .config[SemanticsProperties.EditableText].text,
        )
    }

    private fun exposeLiveClipboardEditorIfRequested() {
        val liveMs = InstrumentationRegistry.getArguments().getString("clipboardLiveMs")
            ?.toLongOrNull()?.coerceIn(0L, 180_000L) ?: 0L
        if (liveMs == 0L) return
        // Optional synthetic-device QA keeps the production editor live without another
        // UIAutomator connection taking ownership away from this instrumentation run.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val originalFlags = automation.serviceInfo.flags
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
        val output = File(instrumentation.targetContext.cacheDir, "clipboard-editor-windows.xml")
        val nextOutput = File(instrumentation.targetContext.cacheDir, "clipboard-editor-windows.next.xml")
        val end = SystemClock.uptimeMillis() + liveMs
        try {
            while (SystemClock.uptimeMillis() < end) {
                // Live IME taps mutate Compose state outside test actions. Keep the test
                // recomposer advancing while the instrumentation thread exposes the tree.
                composeRule.mainClock.advanceTimeByFrame()
                composeRule.waitForIdle()
                nextOutput.writer().use { writer ->
                    val xml = Xml.newSerializer().apply { setOutput(writer); startDocument("UTF-8", true) }
                    fun writeNode(node: AccessibilityNodeInfo) {
                        val bounds = android.graphics.Rect().also(node::getBoundsInScreen)
                        xml.startTag(null, "node")
                        xml.attribute(null, "text", node.text?.toString().orEmpty())
                        xml.attribute(null, "content-desc", node.contentDescription?.toString().orEmpty())
                        xml.attribute(null, "class", node.className?.toString().orEmpty())
                        xml.attribute(null, "bounds", "[${bounds.left},${bounds.top}][${bounds.right},${bounds.bottom}]")
                        for (index in 0 until node.childCount) node.getChild(index)?.let(::writeNode)
                        xml.endTag(null, "node")
                    }
                    xml.startTag(null, "hierarchy")
                    xml.attribute(null, "live-remaining-ms", (end - SystemClock.uptimeMillis()).coerceAtLeast(0L).toString())
                    for (window in automation.windows) {
                        xml.startTag(null, "window")
                        xml.attribute(null, "type", window.type.toString())
                        window.root?.let(::writeNode)
                        xml.endTag(null, "window")
                    }
                    xml.endTag(null, "hierarchy")
                    xml.endDocument()
                }
                check(nextOutput.renameTo(output)) { "Could not publish the complete live clipboard tree" }
                SystemClock.sleep(500L)
            }
        } finally {
            automation.serviceInfo = automation.serviceInfo.apply { flags = originalFlags }
            output.delete()
            nextOutput.delete()
        }
    }

    @Test
    fun dedicatedScrollPadSendsFourDirectionRemoteScrollAndWorksWithKeyboard() {
        renderConsole()

        val preview = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        assertViewNavigationContentSpansPreview(preview)
        val caret = composeRule.onNodeWithContentDescription("Show view controls")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val scrollPad = composeRule.onNodeWithTag("remote-scroll-pad")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val panel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val quickActions = composeRule.onNodeWithTag("console-quick-actions")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "The remote scroll pad $scrollPad must occupy the area immediately right of the caret $caret",
            scrollPad.left >= caret.right - 1f && scrollPad.left - caret.right <= 16f,
        )
        assertEquals(
            "The dedicated scroll pad must meet the right edge of the full-width strip",
            preview.right,
            scrollPad.right,
            1f,
        )
        val density = composeRule.activity.resources.displayMetrics.density
        assertTrue(scrollPad.width >= 48f * density - 1f)
        assertTrue(scrollPad.height >= 48f * density - 1f)
        assertRectsDoNotOverlap(
            panel,
            quickActions,
            "Keyboard/settings shortcuts must not cover the navigation or scroll pad",
        )

        composeRule.onNodeWithTag("remote-scroll-pad").performTouchInput {
            swipe(
                start = Offset(centerX, height * 0.82f),
                end = Offset(centerX, height * 0.18f),
                durationMillis = 400,
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) { backend.scrollSteps.isNotEmpty() }
        assertTrue("An upward swipe must emit positive remote wheel steps", backend.scrollSteps.sum() > 0)

        composeRule.onNodeWithTag("remote-scroll-pad").performTouchInput {
            swipe(
                start = Offset(width * 0.82f, centerY),
                end = Offset(width * 0.18f, centerY),
                durationMillis = 400,
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) { backend.horizontalScrollSteps.isNotEmpty() }
        assertTrue(
            "A left swipe must emit positive Shift-wheel compatibility steps",
            backend.horizontalScrollSteps.sum() > 0,
        )

        val preImePreviewHeight = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot.height
        val verticalCountBeforeKeyboard = backend.scrollSteps.size
        val horizontalCountBeforeKeyboard = backend.horizontalScrollSteps.size
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        waitForBottomDockedViewPanelAndStablePreview(preImePreviewHeight)
        val imePreview = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        assertViewNavigationContentSpansPreview(imePreview)
        assertRectsDoNotOverlap(
            composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot,
            composeRule.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot,
            "Keyboard/settings shortcuts must remain clear of the IME-docked strip",
        )
        composeRule.onNodeWithTag("remote-scroll-pad").assertIsDisplayed().performTouchInput {
            swipe(
                start = Offset(centerX, height * 0.18f),
                end = Offset(centerX, height * 0.82f),
                durationMillis = 400,
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) {
            backend.scrollSteps.size > verticalCountBeforeKeyboard
        }
        assertTrue(
            "A downward swipe must emit negative remote wheel steps",
            backend.scrollSteps.drop(verticalCountBeforeKeyboard).sum() < 0,
        )

        composeRule.onNodeWithTag("remote-scroll-pad").performTouchInput {
            swipe(
                start = Offset(width * 0.18f, centerY),
                end = Offset(width * 0.82f, centerY),
                durationMillis = 400,
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) {
            backend.horizontalScrollSteps.size > horizontalCountBeforeKeyboard
        }
        assertTrue(
            "A right swipe must emit negative compatibility steps while the keyboard is open",
            backend.horizontalScrollSteps.drop(horizontalCountBeforeKeyboard).sum() < 0,
        )
    }

    private inner class TestMicrophone : MicrophoneControls {
        override val state = MutableStateFlow<MicrophoneState>(MicrophoneState.Off)
        var starts = 0
        var requested: MinimalModeShortcuts? = null
        val exits = mutableListOf<Boolean>()
        override fun start(destination: ApprovedCoreDestination, minimal: MinimalModeShortcuts?) {
            assertEquals(ApprovedCoreDestination(profile.id, profile.authority, 7L), destination)
            starts++
            requested = minimal
            state.value = MicrophoneState.Checking
        }
        override fun enterMinimal(destination: ApprovedCoreDestination, shortcuts: MinimalModeShortcuts) {
            requested = shortcuts
            (state.value as? MicrophoneState.Live)?.let { goLive(it.meter) }
        }
        fun goLive(meter: MicrophoneMeter = MicrophoneMeter()) {
            state.value = MicrophoneState.Live(meter, minimal = requested != null)
        }
        override fun exitMinimal(live: MicrophoneState.Live, stopSharing: Boolean) {
            assertSame(state.value, live)
            assertTrue(live.minimal)
            requested = null
            exits += stopSharing
            if (stopSharing) stop() else goLive(live.meter)
        }
        override fun permissionResult(request: MicrophoneState.PermissionRequest, granted: Boolean) = Unit
        override fun stop() {
            requested = null
            state.value = MicrophoneState.Off
        }
    }

    private val holdDuration get() = android.view.ViewConfiguration.getLongPressTimeout() + 200L

    private fun assertScreenKeptOn(expected: Boolean) {
        fun keepsAwake(view: View): Boolean = view.keepScreenOn ||
            (view is ViewGroup && (0 until view.childCount).any { keepsAwake(view.getChildAt(it)) })
        composeRule.runOnIdle { assertEquals(expected, keepsAwake(composeRule.activity.window.decorView)) }
    }

    private fun assertWaveformFollowsAudio(meter: MicrophoneMeter) {
        val signal = composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true)
        // The bright trace leaves the centre line only when PCM data arrives.
        fun hasSignal(): Boolean {
            val pixels = signal.captureToImage().asAndroidBitmap()
            val y = pixels.height / 4
            return (0 until pixels.width).any { x ->
                val color = pixels.getPixel(x, y)
                Color.blue(color) > 110 && Color.blue(color) - Color.red(color) > 22
            }
        }
        assertFalse("No signal before a capture block arrives", hasSignal())
        repeat(12) {
            meter.acceptPcm16(java.nio.ByteBuffer.wrap(byteArrayOf(0, 64, 0, -64)), 4)
            composeRule.mainClock.advanceTimeBy(32)
        }
        assertTrue("Incoming audio should change the waveform", hasSignal())
        composeRule.mainClock.advanceTimeBy(1800)
        assertFalse("Silence should clear the waveform", hasSignal())
    }

    private fun assertMinimalConsole() {
        listOf("console-shortcuts", "console-quick-actions", "console-shortcut-keys", "view-navigation-panel",
            "view-navigation-controls", "keyboard-accessory", "console-control-sheet").forEach {
            composeRule.onNodeWithTag(it).assertDoesNotExist()
        }
        val preview = composeRule.onNodeWithTag("remote-preview").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(composeRule.onRoot().fetchSemanticsNode().boundsInRoot, preview)
        assertEquals(preview, composeRule.onNodeWithTag("remote-input-layer").fetchSemanticsNode().boundsInRoot)
        val stop = composeRule.onNodeWithTag("microphone-stop").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            .assertContentDescriptionEquals("Stop microphone").fetchSemanticsNode().boundsInRoot
        val wave = composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(stop.contains(wave.center) && stop.width < preview.width / 2)
        assertScreenKeptOn(true)
    }

    private fun startMinimalConsole(): TestMicrophone {
        val mic = TestMicrophone()
        renderConsole(
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
            skipMicrophoneConfirmation = mutableStateOf(true),
        )
        composeRule.onNodeWithTag("microphone-quick-action").performTouchInput { longClick(durationMillis = holdDuration) }
        composeRule.runOnIdle {
            assertEquals(1, mic.starts)
            assertEquals(MinimalModeShortcuts.Default, mic.requested)
            mic.goLive()
        }
        assertMinimalConsole()
        return mic
    }

    @Test
    fun minimalMicrophoneRespectsConsentWaitsForLiveAndRestoresControlsWithoutStopping() {
        val mic = TestMicrophone()
        renderConsole(features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic))
        val shortcut = composeRule.onNodeWithTag("microphone-quick-action")
        val stop = composeRule.onNodeWithTag("microphone-stop")
        val pad = composeRule.onNodeWithTag("view-navigation-panel")
        assertScreenKeptOn(false)
        shortcut.performTouchInput { longClick(durationMillis = holdDuration) }
        composeRule.onNodeWithTag("microphone-confirm").assertIsDisplayed()
        assertEquals(0, mic.starts)
        composeRule.onNodeWithText("Cancel").performClick()
        assertScreenKeptOn(false)
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithTag("console-microphone-action").performScrollTo()
            .performTouchInput { longClick(durationMillis = holdDuration) }
        composeRule.onNodeWithTag("microphone-confirm").performClick()
        assertEquals(1, mic.starts)
        pad.assertIsDisplayed()
        stop.assertContentDescriptionEquals("Cancel microphone setup")
        composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true).assertDoesNotExist()
        assertScreenKeptOn(true)
        val live = MicrophoneMeter()
        assertEquals(MinimalModeShortcuts.Default, mic.requested)
        composeRule.runOnIdle { mic.goLive(live) }
        assertMinimalConsole()
        assertWaveformFollowsAudio(live)
        assertEquals(true, backend.relativePointer)
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        pad.assertIsDisplayed()
        assertSame(live, (mic.state.value as MicrophoneState.Live).meter)
        assertEquals(false, backend.relativePointer)
        assertEquals(listOf(false), mic.exits)
        assertScreenKeptOn(true)

        // Holding the live shortcut reuses this stream. A normal tap on the small waveform ends it.
        stop.performTouchInput { longClick(durationMillis = holdDuration) }
        assertMinimalConsole()
        assertSame(live, (mic.state.value as MicrophoneState.Live).meter)
        assertEquals(1, mic.starts)
        composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true).performTouchInput { click() }
        shortcut.assertIsDisplayed()
        pad.assertIsDisplayed()
        assertScreenKeptOn(false)
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(listOf(false, true), mic.exits)
        assertEquals(0, backend.remoteInputCallCount)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    // Read the actual video transform independently of the gesture mapping.
    private fun videoRectInInputLayer(): Rect {
        val size = composeRule.onNodeWithTag("remote-input-layer").fetchSemanticsNode().size
        val matrix = captureTextureTransform()
        val left = matrix[Matrix.MTRANS_X]
        val top = matrix[Matrix.MTRANS_Y]
        return Rect(
            left, top,
            left + size.width * matrix[Matrix.MSCALE_X],
            top + size.height * matrix[Matrix.MSCALE_Y],
        )
    }

    private fun assertClickTarget(index: Int, target: Offset, frame: Rect) {
        val (x, y) = backend.absoluteMoves[index]
        val session = backend.session.value
        val screenX = frame.left + x / 32767f * (session.remoteWidth - 1) * frame.width / session.remoteWidth
        val screenY = frame.top + y / 32767f * (session.remoteHeight - 1) * frame.height / session.remoteHeight
        assertEquals("Click $index X", target.x, screenX, 1f)
        assertEquals("Click $index Y", target.y, screenY, 1f)
    }

    @Test
    fun minimalMicrophoneHoldsClickUnderOneFingerOrBetweenTwoFingers() {
        val mic = startMinimalConsole()
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        layer.performTouchInput {
            click()
            doubleClick()
            down(0, center)
            down(1, Offset(centerX + 100f, centerY))
            up(1)
            advanceEventTime(holdDuration)
            up(0)
            down(center)
            cancel()
            down(0, center)
            down(1, Offset(centerX + 100f, centerY))
            down(2, Offset(centerX - 100f, centerY))
            advanceEventTime(holdDuration)
            up(2)
            up(1)
            up(0)
        }
        assertEquals(0, backend.remoteInputCallCount)
        val frame = videoRectInInputLayer()
        val left = frame.center - Offset(frame.width * 0.24f, frame.height * 0.17f)
        val right = frame.center + Offset(frame.width * 0.21f, frame.height * 0.13f)
        layer.performTouchInput {
            longClick(left, durationMillis = holdDuration * 2)
            down(0, right - Offset(50f, 0f))
            advanceEventTime(100)
            down(1, right + Offset(50f, 0f))
            moveTo(1, right + Offset(51f, 0f))
            advanceEventTime(holdDuration * 2)
            up(0)
            up(1)
        }
        assertEquals(
            listOf(MouseButton.Left to true, MouseButton.Left to false,
                MouseButton.Right to true, MouseButton.Right to false),
            backend.mouseButtonEvents,
        )
        assertEquals(2, backend.absoluteMoveCalls)
        assertClickTarget(0, left, frame)
        assertClickTarget(1, right, frame)
        assertEquals(6, backend.remoteInputCallCount)

        // Start in the portrait letterbox, outside the frame. A pause after moving is not a hold.
        layer.performTouchInput {
            down(Offset(width * 0.2f, height * 0.1f))
            moveTo(Offset(width * 0.8f, height * 0.2f))
            advanceEventTime(holdDuration)
            up()
        }
        assertTrue(backend.relativeMoveCalls > 0)
        val moves = backend.relativeMoveCalls
        composeRule.onNodeWithTag("microphone-stop").performTouchInput { swipe(center, center - Offset(0f, 160f)) }
        assertTrue(backend.relativeMoveCalls > moves)
        assertTrue(mic.state.value is MicrophoneState.Live)
        assertEquals(6 + backend.relativeMoveCalls, backend.remoteInputCallCount)
        val beforeStop = backend.remoteInputCallCount
        composeRule.onNodeWithTag("microphone-stop").performMouseInput { click() }
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(beforeStop, backend.remoteInputCallCount)
    }

    @Test
    fun minimalTouchDoesNotCancelQueuedShortcutsWhenChangingPointerModes() {
        val mic = startMinimalConsole()
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        layer.performTouchInput {
            swipe(center, center + Offset(120f, 0f))
            longClick(center, holdDuration)
        }
        assertTrue(backend.relativeMoveCalls > 0)
        assertEquals(1, backend.absoluteMoveCalls)
        val releases = backend.releaseAllCalls
        composeRule.onNodeWithTag("microphone-stop").performTouchInput { click() }
        composeRule.onNodeWithTag("microphone-quick-action").assertIsDisplayed()
        assertEquals(MicrophoneState.Off, mic.state.value)
        // A global release between the two Esc taps cancels the second tap.
        assertEquals(releases, backend.releaseAllCalls)

        layer.performTouchInput { click(center) }
        composeRule.onNodeWithTag("microphone-quick-action").performTouchInput { longClick(durationMillis = holdDuration) }
        composeRule.runOnIdle { mic.goLive() }
        assertMinimalConsole()
        assertEquals(releases, backend.releaseAllCalls)
    }

    @Test
    fun leavingMinimalModeStillReleasesAHeldExternalMouseButton() {
        val mic = startMinimalConsole()
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        layer.performMouseInput {
            moveTo(center)
            press()
        }
        assertEquals(listOf(MouseButton.Left to true), backend.mouseButtonEvents)
        val releases = backend.releaseAllCalls
        composeRule.runOnIdle { mic.exitMinimal(mic.state.value as MicrophoneState.Live, stopSharing = true) }
        composeRule.onNodeWithTag("microphone-quick-action").assertIsDisplayed()
        assertEquals(releases + 1, backend.releaseAllCalls)
        layer.performMouseInput { release() }
    }

    @Test
    fun minimalMicrophoneHoldsInMarginsAndOnTheStopButtonNeverClickThrough() {
        val mic = startMinimalConsole()
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        val frame = videoRectInInputLayer()
        layer.performTouchInput {
            if (frame.top > 1f) longClick(Offset(centerX, frame.top / 2f), holdDuration)
            if (frame.left > 1f) longClick(Offset(frame.left / 2f, centerY), holdDuration)
            // Enlarge the picture so a click through Stop would be inside the video.
            pinch(
                start0 = center - Offset(50f, 0f), start1 = center + Offset(50f, 0f),
                end0 = center - Offset(width * 0.4f, 0f), end1 = center + Offset(width * 0.4f, 0f),
                durationMillis = 600,
            )
        }
        val stop = composeRule.onNodeWithTag("microphone-stop")
        val stopCenter = stop.fetchSemanticsNode().boundsInRoot.center - layer.fetchSemanticsNode().boundsInRoot.topLeft
        assertTrue(videoRectInInputLayer().contains(stopCenter))
        stop.performTouchInput { longClick(durationMillis = holdDuration) }
        assertTrue(mic.state.value is MicrophoneState.Live)
        assertEquals(0, backend.remoteInputCallCount)
        stop.performTouchInput { click() }
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(0, backend.remoteInputCallCount)
    }

    @Test
    fun minimalMicrophonePinchAndPanAreLocalEvenWhenOneFingerLingers() {
        startMinimalConsole()
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        val before = captureTextureTransform()
        layer.performTouchInput {
            pinch(
                start0 = Offset(centerX - 80f, centerY), start1 = Offset(centerX + 80f, centerY),
                end0 = Offset(centerX - 160f, centerY), end1 = Offset(centerX + 160f, centerY),
                durationMillis = 700,
            )
        }
        val zoomed = captureTextureTransform()
        assertEquals(2 * before[Matrix.MSCALE_X], zoomed[Matrix.MSCALE_X], 0.02f)
        layer.performTouchInput {
            down(0, Offset(centerX - 100f, centerY))
            down(1, Offset(centerX + 100f, centerY))
            updatePointerTo(0, Offset(centerX - 20f, centerY))
            updatePointerTo(1, Offset(centerX + 180f, centerY))
            move()
            advanceEventTime(holdDuration)
            up(1)
            moveTo(0, Offset(centerX + 80f, centerY))
            advanceEventTime(holdDuration)
            up(0)
        }
        val panned = captureTextureTransform()
        assertEquals(zoomed[Matrix.MSCALE_X], panned[Matrix.MSCALE_X], 0.02f)
        assertEquals(zoomed[Matrix.MTRANS_X] + 80f, panned[Matrix.MTRANS_X], 1f)
        assertEquals(0, backend.remoteInputCallCount)
        assertEquals(1, backend.attachSurfaceCalls)

        val frame = videoRectInInputLayer()
        val target = frame.center - Offset(145f, 65f)
        layer.performTouchInput { longClick(target, holdDuration) }
        assertEquals(1, backend.absoluteMoveCalls)
        assertClickTarget(0, target, frame)
        assertEquals(listOf(MouseButton.Left to true, MouseButton.Left to false), backend.mouseButtonEvents)
    }

    @Test
    fun minimalMicrophoneSurvivesActivityRotationAndEscapeKeepsTheStreamLive() {
        val mic = startMinimalConsole()
        val live = (mic.state.value as MicrophoneState.Live).meter
        val original = composeRule.activity
        val orientation = original.resources.configuration.orientation
        requestedOrientationToRestore = original.requestedOrientation
        configurationOrientationToRestore = orientation
        composeRule.runOnIdle {
            original.requestedOrientation = if (orientation == Configuration.ORIENTATION_PORTRAIT) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.activity !== original && composeRule.activity.resources.configuration.orientation != orientation
        }
        // ComponentActivity has no onCreate content of its own. Reattach the same session.
        renderConsole(
            activity = composeRule.activity,
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
        )
        assertMinimalConsole()
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput {
            click()
            swipe(center, center + Offset(120f, 0f))
        }
        assertTrue(backend.relativeMoveCalls > 0)
        assertEquals(backend.relativeMoveCalls, backend.remoteInputCallCount)
        val frame = videoRectInInputLayer()
        val target = frame.center + Offset(frame.width * 0.25f, -frame.height * 0.18f)
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput { longClick(target, holdDuration) }
        assertEquals(1, backend.absoluteMoveCalls)
        assertClickTarget(0, target, frame)
        composeRule.runOnIdle {
            val activity = composeRule.activity
            assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE)))
            assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE)))
        }
        composeRule.onNodeWithTag("view-navigation-panel").assertIsDisplayed()
        assertTrue(backend.keyEvents.isEmpty())
        assertSame(live, (mic.state.value as MicrophoneState.Live).meter)
        assertEquals(listOf(false), mic.exits)
        assertEquals(1, mic.starts)
        assertScreenKeptOn(true)
        composeRule.onNodeWithTag("microphone-stop").performClick()
        assertScreenKeptOn(false)
    }

    @Test
    fun microphoneFailureAndCancellationRestoreTimeoutAndClearMinimalRequest() {
        val mic = startMinimalConsole()
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Failure.Connection }
        composeRule.onNodeWithText("Microphone off").assertIsDisplayed()
        assertScreenKeptOn(false)
        composeRule.onNodeWithText("OK").performClick()
        val shortcut = composeRule.onNodeWithTag("microphone-quick-action")
        val stop = composeRule.onNodeWithTag("microphone-stop")
        shortcut.performTouchInput { longClick(durationMillis = holdDuration) }
        stop.assertContentDescriptionEquals("Cancel microphone setup").performClick()
        assertScreenKeptOn(false)
        shortcut.performTouchInput { click() }
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Live(MicrophoneMeter()) }
        composeRule.onNodeWithTag("view-navigation-panel").assertIsDisplayed()
        assertScreenKeptOn(true)
        stop.performTouchInput { click() }
        assertScreenKeptOn(false)
        assertEquals(3, mic.starts)
    }

    @Test
    fun minimalMicrophoneClosesTheKeyboardAndPreservesTheHiddenPad() {
        val mic = TestMicrophone()
        val live = MicrophoneMeter()
        mic.goLive(live)
        renderConsole(features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic))
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithContentDescription("Hide view pad").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.activity.currentFocus?.onCheckIsTextEditor() == true
        }
        composeRule.onNodeWithTag("microphone-stop").performTouchInput { longClick(durationMillis = holdDuration) }
        assertMinimalConsole()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val decor = composeRule.activity.window.decorView
            composeRule.activity.currentFocus?.onCheckIsTextEditor() != true &&
                ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == false
        }
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithContentDescription("Show keyboard").assertIsDisplayed()
        composeRule.onNodeWithTag("view-navigation-panel").assertDoesNotExist()
        composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true).assertIsDisplayed()
        assertSame(live, (mic.state.value as MicrophoneState.Live).meter)
        assertEquals(0, mic.starts)
        assertTrue(backend.keyEvents.isEmpty())
        assertScreenKeptOn(true)
    }

    @Test
    fun minimalModeEditorKeepsAnUnsavedShortcutAcrossRotation() {
        val mic = TestMicrophone()
        val shortcuts = mutableStateOf(MinimalModeShortcuts.Default)
        val features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic)
        renderConsole(features = features, shortcuts = shortcuts)
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithTag("microphone-shortcuts").performScrollTo().performClick()
        composeRule.onNodeWithTag("microphone-shortcuts-entry").performTextReplacement("Ctrl+K, Ctrl+S")
        val original = composeRule.activity
        val orientation = original.resources.configuration.orientation
        requestedOrientationToRestore = original.requestedOrientation
        configurationOrientationToRestore = orientation
        composeRule.runOnIdle {
            original.requestedOrientation = if (orientation == Configuration.ORIENTATION_PORTRAIT) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.activity !== original && composeRule.activity.resources.configuration.orientation != orientation
        }
        renderConsole(activity = composeRule.activity, features = features, shortcuts = shortcuts)
        composeRule.onNodeWithTag("microphone-shortcuts-entry").assertTextContains("Ctrl+K, Ctrl+S")
        assertEquals(MinimalModeShortcuts.Default, shortcuts.value)
        composeRule.onNodeWithTag("microphone-shortcuts-save").performClick()
        assertEquals("Ctrl+K, Ctrl+S", shortcuts.value.enter.label)
        assertTrue(backend.keyEvents.isEmpty())
        assertEquals(0, mic.starts)
    }

    @Test
    fun minimalModeEditorValidatesSavesAndRestoresWithoutSendingKeys() {
        val mic = TestMicrophone()
        val shortcuts = mutableStateOf(MinimalModeShortcuts.Default)
        renderConsole(
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
            shortcuts = shortcuts,
        )
        composeRule.onNodeWithTag("console-controls-action").performClick()
        val edit = composeRule.onNodeWithTag("microphone-shortcuts")
        val entry = composeRule.onNodeWithTag("microphone-shortcuts-entry")
        val exit = composeRule.onNodeWithTag("microphone-shortcuts-exit")
        val save = composeRule.onNodeWithTag("microphone-shortcuts-save")
        edit.performScrollTo().performClick()
        entry.assertTextContains("Ctrl+Shift+Space").performTextReplacement("Ctrl+")
        save.assertIsNotEnabled()
        entry.performTextReplacement("Alt+F9, Ctrl+K")
        exit.assertTextContains("Esc, Esc")
        composeRule.onNodeWithContentDescription("Clear exit shortcut").performScrollTo().performClick()
        save.assertIsEnabled().performClick()
        assertEquals("Alt+F9, Ctrl+K", shortcuts.value.enter.label)
        assertEquals("", shortcuts.value.exit.label)
        composeRule.onNodeWithTag("console-controls-action").performClick()
        edit.performScrollTo().performClick()
        composeRule.onNodeWithText("Restore defaults").performScrollTo().performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals("Alt+F9, Ctrl+K", shortcuts.value.enter.label)
        composeRule.onNodeWithTag("microphone-quick-action").performTouchInput { longClick(durationMillis = holdDuration) }
        composeRule.onNodeWithText("On entry · Alt+F9, Ctrl+K", substring = true).assertExists()
        composeRule.onNodeWithTag("microphone-confirm").performClick()
        assertEquals(shortcuts.value, mic.requested)
        composeRule.onNodeWithTag("microphone-stop").performClick()
        composeRule.onNodeWithTag("console-controls-action").performClick()
        edit.performScrollTo().performClick()
        composeRule.onNodeWithText("Restore defaults").performScrollTo().performClick()
        save.performClick()
        assertEquals(MinimalModeShortcuts.Default, shortcuts.value)
        assertTrue(backend.keyEvents.isEmpty())
        assertTrue(mic.exits.isEmpty())
    }

    @Test
    fun rememberedMicrophonePromptRequiresExplicitStartAndCanBeRestored() {
        val mic = TestMicrophone()
        val skip = mutableStateOf(false)
        renderConsole(
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
            skipMicrophoneConfirmation = skip,
        )
        val shortcut = composeRule.onNodeWithTag("microphone-quick-action")
        val checkbox = composeRule.onNodeWithTag("microphone-skip-confirmation")
        val confirm = composeRule.onNodeWithTag("microphone-confirm")
        val stop = composeRule.onNodeWithTag("microphone-stop")
        val controls = composeRule.onNodeWithTag("console-controls-action")
        shortcut.performClick()
        checkbox.assertIsOff().performClick()
        checkbox.assertIsOn()
        composeRule.onNodeWithText("Cancel").performClick()
        assertFalse(skip.value)
        assertEquals(0, mic.starts)
        shortcut.performClick()
        checkbox.assertIsOff().performClick()
        confirm.performClick()
        assertTrue(skip.value)
        stop.performClick()
        assertEquals(1, mic.starts)
        shortcut.performClick()
        confirm.assertDoesNotExist()
        stop.assertIsDisplayed().performClick()
        assertEquals(2, mic.starts)
        controls.performClick()
        composeRule.onNodeWithTag("console-microphone-action").performScrollTo().performClick()
        confirm.assertDoesNotExist()
        stop.performClick()
        assertEquals(3, mic.starts)
        controls.performClick()
        composeRule.onNodeWithText("Confirm before sharing microphone").performScrollTo().assertIsOff().performClick()
        composeRule.onNodeWithContentDescription("Close controls").performScrollTo().performClick()
        shortcut.performClick()
        checkbox.assertIsOff()
        assertEquals(3, mic.starts)
    }

    @Test
    fun holdingShortcutsWorksWithThePhoneKeyboardClosed() {
        renderConsole(virtualWindow = DpSize(320.dp, 640.dp))
        val duration = android.view.ViewConfiguration.getLongPressTimeout() + 320L
        composeRule.onNodeWithTag("console-key-enter").performTouchInput { longClick(durationMillis = duration) }
        assertEquals(
            listOf(
                RemoteKey.Shift to true, RemoteKey.Enter to true,
                RemoteKey.Enter to false, RemoteKey.Shift to false,
            ),
            backend.keyEvents,
        )
        composeRule.onNodeWithTag("console-key-backspace").performTouchInput { longClick(durationMillis = duration) }
        val repeats = backend.keyEvents.drop(4).chunked(2)
        assertTrue(repeats.size >= 3)
        repeats.forEach { assertEquals(listOf(RemoteKey.Backspace to true, RemoteKey.Backspace to false), it) }
        composeRule.onNodeWithTag("keyboard-accessory").assertDoesNotExist()
    }

    @Test
    fun permanentShortcutsSendOneKeyPairEachWithoutAMicrophoneOrKeyboard() {
        renderConsole(virtualWindow = DpSize(320.dp, 640.dp))
        val keys = listOf(RemoteKey.Tab, RemoteKey.Backspace, RemoteKey.Enter)
        val panel = composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot
        val tools = composeRule.onNodeWithTag("console-quick-actions").fetchSemanticsNode().boundsInRoot
        val targets = keys.map { key ->
            val button = composeRule.onNodeWithContentDescription(key.name)
                .assertIsDisplayed().assertIsEnabled().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            val bounds = button.fetchSemanticsNode().boundsInRoot
            assertRectsDoNotOverlap(bounds, panel, "The shortcut must not intercept a pan")
            assertRectsDoNotOverlap(bounds, tools, "The shortcut must not overlap a utility")
            button.performTouchInput { click() }
            bounds
        }
        targets.zipWithNext().forEach { (left, right) ->
            assertRectsDoNotOverlap(left, right, "Adjacent remote keys must have separate hit targets")
            assertEquals(left.top, right.top, 1f)
        }
        assertEquals(keys.flatMap { listOf(it to true, it to false) }, backend.keyEvents)
        composeRule.onNodeWithTag("keyboard-accessory").assertDoesNotExist()
        composeRule.onNodeWithTag("microphone-quick-action").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithTag("console-key-tab").assertIsDisplayed().performTouchInput { click() }
        assertEquals(listOf(RemoteKey.Tab to true, RemoteKey.Tab to false), backend.keyEvents.takeLast(2))
        assertEquals(8, backend.keyEvents.size)
        assertEquals(0, backend.remoteInputCallCount)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    @Test
    fun wideShortcutsLeaveThePreviewCentreClearAndHoldTheirPositionWhileSharing() {
        val mic = TestMicrophone()
        renderConsole(
            virtualWindow = DpSize(800.dp, 360.dp),
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
        )
        val preview = composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot
        val keys = composeRule.onNodeWithTag("console-shortcut-keys")
        val tools = composeRule.onNodeWithTag("console-quick-actions")
        val keyBounds = keys.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val toolBounds = tools.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(keyBounds.right < preview.left + preview.width * 0.35f)
        assertTrue(toolBounds.left > preview.left + preview.width * 0.65f)
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Live(MicrophoneMeter()) }
        assertEquals(keyBounds, keys.fetchSemanticsNode().boundsInRoot)
        assertEquals(toolBounds, tools.fetchSemanticsNode().boundsInRoot)
        composeRule.onNodeWithTag("microphone-stop").assertIsDisplayed().performClick()
        assertEquals(keyBounds, keys.fetchSemanticsNode().boundsInRoot)
        assertTrue(backend.keyEvents.isEmpty())
    }

    @Test
    fun narrowCometKeepsThreeKeysAndMicOnOneRowWithClipboardInControls() {
        val mic = TestMicrophone()
        renderConsole(
            virtualWindow = DpSize(320.dp, 640.dp),
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
        )
        val buttons = listOf("console-key-tab", "console-key-backspace", "console-key-enter",
            "microphone-quick-action", "console-keyboard-action", "console-controls-action")
        val rects = buttons.map {
            composeRule.onNodeWithTag(it).assertIsDisplayed().assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        }
        rects.zipWithNext().forEach { (a, b) ->
            assertEquals(a.top, b.top, 1f)
            assertRectsDoNotOverlap(a, b, "Each action needs its own full touch target")
        }
        composeRule.onNodeWithTag("console-key-tab").performTouchInput { click() }
        assertEquals(listOf(RemoteKey.Tab to true, RemoteKey.Tab to false), backend.keyEvents)
        assertEquals(0, mic.starts)
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        val expanded = composeRule.onNodeWithTag("view-navigation-controls").fetchSemanticsNode().boundsInRoot
        val panel = composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot
        assertTrue("Two rows of controls fit above the pad", expanded.height <= rects.first().height * 2.25f)
        assertRectsDoNotOverlap(panel, expanded, "The waveform must stay interactive")
        buttons.take(4).forEach { composeRule.onNodeWithTag(it).assertIsDisplayed().assertWidthIsAtLeast(48.dp) }
        composeRule.onNodeWithContentDescription("Hide view controls").performClick()
        composeRule.onNodeWithTag("console-controls-action").performTouchInput { click() }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.console_type_phone_clipboard))
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun shortcutsStayOffDuringClipboardTransfers() {
        val mic = TestMicrophone()
        mic.state.value = MicrophoneState.Live(MicrophoneMeter())
        renderConsole(
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
            connectedSession = backend.session.value.copy(
                pasteProgress = RemotePasteProgress(operationToken = 1, sentKeystrokes = 2, totalKeystrokes = 8),
            ),
        )
        composeRule.onNodeWithTag("console-key-tab").assertIsNotEnabled().performTouchInput { click() }
        composeRule.onNodeWithTag("console-key-enter").assertIsNotEnabled().performTouchInput { click() }
        composeRule.onNodeWithTag("console-key-backspace").assertIsNotEnabled().performTouchInput { click() }
        composeRule.onNodeWithTag("microphone-stop").assertIsEnabled().performClick()
        assertTrue(backend.keyEvents.isEmpty())
        assertEquals(MicrophoneState.Off, mic.state.value)
    }

    @Test
    fun compactTypingKeepsMicrophoneKeysClearOfTheKeyboardControls() {
        val mic = TestMicrophone()
        renderCompactTyping(
            height = 138.dp,
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
        )
        val editor = composeRule.runOnIdle { composeRule.activity.currentFocus }
        val stop = composeRule.onNodeWithTag("microphone-stop")
        val backspace = composeRule.onNodeWithTag("console-key-backspace")
        val enter = composeRule.onNodeWithTag("console-key-enter")
        val shortcuts = composeRule.onNodeWithTag("console-quick-actions")
        val extra = composeRule.onNodeWithTag("console-extra-keys")
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Live(MicrophoneMeter()) }
        val tab = composeRule.onNodeWithTag("console-key-tab")
        for (button in listOf(stop, tab, backspace, enter)) {
            val bounds = button.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            for (other in listOf(shortcuts, extra)) {
                assertRectsDoNotOverlap(bounds, other.assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
                    "The mic controls must not cover the compact keyboard shortcuts")
            }
        }
        composeRule.onNodeWithTag("console-controls-action").assertIsDisplayed()
        extra.assertContentDescriptionEquals("Extra keys")
        extra.performClick()
        val accessory = composeRule.onNodeWithTag("keyboard-accessory").assertIsDisplayed()
        assertRectsDoNotOverlap(backspace.fetchSemanticsNode().boundsInRoot,
            accessory.fetchSemanticsNode().boundsInRoot, "The shared row must leave room for extra keys")
        tab.performTouchInput { click() }
        backspace.performClick()
        enter.performClick()
        assertEquals(
            listOf(
                RemoteKey.Tab to true, RemoteKey.Tab to false,
                RemoteKey.Backspace to true, RemoteKey.Backspace to false,
                RemoteKey.Enter to true, RemoteKey.Enter to false,
            ),
            backend.keyEvents,
        )
        stop.performClick()
        tab.assertIsDisplayed()
        backspace.assertIsDisplayed()
        enter.assertIsDisplayed()
        composeRule.runOnIdle { assertSame(editor, composeRule.activity.currentFocus) }
    }

    @Test
    fun tabUsesOneShotControlAndClearsItForTheNextShortcut() {
        renderConsole()
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { composeRule.activity.currentFocus?.onCheckIsTextEditor() == true }
        composeRule.onNodeWithText("Ctrl").performClick()
        composeRule.onNodeWithTag("console-key-tab").performTouchInput { click() }
        composeRule.onNodeWithTag("console-key-enter").performTouchInput { click() }
        assertEquals(
            listOf(
                RemoteKey.Control to true, RemoteKey.Tab to true, RemoteKey.Tab to false,
                RemoteKey.Control to false, RemoteKey.Enter to true, RemoteKey.Enter to false,
            ),
            backend.keyEvents,
        )
        composeRule.onNodeWithContentDescription("Hide keyboard").assertIsDisplayed()
    }

    @Test
    fun shortcutPressCannotCrossAnInputRelease() {
        val session = renderCompactTyping()
        val key = composeRule.onNodeWithTag("console-key-tab").assertIsDisplayed()
        key.performTouchInput { down(center) }
        composeRule.runOnIdle {
            session.value = session.value.copy(inputReleaseGeneration = session.value.inputReleaseGeneration + 1)
        }
        key.performTouchInput { up() }
        assertTrue(backend.keyEvents.isEmpty())
        key.performTouchInput { click() }
        assertEquals(listOf(RemoteKey.Tab to true, RemoteKey.Tab to false), backend.keyEvents)
    }

    @Test
    fun microphoneKeysCommitComposingTextAndLeaveKeyboardOpen() {
        val mic = TestMicrophone()
        mic.state.value = MicrophoneState.Live(MicrophoneMeter())
        renderConsole(features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic))
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { composeRule.activity.currentFocus?.onCheckIsTextEditor() == true }
        composeRule.runOnIdle {
            val ime = checkNotNull(composeRule.activity.currentFocus?.onCreateInputConnection(EditorInfo()))
            assertTrue(ime.setComposingText("draft", 1))
        }
        composeRule.onNodeWithTag("console-key-enter").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 2_000) { backend.committedText.isNotEmpty() }
        assertEquals(listOf("draft" to KeyboardLayout.Us), backend.committedText)
        assertEquals(listOf(RemoteKey.Enter to true, RemoteKey.Enter to false), backend.keyEvents)
        composeRule.onNodeWithContentDescription("Hide keyboard").assertIsDisplayed()
        assertTrue(mic.state.value is MicrophoneState.Live)
    }

    @Test
    fun microphoneShortcutConfirmsShowsRealLevelsAndStopsWithOrWithoutThePad() {
        val mic = TestMicrophone()
        renderConsole(
            virtualWindow = DpSize(360.dp, 740.dp),
            features = ConsoleFeatureBundle(core = backend, appliance = null, microphone = mic),
            showPanBarInstructions = mutableStateOf(true),
        )
        val shortcut = composeRule.onNodeWithTag("microphone-quick-action")
        val stop = composeRule.onNodeWithTag("microphone-stop")
        val signal = composeRule.onNodeWithTag("microphone-waveform", useUnmergedTree = true)
        val enter = composeRule.onNodeWithTag("console-key-enter")
        val backspace = composeRule.onNodeWithTag("console-key-backspace")
        val tab = composeRule.onNodeWithTag("console-key-tab")
        val keys = listOf(tab, backspace, enter)
        fun keyPositions() = keys.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        val initialKeys = keyPositions()
        val initialMic = shortcut.fetchSemanticsNode().boundsInRoot
        val pad = composeRule.onNodeWithTag("view-navigation-pad")
        val startBounds = pad.fetchSemanticsNode().boundsInRoot
        val tips = composeRule.onNodeWithText("Double-tap to zoom")
        tips.assertIsDisplayed()
        shortcut.assertIsDisplayed().performClick()
        assertEquals(0, mic.starts)
        composeRule.onNodeWithTag("microphone-confirm").performClick()
        stop.assertIsDisplayed()
        signal.assertDoesNotExist()
        assertEquals(initialKeys, keyPositions())
        assertEquals(initialMic, stop.fetchSemanticsNode().boundsInRoot)
        stop.performClick()
        assertEquals(MicrophoneState.Off, mic.state.value)

        shortcut.performClick()
        composeRule.onNodeWithTag("microphone-confirm").performClick()
        val meter = MicrophoneMeter()
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Live(meter) }
        signal.assertIsDisplayed()
        assertEquals(initialKeys, keyPositions())
        assertEquals(initialMic, stop.fetchSemanticsNode().boundsInRoot)
        assertEquals(startBounds, pad.fetchSemanticsNode().boundsInRoot)
        val waveBounds = signal.fetchSemanticsNode().boundsInRoot
        val panel = composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot
        assertEquals(startBounds.width, waveBounds.width, 1f)
        assertTrue(waveBounds.width > panel.width / 2)
        tips.assertDoesNotExist()
        backspace.assertContentDescriptionEquals("Backspace").assertIsDisplayed().performTouchInput { click() }
        enter.assertContentDescriptionEquals("Enter").assertIsDisplayed().performTouchInput { click() }
        composeRule.onNodeWithContentDescription("Show keyboard").assertIsDisplayed()
        assertEquals(
            listOf(RemoteKey.Backspace to true, RemoteKey.Backspace to false, RemoteKey.Enter to true, RemoteKey.Enter to false),
            backend.keyEvents,
        )
        assertEquals(0, backend.remoteInputCallCount)
        assertWaveformFollowsAudio(meter)
        val fit = pad.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        signal.performTouchInput { doubleClick() }
        assertTrue(fit != pad.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertTrue(mic.state.value is MicrophoneState.Live)
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        stop.assertIsDisplayed()
        backspace.assertIsDisplayed()
        enter.assertIsDisplayed().performTouchInput { click() }
        assertEquals(6, backend.keyEvents.size)
        signal.assertIsDisplayed()
        stop.performTouchInput { click() }
        keyPositions()
        signal.assertDoesNotExist()
        composeRule.onNodeWithText("Double-tap to fit").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide view controls").performClick()
        assertEquals(MicrophoneState.Off, mic.state.value)
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithContentDescription("Hide view pad").performScrollTo().performClick()
        pad.assertDoesNotExist()
        val hiddenPadKeys = keyPositions()
        shortcut.assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("microphone-confirm").performClick()
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Live(MicrophoneMeter()) }
        signal.assertIsDisplayed()
        assertEquals(hiddenPadKeys, keyPositions())
        enter.assertIsDisplayed()
        backspace.assertIsDisplayed().performTouchInput { click() }
        assertEquals(8, backend.keyEvents.size)
        assertTrue(mic.state.value is MicrophoneState.Live)
        stop.assertIsDisplayed().performClick()
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(3, mic.starts)
        composeRule.runOnIdle { mic.state.value = MicrophoneState.Failure.PermissionDenied }
        composeRule.onNodeWithText("Open app settings").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        signal.assertDoesNotExist()
        assertEquals(MicrophoneState.Off, mic.state.value)
        assertEquals(3, mic.starts)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    @Test
    fun quickZoomCanBeAdjustedAndResetFromControlsWithoutAMicrophone() {
        val changes = mutableListOf<Int>()
        renderConsole(onQuickZoomPercentChange = { changes += it })
        composeRule.onNodeWithText("Double-tap to zoom").assertDoesNotExist()
        composeRule.onNodeWithTag("microphone-quick-action").assertDoesNotExist()
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithText("Confirm before sharing microphone").assertDoesNotExist()
        composeRule.onNodeWithTag("microphone-shortcuts").assertDoesNotExist()
        val slider = composeRule.onNodeWithTag("quick-zoom-slider").performScrollTo()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(87f) }
        composeRule.onNodeWithText("87%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Reset zoom height to 78%").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(listOf(87, 78), changes) }
        val toggle = composeRule.onNodeWithText("Show pan bar instructions")
        toggle.performScrollTo().assertIsOff().performClick()
        toggle.assertIsOn()
    }

    @Test
    fun scrollPadSensitivityCanBeChangedFromConsoleSettings() {
        val sensitivity = androidx.compose.runtime.mutableFloatStateOf(1f)
        val connectedSession = backend.session.value
        composeRule.setContent {
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = connectedSession,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = {},
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                    onSharedPasteConsumed = {},
                    scrollSensitivity = sensitivity.floatValue,
                    onScrollSensitivityChange = { sensitivity.floatValue = it },
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Scroll sensitivity 1.0×")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Scroll sensitivity").assertIsDisplayed()

        val setProgress = composeRule.onNodeWithTag("scroll-sensitivity-slider")
            .fetchSemanticsNode().config[SemanticsActions.SetProgress]
        var changed = false
        composeRule.runOnIdle { changed = setProgress.action?.invoke(2.5f) == true }
        assertTrue("The sensitivity slider must accept an app setting", changed)
        composeRule.onNodeWithText("Apply").performClick()

        composeRule.runOnIdle { assertEquals(2.5f, sensitivity.floatValue) }
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Scroll sensitivity 2.5×")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun movableViewPadLeavesVideoAndRemoteInputAvailableBelowIt() {
        backend.surfaceFillColor = TEST_VIDEO_COLOR
        composeRule.setContent {
            NanoKvmTheme {
                Box(Modifier.requiredSize(width = 360.dp, height = 500.dp)) {
                    RemoteViewport(
                        input = backend,
                        videoSurface = backend,
                        remoteWidth = 360,
                        remoteHeight = 500,
                        videoSurfaceGeneration = 0,
                        pointerMode = PointerMode.Direct,
                        fitRequest = 0,
                        viewNavigationVisible = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }

        val previewBeforeMove = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val panelBeforeMove = composeRule.onNodeWithTag("view-navigation-panel")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val moveHandle = composeRule.onNodeWithContentDescription("Move pan and zoom pad")
            .assertIsDisplayed()
            .assertHasClickAction()
        val handleBounds = moveHandle.fetchSemanticsNode().boundsInRoot
        val density = composeRule.activity.resources.displayMetrics.density
        assertTrue(handleBounds.width >= 48f * density - 1f)
        assertTrue(handleBounds.height >= 48f * density - 1f)
        assertViewPanelContained(previewBeforeMove, panelBeforeMove)

        val availableTravel = previewBeforeMove.height - panelBeforeMove.height
        assertTrue("The portrait viewport must leave vertical room to move the pad", availableTravel > 0f)
        val matrixBeforeMove = captureTextureTransform()
        val remoteInputBeforeMove = backend.remoteInputCallCount
        val attachCallsBeforeMove = backend.attachSurfaceCalls
        val detachCallsBeforeMove = backend.detachSurfaceCalls
        moveHandle.performTouchInput {
            swipe(
                start = center,
                end = Offset(centerX, centerY - availableTravel * 0.28f),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()

        val previewAfterMove = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val panelAfterMove = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val matrixAfterMove = captureTextureTransform()
        assertEquals(
            "Moving the overlay must not resize the remote preview",
            previewBeforeMove,
            previewAfterMove,
        )
        assertViewPanelContained(previewAfterMove, panelAfterMove)
        assertTrue(
            "Dragging the move handle must raise the view pad",
            panelAfterMove.top < panelBeforeMove.top - 4f,
        )
        assertTrue(
            "Moving the pad upward must expose remote video and input space below it",
            panelAfterMove.bottom < previewAfterMove.bottom - 4f,
        )
        assertTrue(
            "The moved pad should leave remote video visible above it as well",
            panelAfterMove.top > previewAfterMove.top + 4f,
        )
        assertMatrixEquals(
            "Moving the pad must not pan, zoom, or otherwise transform the video",
            matrixBeforeMove,
            matrixAfterMove,
        )
        assertEquals(remoteInputBeforeMove, backend.remoteInputCallCount)
        assertEquals(attachCallsBeforeMove, backend.attachSurfaceCalls)
        assertEquals(detachCallsBeforeMove, backend.detachSurfaceCalls)

        // The fake video exactly matches this viewport's aspect ratio. PixelCopy therefore proves
        // that the same live TextureView remains visible on both sides of the floating overlay.
        val textureLocation = IntArray(2)
        val textureView = composeRule.runOnIdle {
            findTextureView(composeRule.activity.window.decorView).also {
                assertNotNull("The remote viewport must contain a TextureView", it)
                it!!.getLocationInWindow(textureLocation)
            }!!
        }
        val sampleRootX = panelAfterMove.center.x
        val sampleAboveRootY = (previewAfterMove.top + panelAfterMove.top) / 2f
        val sampleBelowRootY = (panelAfterMove.bottom + previewAfterMove.bottom) / 2f
        val sampleWindowX = (
            textureLocation[0] + sampleRootX - previewAfterMove.left
            ).toInt().coerceIn(
                textureLocation[0],
                textureLocation[0] + textureView.width - 1,
            )
        val sampleAboveWindowY = (
            textureLocation[1] + sampleAboveRootY - previewAfterMove.top
            ).toInt().coerceIn(0, composeRule.activity.window.decorView.height - 1)
        val sampleBelowWindowY = (
            textureLocation[1] + sampleBelowRootY - previewAfterMove.top
            ).toInt().coerceIn(0, composeRule.activity.window.decorView.height - 1)
        val window = captureWindow()
        assertColorNear(TEST_VIDEO_COLOR, window.getPixel(sampleWindowX, sampleAboveWindowY))
        assertColorNear(TEST_VIDEO_COLOR, window.getPixel(sampleWindowX, sampleBelowWindowY))

        // A direct click in the revealed area must still reach the remote input layer.
        val inputBounds = composeRule.onNodeWithTag("remote-input-layer")
            .fetchSemanticsNode().boundsInRoot
        val remoteInputBeforeClick = backend.remoteInputCallCount
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput {
            click(
                Offset(
                    x = centerX,
                    y = sampleBelowRootY - inputBounds.top,
                ),
            )
        }
        composeRule.waitUntil(timeoutMillis = 2_000) {
            backend.remoteInputCallCount > remoteInputBeforeClick
        }
    }

    @Test
    fun keyboardTemporarilyBottomDocksMovableViewPadAndRestoresItsPosition() {
        renderConsole()
        composeRule.onNodeWithContentDescription("Move pan and zoom pad")
            .assertIsDisplayed()
            .assertHasClickAction()

        // Save a normal position distinct from both the keyboard-time bottom and its temporary move.
        performViewPadCustomAction("Move view pad up")
        performViewPadCustomAction("Move view pad up")
        val previewBeforeKeyboard = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val panelBeforeKeyboard = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(
            "Two accessibility steps from the bottom should place the pad halfway down",
            0.5f,
            normalizedPanelPosition(previewBeforeKeyboard, panelBeforeKeyboard),
            0.03f,
        )

        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
        waitForBottomDockedViewPanelAndStablePreview(previewBeforeKeyboard.height)
        val previewWithKeyboard = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val bottomDockedPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val keyboardAccessory = composeRule.onNodeWithTag("keyboard-accessory")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(previewWithKeyboard, bottomDockedPanel)
        assertEquals(
            "Opening the keyboard must temporarily snap the pad to the resized preview bottom",
            1f,
            normalizedPanelPosition(previewWithKeyboard, bottomDockedPanel),
            0.02f,
        )
        assertTrue(bottomDockedPanel.bottom <= keyboardAccessory.top + 1f)

        val matrixBeforeImeMove = captureTextureTransform()
        val remoteInputBeforeImeMove = backend.remoteInputCallCount
        performViewPadCustomAction("Move view pad up")
        val temporarilyMovedPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(previewWithKeyboard, temporarilyMovedPanel)
        assertTrue(
            "The move handle must remain usable while the keyboard is open",
            temporarilyMovedPanel.top < bottomDockedPanel.top - 4f,
        )
        assertEquals(
            0.75f,
            normalizedPanelPosition(previewWithKeyboard, temporarilyMovedPanel),
            0.03f,
        )
        assertMatrixEquals(
            "Moving the pad while typing must not transform the remote video",
            matrixBeforeImeMove,
            captureTextureTransform(),
        )
        assertEquals(remoteInputBeforeImeMove, backend.remoteInputCallCount)

        val panelBeforeImePinch = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val matrixBeforeImePinch = captureTextureTransform()
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            pinch(
                start0 = Offset(centerX - 24f, centerY),
                end0 = Offset(centerX - 72f, centerY),
                start1 = Offset(centerX + 24f, centerY),
                end1 = Offset(centerX + 72f, centerY),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        val matrixAfterImePinch = captureTextureTransform()
        assertTrue(
            "Pan and zoom gestures must remain usable while the keyboard is open",
            matrixAfterImePinch[Matrix.MSCALE_X] > matrixBeforeImePinch[Matrix.MSCALE_X] + 0.02f,
        )
        assertEquals(
            "Pan and zoom gestures must not move the floating pad",
            panelBeforeImePinch,
            composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot,
        )
        assertEquals(remoteInputBeforeImeMove, backend.remoteInputCallCount)
        composeRule.runOnIdle {
            assertTrue(
                "Moving and using the pad must retain the native IME editor focus",
                composeRule.activity.currentFocus?.onCheckIsTextEditor() == true,
            )
        }

        composeRule.onNodeWithContentDescription("Hide native keyboard")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val preview = composeRule.onNodeWithTag("remote-preview")
                .fetchSemanticsNode().boundsInRoot
            val panel = composeRule.onNodeWithTag("view-navigation-panel")
                .fetchSemanticsNode().boundsInRoot
            kotlin.math.abs(preview.height - previewBeforeKeyboard.height) <= 2f &&
                kotlin.math.abs(normalizedPanelPosition(preview, panel) - 0.5f) <= 0.03f
        }
        val previewAfterKeyboard = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val restoredPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(previewBeforeKeyboard, previewAfterKeyboard)
        assertEquals(
            "Closing the keyboard must restore the saved normal placement, not the temporary IME placement",
            panelBeforeKeyboard.top,
            restoredPanel.top,
            2f,
        )
        assertEquals(
            0.5f,
            normalizedPanelPosition(previewAfterKeyboard, restoredPanel),
            0.03f,
        )
    }

    @Test
    fun controlSheetShowsDiagnosticsWithoutShrinkingThePictureOrRecreatingVideoTarget() {
        renderConsole()
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }

        // Connected diagnostics are available on demand and never obscure the remote image.
        composeRule.onNodeWithText("Lab NanoKVM").assertDoesNotExist()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.console_message_video_settings_applied),
        ).assertDoesNotExist()
        val previewBeforeSheet = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val actionBounds = composeRule.onNodeWithTag("console-quick-actions")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            actionBounds.left < previewBeforeSheet.right &&
                actionBounds.right <= previewBeforeSheet.right + 1f,
        )

        val density = composeRule.activity.resources.displayMetrics.density
        val minimumTouchTarget = 48f * density
        val keyboardTarget = composeRule.onNodeWithContentDescription("Show keyboard")
            .fetchSemanticsNode().boundsInRoot
        val controlsTarget = composeRule.onNodeWithContentDescription("Open console controls")
            .fetchSemanticsNode().boundsInRoot
        val controlsStatus = composeRule.onNodeWithTag("console-controls-action")
            .assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals(
            "Connected · H.264 direct · 30 fps · 8 ms · Drops 7 · Stalls 2",
            controlsStatus,
        )
        assertTrue(keyboardTarget.width >= minimumTouchTarget - 1f)
        assertTrue(keyboardTarget.height >= minimumTouchTarget - 1f)
        assertTrue(controlsTarget.width >= minimumTouchTarget - 1f)
        assertTrue(controlsTarget.height >= minimumTouchTarget - 1f)

        val attachCallsBeforeSheet = backend.attachSurfaceCalls
        val detachCallsBeforeSheet = backend.detachSurfaceCalls
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("console-status-summary").assertIsDisplayed()
        composeRule.onNodeWithTag("console-connection-status-label")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Connected", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Lab NanoKVM").assertIsDisplayed()
        composeRule.onNodeWithText("H.264 direct", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Drops 7", substring = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Show session details").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Drops 7", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Stalls 2", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.console_message_video_settings_applied),
        ).assertIsDisplayed()
        val previewWithSheet = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val fittedHeight = previewBeforeSheet.width * 9f / 16f
        if (fittedHeight <= previewBeforeSheet.height * 0.5f) {
            // On tall screens, controls can use the letterbox below a full-width picture.
            assertEquals(previewBeforeSheet.width, previewWithSheet.width, 1f)
            assertEquals(fittedHeight, previewWithSheet.height, 1f)
            assertEquals(previewBeforeSheet.top, previewWithSheet.top, 1f)
        } else {
            assertEquals(previewBeforeSheet, previewWithSheet)
        }
        assertEquals(
            "Opening console chrome must not recreate the video Surface",
            attachCallsBeforeSheet,
            backend.attachSurfaceCalls,
        )
        assertEquals(
            "Opening console chrome must not detach the video Surface",
            detachCallsBeforeSheet,
            backend.detachSurfaceCalls,
        )

        composeRule.onNodeWithContentDescription("Close controls")
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertDoesNotExist()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.console_message_video_settings_applied),
        ).assertDoesNotExist()
        assertEquals(previewBeforeSheet, composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot)
        assertEquals(attachCallsBeforeSheet, backend.attachSurfaceCalls)
        assertEquals(detachCallsBeforeSheet, backend.detachSurfaceCalls)
    }

    @Test
    fun moreActionsDiscoversVirtualMediaAndWakeOnLanState() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("phase3-virtual-media-action")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("phase3-virtual-media-dialog").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(true, backend.phase3SurfaceIsVisible) }
        composeRule.onNodeWithText("USB HID mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("HID only").performScrollTo().performClick()
        composeRule.onNodeWithText("Authenticated session: 7").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(Phase3HidModeSelection.HidOnly), backend.phase3HidModeChanges)
        }
        composeRule.onNodeWithTag("phase3-network-toggle")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Authenticated session: 7").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        composeRule.runOnIdle { assertEquals(listOf(false), backend.phase3NetworkChanges) }
        composeRule.onNodeWithText("Virtual media device (reported state)")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("phase3-virtual-media-list")
            .performScrollToNode(hasText("installer.iso"))
        composeRule.onNodeWithText("installer.iso").assertIsDisplayed()
        composeRule.onNodeWithText("Currently mounted").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.runOnIdle { assertEquals(false, backend.phase3SurfaceIsVisible) }

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("phase3-wol-action")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("phase3-wol-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Test server").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("00:11:22:33:44:55").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun phase3NoticesStayWithTheirOwningDialog() {
        val virtualMediaNoticeText = composeRule.activity.getString(
            R.string.feature_notice_phase3_guidance_refresh_select,
        )
        val wakeOnLanNoticeText = composeRule.activity.getString(
            R.string.feature_notice_phase3_guidance_mac,
        )
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("phase3-virtual-media-action").performClick()
        composeRule.onNodeWithText(virtualMediaNoticeText).assertIsDisplayed()
        composeRule.onNodeWithText(wakeOnLanNoticeText).assertDoesNotExist()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("phase3-wol-action").performClick()
        composeRule.onNodeWithText(wakeOnLanNoticeText).assertIsDisplayed()
        composeRule.onNodeWithText(virtualMediaNoticeText).assertDoesNotExist()
    }

    @Test
    fun moreActionsOpensTheReadOnlyDeviceAndCapabilitySheet() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("device-info-action").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("device-info-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("2.4.3").assertIsDisplayed()
        composeRule.onNodeWithText("NanoKVM-Full").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("192.0.2.250").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Redacted diagnostics").performClick()
        composeRule.onNodeWithText("Dropped before first frame", substring = true).assertExists()
        composeRule.onNodeWithText("192.0.2.250", substring = true).assertDoesNotExist()
    }

    @Test
    fun selectedConsoleOverlaySurvivesStateRestoration() {
        val connectedSession = backend.session.value
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = connectedSession,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = { backend.disconnectCalls++ },
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                    onSharedPasteConsumed = {},
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("device-info-action").performClick()
        composeRule.onNodeWithTag("device-info-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Console actions").assertDoesNotExist()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithTag("device-info-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Console actions").assertDoesNotExist()
    }

    @Test
    fun immersiveModeIsExplicitAndBackRestoresTheNormalConsole() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("immersive-mode-action")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Exit full screen").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Enter full screen").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun physicalEscapeRestoresNormalConsoleFromImmersiveMode() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("immersive-mode-action")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(
                composeRule.activity.dispatchKeyEvent(
                    KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE),
                ),
            )
            assertTrue(
                composeRule.activity.dispatchKeyEvent(
                    KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE),
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Enter full screen").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backClosesExpandedViewControlsBeforeRequestingDisconnect() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithContentDescription("Hide view controls").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()

        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Show view controls").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions-icons").assertIsDisplayed()
        composeRule.onNodeWithText("Disconnect from Lab NanoKVM?").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, backend.disconnectCalls) }
    }

    @Test
    fun bareConsoleBackRequiresTargetAwareDisconnectConfirmation() {
        renderConsole()

        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithText("Disconnect from Lab NanoKVM?").assertIsDisplayed()
        composeRule.onNodeWithText("Target: ${profile.authority}", substring = true)
            .assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, backend.disconnectCalls) }

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertEquals(0, backend.disconnectCalls) }

        composeRule.runOnIdle {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("disconnect-confirmation-action").performClick()
        composeRule.runOnIdle { assertEquals(1, backend.disconnectCalls) }
    }

    @Test
    fun moreActionsDiscoversPicoClawButConsentIsTheFirstProtocolEntry() {
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("picoclaw-action")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("picoclaw-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("picoclaw-risk-warning").assertIsDisplayed()
        composeRule.onNodeWithText("scheduled cron", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("MCP", substring = true).assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(backend.picoClawSurfaceIsVisible)
            assertEquals(0, backend.picoClawEntryCalls)
        }

        composeRule.onNodeWithTag("picoclaw-consent-enter").performClick()
        composeRule.runOnIdle { assertEquals(1, backend.picoClawEntryCalls) }
    }

    @Test
    fun unsupportedPicoClawIsExplicitAndNeverOffersConsentEntry() {
        backend.mutablePicoClawState.value = PicoClawUiState(
            support = PicoClawSupport.Unsupported,
        )
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("More actions")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("picoclaw-action").performScrollTo().performClick()

        composeRule.onNodeWithText("requires NanoKVM application 2.4.0", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("picoclaw-consent-enter").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, backend.picoClawEntryCalls) }
    }

    @Test
    fun activePicoClawLockRemainsGloballyDiscoverableOutsideControls() {
        backend.mutablePicoClawState.value = PicoClawUiState(
            support = PicoClawSupport.Supported,
            entered = true,
            manualInput = PicoClawManualInputUiState.Held,
        )
        renderConsole()

        composeRule.onNodeWithTag("picoclaw-global-hid-lock").assertIsDisplayed()
        composeRule.onNodeWithText("PicoClaw controls keyboard and mouse").assertIsDisplayed()
    }

    @Test
    fun lightThemeReconnectAndRetryStatesUseConsoleForegrounds() {
        val sessionState = MutableStateFlow(
            backend.session.value.copy(
                connection = ConnectionState.Reconnecting,
                status = null,
            ),
        )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val session by sessionState.collectAsState()
            NanoKvmTheme(themeMode = ThemeMode.LIGHT, useDynamicColor = false) {
                ConsoleScreen(
                    profile = profile,
                    session = session,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = { backend.disconnectCalls++ },
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                    onSharedPasteConsumed = {},
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(96)
        composeRule.onNodeWithTag("console-transient-status").assertIsDisplayed()
        val pulse = composeRule.onNodeWithTag("reconnect-pulse")
        val disconnect = composeRule.onNodeWithTag("transient-disconnect-action")
        val originalDisconnectBounds = disconnect.fetchSemanticsNode().boundsInRoot
        val firstFrame = pulse.captureToImage().asAndroidBitmap()
        composeRule.mainClock.advanceTimeBy(400)
        val nextFrame = pulse.captureToImage().asAndroidBitmap()
        assertFalse("The signal should travel between endpoints", firstFrame.sameAs(nextFrame))
        assertEquals(originalDisconnectBounds, disconnect.fetchSemanticsNode().boundsInRoot)
        composeRule.mainClock.autoAdvance = true

        assertTextColor("Reconnecting", DarkConsoleColorScheme.onSurface)
        assertTextColor("Stop reconnecting", DarkConsoleColorScheme.onSurface)
        assertTextColor("Disconnect", DarkConsoleColorScheme.onSurface)
        composeRule.onNodeWithText("Attempt", substring = true).assertDoesNotExist()
        assertTextColor(
            "Target: ${profile.name} (${profile.authority})",
            DarkConsoleColorScheme.onSurfaceMuted,
        )
        composeRule.runOnIdle {
            sessionState.value = sessionState.value.copy(
                connection = ConnectionState.Failed,
                status = null,
            )
        }
        pulse.assertDoesNotExist()
        assertTextColor("Connection failed", DarkConsoleColorScheme.onSurface)
        assertTextColor("Retry", DarkConsoleColorScheme.onActive)
        assertTextColor("Disconnect", DarkConsoleColorScheme.onSurface)

        composeRule.runOnIdle {
            sessionState.value = sessionState.value.copy(connection = ConnectionState.Disconnected)
        }
        assertTextColor("Disconnected", DarkConsoleColorScheme.onSurface)
        assertTextColor("Retry", DarkConsoleColorScheme.onActive)
    }

    @Test
    fun clipboardTransferRingKeepsTheAccessibleStopAction() {
        val session = backend.session as MutableStateFlow<BackendSession>
        session.value = session.value.copy(
            pasteProgress = RemotePasteProgress(operationToken = 1, sentKeystrokes = 4, totalKeystrokes = 10),
        )
        renderConsole()

        composeRule.onNodeWithTag("clipboard-send-progress", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("console-clipboard-action")
            .assertContentDescriptionEquals("Cancel clipboard typing · 4 of 10")
            .performClick()
        composeRule.runOnIdle { assertEquals(1, backend.cancelPasteCalls) }
    }

    @Test
    fun lightThemeDefaultConsoleControlsMeetContrastOnDarkSurfaces() {
        renderConsole(themeMode = ThemeMode.LIGHT, useDynamicColor = false)

        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        assertTextContrast("Fit", DarkConsoleColorScheme.controlSurfaceElevated)
        assertTextContrast("1:1", DarkConsoleColorScheme.controlSurfaceElevated)
        composeRule.onNodeWithContentDescription("Hide view controls").performClick()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithTag("console-pointer-mode-controls").performScrollTo()
        assertTextContrast("Direct pointer", DarkConsoleColorScheme.active)
        assertTextContrast("Trackpad pointer", DarkConsoleColorScheme.controlSurface)
        assertTextContrast("Capture input", DarkConsoleColorScheme.controlSurface)
    }

    @Test
    fun failedSessionsHideInputAndRetainReadableDisabledControls() {
        val failedSession = backend.session.value.copy(connection = ConnectionState.Failed)
        composeRule.setContent {
            NanoKvmTheme(themeMode = ThemeMode.LIGHT, useDynamicColor = false) {
                Box(Modifier.requiredSize(width = 600.dp, height = 700.dp)) {
                    ConsoleScreen(
                        profile = profile,
                        session = failedSession,
                        input = backend,
                        videoSurface = backend,
                        features = backend.features,
                        onDisconnect = { backend.disconnectCalls++ },
                        sessionDraftOwner = sessionDraftOwner,
                        clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                        onSharedPasteConsumed = {},
                        onScrollSensitivityChange = {},
                        onMjpegFrameDetectionEnabledChange = {},
                        onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()
        composeRule.onNodeWithTag("remote-input-layer").assertDoesNotExist()
        composeRule.onNodeWithTag("view-navigation-panel").assertDoesNotExist()
        composeRule.onNodeWithTag("retry-connection-action").assertIsDisplayed()

        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithContentDescription("Show keyboard").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Type phone clipboard").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("console-pointer-mode-controls").performScrollTo()
        composeRule.onNodeWithContentDescription("Capture input").assertIsNotEnabled()
        assertTextColor("Capture input", DarkConsoleColorScheme.onSurfaceMuted)
        assertTextContrast("Capture input", DarkConsoleColorScheme.controlSurface)
        composeRule.onNodeWithContentDescription("Power controls")
            .performScrollTo()
            .assertIsNotEnabled()
        assertTextColor("Power controls", DarkConsoleColorScheme.onSurfaceMuted)
        assertTextContrast("Power controls", DarkConsoleColorScheme.controlSurfaceElevated)
    }

    @Test
    fun controlSheetExposesAccessibleOneShotAuxiliaryMouseButtons() {
        renderConsole(
            themeMode = ThemeMode.LIGHT,
            useDynamicColor = false,
            virtualWindow = DpSize(680.dp, 600.dp),
        )
        val previewBeforeControls = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithContentDescription("Middle mouse click").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mouse Back").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mouse Forward").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("console-mouse-controls")
            .performScrollTo()
        val middleButtonTextLayouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Middle mouse click", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                action(middleButtonTextLayouts)
            }
        assertEquals(
            "Mouse action labels must use the fixed dark-console foreground in a light app theme",
            DarkConsoleColorScheme.onSurface.toArgb(),
            middleButtonTextLayouts.single().layoutInput.style.color.toArgb(),
        )
        listOf("Middle mouse click", "Mouse Back", "Mouse Forward").forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .performScrollTo()
                .assertHasClickAction()
                .performClick()
        }

        composeRule.runOnIdle {
            assertEquals(
                listOf(
                    MouseButton.Middle to true,
                    MouseButton.Middle to false,
                    MouseButton.Back to true,
                    MouseButton.Back to false,
                    MouseButton.Forward to true,
                    MouseButton.Forward to false,
                ),
                backend.mouseButtonEvents,
            )
        }
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        assertEquals(
            "Auxiliary mouse controls must remain temporary chrome over the full preview",
            previewBeforeControls,
            composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot,
        )
    }

    @Test
    fun compactLandscapeEmbeddedActionsAndControlSheetRemainUsable() {
        renderConsole(compactLandscape = true)

        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
        val preview = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        val panelAtBottom = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(preview, panelAtBottom)
        performViewPadCustomAction("Move view pad up")
        val raisedPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(preview, raisedPanel)
        assertTrue(
            "The view pad must move upward and expose space below even in compact landscape",
            raisedPanel.top < panelAtBottom.top - 2f && raisedPanel.bottom < preview.bottom - 2f,
        )
        performViewPadCustomAction("Move view pad down")
        val returnedPanel = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        assertViewPanelContained(preview, returnedPanel)
        assertViewNavigationContentSpansPreview(preview)
        assertEquals(panelAtBottom.top, returnedPanel.top, 2f)
        val actions = composeRule.onNodeWithTag("console-quick-actions")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Compact shortcuts must remain inside the preview",
            actions.left >= preview.left - 1f &&
                actions.top >= preview.top - 1f &&
                actions.right <= preview.right + 1f &&
                actions.bottom <= preview.bottom + 1f,
        )
        assertRectsDoNotOverlap(
            returnedPanel,
            actions,
            "Compact shortcuts must not obscure the full-width navigation strip",
        )

        composeRule.onNodeWithContentDescription("Show keyboard")
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithContentDescription("Open console controls")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("console-control-scrim")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertContentDescriptionEquals("Close controls")
        composeRule.onNodeWithTag("console-pointer-mode-controls").performScrollTo()
        composeRule.onNodeWithContentDescription("Direct pointer")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithContentDescription("Trackpad pointer")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide view pad")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("view-navigation-pad").assertDoesNotExist()
        composeRule.onNodeWithTag("console-quick-actions").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open console controls")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithContentDescription("Dock view pad")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("view-navigation-pad").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithContentDescription("Fit remote view")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
    }

    @Test
    fun panBarZoomMatchesWithAndWithoutTheAndroidKeyboard() = assertPanBarZoomWhileTyping {
        composeRule.onNodeWithContentDescription("Show keyboard").performClick()
    }

    @Test
    fun panBarZoomMatchesAfterOpeningTheKeyboardFromControls() = assertPanBarZoomWhileTyping {
        composeRule.onNodeWithTag("console-controls-action").performClick()
        composeRule.onNodeWithContentDescription("Show keyboard").performScrollTo().performClick()
    }

    private fun assertPanBarZoomWhileTyping(showKeyboard: () -> Unit) {
        // Very short windows intentionally hide the pan bar while typing.
        val config = composeRule.activity.resources.configuration
        val window = if (config.screenHeightDp < 600) DpSize(1280.dp, 960.dp) else null
        renderConsole(virtualWindow = window)
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }
        val preview = composeRule.onNodeWithTag("remote-preview")
        val bar = composeRule.onNodeWithTag("view-navigation-pad")
        fun doubleTap() = bar.performTouchInput {
            advanceEventTime(500)
            doubleClick()
        }
        // The texture matrix scales the resized preview, so compare rendered pixels.
        fun videoHeight() = preview.fetchSemanticsNode().size.height * captureTextureTransform()[Matrix.MSCALE_Y]

        val fullHeight = preview.fetchSemanticsNode().boundsInRoot.height
        val fitted = videoHeight()
        doubleTap()
        val zoomed = videoHeight()
        assertTrue(zoomed > fitted)
        doubleTap()
        assertEquals(fitted, videoHeight(), 1f)

        showKeyboard()
        waitForBottomDockedViewPanelAndStablePreview(fullHeight)
        val inputCount = backend.remoteInputCallCount
        doubleTap()
        assertEquals("The same remote pixels must have the same size while typing", zoomed, videoHeight(), 1f)
        doubleTap()
        val availableHeight = preview.fetchSemanticsNode().size.height.toFloat()
        assertEquals(minOf(fitted, availableHeight), videoHeight(), 1f)
        doubleTap()
        assertEquals(zoomed, videoHeight(), 1f)
        assertEquals(inputCount, backend.remoteInputCallCount)
        composeRule.onNodeWithContentDescription("Hide native keyboard").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            kotlin.math.abs(preview.fetchSemanticsNode().boundsInRoot.height - fullHeight) <= 1f
        }
        assertEquals(zoomed, videoHeight(), 1f)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    @Test
    fun quickZoomMovesTheAttachedTextureAndFitsAgainWithoutSendingInput() {
        val percent = mutableIntStateOf(78)
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = backend,
                    videoSurface = backend,
                    remoteWidth = 1280,
                    remoteHeight = 800,
                    videoSurfaceGeneration = 0,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    viewNavigationVisible = true,
                    quickZoomPercent = percent.intValue,
                    modifier = Modifier.requiredSize(360.dp, 720.dp),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }
        val bar = composeRule.onNodeWithTag("view-navigation-pad")
        val fit = captureTextureTransform()
        val inputCount = backend.remoteInputCallCount
        bar.performTouchInput { doubleClick() }
        val zoom = captureTextureTransform()
        assertEquals(0.78f, zoom[Matrix.MSCALE_Y], 0.002f)
        assertTrue(zoom[Matrix.MSCALE_X] > fit[Matrix.MSCALE_X])
        composeRule.runOnIdle { percent.intValue = 100 }
        val fullHeight = captureTextureTransform()
        assertEquals(1f, fullHeight[Matrix.MSCALE_Y], 0.002f)
        assertEquals(0f, fullHeight[Matrix.MTRANS_Y], 1f)
        bar.performTouchInput { advanceEventTime(500); doubleClick() }
        assertMatrixEquals("Double-tapping again must restore fit", fit, captureTextureTransform())
        assertEquals(inputCount, backend.remoteInputCallCount)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    @Test
    fun viewNavigationPadPinchAndDragChangeTheVideoTransformWithoutRemoteInput() {
        val remoteWidth = mutableIntStateOf(1920)
        val remoteHeight = mutableIntStateOf(1080)
        val fitRequest = mutableIntStateOf(0)
        composeRule.setContent {
            NanoKvmTheme {
                Box(Modifier.requiredSize(width = 360.dp, height = 500.dp)) {
                    RemoteViewport(
                        input = backend,
                        videoSurface = backend,
                        remoteWidth = remoteWidth.intValue,
                        remoteHeight = remoteHeight.intValue,
                        videoSurfaceGeneration = 0,
                        pointerMode = PointerMode.Direct,
                        fitRequest = fitRequest.intValue,
                        viewNavigationVisible = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }

        val remoteInputCallsBeforeGestures = backend.remoteInputCallCount
        val panelBeforeGestures = composeRule.onNodeWithTag("view-navigation-panel")
            .fetchSemanticsNode().boundsInRoot
        val beforePinch = captureTextureTransform()
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            pinch(
                start0 = Offset(centerX - 24f, centerY),
                end0 = Offset(centerX - 104f, centerY),
                start1 = Offset(centerX + 24f, centerY),
                end1 = Offset(centerX + 104f, centerY),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        val afterPinch = captureTextureTransform()
        assertTrue(
            "Pinching the view pad must increase the video transform scale",
            afterPinch[Matrix.MSCALE_X] > beforePinch[Matrix.MSCALE_X] + 0.05f &&
                afterPinch[Matrix.MSCALE_Y] > beforePinch[Matrix.MSCALE_Y] + 0.05f,
        )
        assertEquals(
            "Pinching the view must not reposition its movable control panel",
            panelBeforeGestures,
            composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot,
        )

        // Replacing the dimensions resets the active transform. The pad gesture callback must
        // continue mutating that active state rather than a state captured by an earlier layout.
        composeRule.runOnIdle {
            remoteWidth.intValue = 1366
            remoteHeight.intValue = 768
            fitRequest.intValue++
        }
        composeRule.waitForIdle()
        val afterDimensionChange = captureTextureTransform()
        assertTrue(
            "Changing dimensions and fitting must reset the first pinch",
            afterDimensionChange[Matrix.MSCALE_X] < afterPinch[Matrix.MSCALE_X] - 0.05f &&
                afterDimensionChange[Matrix.MSCALE_Y] < afterPinch[Matrix.MSCALE_Y] - 0.05f,
        )

        // Separation grows only 1.4x over two seconds. Its individual injected deltas are below
        // the former 0.8% per-event cutoff, so they must accumulate into a visible final zoom.
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            pinch(
                start0 = Offset(centerX - 80f, centerY),
                end0 = Offset(centerX - 112f, centerY),
                start1 = Offset(centerX + 80f, centerY),
                end1 = Offset(centerX + 112f, centerY),
                durationMillis = 2_000,
            )
        }
        composeRule.waitForIdle()
        val afterSlowPinch = captureTextureTransform()
        assertTrue(
            "A slow pinch must accumulate into a video transform scale change after dimensions " +
                "change (before=${afterDimensionChange[Matrix.MSCALE_X]}x" +
                "${afterDimensionChange[Matrix.MSCALE_Y]}, " +
                "after=${afterSlowPinch[Matrix.MSCALE_X]}x${afterSlowPinch[Matrix.MSCALE_Y]})",
            afterSlowPinch[Matrix.MSCALE_X] > afterDimensionChange[Matrix.MSCALE_X] + 0.02f &&
                afterSlowPinch[Matrix.MSCALE_Y] > afterDimensionChange[Matrix.MSCALE_Y] + 0.02f,
        )

        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            swipe(
                start = Offset(width * 0.30f, centerY),
                end = Offset(width * 0.65f, centerY),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        val afterDrag = captureTextureTransform()
        assertEquals(afterSlowPinch[Matrix.MSCALE_X], afterDrag[Matrix.MSCALE_X], 0.01f)
        assertEquals(afterSlowPinch[Matrix.MSCALE_Y], afterDrag[Matrix.MSCALE_Y], 0.01f)
        assertTrue(
            "Dragging the view pad must translate the zoomed video",
            kotlin.math.abs(afterDrag[Matrix.MTRANS_X] - afterSlowPinch[Matrix.MTRANS_X]) > 4f ||
                kotlin.math.abs(afterDrag[Matrix.MTRANS_Y] - afterSlowPinch[Matrix.MTRANS_Y]) > 4f,
        )
        assertEquals(
            "Panning the remote view must not drag the navigation panel itself",
            panelBeforeGestures,
            composeRule.onNodeWithTag("view-navigation-panel").fetchSemanticsNode().boundsInRoot,
        )

        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithContentDescription("Zoom in").performClick()
        composeRule.waitForIdle()
        val afterButtonZoom = captureTextureTransform()
        assertTrue(
            "View-control callbacks must target the replacement transform after dimensions change",
            afterButtonZoom[Matrix.MSCALE_X] > afterDrag[Matrix.MSCALE_X] + 0.02f &&
                afterButtonZoom[Matrix.MSCALE_Y] > afterDrag[Matrix.MSCALE_Y] + 0.02f,
        )
        assertEquals(
            "View navigation gestures must not send mouse or wheel input to the remote computer",
            remoteInputCallsBeforeGestures,
            backend.remoteInputCallCount,
        )
    }

    @Test
    fun handledFitDoesNotReplayAndEraseLaterViewportTransformAfterStateRestoration() {
        val connectedSession = backend.session.value
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = connectedSession,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = { backend.disconnectCalls++ },
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                    onSharedPasteConsumed = {},
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }

        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithContentDescription("Fit remote view").performClick()
        composeRule.waitForIdle()
        val fittedTransform = captureTextureTransform()

        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            pinch(
                start0 = Offset(centerX - 24f, centerY),
                end0 = Offset(centerX - 104f, centerY),
                start1 = Offset(centerX + 24f, centerY),
                end1 = Offset(centerX + 104f, centerY),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("view-navigation-pad").performTouchInput {
            swipe(
                start = Offset(width * 0.30f, height * 0.70f),
                end = Offset(width * 0.65f, height * 0.35f),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        val transformedBeforeRestore = captureTextureTransform()
        assertTrue(
            "The test must establish a zoomed viewport after the handled Fit request",
            transformedBeforeRestore[Matrix.MSCALE_X] > fittedTransform[Matrix.MSCALE_X] + 0.05f &&
                transformedBeforeRestore[Matrix.MSCALE_Y] > fittedTransform[Matrix.MSCALE_Y] + 0.05f,
        )
        assertTrue(
            "The test must establish a panned viewport after the handled Fit request",
            kotlin.math.abs(
                transformedBeforeRestore[Matrix.MTRANS_X] - fittedTransform[Matrix.MTRANS_X],
            ) > 4f || kotlin.math.abs(
                transformedBeforeRestore[Matrix.MTRANS_Y] - fittedTransform[Matrix.MTRANS_Y],
            ) > 4f,
        )

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        assertMatrixEquals(
            message = "Recreation must not replay the already-handled Fit request",
            expected = transformedBeforeRestore,
            actual = captureTextureTransform(),
            tolerance = 0.02f,
        )
    }

    @Test
    fun changingSurfaceGenerationRecreatesTheVideoTarget() {
        val generation = mutableLongStateOf(0L)
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = backend,
                    videoSurface = backend,
                    remoteWidth = 1920,
                    remoteHeight = 1080,
                    videoSurfaceGeneration = generation.longValue,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls >= 1 }
        val originalAttachCount = backend.attachSurfaceCalls

        composeRule.runOnIdle { generation.longValue++ }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            backend.attachSurfaceCalls > originalAttachCount && backend.detachSurfaceCalls >= 1
        }
    }

    @Test
    fun changingReportedVideoSizeKeepsTheFirstSurfaceVisible() {
        val remoteWidth = mutableIntStateOf(1920)
        val remoteHeight = mutableIntStateOf(1080)
        backend.surfaceFillColor = TEST_VIDEO_COLOR
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = backend,
                    videoSurface = backend,
                    remoteWidth = remoteWidth.intValue,
                    remoteHeight = remoteHeight.intValue,
                    videoSurfaceGeneration = 0,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }

        // The decoder commonly replaces the guessed 1080p dimensions after its first SPS.
        composeRule.runOnIdle {
            remoteWidth.intValue = 1366
            remoteHeight.intValue = 768
        }
        composeRule.waitForIdle()

        val textureView = composeRule.runOnIdle {
            findTextureView(composeRule.activity.window.decorView)
        }
        assertNotNull("The console must keep its TextureView after a size report", textureView)
        val location = IntArray(2)
        composeRule.runOnIdle { textureView!!.getLocationInWindow(location) }
        val window = captureWindow()
        val sampleY = (location[1] + textureView!!.height / 2).coerceIn(0, window.height - 1)
        val sampleLeft = (location[0] + textureView.width / 4).coerceIn(0, window.width - 1)
        val sampleRight = (location[0] + textureView.width * 3 / 4).coerceIn(0, window.width - 1)
        assertColorNear(TEST_VIDEO_COLOR, window.getPixel(sampleLeft, sampleY))
        assertColorNear(TEST_VIDEO_COLOR, window.getPixel(sampleRight, sampleY))
        assertEquals("A resolution report must not recreate the video Surface", 1, backend.attachSurfaceCalls)
    }

    @Test
    fun fitAndImmersiveActionsAreVisibleImmediatelyAndVideoCancelDoesNotApply() {
        renderConsole()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Fit view").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Enter full screen").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Exit full screen").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Video settings").performScrollTo().performClick()
        composeRule.onNodeWithText("1080p").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("60 fps").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("1080p").assertIsSelected()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertNull(backend.lastVideoSettings) }
    }

    @Test
    fun videoSettingsReflectCurrentSessionAndApplyTypedTransport() {
        renderConsole()

        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.console_message_video_settings_applied),
        ).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Video settings")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("MJPEG").assertIsSelected()
        composeRule.onNodeWithText("WebRTC").assertIsDisplayed()
        composeRule.onNodeWithText("600p").assertIsSelected()
        composeRule.onNodeWithText("24 fps").assertIsSelected()
        composeRule.onNodeWithText("WebRTC").performClick()
        composeRule.onNodeWithText("720p").performClick()
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.onNodeWithTag("remote-preview").assertExists()

        composeRule.runOnIdle {
            assertEquals(
                VideoSettings(
                    transportPreference = VideoTransportPreference.WEBRTC,
                    resolutionHeight = 720,
                    framesPerSecond = 24,
                    bitrateKbps = 2_000,
                    jpegQuality = 60,
                ),
                backend.lastVideoSettings,
            )
        }
    }

    @Test
    fun playingFallbackKeepsReasonInVideoSettingsWithoutWarning() {
        val fallback = ConsoleMessage.VideoFallback(
            VideoTransportDescriptor.DirectH264,
            VideoTransportDescriptor.Mjpeg,
            NanoKvmVideoFailureReason.FirstFrameTimeout,
        )
        val session = backend.session as MutableStateFlow<BackendSession>
        session.value = session.value.copy(
            connection = ConnectionState.Connected,
            streamLabel = VideoStreamDescriptor.MjpegFallback,
            lastVideoFallback = fallback,
        )
        renderConsole()

        composeRule.onNodeWithTag("console-degraded-status").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Video settings").performScrollTo().performClick()

        composeRule.onNodeWithTag("video-applied-transport").assertIsDisplayed()
        composeRule.onNodeWithTag("video-fallback-detail")
            .assertTextContains("Timed out waiting for the first frame.", substring = true)
    }

    @Test
    fun frameDetectionPreferenceIsStagedUntilApplyAndDispatchedOnce() {
        val frameDetectionChanges = mutableListOf<Boolean>()
        renderConsole(
            mjpegFrameDetectionEnabled = false,
            onMjpegFrameDetectionEnabledChange = frameDetectionChanges::add,
        )

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Video settings")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("mjpegFrameDetectionToggle")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeRule.runOnIdle { assertEquals(emptyList<Boolean>(), frameDetectionChanges) }

        composeRule.onNodeWithText("Apply").performClick()

        composeRule.runOnIdle {
            assertEquals(listOf(true), frameDetectionChanges)
            assertNull(backend.lastVideoSettings)
        }
    }

    @Test
    fun openingControlsReleasesRemoteKeysAndReturnsHardwareFocusOnClose() {
        renderConsole()
        fun dispatch(action: Int, key: Int) {
            composeRule.runOnIdle { composeRule.activity.dispatchKeyEvent(KeyEvent(action, key)) }
        }

        dispatch(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        assertEquals(listOf(RemoteKey.A to true), backend.keyEvents)

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        assertEquals(listOf(RemoteKey.A to true, RemoteKey.A to false), backend.keyEvents)
        dispatch(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A)
        dispatch(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_B)
        dispatch(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_B)
        assertEquals(2, backend.keyEvents.size)

        composeRule.onNodeWithContentDescription("Close controls").performScrollTo().performClick()
        dispatch(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_C)
        dispatch(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_C)
        assertEquals(listOf(RemoteKey.C to true, RemoteKey.C to false), backend.keyEvents.takeLast(2))
    }

    @OptIn(ExperimentalMaterial3AdaptiveApi::class)
    @Test
    fun tallDockAndTabletopKeepControlsBelowVideoWithOneSurface() {
        val tabletop = mutableStateOf(false)
        composeRule.setContent {
            NanoKvmTheme {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowSize(DpSize(680.dp, 800.dp)),
                ) {
                    val adaptiveInfo = currentWindowAdaptiveInfo()
                    val hingeTop = with(LocalDensity.current) { 375.dp.toPx() }
                    val hingeBottom = with(LocalDensity.current) { 397.dp.toPx() }
                    val hingeRight = with(LocalDensity.current) { 680.dp.toPx() }
                    val posture = if (tabletop.value) {
                        Posture(
                            isTabletop = true,
                            hingeList = listOf(
                                HingeInfo(
                                    bounds = Rect(0f, hingeTop, hingeRight, hingeBottom),
                                    isFlat = false,
                                    isVertical = false,
                                    isSeparating = true,
                                    isOccluding = true,
                                ),
                            ),
                        )
                    } else {
                        Posture()
                    }
                    ConsoleScreen(
                        profile = profile,
                        session = backend.session.collectAsState().value,
                        input = backend,
                        videoSurface = backend,
                        features = backend.features,
                        onDisconnect = {},
                        sessionDraftOwner = sessionDraftOwner,
                        clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                        onSharedPasteConsumed = {},
                        onScrollSensitivityChange = {},
                        onMjpegFrameDetectionEnabledChange = {},
                        windowAdaptiveInfo = WindowAdaptiveInfo(adaptiveInfo.windowSizeClass, posture),
                        onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        val preview = composeRule.onNodeWithTag("remote-preview")
        val controls = composeRule.onNodeWithTag("console-control-sheet")
        val pictureBottom = preview.fetchSemanticsNode().boundsInRoot.bottom
        val dockTop = controls.fetchSemanticsNode().boundsInRoot.top
        assertTrue("Video bottom $pictureBottom overlaps controls at $dockTop", pictureBottom <= dockTop)
        composeRule.onNodeWithTag("view-navigation-panel").assertDoesNotExist()

        composeRule.runOnIdle { tabletop.value = true }
        composeRule.onNodeWithTag("console-controls-tabletop").assertIsDisplayed()
        assertTrue(
            preview.fetchSemanticsNode().boundsInRoot.bottom <
                controls.fetchSemanticsNode().boundsInRoot.top,
        )
        assertEquals(1, backend.attachSurfaceCalls)
        assertEquals(0, backend.detachSurfaceCalls)
        composeRule.onNodeWithContentDescription("Close controls").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Open console controls").assertIsDisplayed()
        composeRule.onNodeWithTag("console-key-tab").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("console-key-backspace").assertIsDisplayed()
        composeRule.onNodeWithTag("console-key-enter").assertIsDisplayed()
        assertEquals(listOf(RemoteKey.Tab to true, RemoteKey.Tab to false), backend.keyEvents)
        assertEquals(1, backend.attachSurfaceCalls)
    }

    @Test
    fun compactFittedVideoIsClearWhileControlsAreOpen() {
        renderConsole(virtualWindow = DpSize(417.dp, 800.dp))
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("view-navigation-panel").assertDoesNotExist()
        val preview = composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot
        assertEquals(9f / 16f, preview.height / preview.width, 0.01f)
        assertEquals(1, backend.attachSurfaceCalls)
        assertEquals(0, backend.detachSurfaceCalls)
        composeRule.onNodeWithContentDescription("Close controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("view-navigation-panel").assertIsDisplayed()
    }

    @Test
    fun openingAndClosingAdaptiveControlsKeepsTheVideoSurfaceAttached() {
        renderConsole()
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }
        val originalAttachCount = backend.attachSurfaceCalls
        val originalDetachCount = backend.detachSurfaceCalls

        composeRule.onNodeWithContentDescription("Open console controls")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        composeRule.waitForIdle()
        assertEquals(originalAttachCount, backend.attachSurfaceCalls)
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)

        composeRule.onNodeWithContentDescription("Close controls")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertDoesNotExist()
        composeRule.waitForIdle()
        assertEquals(
            "Changing console chrome must not recreate the video Surface",
            originalAttachCount,
            backend.attachSurfaceCalls,
        )
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)
    }

    @Test
    fun resizingAcrossExpandedBreakpointMovesConsoleWithoutReattachingVideoSurface() {
        val layoutWidth = mutableIntStateOf(500)
        var windowDensity = 1f
        composeRule.setContent {
            val session by backend.session.collectAsState()
            NanoKvmTheme {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowSize(DpSize(layoutWidth.intValue.dp, 700.dp)),
                ) {
                    val density = LocalDensity.current.density
                    androidx.compose.runtime.SideEffect { windowDensity = density }
                    ConsoleScreen(
                        profile = profile,
                        session = session,
                        input = backend,
                        videoSurface = backend,
                        features = backend.features,
                        onDisconnect = { backend.disconnectCalls++ },
                        sessionDraftOwner = sessionDraftOwner,
                        clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                        onSharedPasteConsumed = {},
                        onScrollSensitivityChange = {},
                        onMjpegFrameDetectionEnabledChange = {},
                        onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("console-layout-single-pane").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions-icons").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions-labelled").assertDoesNotExist()
        composeRule.onNodeWithText("Keyboard").assertDoesNotExist()
        composeRule.onNodeWithText("Clipboard").assertDoesNotExist()
        composeRule.onNodeWithText("Controls").assertDoesNotExist()
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }
        val compactPreview = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot.width / windowDensity
        val originalTextureView = composeRule.runOnIdle {
            findTextureView(composeRule.activity.window.decorView)
        }
        assertNotNull(originalTextureView)
        val originalAttachCount = backend.attachSurfaceCalls
        val originalDetachCount = backend.detachSurfaceCalls

        composeRule.runOnIdle { layoutWidth.intValue = 900 }
        composeRule.onNodeWithTag("console-layout-supporting-pane").assertExists()
        composeRule.onNodeWithTag("console-quick-actions-icons").assertDoesNotExist()
        composeRule.onNodeWithTag("console-quick-actions-labelled").assertIsDisplayed()
        composeRule.onNodeWithText("Keyboard").assertExists()
        composeRule.onNodeWithText("Clipboard").assertExists()
        composeRule.onNodeWithText("Controls").assertExists()
        composeRule.waitForIdle()
        val expandedPreview = composeRule.onNodeWithTag("remote-preview")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "The test host must really cross into a wider expanded composition",
            expandedPreview.width / windowDensity > compactPreview + 100f,
        )
        assertEquals(
            "Entering an expanded supporting-pane layout must retain the decoder Surface",
            originalAttachCount,
            backend.attachSurfaceCalls,
        )
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)
        assertSame(
            originalTextureView,
            composeRule.runOnIdle { findTextureView(composeRule.activity.window.decorView) },
        )

        composeRule.runOnIdle { layoutWidth.intValue = 620 }
        composeRule.onNodeWithTag("console-layout-single-pane").assertExists()
        composeRule.onNodeWithTag("console-quick-actions-icons").assertDoesNotExist()
        composeRule.onNodeWithTag("console-quick-actions-labelled").assertIsDisplayed()
        composeRule.onNodeWithText("Keyboard").assertExists()
        composeRule.onNodeWithText("Clipboard").assertExists()
        composeRule.onNodeWithText("Controls").assertExists()
        composeRule.waitForIdle()
        assertEquals(
            "Returning from the expanded breakpoint must retain the decoder Surface",
            originalAttachCount,
            backend.attachSurfaceCalls,
        )
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)
        assertSame(
            originalTextureView,
            composeRule.runOnIdle { findTextureView(composeRule.activity.window.decorView) },
        )
    }

    @Test
    fun expandedConsoleAdaptsAcrossCompactHeightWithoutReattachingVideoSurface() {
        val layoutHeight = mutableIntStateOf(700)
        composeRule.setContent {
            val session by backend.session.collectAsState()
            NanoKvmTheme {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowSize(DpSize(900.dp, layoutHeight.intValue.dp)),
                ) {
                    ConsoleScreen(
                        profile = profile,
                        session = session,
                        input = backend,
                        videoSurface = backend,
                        features = backend.features,
                        onDisconnect = { backend.disconnectCalls++ },
                        sessionDraftOwner = sessionDraftOwner,
                        clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                        onSharedPasteConsumed = {},
                        onScrollSensitivityChange = {},
                        onMjpegFrameDetectionEnabledChange = {},
                        onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("console-layout-supporting-pane").assertExists()
        composeRule.waitUntil(timeoutMillis = 5_000) { backend.attachSurfaceCalls == 1 }
        val originalTextureView = composeRule.runOnIdle {
            findTextureView(composeRule.activity.window.decorView)
        }
        assertNotNull(originalTextureView)
        val originalAttachCount = backend.attachSurfaceCalls
        val originalDetachCount = backend.detachSurfaceCalls

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()

        composeRule.runOnIdle { layoutHeight.intValue = 479 }
        composeRule.onNodeWithTag("console-layout-single-pane").assertExists()
        composeRule.onNodeWithTag("console-control-scrim").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Power controls")
            .performScrollTo()
            .assertIsDisplayed()
        assertEquals(originalAttachCount, backend.attachSurfaceCalls)
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)
        assertSame(
            originalTextureView,
            composeRule.runOnIdle { findTextureView(composeRule.activity.window.decorView) },
        )

        composeRule.runOnIdle { layoutHeight.intValue = 700 }
        composeRule.onNodeWithTag("console-layout-supporting-pane").assertExists()
        composeRule.onNodeWithTag("console-control-scrim").assertDoesNotExist()
        composeRule.onNodeWithTag("console-control-sheet").assertIsDisplayed()
        assertEquals(originalAttachCount, backend.attachSurfaceCalls)
        assertEquals(originalDetachCount, backend.detachSurfaceCalls)
        assertSame(
            originalTextureView,
            composeRule.runOnIdle { findTextureView(composeRule.activity.window.decorView) },
        )
    }

    @Test
    fun twoHundredPercentTextKeepsPrimaryAndRecoveryActionsReadable() {
        @Suppress("UNCHECKED_CAST")
        val mutableSession = backend.session as MutableStateFlow<BackendSession>
        val heightDp = mutableIntStateOf(700)
        composeRule.setContent {
            val session by mutableSession.collectAsState()
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 2f),
            ) {
                NanoKvmTheme {
                    Box(Modifier.requiredSize(width = 411.dp, height = heightDp.intValue.dp)) {
                        ConsoleScreen(
                            profile = profile,
                            session = session,
                            input = backend,
                            videoSurface = backend,
                            features = backend.features,
                            onDisconnect = { backend.disconnectCalls++ },
                            sessionDraftOwner = sessionDraftOwner,
                            clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                            onSharedPasteConsumed = {},
                            onScrollSensitivityChange = {},
                            onMjpegFrameDetectionEnabledChange = {},
                            onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("console-quick-actions-icons").assertIsDisplayed()
        composeRule.onNodeWithTag("console-quick-actions-labelled").assertDoesNotExist()
        composeRule.onNodeWithText("Keyboard").assertDoesNotExist()
        composeRule.onNodeWithText("Clipboard").assertDoesNotExist()
        composeRule.onNodeWithText("Controls").assertDoesNotExist()
        val preview = composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot
        val density = composeRule.activity.resources.displayMetrics.density
        val quickActionStrip = composeRule.onNodeWithTag("console-quick-actions")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(quickActionStrip.width <= 144f * density + 1f)
        assertTrue(quickActionStrip.height <= 48f * density + 1f)
        val quickActions = listOf(
            composeRule.onNodeWithTag("console-keyboard-action")
                .fetchSemanticsNode().boundsInRoot,
            composeRule.onNodeWithTag("console-clipboard-action")
                .fetchSemanticsNode().boundsInRoot,
            composeRule.onNodeWithTag("console-controls-action")
                .fetchSemanticsNode().boundsInRoot,
        )
        quickActions.forEach { bounds ->
            assertTrue(bounds.left >= preview.left - 1f)
            assertTrue(bounds.right <= preview.right + 1f)
            assertTrue(bounds.top >= preview.top - 1f)
            assertTrue(bounds.bottom <= preview.bottom + 1f)
            assertTrue(bounds.width >= 48f * density - 1f)
            assertTrue(bounds.height >= 48f * density - 1f)
        }
        quickActions.zipWithNext().forEach { (first, second) ->
            assertTrue("Large-text quick actions must not overlap", first.right <= second.left + 1f)
        }
        composeRule.onNodeWithContentDescription("Show view controls").performClick()
        composeRule.onNodeWithTag("console-quick-actions").assertDoesNotExist()
        composeRule.onNodeWithTag("view-navigation-controls").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide view controls").performClick()
        composeRule.onNodeWithTag("console-quick-actions-icons").assertIsDisplayed()

        composeRule.runOnIdle {
            mutableSession.value = mutableSession.value.copy(connection = ConnectionState.Failed)
        }
        composeRule.onNodeWithTag("retry-connection-action").assertIsDisplayed()
        composeRule.onNodeWithTag("transient-disconnect-action").assertIsDisplayed()
        val retry = composeRule.onNodeWithTag("retry-connection-action")
            .fetchSemanticsNode().boundsInRoot
        val disconnect = composeRule.onNodeWithTag("transient-disconnect-action")
            .fetchSemanticsNode().boundsInRoot
        assertRectsDoNotOverlap(retry, disconnect, "Large-text recovery actions must not overlap")
        assertTrue(retry.left >= preview.left - 1f && retry.right <= preview.right + 1f)
        assertTrue(disconnect.left >= preview.left - 1f && disconnect.right <= preview.right + 1f)

        composeRule.runOnIdle {
            heightDp.intValue = 240
            mutableSession.value = mutableSession.value.copy(connection = ConnectionState.Reconnecting)
        }
        composeRule.onNodeWithTag("stop-reconnect-action").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("transient-disconnect-action").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pendingDestructivePowerConfirmationIsInvalidatedBySessionChanges() {
        @Suppress("UNCHECKED_CAST")
        val mutableSession = backend.session as MutableStateFlow<BackendSession>
        composeRule.setContent {
            val session by mutableSession.collectAsState()
            NanoKvmTheme {
                ConsoleScreen(
                    profile = profile,
                    session = session,
                    input = backend,
                    videoSurface = backend,
                    features = backend.features,
                    onDisconnect = { backend.disconnectCalls++ },
                    sessionDraftOwner = sessionDraftOwner,
                    clipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
                    onSharedPasteConsumed = {},
                    onScrollSensitivityChange = {},
                    onMjpegFrameDetectionEnabledChange = {},
                    onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
                )
            }
        }

        openResetConfirmation()
        composeRule.runOnIdle {
            mutableSession.value = mutableSession.value.copy(
                sessionGeneration = mutableSession.value.sessionGeneration + 1,
            )
        }
        composeRule.onNodeWithText("Reset the host now?").assertDoesNotExist()
        composeRule.onNodeWithText("Reset host").assertDoesNotExist()

        openResetConfirmation()
        composeRule.runOnIdle {
            mutableSession.value = mutableSession.value.copy(
                connection = ConnectionState.Reconnecting,
            )
        }
        composeRule.onNodeWithText("Reset the host now?").assertDoesNotExist()
        composeRule.onNodeWithText("Reset host").assertDoesNotExist()

        composeRule.runOnIdle {
            mutableSession.value = mutableSession.value.copy(
                connection = ConnectionState.Connected,
                sessionGeneration = mutableSession.value.sessionGeneration + 1,
            )
            assertTrue(
                "A stale confirmation must never dispatch a destructive command to the new session",
                backend.powerActions.isEmpty(),
            )
        }
    }

    @Test
    fun destructivePowerControlsAreDisabledWhenTheSessionIsNotUsable() {
        @Suppress("UNCHECKED_CAST")
        val mutableSession = backend.session as MutableStateFlow<BackendSession>
        mutableSession.value = mutableSession.value.copy(connection = ConnectionState.Failed)
        renderConsole()

        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Power controls")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithText("Press power button").assertDoesNotExist()
    }

    @Test
    fun destructivePowerConfirmationNamesAndBindsTheExactDestination() {
        renderConsole()

        openResetConfirmation()
        composeRule.onNodeWithText("Reset host").performClick()

        composeRule.runOnIdle {
            assertEquals(listOf(PowerAction.Reset), backend.powerActions)
            assertEquals(1, backend.powerDestinations.size)
            assertEquals(profile.id, backend.powerDestinations.single().profileId)
            assertEquals(profile.authority, backend.powerDestinations.single().authority)
            assertEquals(
                backend.session.value.sessionGeneration,
                backend.powerDestinations.single().sessionGeneration,
            )
        }
        composeRule.onNodeWithText("Reset the host now?").assertDoesNotExist()
    }

    private fun openResetConfirmation() {
        composeRule.onNodeWithContentDescription("Open console controls").performClick()
        composeRule.onNodeWithContentDescription("Power controls")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Reset button").performClick()
        composeRule.onNodeWithText("Reset the host now?").assertIsDisplayed()
        composeRule.onNodeWithText("Target: Lab NanoKVM (${profile.authority})").assertIsDisplayed()
        composeRule.onNodeWithText("Reset host").assertIsDisplayed()
    }

    private fun assertTextColor(
        text: String,
        expected: androidx.compose.ui.graphics.Color,
    ) {
        val actual = resolvedTextColor(text)
        assertEquals(
            "'$text' must resolve from the fixed console palette",
            expected.toArgb(),
            actual.toArgb(),
        )
    }

    private fun assertTextContrast(
        text: String,
        background: androidx.compose.ui.graphics.Color,
        minimum: Double = 4.5,
    ) {
        val foreground = resolvedTextColor(text)
        val contrast = colorContrastRatio(foreground.toArgb(), background.toArgb())
        assertTrue(
            "'$text' contrast was $contrast against ${background.toArgb().toUInt().toString(16)}; " +
                "expected at least $minimum",
            contrast >= minimum,
        )
    }

    private fun resolvedTextColor(text: String): androidx.compose.ui.graphics.Color {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                action(layouts)
            }
        assertEquals("Expected one text layout for '$text'", 1, layouts.size)
        return layouts.single().layoutInput.style.color
    }

    private fun performViewPadCustomAction(label: String) {
        val actions = composeRule.onNodeWithTag("view-navigation-move-handle")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val requestedAction = actions.firstOrNull { it.label == label }
        assertNotNull("Expected accessibility action '$label' on the view-pad move handle", requestedAction)
        var actionResult = false
        composeRule.runOnIdle { actionResult = requestedAction!!.action() }
        assertTrue("Accessibility action '$label' should move the view pad", actionResult)
        composeRule.waitForIdle()
    }

    private fun assertViewPanelContained(preview: Rect, panel: Rect) {
        assertTrue(
            "View pad $panel must remain within remote preview $preview",
            panel.left >= preview.left - 1f &&
                panel.top >= preview.top - 1f &&
                panel.right <= preview.right + 1f &&
                panel.bottom <= preview.bottom + 1f,
        )
        assertEquals(
            "The view pad must meet the preview's left edge",
            preview.left,
            panel.left,
            1f,
        )
        assertEquals(
            "The view pad must meet the preview's right edge",
            preview.right,
            panel.right,
            1f,
        )
        assertViewNavigationContentSpansPreview(preview)
    }

    private fun assertViewNavigationContentSpansPreview(preview: Rect) {
        val content = composeRule.onNodeWithTag("view-navigation-content")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(
            "The visible navigation strip must meet the preview's left edge",
            preview.left,
            content.left,
            1f,
        )
        assertEquals(
            "The visible navigation strip must meet the preview's right edge",
            preview.right,
            content.right,
            1f,
        )
    }

    private fun assertRectsDoNotOverlap(first: Rect, second: Rect, message: String) {
        assertTrue(
            "$message: $first vs $second",
            first.right <= second.left + 1f ||
                second.right <= first.left + 1f ||
                first.bottom <= second.top + 1f ||
                second.bottom <= first.top + 1f,
        )
    }

    private fun waitForBottomDockedViewPanelAndStablePreview(preImePreviewHeight: Float) {
        var previousHeight = Float.NaN
        var stableSince = 0L
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val preview = composeRule.onNodeWithTag("remote-preview")
                .fetchSemanticsNode().boundsInRoot
            val panel = composeRule.onNodeWithTag("view-navigation-panel")
                .fetchSemanticsNode().boundsInRoot
            val now = SystemClock.uptimeMillis()
            val imeVisible = ViewCompat.getRootWindowInsets(
                composeRule.activity.window.decorView,
            )?.isVisible(WindowInsetsCompat.Type.ime()) == true
            val previewResized = preview.height < preImePreviewHeight - 2f
            val docked = kotlin.math.abs(panel.bottom - preview.bottom) <= 2f
            if (
                !imeVisible || !previewResized || !docked || previousHeight.isNaN() ||
                kotlin.math.abs(preview.height - previousHeight) > 1f
            ) {
                stableSince = now
            }
            previousHeight = preview.height
            imeVisible && previewResized && docked && now - stableSince >= 250L
        }
    }

    private fun normalizedPanelPosition(preview: Rect, panel: Rect): Float {
        val travel = preview.height - panel.height
        assertTrue("The preview must be taller than the movable view pad", travel > 0f)
        return ((panel.top - preview.top) / travel).coerceIn(0f, 1f)
    }

    private fun assertMatrixEquals(
        message: String,
        expected: FloatArray,
        actual: FloatArray,
        tolerance: Float = 0.001f,
    ) {
        assertEquals("Matrix lengths differ", expected.size, actual.size)
        expected.indices.forEach { index ->
            assertEquals("$message (matrix index $index)", expected[index], actual[index], tolerance)
        }
    }

    private fun renderConsole(
        compactLandscape: Boolean = false,
        clipboardGateway: ClipboardGateway = ClipboardGateway { ClipboardReadResult.Unavailable },
        pendingSharedPaste: org.nanokvm.mobile.clipboard.ClipboardPayload? = null,
        onSharedPasteConsumed: (org.nanokvm.mobile.clipboard.ClipboardPayload) -> Unit = {},
        mjpegFrameDetectionEnabled: Boolean = false,
        onMjpegFrameDetectionEnabledChange: (Boolean) -> Unit = {},
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        useDynamicColor: Boolean = true,
        activity: ComponentActivity? = null,
        connectedSession: BackendSession = backend.session.value,
        virtualWindow: DpSize? = if (compactLandscape) DpSize(360.dp, 240.dp) else null,
        features: ConsoleFeatureBundle = backend.features,
        onQuickZoomPercentChange: (Int) -> Unit = {},
        showPanBarInstructions: androidx.compose.runtime.MutableState<Boolean> = mutableStateOf(false),
        skipMicrophoneConfirmation: androidx.compose.runtime.MutableState<Boolean> = mutableStateOf(false),
        shortcuts: androidx.compose.runtime.MutableState<MinimalModeShortcuts> = mutableStateOf(MinimalModeShortcuts.Default),
    ) {
        val console: @Composable () -> Unit = {
            ConsoleScreen(
                profile = profile,
                session = connectedSession,
                input = backend,
                videoSurface = backend,
                features = features,
                onDisconnect = { backend.disconnectCalls++ },
                sessionDraftOwner = sessionDraftOwner,
                clipboardGateway = clipboardGateway,
                pendingSharedPaste = pendingSharedPaste,
                onSharedPasteConsumed = onSharedPasteConsumed,
                onScrollSensitivityChange = {},
                onQuickZoomPercentChange = onQuickZoomPercentChange,
                showPanBarInstructions = showPanBarInstructions.value,
                onShowPanBarInstructionsChange = { showPanBarInstructions.value = it },
                skipMicrophoneConfirmation = skipMicrophoneConfirmation.value,
                onSkipMicrophoneConfirmationChange = { skipMicrophoneConfirmation.value = it },
                minimalModeShortcuts = shortcuts.value,
                onMinimalModeShortcutsChange = { shortcuts.value = it },
                mjpegFrameDetectionEnabled = mjpegFrameDetectionEnabled,
                onMjpegFrameDetectionEnabledChange = onMjpegFrameDetectionEnabledChange,
                onPasswordChange = { _, _, password, _ -> password.fill('\u0000') },
            )
        }
        val content: @Composable () -> Unit = {
            NanoKvmTheme(themeMode = themeMode, useDynamicColor = useDynamicColor) {
                if (virtualWindow != null) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(virtualWindow)) {
                        console()
                    }
                } else {
                    console()
                }
            }
        }
        if (activity == null) {
            composeRule.setContent(content)
        } else {
            composeRule.runOnUiThread { activity.setContent(content = content) }
        }
    }

    private fun captureWindow(): Bitmap {
        val decor = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val result = AtomicInteger(-1)
        val completed = CountDownLatch(1)
        composeRule.runOnIdle {
            PixelCopy.request(
                composeRule.activity.window,
                bitmap,
                {
                    result.set(it)
                    completed.countDown()
                },
                Handler(Looper.getMainLooper()),
            )
        }
        assertTrue("PixelCopy timed out", completed.await(5, TimeUnit.SECONDS))
        assertEquals("PixelCopy should capture the TextureView", PixelCopy.SUCCESS, result.get())
        return bitmap
    }

    private fun captureTextureTransform(): FloatArray {
        val values = FloatArray(9)
        composeRule.runOnIdle {
            val textureView = findTextureView(composeRule.activity.window.decorView)
            assertNotNull("The remote viewport must contain a TextureView", textureView)
            val matrix = Matrix()
            textureView!!.getTransform(matrix)
            matrix.getValues(values)
        }
        return values
    }
}

private fun findTextureView(view: View): TextureView? {
    if (view is TextureView) return view
    if (view !is ViewGroup) return null
    for (index in 0 until view.childCount) {
        findTextureView(view.getChildAt(index))?.let { return it }
    }
    return null
}

private fun assertColorNear(expected: Int, actual: Int) {
    val tolerance = 18
    assertTrue(
        "Expected video colour ${Integer.toHexString(expected)}, got ${Integer.toHexString(actual)}",
        kotlin.math.abs(Color.red(expected) - Color.red(actual)) <= tolerance &&
            kotlin.math.abs(Color.green(expected) - Color.green(actual)) <= tolerance &&
            kotlin.math.abs(Color.blue(expected) - Color.blue(actual)) <= tolerance,
    )
}

private fun colorContrastRatio(first: Int, second: Int): Double {
    fun relativeLuminance(color: Int): Double {
        fun channel(value: Int): Double {
            val encoded = value / 255.0
            return if (encoded <= 0.04045) {
                encoded / 12.92
            } else {
                Math.pow((encoded + 0.055) / 1.055, 2.4)
            }
        }
        return 0.2126 * channel(Color.red(color)) +
            0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    val firstLuminance = relativeLuminance(first)
    val secondLuminance = relativeLuminance(second)
    return (maxOf(firstLuminance, secondLuminance) + 0.05) /
        (minOf(firstLuminance, secondLuminance) + 0.05)
}

private val TEST_VIDEO_COLOR = Color.rgb(31, 190, 142)

private class RecordingConsoleBackend : ConsoleBackend, NanoKvmApplianceControls {
    val mutablePicoClawState = MutableStateFlow(
        PicoClawUiState(support = PicoClawSupport.Supported),
    )
    override val session: StateFlow<BackendSession> = MutableStateFlow(
        BackendSession(
            connection = ConnectionState.Connected,
            remoteWidth = 1920,
            remoteHeight = 1080,
            streamLabel = VideoStreamDescriptor.DirectH264,
            videoSettings = VideoSettings(
                transportPreference = VideoTransportPreference.MJPEG,
                resolutionHeight = 600,
                framesPerSecond = 24,
                bitrateKbps = 2_000,
                jpegQuality = 60,
            ),
            framesPerSecond = 30,
            roundTripMs = 8,
            droppedFrames = 7L,
            videoStallEvents = 2L,
            sessionGeneration = 7L,
            deviceStatus = NanoKvmDeviceStatus(
                applicationVersion = "2.4.3",
                imageVersion = "2026.07",
                hardwareVersion = "NanoKVM-Full",
                deviceKey = "test-device-key",
                mdnsName = "nanokvm.local",
                networkAddresses = listOf("192.0.2.250"),
                networkInterfaces = listOf(
                    NanoKvmNetworkInterfaceStatus(
                        name = "eth0",
                        address = "192.0.2.250",
                        version = "v4",
                        type = "wired",
                    ),
                ),
            ),
            phase3 = Phase3FeatureUiState(
                available = true,
                hidMode = Phase3HidModeUiState(Phase3HidModeSelection.Normal),
                virtualMedia = Phase3VirtualMediaUiState(
                    loaded = true,
                    images = listOf(
                        Phase3MediaImageUiState(
                            id = 11L,
                            displayName = "installer.iso",
                            mounted = true,
                        ),
                    ),
                    mountedDisplayName = "installer.iso",
                    cdRomEnabled = true,
                    networkEnabled = true,
                    mediaEnabled = true,
                    diskEnabled = true,
                    remoteTransferEnabled = true,
                ),
                wakeOnLanLoaded = true,
                wakeOnLanTargets = listOf(
                    Phase3WakeOnLanTargetUiState(
                        id = 12L,
                        macAddress = "00:11:22:33:44:55",
                        name = "Test server",
                    ),
                ),
                virtualMediaNotice = Phase3Notice.Guidance(
                    Phase3Notice.GuidanceReason.RefreshMediaBeforeSelectingImage,
                ),
                wakeOnLanNotice = Phase3Notice.Guidance(
                    Phase3Notice.GuidanceReason.EnterValidMacAddress,
                ),
            ),
        ).withActionFeedback(ConsoleMessage.VideoSettingsApplied),
    )

    val committedText = mutableListOf<Pair<String, KeyboardLayout>>()
    val textEditBackspaces = mutableListOf<Int>()
    val pastedText = mutableListOf<String>()
    val pasteRequests = mutableListOf<ApprovedPasteRequest>()
    var releaseAllCalls = 0
    var disconnectCalls = 0
    var lastVideoSettings: VideoSettings? = null
    var surfaceFillColor: Int? = null
    val absoluteMoves = mutableListOf<Pair<Int, Int>>()
    val absoluteMoveCalls get() = absoluteMoves.size
    var relativeMoveCalls = 0
    var relativePointer: Boolean? = null
    var mouseButtonCalls = 0
    val mouseButtonEvents = mutableListOf<Pair<MouseButton, Boolean>>()
    val keyEvents = mutableListOf<Pair<RemoteKey, Boolean>>()
    val scrollSteps = mutableListOf<Int>()
    val horizontalScrollSteps = mutableListOf<Int>()
    val powerActions = mutableListOf<PowerAction>()
    val powerDestinations = mutableListOf<ApprovedCoreDestination>()
    @Volatile var attachSurfaceCalls = 0
    @Volatile var detachSurfaceCalls = 0
    @Volatile var phase3SurfaceIsVisible = false
    val phase3HidModeChanges = mutableListOf<Phase3HidModeSelection>()
    val phase3NetworkChanges = mutableListOf<Boolean>()
    @Volatile var picoClawSurfaceIsVisible = false
    var picoClawEntryCalls = 0
    private val phase3Controls = object : NoOpPhase3Controls() {
        override fun setPhase3Surface(surface: org.nanokvm.mobile.runtime.Phase3Surface?) {
            phase3SurfaceIsVisible = surface != null
        }

        override fun setPhase3HidMode(
            destination: org.nanokvm.mobile.runtime.ApprovedPhase3Destination,
            selection: Phase3HidModeSelection,
        ) {
            phase3HidModeChanges += selection
        }

        override fun setPhase3NetworkEnabled(
            destination: org.nanokvm.mobile.runtime.ApprovedPhase3Destination,
            enabled: Boolean,
        ) {
            phase3NetworkChanges += enabled
        }
    }
    private val picoClawControls = object : NoOpPicoClawControls() {
        override val picoClawState: StateFlow<PicoClawUiState>
            get() = mutablePicoClawState

        override fun setPicoClawSurfaceVisible(visible: Boolean) {
            picoClawSurfaceIsVisible = visible
        }

        override fun enterPicoClaw(destination: ApprovedPicoClawDestination) {
            picoClawEntryCalls++
            mutablePicoClawState.value = mutablePicoClawState.value.copy(
                entered = true,
                installed = true,
            )
        }
    }
    override val features = ConsoleFeatureBundle(
        core = this,
        phase3 = phase3Controls,
        picoClaw = picoClawControls,
    )

    override suspend fun preflightTrust(profile: HostProfile): TrustPreflightOutcome =
        TrustPreflightOutcome.Failed(
            failure = ConnectionFailure.Unexpected,
            retryable = false,
        )

    override suspend fun connect(request: ConnectRequest): ConnectOutcome = ConnectOutcome.Connected
    override suspend fun disconnect() {
        disconnectCalls++
    }

    override fun reconnect() = Unit
    override fun cancelReconnect() = Unit
    override fun setForeground(isForeground: Boolean, abandonConnection: Boolean) = Unit
    override fun attachVideoSurface(surface: Surface) {
        attachSurfaceCalls++
        surfaceFillColor?.let { color ->
            runCatching {
                val canvas = surface.lockCanvas(null)
                canvas.drawColor(color)
                surface.unlockCanvasAndPost(canvas)
            }
        }
    }
    override fun detachVideoSurface(surface: Surface) {
        detachSurfaceCalls++
    }
    override fun moveAbsolute(x: Int, y: Int, buttons: Set<MouseButton>) {
        absoluteMoves += x to y
    }
    override fun selectRelativePointer(relative: Boolean) {
        relativePointer = relative
    }
    override fun moveRelative(deltaX: Int, deltaY: Int, buttons: Set<MouseButton>) {
        relativeMoveCalls++
    }
    override fun mouseButton(button: MouseButton, pressed: Boolean) {
        mouseButtonCalls++
        mouseButtonEvents += button to pressed
    }
    override fun scrollWheel(steps: Int) {
        scrollSteps += steps
    }
    override fun scrollHorizontal(steps: Int) {
        horizontalScrollSteps += steps
    }

    val remoteInputCallCount: Int
        get() = absoluteMoveCalls + relativeMoveCalls + mouseButtonCalls +
            scrollSteps.size + horizontalScrollSteps.size

    override fun typeCommittedText(text: String, layout: KeyboardLayout) {
        committedText += text to layout
    }

    override suspend fun applyTextEdit(
        deleteBefore: Int,
        insertText: String,
        layout: KeyboardLayout,
        context: RemoteTextEditContext,
    ): RemoteTextEditResult {
        if (!context.isValid) return RemoteTextEditResult.Stale
        textEditBackspaces += deleteBefore
        if (insertText.isNotEmpty()) typeCommittedText(insertText, layout)
        return RemoteTextEditResult.Submitted
    }

    override fun key(key: RemoteKey, pressed: Boolean) {
        keyEvents += key to pressed
    }
    override fun releaseAllInput() {
        releaseAllCalls++
    }

    override fun updateVideo(settings: VideoSettings) {
        lastVideoSettings = settings
    }
    override fun setMjpegFrameDetectionPreference(enabled: Boolean) = Unit
    override fun setMjpegFrameDetectionEnabled(enabled: Boolean) = Unit
    override fun resetHid() = Unit
    override fun power(destination: ApprovedCoreDestination, action: PowerAction) {
        powerDestinations += destination
        powerActions += action
    }
    override fun pasteText(request: ApprovedPasteRequest) {
        pasteRequests += request
        pastedText += request.content
    }
    var cancelPasteCalls = 0

    override fun cancelPaste() {
        cancelPasteCalls++
    }
}
