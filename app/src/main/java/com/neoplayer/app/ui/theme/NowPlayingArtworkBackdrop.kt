package com.neoplayer.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import coil.memory.MemoryCache
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun artworkDissolveAlpha(fraction: Float): Float {
    val t = ((fraction - .58f) / .42f).coerceIn(0f, 1f)
    // Smoothstep has zero slope at both ends, avoiding a visible feather-start line.
    return 1f - t * t * (3f - 2f * t)
}

internal fun adaptiveArtworkScrim(): Array<Pair<Float, Color>> = arrayOf(
    0f to Color.Black.copy(alpha = .30f), .18f to Color.Black.copy(alpha = .08f),
    .55f to Color.Black.copy(alpha = .32f), 1f to Color.Black.copy(alpha = .48f)
)

internal fun missingArtworkColors(seed: String): List<Color> {
    val hue = (seed.hashCode().toLong() and 0x7fffffffL).rem(360).toFloat()
    return listOf(
        Color(ColorUtils.HSLToColor(floatArrayOf(hue, .22f, .15f))),
        Color(ColorUtils.HSLToColor(floatArrayOf((hue + 36f) % 360f, .18f, .115f))),
        Color(ColorUtils.HSLToColor(floatArrayOf((hue + 60f) % 360f, .08f, .075f)))
    )
}

/** Real Gaussian fallback: downscaling alone is not a Gaussian blur. Source is never mutated. */
internal suspend fun adaptiveArtworkBlur(input: Bitmap, widthDp: Float, heightDp: Float): Bitmap =
    withContext(Dispatchers.Default) {
        val tiny = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val saturation = android.graphics.ColorMatrix().apply { setSaturation(1.18f) }
        Canvas(tiny).drawBitmap(input, null, android.graphics.Rect(0, 0, 32, 32),
            Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = android.graphics.ColorMatrixColorFilter(saturation)
            })
        val pixels = IntArray(32 * 32)
        tiny.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        val channels = (0..2).map { channel ->
            gaussianPlane(FloatArray(pixels.size) { ((pixels[it] ushr (16 - channel * 8)) and 255).toFloat() },
                90f * 32 / widthDp.coerceAtLeast(32f), 90f * 32 / heightDp.coerceAtLeast(32f))
        }
        for (i in pixels.indices) pixels[i] = android.graphics.Color.rgb(
            channels[0][i].roundToInt().coerceIn(0, 255),
            channels[1][i].roundToInt().coerceIn(0, 255),
            channels[2][i].roundToInt().coerceIn(0, 255))
        tiny.setPixels(pixels, 0, 32, 0, 0, 32, 32)
        tiny
    }

private data class ArtworkFrame(val identity: String, val sharp: ImageBitmap?, val blurred: ImageBitmap?)

/** Two image layers, one crossfade clock, no opaque gray/charcoal lower-region replacement.
 * Host inside the player's status-padded boundary. Both modes keep this same composable alive.
 */
@Composable
internal fun NowPlayingArtworkBackdrop(artworkUri: String?, seed: String, showArtwork: Boolean,
    modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduced = LocalNeoTheme.current.reducedMotion
    val modern = Build.VERSION.SDK_INT >= 31
    val visibility by animateFloatAsState(if (showArtwork) 1f else 0f,
        tween(if (reduced) 0 else 300), label = "sharpArtworkReadingFade")
    val saturation = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.18f) }) }
    val feather = remember { Array(25) { index ->
        val f = index / 24f
        f to Color.Black.copy(alpha = artworkDissolveAlpha(f))
    } }
    BoxWithConstraints(modifier.clipToBounds().testTag("now_playing_orbit_background")) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        // Keep the last successfully loaded frame visible until both incoming layers are ready.
        val frame by produceState(ArtworkFrame("fallback:$seed", null, null), artworkUri, seed, modern, widthDp, heightDp) {
            if (artworkUri.isNullOrBlank()) {
                value = ArtworkFrame("fallback:$seed", null, null)
            } else {
                val result = context.imageLoader.execute(ImageRequest.Builder(context).data(artworkUri)
                    .allowHardware(false).size(1280).build())
                val bitmap = withContext(Dispatchers.Default) { (result as? SuccessResult)?.drawable?.toBitmap() }
                if (bitmap != null) {
                    val sharp = bitmap.asImageBitmap()
                    val blurred = if (modern) null else {
                        val cacheKey = MemoryCache.Key("neo-paired-blur90-sat118-v1:$artworkUri:$widthDp:$heightDp")
                        val cached = context.imageLoader.memoryCache?.get(cacheKey)?.bitmap
                        val processed = cached ?: adaptiveArtworkBlur(bitmap, widthDp, heightDp).also {
                            context.imageLoader.memoryCache?.set(cacheKey, MemoryCache.Value(it))
                        }
                        processed.asImageBitmap()
                    }
                    value = ArtworkFrame("$artworkUri:$widthDp:$heightDp", sharp, blurred)
                } else value = ArtworkFrame("fallback:$seed", null, null)
            }
        }
        val fallback = remember(seed) { Brush.verticalGradient(missingArtworkColors(seed)) }
        // Fallback is also present during an uncached first load, never fabricated cover art.
        Box(Modifier.fillMaxSize().background(fallback))
        Crossfade(frame, animationSpec = tween(if (reduced) 0 else 450),
            label = "pairedArtworkCrossfade", modifier = Modifier.fillMaxSize()) { current ->
            Box(Modifier.fillMaxSize()) {
                if (current.sharp != null) {
                    val blurModifier = if (modern) Modifier.blur(90.dp, BlurredEdgeTreatment.Unbounded) else Modifier
                    Image(current.blurred ?: current.sharp, null,
                        Modifier.fillMaxSize().graphicsLayer { scaleX = 1.18f; scaleY = 1.18f }
                            .then(blurModifier).testTag("adaptive_fullscreen_artwork_blur"),
                        contentScale = ContentScale.Crop,
                        colorFilter = if (modern) saturation else null,
                        filterQuality = if (modern) FilterQuality.Medium else FilterQuality.High)
                    Image(current.sharp, null,
                        Modifier.fillMaxWidth().fillMaxHeight(.60f)
                            .testTag("immersive_integrated_artwork")
                            .graphicsLayer { alpha = visibility; compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(Brush.verticalGradient(*feather), blendMode = BlendMode.DstIn)
                            }, contentScale = ContentScale.Crop)
                } else Box(Modifier.fillMaxSize().background(fallback))
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*adaptiveArtworkScrim()))
            .testTag("now_playing_artwork_shade"))
    }
}
