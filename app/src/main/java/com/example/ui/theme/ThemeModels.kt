package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

enum class GlassStyle(val label: String) {
    FROSTED("Frosted"),
    CLEAR("Clear"),
    TINTED("Tinted"),
    SOLID("Solid")
}

enum class GlassPhaserMode(val label: String) {
    OFF("Off"),
    PRISM("Prism Sweep"),
    AURORA("Aurora Waves"),
    PULSE("Sonic Pulse")
}

enum class CornerStyle(val label: String, val cardRadius: Dp, val pillRadius: Dp) {
    SHARP("Sharp", 12.dp, 10.dp),
    BALANCED("Balanced", 24.dp, 16.dp),
    PILLOWY("Pillowy", 32.dp, 24.dp)
}

enum class FontPreset(val label: String, val subtitle: String) {
    JAKARTA_SANS("Jakarta Sans", "Modern & balanced studio UI"),
    PLAYFAIR("Playfair Editorial", "Curatorial serif display & clean sans"),
    MATERIAL_EXPRESSIVE("Material Expressive", "Latest Material 3 Expressive type"),
    OUTFIT("Outfit Neo", "Rounded contemporary display"),
    SORA("Sora Clean", "Sleek architectural clarity"),
    DM_STUDIO("DM Studio", "Neutral precision readability"),
    FRAUNCES("Fraunces Display", "Expressive soft-serif headline craft"),
    LORA("Lora Classic", "Balanced literary prose & captions"),
    JETBRAINS_MONO("JetBrains Mono", "Hi-Fi audiophile monospace")
}

enum class ArtworkMode(val label: String) {
    ALBUM_COVER("Album Cover"),
    SPINNING_VINYL("Spinning Vinyl")
}

enum class BackgroundStyle(val label: String) {
    PALETTE_MESH("Palette Mesh"),
    NOW_PLAYING_ART("Now Playing Art"),
    STUDIO_GRADIENT("Studio Gradient"),
    CUSTOM_IMAGE("Custom Image")
}

data class NeoPalette(
    val id: String,
    val name: String,
    val accent: Color,
    val secondary: Color
)

object NeoPalettes {
    val CrimsonGlass = NeoPalette("crimson", "Crimson Glass", Color(0xFFFF2D55), Color(0xFF5E5CE6))
    val CobaltStudio = NeoPalette("cobalt", "Cobalt Studio", Color(0xFF0A84FF), Color(0xFF30D158))
    val EmeraldHiFi = NeoPalette("emerald", "Emerald Hi-Fi", Color(0xFF30D158), Color(0xFF64D2FF))
    val AmberVinyl = NeoPalette("amber", "Amber Vinyl", Color(0xFFFF9F0A), Color(0xFFFF375F))
    val VioletMidnight = NeoPalette("violet", "Violet Midnight", Color(0xFFBF5AF2), Color(0xFF5E5CE6))
    val TitaniumMono = NeoPalette("titanium", "Titanium Mono", Color(0xFFA2A8B4), Color(0xFF646B78))

    val presets = listOf(
        CrimsonGlass,
        CobaltStudio,
        EmeraldHiFi,
        AmberVinyl,
        VioletMidnight,
        TitaniumMono
    )

    fun resolve(id: String, customAccent: Long, customSecondary: Long): NeoPalette {
        if (id == "custom") {
            return NeoPalette(
                id = "custom",
                name = "Custom Glass",
                accent = Color(customAccent.toInt() or 0xFF000000.toInt()),
                secondary = Color(customSecondary.toInt() or 0xFF000000.toInt())
            )
        }
        return presets.find { it.id == id } ?: CrimsonGlass
    }
}

data class NeoThemeConfig(
    val isDark: Boolean = true,
    val palette: NeoPalette = NeoPalettes.CrimsonGlass,
    val glassStyle: GlassStyle = GlassStyle.FROSTED,
    val glassPhaserMode: GlassPhaserMode = GlassPhaserMode.PRISM,
    val glassBlurPx: Float = 28f,
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
    val fontPreset: FontPreset = FontPreset.JAKARTA_SANS,
    val artworkMode: ArtworkMode = ArtworkMode.ALBUM_COVER,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.NOW_PLAYING_ART,
    val customBackgroundUri: String = "",
    val nowPlayingArtBackground: Boolean = true,
    val bottomMediaPill: Boolean = true,
    val reducedMotion: Boolean = false,
    val ambientPrimary: Color = Color(0xFF2B1B24),
    val ambientSecondary: Color = Color(0xFF1A1E2E)
)
