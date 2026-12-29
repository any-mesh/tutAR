package com.tutar.viewer.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.tan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelProjectorTest {
    /** 90 degree field of view, camera 5 units back on the z axis. */
    private val projector = LabelProjector().apply {
        val view = DoubleArray(16).also { for (i in 0..3) it[i * 5] = 1.0; it[14] = -5.0 }
        val f = 1 / tan(PI / 4)
        val projection = DoubleArray(16).also {
            it[0] = f; it[5] = f; it[10] = -1.02; it[11] = -1.0; it[14] = -0.2
        }
        setCamera(view, projection)
    }
    private val out = FloatArray(2)

    @Test
    fun `the point the camera looks at is in the middle`() {
        projector.project(0f, 0f, 0f, out, 0)
        assertEquals(0.5f, out[0], 1e-5f)
        assertEquals(0.5f, out[1], 1e-5f)
    }

    @Test
    fun `up in the world is up on screen`() {
        projector.project(5f, 5f, 0f, out, 0)
        assertEquals(1f, out[0], 1e-5f)
        assertEquals(0f, out[1], 1e-5f)
    }

    @Test
    fun `points behind the camera are rejected`() {
        projector.project(0f, 0f, 6f, out, 0)
        assertTrue(out[0].isNaN())
    }
}

class OrbitStateTest {
    private fun transform(m: FloatArray, x: Float, y: Float, z: Float) =
        FloatArray(3) { m[it] * x + m[4 + it] * y + m[8 + it] * z + m[12 + it] }

    @Test
    fun `the model turns about its centre`() {
        val center = floatArrayOf(1f, 2f, 3f)
        val matrix = FloatArray(16)
        OrbitState().apply { rotate(0.7f, 0.2f) }.writeModelMatrix(center, matrix)
        transform(matrix, 1f, 2f, 3f).forEach { assertEquals(0f, it, 1e-5f) }
    }

    @Test
    fun `dragging right moves the front of the model right, dragging down moves it down`() {
        val matrix = FloatArray(16)
        val orbit = OrbitState()
        orbit.writeModelMatrix(FloatArray(3), matrix)
        val before = transform(matrix, 0f, 0f, 1f)
        orbit.rotate(0.1f, 0.1f)
        orbit.writeModelMatrix(FloatArray(3), matrix)
        val after = transform(matrix, 0f, 0f, 1f)
        assertTrue(after[0] > before[0])
        assertTrue(after[1] < before[1])
    }

    @Test
    fun `zoom and pitch stay in range`() {
        val orbit = OrbitState()
        orbit.zoomBy(1000f)
        assertEquals(OrbitState.MAX_ZOOM, orbit.zoom, 0f)
        orbit.zoomBy(0.00001f)
        assertEquals(OrbitState.MIN_ZOOM, orbit.zoom, 0f)
        orbit.rotate(0f, 100f)
        assertEquals(OrbitState.MAX_PITCH, orbit.pitch, 0f)
    }
}

class LabelLayoutTest {
    private val height = 20f

    @Test
    fun `crowded labels do not overlap`() {
        val count = 12
        val layout = LabelLayout(FloatArray(count) { 150f }, height, 20f, 2f)
        val anchors = FloatArray(count * 2) { if (it % 2 == 0) 200f + it else 200f + it * 0.5f }
        layout.arrange(anchors, 400f, 400f)
        for (a in 0 until count) {
            assertTrue(layout.visible[a])
            assertTrue(layout.top[a] >= 0f && layout.top[a] + height <= 400f)
            for (b in 0 until a) {
                val apart = abs(layout.top[a] - layout.top[b]) >= height ||
                    abs(layout.left[a] - layout.left[b]) >= 150f
                assertTrue("labels $a and $b overlap", apart)
            }
        }
    }

    @Test
    fun `labels stay inside the view`() {
        val layout = LabelLayout(floatArrayOf(100f), height, 20f, 2f)
        layout.arrange(floatArrayOf(395f, 2f), 400f, 400f)
        assertTrue(layout.left[0] >= 0f && layout.left[0] + 100f <= 400f)
        assertEquals(0f, layout.top[0], 0f)
    }

    @Test
    fun `labels with anchors in one place spread to both sides`() {
        val layout = LabelLayout(FloatArray(8) { 100f }, height, 20f, 2f)
        layout.arrange(FloatArray(16) { 200f }, 400f, 400f)
        assertTrue(layout.onRight.count { it } in 3..5)
    }

    @Test
    fun `small movements do not flip a label to the other side`() {
        val layout = LabelLayout(floatArrayOf(100f), height, 20f, 2f)
        layout.arrange(floatArrayOf(205f, 200f), 400f, 400f)
        layout.arrange(floatArrayOf(195f, 200f), 400f, 400f)
        assertTrue(layout.onRight[0])
    }

    @Test
    fun `labels without an anchor in view are hidden`() {
        val layout = LabelLayout(floatArrayOf(50f, 50f), height, 20f, 2f)
        layout.arrange(floatArrayOf(-5f, 100f, Float.NaN, Float.NaN), 400f, 400f)
        assertFalse(layout.visible[0])
        assertFalse(layout.visible[1])
    }
}

class ContainerBoundsTest {
    private val bounds = ContainerBounds(toolbarHeight = 50f, minSize = 150f).apply { setCanvas(400f, 800f) }

    @Test
    fun `size is limited to what fits on the canvas`() {
        assertEquals(150f, bounds.clampSize(10f), 0f)
        assertEquals(400f, bounds.clampSize(5000f), 0f)
        bounds.setCanvas(800f, 400f)
        assertEquals(350f, bounds.clampSize(5000f), 0f)
    }

    @Test
    fun `containers cannot leave the canvas`() {
        assertEquals(0f, bounds.clampX(-20f, 200f), 0f)
        assertEquals(200f, bounds.clampX(900f, 200f), 0f)
        assertEquals(550f, bounds.clampY(900f, 200f), 0f)
    }

    @Test
    fun `containers stay apart when the device turns and return when it turns back`() {
        val first = bounds.relativeY(300f, 200f)
        val second = bounds.relativeY(550f, 200f)
        bounds.setCanvas(800f, 400f)
        assertTrue(bounds.absoluteY(second, 200f) - bounds.absoluteY(first, 200f) > 50f)
        bounds.setCanvas(400f, 800f)
        assertEquals(300f, bounds.absoluteY(first, 200f), 0.01f)
    }
}
