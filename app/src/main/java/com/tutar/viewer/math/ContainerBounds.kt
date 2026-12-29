package com.tutar.viewer.math

import kotlin.math.min

/** Size and position rules that keep a container, and so its buttons, on screen. */
class ContainerBounds(
    val toolbarHeight: Float,
    private val minSize: Float,
) {
    var canvasWidth = 0f
        private set
    var canvasHeight = 0f
        private set

    fun setCanvas(width: Float, height: Float) {
        canvasWidth = width
        canvasHeight = height
    }

    /** [size] is the side of the square 3D area; the toolbar sits above it. */
    fun clampSize(size: Float): Float {
        val largest = min(canvasWidth, canvasHeight - toolbarHeight).coerceAtLeast(minSize)
        return size.coerceIn(minSize, largest)
    }

    fun clampX(x: Float, size: Float) = x.coerceIn(0f, rangeX(size))

    fun clampY(y: Float, size: Float) = y.coerceIn(0f, rangeY(size))

    /** Position as a fraction of the room there is to move in. */
    fun relativeX(x: Float, size: Float) = fraction(x, rangeX(size))

    fun relativeY(y: Float, size: Float) = fraction(y, rangeY(size))

    fun absoluteX(fraction: Float, size: Float) = fraction * rangeX(size)

    fun absoluteY(fraction: Float, size: Float) = fraction * rangeY(size)

    private fun rangeX(size: Float) = (canvasWidth - size).coerceAtLeast(0f)

    private fun rangeY(size: Float) = (canvasHeight - toolbarHeight - size).coerceAtLeast(0f)

    private fun fraction(value: Float, range: Float) = if (range > 0f) value / range else 0f
}
