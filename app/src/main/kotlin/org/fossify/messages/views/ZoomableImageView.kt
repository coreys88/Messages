package org.fossify.messages.views

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView

/** An image view that fits its picture to the screen and supports pinch, drag and double-tap zoom. */
class ZoomableImageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatImageView(context, attrs) {

    var onSingleTap: (() -> Unit)? = null

    private val drawMatrix = Matrix()
    private val values = FloatArray(9)
    private var baseScale = 1f
    private val maxZoom = 6f
    private val doubleTapZoom = 2.5f

    init {
        scaleType = ScaleType.MATRIX
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val current = zoom()
            val target = (current * detector.scaleFactor).coerceIn(1f, maxZoom)
            val factor = target / current
            drawMatrix.postScale(factor, factor, detector.focusX, detector.focusY)
            fixBounds()
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (zoom() <= 1.01f) return false
            drawMatrix.postTranslate(-distanceX, -distanceY)
            fixBounds()
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            onSingleTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val current = zoom()
            val target = if (current > 1.01f) 1f else doubleTapZoom
            val factor = target / current
            drawMatrix.postScale(factor, factor, e.x, e.y)
            fixBounds()
            return true
        }
    })

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        fitToView()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitToView()
    }

    /** Zoom relative to the fitted size: 1 means the whole picture fits the screen. */
    private fun zoom(): Float {
        drawMatrix.getValues(values)
        return values[Matrix.MSCALE_X] / baseScale
    }

    private fun fitToView() {
        val d = drawable ?: return
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (width == 0 || height == 0 || dw <= 0f || dh <= 0f) return
        baseScale = minOf(width / dw, height / dh)
        drawMatrix.reset()
        drawMatrix.postScale(baseScale, baseScale)
        drawMatrix.postTranslate((width - dw * baseScale) / 2f, (height - dh * baseScale) / 2f)
        imageMatrix = drawMatrix
    }

    /** Keeps the picture filling the screen when zoomed in, and centred where it's smaller than the screen. */
    private fun fixBounds() {
        val d = drawable ?: return
        val rect = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        drawMatrix.mapRect(rect)
        val dx = when {
            rect.width() <= width -> (width - rect.width()) / 2f - rect.left
            rect.left > 0f -> -rect.left
            rect.right < width -> width - rect.right
            else -> 0f
        }
        val dy = when {
            rect.height() <= height -> (height - rect.height()) / 2f - rect.top
            rect.top > 0f -> -rect.top
            rect.bottom < height -> height - rect.bottom
            else -> 0f
        }
        drawMatrix.postTranslate(dx, dy)
        imageMatrix = drawMatrix
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) gestureDetector.onTouchEvent(event)
        return true
    }
}
