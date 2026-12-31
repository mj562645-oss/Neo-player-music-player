package com.neoplayer.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils

/** Appearance belongs to floating chrome, not to the immersive playback foreground. */
internal val LocalPlaybackShellLight=staticCompositionLocalOf { false }

internal object WhiteGlowPlaybackStyle {
    // HSV value is brightness, not WCAG relative luminance. White text is additionally
    // protected by the artwork shade and vignette in the actual compositor.
    internal fun rich(argb: Int): Color {
        val hsv=FloatArray(3).also { android.graphics.Color.colorToHSV(argb,it) }
        hsv[1]=hsv[1].coerceIn(.42f,.78f)
        hsv[2]=hsv[2].coerceIn(.24f,.42f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
    fun colors(swatches: ChameleonSwatches): ArtworkColors = ArtworkColors(
        rich(swatches.artworkPrimaryArgb),rich(swatches.artworkSecondaryArgb),Color(0xFF101016),
        bright=false,playbackSurface=true,foreground=PlaybackForeground.reference(),
        meshExtras=listOf(rich(swatches.artworkBackdropArgb),rich(swatches.vibrantAccentArgb)))
}
