package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag

/** Fade only lyric text beneath the controls, leaving the shared artwork untouched.
 * Offscreen DstIn works on API29+, unlike sampling/RenderEffect-based dock backgrounds.
 */
internal fun lyricsDockTextMaskStops(visibility: Float): Array<Pair<Float, Color>> {
    val amount = visibility.coerceIn(0f, 1f)
    return arrayOf(0f to Color.White, .45f to Color.White,
        .72f to Color.White.copy(alpha = 1f - .72f * amount),
        1f to Color.White.copy(alpha = 1f - amount))
}

internal fun Modifier.lyricsDockTextFade(visibility: Float): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(*lyricsDockTextMaskStops(visibility)), blendMode = BlendMode.DstIn)
        }

/** Transparent measured slot retained so dock/control bounds never jump during auto-hide.
 * The actual dock background is the persistent Now Playing artwork layer underneath it.
 */
@Composable
internal fun LyricsControlScrim(modifier: Modifier = Modifier) {
    Box(modifier.testTag("lyrics_control_scrim"))
}
