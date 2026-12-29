package com.tutar.viewer.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How a model is turned and zoomed in interaction mode. */
class OrbitState {
    var yaw = 0f
        private set
    var pitch = INITIAL_PITCH
        private set
    var zoom = 1f
        private set

    /** Drag distances are fractions of the view, so rotation feels the same at every size. */
    fun rotate(dxFraction: Float, dyFraction: Float) {
        yaw = (yaw + dxFraction * RADIANS_PER_VIEW) % (2 * PI.toFloat())
        pitch = (pitch + dyFraction * RADIANS_PER_VIEW).coerceIn(-MAX_PITCH, MAX_PITCH)
    }

    fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun set(other: OrbitState) {
        yaw = other.yaw
        pitch = other.pitch
        zoom = other.zoom
    }

    /** At zoom 1 the bounding sphere just fits, so nothing is cut off at any angle. */
    fun cameraDistance(radius: Float, fovDegrees: Double): Double =
        radius / sin(Math.toRadians(fovDegrees / 2)) / zoom

    /** Column-major: pitch * yaw * translate(-center). */
    fun writeModelMatrix(center: FloatArray, out: FloatArray) {
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        out[0] = cy; out[1] = sp * sy; out[2] = -cp * sy; out[3] = 0f
        out[4] = 0f; out[5] = cp; out[6] = sp; out[7] = 0f
        out[8] = sy; out[9] = -sp * cy; out[10] = cp * cy; out[11] = 0f
        for (row in 0..2) {
            out[12 + row] = -(out[row] * center[0] + out[4 + row] * center[1] + out[8 + row] * center[2])
        }
        out[15] = 1f
    }

    companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 6f
        const val MAX_PITCH = 1.5f
        private const val INITIAL_PITCH = 0.2f
        private const val RADIANS_PER_VIEW = 3.5f
    }
}
