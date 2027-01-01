package org.nanokvm.mobile.ui.viewport

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.nanokvm.mobile.data.DEFAULT_QUICK_ZOOM_PERCENT
import org.nanokvm.mobile.data.normalizeQuickZoomPercent

private const val HID_ABSOLUTE_MAX = 32_767f

data class FloatPoint(val x: Float, val y: Float)
data class FloatSize(val width: Float, val height: Float)
data class FloatRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    fun contains(point: FloatPoint): Boolean =
        point.x >= left && point.x <= right && point.y >= top && point.y <= bottom
}

data class RemotePoint(val x: Float, val y: Float) {
    fun toHidAbsolute(remoteWidth: Int, remoteHeight: Int): HidAbsolutePoint {
        val maxX = max(1, remoteWidth - 1)
        val maxY = max(1, remoteHeight - 1)
        return HidAbsolutePoint(
            x = (x.coerceIn(0f, maxX.toFloat()) / maxX * HID_ABSOLUTE_MAX).roundToInt(),
            y = (y.coerceIn(0f, maxY.toFloat()) / maxY * HID_ABSOLUTE_MAX).roundToInt(),
        )
    }
}

data class HidAbsolutePoint(val x: Int, val y: Int)

enum class ViewportScaleMode {
    Fit,
    ActualSize,
    Custom,
    QuickZoom,
}

/**
 * Immutable mapping between a letterboxed remote frame and its local gesture viewport.
 *
 * Fit is recomputed for each viewport, ActualSize maps one remote pixel to one local pixel, and
 * Custom stores an absolute source-pixel-to-local-pixel scale. Keeping Custom absolute prevents a
 * window resize from silently changing the user's selected scale. QuickZoom uses the height of
 * the viewport without the keyboard, even when selected while typing.
 */
