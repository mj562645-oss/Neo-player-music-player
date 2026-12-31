package com.neoplayer.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import coil.request.ImageRequest

/** Aspect-preserving integration, never a cropped screen-sized cover or a floating card.
 * A single persistent atmosphere remains underneath Cover, Lyrics and Queue. Sharp art
 * fades out for reading while the blurred copy and palette lighting keep their identity.
 */
@Composable
internal fun ImmersiveAlbumBackdrop(artworkUri: String?, showArtwork: Boolean,
    modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduced = LocalNeoTheme.current.reducedMotion
    var previousKey by remember { mutableStateOf<String?>(null) }
    val key = artworkUri?.let { "neo-immersive-original-v1:$it" }
    val request = remember(context, artworkUri, reduced) {
        ImageRequest.Builder(context).data(artworkUri).size(1280).memoryCacheKey(key)
            .placeholderMemoryCacheKey(previousKey).crossfade(if (reduced) 0 else 600).build()
    }
    var aspect by remember { mutableFloatStateOf(1f) }
    val visibility by animateFloatAsState(if (showArtwork) 1f else 0f,
        tween(if (reduced) 0 else 420), label = "immersiveArtVisibility")
    BoxWithConstraints(modifier.testTag("immersive_album_environment")) {
        ArtworkMesh(Modifier.fillMaxSize(), artworkUri)
        val artHeight = minOf(maxHeight * .80f, maxWidth / aspect)
        if (!artworkUri.isNullOrBlank()) AsyncImage(request, contentDescription = null,
            contentScale = ContentScale.Fit, alignment = Alignment.TopCenter,
            onSuccess = { result ->
                val drawable = result.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
                    aspect = (drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight).coerceIn(.1f, 10f)
                previousKey = key
            }, modifier = Modifier.align(Alignment.TopCenter).width(artHeight * aspect).height(artHeight)
                .testTag("immersive_integrated_artwork")
                .graphicsLayer { alpha = visibility; compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(
                        0f to Color.Transparent, .035f to Color.White,
                        .48f to Color.White, .72f to Color.White.copy(alpha = .85f),
                        .90f to Color.White.copy(alpha = .28f), 1f to Color.Transparent
                    ), blendMode = BlendMode.DstIn)
                    drawRect(Brush.horizontalGradient(
                        0f to Color.Transparent, .06f to Color.White,
                        .94f to Color.White, 1f to Color.Transparent
                    ), blendMode = BlendMode.DstIn)
                })
        // Background only. Never applies opacity to the foreground lyrics or controls.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = .62f),
            .20f to Color.Black.copy(alpha = .28f), .35f to Color.Transparent,
            .48f to Color(0xFF111010).copy(alpha = .58f),
            .73f to Color(0xFF111010).copy(alpha = .46f),
            1f to Color(0xFF111010).copy(alpha = .46f)
        )))
    }
}
