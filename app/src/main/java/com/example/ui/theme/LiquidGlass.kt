package com.example.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun Modifier.liquidGlass(
    shape: Shape? = null,
    style: GlassStyle? = null,
    accentTint: Color? = null,
    highlightBorder: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier = composed {
    val neo = LocalNeoTheme.current
    val resolvedShape = shape ?: RoundedCornerShape(neo.cornerStyle.cardRadius)
    val resolvedStyle = style ?: neo.glassStyle
    val accent = accentTint ?: neo.activeAccent
    val chameleonTint = neo.chameleonSurfaceTint

    val surfaceBrush = when (resolvedStyle) {
        GlassStyle.FROSTED -> {
            if (neo.isDark) {
                val topBase = lerp(Color(0xFF1D202A), chameleonTint, if (neo.hasActiveTrackArt) 0.16f else 0.05f)
                val botBase = lerp(Color(0xFF13161E), neo.ambientBackdrop, if (neo.hasActiveTrackArt) 0.30f else 0.10f)
                Brush.linearGradient(
                    colors = listOf(
                        topBase.copy(alpha = 0.72f),
                        botBase.copy(alpha = 0.80f)
                    )
                )
            } else {
                val topLight = lerp(Color.White, chameleonTint, 0.06f)
                Brush.linearGradient(
                    colors = listOf(
                        topLight.copy(alpha = 0.82f),
                        Color(0xFFF0F3FA).copy(alpha = 0.88f)
                    )
                )
            }
        }
        GlassStyle.CLEAR -> {
            if (neo.isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        lerp(Color.White, chameleonTint, 0.25f).copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.04f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.50f),
                        Color.White.copy(alpha = 0.28f)
                    )
                )
            }
        }
        GlassStyle.TINTED -> {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = if (neo.isDark) 0.22f else 0.14f),
                    (if (neo.isDark) Color(0xFF13161E) else Color.White).copy(alpha = 0.80f)
                )
            )
        }
        GlassStyle.SOLID -> {
            val solidColor = if (neo.isDark) {
                lerp(Color(0xFF171A23), chameleonTint, if (neo.hasActiveTrackArt) 0.10f else 0f)
            } else Color(0xFFFFFFFF)
            Brush.linearGradient(listOf(solidColor, solidColor))
        }
    }

    val rimBrush = if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(accent.copy(alpha = 0.90f), accent.copy(alpha = 0.45f))
        )
    } else if (neo.isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                chameleonTint.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.06f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.90f),
                Color.Black.copy(alpha = 0.08f)
            )
        )
    }

    val phaserState = LocalGlassPhaserState.current
    val phaserMode = neo.glassPhaserMode

    this
        .clip(resolvedShape)
        .background(brush = surfaceBrush, shape = resolvedShape)
        .border(BorderStroke(borderWidth, rimBrush), shape = resolvedShape)
        .drawWithContent {
            drawContent()
            if (resolvedStyle != GlassStyle.SOLID) {
                val phaserActive = phaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                val phase = if (phaserActive) phaserState.value else 0f
                val sweepFrac = if (phaserActive) (sin(phase) * 0.5f + 0.5f) else 0.5f

                if (phaserActive && (highlightBorder || phaserMode == GlassPhaserMode.PULSE || resolvedStyle == GlassStyle.TINTED)) {
                    val beamCenterX = size.width * (-0.25f + sweepFrac * 1.5f)
                    val beamSpan = size.width * 0.55f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                accent.copy(alpha = if (neo.isDark) 0.06f else 0.05f),
                                Color.White.copy(alpha = if (neo.isDark) 0.07f else 0.14f),
                                chameleonTint.copy(alpha = if (neo.isDark) 0.06f else 0.04f),
                                Color.Transparent
                            ),
                            start = Offset(beamCenterX - beamSpan, 0f),
                            end = Offset(beamCenterX + beamSpan, size.height)
                        )
                    )
                }

                // Delicate top specular refraction edge
                val glintCenter = 0.18f + sweepFrac * 0.64f
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        (glintCenter - 0.18f).coerceIn(0.02f, 0.96f) to accent.copy(alpha = if (phaserActive) 0.18f else 0.04f),
                        glintCenter to Color.White.copy(alpha = if (neo.isDark) (if (phaserActive) 0.28f else 0.14f) else 0.65f),
                        (glintCenter + 0.18f).coerceIn(0.04f, 0.98f) to chameleonTint.copy(alpha = if (phaserActive) 0.18f else 0.04f),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(size.width * 0.05f, 1f),
                    end = Offset(size.width * 0.95f, 1f),
                    strokeWidth = 1.2f
                )
            }
        }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    style: GlassStyle? = null,
    highlightBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val neo = LocalNeoTheme.current
    val resolvedShape = shape ?: RoundedCornerShape(neo.cornerStyle.cardRadius)
    val baseModifier = modifier.liquidGlass(
        shape = resolvedShape,
        style = style,
        highlightBorder = highlightBorder
    )
    val clickableModifier = if (onClick != null) {
        baseModifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = neo.activeAccent),
            onClick = onClick
        )
    } else baseModifier

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(
            modifier = clickableModifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    shape: Shape = RoundedCornerShape(50),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val neo = LocalNeoTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val primaryColor = neo.palette.accent
    val bgModifier = if (isPrimary) {
        Modifier
            .clip(shape)
            .background(
                brush = Brush.horizontalGradient(
                    listOf(primaryColor, lerp(primaryColor, neo.activeAccent, 0.35f))
                ),
                shape = shape
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
    } else {
        Modifier.liquidGlass(shape = shape)
    }

    CompositionLocalProvider(
        LocalContentColor provides if (isPrimary) Color.White else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = modifier
                .then(bgModifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = if (isPrimary) Color.White else neo.activeAccent),
                    onClick = onClick
                )
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun LiquidGlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useWhiteSelectedStyle: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }
    val selectedBg = if (useWhiteSelectedStyle) Color.White else neo.palette.accent
    val selectedContent = if (useWhiteSelectedStyle) Color(0xFF0C0E14) else Color.White

    val mod = if (selected) {
        modifier
            .clip(shape)
            .background(selectedBg, shape)
            .border(
                1.dp,
                if (useWhiteSelectedStyle) Color.White else Color.White.copy(alpha = 0.24f),
                shape
            )
    } else {
        modifier.liquidGlass(shape = shape)
    }
    CompositionLocalProvider(
        LocalContentColor provides if (selected) selectedContent else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = mod
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(Modifier.width(6.dp))
            }
            content()
        }
    }
}

