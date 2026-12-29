package com.tutar.viewer

/**
 * The models bundled with the app, in the order they are listed to the user. The part count and
 * thumbnail are stored so that the list never has to open a model file.
 */
enum class ModelCatalog(val title: Int, val assetPath: String, val partCount: Int, val thumbnail: Int) {
    BULB(R.string.model_bulb, "Bulb.glb", 6, R.drawable.thumb_bulb),
    FLAGELLA(R.string.model_flagella, "Fiagena.glb", 7, R.drawable.thumb_flagellum),
    LUNGS(R.string.model_lungs, "Lungs.glb", 5, R.drawable.thumb_lungs),
    MICROSCOPE(R.string.model_microscope, "Microscope.glb", 12, R.drawable.thumb_microscope),
    SOLAR_SYSTEM(R.string.model_solar_system, "solarsystem.glb", 9, R.drawable.thumb_solar_system),
}
