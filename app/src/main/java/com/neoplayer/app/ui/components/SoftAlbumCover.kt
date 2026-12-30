package com.neoplayer.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** A normally measured, sharp cover with a narrow feather, not a full-screen wallpaper.
 * DstIn is isolated to the cover so its transparent perimeter reveals the shared blur.
 * Thumbnails stay crisp; there is no raised shadow or added white frame.
 */
@Composable
internal fun SoftAlbumCover(artworkUri: String?, seed: String, softenEdges: Boolean,
    modifier: Modifier = Modifier) {
    val edge = if (softenEdges) Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(
                0f to Color.Transparent, .035f to Color.White,
                .965f to Color.White, 1f to Color.Transparent
            ), blendMode = BlendMode.DstIn)
            drawRect(Brush.verticalGradient(
                0f to Color.Transparent, .035f to Color.White,
                .965f to Color.White, 1f to Color.Transparent
            ), blendMode = BlendMode.DstIn)
        } else Modifier
    NeoAlbumArtwork(artworkUri, seed,
        modifier.testTag("soft_album_cover").then(edge),
        cornerRadius = if (softenEdges) 16.dp else 8.dp)
}
