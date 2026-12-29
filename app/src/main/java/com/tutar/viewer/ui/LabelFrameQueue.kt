package com.tutar.viewer.ui

/**
 * Hands label positions from the render thread to the UI thread, paired with the video frame they
 * belong to. A rendered frame reaches the screen slightly after it is submitted; drawing its
 * labels straight away would make them run ahead of the model.
 */
class LabelFrameQueue(anchorValues: Int) {
    private val frames = Array(CAPACITY) { FloatArray(anchorValues) }
    private var first = 0
    private var size = 0

    /** Render thread: a frame with these label positions was submitted. */
    @Synchronized
    fun push(anchors: FloatArray) {
        if (size == CAPACITY) dropOldest()
        anchors.copyInto(frames[(first + size) % CAPACITY])
        size++
    }

    /** UI thread: a new frame is on screen. Returns false if there is nothing new to show. */
    @Synchronized
    fun takeNext(out: FloatArray): Boolean {
        if (size == 0) return false
        // The surface may skip frames when the device is busy; never fall further behind.
        while (size > MAX_IN_FLIGHT) dropOldest()
        frames[first].copyInto(out)
        dropOldest()
        return true
    }

    /** UI thread: rendering has settled, so the last submitted frame is the one on screen. */
    @Synchronized
    fun takeLatest(out: FloatArray): Boolean {
        if (size == 0) return false
        frames[(first + size - 1) % CAPACITY].copyInto(out)
        size = 0
        return true
    }

    private fun dropOldest() {
        first = (first + 1) % CAPACITY
        size--
    }

    private companion object {
        const val CAPACITY = 4
        const val MAX_IN_FLIGHT = 2
    }
}
