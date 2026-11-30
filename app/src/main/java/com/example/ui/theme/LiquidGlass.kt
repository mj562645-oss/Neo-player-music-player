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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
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

/**
 * Tactile 3D Convex Liquid Glass modifier inspired by iOS 26 Liquid Glass:
 * - Smoked translucent dark-graphite body fill with subtle Chameleon undertone
 * - Inner perimeter lens cushion glow (top/bottom concave meniscus light)
 * - Crisp dual-angle diagonal silver-white specular rim bevel (bright top-left & bottom-right)
 * - Grounded ambient elevation shadow when `elevated = true`
 */
fun Modifier.liquidGlass(
    shape: Shape? = null,
    style: GlassStyle? = null,
    accentTint: Color? = null,
    highlightBorder: Boolean = false,
    borderWidth: Dp = 1.1.dp,
    elevated: Boolean = false
): Modifier = composed {
    val neo = LocalNeoTheme.current
    val resolvedShape = shape ?: RoundedCornerShape(neo.cornerStyle.cardRadius)
    val resolvedStyle = style ?: neo.glassStyle
    val accent = accentTint ?: neo.activeAccent
    val chameleonTint = neo.chameleonSurfaceTint

    val surfaceBrush = when (resolvedStyle) {
        GlassStyle.FROSTED -> {
            if (neo.isDark) {
                val topGlass = lerp(Color(0xFF2B2E36), chameleonTint, if (neo.hasActiveTrackArt) 0.10f else 0.02f)
                val midGlass = lerp(Color(0xFF1A1C22), neo.ambientBackdrop, if (neo.hasActiveTrackArt) 0.16f else 0.04f)
                val botGlass = lerp(Color(0xFF22252D), chameleonTint, if (neo.hasActiveTrackArt) 0.12f else 0.03f)
                Brush.verticalGradient(
                    0.0f to topGlass.copy(alpha = 0.78f),
                    0.48f to midGlass.copy(alpha = 0.74f),
                    1.0f to botGlass.copy(alpha = 0.80f)
                )
            } else {
                val topLight = lerp(Color.White, chameleonTint, 0.05f)
                Brush.verticalGradient(
                    colors = listOf(
                        topLight.copy(alpha = 0.86f),
                        Color(0xFFEDF0F7).copy(alpha = 0.90f)
                    )
                )
            }
        }
        GlassStyle.CLEAR -> {
            if (neo.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color(0xFF181A20).copy(alpha = 0.52f),
                        Color.White.copy(alpha = 0.08f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.62f),
                        Color.White.copy(alpha = 0.36f)
                    )
                )
            }
        }
        GlassStyle.TINTED -> {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = if (neo.isDark) 0.24f else 0.15f),
                    (if (neo.isDark) Color(0xFF181A20) else Color.White).copy(alpha = 0.78f)
                )
            )
        }
        GlassStyle.SOLID -> {
            val solidColor = if (neo.isDark) {
                lerp(Color(0xFF191B22), chameleonTint, if (neo.hasActiveTrackArt) 0.08f else 0f)
            } else Color(0xFFFFFFFF)
            Brush.linearGradient(listOf(solidColor, solidColor))
        }
    }

    // Dual-angle specular glass rim: bright top-left reflection, subtle mid, crisp bottom-right catchlight
    val rimBrush = if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                accent.copy(alpha = 0.75f),
                Color.White.copy(alpha = 0.38f)
            )
        )
    } else if (neo.isDark) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.36f),
            0.28f to Color.White.copy(alpha = 0.14f),
            0.55f to Color.White.copy(alpha = 0.07f),
            0.82f to Color.White.copy(alpha = 0.16f),
            1.0f to Color.White.copy(alpha = 0.28f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color.Black.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.75f)
            )
        )
    }

    val phaserState = LocalGlassPhaserState.current
    val phaserMode = neo.glassPhaserMode

    val shadowMod = if (elevated) {
        Modifier.shadow(
            elevation = 20.dp,
            shape = resolvedShape,
            ambientColor = Color.Black.copy(alpha = 0.65f),
            spotColor = Color.Black.copy(alpha = 0.70f)
        )
    } else Modifier

    this
        .then(shadowMod)
        .clip(resolvedShape)
        .background(brush = surfaceBrush, shape = resolvedShape)
        .border(BorderStroke(borderWidth, rimBrush), shape = resolvedShape)
        .drawWithContent {
            // Convex inner cushion sheen BEFORE content so typography & icons stay razor-sharp
            if (resolvedStyle != GlassStyle.SOLID && neo.isDark) {
                val cushionH = (size.height * 0.34f).coerceIn(8f, 28f)
                // Top inner meniscus glow
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.11f),
                            Color.White.copy(alpha = 0.03f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = cushionH
                    )
                )
                // Bottom subtle inner lens refraction
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.045f)
                        ),
                        startY = (size.height - cushionH * 0.7f).coerceAtLeast(0f),
                        endY = size.height
                    )
                )
            }

            drawContent()

            if (resolvedStyle != GlassStyle.SOLID) {
                val phaserActive = phaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                val phase = if (phaserActive) phaserState.value else 0f
                val sweepFrac = if (phaserActive) (sin(phase) * 0.5f + 0.5f) else 0.35f

                if (phaserActive && (highlightBorder || phaserMode == GlassPhaserMode.PULSE || resolvedStyle == GlassStyle.TINTED)) {
                    val beamCenterX = size.width * (-0.25f + sweepFrac * 1.5f)
                    val beamSpan = size.width * 0.52f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (neo.isDark) 0.055f else 0.12f),
                                accent.copy(alpha = if (neo.isDark) 0.045f else 0.04f),
                                Color.Transparent
                            ),
                            start = Offset(beamCenterX - beamSpan, 0f),
                            end = Offset(beamCenterX + beamSpan, size.height)
                        )
                    )
                }

                // Crisp top-edge specular hairline reflection
                val glintCenter = 0.22f + sweepFrac * 0.56f
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        (glintCenter - 0.22f).coerceIn(0.03f, 0.94f) to Color.White.copy(alpha = if (neo.isDark) 0.12f else 0.45f),
                        glintCenter to Color.White.copy(alpha = if (neo.isDark) 0.34f else 0.80f),
                        (glintCenter + 0.22f).coerceIn(0.06f, 0.97f) to Color.White.copy(alpha = if (neo.isDark) 0.10f else 0.40f),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(size.width * 0.06f, 1f),
                    end = Offset(size.width * 0.94f, 1f),
                    strokeWidth = 1.25f
                )
            }
        }
}

