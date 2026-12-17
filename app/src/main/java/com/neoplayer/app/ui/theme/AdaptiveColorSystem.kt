package com.neoplayer.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat

object NeoLightTokens {
    val canvas = Color.White
    val grouped = Color(0xFFF2F2F7)
    val ink = Color(0xFF1C1C1E)
    val metadata = Color(0xFF8E8E93)
    val chevron = Color(0xFFC7C7CC)
    val coral = Color(0xFFFA2D48)
    val divider = Color(0xFF3C3C43).copy(alpha = 0.12f)
}

internal fun neoLightColorScheme(accent: Color = NeoLightTokens.coral) = lightColorScheme(
    primary = accent, onPrimary = Color.White,
    secondary = accent, onSecondary = Color.White,
    background = NeoLightTokens.canvas, onBackground = Color.Black,
    surface = NeoLightTokens.grouped, onSurface = NeoLightTokens.ink,
    surfaceVariant = NeoLightTokens.grouped, onSurfaceVariant = NeoLightTokens.metadata,
    surfaceContainer = NeoLightTokens.grouped, surfaceContainerHigh = NeoLightTokens.grouped,
    surfaceContainerHighest = NeoLightTokens.grouped, surfaceContainerLow = NeoLightTokens.grouped,
    surfaceContainerLowest = NeoLightTokens.canvas, surfaceBright = NeoLightTokens.canvas,
    surfaceTint = Color.Transparent, outline = NeoLightTokens.divider, outlineVariant = NeoLightTokens.divider,
    primaryContainer = accent.copy(alpha = 0.10f), onPrimaryContainer = accent,
    inverseSurface = NeoLightTokens.ink, inverseOnSurface = Color.White
)

val LocalGroupedSurface = staticCompositionLocalOf { false }
val LocalArtworkColors = staticCompositionLocalOf<ArtworkColors?> { null }

data class ArtworkColors(val primary: Color, val secondary: Color, val canvas: Color, val bright: Boolean, val playbackSurface: Boolean = false, val foreground: PlaybackForeground? = null) {
    val ink: Color get() = foreground?.primary ?: if (bright) NeoLightTokens.ink else Color.White
    val muted: Color get() = foreground?.metadata ?: ink.copy(alpha = if (playbackSurface) 0.65f else if (bright) 0.35f else 0.45f)
    val glass: Color get() = if (playbackSurface) Color.White.copy(alpha = if (bright) 0.65f else 0.09f) else if (bright) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.18f)
    companion object {
        private fun richColor(argb: Int, maxLuminance: Double = 0.16): Color {
            var adjusted = argb
            // Bound every mesh endpoint, not just the canvas, for readable white foregrounds.
            while (ColorUtils.calculateLuminance(adjusted) > maxLuminance) adjusted = ColorUtils.blendARGB(adjusted, android.graphics.Color.BLACK, 0.08f)
            return Color(adjusted)
        }
        /** The pastel wash is bounded before choosing ink; raw cover brightness never overrides
         * a listener's dark appearance. Foregrounds are scoped to playback, not browse/details. */
        fun playback(swatches: ChameleonSwatches, dark: Boolean): ArtworkColors {
            val dominant = Color(swatches.artworkBackdropArgb)
            val base = if (dark) Color(0xFF0E0E12) else lightPlaybackWash(swatches.artworkBackdropArgb)
            val primary = if (dark) richColor(swatches.primaryArgb, 0.12) else lightPlaybackWash(swatches.artworkPrimaryArgb)
            val secondary = if (dark) richColor(swatches.secondaryArgb, 0.12) else lightPlaybackWash(swatches.artworkSecondaryArgb)
            // All mesh endpoints are known opaque colors. Use their darkest luminance so a pale
            // corner cannot select ink while another corner still needs white text.
            val luminance = listOf(base, primary, secondary).minOf { ColorUtils.calculateLuminance(it.toArgb()) }
            val foreground = PlaybackForeground.resolve(dominant, Color(swatches.artworkPrimaryArgb), dark, luminance)
            return ArtworkColors(primary, secondary, base, foreground.deepInk, true, foreground)
        }
        fun from(swatches: ChameleonSwatches): ArtworkColors = if (swatches.brightArtwork) ArtworkColors(
            lerp(Color(swatches.artworkPrimaryArgb), Color.White, 0.78f),
            lerp(Color(swatches.artworkSecondaryArgb), Color.White, 0.82f),
            lerp(Color(swatches.artworkBackdropArgb), Color.White, 0.85f), true
        ) else ArtworkColors(richColor(swatches.primaryArgb), richColor(swatches.secondaryArgb), richColor(swatches.artworkBackdropArgb), false)
    }
}

/** Same bounded image transform for both the sampled mesh and blurred artwork. Lift dark
 * covers without flipping appearance; keep white/pastel covers below the #F8F8FA white point. */
internal fun playbackArtworkMatrix(light: Boolean): ColorMatrix = ColorMatrix().apply {
    setToSaturation(if (light) 0.60f else 1.5f)
    if (light) for (row in 0..2) for (column in 0..4) {
        values[row * 5 + column] *= (if (row == 2) 250f else 248f) / 255f
    }
}

internal fun lightPlaybackWash(argb: Int): Color {
    val matrix = playbackArtworkMatrix(true).values
    val source = floatArrayOf(android.graphics.Color.red(argb).toFloat(), android.graphics.Color.green(argb).toFloat(), android.graphics.Color.blue(argb).toFloat())
    fun channel(row: Int): Int = (source.indices.sumOf { (source[it] * matrix[row * 5 + it]).toDouble() }).toInt().coerceIn(0, if (row == 2) 250 else 248)
    val tint = Color(android.graphics.Color.rgb(channel(0), channel(1), channel(2)))
    return albumMix(Color(0xFFF8F8FA), tint, 0.18f)
}