/**
 * Full-bleed Chameleon Fluid Backdrop:
 * Combines blurred cover artwork with 3-zone dynamic radial light clouds
 * matching the adaptive atmospheric look of Neo Player's Now Playing, Lyrics, and Shell.
 */
@Composable
fun AmbientChromaticCanvas(
    modifier: Modifier = Modifier,
    artworkUri: String? = null,
    forceNowPlayingArtwork: Boolean = false
) {
    val neo = LocalNeoTheme.current
    val duration = if (neo.reducedMotion) 100 else 850

    val useArtColors = forceNowPlayingArtwork ||
        neo.backgroundStyle == BackgroundStyle.NOW_PLAYING_ART ||
        neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE

    val primaryGlow by animateColorAsState(
        targetValue = when {
            forceNowPlayingArtwork && neo.nowPlayingArtBackground ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.78f else 0.34f)
            useArtColors ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.44f else 0.22f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.26f else 0.14f)
            else ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.24f else 0.14f)
        },
        animationSpec = tween(duration),
        label = "ambientPrimaryGlow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when {
            forceNowPlayingArtwork && neo.nowPlayingArtBackground ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.72f else 0.30f)
            useArtColors ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.40f else 0.20f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.20f else 0.12f)
            else ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.22f else 0.12f)
        },
        animationSpec = tween(duration),
        label = "ambientSecondaryGlow"
    )

    val baseBg by animateColorAsState(
        targetValue = if (forceNowPlayingArtwork && neo.isDark) {
            lerp(Color(0xFF07090E), neo.ambientBackdrop, 0.85f)
        } else {
            MaterialTheme.colorScheme.background
        },
        animationSpec = tween(duration),
        label = "ambientBaseBg"
    )

    val shouldRenderArtBackdrop = (forceNowPlayingArtwork && neo.nowPlayingArtBackground && !artworkUri.isNullOrBlank()) ||
        (neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank()) ||
        (neo.backgroundStyle == BackgroundStyle.NOW_PLAYING_ART && !artworkUri.isNullOrBlank())

    val modelUri = when {
        neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank() && !forceNowPlayingArtwork ->
            neo.customBackgroundUri
        else -> artworkUri
    }

    Box(modifier = modifier.background(baseBg)) {
        if (shouldRenderArtBackdrop && !modelUri.isNullOrBlank()) {
            val blurRadius = (neo.glassBlurPx.coerceAtLeast(22f) * if (forceNowPlayingArtwork) 3.1f else 2.5f)
            val artAlpha = when {
                forceNowPlayingArtwork && neo.isDark -> 0.56f
                forceNowPlayingArtwork -> 0.32f
                neo.isDark -> 0.26f
                else -> 0.18f
            }
            val artModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = artAlpha
                        scaleX = 1.18f
                        scaleY = 1.18f
                        renderEffect = RenderEffect.createBlurEffect(
                            blurRadius,
                            blurRadius,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = artAlpha * 0.48f
                        scaleX = 1.12f
                        scaleY = 1.12f
                    }
            }
            AsyncImage(
                model = modelUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = artModifier
            )
        }

        val phaserState = LocalGlassPhaserState.current
        val auroraPathA = remember { Path() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val phaserActive = neo.glassPhaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                    val phase = if (phaserActive) phaserState.value else 0f
                    val driftX = if (phaserActive) cos(phase) * 0.10f else 0f
                    val driftY = if (phaserActive) sin(phase) * 0.08f else 0f

                    // Top atmospheric canopy light pool (like the More Life blue canopy or Drip or Drown teal mist)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.48f - driftX * 0.6f),
                                size.height * (0.12f + driftY * 0.5f)
                            ),
                            radius = size.maxDimension * 0.78f
                        )
                    )

                    // Center-left primary Chameleon bloom behind artwork/cards
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.28f + driftX),
                                size.height * (0.40f + driftY)
                            ),
                            radius = size.maxDimension * 0.86f
                        )
                    )

                    // Subtle lower-right harmonic counterbalance
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow.copy(alpha = secondaryGlow.alpha * 0.65f), Color.Transparent),
                            center = Offset(
                                size.width * (0.78f - driftX),
                                size.height * (0.68f - driftY)
                            ),
                            radius = size.maxDimension * 0.74f
                        )
                    )

                    if (phaserActive && !forceNowPlayingArtwork) {
                        val accentAlpha = if (neo.isDark) 0.08f else 0.06f
                        when (neo.glassPhaserMode) {
                            GlassPhaserMode.PRISM -> {
                                val sweep = sin(phase) * 0.24f + 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.activeAccent.copy(alpha = accentAlpha),
                                            Color.White.copy(alpha = if (neo.isDark) 0.04f else 0.09f),
                                            Color.Transparent
                                        ),
                                        start = Offset(size.width * (sweep - 0.55f), 0f),
                                        end = Offset(size.width * (sweep + 0.55f), size.height)
                                    )
                                )
                            }
                            GlassPhaserMode.AURORA -> {
                                val w = size.width
                                val h = size.height
                                auroraPathA.reset()
                                val yBaseA = h * 0.34f
                                auroraPathA.moveTo(0f, yBaseA)
                                val steps = 8
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val x = w * t
                                    val y = yBaseA + sin(t * 2f * PI.toFloat() + phase) * (h * 0.055f)
                                    auroraPathA.lineTo(x, y)
                                }
                                auroraPathA.lineTo(w, yBaseA + h * 0.26f)
                                auroraPathA.lineTo(0f, yBaseA + h * 0.26f)
                                auroraPathA.close()
                                drawPath(
                                    path = auroraPathA,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.activeAccent.copy(alpha = accentAlpha * 1.1f),
                                            Color.Transparent
                                        ),
                                        startY = yBaseA - h * 0.06f,
                                        endY = yBaseA + h * 0.26f
                                    )
                                )
                            }
                            GlassPhaserMode.PULSE -> {
                                val center = Offset(size.width * 0.5f, size.height * 0.42f)
                                val maxR = size.maxDimension * 0.60f
                                val baseNorm = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
                                for (ring in 0 until 2) {
                                    val progress = (baseNorm + ring / 2f) % 1f
                                    val radius = (0.18f + progress * 0.82f) * maxR
                                    val fade = (1f - progress) * (if (neo.isDark) 0.14f else 0.10f)
                                    drawCircle(
                                        color = neo.activeAccent.copy(alpha = fade),
                                        radius = radius,
                                        center = center,
                                        style = Stroke(width = 2f)
                                    )
                                }
                            }
                            GlassPhaserMode.OFF -> Unit
                        }
                    }

                    // Smooth readability scrim: lighter at top/middle so artwork colors breathe, grounded at bottom
                    val scrimStops = if (forceNowPlayingArtwork) {
                        listOf(
                            baseBg.copy(alpha = 0.18f),
                            baseBg.copy(alpha = 0.26f),
                            baseBg.copy(alpha = 0.56f),
                            baseBg.copy(alpha = 0.86f)
                        )
                    } else {
                        listOf(
                            baseBg.copy(alpha = 0.30f),
                            baseBg.copy(alpha = 0.62f),
                            baseBg.copy(alpha = 0.88f)
                        )
                    }
                    drawRect(
                        brush = Brush.verticalGradient(colors = scrimStops)
                    )
                }
        )
    }
}

@Composable
fun GlassmorphicPhaserHalo(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val neo = LocalNeoTheme.current
    if (neo.reducedMotion) return
    val phaserState = LocalGlassPhaserState.current

    Canvas(modifier = modifier) {
        val phase = phaserState.value
        val activeBoost = if (isPlaying) 1f else 0.55f
        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)

        val pulseScale = 0.97f + 0.03f * sin(phase)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    neo.ambientPrimary.copy(alpha = 0.42f * activeBoost),
                    neo.activeAccent.copy(alpha = 0.16f * activeBoost),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * 0.62f * pulseScale
            ),
            radius = minDim * 0.62f * pulseScale,
            center = center
        )

        if (neo.glassPhaserMode == GlassPhaserMode.PULSE) {
            val deg = (phase * 180f / PI.toFloat())
            val r = minDim * 0.53f
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        neo.activeAccent.copy(alpha = 0.24f * activeBoost),
                        Color.White.copy(alpha = 0.22f * activeBoost),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = deg % 360f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
            )
        }
    }
}