data class ViewportTransform(
    val remoteWidth: Int,
    val remoteHeight: Int,
    val viewport: FloatSize,
    val scaleMode: ViewportScaleMode = ViewportScaleMode.Fit,
    val customScale: Float = 1f,
    val pan: FloatPoint = FloatPoint(0f, 0f),
    val quickZoomPercent: Int = DEFAULT_QUICK_ZOOM_PERCENT,
    val keyboardScale: Float? = null,
    val unobscuredHeight: Float? = null,
) {
    val fitScale: Float get() = fitScaleForHeight(viewport.height)

    private fun fitScaleForHeight(height: Float): Float = min(
        viewport.width / max(1, remoteWidth),
        height / max(1, remoteHeight),
    ).takeIf { it.isFinite() && it > 0f } ?: 1f

    val minimumCustomScale: Float get() = min(fitScale, ACTUAL_SIZE_SCALE)

    val maximumCustomScale: Float get() = maximumScaleForFit(fitScale)

    private fun maximumScaleForFit(fit: Float): Float = max(
        fit * MAX_FIT_RELATIVE_ZOOM,
        ACTUAL_SIZE_SCALE * MAX_ACTUAL_RELATIVE_ZOOM,
    )

    val contentScale: Float
        get() = when (scaleMode) {
            ViewportScaleMode.Fit -> keyboardScale ?: fitScale
            ViewportScaleMode.QuickZoom -> quickZoomScale
            ViewportScaleMode.ActualSize -> ACTUAL_SIZE_SCALE
            ViewportScaleMode.Custom -> customScale.takeIf { it.isFinite() && it > 0f }
                ?: ACTUAL_SIZE_SCALE
        }

    private val quickZoomScale: Float
        get() {
            val height = unobscuredHeight ?: viewport.height
            val fit = fitScaleForHeight(height)
            val target = height * normalizeQuickZoomPercent(quickZoomPercent) / 100f / remoteHeight
            // A height-bound landscape frame already fills the target. Still offer a useful zoom-in.
            return if ((target - fit) * remoteHeight > 1f) min(target, maximumScaleForFit(fit)) else fit * 1.5f
        }

    val quickZoomReturnsToFit: Boolean get() = scaleMode == ViewportScaleMode.QuickZoom || contentScale >= quickZoomScale

    /** Use spare letterbox space to clear a docked bar without cropping another edge. */
    fun toggleQuickZoom(topInset: Float = 0f, bottomInset: Float = 0f): ViewportTransform {
        if (quickZoomReturnsToFit) return fit()
        val margin = max(0f, (viewport.height - remoteHeight * quickZoomScale) / 2f)
        val shift = max(0f, topInset - margin) - max(0f, bottomInset - margin)
        return copy(
            scaleMode = ViewportScaleMode.QuickZoom,
            keyboardScale = null,
            pan = FloatPoint(0f, if (margin > 0f) shift.coerceIn(-margin, margin) else 0f),
        ).clampPan()
    }

    /** Compatibility value for callers that display zoom relative to the current fit scale. */
    val zoom: Float get() = contentScale / fitScale

    val contentRect: FloatRect
        get() {
            val width = remoteWidth * contentScale
            val height = remoteHeight * contentScale
            val left = (viewport.width - width) / 2f + pan.x
            val top = (viewport.height - height) / 2f + pan.y
            return FloatRect(left, top, left + width, top + height)
        }

    fun screenToRemote(point: FloatPoint): RemotePoint? {
        val rect = contentRect
        if (!rect.contains(point)) return null
        return RemotePoint(
            x = ((point.x - rect.left) / contentScale).coerceIn(0f, remoteWidth.toFloat()),
            y = ((point.y - rect.top) / contentScale).coerceIn(0f, remoteHeight.toFloat()),
        )
    }

    fun remoteToScreen(point: RemotePoint): FloatPoint {
        val rect = contentRect
        return FloatPoint(
            x = rect.left + point.x * contentScale,
            y = rect.top + point.y * contentScale,
        )
    }

    fun fit(): ViewportTransform = copy(
        scaleMode = ViewportScaleMode.Fit,
        keyboardScale = null,
        pan = FloatPoint(0f, 0f),
    )

    fun actualSize(): ViewportTransform = copy(
        scaleMode = ViewportScaleMode.ActualSize,
        keyboardScale = null,
        pan = FloatPoint(0f, 0f),
    ).clampPan()

    fun center(): ViewportTransform = copy(pan = FloatPoint(0f, 0f)).clampPan()

    /** Places the remote top edge within easy view while retaining the current zoom. */
    fun focusTop(): ViewportTransform {
        val clamped = clampPan()
        return clamped.copy(pan = FloatPoint(clamped.pan.x, clamped.verticalPanLimit()))
    }

    /** Places the remote bottom edge within easy view while retaining the current zoom. */
    fun focusBottom(): ViewportTransform {
        val clamped = clampPan()
        return clamped.copy(pan = FloatPoint(clamped.pan.x, -clamped.verticalPanLimit()))
    }

    fun withViewport(size: FloatSize): ViewportTransform = copy(viewport = size).clampPan()

    /** Resizes the local viewport without moving the remote pixel currently at its centre. */
    fun withViewportPreservingCenter(
        size: FloatSize,
        quickZoomPercent: Int = this.quickZoomPercent,
        keyboardVisible: Boolean = false,
        unobscuredHeight: Float? = null,
    ): ViewportTransform {
        val oldCentre = FloatPoint(viewport.width / 2f, viewport.height / 2f)
        // The accessory row and IME change height in separate layout passes.
        // Keep the original height for future double-taps, even after an explicit Fit.
        val sameWidth = size.width == viewport.width
        val holdFit = keyboardVisible && sameWidth && scaleMode == ViewportScaleMode.Fit
        val resized = copy(
            viewport = size,
            quickZoomPercent = quickZoomPercent,
            keyboardScale = if (holdFit) contentScale else null,
            unobscuredHeight = when {
                !keyboardVisible -> null
                unobscuredHeight != null -> unobscuredHeight
                sameWidth -> this.unobscuredHeight ?: viewport.height
                else -> null
            },
        )
        val remoteCentre = screenToRemote(oldCentre) ?: return resized.clampPan()
        val scale = resized.contentScale
        val centredLeft = (size.width - remoteWidth * scale) / 2f
        val centredTop = (size.height - remoteHeight * scale) / 2f
        val centreY = size.height / 2f - centredTop - remoteCentre.y * scale
        // A previous dock offset can push the top out of view when raising the preset to 100%.
        // Preserve free vertical panning for normal resizes, including the keyboard opening.
        val presetChanged = scaleMode == ViewportScaleMode.QuickZoom &&
            this.quickZoomPercent != quickZoomPercent
        val margin = max(0f, centredTop)
        return resized.copy(
            pan = FloatPoint(
                x = size.width / 2f - centredLeft - remoteCentre.x * scale,
                y = if (presetChanged) centreY.coerceIn(-margin, margin) else centreY,
            ),
        ).clampPan()
    }

    /** Minimally moves a recent remote touch into the keyboard-safe centre band. */
    fun revealVertically(
        remote: RemotePoint,
        topFraction: Float = 0.42f,
        bottomFraction: Float = 0.58f,
    ): ViewportTransform {
        require(topFraction in 0f..1f && bottomFraction in topFraction..1f)
        val screen = remoteToScreen(remote)
        val targetY = screen.y.coerceIn(
            viewport.height * topFraction,
            viewport.height * bottomFraction,
        )
        return panBy(FloatPoint(0f, targetY - screen.y))
    }

    fun panBy(delta: FloatPoint): ViewportTransform =
        copy(pan = FloatPoint(pan.x + delta.x, pan.y + delta.y)).clampPan()

    /** Keeps the remote pixel below [focalPoint] stationary while zooming. */
    fun zoomBy(multiplier: Float, focalPoint: FloatPoint): ViewportTransform {
        if (!multiplier.isFinite() || multiplier <= 0f) return this
        val oldRect = contentRect
        val oldRemote = RemotePoint(
            x = (focalPoint.x - oldRect.left) / contentScale,
            y = (focalPoint.y - oldRect.top) / contentScale,
        )
        val newScale = (contentScale * multiplier).coerceIn(
            min(minimumCustomScale, contentScale),
            max(maximumCustomScale, contentScale),
        )
        val centeredLeft = (viewport.width - remoteWidth * newScale) / 2f
        val centeredTop = (viewport.height - remoteHeight * newScale) / 2f
        return copy(
            scaleMode = ViewportScaleMode.Custom,
            keyboardScale = null,
            customScale = newScale,
            pan = FloatPoint(
                focalPoint.x - centeredLeft - oldRemote.x * newScale,
                focalPoint.y - centeredTop - oldRemote.y * newScale,
            ),
        ).clampPan()
    }

    private fun clampPan(): ViewportTransform {
        val effectiveScale = contentScale
        val width = remoteWidth * effectiveScale
        val height = remoteHeight * effectiveScale
        val maxX = max(0f, (width - viewport.width) / 2f)
        val maxY = max(
            0f,
            height / 2f - viewport.height * VERTICAL_EDGE_MARGIN_FRACTION,
        )
        return copy(
            customScale = if (scaleMode == ViewportScaleMode.Custom) {
                effectiveScale
            } else {
                customScale
            },
            pan = FloatPoint(
                x = pan.x.coerceIn(-maxX, maxX),
                y = pan.y.coerceIn(-maxY, maxY),
            ),
        )
    }

    private fun verticalPanLimit(): Float {
        val height = remoteHeight * contentScale
        return max(0f, height / 2f - viewport.height * VERTICAL_EDGE_MARGIN_FRACTION)
    }

    companion object {
        const val ACTUAL_SIZE_SCALE = 1f
        const val MAX_FIT_RELATIVE_ZOOM = 4f
        const val MAX_ACTUAL_RELATIVE_ZOOM = 4f
        private const val VERTICAL_EDGE_MARGIN_FRACTION = 0.08f
        fun fit(remoteWidth: Int, remoteHeight: Int, viewport: FloatSize) = ViewportTransform(
            remoteWidth = max(1, remoteWidth),
            remoteHeight = max(1, remoteHeight),
            viewport = viewport,
        )
    }
}