/** A local surface palette: independent of the browse theme. No nested window/system-bar side effects. */
@Composable
fun AdaptiveArtworkTheme(artworkUri: String?, seed: String, hintPrimary: Int? = null, hintSecondary: Int? = null, systemBars: Boolean = true, followAppearance: Boolean = false,
    content: @Composable () -> Unit) {
    val context = LocalContext.current
    val parent = LocalNeoTheme.current
    val swatches by produceState(DominantColorExtractor.fallbackChameleonSwatches(seed, hintPrimary, hintSecondary), artworkUri, seed, hintPrimary, hintSecondary) {
        value = DominantColorExtractor.extractChameleonFromUri(context, artworkUri, seed, hintPrimary, hintSecondary)
    }
    val colors = if (followAppearance) ArtworkColors.playback(swatches, parent.isDark) else ArtworkColors.from(swatches)
    if (systemBars) SurfaceSystemBars(colors.bright)
    val scheme = MaterialTheme.colorScheme.copy(background = colors.canvas, onBackground = colors.ink,
        surface = colors.canvas, onSurface = colors.ink, surfaceVariant = colors.glass, onSurfaceVariant = colors.muted,
        primary = parent.activeAccent, onPrimary = if (colors.bright) Color.White else NeoLightTokens.ink,
        surfaceTint = Color.Transparent, outline = colors.ink.copy(alpha = 0.12f))
    val config = parent.copy(darkTheme = !colors.bright, artworkSurface = true, ambientPrimary = colors.primary,
        ambientSecondary = colors.secondary, ambientBackdrop = colors.canvas)
    val layer = if (followAppearance) rememberGraphicsLayer() else null
    val ownBackdrop = remember(layer) { layer?.let { if (supportsWideGlassSampling(android.os.Build.VERSION.SDK_INT)) WideGlassBackdrop(it) else null } }
    CompositionLocalProvider(LocalWideGlass provides (followAppearance || LocalWideGlass.current),
        LocalWideGlassBackdrop provides (if (followAppearance) ownBackdrop else LocalWideGlassBackdrop.current), LocalArtworkColors provides colors, LocalPlaybackForeground provides colors.foreground, LocalNeoTheme provides config, LocalContentColor provides colors.ink) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { content() }
    }
}

@Composable
fun ArtworkMesh(modifier: Modifier = Modifier, artworkUri: String? = null) {
    val colors = LocalArtworkColors.current ?: return
    val backdrop = if (colors.playbackSurface) LocalWideGlassBackdrop.current else null
    val context = LocalContext.current
    val modernBlur = android.os.Build.VERSION.SDK_INT >= 31
    val reducedMotion = LocalNeoTheme.current.reducedMotion
    val request = remember(artworkUri, modernBlur, reducedMotion, context) {
        ImageRequest.Builder(context).data(artworkUri).allowHardware(false).size(512)
            .crossfade(if (reducedMotion) 0 else 350)
            .apply { if (!modernBlur) transformations(AmbientArtworkBlur()) }.build()
    }
    val imageFilter = remember(colors.bright) { ColorFilter.colorMatrix(playbackArtworkMatrix(colors.bright)) }
    Box(modifier.recordWideGlassBackdrop(backdrop).background(colors.canvas)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.radialGradient(listOf(colors.primary, Color.Transparent), Offset(size.width * 0.10f, size.height * 0.18f), size.maxDimension * 0.90f))
            drawRect(Brush.radialGradient(listOf(colors.secondary, Color.Transparent), Offset(size.width * 0.95f, size.height * 0.48f), size.maxDimension * 0.80f))
            drawRect(Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.55f), Color.Transparent), Offset(size.width * 0.25f, size.height), size.maxDimension * 0.70f))
        }
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = imageFilter,
                modifier = Modifier.fillMaxSize().testTag("now_playing_ambient_artwork").graphicsLayer {
                    scaleX = 1.18f; scaleY = 1.18f
                    alpha = if (colors.bright) 1f else 0.38f
                    if (modernBlur) renderEffect = BlurEffect(80f, 80f, TileMode.Clamp)
                })
            // A final 82% white veil bounds even a black pixel in the blurred image to the
            // requested pastel family, consistent with foreground luminance selection above.
            if (colors.bright && colors.playbackSurface) Box(Modifier.fillMaxSize().background(Color(0xFFF8F8FA).copy(alpha = 0.82f)))
            // Even an all-white cover must not wash out white transport/metadata ink.
            if (!colors.bright) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))
        }
    }
}

/** One ordered registry avoids a dismissed queue restoring browse icons over an open player. */
internal class SystemBarPolarity {
    private val layers = mutableStateListOf<Pair<Any, Boolean>>()
    val lightIconsBackground: Boolean? get() = layers.lastOrNull()?.second
    fun update(token: Any, bright: Boolean) {
        val index = layers.indexOfFirst { it.first === token }
        if (index < 0) layers += token to bright
        else if (layers[index].second != bright) layers[index] = token to bright
    }
    fun remove(token: Any) { layers.removeAll { it.first === token } }
}
internal val LocalSystemBarPolarity = staticCompositionLocalOf<SystemBarPolarity?> { null }

@Composable
internal fun SurfaceSystemBars(bright: Boolean) {
    val registry = LocalSystemBarPolarity.current
    val token = remember { Any() }
    DisposableEffect(registry, token) { registry?.update(token, bright); onDispose { registry?.remove(token) } }
    SideEffect { registry?.update(token, bright) }
}
