package com.tutar.viewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.tutar.viewer.gesture.GestureRouter
import com.tutar.viewer.math.ContainerBounds
import kotlin.math.hypot

/**
 * The full-screen area holding the model containers. It receives every touch itself, so the second
 * finger of a pinch may land outside a small container.
 */
class CanvasLayout(context: Context) : FrameLayout(context) {

    var onContainerCountChanged: (Int) -> Unit = {}

    private val bounds = ContainerBounds(
        toolbarHeight = dp(ModelContainerView.TOOLBAR_DP).toFloat(),
        minSize = dp(ModelContainerView.MIN_SIZE_DP).toFloat(),
    )
    private val router = GestureRouter()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val containers = ArrayList<ModelContainerView>()
    private var touched: ModelContainerView? = null
    private var downX = 0f
    private var downY = 0f

    init {
        // All fingers belong to one gesture on one container.
        isMotionEventSplittingEnabled = false
    }

    fun add(container: ModelContainerView) {
        val gap = dp(8).toFloat()
        val size = startingSize(gap)
        val slot = freeSlot(size, gap)
        container.place(bounds, slot.first, slot.second, size)
        containers += container
        addView(container)
        onContainerCountChanged(containers.size)
    }

    fun close(container: ModelContainerView) {
        if (!containers.remove(container)) return
        if (touched === container) {
            router.end()
            touched = null
        }
        container.close()
        removeView(container)
        onContainerCountChanged(containers.size)
    }

    fun closeAll() = containers.toList().forEach(::close)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        containers.forEach { it.rememberPosition() }
        bounds.setCanvas(w.toFloat(), h.toFloat())
        // Layout requests made during a layout pass are dropped, so reposition afterwards.
        post { containers.forEach { it.restorePosition() } }
    }

    /** Two columns and three rows fit on screen, so the first six models do not overlap. */
    private fun startingSize(gap: Float): Float {
        val byWidth = (bounds.canvasWidth - gap * 3) / 2
        val byHeight = (bounds.canvasHeight - gap * 3) / 3 - bounds.toolbarHeight
        return bounds.clampSize(minOf(byWidth, byHeight))
    }

    /** The grid position that overlaps existing containers the least. */
    private fun freeSlot(size: Float, gap: Float): Pair<Float, Float> {
        val fullHeight = size + dp(ModelContainerView.TOOLBAR_DP)
        val columns = ((bounds.canvasWidth - gap) / (size + gap)).toInt().coerceAtLeast(1)
        val rows = Math.ceil((bounds.canvasHeight / (fullHeight + gap)).toDouble()).toInt().coerceAtLeast(1)
        return (0 until rows * columns)
            .map { slot ->
                val x = bounds.clampX(gap + slot % columns * (size + gap), size)
                val y = bounds.clampY(gap + slot / columns * (fullHeight + gap), size)
                x to y
            }
            .minBy { (x, y) -> containers.sumOf { overlap(it, x, y, size, fullHeight).toDouble() } }
    }

    private fun overlap(other: ModelContainerView, x: Float, y: Float, width: Float, height: Float): Float {
        val otherHeight = other.contentSize + dp(ModelContainerView.TOOLBAR_DP)
        val w = minOf(x + width, other.translationX + other.contentSize) - maxOf(x, other.translationX)
        val h = minOf(y + height, other.translationY + otherHeight) - maxOf(y, other.translationY)
        return w.coerceAtLeast(0f) * h.coerceAtLeast(0f)
    }

    // --- Touch ---

    /**
     * Touches on the toolbar go to its buttons until they turn into a drag or a pinch. Everything
     * else is handled here from the first event, with no slop to wait for.
     */
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                val container = containerAt(event.x, event.y) ?: return false
                touched = container
                raise(container)
                if (event.y - container.translationY < bounds.toolbarHeight) return false
                startGesture(event)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (touched != null) {
                startGesture(event)
                return true
            }
            MotionEvent.ACTION_MOVE ->
                if (touched != null && hypot(event.x - downX, event.y - downY) > touchSlop) {
                    startGesture(event)
                    return true
                }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility") // Clicks belong to the toolbar buttons.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !router.isActive) {
            // A press on a toolbar's empty space reaches here because no button wanted it.
            if (touched == null || containerAt(event.x, event.y) == null) return false
            startGesture(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> syncPointers(event, lifted = -1)
            MotionEvent.ACTION_POINTER_UP -> syncPointers(event, lifted = event.actionIndex)
            MotionEvent.ACTION_MOVE ->
                if (event.pointerCount >= 2) {
                    router.onMove(event.getX(0), event.getY(0), event.getX(1), event.getY(1))
                } else {
                    router.onMove(event.x, event.y)
                }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                router.end()
                touched = null
            }
        }
        return true
    }

    private fun startGesture(event: MotionEvent) {
        router.begin(touched ?: return)
        syncPointers(event, lifted = -1)
    }

    /** Re-anchors the gesture on the fingers that remain down. */
    private fun syncPointers(event: MotionEvent, lifted: Int) {
        val first = if (lifted == 0) 1 else 0
        val count = if (lifted >= 0) event.pointerCount - 1 else event.pointerCount
        if (count >= 2) {
            val second = if (lifted == first + 1) first + 2 else first + 1
            router.onPointersChanged(
                count, event.getX(first), event.getY(first), event.getX(second), event.getY(second),
            )
        } else {
            router.onPointersChanged(count, event.getX(first), event.getY(first))
        }
    }

    private fun containerAt(x: Float, y: Float): ModelContainerView? = containers.lastOrNull {
        x >= it.translationX && x < it.translationX + it.width &&
            y >= it.translationY && y < it.translationY + it.height
    }

    private fun raise(container: ModelContainerView) {
        if (containers.last() === container) return
        containers.remove(container)
        containers.add(container)
        container.bringToFront()
    }
}
