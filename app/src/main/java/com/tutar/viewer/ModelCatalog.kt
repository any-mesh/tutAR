package com.tutar.viewer

/** The models bundled with the app, in the order they are listed to the user. */
enum class ModelCatalog(val title: Int, val assetPath: String) {
    BULB(R.string.model_bulb, "Bulb.glb"),
    FLAGELLA(R.string.model_flagella, "Fiagena.glb"),
    LUNGS(R.string.model_lungs, "Lungs.glb"),
    MICROSCOPE(R.string.model_microscope, "Microscope.glb"),
    SOLAR_SYSTEM(R.string.model_solar_system, "solarsystem.glb"),
}
