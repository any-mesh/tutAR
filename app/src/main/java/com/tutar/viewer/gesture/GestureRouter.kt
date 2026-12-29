package com.tutar.viewer.gesture

import kotlin.math.hypot

enum class Mode { NORMAL, INTERACTION }

/** What a gesture can do to a container. Distances are in pixels. */
interface GestureTarget {
    val mode: Mode
    fun moveBy(dx: Float, dy: Float)
    fun resizeBy(factor: Float)
    fun rotateBy(dx: Float, dy: Float)
    fun zoomBy(factor: Float)
    fun onGestureEnd()
}

/**
 * Turns touches into container or model changes.
 *
 * The mode is read once, when the first finger lands, and holds until the gesture ends, so a
 * single gesture can never both move a container and rotate its model.
 */
class GestureRouter {
    private var target: GestureTarget? = null
    private var mode = Mode.NORMAL
    private var pointers = 0
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f

    val isActive get() = target != null

    /** [mode] is the target's mode as it was when the first finger landed. */
    fun begin(target: GestureTarget, mode: Mode = target.mode) {
        end()
        this.target = target
        this.mode = mode
        pointers = 0
    }

    /** Call when a finger lands or lifts. The new positions become the reference, so nothing jumps. */
    fun onPointersChanged(count: Int, x0: Float, y0: Float, x1: Float = 0f, y1: Float = 0f) {
        pointers = count
        lastX = x0
        lastY = y0
        lastSpan = if (count >= 2) hypot(x1 - x0, y1 - y0) else 0f
    }

    fun onMove(x0: Float, y0: Float, x1: Float = 0f, y1: Float = 0f) {
        val target = target ?: return
        if (pointers >= 2) {
            val span = hypot(x1 - x0, y1 - y0)
            if (span < MIN_SPAN) return
            if (lastSpan >= MIN_SPAN) {
                val factor = span / lastSpan
                if (mode == Mode.NORMAL) target.resizeBy(factor) else target.zoomBy(factor)
            }
            lastSpan = span
        } else if (pointers == 1) {
            val dx = x0 - lastX
            val dy = y0 - lastY
            if (mode == Mode.NORMAL) target.moveBy(dx, dy) else target.rotateBy(dx, dy)
        }
        lastX = x0
        lastY = y0
    }

    fun end() {
        val finished = target ?: return
        target = null
        pointers = 0
        finished.onGestureEnd()
    }

    private companion object {
        /** Below this the ratio between two spans is mostly noise. */
        const val MIN_SPAN = 10f
    }
}
