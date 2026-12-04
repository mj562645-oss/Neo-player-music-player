package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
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
    BALANCED("Balanced", 22.dp, 14.dp),
    PILLOWY("Pillowy", 30.dp, 22.dp)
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

/**
 * Inverts text that sits directly on the app canvas. Light themes need dark ink, dark themes need
 * light ink, so instead of hard-coding `Color.White` in ~200 places we resolve it here and let the
 * theme flip it automatically whenever the user changes the appearance.
 *
 * Screens that draw on album art wrap their content in [com.example.ui.theme.ArtworkSurfaceScope],
 * which re-provides a dark background colour, so this resolves to white there in both themes.
 */
val ColorScheme.autoInk: Color
    get() = if (this.background.luminance() < 0.4f) Color(0xFFF6F7FB) else Color(0xFF101218)

/** Softer variant of [autoInk] for secondary labels and inactive icons. */
val ColorScheme.autoInkMuted: Color
    get() = autoInk.copy(alpha = 0.72f)

/**
 * True inside [com.example.ui.theme.ArtworkSurfaceScope].
 *
 * Glass surfaces read this so that a card sitting on album art is smoked glass in **both** themes:
 * a white card would have carried white artwork-canvas text and been unreadable, which is exactly
 * the light-mode failure this scope exists to prevent.
 */
val LocalArtworkSurface = staticCompositionLocalOf { false }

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
    val ambientPrimary: Color = Color(0xFF223C4A),
    val ambientSecondary: Color = Color(0xFF1A2234),
    val ambientBackdrop: Color = Color(0xFF0A0D14),
    val chameleonAccent: Color = Color(0xFFFF2D55),
    val hasActiveTrackArt: Boolean = false
) {
    /**
     * Harmonizes the user's chosen Neo Player palette accent with the playing song's
     * extracted Chameleon color so buttons, active pills, and sliders subtly adapt
     * to the music while keeping crisp visual contrast.
     */
    val activeAccent: Color
        get() = if (hasActiveTrackArt && (backgroundStyle == BackgroundStyle.NOW_PLAYING_ART || nowPlayingArtBackground)) {
            lerp(palette.accent, chameleonAccent, 0.34f)
        } else {
            palette.accent
        }

    /**
     * Soft atmospheric surface tint derived from the active song's cover art.
     */
    val chameleonSurfaceTint: Color
        get() = if (hasActiveTrackArt && (backgroundStyle == BackgroundStyle.NOW_PLAYING_ART || nowPlayingArtBackground)) {
            lerp(ambientPrimary, ambientSecondary, 0.42f)
        } else {
            palette.secondary
        }
}
