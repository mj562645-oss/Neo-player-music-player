package com.neoplayer.app.ui.theme

import androidx.compose.animation.core.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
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

data class ArtworkColors(val primary: Color, val secondary: Color, val canvas: Color, val bright: Boolean, val playbackSurface: Boolean = false, val foreground: PlaybackForeground? = null, val meshExtras: List<Color> = emptyList(), val transitionFrost: Float = .72f) {
    val ink: Color get() = foreground?.primary ?: if (bright) NeoLightTokens.ink else Color.White
    val muted: Color get() = foreground?.metadata ?: ink.copy(alpha = if (playbackSurface) 0.65f else if (bright) 0.35f else 0.45f)
    val glass: Color get() = if (foreground?.deepInk == true) LightPlaybackStyle.glassTop else if (playbackSurface) PlaybackReferenceStyle.glassTop else if (bright) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.18f)
    companion object {
        private fun richColor(argb: Int, maxLuminance: Double = 0.16): Color {
            var adjusted = argb
            // Bound every mesh endpoint, not just the canvas, for readable white foregrounds.
            while (ColorUtils.calculateLuminance(adjusted) > maxLuminance) adjusted = ColorUtils.blendARGB(adjusted, android.graphics.Color.BLACK, 0.08f)
            return Color(adjusted)
        }
        /** Same artwork-first playback composition in both appearances; only the light shade
         * and foreground polarity differ. Dark reference tokens are deliberately unchanged. */
        fun playback(swatches: ChameleonSwatches, dark: Boolean, hasArtwork: Boolean = true): ArtworkColors =
            if (!dark) WhiteGlowPlaybackStyle.colors(swatches) else ArtworkColors(
            richColor(swatches.artworkPrimaryArgb, 0.16), richColor(swatches.artworkSecondaryArgb, 0.16),
            PlaybackReferenceStyle.canvas, false, true, PlaybackForeground.reference()
        )
        fun from(swatches: ChameleonSwatches): ArtworkColors = if (swatches.brightArtwork) ArtworkColors(
            lerp(Color(swatches.artworkPrimaryArgb), Color.White, 0.78f),
            lerp(Color(swatches.artworkSecondaryArgb), Color.White, 0.82f),
            lerp(Color(swatches.artworkBackdropArgb), Color.White, 0.85f), true
        ) else ArtworkColors(richColor(swatches.primaryArgb), richColor(swatches.secondaryArgb), richColor(swatches.artworkBackdropArgb), false)
    }
}

/** Browse/detail backgrounds retain their existing transforms; playback keeps source artwork. */
internal fun playbackArtworkMatrix(light: Boolean): ColorMatrix = ColorMatrix().apply {
    setToSaturation(if (light) 0.60f else 1.5f)
    if (light) for (row in 0..2) for (column in 0..4) {
        values[row * 5 + column] *= (if (row == 2) 250f else 248f) / 255f
    }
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
    val colors = when {
        followAppearance -> ArtworkColors.playback(swatches, parent.isDark,
            !artworkUri.isNullOrBlank() || (hintPrimary != null && hintPrimary != 0xFF2B1B24.toInt()))
        else -> ArtworkColors.from(swatches)
    }
    val lightInk = colors.foreground?.takeIf { it.deepInk }
    if (systemBars) SurfaceSystemBars(if(followAppearance) !parent.isDark else colors.bright)
    val scheme = MaterialTheme.colorScheme.copy(background = colors.canvas, onBackground = colors.ink,
        surface = colors.canvas, onSurface = colors.ink, surfaceVariant = colors.glass, onSurfaceVariant = colors.muted,
        primary = lightInk?.primary ?: parent.activeAccent, onPrimary = if (colors.bright) Color.White else NeoLightTokens.ink,
        surfaceTint = Color.Transparent, outline = colors.ink.copy(alpha = 0.12f))
    val config = parent.copy(darkTheme = !colors.bright, artworkSurface = true, ambientPrimary = colors.primary,
        ambientSecondary = colors.secondary, ambientBackdrop = colors.canvas,
        palette = if (lightInk != null) parent.palette.copy(accent = lightInk.primary) else parent.palette,
        chameleonAccent = lightInk?.primary ?: parent.chameleonAccent)
    val layer = if (followAppearance) rememberGraphicsLayer() else null
    val ownBackdrop = remember(layer) { layer?.let { if (supportsWideGlassSampling(android.os.Build.VERSION.SDK_INT)) WideGlassBackdrop(it) else null } }
    CompositionLocalProvider(LocalPlaybackAlbumSwatches provides swatches, LocalPlaybackShellLight provides (followAppearance && !parent.isDark), LocalWideGlass provides (followAppearance || LocalWideGlass.current),
        LocalWideGlassBackdrop provides (if (followAppearance) ownBackdrop else LocalWideGlassBackdrop.current), LocalArtworkColors provides colors, LocalPlaybackForeground provides colors.foreground, LocalNeoTheme provides config, LocalContentColor provides colors.ink) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { content() }
    }
}

