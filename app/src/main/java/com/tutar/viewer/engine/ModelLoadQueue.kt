package com.tutar.viewer.engine

import android.os.Trace
import android.util.Log

/**
 * Loads one model at a time to keep peak memory low: decoding several large textures at once is
 * what pushes a 2 GB device over the edge. gltfio decodes textures on worker threads; [update]
 * uploads the finished ones a little at a time.
 */
class ModelLoadQueue(private val host: FilamentHost) {

    private class Request(val scene: ModelScene, val assetPath: String)

    private val waiting = ArrayDeque<Request>()
    private var active: ModelScene? = null

    val isBusy get() = active != null || waiting.isNotEmpty()

    fun add(scene: ModelScene, assetPath: String) {
        waiting += Request(scene, assetPath)
    }

    /** Cancels a pending or running load. Harmless if the scene has already finished loading. */
    fun remove(scene: ModelScene) {
        waiting.removeAll { it.scene === scene }
        if (active === scene) {
            host.resourceLoader.asyncCancelLoad()
            finishActive()
        }
    }

    fun update() {
        val scene = active
        if (scene == null) {
            waiting.removeFirstOrNull()?.let(::start)
            return
        }
        host.resourceLoader.asyncUpdateLoad()
        if (host.resourceLoader.asyncGetLoadProgress() >= 1f) {
            finishActive()
            scene.onLoaded()
        }
    }

    private fun start(request: Request) {
        Trace.beginSection("ModelLoad.start")
        try {
            val asset = host.assetLoader.createAsset(host.mapAsset(request.assetPath))
                ?: error("Not a valid glTF file")
            request.scene.attach(asset)
            check(host.resourceLoader.asyncBeginLoad(asset)) { "Resources could not be loaded" }
            asset.releaseSourceData()
            active = request.scene
        } catch (e: Exception) {
            Log.e("ModelLoadQueue", "Failed to load ${request.assetPath}", e)
            request.scene.onLoadFailed()
        } finally {
            Trace.endSection()
        }
    }

    private fun finishActive() {
        host.resourceLoader.evictResourceData()
        active = null
    }
}
