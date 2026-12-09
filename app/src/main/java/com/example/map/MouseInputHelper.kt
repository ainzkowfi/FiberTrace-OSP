package com.example.map

import android.content.Context
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PointerIcon
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import kotlin.math.abs

/**
 * Pure input and camera math helpers for external mouse, trackpad, and pointer devices.
 * Enables mouse left-click/drag as a full touch alternative, mouse wheel zoom centered on cursor,
 * right-click quick zoom-out / tilt-drag, and middle-click pan / tilt-reset.
 */
object MouseInputHelper {
    const val DEFAULT_WHEEL_ZOOM_SENSITIVITY = 0.75
    const val MAX_WHEEL_STEP_DELTA = 2.0
    const val MIN_EFFECTIVE_ZOOM_DELTA = 1e-4

    fun isMouseWheelScrollEvent(
        actionMasked: Int,
        source: Int,
        toolType: Int
    ): Boolean {
        if (actionMasked != MotionEvent.ACTION_SCROLL) return false
        val isPointerSource = (source and InputDevice.SOURCE_CLASS_POINTER) != 0 ||
            (source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
            (source and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD ||
            (source and InputDevice.SOURCE_CLASS_TRACKBALL) != 0
        return isPointerSource || toolType == MotionEvent.TOOL_TYPE_MOUSE
    }

    fun isMouseWheelScrollEvent(event: MotionEvent): Boolean {
        val toolType = if (event.pointerCount > 0) event.getToolType(0) else MotionEvent.TOOL_TYPE_UNKNOWN
        return isMouseWheelScrollEvent(event.actionMasked, event.source, toolType)
    }

    fun isMousePointerEvent(event: MotionEvent): Boolean {
        val toolType = if (event.pointerCount > 0) event.getToolType(0) else MotionEvent.TOOL_TYPE_UNKNOWN
        return toolType == MotionEvent.TOOL_TYPE_MOUSE ||
            (event.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
    }

    fun isNonPrimaryMouseButtonPressed(toolType: Int, buttonState: Int): Boolean {
        if (toolType != MotionEvent.TOOL_TYPE_MOUSE && buttonState == 0) return false
        val nonPrimaryMask = MotionEvent.BUTTON_SECONDARY or MotionEvent.BUTTON_TERTIARY
        return (buttonState and nonPrimaryMask) != 0
    }

    fun isNonPrimaryMouseButtonPressed(event: MotionEvent): Boolean {
        val toolType = if (event.pointerCount > 0) event.getToolType(0) else MotionEvent.TOOL_TYPE_UNKNOWN
        return isNonPrimaryMouseButtonPressed(toolType, event.buttonState)
    }

    /**
     * Computes a clamped zoom delta for a mouse scroll event. Returns null if the change
     * is zero or the map is already at the requested min/max zoom boundary.
     */
    fun resolveWheelZoomStep(
        vScroll: Float,
        scrollFallback: Float,
        currentZoom: Double,
        minZoom: Double,
        maxZoom: Double,
        sensitivity: Double = DEFAULT_WHEEL_ZOOM_SENSITIVITY
    ): Double? {
        val axisValue = if (vScroll != 0f) vScroll else scrollFallback
        if (axisValue == 0f || axisValue.isNaN()) return null
        val safeMin = minOf(minZoom, maxZoom)
        val safeMax = maxOf(minZoom, maxZoom)
        val rawDelta = (axisValue.toDouble() * sensitivity)
            .coerceIn(-MAX_WHEEL_STEP_DELTA, MAX_WHEEL_STEP_DELTA)
        val targetZoom = (currentZoom + rawDelta).coerceIn(safeMin, safeMax)
        val clampedDelta = targetZoom - currentZoom
        return if (abs(clampedDelta) < MIN_EFFECTIVE_ZOOM_DELTA) null else clampedDelta
    }

    /**
     * Computes a bounded camera zoom-out delta (e.g., for right-click quick zoom-out
     * as a single-button touch alternative to two-finger tap).
     */
    fun resolveQuickZoomStep(
        step: Double,
        currentZoom: Double,
        minZoom: Double,
        maxZoom: Double
    ): Double? {
        val safeMin = minOf(minZoom, maxZoom)
        val safeMax = maxOf(minZoom, maxZoom)
        val targetZoom = (currentZoom + step).coerceIn(safeMin, safeMax)
        val clampedDelta = targetZoom - currentZoom
        return if (abs(clampedDelta) < MIN_EFFECTIVE_ZOOM_DELTA) null else clampedDelta
    }

    /**
     * Converts vertical right-button drag distance into camera pitch/tilt (degrees).
     * Dragging upward increases tilt; dragging downward flattens back toward 0 deg.
     */
    fun calculateNextTiltDegrees(
        deltaY: Float,
        currentTilt: Double,
        sensitivityDegPerPx: Double = 0.22,
        minTilt: Double = 0.0,
        maxTilt: Double = 60.0
    ): Double {
        return (currentTilt - deltaY * sensitivityDegPerPx).coerceIn(minTilt, maxTilt)
    }
}

/**
 * MapView subclass that intercepts generic pointer events (mouse wheel scroll & hover) before
 * internal GL/Texture surface children can consume or drop them, and resolves native cursor icons.
 */
class MouseAwareMapView(
    context: Context,
    options: MapLibreMapOptions
) : MapView(context, options) {

    var onGenericMotionHandler: ((MotionEvent) -> Boolean)? = null
    var onHoverPositionChanged: ((Float, Float) -> Unit)? = null
    var onResolvePointerIconType: ((Float, Float) -> Int)? = null
    var lastWheelHandledEventTime: Long = -1L

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
            event.actionMasked == MotionEvent.ACTION_HOVER_ENTER
        ) {
            if (!hasFocus()) requestFocus()
            onHoverPositionChanged?.invoke(event.x, event.y)
        } else if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
            onHoverPositionChanged?.invoke(-1f, -1f)
        }
        if (onGenericMotionHandler?.invoke(event) == true) {
            lastWheelHandledEventTime = event.eventTime
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val resolver = onResolvePointerIconType
            if (resolver != null && pointerIndex in 0 until event.pointerCount) {
                val iconType = resolver(event.getX(pointerIndex), event.getY(pointerIndex))
                return PointerIcon.getSystemIcon(context, iconType)
            }
        }
        return super.onResolvePointerIcon(event, pointerIndex)
    }
}