@Composable
fun ArtworkMesh(modifier: Modifier = Modifier, artworkUri: String? = null, readingSurface: Boolean = false) {
    val colors = LocalArtworkColors.current ?: return
    val backdrop = if (colors.playbackSurface) LocalWideGlassBackdrop.current else null
    if(colors.playbackSurface && !readingSurface) {
        AlbumOrbitBackdrop(artworkUri,modifier.recordWideGlassBackdrop(backdrop))
        return
    }
    val context = LocalContext.current
    val modernBlur = android.os.Build.VERSION.SDK_INT >= 31
    val reducedMotion = LocalNeoTheme.current.reducedMotion
    val request = remember(artworkUri, modernBlur, reducedMotion, colors.playbackSurface, context) {
        ImageRequest.Builder(context).data(artworkUri).allowHardware(false)
            .size(if (colors.playbackSurface) 1440 else 512)
            .crossfade(if (reducedMotion) 0 else 350)
            .apply { if (!colors.playbackSurface && !modernBlur) transformations(AmbientArtworkBlur()) }.build()
    }
    val imageFilter = remember(colors.bright, colors.playbackSurface) {
        if (colors.playbackSurface) null else ColorFilter.colorMatrix(playbackArtworkMatrix(colors.bright))
    }
    ArtworkBackdropLayers(modifier.recordWideGlassBackdrop(backdrop), colors, readingSurface) {

        if (!artworkUri.isNullOrBlank() && !(readingSurface && colors.playbackSurface)) {
            AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = imageFilter,
                modifier = Modifier.fillMaxSize().testTag("now_playing_ambient_artwork").graphicsLayer {
                    scaleX = if (colors.playbackSurface) PlaybackReferenceStyle.artworkScale else 1.18f
                    scaleY = scaleX
                    alpha = if (colors.playbackSurface || colors.bright) 1f else 0.38f
                    if (!colors.playbackSurface && modernBlur) renderEffect = BlurEffect(80f, 80f, TileMode.Clamp)
                })
            if (!colors.playbackSurface && !colors.bright) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))
        }
    }
}

/** Shared layer compositor: known artwork in tests passes through the same shade as Coil art. */
@Composable
internal fun ArtworkBackdropLayers(modifier: Modifier, colors: ArtworkColors, readingSurface: Boolean = false, artwork: @Composable () -> Unit) {
    val motion=colors.playbackSurface && !LocalNeoTheme.current.reducedMotion
    val drift=if(motion) {
        val transition=rememberInfiniteTransition(label="artworkMeshDrift")
        val phase by transition.animateFloat(0f,1f,infiniteRepeatable(tween(18000,easing=LinearEasing),RepeatMode.Reverse),label="meshPhase")
        phase
    } else 0f
    Box(modifier.background(colors.canvas)) {
        artwork()
        Canvas(Modifier.fillMaxSize()) {
            if(colors.playbackSurface) {
                val end=size.height*.52f
                val start=(end-50.dp.toPx()).coerceAtLeast(0f)/size.height
                val top=if(colors.bright) LightPlaybackStyle.frost.copy(alpha=colors.transitionFrost) else Color.Transparent
                drawRect(Brush.verticalGradient(0f to top,start to top,.52f to colors.canvas,1f to colors.canvas))
            }
        }
        val lightMesh=colors.playbackSurface
        val meshModifier=Modifier.fillMaxSize().then(if(lightMesh && android.os.Build.VERSION.SDK_INT>=31) Modifier.blur(65.dp) else Modifier)
        Canvas(meshModifier) {
            val meshAlpha=if(colors.playbackSurface) .45f else 1f
            drawRect(Brush.radialGradient(listOf(colors.primary.copy(alpha=meshAlpha), Color.Transparent), Offset(size.width * (0.10f+drift*.08f), size.height * 0.18f), size.maxDimension * 0.90f))
            drawRect(Brush.radialGradient(listOf(colors.secondary.copy(alpha=meshAlpha), Color.Transparent), Offset(size.width * (0.95f-drift*.08f), size.height * 0.48f), size.maxDimension * 0.80f))
            colors.meshExtras.forEachIndexed { index,color ->
                drawRect(Brush.radialGradient(listOf(color.copy(alpha=meshAlpha),Color.Transparent),
                    Offset(size.width*(if(index%2==0) .2f+drift*.06f else .8f-drift*.06f),size.height*(.65f+index*.15f)),size.maxDimension*.65f))
            }
        }
        if(lightMesh && android.os.Build.VERSION.SDK_INT<31) {
            LegacyPastelMesh(listOf(colors.primary,colors.secondary)+colors.meshExtras,drift,
                Modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha=.45f },base=colors.canvas)
        }
        if (colors.foreground?.deepInk == true) {
            Box(Modifier.fillMaxSize().testTag("light_playback_artwork_shade"))
        } else if (colors.playbackSurface) {
            // Full-window shade is recorded together with the art for real glass sampling.
            // It is continuous: no rectangular opaque plate underneath the bottom controls.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*PlaybackReferenceStyle.shadeStops(readingSurface)))
                .testTag("now_playing_artwork_shade"))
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
