package com.tutar.viewer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import com.tutar.viewer.R
import com.tutar.viewer.math.LabelLayout

/** Draws part labels and their connector lines over the 3D view. Drawing allocates nothing. */
class LabelOverlayView(context: Context) : View(context) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, resources.displayMetrics)
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.label_background) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.accent)
        strokeWidth = resources.displayMetrics.density * 1.25f
    }
    private val padding = dp(4).toFloat()
    private val boxHeight = textPaint.fontMetrics.run { descent - ascent } + dp(2)
    private val baseline = dp(1) - textPaint.fontMetrics.ascent
    private val dotRadius = dp(2).toFloat()
    private val corner = dp(3).toFloat()

    private var texts: Array<String> = emptyArray()
    private var boxWidths = FloatArray(0)
    private var fractions = FloatArray(0)
    private var pixels = FloatArray(0)
    private var layout: LabelLayout? = null
    private var hasAnchors = false

    @Volatile
    private var frames: LabelFrameQueue? = null

    private val showLatest = Runnable {
        if (frames?.takeLatest(fractions) == true) onAnchorsChanged()
    }

    fun setLabels(labels: List<String>) {
        texts = labels.toTypedArray()
        boxWidths = FloatArray(texts.size) { textPaint.measureText(texts[it]) + 2 * padding }
        fractions = FloatArray(texts.size * 2)
        pixels = FloatArray(texts.size * 2)
        layout = LabelLayout(boxWidths, boxHeight, connector = dp(14).toFloat(), gap = dp(1).toFloat())
        frames = LabelFrameQueue(texts.size * 2)
    }

    /**
     * Render thread. Normally [onFrameShown] picks the positions up; the delayed task covers the
     * last frame of a movement, in case the surface dropped a frame or did not report it.
     */
    fun onFrameSubmitted(anchors: FloatArray) {
        frames?.push(anchors)
        removeCallbacks(showLatest)
        postDelayed(showLatest, SETTLE_MILLIS)
    }

    /** UI thread, called while the parent is drawing the 3D view beneath this one. */
    fun onFrameShown() {
        if (frames?.takeNext(fractions) == true) onAnchorsChanged()
    }

    private fun onAnchorsChanged() {
        hasAnchors = true
        if (visibility == VISIBLE) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val layout = layout ?: return
        if (!hasAnchors) return
        for (i in texts.indices) {
            pixels[i * 2] = fractions[i * 2] * width
            pixels[i * 2 + 1] = fractions[i * 2 + 1] * height
        }
        layout.arrange(pixels, width.toFloat(), height.toFloat())

        // Lines first, so they never cross over text.
        for (i in texts.indices) if (layout.visible[i]) drawConnector(canvas, layout, i)
        for (i in texts.indices) if (layout.visible[i]) drawLabel(canvas, layout, i)
    }

    private fun drawConnector(canvas: Canvas, layout: LabelLayout, i: Int) {
        val x = pixels[i * 2]
        val y = pixels[i * 2 + 1]
        val endX = if (layout.onRight[i]) layout.left[i] else layout.left[i] + boxWidths[i]
        canvas.drawLine(x, y, endX, layout.top[i] + boxHeight / 2, linePaint)
        canvas.drawCircle(x, y, dotRadius, linePaint)
    }

    private fun drawLabel(canvas: Canvas, layout: LabelLayout, i: Int) {
        val left = layout.left[i]
        val top = layout.top[i]
        canvas.drawRoundRect(left, top, left + boxWidths[i], top + boxHeight, corner, corner, boxPaint)
        canvas.drawText(texts[i], left + padding, top + baseline, textPaint)
    }

    private companion object {
        const val SETTLE_MILLIS = 120L
    }
}
