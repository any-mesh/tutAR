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

class CameraDistanceTest {
    private val orbit = OrbitState()

    @Test
    fun `a narrow view moves the camera back`() {
        val square = orbit.cameraDistance(1f, 35.0, 1.0)
        assertTrue(orbit.cameraDistance(1f, 35.0, 0.5) > square)
        assertEquals(square, orbit.cameraDistance(1f, 35.0, 2.0), 1e-9)
    }

    @Test
    fun `making room for labels moves the camera back`() {
        val plain = orbit.cameraDistance(1f, 35.0, 1.0)
        orbit.fit = 0.86f
        assertEquals(plain / 0.86, orbit.cameraDistance(1f, 35.0, 1.0), 1e-6)
    }
}

class LabelLayoutTest {
    private val height = 20f
    private val pitch = 27f

    private fun layout(count: Int) = LabelLayout(count, height, pitch, 14f, 6f)

    @Test
    fun `anchors split into a left and a right column by x`() {
        val layout = layout(4)
        val widths = FloatArray(4) { 100f }
        layout.arrange(floatArrayOf(300f, 100f, 100f, 100f, 200f, 100f, 50f, 100f), widths, 400f, 400f)
        assertEquals(listOf(294f, 6f, 294f, 6f), layout.left.toList())
    }

    @Test
    fun `tags in a column keep their order and spacing`() {
        val layout = layout(12)
        val anchors = FloatArray(24) { if (it % 2 == 0) 200f + it else 300f - it }
        layout.arrange(anchors, FloatArray(12) { 100f }, 400f, 400f)
        for (a in 0 until 12) {
            assertTrue(layout.top[a] >= 0f && layout.top[a] + height <= 400f)
            for (b in 0 until 12) {
                if (a == b || layout.left[a] != layout.left[b]) continue
                assertTrue(abs(layout.top[a] - layout.top[b]) >= pitch - 0.01f)
                if (anchors[a * 2 + 1] < anchors[b * 2 + 1]) assertTrue(layout.top[a] < layout.top[b])
            }
        }
    }

    @Test
    fun `a column too tall for the view closes up and stays inside it`() {
        val layout = layout(12)
        val anchors = FloatArray(24) { if (it % 2 == 0) 10f + it else 50f }
        layout.arrange(anchors, FloatArray(12) { 40f }, 100f, 100f)
        layout.top.forEach { assertTrue(it >= -0.01f && it + height <= 100.01f) }
    }

    @Test
    fun `labels without an anchor in view are hidden`() {
        val layout = layout(2)
        layout.arrange(floatArrayOf(-5f, 100f, Float.NaN, Float.NaN), floatArrayOf(50f, 50f), 400f, 400f)
        assertFalse(layout.visible[0])
        assertFalse(layout.visible[1])
    }
}

class ContainerBoundsTest {
    private val bounds = ContainerBounds(minWidth = 150f, minHeight = 180f).apply { setCanvas(400f, 800f) }

    @Test
    fun `resizing keeps the shape`() {
        assertEquals(BoxSize(300f, 390f), bounds.resize(200f, 260f, 1.5f))
    }

    @Test
    fun `size stays between the minimum and the canvas`() {
        assertEquals(BoxSize(150f, 195f), bounds.resize(200f, 260f, 0.1f))
        assertEquals(BoxSize(400f, 520f), bounds.resize(200f, 260f, 50f))
        assertEquals(BoxSize(150f, 180f), bounds.resize(200f, 200f, 0.1f))
        bounds.setCanvas(800f, 400f)
        assertEquals(400f, bounds.resize(200f, 260f, 50f).height, 0.01f)
    }

    @Test
    fun `containers cannot leave the canvas`() {
        assertEquals(0f, bounds.clampX(-20f, 200f), 0f)
        assertEquals(200f, bounds.clampX(900f, 200f), 0f)
        assertEquals(540f, bounds.clampY(900f, 260f), 0f)
    }

    @Test
    fun `containers stay apart when the device turns and return when it turns back`() {
        val first = bounds.relativeY(300f, 260f)
        val second = bounds.relativeY(540f, 260f)
        bounds.setCanvas(800f, 400f)
        assertTrue(bounds.absoluteY(second, 260f) - bounds.absoluteY(first, 260f) > 50f)
        bounds.setCanvas(400f, 800f)
        assertEquals(300f, bounds.absoluteY(first, 260f), 0.01f)
    }
}
