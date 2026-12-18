package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import com.neoplayer.app.ui.theme.*

internal fun lyricsControlShadeStops(visibility: Float): Array<Pair<Float, Color>> {
    val amount = visibility.coerceIn(0f, 1f)
    val shadow = Color(0xFF0A0A0E)
    return arrayOf(0f to shadow.copy(alpha = 0f),
        0.20f to shadow.copy(alpha = 0.78f * amount),
        0.65f to shadow.copy(alpha = 0.94f * amount),
        1f to shadow.copy(alpha = 0.16f + 0.78f * amount))
}

/** A masked 16px sample of lyrics ONLY, shaded before controls are drawn. The blur becomes
 * progressively visible down the gradient; neither the icons nor slider thumbs enter the sample.
 * API 29/30 retains the same shadow/fade without RenderEffect. No bitmap readbacks. */
@Composable
internal fun LyricsControlScrim(visibility: Float, backdrop: WideGlassBackdrop?, modifier: Modifier = Modifier) {
    val strength = visibility.coerceIn(0f, 1f)
    val light = LocalPlaybackForeground.current?.deepInk == true
    Box(modifier.clipToBounds().testTag("lyrics_control_scrim")) {
        if (strength > 0f && backdrop != null && supportsWideGlassSampling(android.os.Build.VERSION.SDK_INT)) CompositionLocalProvider(LocalWideGlassBackdrop provides backdrop) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = strength
                compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithCache {
                val mask = Brush.verticalGradient(0f to Color.Transparent, 0.28f to Color.Black, 1f to Color.Black)
                onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) }
            }.sampleWideGlassBackdrop(16f, 1f))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(*(if (light) lightLyricsControlShadeStops(strength) else lyricsControlShadeStops(strength)))))
    }
}

internal fun lightLyricsControlShadeStops(visibility: Float): Array<Pair<Float, Color>> {
    val amount = visibility.coerceIn(0f, 1f)
    return arrayOf(0f to LightPlaybackStyle.frost.copy(alpha = 0f),
        0.20f to LightPlaybackStyle.frost.copy(alpha = 0.78f * amount),
        0.65f to LightPlaybackStyle.frost.copy(alpha = 0.94f * amount),
        1f to LightPlaybackStyle.frost.copy(alpha = 0.16f + 0.78f * amount))
}
