package com.example.a_nvr

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.ImageView

internal object SnapshotZoomPolicy {
    fun scale(current: Float, factor: Float): Float =
        if (!factor.isFinite() || factor <= 0f) current
        else (current * factor).coerceIn(1f, 4f)

    fun translation(value: Float, dimension: Int, scale: Float): Float {
        val bound = dimension * (scale - 1f) / 2f
        return value.coerceIn(-bound, bound)
    }
}

/** Pinch, drag and double-tap zoom for the one leased private JPEG. */
internal class ZoomableSnapshotImageView(context: Context) : ImageView(context) {
    private val scaler = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }
        })
    private val gestures = GestureDetector(context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(event: MotionEvent): Boolean = true
            override fun onDoubleTap(event: MotionEvent): Boolean {
                if (scaleX > 1f) resetZoom()
                else zoomBy(2f, event.x, event.y)
                return true
            }
            override fun onScroll(first: MotionEvent?, second: MotionEvent,
                distanceX: Float, distanceY: Float): Boolean {
                if (scaleX <= 1f) return false
                panBy(-distanceX, -distanceY)
                return true
            }
        })

    init {
        scaleType = ScaleType.FIT_CENTER
        contentDescription = "Zoomable private camera image"
        isClickable = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaler.onTouchEvent(event)
        gestures.onTouchEvent(event)
        return true
    }

    fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
        val previous = scaleX
        val next = SnapshotZoomPolicy.scale(previous, factor)
        if (next == 1f) { resetZoom(); return }
        pivotX = width / 2f
        pivotY = height / 2f
        scaleX = next
        scaleY = next
        translationX = SnapshotZoomPolicy.translation(
            translationX + (width / 2f - focusX) * (next - previous), width, next)
        translationY = SnapshotZoomPolicy.translation(
            translationY + (height / 2f - focusY) * (next - previous), height, next)
    }

    fun panBy(dx: Float, dy: Float) {
        translationX = SnapshotZoomPolicy.translation(translationX + dx, width, scaleX)
        translationY = SnapshotZoomPolicy.translation(translationY + dy, height, scaleY)
    }

    fun resetZoom() {
        scaleX = 1f
        scaleY = 1f
        translationX = 0f
        translationY = 0f
        pivotX = width / 2f
        pivotY = height / 2f
    }
}
