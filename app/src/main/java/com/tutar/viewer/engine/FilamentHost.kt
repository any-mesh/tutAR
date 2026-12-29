package com.tutar.viewer.engine

import android.content.Context
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.ToneMapper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.KTX1Loader
import com.google.android.filament.utils.Utils
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Everything the models share: one engine, one set of precompiled materials, one set of lights.
 * Must be created, used and destroyed on the render thread.
 */
class FilamentHost(private val context: Context) {

    // OpenGL ES rather than Vulkan: old GPUs have far more dependable GLES drivers.
    val engine: Engine = Engine.create(Engine.Backend.OPENGL)
    private val materials = UbershaderProvider(engine)
    val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    val resourceLoader = ResourceLoader(engine)

    private val environment =
        KTX1Loader.createIndirectLight(engine, mapAsset(ENVIRONMENT_ASSET), KTX1Loader.Options())
    val indirectLight = environment.indirectLight!!.apply { intensity = 30_000f }
    val sunlight: Int = EntityManager.get().create()
    val colorGrading: ColorGrading = ColorGrading.Builder()
        .quality(ColorGrading.QualityLevel.LOW)
        .toneMapper(ToneMapper.Filmic())
        .build(engine)

    init {
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1f, 0.98f, 0.95f)
            .intensity(60_000f)
            .direction(-0.4f, -0.7f, -0.8f)
            .castShadows(false)
            .build(engine, sunlight)
    }

    /** Memory-maps an uncompressed asset, so its bytes never touch the Java heap. */
    fun mapAsset(path: String): ByteBuffer =
        context.assets.openFd(path).use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { channel ->
                channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }

    fun destroy() {
        engine.destroyEntity(sunlight)
        EntityManager.get().destroy(sunlight)
        engine.destroyIndirectLight(indirectLight)
        environment.cubemap?.let(engine::destroyTexture)
        engine.destroyColorGrading(colorGrading)
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        engine.destroy()
    }

    companion object {
        private const val ENVIRONMENT_ASSET = "studio_ibl.ktx"

        init {
            // Also loads the Filament and gltfio native libraries.
            Utils.init()
        }
    }
}
