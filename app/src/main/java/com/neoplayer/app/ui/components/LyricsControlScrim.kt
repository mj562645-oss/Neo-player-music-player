package com.neoplayer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import com.neoplayer.app.ui.theme.*

/** Samples only the recorded lyric pane, never the buttons or the complete window. API 29/30
 * retain the same shadow dissolve without RenderEffect. One layer, no per-line bitmap readbacks. */
@Composable
internal fun LyricsControlScrim(visible: Boolean, backdrop: WideGlassBackdrop?, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    val strength by animateFloatAsState(if (visible) 1f else 0f,
        tween(if (neo.reducedMotion) 0 else 220), label = "lyricsControlShadow")
    val shadow = LocalArtworkColors.current?.canvas ?: androidx.compose.material3.MaterialTheme.colorScheme.background
    Box(modifier.testTag("lyrics_control_scrim")) {
        CompositionLocalProvider(LocalWideGlassBackdrop provides backdrop) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = strength; compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithCache {
                val mask = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black, 1f to Color.Black)
                onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) }
            }.sampleWideGlassBackdrop(16f, 1f))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to shadow.copy(alpha = 0f), 0.42f to shadow.copy(alpha = 0.78f * strength),
            0.78f to shadow.copy(alpha = 0.94f * strength),
            1f to shadow.copy(alpha = 0.18f + 0.76f * strength))))
    }
}
