package com.neoplayer.app.ui.theme

import android.os.Build

/** Capability ceiling, not a promise that every surface implements every available effect. */
enum class NeoVisualTier(val label: String, val meshBlurDp: Int, val textureLimit: Int) {
    STANDARD("Standard", 0, 1024),
    ENHANCED("Enhanced", 32, 2048),
    LIQUID_GLASS("Liquid Glass", 64, 4096);

    companion object {
        fun forApi(api: Int): NeoVisualTier = when {
            api >= 33 -> LIQUID_GLASS
            api >= 31 -> ENHANCED
            else -> STANDARD
        }
        fun current(reduceEffects: Boolean = false): NeoVisualTier =
            if (reduceEffects) STANDARD else forApi(Build.VERSION.SDK_INT)
    }
}
