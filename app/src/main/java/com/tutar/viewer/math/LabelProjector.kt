package com.tutar.viewer.math

/** Projects world positions to view fractions: (0, 0) is the top left, (1, 1) the bottom right. */
class LabelProjector {
    private val viewProjection = DoubleArray(16)

    /** Both matrices are column-major. */
    fun setCamera(view: DoubleArray, projection: DoubleArray) {
        for (column in 0..3) {
            for (row in 0..3) {
                var sum = 0.0
                for (k in 0..3) sum += projection[k * 4 + row] * view[column * 4 + k]
                viewProjection[column * 4 + row] = sum
            }
        }
    }

    /** Writes x, y at [offset], or NaN when the point is behind the camera. */
    fun project(x: Float, y: Float, z: Float, out: FloatArray, offset: Int) {
        val m = viewProjection
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]
        if (w <= 0.0) {
            out[offset] = Float.NaN
            out[offset + 1] = Float.NaN
            return
        }
        val clipX = m[0] * x + m[4] * y + m[8] * z + m[12]
        val clipY = m[1] * x + m[5] * y + m[9] * z + m[13]
        out[offset] = (0.5 + 0.5 * clipX / w).toFloat()
        out[offset + 1] = (0.5 - 0.5 * clipY / w).toFloat()
    }
}
