package com.neoplayer.app.ui.stage

/** Conservative millibel curves: bass / mids / air; these are rooms, not loudness presets. */
sealed class NeoStagePreset(
    val title: String, val lowMb: Int, val midMb: Int, val highMb: Int,
    val bass: Int, val reverb: Short
) {
    data object Underpass : NeoStagePreset("Concrete Underpass", 180, 0, -80, 220, 1)
    data object Penthouse : NeoStagePreset("Rain Penthouse", 80, 60, -140, 80, 2)
    data object Bunker : NeoStagePreset("Warehouse Bunker", 130, -40, -100, 160, 4)
    data object Garage : NeoStagePreset("Garage Loft", 0, 140, -40, 40, 1)
    data object Rooftop : NeoStagePreset("Neon Rooftop", 40, 0, 140, 60, 2)
    data object Lounge : NeoStagePreset("Vinyl Lounge", 60, 60, -160, 20, 1)
    data object Symphony : NeoStagePreset("Obsidian Symphony", 0, 0, 60, 0, 3)

    companion object {
        val all: List<NeoStagePreset> = listOf(Underpass, Penthouse, Bunker, Garage, Rooftop, Lounge, Symphony)
        fun suggest(genre: String): NeoStagePreset {
            val value = genre.lowercase(java.util.Locale.ROOT)
            return when {
                listOf("hip", "trap", "drill", "rap").any(value::contains) -> Underpass
                listOf("r&b", "soul").any(value::contains) -> Penthouse
                listOf("house", "techno", "electronic").any(value::contains) -> Bunker
                listOf("rock", "indie", "alternative").any(value::contains) -> Garage
                listOf("pop", "synthwave").any(value::contains) -> Rooftop
                listOf("classical", "cinematic", "orchestral").any(value::contains) -> Symphony
                else -> Lounge
            }
        }
    }
}
