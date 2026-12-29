package com.tutar.viewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.tutar.viewer.ModelCatalog
import com.tutar.viewer.gesture.GestureRouter
import com.tutar.viewer.gesture.Mode
import com.tutar.viewer.math.BoxSize
import com.tutar.viewer.math.ContainerBounds
import kotlin.math.hypot

/**
 * The full-screen area holding the model containers. It receives every touch itself, so the second
 * finger of a pinch may land outside a small container.
 */
class CanvasLayout(context: Context) : FrameLayout(context) {

    var onContainerCountChanged: (Int) -> Unit = {}
    var onDraggingChanged: (Boolean) -> Unit = {}

    val modelsOnScreen: Set<ModelCatalog> get() = containers.mapTo(HashSet()) { it.model }

    private val bounds = ContainerBounds(
        minWidth = dp(ModelContainerView.MIN_WIDTH_DP).toFloat(),
        minHeight = dp(ModelContainerView.MIN_HEIGHT_DP).toFloat(),
    )
    private val router = GestureRouter()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val containers = ArrayList<ModelContainerView>()
    private var touched: ModelContainerView? = null
    private var downX = 0f
    private var downY = 0f
    private var downMode = Mode.NORMAL
    private var dragging = false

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
            endGesture()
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

    /** Two columns and three rows fit on a phone, so the first models do not overlap. */
    private fun startingSize(gap: Float): BoxSize {
        val width = minOf((bounds.canvasWidth - gap * 3) / 2, dp(MAX_START_WIDTH_DP).toFloat())
        val height = minOf(width * START_SHAPE, (bounds.canvasHeight - gap * 4) / 3)
        return bounds.resize(width, height, 1f)
    }

    /** The grid position that overlaps existing containers the least. */
    private fun freeSlot(size: BoxSize, gap: Float): Pair<Float, Float> {
        val columns = ((bounds.canvasWidth - gap) / (size.width + gap)).toInt().coerceAtLeast(1)
        val rows = Math.ceil((bounds.canvasHeight / (size.height + gap)).toDouble()).toInt().coerceAtLeast(1)
        // Spread the columns across the canvas when there is width to spare.
        val columnGap = ((bounds.canvasWidth - columns * size.width) / (columns + 1)).coerceAtLeast(0f)
        return (0 until rows * columns)
            .map { slot ->
                val x = bounds.clampX(columnGap + slot % columns * (size.width + columnGap), size.width)
                val y = bounds.clampY(gap + slot / columns * (size.height + gap), size.height)
                x to y
            }
            .minBy { (x, y) -> containers.sumOf { overlap(it, x, y, size).toDouble() } }
    }

    private fun overlap(other: ModelContainerView, x: Float, y: Float, size: BoxSize): Float {
        val w = minOf(x + size.width, other.translationX + other.boxWidth) - maxOf(x, other.translationX)
        val h = minOf(y + size.height, other.translationY + other.boxHeight) - maxOf(y, other.translationY)
        return w.coerceAtLeast(0f) * h.coerceAtLeast(0f)
    }

    // --- Touch ---

    /**
     * Touches on the button bar go to its buttons until they turn into a drag or a pinch. Everything
     * else is handled here from the first event, with no slop to wait for.
     */
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                val container = containerAt(event.x, event.y) ?: return false
                touched = container
                // The mode is read now, as the first finger lands, and holds for the whole gesture.
                downMode = container.mode
                raise(container)
                if (isOnButtonBar(container, event.y)) return false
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
            // A press on a button bar's empty space reaches here because no button wanted it.
            if (touched == null || containerAt(event.x, event.y) == null) return false
            startGesture(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> syncPointers(event, lifted = -1)
            MotionEvent.ACTION_POINTER_UP -> syncPointers(event, lifted = event.actionIndex)
            MotionEvent.ACTION_MOVE -> {
                if (hypot(event.x - downX, event.y - downY) > touchSlop) setDragging(true)
                if (event.pointerCount >= 2) {
                    router.onMove(event.getX(0), event.getY(0), event.getX(1), event.getY(1))
                } else {
                    router.onMove(event.x, event.y)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endGesture()
        }
        return true
    }

    private fun startGesture(event: MotionEvent) {
        router.begin(touched ?: return, downMode)
        syncPointers(event, lifted = -1)
    }

    private fun endGesture() {
        router.end()
        touched = null
        setDragging(false)
    }

    private fun setDragging(value: Boolean) {
        if (dragging == value) return
        dragging = value
        onDraggingChanged(value)
    }

    private fun isOnButtonBar(container: ModelContainerView, y: Float): Boolean {
        val barTop = container.translationY + container.boxHeight -
            dp(ModelContainerView.BAR_DP) - ModelContainerView.EDGE_DP * resources.displayMetrics.density
        return y >= barTop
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

    private companion object {
        const val MAX_START_WIDTH_DP = 210
        /** Height over width of a new container. */
        const val START_SHAPE = 1.24f
    }
}
