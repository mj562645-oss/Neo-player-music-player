package com.neoplayer.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color

/** Shared playback ink: the dark reference uses neutral bright text; its light counterpart
 * keeps the same controls and artwork composition with contrast-bounded artwork-tinted ink. */
data class PlaybackForeground(
    val primary: Color,
    val metadata: Color,
    val inactiveLyric: Color,
    val played: Color,
    val unplayed: Color,
    val onPlay: Color,
    val deepInk: Boolean,
    val secondary: Color = primary,
    val sungLyric: Color = inactiveLyric,
    val remaining: Color = metadata
) {
    val inactiveIcon: Color get() = if (deepInk) primary else Color.White.copy(alpha = 0.72f)
    val textBlend: BlendMode get() = BlendMode.SrcOver
    companion object {
        fun reference() = PlaybackForeground(
            primary = Color(0xFFFFFAFD), metadata = Color.White.copy(alpha = 0.72f),
            inactiveLyric = Color.White.copy(alpha = 0.64f), played = Color.White,
            unplayed = Color.White.copy(alpha = 0.32f), onPlay = Color(0xFF16131A), deepInk = false
        )
    }
}

/** One compositing recipe shared by the renderer and contrast tests. The unmodified cover is
 * drawn at full opacity, then shaded ONCE. At least 56% black bounds an all-white source to
 * #707070 (normal-size white text contrast > 4.5:1). No white wash, source-hue ink or 80px blur. */
internal object PlaybackReferenceStyle {
    const val artworkSaturation = 1f
    const val artworkScale = 1.02f
    const val glassBlurPx = 18f
    val canvas = Color(0xFF0E0C12)
    val glassTop = Color(0xFFB8B2C8).copy(alpha = 0.16f)
    val glassBottom = Color(0xFF19151F).copy(alpha = 0.24f)
    val rimTop = Color(0xFFEAD5DF).copy(alpha = 0.52f)
    val rimBottom = Color.White.copy(alpha = 0.10f)
    fun shadeStops(reading: Boolean = false): Array<Pair<Float, Color>> = arrayOf(
        0f to Color.Black.copy(alpha = 0.60f),
        0.22f to Color.Black.copy(alpha = 0.56f),
        0.50f to Color.Black.copy(alpha = 0.56f),
        0.72f to Color.Black.copy(alpha = if (reading) 0.56f else 0.72f),
        1f to Color.Black.copy(alpha = if (reading) 0.60f else 0.96f)
    )
}

val LocalPlaybackForeground = staticCompositionLocalOf<PlaybackForeground?> { null }

/** Normal alpha compositing preserves the reference's neutral lyric ink and artwork detail.
 * Kept as a no-op at existing call sites: no screen/multiply offscreen layers on text. */
@Suppress("UNUSED_PARAMETER")
internal fun Modifier.playbackTextBlend(tokens: PlaybackForeground?): Modifier = this
