package com.tutar.viewer.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureRouterTest {

    private class FakeTarget(override var mode: Mode) : GestureTarget {
        val calls = ArrayList<String>()
        override fun moveBy(dx: Float, dy: Float) { calls += "move $dx $dy" }
        override fun resizeBy(factor: Float) { calls += "resize $factor" }
        override fun rotateBy(dx: Float, dy: Float) { calls += "rotate $dx $dy" }
        override fun zoomBy(factor: Float) { calls += "zoom $factor" }
        override fun onGestureEnd() { calls += "end" }
    }

    private val router = GestureRouter()

    private fun begin(mode: Mode) = FakeTarget(mode).also {
        router.begin(it)
        router.onPointersChanged(1, 0f, 0f)
    }

    @Test
    fun `normal mode drags and resizes the container`() {
        val target = begin(Mode.NORMAL)
        router.onMove(5f, 7f)
        router.onPointersChanged(2, 0f, 0f, 100f, 0f)
        router.onMove(0f, 0f, 200f, 0f)
        router.end()
        assertEquals(listOf("move 5.0 7.0", "resize 2.0", "end"), target.calls)
    }

    @Test
    fun `interaction mode rotates and zooms the model`() {
        val target = begin(Mode.INTERACTION)
        router.onMove(5f, 7f)
        router.onPointersChanged(2, 0f, 0f, 100f, 0f)
        router.onMove(0f, 0f, 50f, 0f)
        router.end()
        assertEquals(listOf("rotate 5.0 7.0", "zoom 0.5", "end"), target.calls)
    }

    @Test
    fun `changing mode during a gesture has no effect until the next one`() {
        val target = begin(Mode.NORMAL)
        target.mode = Mode.INTERACTION
        router.onMove(1f, 1f)
        router.begin(target)
        router.onPointersChanged(1, 0f, 0f)
        router.onMove(1f, 1f)
        assertEquals(listOf("move 1.0 1.0", "end", "rotate 1.0 1.0"), target.calls)
    }

    @Test
    fun `lifting one finger after a pinch does not make the container jump`() {
        val target = begin(Mode.NORMAL)
        router.onPointersChanged(2, 0f, 0f, 300f, 0f)
        router.onPointersChanged(1, 300f, 0f)
        router.onMove(301f, 0f)
        assertEquals(listOf("move 1.0 0.0"), target.calls)
    }

    @Test
    fun `fingers that start together do not cause a huge zoom`() {
        val target = begin(Mode.INTERACTION)
        router.onPointersChanged(2, 0f, 0f, 1f, 0f)
        router.onMove(0f, 0f, 200f, 0f)
        assertTrue(target.calls.isEmpty())
    }

    @Test
    fun `nothing happens after the gesture ends`() {
        val target = begin(Mode.NORMAL)
        router.end()
        router.onMove(50f, 50f)
        assertEquals(listOf("end"), target.calls)
        assertFalse(router.isActive)
    }

    @Test
    fun `the mode read at the first touch holds even if the toggle changes`() {
        val target = FakeTarget(Mode.INTERACTION)
        router.begin(target, Mode.NORMAL)
        router.onPointersChanged(1, 0f, 0f)
        router.onMove(10f, 5f)
        assertEquals(listOf("move 10.0 5.0"), target.calls)
    }
}
