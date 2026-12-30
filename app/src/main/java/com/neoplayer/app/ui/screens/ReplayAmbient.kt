package com.neoplayer.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.DominantColorExtractor
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.replayGlassEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Phase is retained while paused: holding a story freezes ambient/kinetic motion, not just its timer. */
@Composable internal fun replayMotion(paused: Boolean = false, periodMillis: Float = 12000f): Float {
    var phase by remember { mutableFloatStateOf(0f) }
    val reduced = LocalNeoTheme.current.reducedMotion
    LaunchedEffect(paused, reduced, periodMillis) {
        if (!paused && !reduced) {
            var previous = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                phase = (phase + (now - previous).coerceIn(0, 100_000_000) / (periodMillis * 1_000_000f)) % 1f
                previous = now
            }
        }
    }
    return phase
}

/** Three sampled swatches, radial mesh blobs and a conservative contrast veil. Scoped to Replay. */
@Composable internal fun ReplayAmbient(artwork: String?, modifier: Modifier = Modifier, saturated: Boolean = false, paused: Boolean = false) {
    val context = LocalContext.current
    val dark = saturated || LocalNeoTheme.current.isDark
    var swatches by remember(artwork) { mutableStateOf(DominantColorExtractor.fallbackChameleonSwatches("Replay:$artwork")) }
    LaunchedEffect(artwork) {
        swatches = DominantColorExtractor.extractChameleonFromUri(context, artwork, "Neo Replay")
    }
    val tier = com.neoplayer.app.ui.theme.NeoVisualTier.current(LocalNeoTheme.current.reducedMotion)
    val phase = replayMotion(paused || tier == com.neoplayer.app.ui.theme.NeoVisualTier.STANDARD) * 2f * PI.toFloat()
    val colors = listOf(Color(swatches.primaryArgb), Color(swatches.secondaryArgb), Color(swatches.vibrantAccentArgb))
    Box(modifier.background(if (dark) Color(0xFF0A0A0C) else Color(0xFFF7F7FA))) {
        Canvas(Modifier.matchParentSize().then(
            if (tier == com.neoplayer.app.ui.theme.NeoVisualTier.LIQUID_GLASS) Modifier.replayGlassEffect(true)
            else Modifier.blur(tier.meshBlurDp.dp))) {
            colors.forEachIndexed { index, color ->
                val angle = phase + index * 2.1f
                val centre = Offset(size.width * (0.5f + 0.3f * cos(angle)), size.height * (0.5f + 0.3f * sin(angle)))
                drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), centre, size.maxDimension * 0.8f), size.maxDimension * 0.8f, centre)
            }
        }
        // A fixed 25% scrim cannot ensure white-text contrast on arbitrary artwork. Use a stronger
        // veil instead of promising WCAG contrast from that insufficient token alone.
        Box(Modifier.matchParentSize().background((if (dark) Color(0xFF0A0A0C) else Color.White)
            .copy(alpha = if (dark) { if (saturated) 0.58f else 0.72f } else 0.9f)))
    }
}
