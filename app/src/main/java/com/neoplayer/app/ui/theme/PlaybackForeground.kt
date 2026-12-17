package com.neoplayer.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** Playback-only semantic tokens. Collection pages and the listener's selected accent stay intact. */
data class PlaybackForeground(
    val primary: Color,
    val metadata: Color,
    val inactiveLyric: Color,
    val played: Color,
    val unplayed: Color,
    val onPlay: Color,
    val deepInk: Boolean
) {
    val inactiveIcon: Color get() = if (deepInk) Color.Black.copy(alpha = 0.18f) else primary.copy(alpha = 0.78f)
    val textBlend: BlendMode get() = if (deepInk) BlendMode.Multiply else BlendMode.Screen
    companion object {
        /** Measure the rendered backdrop, never the unwashed source cover. Dark appearance always
         * uses off-white; light appearance retains off-white if a rich backdrop is actually used.
         */
        fun resolve(dominant: Color, vibrant: Color, dark: Boolean, backdropLuminance: Double): PlaybackForeground {
            val ink = !dark && backdropLuminance.isFinite() && backdropLuminance >= 0.55
            val primary = if (ink) darkAlbumInk(vibrant) else albumMix(Color.White, dominant, 0.08f)
            val secondary = if (ink) primary else albumMix(Color.White, dominant, 0.15f)
            return PlaybackForeground(primary, secondary.copy(alpha = if (ink) 0.68f else 0.65f),
                secondary.copy(alpha = if (ink) 0.26f else 0.35f), primary,
                if (ink) Color.Black.copy(alpha = 0.15f) else secondary.copy(alpha = 0.22f),
                if (ink) Color.White else Color(0xFF0E0E12), ink)
        }
    }
}

/** Retain the vibrant source hue, not its original brightness. Neutral covers use charcoal. */
internal fun darkAlbumInk(vibrant: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(vibrant.toArgb(), hsl)
    if (hsl[1] < 0.10f) return NeoLightTokens.ink
    hsl[1] = hsl[1].coerceAtMost(0.65f)
    hsl[2] = 0.17f
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Explicit sRGB channel blend, matching the percentage recipes rather than Oklab interpolation. */
internal fun albumMix(base: Color, tint: Color, amount: Float): Color =
    Color(ColorUtils.blendARGB(base.toArgb(), tint.toArgb(), amount))

val LocalPlaybackForeground = staticCompositionLocalOf<PlaybackForeground?> { null }

/** Bounded text-only compositing, no bitmap readback, animated blur, or per-word render layer. */
internal fun Modifier.playbackTextBlend(tokens: PlaybackForeground?): Modifier = if (tokens == null) this else drawWithCache {
    val paint = Paint().apply { blendMode = tokens.textBlend }
    onDrawWithContent {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            canvas.restore()
        }
    }
}
