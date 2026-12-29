package com.tutar.viewer.math

import kotlin.math.max
import kotlin.math.min

data class BoxSize(val width: Float, val height: Float)

/** Size and position rules that keep a container, and so its buttons, on screen. */
class ContainerBounds(
    private val minWidth: Float,
    private val minHeight: Float,
) {
    var canvasWidth = 0f
        private set
    var canvasHeight = 0f
        private set

    fun setCanvas(width: Float, height: Float) {
        canvasWidth = width
        canvasHeight = height
    }

    /**
     * [width] x [height] scaled by [factor], keeping its shape unless a side reaches the minimum.
     * No side ends up below the minimum or larger than the canvas.
     */
    fun resize(width: Float, height: Float, factor: Float): BoxSize {
        val largest = minOf(factor, canvasWidth / width, canvasHeight / height)
        val scale = max(largest, minWidth / width)
        val newWidth = width * scale
        val newHeight = min(height * scale, max(canvasHeight, minHeight))
        return BoxSize(newWidth, max(newHeight, minHeight))
    }

    fun clampX(x: Float, width: Float) = x.coerceIn(0f, range(canvasWidth, width))

    fun clampY(y: Float, height: Float) = y.coerceIn(0f, range(canvasHeight, height))

    /** Position as a fraction of the room there is to move in. */
    fun relativeX(x: Float, width: Float) = fraction(x, range(canvasWidth, width))

    fun relativeY(y: Float, height: Float) = fraction(y, range(canvasHeight, height))

    fun absoluteX(fraction: Float, width: Float) = fraction * range(canvasWidth, width)

    fun absoluteY(fraction: Float, height: Float) = fraction * range(canvasHeight, height)

    private fun range(canvas: Float, size: Float) = (canvas - size).coerceAtLeast(0f)

    private fun fraction(value: Float, range: Float) = if (range > 0f) value / range else 0f
}
