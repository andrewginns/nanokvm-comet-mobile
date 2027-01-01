package org.nanokvm.mobile

import android.view.Surface
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.runtime.KeyboardLayout
import org.nanokvm.mobile.runtime.MouseButton
import org.nanokvm.mobile.runtime.RemoteInputSink
import org.nanokvm.mobile.runtime.RemoteKey
import org.nanokvm.mobile.runtime.VideoSurfaceSink
import org.nanokvm.mobile.ui.components.PointerMode
import org.nanokvm.mobile.ui.components.RemoteViewport
import org.nanokvm.mobile.ui.components.ViewportAction
import org.nanokvm.mobile.ui.components.ViewportCommand
import org.nanokvm.mobile.ui.theme.NanoKvmTheme
import org.nanokvm.mobile.ui.viewport.ViewportScaleMode

class RemoteViewportAccessibilityInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val input = RecordingRemoteInputSink()
    private val videoSurface = NoOpVideoSurfaceSink()

    @Test
    fun longPressDragRepeatsPausesReversesAndStopsOnRelease() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        pad.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 100L)
        pad.performTouchInput { moveBy(Offset(0f, -1f)) }
        composeRule.mainClock.advanceTimeBy(300)
        assertTrue(input.verticalScrollSteps.isEmpty())

        pad.performTouchInput { moveTo(Offset(centerX, height * 0.15f)) }
        composeRule.mainClock.advanceTimeBy(500)
        val upward = input.verticalScrollSteps.toList()
        assertTrue("Expected repeated up steps, got $upward", upward.size >= 3 && upward.all { it == 1 })

        pad.performTouchInput { moveTo(center) }
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(upward, input.verticalScrollSteps)

        pad.performTouchInput { moveTo(Offset(centerX, height * 0.85f)) }
        composeRule.mainClock.advanceTimeBy(500)
        val downward = input.verticalScrollSteps.drop(upward.size)
        assertTrue("Expected repeated down steps, got $downward", downward.size >= 3 && downward.all { it == -1 })
        pad.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(upward + downward, input.verticalScrollSteps)
        assertTrue(input.horizontalScrollSteps.isEmpty())
    }

    @Test
    fun cancellingHeldScrollStopsRepeatsAndNextSwipeDoesNotRepeat() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        pad.performTouchInput {
            down(center)
            advanceEventTime(ViewConfiguration.getLongPressTimeout() + 100L)
            moveTo(Offset(centerX, height * 0.85f))
        }
        composeRule.mainClock.advanceTimeBy(500)
        val held = input.verticalScrollSteps.toList()
        assertTrue(held.size >= 3 && held.all { it == -1 })
        pad.performTouchInput { cancel() }
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(held, input.verticalScrollSteps)

        pad.performTouchInput {
            down(Offset(centerX, height * 0.9f))
            moveTo(Offset(centerX, height * 0.1f))
        }
        val swiped = input.verticalScrollSteps.toList()
        assertTrue(swiped.drop(held.size).sum() > 0)
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 500L)
        pad.performTouchInput { up() }
        assertEquals(swiped, input.verticalScrollSteps)
    }

    @Test
    fun secondFingerStopsHeldScrollWithoutTransferringIt() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        pad.performTouchInput {
            down(0, center)
            advanceEventTime(ViewConfiguration.getLongPressTimeout() + 100L)
            moveTo(0, Offset(centerX, height * 0.15f))
        }
        composeRule.mainClock.advanceTimeBy(400)
        val steps = input.verticalScrollSteps.toList()
        assertTrue(steps.size > 1)
        pad.performTouchInput { down(1, Offset(centerX, height * 0.85f)) }
        composeRule.mainClock.advanceTimeBy(400)
        assertEquals(steps, input.verticalScrollSteps)
        pad.performTouchInput { up(0) }
        composeRule.mainClock.advanceTimeBy(400)
        pad.performTouchInput { up(1) }
        assertEquals(steps, input.verticalScrollSteps)
    }

    @Test
    fun horizontalDragAfterLongPressStillScrollsByDistanceOnly() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        pad.performTouchInput {
            down(Offset(width * 0.9f, centerY))
            advanceEventTime(ViewConfiguration.getLongPressTimeout() + 100L)
            moveTo(Offset(width * 0.1f, centerY))
        }
        val steps = input.horizontalScrollSteps.toList()
        assertTrue(steps.sum() > 0)
        composeRule.mainClock.advanceTimeBy(500)
        pad.performTouchInput { up() }
        assertEquals(steps, input.horizontalScrollSteps)
        assertTrue(input.verticalScrollSteps.isEmpty())
    }

    @Test
    fun joystickAppearsBeforeMotionAndScalesHeldSpeedWithoutLifting() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        val stick = composeRule.onNodeWithTag("scroll-joystick")
        stick.assertDoesNotExist()
        pad.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 300L)
        stick.assertExists()
        assertEquals(pad.fetchSemanticsNode().boundsInRoot, stick.fetchSemanticsNode().boundsInRoot)
        assertTrue(input.verticalScrollSteps.isEmpty())

        fun stepsWhileStill(): Int {
            val before = input.verticalScrollSteps.size
            composeRule.mainClock.advanceTimeBy(1000L)
            return input.verticalScrollSteps.size - before
        }

        pad.performTouchInput { moveTo(Offset(centerX, height * 0.2f)) }
        val slow = stepsWhileStill()
        assertTrue("Expected a gentle sustained pull, got $slow", slow in 2..7)
        // A stationary finger well outside the pad must keep sending wheel steps.
        pad.performTouchInput { moveTo(Offset(centerX, -height * 1.5f)) }
        val fast = stepsWhileStill()
        val held = stepsWhileStill()
        assertTrue("Expected acceleration, got $slow then $fast", fast >= 2 * slow)
        assertTrue("Speed changed during a hold: $fast then $held", held in (fast - 1)..(fast + 1))
        pad.performTouchInput { moveTo(Offset(centerX, height * 0.2f)) }
        val gentle = stepsWhileStill()
        assertTrue("Expected deceleration, got $gentle", gentle in (slow - 1)..(slow + 1))
        assertTrue(input.verticalScrollSteps.all { it == 1 })
        assertTrue(input.horizontalScrollSteps.isEmpty())
        pad.performTouchInput { up() }
        assertEquals(0, stepsWhileStill())
        stick.assertDoesNotExist()
    }

    @Test
    fun releasingBeforeDraggingDismissesTheJoystickWithoutScrolling() = withScrollPad {
        val pad = composeRule.onNodeWithTag("remote-scroll-pad")
        pad.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 300L)
        composeRule.onNodeWithTag("scroll-joystick").assertExists()
        pad.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.onNodeWithTag("scroll-joystick").assertDoesNotExist()
        assertTrue(input.verticalScrollSteps.isEmpty())
        assertTrue(input.horizontalScrollSteps.isEmpty())
    }

    private fun withScrollPad(block: () -> Unit) {
        renderViewport()
        composeRule.mainClock.autoAdvance = false
        try {
            block()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun customActionsProvideAlternativesForPointerClicksRemoteScrollAndPadMovement() {
        renderViewport()

        performCustomAction("remote-input-layer", R.string.console_move_pointer_left)
        performCustomAction("remote-input-layer", R.string.console_move_pointer_right)
        performCustomAction("remote-input-layer", R.string.console_move_pointer_up)
        performCustomAction("remote-input-layer", R.string.console_move_pointer_down)
        performCustomAction("remote-input-layer", R.string.console_click_pointer)
        performCustomAction("remote-input-layer", R.string.console_right_click_pointer)

        assertEquals(4, input.relativeMoves.size)
        assertTrue(input.relativeMoves[0].first < 0 && input.relativeMoves[0].second == 0)
        assertTrue(input.relativeMoves[1].first > 0 && input.relativeMoves[1].second == 0)
        assertTrue(input.relativeMoves[2].first == 0 && input.relativeMoves[2].second < 0)
        assertTrue(input.relativeMoves[3].first == 0 && input.relativeMoves[3].second > 0)
        assertEquals(
            listOf(
                MouseButton.Left to true,
                MouseButton.Left to false,
                MouseButton.Right to true,
                MouseButton.Right to false,
            ),
            input.mouseButtonEvents,
        )

        performCustomAction("remote-scroll-pad", R.string.console_scroll_remote_up)
        performCustomAction("remote-scroll-pad", R.string.console_scroll_remote_down)
        performCustomAction("remote-scroll-pad", R.string.console_scroll_remote_left)
        performCustomAction("remote-scroll-pad", R.string.console_scroll_remote_right)

        assertEquals(listOf(1, -1), input.verticalScrollSteps)
        assertEquals(listOf(1, -1), input.horizontalScrollSteps)

        val bottomBounds = viewNavigationPanelBounds()
        performCustomAction("view-navigation-move-handle", R.string.console_move_view_pad_top)
        val topBounds = viewNavigationPanelBounds()
        assertTrue("Move-to-top must raise the view pad", topBounds.top < bottomBounds.top)

        performCustomAction("view-navigation-move-handle", R.string.console_move_view_pad_down)
        val steppedDownBounds = viewNavigationPanelBounds()
        assertTrue("Move-down must lower the view pad", steppedDownBounds.top > topBounds.top)

        performCustomAction("view-navigation-move-handle", R.string.console_move_view_pad_bottom)
        val returnedBottomBounds = viewNavigationPanelBounds()
        assertEquals(bottomBounds.top, returnedBottomBounds.top, 1f)

        performCustomAction("view-navigation-move-handle", R.string.console_move_view_pad_up)
        val steppedUpBounds = viewNavigationPanelBounds()
        assertTrue("Move-up must raise the view pad", steppedUpBounds.top < returnedBottomBounds.top)
    }

    @Test
    fun panBarDoubleTapAndDoubleClickToggleHeightPresetWithoutSendingInput() {
        val restoration = StateRestorationTester(composeRule)
        val percent = mutableIntStateOf(78)
        val typing = mutableStateOf(false)
        var mode = ViewportScaleMode.Fit
        var scale = 0f
        restoration.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1920,
                    remoteHeight = 1200,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    viewNavigationVisible = true,
                    quickZoomPercent = percent.intValue,
                    keyboardVisible = typing.value,
                    modifier = Modifier.requiredSize(320.dp, if (typing.value) 240.dp else 340.dp),
                    onViewportScaleChanged = { nextMode, nextScale -> mode = nextMode; scale = nextScale },
                )
            }
        }
        val pad = composeRule.onNodeWithTag("view-navigation-pad")
        val height = composeRule.onNodeWithTag("remote-preview").fetchSemanticsNode().boundsInRoot.height
        val fit = scale
        pad.performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(fit, scale, 0f) }
        composeRule.mainClock.advanceTimeBy(500)
        pad.performTouchInput { advanceEventTime(500); doubleClick() }
        composeRule.runOnIdle {
            assertEquals(ViewportScaleMode.QuickZoom, mode)
            assertEquals(height * 0.78f, scale * 1200, 1f)
            percent.intValue = 90
        }
        composeRule.runOnIdle { assertEquals(height * 0.9f, scale * 1200, 1f) }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertEquals(ViewportScaleMode.QuickZoom, mode)
            assertEquals(height * 0.9f, scale * 1200, 1f)
        }
        pad.performMouseInput { doubleClick() }
        composeRule.runOnIdle {
            assertEquals(ViewportScaleMode.Fit, mode)
            assertEquals(fit, scale, 0.001f)
            typing.value = true
        }
        // Restore while the keyboard occupies part of the viewport, then zoom from Fit.
        composeRule.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        // Screen readers activate the equivalent labelled action without a raw two-tap gesture.
        pad.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(ViewportScaleMode.QuickZoom, mode)
            assertEquals(height * 0.9f, scale * 1200, 1f)
            assertTrue(input.absoluteMoves.isEmpty())
            assertTrue(input.relativeMoves.isEmpty())
            assertTrue(input.mouseButtonEvents.isEmpty())
            assertTrue(input.horizontalScrollSteps.isEmpty())
            assertTrue(input.verticalScrollSteps.isEmpty())
        }
    }

    @Test
    fun tapsAtOppositeEndsAndTwoFingerContactsDoNotToggleQuickZoom() {
        var mode = ViewportScaleMode.Fit
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1280,
                    remoteHeight = 800,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    viewNavigationVisible = true,
                    modifier = Modifier.requiredSize(360.dp, 400.dp),
                    onViewportScaleChanged = { next, _ -> mode = next },
                )
            }
        }
        val bar = composeRule.onNodeWithTag("view-navigation-pad")
        bar.performTouchInput {
            click(Offset(width * 0.12f, center.y))
            advanceEventTime(100)
            click(Offset(width * 0.88f, center.y))
        }
        composeRule.runOnIdle { assertEquals(ViewportScaleMode.Fit, mode) }
        bar.performTouchInput {
            advanceEventTime(600)
            down(0, center)
            down(1, Offset(width * 0.75f, center.y))
            up(1)
            up(0)
            advanceEventTime(120)
            click(center)
        }
        composeRule.runOnIdle {
            assertEquals(ViewportScaleMode.Fit, mode)
            assertTrue(input.mouseButtonEvents.isEmpty())
            assertTrue(input.absoluteMoves.isEmpty())
        }
    }

    @Test
    fun zoomSurvivesSavedStateRestorationUntilAnExplicitFitRequest() {
        val restorationTester = StateRestorationTester(composeRule)
        val command = mutableStateOf<ViewportCommand?>(null)
        var reportedZoom = 0f
        restorationTester.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1_920,
                    remoteHeight = 1_080,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Trackpad,
                    fitRequest = 0,
                    viewportCommand = command.value,
                    viewNavigationVisible = true,
                    onZoomChanged = { reportedZoom = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        val fittedZoom = reportedZoom

        composeRule.runOnIdle {
            command.value = ViewportCommand(sequence = 1, action = ViewportAction.ZoomIn)
        }
        composeRule.waitForIdle()
        val zoomed = reportedZoom
        assertTrue("An explicit zoom command must change the saved transform", zoomed > fittedZoom)

        composeRule.runOnIdle { command.value = null }
        composeRule.waitForIdle()
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        assertEquals(zoomed, reportedZoom, 0.001f)
    }

    @Test
    fun zoomPanAndDirectMappingSurviveRestoreAfterHandledNonZeroFitRequest() {
        val restorationTester = StateRestorationTester(composeRule)
        val fitRequest = mutableIntStateOf(0)
        val command = mutableStateOf<ViewportCommand?>(null)
        var reportedZoom = 0f
        restorationTester.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1_920,
                    remoteHeight = 1_080,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Direct,
                    fitRequest = fitRequest.intValue,
                    viewportCommand = command.value,
                    viewNavigationVisible = true,
                    onZoomChanged = { reportedZoom = it },
                    modifier = Modifier.requiredSize(width = 360.dp, height = 500.dp),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle { fitRequest.intValue = 7 }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            command.value = ViewportCommand(sequence = 1, action = ViewportAction.ZoomIn)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            command.value = ViewportCommand(sequence = 2, action = ViewportAction.FocusTop)
        }
        composeRule.waitForIdle()
        val zoomBeforeRestore = reportedZoom
        assertTrue("The test must establish a zoomed viewport", zoomBeforeRestore > 1f)

        composeRule.runOnIdle { command.value = null }
        composeRule.waitForIdle()
        tapRemoteInputCentre()
        val mappingBeforeRestore = input.absoluteMoves.last()
        assertTrue(
            "The test must establish non-centred vertical panning",
            mappingBeforeRestore.second < HID_ABSOLUTE_MIDPOINT - 500,
        )

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        assertEquals(zoomBeforeRestore, reportedZoom, 0.001f)
        tapRemoteInputCentre()
        val mappingAfterRestore = input.absoluteMoves.last()
        assertEquals(mappingBeforeRestore.first, mappingAfterRestore.first)
        assertEquals(mappingBeforeRestore.second, mappingAfterRestore.second)
    }

    @Test
    fun fitAndActualSizeAreVisibleControlsAndActualSizeReportsExactOneToOneScale() {
        var reportedMode = ViewportScaleMode.Fit
        var reportedScale = 0f
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1_920,
                    remoteHeight = 1_080,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Trackpad,
                    fitRequest = 0,
                    viewNavigationVisible = true,
                    onViewportScaleChanged = { mode, scale ->
                        reportedMode = mode
                        reportedScale = scale
                    },
                    modifier = Modifier.requiredSize(width = 360.dp, height = 500.dp),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(
            composeRule.activity.getString(R.string.console_show_view_controls),
        ).performClick()
        composeRule.onNodeWithTag("viewport-fit").assertExists()
        composeRule.onNodeWithTag("viewport-actual-size").performClick()
        composeRule.waitForIdle()

        assertEquals(ViewportScaleMode.ActualSize, reportedMode)
        assertEquals(1f, reportedScale, 0f)

        composeRule.onNodeWithTag("viewport-fit").performClick()
        composeRule.waitForIdle()
        assertEquals(ViewportScaleMode.Fit, reportedMode)
        assertTrue(reportedScale < 1f)
    }

    @Test
    fun actualSizeSurvivesSavedStateRestorationWithoutBecomingFitRelativeZoom() {
        val restorationTester = StateRestorationTester(composeRule)
        val command = mutableStateOf<ViewportCommand?>(null)
        var reportedMode = ViewportScaleMode.Fit
        var reportedScale = 0f
        restorationTester.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1_920,
                    remoteHeight = 1_080,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Trackpad,
                    fitRequest = 0,
                    viewportCommand = command.value,
                    onViewportScaleChanged = { mode, scale ->
                        reportedMode = mode
                        reportedScale = scale
                    },
                    modifier = Modifier.requiredSize(width = 360.dp, height = 500.dp),
                )
            }
        }
        composeRule.runOnIdle {
            command.value = ViewportCommand(sequence = 1, action = ViewportAction.ActualSize)
        }
        composeRule.waitForIdle()
        assertEquals(ViewportScaleMode.ActualSize, reportedMode)
        assertEquals(1f, reportedScale, 0f)

        composeRule.runOnIdle { command.value = null }
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        assertEquals(ViewportScaleMode.ActualSize, reportedMode)
        assertEquals(1f, reportedScale, 0f)
    }

    @Test
    fun videoSurfaceUsesRemoteBufferDimensionsAndResizesWithoutDetach() {
        val remoteWidth = mutableIntStateOf(1_366)
        val remoteHeight = mutableIntStateOf(768)
        val recordingSurface = RecordingVideoSurfaceSink()
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = recordingSurface,
                    remoteWidth = remoteWidth.intValue,
                    remoteHeight = remoteHeight.intValue,
                    videoSurfaceGeneration = 1L,
                    pointerMode = PointerMode.Direct,
                    fitRequest = 0,
                    modifier = Modifier.requiredSize(width = 360.dp, height = 500.dp),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            recordingSurface.attachedSurfaces.isNotEmpty()
        }
        val surface = recordingSurface.attachedSurfaces.single()

        composeRule.runOnIdle {
            assertEquals(1_366 to 768, surface.bufferDimensions())
            remoteWidth.intValue = 1_024
            remoteHeight.intValue = 600
        }

        composeRule.runOnIdle {
            assertEquals(1_024 to 600, surface.bufferDimensions())
            assertSame(surface, recordingSurface.attachedSurfaces.single())
            assertEquals(0, recordingSurface.detachCount)
        }
    }

    @Test
    fun rapidDirectTapsUseTheirOwnCoordinatesAndPreserveDoubleClicks() {
        renderViewport(PointerMode.Direct)
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput {
            click(Offset(centerX * 0.6f, centerY))
            advanceEventTime(110)
            click(Offset(centerX * 1.4f, centerY))
            advanceEventTime(110)
            click(Offset(centerX * 1.4f, centerY))
        }
        composeRule.runOnIdle {
            assertEquals(3, input.absoluteMoves.size)
            assertTrue(input.absoluteMoves[0].first < HID_ABSOLUTE_MIDPOINT)
            assertTrue(input.absoluteMoves[1].first > HID_ABSOLUTE_MIDPOINT)
            assertEquals(input.absoluteMoves[1], input.absoluteMoves[2])
            assertEquals(List(3) { leftClick }.flatten(), input.mouseButtonEvents)
        }
    }

    @Test
    fun directDragRejectsLetterboxStartsAndReleasesOnCancellation() {
        renderViewport(PointerMode.Direct, modifier = Modifier.requiredSize(280.dp, 280.dp))
        val layer = composeRule.onNodeWithTag("remote-input-layer")
        layer.performTouchInput {
            // Start two pixels outside the fitted 16:9 image, then cross touch slop inside it.
            down(Offset(centerX, centerY - width * 9f / 32f - 2f))
            moveTo(center)
            moveTo(Offset(centerX * 1.5f, centerY))
            up()
        }
        composeRule.runOnIdle {
            assertTrue(input.mouseButtonEvents.isEmpty())
            assertTrue(input.absoluteMoves.isEmpty())
        }
        layer.performTouchInput {
            down(center)
            moveTo(Offset(centerX * 1.5f, centerY))
            moveTo(Offset(centerX * 1.7f, centerY))
            cancel()
        }
        composeRule.runOnIdle {
            assertTrue(input.absoluteMoves.size >= 2)
            assertEquals(leftClick, input.mouseButtonEvents)
        }
    }

    @Test
    fun trackpadTapAndLongPressSendExactlyOneClickEach() {
        renderViewport()
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(leftClick, input.mouseButtonEvents) }
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput { longClick() }
        composeRule.runOnIdle {
            assertEquals(
                leftClick + listOf(MouseButton.Right to true, MouseButton.Right to false),
                input.mouseButtonEvents,
            )
            assertTrue(input.absoluteMoves.isEmpty())
        }
    }

    private val leftClick = listOf(MouseButton.Left to true, MouseButton.Left to false)

    private fun renderViewport(
        mode: PointerMode = PointerMode.Trackpad,
        modifier: Modifier = Modifier.fillMaxSize(),
    ) {
        composeRule.setContent {
            NanoKvmTheme {
                RemoteViewport(
                    input = input,
                    videoSurface = videoSurface,
                    remoteWidth = 1_920,
                    remoteHeight = 1_080,
                    videoSurfaceGeneration = 1L,
                    pointerMode = mode,
                    fitRequest = 0,
                    viewNavigationVisible = mode != PointerMode.Direct,
                    modifier = modifier,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun performCustomAction(tag: String, @StringRes labelResource: Int) {
        val label = composeRule.activity.getString(labelResource)
        val actions = composeRule.onNodeWithTag(tag)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        val requestedAction = actions.firstOrNull { it.label == label }
        assertNotNull("Expected accessibility action '$label' on '$tag'", requestedAction)

        var actionResult = false
        composeRule.runOnIdle { actionResult = requestedAction!!.action() }
        assertTrue("Accessibility action '$label' should succeed", actionResult)
        composeRule.waitForIdle()
    }

    private fun tapRemoteInputCentre() {
        val moveCountBeforeTap = input.absoluteMoves.size
        composeRule.onNodeWithTag("remote-input-layer").performTouchInput {
            click(Offset(centerX, centerY))
        }
        composeRule.runOnIdle { assertEquals(moveCountBeforeTap + 1, input.absoluteMoves.size) }
    }

    private fun viewNavigationPanelBounds(): Rect = composeRule
        .onNodeWithTag("view-navigation-panel")
        .fetchSemanticsNode()
        .boundsInRoot
}

private class RecordingRemoteInputSink : RemoteInputSink {
    val absoluteMoves = mutableListOf<Pair<Int, Int>>()
    val relativeMoves = mutableListOf<Pair<Int, Int>>()
    val mouseButtonEvents = mutableListOf<Pair<MouseButton, Boolean>>()
    val verticalScrollSteps = mutableListOf<Int>()
    val horizontalScrollSteps = mutableListOf<Int>()

    override fun moveAbsolute(x: Int, y: Int, buttons: Set<MouseButton>) {
        absoluteMoves += x to y
    }

    override fun moveRelative(deltaX: Int, deltaY: Int, buttons: Set<MouseButton>) {
        relativeMoves += deltaX to deltaY
    }

    override fun mouseButton(button: MouseButton, pressed: Boolean) {
        mouseButtonEvents += button to pressed
    }

    override fun scrollWheel(steps: Int) {
        verticalScrollSteps += steps
    }

    override fun scrollHorizontal(steps: Int) {
        horizontalScrollSteps += steps
    }

    override fun typeCommittedText(text: String, layout: KeyboardLayout) = Unit

    override fun key(key: RemoteKey, pressed: Boolean) = Unit

    override fun releaseAllInput() = Unit
}

private const val HID_ABSOLUTE_MIDPOINT = 16_384

private class NoOpVideoSurfaceSink : VideoSurfaceSink {
    override fun attachVideoSurface(surface: Surface) = Unit

    override fun detachVideoSurface(surface: Surface) = Unit
}

private class RecordingVideoSurfaceSink : VideoSurfaceSink {
    val attachedSurfaces = mutableListOf<Surface>()
    var detachCount = 0

    override fun attachVideoSurface(surface: Surface) {
        attachedSurfaces += surface
    }

    override fun detachVideoSurface(surface: Surface) {
        detachCount += 1
    }
}

private fun Surface.bufferDimensions(): Pair<Int, Int> {
    val canvas = lockCanvas(null)
    return try {
        canvas.width to canvas.height
    } finally {
        unlockCanvasAndPost(canvas)
    }
}
