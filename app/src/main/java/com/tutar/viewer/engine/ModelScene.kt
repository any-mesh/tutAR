package com.tutar.viewer.engine

import android.graphics.SurfaceTexture
import android.os.Trace
import android.view.Surface
import com.google.android.filament.Camera
import com.google.android.filament.EntityManager
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
import com.google.android.filament.SwapChainFlags
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.FilamentAsset
import com.tutar.viewer.math.LabelProjector
import com.tutar.viewer.math.OrbitState
import org.json.JSONObject
import kotlin.math.sqrt

/**
 * One model and everything needed to draw it into its container's surface.
 * Confined to the render thread.
 */
class ModelScene(
    private val host: FilamentHost,
    private val listener: Listener,
) {
    /** Callbacks arrive on the render thread. */
    interface Listener {
        fun onLabelsFound(texts: List<String>)
        fun onModelReady()
        fun onModelFailed()

        /** [anchors] holds x, y pairs as fractions of the view and is reused between frames. */
        fun onFrameRendered(anchors: FloatArray)
    }

    val orbit = OrbitState()
    var needsRender = false
        private set

    private val engine = host.engine
    private val renderer: Renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private val view = engine.createView()

    private var asset: FilamentAsset? = null
    private var ready = false
    private var center = FloatArray(3)
    private var radius = 1f

    private var labelEntities = IntArray(0)
    private var labelAnchors = FloatArray(0)

    private var surface: Surface? = null
    private var swapChain: SwapChain? = null
    private var aspect = 1.0

    // Reused every frame.
    private val rootTransform = FloatArray(16)
    private val nodeTransform = FloatArray(16)
    private val viewMatrix = DoubleArray(16)
    private val projectionMatrix = DoubleArray(16)
    private val projector = LabelProjector()

    init {
        scene.indirectLight = host.indirectLight
        scene.addEntity(host.sunlight)

        view.scene = scene
        view.camera = camera
        // The container draws the tray colour; the model is composited over it.
        view.blendMode = View.BlendMode.TRANSLUCENT
        // Keep the pipeline to colour pass, tone mapping and FXAA.
        view.setShadowingEnabled(false)
        view.colorGrading = host.colorGrading
        view.antiAliasing = View.AntiAliasing.FXAA
        view.dithering = View.Dithering.NONE
        view.renderQuality = View.RenderQuality().apply { hdrColorBuffer = View.QualityLevel.LOW }

        renderer.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        }
        camera.setExposure(16f, 1f / 125f, 100f)
    }

    fun attach(asset: FilamentAsset) {
        this.asset = asset
        val box = asset.boundingBox
        center = box.center
        val half = box.halfExtent
        radius = sqrt(half[0] * half[0] + half[1] * half[1] + half[2] * half[2]).coerceAtLeast(1e-4f)
        findLabels(asset)
    }

    fun onLoaded() {
        val asset = asset ?: return
        scene.addEntities(asset.entities)
        ready = true
        invalidate()
        listener.onModelReady()
    }

    fun onLoadFailed() = listener.onModelFailed()

    fun invalidate() {
        needsRender = ready && swapChain != null
    }

    /**
     * [width] and [height] are the size the TextureView has given the texture's buffers. The buffer
     * size is never set here: the view resets it on every layout, and a viewport that disagreed
     * with it would draw the model off-centre.
     */
    fun setSurface(texture: SurfaceTexture, width: Int, height: Int) {
        // An EGL surface keeps the size it was created with, so a new size needs a new swap chain.
        clearSurface()
        val surface = Surface(texture).also { this.surface = it }
        swapChain = engine.createSwapChain(surface, SwapChainFlags.CONFIG_TRANSPARENT)
        view.viewport = Viewport(0, 0, width, height)
        aspect = width.toDouble() / height
        invalidate()
    }

    fun clearSurface() {
        swapChain?.let {
            engine.destroySwapChain(it)
            // The driver thread must let go of the surface before it is released.
            engine.flushAndWait()
        }
        swapChain = null
        surface?.release()
        surface = null
        needsRender = false
    }

    fun renderIfNeeded(frameTimeNanos: Long) {
        val swapChain = swapChain
        if (!needsRender || swapChain == null) return
        // False means the GPU is still behind; the scene stays dirty and is retried next vsync.
        if (!renderer.beginFrame(swapChain, frameTimeNanos)) return

        Trace.beginSection("ModelScene.render")
        applyOrbit()
        renderer.render(view)
        renderer.endFrame()
        needsRender = false
        if (labelEntities.isNotEmpty()) {
            projectLabels()
            listener.onFrameRendered(labelAnchors)
        }
        Trace.endSection()
    }

    fun destroy() {
        clearSurface()
        asset?.let {
            scene.removeEntities(it.entities)
            host.assetLoader.destroyAsset(it)
        }
        asset = null
        ready = false
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
    }

    /** The model turns in front of a fixed camera and fixed lights; zoom moves the camera. */
    private fun applyOrbit() {
        val asset = asset ?: return
        orbit.writeModelMatrix(center, rootTransform)
        val transforms = engine.transformManager
        transforms.setTransform(transforms.getInstance(asset.root), rootTransform)

        val distance = orbit.cameraDistance(radius, FIELD_OF_VIEW, aspect)
        camera.lookAt(0.0, 0.0, distance, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        val near = (distance - radius * 1.1).coerceAtLeast(radius * 0.02)
        camera.setProjection(FIELD_OF_VIEW, aspect, near, distance + radius * 1.1, Camera.Fov.VERTICAL)
    }

    private fun findLabels(asset: FilamentAsset) {
        val entities = ArrayList<Int>()
        val texts = ArrayList<String>()
        for (entity in asset.entities) {
            val text = labelText(asset.getExtras(entity)) ?: continue
            entities += entity
            texts += text
        }
        labelEntities = entities.toIntArray()
        labelAnchors = FloatArray(entities.size * 2)
        listener.onLabelsFound(texts)
    }

    private fun labelText(extras: String?): String? {
        if (extras.isNullOrEmpty()) return null
        return runCatching { JSONObject(extras).optString("prop") }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun projectLabels() {
        camera.getViewMatrix(viewMatrix)
        camera.getProjectionMatrix(projectionMatrix)
        projector.setCamera(viewMatrix, projectionMatrix)

        val transforms = engine.transformManager
        for (i in labelEntities.indices) {
            transforms.getWorldTransform(transforms.getInstance(labelEntities[i]), nodeTransform)
            // Elements 12..14 of a column-major matrix are its translation.
            projector.project(nodeTransform[12], nodeTransform[13], nodeTransform[14], labelAnchors, i * 2)
        }
    }

    private companion object {
        const val FIELD_OF_VIEW = 35.0
    }
}
