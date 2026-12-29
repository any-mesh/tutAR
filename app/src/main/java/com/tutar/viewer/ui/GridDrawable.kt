package com.tutar.viewer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.tutar.viewer.R

/** The cutting-mat background: a flat colour with thin grid lines. */
class GridDrawable(context: Context) : Drawable() {
    private val mat = context.getColor(R.color.mat)
    private val line = Paint().apply { color = context.getColor(R.color.mat_line) }
    private val spacing = 39 * context.resources.displayMetrics.density
    private val thickness = context.resources.displayMetrics.density

    override fun draw(canvas: Canvas) {
        canvas.drawColor(mat)
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        var x = spacing - thickness
        while (x < width) {
            canvas.drawRect(x, 0f, x + thickness, height, line)
            x += spacing
        }
        var y = spacing - thickness
        while (y < height) {
            canvas.drawRect(0f, y, width, y + thickness, line)
            y += spacing
        }
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
