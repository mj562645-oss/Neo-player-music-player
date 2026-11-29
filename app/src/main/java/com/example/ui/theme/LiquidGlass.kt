package com.example.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
    val accent = accentTint ?: neo.palette.accent

    val surfaceBrush = when (resolvedStyle) {
        GlassStyle.FROSTED -> {
            if (neo.isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF343B4B).copy(alpha = 0.58f),
                        Color(0xFF10141E).copy(alpha = 0.68f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.64f),
                        Color(0xFFE8EDF7).copy(alpha = 0.72f)
                    )
                )
            }
        }
        GlassStyle.CLEAR -> {
            if (neo.isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.13f),
                        Color.White.copy(alpha = 0.055f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.52f),
                        Color.White.copy(alpha = 0.30f)
                    )
                )
            }
        }
        GlassStyle.TINTED -> {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = if (neo.isDark) 0.26f else 0.20f),
                    (if (neo.isDark) Color(0xFF121722) else Color.White).copy(alpha = if (neo.isDark) 0.68f else 0.72f)
                )
            )
        }
        GlassStyle.SOLID -> {
            val solidColor = if (neo.isDark) Color(0xFF161820) else Color(0xFFFFFFFF)
            Brush.linearGradient(listOf(solidColor, solidColor))
        }
    }

    val rimBrush = if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(accent, accent.copy(alpha = 0.55f))
        )
    } else if (neo.isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.05f),
                Color.White.copy(alpha = 0.12f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.85f),
                Color.Black.copy(alpha = 0.08f)
            )
        )
    }

    val phaserState = LocalGlassPhaserState.current
    val phaserMode = neo.glassPhaserMode

    val elevation = when (resolvedStyle) {
        GlassStyle.FROSTED -> 12.dp
        GlassStyle.CLEAR -> 8.dp
        GlassStyle.TINTED -> 10.dp
        GlassStyle.SOLID -> 4.dp
    }

    this
        .shadow(elevation = elevation, shape = resolvedShape, clip = false)
        .clip(resolvedShape)
        .background(brush = surfaceBrush, shape = resolvedShape)
        .border(BorderStroke(borderWidth, rimBrush), shape = resolvedShape)
        .drawWithContent {
            drawContent()
            if (resolvedStyle != GlassStyle.SOLID) {
                val phaserActive = phaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                val phase = if (phaserActive) phaserState.value else 0f
                val sweepFrac = if (phaserActive) (sin(phase) * 0.5f + 0.5f) else 0.5f

                // Traveling glassmorphic prism sheen across surface
                if (phaserActive && (highlightBorder || phaserMode == GlassPhaserMode.PULSE || resolvedStyle == GlassStyle.TINTED)) {
                    val beamCenterX = size.width * (-0.25f + sweepFrac * 1.5f)
                    val beamSpan = size.width * 0.55f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                accent.copy(alpha = if (neo.isDark) 0.08f else 0.06f),
                                Color.White.copy(alpha = if (neo.isDark) 0.09f else 0.16f),
                                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.07f else 0.05f),
                                Color.Transparent
                            ),
                            start = Offset(beamCenterX - beamSpan, 0f),
                            end = Offset(beamCenterX + beamSpan, size.height)
                        )
                    )
                }

                // Optical specular top refraction line with phaser glinting highlight
                val glintCenter = 0.18f + sweepFrac * 0.64f
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        (glintCenter - 0.16f).coerceIn(0.02f, 0.96f) to accent.copy(alpha = if (phaserActive) 0.28f else 0.05f),
                        glintCenter to Color.White.copy(alpha = if (neo.isDark) (if (phaserActive) 0.42f else 0.18f) else 0.70f),
                        (glintCenter + 0.16f).coerceIn(0.04f, 0.98f) to neo.palette.secondary.copy(alpha = if (phaserActive) 0.24f else 0.05f),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(size.width * 0.04f, 1f),
                    end = Offset(size.width * 0.96f, 1f),
                    strokeWidth = if (phaserActive) 2f else 1.5f
                )

                // A restrained lower refraction rim gives the surface a second optical edge.
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            accent.copy(alpha = if (neo.isDark) 0.13f else 0.08f),
                            Color.White.copy(alpha = if (neo.isDark) 0.10f else 0.24f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.10f, size.height - 1f),
                    end = Offset(size.width * 0.90f, size.height - 1f),
                    strokeWidth = 1f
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
            indication = ripple(color = neo.palette.accent),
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
    val bgModifier = if (isPrimary) {
        Modifier
            .clip(shape)
            .background(
                brush = Brush.horizontalGradient(
                    listOf(neo.palette.accent, neo.palette.accent.copy(alpha = 0.85f))
                ),
                shape = shape
            )
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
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
                    indication = ripple(color = if (isPrimary) Color.White else neo.palette.accent),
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
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }
    val mod = if (selected) {
        modifier
            .clip(shape)
            .background(neo.palette.accent, shape)
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
    } else {
        modifier.liquidGlass(shape = shape)
    }
    CompositionLocalProvider(
        LocalContentColor provides if (selected) Color.White else MaterialTheme.colorScheme.onSurface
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

@Composable
fun AmbientChromaticCanvas(
    modifier: Modifier = Modifier,
    artworkUri: String? = null,
    forceNowPlayingArtwork: Boolean = false
) {
    val neo = LocalNeoTheme.current
    val duration = if (neo.reducedMotion) 100 else 900
    val primaryColor by animateColorAsState(
        targetValue = when (neo.backgroundStyle) {
            BackgroundStyle.PALETTE_MESH -> neo.palette.accent.copy(alpha = if (neo.isDark) 0.28f else 0.16f)
            BackgroundStyle.STUDIO_GRADIENT -> neo.palette.secondary.copy(alpha = if (neo.isDark) 0.26f else 0.14f)
            BackgroundStyle.NOW_PLAYING_ART, BackgroundStyle.CUSTOM_IMAGE ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.55f else 0.24f)
        },
        animationSpec = tween(duration),
        label = "ambientPrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (neo.backgroundStyle) {
            BackgroundStyle.PALETTE_MESH -> neo.palette.secondary.copy(alpha = if (neo.isDark) 0.24f else 0.14f)
            BackgroundStyle.STUDIO_GRADIENT -> neo.palette.accent.copy(alpha = if (neo.isDark) 0.20f else 0.12f)
            BackgroundStyle.NOW_PLAYING_ART, BackgroundStyle.CUSTOM_IMAGE ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.65f else 0.22f)
        },
        animationSpec = tween(duration),
        label = "ambientSecondary"
    )

    val baseBg = MaterialTheme.colorScheme.background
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
            val blurPx = neo.glassBlurPx.coerceAtLeast(18f) * 2.2f
            val artModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (neo.isDark) 0.34f else 0.22f
                        renderEffect = RenderEffect.createBlurEffect(
                            blurPx,
                            blurPx,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
            } else {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (neo.isDark) 0.18f else 0.12f }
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
        val auroraPathB = remember { Path() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val phaserActive = neo.glassPhaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                    val phase = if (phaserActive) phaserState.value else 0f
                    val driftX = if (phaserActive) cos(phase) * 0.14f else 0f
                    val driftY = if (phaserActive) sin(phase) * 0.11f else 0f

                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryColor, Color.Transparent),
                            center = Offset(
                                size.width * (0.22f + driftX),
                                size.height * (0.18f + driftY)
                            ),
                            radius = size.maxDimension * 0.88f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryColor, Color.Transparent),
                            center = Offset(
                                size.width * (0.82f - driftX),
                                size.height * (0.72f - driftY)
                            ),
                            radius = size.maxDimension * 0.92f
                        )
                    )

                    if (phaserActive) {
                        val accentAlpha = if (neo.isDark) 0.14f else 0.10f
                        val secondaryAlpha = if (neo.isDark) 0.12f else 0.08f
                        when (neo.glassPhaserMode) {
                            GlassPhaserMode.PRISM -> {
                                val sweepA = sin(phase) * 0.25f + 0.5f
                                val sweepB = cos(phase * 1.0f + 1.1f) * 0.25f + 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.palette.accent.copy(alpha = accentAlpha),
                                            Color.White.copy(alpha = if (neo.isDark) 0.06f else 0.12f),
                                            neo.palette.secondary.copy(alpha = secondaryAlpha),
                                            Color.Transparent
                                        ),
                                        start = Offset(size.width * (sweepA - 0.55f), 0f),
                                        end = Offset(size.width * (sweepA + 0.55f), size.height)
                                    )
                                )
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 0.85f),
                                            neo.palette.accent.copy(alpha = accentAlpha * 0.7f),
                                            Color.Transparent
                                        ),
                                        start = Offset(size.width * (1f - sweepB + 0.45f), 0f),
                                        end = Offset(size.width * (1f - sweepB - 0.45f), size.height)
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
                                    val y = yBaseA + sin(t * 2f * PI.toFloat() + phase) * (h * 0.065f)
                                    auroraPathA.lineTo(x, y)
                                }
                                auroraPathA.lineTo(w, yBaseA + h * 0.28f)
                                auroraPathA.lineTo(0f, yBaseA + h * 0.28f)
                                auroraPathA.close()
                                drawPath(
                                    path = auroraPathA,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.palette.accent.copy(alpha = accentAlpha * 1.25f),
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 0.6f),
                                            Color.Transparent
                                        ),
                                        startY = yBaseA - h * 0.08f,
                                        endY = yBaseA + h * 0.28f
                                    )
                                )

                                auroraPathB.reset()
                                val yBaseB = h * 0.60f
                                auroraPathB.moveTo(0f, yBaseB)
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val x = w * t
                                    val y = yBaseB + cos(t * 2f * PI.toFloat() - phase) * (h * 0.055f)
                                    auroraPathB.lineTo(x, y)
                                }
                                auroraPathB.lineTo(w, yBaseB + h * 0.26f)
                                auroraPathB.lineTo(0f, yBaseB + h * 0.26f)
                                auroraPathB.close()
                                drawPath(
                                    path = auroraPathB,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 1.25f),
                                            neo.palette.accent.copy(alpha = accentAlpha * 0.5f),
                                            Color.Transparent
                                        ),
                                        startY = yBaseB - h * 0.07f,
                                        endY = yBaseB + h * 0.26f
                                    )
                                )
                            }
                            GlassPhaserMode.PULSE -> {
                                val center = Offset(size.width * 0.5f, size.height * 0.42f)
                                val maxR = size.maxDimension * 0.65f
                                val baseNorm = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
                                for (ring in 0 until 3) {
                                    val progress = (baseNorm + ring / 3f) % 1f
                                    val radius = (0.16f + progress * 0.84f) * maxR
                                    val fade = (1f - progress) * (if (neo.isDark) 0.24f else 0.16f)
                                    drawCircle(
                                        brush = Brush.sweepGradient(
                                            listOf(
                                                neo.palette.accent.copy(alpha = fade),
                                                Color.White.copy(alpha = fade * 0.7f),
                                                neo.palette.secondary.copy(alpha = fade),
                                                neo.palette.accent.copy(alpha = fade)
                                            ),
                                            center = center
                                        ),
                                        radius = radius,
                                        center = center,
                                        style = Stroke(width = 2.5f)
                                    )
                                }
                            }
                            GlassPhaserMode.OFF -> Unit
                        }
                    }

                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseBg.copy(alpha = 0.22f),
                                baseBg.copy(alpha = 0.58f),
                                baseBg.copy(alpha = 0.90f)
                            )
                        )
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
    if (neo.glassPhaserMode == GlassPhaserMode.OFF || neo.reducedMotion) return
    val phaserState = LocalGlassPhaserState.current

    Canvas(modifier = modifier) {
        val phase = phaserState.value
        val activeBoost = if (isPlaying) 1f else 0.48f
        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val deg = (phase * 180f / PI.toFloat())

        // Ambient chromatic glass glow behind artwork
        val pulseScale = 0.96f + 0.04f * sin(phase)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    neo.palette.accent.copy(alpha = 0.26f * activeBoost),
                    neo.palette.secondary.copy(alpha = 0.16f * activeBoost),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * 0.62f * pulseScale
            ),
            radius = minDim * 0.62f * pulseScale,
            center = center
        )

        // Concentric glassmorphic phaser refraction rings
        val ringCount = if (neo.glassPhaserMode == GlassPhaserMode.PULSE) 3 else 2
        for (i in 0 until ringCount) {
            val offsetPhase = phase + i * 1.4f
            val ringScale = 0.52f + i * 0.055f + 0.015f * sin(offsetPhase)
            val r = minDim * ringScale
            val topLeft = Offset(center.x - r, center.y - r)
            val arcSize = Size(r * 2f, r * 2f)
            val startAngle = (deg * (if (i % 2 == 0) 1f else -0.75f) + i * 95f) % 360f
            val alpha = (0.34f - i * 0.07f) * activeBoost

            drawCircle(
                color = Color.White.copy(alpha = 0.08f * activeBoost),
                radius = r,
                center = center,
                style = Stroke(width = 1.5f)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        neo.palette.accent.copy(alpha = alpha),
                        Color.White.copy(alpha = alpha * 1.15f),
                        neo.palette.secondary.copy(alpha = alpha),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = startAngle,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
        }
    }
}
