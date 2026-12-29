package com.tutar.viewer.engine

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Choreographer

/**
 * Owns Filament and runs all 3D work away from the UI thread, so containers keep following the
 * finger even while a heavy model is loading.
 *
 * Frames are produced on demand: when no scene has changed, no frame callback is scheduled.
 */
class RenderThread(context: Context) : Choreographer.FrameCallback {

    private val thread = HandlerThread("Render3D", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)

    // Everything below is confined to the render thread.
    private lateinit var host: FilamentHost
    private lateinit var choreographer: Choreographer
    private lateinit var loadQueue: ModelLoadQueue
    private val scenes = ArrayList<ModelScene>()
    private var running = false
    private var frameScheduled = false

    init {
        handler.post {
            choreographer = Choreographer.getInstance()
            host = FilamentHost(context)
            loadQueue = ModelLoadQueue(host)
        }
    }

    fun resume() = post {
        running = true
        // Surfaces may have lost their contents while the app was in the background.
        scenes.forEach { it.invalidate() }
        requestFrame()
    }

    fun pause() = post {
        running = false
        choreographer.removeFrameCallback(this)
        frameScheduled = false
    }

    /** Creates a scene and queues its model. The callbacks run on the render thread. */
    fun open(assetPath: String, controller: SceneController, listener: ModelScene.Listener) = post {
        val scene = ModelScene(host, listener)
        controller.scene = scene
        scenes += scene
        loadQueue.add(scene, assetPath)
        requestFrame()
    }

    fun close(controller: SceneController) = post {
        val scene = controller.scene ?: return@post
        controller.scene = null
        loadQueue.remove(scene)
        scenes -= scene
        scene.destroy()
        host.engine.flush()
    }

    fun shutdown() {
        post {
            running = false
            choreographer.removeFrameCallback(this)
            scenes.forEach { loadQueue.remove(it); it.destroy() }
            scenes.clear()
            host.destroy()
        }
        thread.quitSafely()
    }

    fun post(action: () -> Unit) {
        handler.post(action)
    }

    /** Render thread only. */
    fun requestFrame() {
        if (running && !frameScheduled) {
            frameScheduled = true
            choreographer.postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        frameScheduled = false
        if (!running) return

        loadQueue.update()
        var workLeft = loadQueue.isBusy
        for (i in scenes.indices) {
            val scene = scenes[i]
            scene.renderIfNeeded(frameTimeNanos)
            workLeft = workLeft || scene.needsRender
        }
        if (workLeft) requestFrame()
    }
}
