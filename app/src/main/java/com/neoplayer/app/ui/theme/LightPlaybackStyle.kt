package com.neoplayer.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** Light counterpart of the dark artwork player, sharing its layout and gradient silhouette. */
internal object LightPlaybackStyle {
    val frost = Color(0xFFF8F7FA)
    const val minimumShadeAlpha = 0.72f
    val darkestBackground = frost.copy(alpha = minimumShadeAlpha).compositeOver(Color.Black)
    val glassTop = Color.White.copy(alpha = 0.16f)
    val glassBottom = frost.copy(alpha = 0.24f)

    // Same anchors/reading treatment as dark playback, reversed to a light shade. The minimum
    // is lifted to 72% so even black cover pixels support 7:1 tinted ink without pure black.
    fun shadeStops(reading: Boolean = false): Array<Pair<Float, Color>> =
        PlaybackReferenceStyle.shadeStops(reading).map { (position, darkShade) ->
            position to frost.copy(alpha = (darkShade.alpha + 0.16f).coerceAtMost(0.96f))
        }.toTypedArray()
    private val charcoal = Color(0xFF1C1C1E)

    fun contrast(ink: Color, background: Color = darkestBackground): Double =
        ColorUtils.calculateContrast(ink.compositeOver(background).toArgb(), background.toArgb())

    /** Preserve the source hue. Search lightness, not RGB blending, to avoid muddy hue drift. */
    fun ink(source: Int, neutral: Boolean): Color {
        if (neutral) return charcoal
        val hsl = FloatArray(3).also { ColorUtils.colorToHSL(source, it) }
        hsl[1] = (hsl[1] * 1.25f).coerceIn(0.55f, 0.90f)
        var low = 0.04f
        var high = 0.30f
        repeat(24) {
            hsl[2] = (low + high) / 2f
            if (contrast(Color(ColorUtils.HSLToColor(hsl))) >= 7.1) low = hsl[2] else high = hsl[2]
        }
        hsl[2] = low
        return Color(ColorUtils.HSLToColor(hsl))
    }

    /** Requested low opacities are preferences, not permission to fail AA after compositing. */
    fun readable(ink: Color, requestedAlpha: Float, minimumContrast: Double): Color {
        var low = requestedAlpha
        var high = 1f
        repeat(20) {
            val mid = (low + high) / 2f
            if (contrast(ink.copy(alpha = mid)) >= minimumContrast + 0.05) high = mid else low = mid
        }
        return ink.copy(alpha = high)
    }

    internal fun pastel(argb: Int): Color {
        val hsv=FloatArray(3).also { ColorUtils.colorToHSL(argb,it) }
        hsv[1]=hsv[1].coerceIn(.22f,.36f)
        hsv[2]=hsv[2].coerceIn(.84f,.92f)
        return Color(ColorUtils.HSLToColor(hsv))
    }

    fun colors(swatches: ChameleonSwatches, hasArtwork: Boolean = true): ArtworkColors {
        val first = swatches.lyricsPrimaryArgb
        val second = swatches.lyricsSecondaryArgb
        fun saturation(argb: Int): Float = FloatArray(3).also { ColorUtils.colorToHSL(argb, it) }[1]
        val neutral = !hasArtwork || (saturation(first) < 0.09f && saturation(second) < 0.09f)
        // A neutral dominant with a coloured secondary still has a real artwork hue to follow.
        val source = if (saturation(first) < 0.09f && !neutral) second else first
        val primaryInk = charcoal
        val secondaryInk = charcoal
        val foreground = PlaybackForeground(
            primary = primaryInk,
            metadata = primaryInk.copy(alpha=.58f),
            inactiveLyric = primaryInk.copy(alpha=.34f),
            played = primaryInk,
            unplayed = primaryInk.copy(alpha=.18f),
            onPlay = primaryInk,
            deepInk = true,
            secondary = secondaryInk,
            sungLyric = primaryInk.copy(alpha=.22f),
            remaining = primaryInk.copy(alpha=.52f)
        )
        return ArtworkColors(
            pastel(swatches.artworkPrimaryArgb),
            pastel(swatches.artworkSecondaryArgb),
            Color.White, true, true, foreground, listOf(pastel(swatches.artworkBackdropArgb),pastel(swatches.vibrantAccentArgb)),transitionFrost=if(swatches.darkBottomEdge) .86f else .72f
        )
    }
}