/**
 * Tactile inner Liquid Glass lens bubble used for active icons inside floating docks,
 * circular header buttons, and nested capsule indicators (matching iOS 26 / reference screenshot).
 */
fun Modifier.liquidGlassLensBubble(
    shape: Shape = CircleShape,
    tint: Color? = null
): Modifier = composed {
    val neo = LocalNeoTheme.current
    val baseLight = if (neo.isDark) Color.White else Color.Black
    val fillBrush = if (tint != null) {
        Brush.verticalGradient(
            listOf(
                lerp(tint, Color.White, 0.22f).copy(alpha = 0.94f),
                tint.copy(alpha = 0.88f)
            )
        )
    } else if (neo.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.14f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFFE6E9F2).copy(alpha = 0.88f)
            )
        )
    }

    val rimBrush = Brush.linearGradient(
        0.0f to Color.White.copy(alpha = if (tint != null) 0.58f else 0.48f),
        0.5f to baseLight.copy(alpha = 0.14f),
        1.0f to Color.White.copy(alpha = if (tint != null) 0.34f else 0.28f)
    )

    this
        .clip(shape)
        .background(fillBrush, shape)
        .border(BorderStroke(1.1.dp, rimBrush), shape)
        .drawWithContent {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (tint != null) 0.24f else 0.16f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.45f
                ),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
            drawContent()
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
        Modifier.liquidGlassLensBubble(
            shape = shape,
            tint = lerp(primaryColor, neo.activeAccent, 0.28f)
        )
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
    insideCapsuleTrack: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val neo = LocalNeoTheme.current
    val shape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }
    val selectedContent = if (useWhiteSelectedStyle) Color(0xFF0B0D12) else Color.White

    val mod = when {
        selected && useWhiteSelectedStyle -> {
            modifier
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White, Color(0xFFEAECEF))
                    ),
                    shape
                )
                .border(1.dp, Color.White, shape)
        }
        selected -> {
            modifier.liquidGlassLensBubble(
                shape = shape,
                tint = neo.palette.accent
            )
        }
        insideCapsuleTrack -> {
            modifier.clip(shape)
        }
        else -> {
            modifier.liquidGlass(shape = shape)
        }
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
                .padding(horizontal = 15.dp, vertical = 8.dp),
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
 * Full-bleed Ambient Backdrop:
 * - On general browse screens (`forceNowPlayingArtwork = false`), keeps a deep, calm obsidian
 *   studio canvas with a delicate localized atmospheric bloom so smoked Liquid Glass capsules
 *   and convex rims pop cleanly (matching the reference glassmorphism aesthetic).
 * - On Now Playing & Synchronized Lyrics (`forceNowPlayingArtwork = true`), blooms with lush
 *   blurred cover artwork + Chameleon radial light clouds.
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
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.74f else 0.34f)
            useArtColors ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.22f else 0.14f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.18f else 0.12f)
            else ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.16f else 0.12f)
        },
        animationSpec = tween(duration),
        label = "ambientPrimaryGlow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when {
            forceNowPlayingArtwork && neo.nowPlayingArtBackground ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.68f else 0.30f)
            useArtColors ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.20f else 0.12f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.15f else 0.10f)
            else ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.15f else 0.10f)
        },
        animationSpec = tween(duration),
        label = "ambientSecondaryGlow"
    )

    val baseBg by animateColorAsState(
        targetValue = if (forceNowPlayingArtwork && neo.isDark) {
            lerp(Color(0xFF07090D), neo.ambientBackdrop, 0.78f)
        } else {
            MaterialTheme.colorScheme.background
        },
        animationSpec = tween(duration),
        label = "ambientBaseBg"
    )

    val shouldRenderArtBackdrop = (forceNowPlayingArtwork && neo.nowPlayingArtBackground && !artworkUri.isNullOrBlank()) ||
        (neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank())

    val modelUri = when {
        neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank() && !forceNowPlayingArtwork ->
            neo.customBackgroundUri
        else -> artworkUri
    }

    Box(modifier = modifier.background(baseBg)) {
        if (shouldRenderArtBackdrop && !modelUri.isNullOrBlank()) {
            val blurRadius = (neo.glassBlurPx.coerceAtLeast(22f) * if (forceNowPlayingArtwork) 3.1f else 2.5f)
            val artAlpha = when {
                forceNowPlayingArtwork && neo.isDark -> 0.54f
                forceNowPlayingArtwork -> 0.32f
                neo.isDark -> 0.20f
                else -> 0.16f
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
                    val driftX = if (phaserActive) cos(phase) * 0.08f else 0f
                    val driftY = if (phaserActive) sin(phase) * 0.06f else 0f

                    // Subtle upper-left atmospheric bloom
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.42f - driftX * 0.5f),
                                size.height * (0.10f + driftY * 0.4f)
                            ),
                            radius = size.maxDimension * 0.68f
                        )
                    )

                    // Subtle lower-right Chameleon glow behind the floating mini-player & bottom dock
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.72f + driftX),
                                size.height * (0.82f + driftY)
                            ),
                            radius = size.maxDimension * 0.62f
                        )
                    )

                    if (phaserActive && !forceNowPlayingArtwork) {
                        val accentAlpha = if (neo.isDark) 0.06f else 0.05f
                        when (neo.glassPhaserMode) {
                            GlassPhaserMode.PRISM -> {
                                val sweep = sin(phase) * 0.24f + 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.activeAccent.copy(alpha = accentAlpha),
                                            Color.White.copy(alpha = if (neo.isDark) 0.03f else 0.08f),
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
                                    val y = yBaseA + sin(t * 2f * PI.toFloat() + phase) * (h * 0.05f)
                                    auroraPathA.lineTo(x, y)
                                }
                                auroraPathA.lineTo(w, yBaseA + h * 0.24f)
                                auroraPathA.lineTo(0f, yBaseA + h * 0.24f)
                                auroraPathA.close()
                                drawPath(
                                    path = auroraPathA,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.activeAccent.copy(alpha = accentAlpha),
                                            Color.Transparent
                                        ),
                                        startY = yBaseA - h * 0.06f,
                                        endY = yBaseA + h * 0.24f
                                    )
                                )
                            }
                            GlassPhaserMode.PULSE -> {
                                val center = Offset(size.width * 0.5f, size.height * 0.42f)
                                val maxR = size.maxDimension * 0.58f
                                val baseNorm = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
                                for (ring in 0 until 2) {
                                    val progress = (baseNorm + ring / 2f) % 1f
                                    val radius = (0.18f + progress * 0.82f) * maxR
                                    val fade = (1f - progress) * (if (neo.isDark) 0.11f else 0.08f)
                                    drawCircle(
                                        color = neo.activeAccent.copy(alpha = fade),
                                        radius = radius,
                                        center = center,
                                        style = Stroke(width = 1.8f)
                                    )
                                }
                            }
                            GlassPhaserMode.OFF -> Unit
                        }
                    }

                    val scrimStops = if (forceNowPlayingArtwork) {
                        listOf(
                            baseBg.copy(alpha = 0.16f),
                            baseBg.copy(alpha = 0.26f),
                            baseBg.copy(alpha = 0.56f),
                            baseBg.copy(alpha = 0.86f)
                        )
                    } else {
                        listOf(
                            baseBg.copy(alpha = 0.34f),
                            baseBg.copy(alpha = 0.72f),
                            baseBg.copy(alpha = 0.90f)
                        )
                    }
                    drawRect(brush = Brush.verticalGradient(colors = scrimStops))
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
