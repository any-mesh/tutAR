package com.tutar.viewer.engine

import android.graphics.SurfaceTexture
import com.tutar.viewer.math.OrbitState

/**
 * The UI thread's handle on a [ModelScene]. Calls are forwarded to the render thread; bursts of
 * rotate/zoom events between two frames collapse into a single update.
 */
class SceneController(private val renderThread: RenderThread) {

    /** Render thread only. Null before the scene is opened and after it is closed. */
    internal var scene: ModelScene? = null

    private val lock = Any()
    private val pendingOrbit = OrbitState()
    private var orbitPosted = false

    private val applyOrbit: () -> Unit = {
        synchronized(lock) {
            orbitPosted = false
            scene?.orbit?.set(pendingOrbit)
        }
        invalidateScene()
    }

    fun rotate(dxFraction: Float, dyFraction: Float) = updateOrbit { rotate(dxFraction, dyFraction) }

    fun zoom(factor: Float) = updateOrbit { zoomBy(factor) }

    fun setFit(fit: Float) = updateOrbit { this.fit = fit }

    fun setSurface(texture: SurfaceTexture, width: Int, height: Int) = renderThread.post {
        val scene = scene
        if (scene != null) {
            scene.setSurface(texture, width, height)
            renderThread.requestFrame()
        }
    }

    /** Releases [texture] once the render thread has stopped using it. */
    fun releaseSurface(texture: SurfaceTexture) = renderThread.post {
        scene?.clearSurface()
        texture.release()
    }

    private inline fun updateOrbit(change: OrbitState.() -> Unit) {
        val post = synchronized(lock) {
            pendingOrbit.change()
            !orbitPosted.also { orbitPosted = true }
        }
        if (post) renderThread.post(applyOrbit)
    }

    private fun invalidateScene() {
        scene?.invalidate()
        renderThread.requestFrame()
    }
}
