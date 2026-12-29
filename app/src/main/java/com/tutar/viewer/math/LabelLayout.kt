package com.tutar.viewer.math

import kotlin.math.abs

/**
 * Places label boxes beside their anchors without overlaps. All storage is allocated up front, so
 * [arrange] can run on every frame.
 */
class LabelLayout(
    private val widths: FloatArray,
    private val height: Float,
    private val connector: Float,
    private val gap: Float,
) {
    private val count = widths.size
    val left = FloatArray(count)
    val top = FloatArray(count)
    val visible = BooleanArray(count)

    /** Which side of its anchor each label is on. */
    val onRight = BooleanArray(count)

    private val order = IntArray(count) { it }
    private var arrangedOnce = false

    /** [anchors] holds x, y pairs in pixels. Labels whose anchor is outside the view are hidden. */
    fun arrange(anchors: FloatArray, viewWidth: Float, viewHeight: Float) {
        sortByAnchorY(anchors)
        for (position in 0 until count) {
            val label = order[position]
            val x = anchors[label * 2]
            val y = anchors[label * 2 + 1]
            // NaN anchors (behind the camera) fail these range checks too.
            visible[label] = x in 0f..viewWidth && y in 0f..viewHeight
            if (!visible[label]) continue

            placeOnBestSide(position, x, y - height / 2, viewWidth, viewHeight)
        }
        arrangedOnce = true
    }

    /**
     * Picks the side that moves the label least from its ideal spot. Changing sides has to be
     * clearly better, so labels do not flicker between sides while the model turns.
     */
    private fun placeOnBestSide(position: Int, x: Float, wantedTop: Float, viewWidth: Float, viewHeight: Float) {
        val label = order[position]
        val preferRight = if (arrangedOnce) onRight[label] else x >= viewWidth / 2
        val preferredCost = placeOnSide(position, preferRight, x, wantedTop, viewWidth, viewHeight)
        val preferredLeft = left[label]
        val preferredTop = top[label]
        val otherCost = placeOnSide(position, !preferRight, x, wantedTop, viewWidth, viewHeight)
        val margin = if (arrangedOnce) height * SWITCH_MARGIN else 0f
        onRight[label] = if (otherCost < preferredCost - margin) !preferRight else preferRight
        if (onRight[label] == preferRight) {
            left[label] = preferredLeft
            top[label] = preferredTop
        }
    }

    /** Returns how far the label ended up from its ideal spot on that side. */
    private fun placeOnSide(
        position: Int, right: Boolean, x: Float, wantedTop: Float, viewWidth: Float, viewHeight: Float,
    ): Float {
        val label = order[position]
        val wantedLeft = if (right) x + connector else x - connector - widths[label]
        left[label] = wantedLeft.coerceIn(0f, (viewWidth - widths[label]).coerceAtLeast(0f))
        top[label] = nearestFreeTop(position, wantedTop, viewHeight)
        return abs(left[label] - wantedLeft) + abs(top[label] - wantedTop)
    }

    /** The closest spot is either the wanted one or directly above or below a placed label. */
    private fun nearestFreeTop(position: Int, wanted: Float, viewHeight: Float): Float {
        val label = order[position]
        val maxTop = (viewHeight - height).coerceAtLeast(0f)
        val start = wanted.coerceIn(0f, maxTop)
        if (isFree(position, start)) return start

        var best = Float.NaN
        for (i in 0 until position) {
            val other = order[i]
            if (!visible[other] || !overlapsHorizontally(label, other)) continue
            for (direction in -1..1 step 2) {
                val candidate = top[other] + direction * (height + gap)
                if (candidate < 0f || candidate > maxTop || !isFree(position, candidate)) continue
                if (best.isNaN() || abs(candidate - start) < abs(best - start)) best = candidate
            }
        }
        return if (best.isNaN()) start else best
    }

    private fun isFree(position: Int, candidate: Float): Boolean {
        val label = order[position]
        for (i in 0 until position) {
            val other = order[i]
            if (visible[other] && overlapsHorizontally(label, other) &&
                abs(candidate - top[other]) < height + gap - EPSILON
            ) return false
        }
        return true
    }

    private fun overlapsHorizontally(a: Int, b: Int) =
        left[a] < left[b] + widths[b] + gap && left[b] < left[a] + widths[a] + gap

    /** Insertion sort: allocation-free and nearly linear, as the order rarely changes. */
    private fun sortByAnchorY(anchors: FloatArray) {
        for (i in 1 until count) {
            val label = order[i]
            val y = anchors[label * 2 + 1]
            var j = i - 1
            while (j >= 0 && anchors[order[j] * 2 + 1] > y) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = label
        }
    }

    private companion object {
        /** In label heights. */
        const val SWITCH_MARGIN = 1.5f
        const val EPSILON = 0.01f
    }
}
