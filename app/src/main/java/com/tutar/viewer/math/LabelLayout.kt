package com.tutar.viewer.math

/**
 * Stacks label tags in two columns. The anchors are split by screen x: the left half get tags on
 * the left edge, the rest on the right. Each column is ordered by y, so connectors do not cross.
 * All storage is allocated up front, so [arrange] can run on every frame.
 */
class LabelLayout(
    private val count: Int,
    private val height: Float,
    /** Smallest distance between the centres of two tags in a column. */
    private val pitch: Float,
    /** How far above its anchor a tag sits when there is room. */
    private val lift: Float,
    /** Gap between a tag and the side of the view. */
    private val margin: Float,
) {
    val left = FloatArray(count)
    val top = FloatArray(count)
    val visible = BooleanArray(count)

    private val byX = IntArray(count) { it }
    private val column = IntArray(count)

    /** [anchors] holds x, y pairs in pixels. Labels whose anchor is outside the view are hidden. */
    fun arrange(anchors: FloatArray, widths: FloatArray, viewWidth: Float, viewHeight: Float) {
        sort(byX, count, anchors, 0)
        var shown = 0
        for (i in 0 until count) {
            // NaN anchors (behind the camera) fail these range checks too.
            visible[i] = anchors[i * 2] in 0f..viewWidth && anchors[i * 2 + 1] in 0f..viewHeight
            if (visible[i]) shown++
        }
        arrangeColumn(anchors, widths, viewWidth, viewHeight, 0, shown / 2, onRight = false)
        arrangeColumn(anchors, widths, viewWidth, viewHeight, shown / 2, shown, onRight = true)
    }

    /** Lays out the visible labels ranked [from] until [to] by x. */
    private fun arrangeColumn(
        anchors: FloatArray, widths: FloatArray, viewWidth: Float, viewHeight: Float,
        from: Int, to: Int, onRight: Boolean,
    ) {
        var size = 0
        var rank = 0
        for (label in byX) {
            if (!visible[label]) continue
            if (rank >= from && rank < to) column[size++] = label
            rank++
        }
        if (size == 0) return
        sort(column, size, anchors, 1)

        val first = height / 2
        val last = (viewHeight - height / 2).coerceAtLeast(first)
        // A column too tall for the view closes up evenly rather than running off it.
        val step = if (size > 1) minOf(pitch, (last - first) / (size - 1)) else pitch

        var next = first
        for (i in 0 until size) {
            val label = column[i]
            val centre = maxOf(next, anchors[label * 2 + 1] - lift)
            top[label] = centre
            next = centre + step
        }
        var limit = last
        for (i in size - 1 downTo 0) {
            val label = column[i]
            val centre = minOf(top[label], limit)
            limit = centre - step
            top[label] = centre - height / 2
            left[label] = if (onRight) viewWidth - widths[label] - margin else margin
        }
    }

    /** Insertion sort by x (axis 0) or y (axis 1): allocation-free and nearly linear between frames. */
    private fun sort(order: IntArray, size: Int, anchors: FloatArray, axis: Int) {
        for (i in 1 until size) {
            val label = order[i]
            val key = anchors[label * 2 + axis]
            var j = i - 1
            while (j >= 0 && anchors[order[j] * 2 + axis] > key) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = label
        }
    }
}
