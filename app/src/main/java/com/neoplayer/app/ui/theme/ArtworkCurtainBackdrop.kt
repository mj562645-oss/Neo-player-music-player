package com.neoplayer.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import coil.request.ImageRequest

/** One persistent artwork curtain for Cover, Lyrics and Queue. Only foregrounds change.
 * Sharp upper artwork dissolves into the dark adaptive mesh; never dims foreground controls.
 * Hosted inside the existing status-padded player boundary, not under the status bar.
 */
@Composable
internal fun ArtworkCurtainBackdrop(artworkUri: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduced = LocalNeoTheme.current.reducedMotion
    val request = remember(context, artworkUri, reduced) {
        ImageRequest.Builder(context).data(artworkUri).size(1440)
            .crossfade(if (reduced) 0 else 450).build()
    }
    Box(modifier.testTag("now_playing_artwork_curtain")) {
        ArtworkMesh(Modifier.fillMaxSize(), artworkUri)
        AsyncImage(model = request, contentDescription = null,
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(.76f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(
                        0f to Color.White, .57f to Color.White,
                        .74f to Color.White.copy(alpha = .92f),
                        .88f to Color.White.copy(alpha = .40f), 1f to Color.Transparent
                    ), blendMode = BlendMode.DstIn)
                })
        // Transparent over the cover's focal area, dark behind metadata and transport.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = .12f),
            .38f to Color.Transparent,
            .58f to Color(0xFF111010).copy(alpha = .22f),
            .72f to Color(0xFF111010).copy(alpha = .42f),
            1f to Color(0xFF111010).copy(alpha = .50f)
        )))
    }
}
