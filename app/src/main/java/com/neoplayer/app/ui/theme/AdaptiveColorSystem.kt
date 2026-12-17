package com.neoplayer.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

data class ArtworkColors(val primary: Color, val secondary: Color, val canvas: Color, val bright: Boolean) {
    val ink: Color get() = if (bright) NeoLightTokens.ink else Color.White
    val muted: Color get() = ink.copy(alpha = if (bright) 0.35f else 0.45f)
    val glass: Color get() = if (bright) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.18f)
    companion object {
        private fun richColor(argb: Int): Color {
            var adjusted = argb
            // Bound every mesh endpoint, not just the canvas, for readable white foregrounds.
            while (ColorUtils.calculateLuminance(adjusted) > 0.16) adjusted = ColorUtils.blendARGB(adjusted, android.graphics.Color.BLACK, 0.08f)
            return Color(adjusted)
        }
        fun from(swatches: ChameleonSwatches): ArtworkColors = if (swatches.brightArtwork) ArtworkColors(
            lerp(Color(swatches.artworkPrimaryArgb), Color.White, 0.78f),
            lerp(Color(swatches.artworkSecondaryArgb), Color.White, 0.82f),
            lerp(Color(swatches.artworkBackdropArgb), Color.White, 0.85f), true
        ) else ArtworkColors(richColor(swatches.primaryArgb), richColor(swatches.secondaryArgb), richColor(swatches.artworkBackdropArgb), false)
    }
}

/** A local surface palette: independent of the browse theme. No nested window/system-bar side effects. */
@Composable
fun AdaptiveArtworkTheme(artworkUri: String?, seed: String, hintPrimary: Int? = null, hintSecondary: Int? = null, systemBars: Boolean = true,
    content: @Composable () -> Unit) {
    val context = LocalContext.current
    val parent = LocalNeoTheme.current
    val swatches by produceState(DominantColorExtractor.fallbackChameleonSwatches(seed, hintPrimary, hintSecondary), artworkUri, seed, hintPrimary, hintSecondary) {
        value = DominantColorExtractor.extractChameleonFromUri(context, artworkUri, seed, hintPrimary, hintSecondary)
    }
    val colors = ArtworkColors.from(swatches)
    if (systemBars) SurfaceSystemBars(colors.bright)
    val scheme = MaterialTheme.colorScheme.copy(background = colors.canvas, onBackground = colors.ink,
        surface = colors.canvas, onSurface = colors.ink, surfaceVariant = colors.glass, onSurfaceVariant = colors.muted,
        primary = parent.activeAccent, onPrimary = if (colors.bright) Color.White else NeoLightTokens.ink,
        surfaceTint = Color.Transparent, outline = colors.ink.copy(alpha = 0.12f))
    val config = parent.copy(darkTheme = !colors.bright, artworkSurface = true, ambientPrimary = colors.primary,
        ambientSecondary = colors.secondary, ambientBackdrop = colors.canvas)
    CompositionLocalProvider(LocalArtworkColors provides colors, LocalNeoTheme provides config, LocalContentColor provides colors.ink) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { content() }
    }
}

@Composable
fun ArtworkMesh(modifier: Modifier = Modifier) {
    val colors = LocalArtworkColors.current ?: return
    Canvas(modifier.background(colors.canvas)) {
        drawRect(Brush.radialGradient(listOf(colors.primary, Color.Transparent), Offset(size.width * 0.10f, size.height * 0.18f), size.maxDimension * 0.90f))
        drawRect(Brush.radialGradient(listOf(colors.secondary, Color.Transparent), Offset(size.width * 0.95f, size.height * 0.48f), size.maxDimension * 0.80f))
        drawRect(Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.55f), Color.Transparent), Offset(size.width * 0.25f, size.height), size.maxDimension * 0.70f))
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
