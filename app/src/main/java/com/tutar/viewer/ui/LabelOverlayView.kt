package com.tutar.viewer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import com.tutar.viewer.R
import com.tutar.viewer.math.LabelLayout
import kotlin.math.max
import kotlin.math.min

/** Draws part labels and their connector lines over the 3D view. Drawing allocates nothing. */
class LabelOverlayView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.white)
        typeface = Fonts.of(context).label
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
    }
    private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.ink) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.ink)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.white) }

    private val padding = 6 * density
    private val tagHeight = max(22 * density, textPaint.fontMetrics.run { descent - ascent })
    private val baseline = textPaint.fontMetrics.run { (tagHeight - ascent - descent) / 2 }
    private val dotRadius = 3.5f * density
    private val corner = 4 * density
    private val margin = 6 * density
    private val ellipsisWidth = textPaint.measureText(ELLIPSIS)

    private var texts: Array<String> = emptyArray()
    private var textWidths = FloatArray(0)
    private var tagWidths = FloatArray(0)

    /** Characters of each label that fit; less than the full length when the view is narrow. */
    private var lengths = IntArray(0)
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
        textWidths = FloatArray(texts.size) { textPaint.measureText(texts[it]) }
        tagWidths = FloatArray(texts.size)
        lengths = IntArray(texts.size)
        fractions = FloatArray(texts.size * 2)
        pixels = FloatArray(texts.size * 2)
        layout = LabelLayout(texts.size, tagHeight, 27 * density, 14 * density, margin)
        frames = LabelFrameQueue(texts.size * 2)
        fitTags()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = fitTags()

    /** Keeps each tag within its half of the view, so the two columns cannot collide. */
    private fun fitTags() {
        val widest = width / 2f - margin - density
        for (i in texts.indices) {
            tagWidths[i] = min(textWidths[i] + 2 * padding, max(widest, 0f))
            lengths[i] = if (textWidths[i] + 2 * padding <= widest) {
                texts[i].length
            } else {
                val room = max(widest - 2 * padding - ellipsisWidth, 0f)
                textPaint.breakText(texts[i], true, room, null)
            }
        }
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
        layout.arrange(pixels, tagWidths, width.toFloat(), height.toFloat())

        // Lines first, then dots, then tags, so nothing is drawn across text.
        for (i in texts.indices) if (layout.visible[i]) drawConnector(canvas, layout, i)
        for (i in texts.indices) if (layout.visible[i]) drawDot(canvas, i)
        for (i in texts.indices) if (layout.visible[i]) drawTag(canvas, layout, i)
    }

    private fun drawConnector(canvas: Canvas, layout: LabelLayout, i: Int) {
        val x = pixels[i * 2]
        val endX = x.coerceIn(layout.left[i], layout.left[i] + tagWidths[i])
        canvas.drawLine(x, pixels[i * 2 + 1], endX, layout.top[i] + tagHeight / 2, linePaint)
    }

    private fun drawDot(canvas: Canvas, i: Int) {
        canvas.drawCircle(pixels[i * 2], pixels[i * 2 + 1], dotRadius, dotPaint)
        canvas.drawCircle(pixels[i * 2], pixels[i * 2 + 1], dotRadius, linePaint)
    }

    private fun drawTag(canvas: Canvas, layout: LabelLayout, i: Int) {
        val left = layout.left[i]
        val top = layout.top[i]
        canvas.drawRoundRect(left, top, left + tagWidths[i], top + tagHeight, corner, corner, tagPaint)
        val text = texts[i]
        val x = left + padding
        canvas.drawText(text, 0, lengths[i], x, top + baseline, textPaint)
        if (lengths[i] < text.length) {
            val end = x + textPaint.measureText(text, 0, lengths[i])
            canvas.drawText(ELLIPSIS, end, top + baseline, textPaint)
        }
    }

    private companion object {
        const val SETTLE_MILLIS = 120L
        const val ELLIPSIS = "…"
    }
}
