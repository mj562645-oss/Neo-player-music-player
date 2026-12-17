package com.neoplayer.app.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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

/** Wide shell glass policy; portrait and the user's other themes keep their existing rendering. */
internal val LocalWideGlass = staticCompositionLocalOf { false }

/**
 * Breathable 3D Convex Liquid Glass with live Glassmorphic Phaser refraction:
 * - Translucent Chameleon-tinted crystal body (airy enough for vibrant colors & art to glow through)
 * - Soft inner meniscus cushion glow + dual-angle silver-white specular rim
 * - Sweeping chromatic Glassmorphic Phaser prism beam & glinting top-edge refraction
 */
fun Modifier.liquidGlass(
    shape: Shape? = null,
    style: GlassStyle? = null,
    accentTint: Color? = null,
    highlightBorder: Boolean = false,
    borderWidth: Dp = 0.95.dp,
    elevated: Boolean = false,
    smokeAlpha: Float? = null,
    rimTopAlpha: Float = 0.22f,
    backdropBlur: Float = 32f,
    backdropSaturation: Float = 1.6f
): Modifier = composed {
    val neo = LocalNeoTheme.current
    val wideGlass = LocalWideGlass.current
    val resolvedShape = shape ?: RoundedCornerShape(neo.cornerStyle.cardRadius)
    val resolvedStyle = style ?: neo.glassStyle
    val accent = accentTint ?: neo.activeAccent
    val secondary = neo.palette.secondary
    val chameleonTint = neo.chameleonSurfaceTint

    val optical = resolvedStyle == GlassStyle.OS_26
    var touchDown by remember { mutableStateOf(false) }
    val lensScale by animateFloatAsState(if (optical && touchDown && !neo.reducedMotion) 1.02f else 1f,
        tween(if (neo.reducedMotion) 0 else 140), label = "glassTouchLens")
    val touchLens = if (!optical) Modifier else Modifier.graphicsLayer { scaleX = lensScale; scaleY = lensScale }
        .pointerInput(Unit) {
            awaitEachGesture {
                try {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touchDown = true
                    do { val event = awaitPointerEvent(PointerEventPass.Initial) } while (event.changes.any { it.pressed })
                } finally { touchDown = false }
            }
        }
    val surfaceBrush = when (resolvedStyle) {
        GlassStyle.OS_26 -> Brush.linearGradient(listOf(
            (if (neo.isDark) Color(0xFF1C1C24) else Color.White).copy(alpha = if (neo.isDark) 0.38f else 0.14f),
            neo.chameleonSurfaceTint.copy(alpha = if (neo.isDark) 0.16f else 0.08f)))
        GlassStyle.FROSTED -> {
            if (wideGlass && neo.isDark) {
                val smoke = lerp(Color(0xFF121218), neo.chameleonSurfaceTint, 0.10f).copy(alpha = smokeAlpha ?: 0.58f)
                Brush.linearGradient(listOf(smoke, smoke))
            } else if (neo.isDark) {
                val topGlass = lerp(Color(0xFF282D3B), chameleonTint, if (neo.hasActiveTrackArt) 0.18f else 0.06f)
                val midGlass = lerp(Color(0xFF171A24), neo.ambientBackdrop, if (neo.hasActiveTrackArt) 0.24f else 0.08f)
                val botGlass = lerp(Color(0xFF1E2230), chameleonTint, if (neo.hasActiveTrackArt) 0.16f else 0.06f)
                Brush.verticalGradient(
                    0.0f to topGlass.copy(alpha = 0.66f),
                    0.50f to midGlass.copy(alpha = 0.58f),
                    1.0f to botGlass.copy(alpha = 0.68f)
                )
            } else {
                val topLight = lerp(Color.White, chameleonTint, 0.06f)
                Brush.verticalGradient(
                    colors = listOf(
                        topLight.copy(alpha = 0.84f),
                        Color(0xFFEDF0F7).copy(alpha = 0.88f)
                    )
                )
            }
        }
        GlassStyle.CLEAR -> {
            if (neo.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color(0xFF161922).copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.07f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.60f),
                        Color.White.copy(alpha = 0.34f)
                    )
                )
            }
        }
        GlassStyle.TINTED -> {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = if (neo.isDark) 0.26f else 0.16f),
                    (if (neo.isDark) Color(0xFF161922) else Color.White).copy(alpha = 0.68f)
                )
            )
        }
        GlassStyle.SOLID -> {
            val solidColor = if (neo.isDark) {
                lerp(Color(0xFF181B24), chameleonTint, if (neo.hasActiveTrackArt) 0.12f else 0f)
            } else Color(0xFFFFFFFF)
            Brush.linearGradient(listOf(solidColor, solidColor))
        }
    }

    val rimBrush = if (optical) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.15f)))
    } else if (wideGlass) Brush.linearGradient(listOf(
        Color.White.copy(alpha = rimTopAlpha), Color.White.copy(alpha = 0.05f))) else if (highlightBorder) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                accent.copy(alpha = 0.80f),
                secondary.copy(alpha = 0.55f)
            )
        )
    } else if (neo.isDark) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.32f),
            0.30f to accent.copy(alpha = 0.16f),
            0.55f to Color.White.copy(alpha = 0.07f),
            0.80f to secondary.copy(alpha = 0.14f),
            1.0f to Color.White.copy(alpha = 0.24f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                Color.Black.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.72f)
            )
        )
    }

    val phaserState = LocalGlassPhaserState.current
    val phaserMode = neo.glassPhaserMode

    val shadowMod = if (elevated || optical) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = resolvedShape,
            ambientColor = Color.Black.copy(alpha = 0.52f),
            spotColor = Color.Black.copy(alpha = 0.58f)
        )
    } else Modifier

    this
        .then(touchLens)
        .then(shadowMod)
        .clip(resolvedShape)
        .then(if (wideGlass || optical) Modifier.sampleWideGlassBackdrop(
            if (optical) neo.glassBlurPx else backdropBlur, if (optical) 1.85f else backdropSaturation,
            if (optical) 1.08f else 1f) else Modifier)
        .background(brush = surfaceBrush, shape = resolvedShape)
        .border(BorderStroke(if (optical) 1.5.dp else if (wideGlass) 1.dp else borderWidth, rimBrush), shape = resolvedShape)
        .drawWithContent {
            if (resolvedStyle != GlassStyle.SOLID && neo.isDark) {
                val cushionH = (size.height * 0.30f).coerceIn(6f, 24f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (optical) 0.45f else 0.09f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = cushionH
                    )
                )
            }

            drawContent()

            if (resolvedStyle != GlassStyle.SOLID) {
                val phaserActive = phaserMode != GlassPhaserMode.OFF && !neo.reducedMotion
                val phase = if (phaserActive) phaserState.value else 0f
                val sweepFrac = if (phaserActive) (sin(phase) * 0.5f + 0.5f) else 0.38f

                // Traveling iridescent Glassmorphic Phaser prism beam across glass surfaces
                if (phaserActive) {
                    val intensity = if (highlightBorder || phaserMode == GlassPhaserMode.PULSE) 1.25f else 0.85f
                    val beamCenterX = size.width * (-0.30f + sweepFrac * 1.60f)
                    val beamSpan = (size.width * 0.52f).coerceAtLeast(48f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                accent.copy(alpha = (if (neo.isDark) 0.075f else 0.06f) * intensity),
                                Color.White.copy(alpha = (if (neo.isDark) 0.085f else 0.14f) * intensity),
                                secondary.copy(alpha = (if (neo.isDark) 0.065f else 0.05f) * intensity),
                                Color.Transparent
                            ),
                            start = Offset(beamCenterX - beamSpan, 0f),
                            end = Offset(beamCenterX + beamSpan, size.height)
                        )
                    )
                }

                // Chromatic phaser-glinting top specular refraction line
                val glintCenter = 0.16f + sweepFrac * 0.68f
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        (glintCenter - 0.18f).coerceIn(0.02f, 0.95f) to accent.copy(
                            alpha = if (phaserActive) 0.34f else 0.10f
                        ),
                        glintCenter to Color.White.copy(
                            alpha = if (neo.isDark) (if (phaserActive) 0.46f else 0.26f) else 0.78f
                        ),
                        (glintCenter + 0.18f).coerceIn(0.05f, 0.98f) to secondary.copy(
                            alpha = if (phaserActive) 0.28f else 0.08f
                        ),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(size.width * 0.05f, 1f),
                    end = Offset(size.width * 0.95f, 1f),
                    strokeWidth = if (phaserActive) 1.75f else 1.2f
                )
            }
        }
}

/**
 * Dedicated Glassmorphic Phaser overlay modifier for hero cards, live notification banners,
 * and active playback capsules: paints a sweeping chromatic prism wave + orbital edge glint.
 */
fun Modifier.glassmorphicPhaser(
    enabled: Boolean = true,
    intensity: Float = 1f,
    accentColor: Color? = null,
    secondaryColor: Color? = null
): Modifier = composed {
    val neo = LocalNeoTheme.current
    if (!enabled || neo.glassPhaserMode == GlassPhaserMode.OFF || neo.reducedMotion) {
        return@composed this
    }
    val phaserState = LocalGlassPhaserState.current
    val c1 = accentColor ?: neo.activeAccent
    val c2 = secondaryColor ?: neo.palette.secondary

    this.drawWithContent {
        drawContent()
        val phase = phaserState.value
        val sweepA = sin(phase) * 0.5f + 0.5f
        val sweepB = cos(phase * 0.85f + 1.1f) * 0.5f + 0.5f
        val beamX = size.width * (-0.25f + sweepA * 1.5f)
        val span = (size.width * 0.48f).coerceAtLeast(64f)

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    c1.copy(alpha = 0.13f * intensity),
                    Color.White.copy(alpha = 0.12f * intensity),
                    c2.copy(alpha = 0.11f * intensity),
                    Color.Transparent
                ),
                start = Offset(beamX - span, 0f),
                end = Offset(beamX + span, size.height)
            )
        )

        // Subtle secondary counter-wave
        val counterX = size.width * (1.2f - sweepB * 1.4f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    c1.copy(alpha = 0.10f * intensity),
                    Color.Transparent
                ),
                center = Offset(counterX, size.height * 0.25f),
                radius = size.maxDimension * 0.45f
            )
        )
    }
}

/**
 * Tactile inner Liquid Glass lens bubble used for active icons inside floating docks,
 * circular header buttons, and nested capsule indicators.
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
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.15f)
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
        0.0f to Color.White.copy(alpha = if (tint != null) 0.58f else 0.46f),
        0.5f to baseLight.copy(alpha = 0.14f),
        1.0f to Color.White.copy(alpha = if (tint != null) 0.34f else 0.26f)
    )

    this
        .clip(shape)
        .background(fillBrush, shape)
        .border(BorderStroke(1.dp, rimBrush), shape)
        .drawWithContent {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (tint != null) 0.22f else 0.15f),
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
 * Full-bleed Ambient Chromatic & Album-Art Canvas:
 * - On Now Playing (`forceNowPlayingArtwork = true`, `gentleArtBlur = true`), renders the playing
 *   song's actual Album Art clearly and vividly across the background with only a light, soft
 *   atmospheric blur (`14f` px) so the cover art itself shines through without intense blurring.
 * - On Home & Browse screens (`forceNowPlayingArtwork = false`), brings the canvas alive with
 *   breathing Chameleon color clouds, a subtle upper album-art wash, and animated Glassmorphic Phasers.
 */
@Composable
fun AmbientChromaticCanvas(
    modifier: Modifier = Modifier,
    artworkUri: String? = null,
    forceNowPlayingArtwork: Boolean = false,
    gentleArtBlur: Boolean = true,
    baseColorOverride: Color? = null,
    blurRadiusOverride: Float? = null,
    artSaturation: Float? = null
) {
    val neo = LocalNeoTheme.current
    val wideGlass = LocalWideGlass.current
    val duration = if (neo.reducedMotion) 100 else 800

    val useArtColors = forceNowPlayingArtwork ||
        neo.backgroundStyle == BackgroundStyle.NOW_PLAYING_ART ||
        neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE

    val primaryGlow by animateColorAsState(
        targetValue = when {
            forceNowPlayingArtwork ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.52f else 0.28f)
            useArtColors && neo.hasActiveTrackArt ->
                neo.ambientPrimary.copy(alpha = if (neo.isDark) 0.44f else 0.20f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.34f else 0.18f)
            else ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.32f else 0.18f)
        },
        animationSpec = tween(duration),
        label = "ambientPrimaryGlow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when {
            forceNowPlayingArtwork ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.48f else 0.24f)
            useArtColors && neo.hasActiveTrackArt ->
                neo.ambientSecondary.copy(alpha = if (neo.isDark) 0.38f else 0.18f)
            neo.backgroundStyle == BackgroundStyle.STUDIO_GRADIENT ->
                neo.palette.accent.copy(alpha = if (neo.isDark) 0.28f else 0.14f)
            else ->
                neo.palette.secondary.copy(alpha = if (neo.isDark) 0.28f else 0.14f)
        },
        animationSpec = tween(duration),
        label = "ambientSecondaryGlow"
    )

    val baseBg by animateColorAsState(
        targetValue = if (baseColorOverride != null) baseColorOverride else if (forceNowPlayingArtwork && neo.isDark) {
            lerp(Color(0xFF07090F), neo.ambientBackdrop, 0.80f)
        } else {
            MaterialTheme.colorScheme.background
        },
        animationSpec = tween(duration),
        label = "ambientBaseBg"
    )

    val shouldRenderArtBackdrop = (forceNowPlayingArtwork && neo.nowPlayingArtBackground && !artworkUri.isNullOrBlank()) ||
        (!forceNowPlayingArtwork && neo.backgroundStyle == BackgroundStyle.NOW_PLAYING_ART && !artworkUri.isNullOrBlank()) ||
        (neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank())

    val modelUri = when {
        neo.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE && neo.customBackgroundUri.isNotBlank() && !forceNowPlayingArtwork ->
            neo.customBackgroundUri
        else -> artworkUri
    }

    Box(modifier = modifier.background(baseBg)) {
        if (shouldRenderArtBackdrop && !modelUri.isNullOrBlank()) {
            // Gentle blur on Now Playing so the album art is clearly recognizable as the background!
            val blurRadius = when {
                blurRadiusOverride != null -> blurRadiusOverride
                wideGlass && !forceNowPlayingArtwork -> 80f
                forceNowPlayingArtwork && gentleArtBlur -> (neo.glassBlurPx * 0.48f).coerceIn(10f, 18f)
                forceNowPlayingArtwork -> (neo.glassBlurPx * 1.15f).coerceIn(24f, 38f)
                else -> (neo.glassBlurPx * 1.55f).coerceIn(28f, 48f)
            }
            val artAlpha = when {
                forceNowPlayingArtwork && gentleArtBlur -> if (neo.isDark) 0.88f else 0.72f
                forceNowPlayingArtwork -> if (neo.isDark) 0.64f else 0.45f
                neo.isDark -> 0.28f
                else -> 0.18f
            }
            val artScale = if (forceNowPlayingArtwork && gentleArtBlur) 1.04f else 1.10f

            val artModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = artAlpha
                        scaleX = artScale
                        scaleY = artScale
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
                        alpha = if (forceNowPlayingArtwork) artAlpha * 0.85f else artAlpha * 0.65f
                        scaleX = artScale
                        scaleY = artScale
                    }
            }
            AsyncImage(
                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(modelUri).crossfade(if (neo.reducedMotion) 0 else 800).build(),
                contentDescription = null,
                colorFilter = if (wideGlass || artSaturation != null) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(artSaturation ?: 1.4f) }) else null,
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
                    val driftX = if (phaserActive) cos(phase) * 0.10f else 0f
                    val driftY = if (phaserActive) sin(phase) * 0.08f else 0f

                    // Upper living chromatic bloom
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.26f + driftX),
                                size.height * (0.14f + driftY * 0.7f)
                            ),
                            radius = size.maxDimension * 0.72f
                        )
                    )

                    // Lower-right Chameleon glow energizing the Home feed & Mini-Player
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow, Color.Transparent),
                            center = Offset(
                                size.width * (0.78f - driftX),
                                size.height * (0.72f - driftY)
                            ),
                            radius = size.maxDimension * 0.68f
                        )
                    )

                    // Full Glassmorphic Phasers across both Home/Browse and Now Playing
                    if (phaserActive) {
                        val phaserMul = if (forceNowPlayingArtwork) 0.85f else 1.15f
                        val accentAlpha = (if (neo.isDark) 0.14f else 0.09f) * phaserMul
                        val secondaryAlpha = (if (neo.isDark) 0.12f else 0.08f) * phaserMul

                        when (neo.glassPhaserMode) {
                            GlassPhaserMode.PRISM -> {
                                val sweepA = sin(phase) * 0.28f + 0.5f
                                val sweepB = cos(phase + 1.1f) * 0.26f + 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.activeAccent.copy(alpha = accentAlpha),
                                            Color.White.copy(alpha = if (neo.isDark) 0.07f else 0.12f),
                                            neo.palette.secondary.copy(alpha = secondaryAlpha),
                                            Color.Transparent
                                        ),
                                        start = Offset(size.width * (sweepA - 0.52f), 0f),
                                        end = Offset(size.width * (sweepA + 0.52f), size.height)
                                    )
                                )
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 0.85f),
                                            neo.activeAccent.copy(alpha = accentAlpha * 0.70f),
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
                                val steps = 10

                                auroraPathA.reset()
                                val yBaseA = h * 0.28f
                                auroraPathA.moveTo(0f, yBaseA)
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val x = w * t
                                    val y = yBaseA + sin(t * 2f * PI.toFloat() + phase) * (h * 0.06f)
                                    auroraPathA.lineTo(x, y)
                                }
                                auroraPathA.lineTo(w, yBaseA + h * 0.28f)
                                auroraPathA.lineTo(0f, yBaseA + h * 0.28f)
                                auroraPathA.close()
                                drawPath(
                                    path = auroraPathA,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.activeAccent.copy(alpha = accentAlpha * 1.3f),
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 0.65f),
                                            Color.Transparent
                                        ),
                                        startY = yBaseA - h * 0.07f,
                                        endY = yBaseA + h * 0.28f
                                    )
                                )

                                auroraPathB.reset()
                                val yBaseB = h * 0.58f
                                auroraPathB.moveTo(0f, yBaseB)
                                for (i in 0..steps) {
                                    val t = i.toFloat() / steps
                                    val x = w * t
                                    val y = yBaseB + cos(t * 2f * PI.toFloat() - phase) * (h * 0.05f)
                                    auroraPathB.lineTo(x, y)
                                }
                                auroraPathB.lineTo(w, yBaseB + h * 0.25f)
                                auroraPathB.lineTo(0f, yBaseB + h * 0.25f)
                                auroraPathB.close()
                                drawPath(
                                    path = auroraPathB,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            neo.palette.secondary.copy(alpha = secondaryAlpha * 1.25f),
                                            neo.activeAccent.copy(alpha = accentAlpha * 0.55f),
                                            Color.Transparent
                                        ),
                                        startY = yBaseB - h * 0.06f,
                                        endY = yBaseB + h * 0.25f
                                    )
                                )
                            }
                            GlassPhaserMode.PULSE -> {
                                val center = Offset(size.width * 0.5f, size.height * 0.40f)
                                val maxR = size.maxDimension * 0.64f
                                val baseNorm = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
                                for (ring in 0 until 3) {
                                    val progress = (baseNorm + ring / 3f) % 1f
                                    val radius = (0.14f + progress * 0.86f) * maxR
                                    val fade = (1f - progress) * (if (neo.isDark) 0.24f else 0.16f) * phaserMul
                                    drawCircle(
                                        brush = Brush.sweepGradient(
                                            listOf(
                                                neo.activeAccent.copy(alpha = fade),
                                                Color.White.copy(alpha = fade * 0.75f),
                                                neo.palette.secondary.copy(alpha = fade),
                                                neo.activeAccent.copy(alpha = fade)
                                            ),
                                            center = center
                                        ),
                                        radius = radius,
                                        center = center,
                                        style = Stroke(width = 2.4f)
                                    )
                                }
                            }
                            GlassPhaserMode.OFF -> Unit
                        }
                    }

                    // Clean legibility vignette: keeps center of Now Playing crystal-clear for the album art!
                    val scrimStops = when {
                        forceNowPlayingArtwork && gentleArtBlur -> listOf(
                            Color.Black.copy(alpha = 0.34f),
                            Color.Black.copy(alpha = 0.14f),
                            baseBg.copy(alpha = 0.46f),
                            baseBg.copy(alpha = 0.84f)
                        )
                        forceNowPlayingArtwork -> listOf(
                            baseBg.copy(alpha = 0.28f),
                            baseBg.copy(alpha = 0.42f),
                            baseBg.copy(alpha = 0.68f),
                            baseBg.copy(alpha = 0.88f)
                        )
                        else -> listOf(
                            baseBg.copy(alpha = 0.18f),
                            baseBg.copy(alpha = 0.58f),
                            baseBg.copy(alpha = 0.88f)
                        )
                    }
                    drawRect(brush = Brush.verticalGradient(colors = scrimStops))
                }
        )
    }
}

/**
 * Multi-ring counter-rotating Glassmorphic Phaser Halo with chromatic sweep arcs
 * and breathing Chameleon glow around Now Playing & Hero artwork.
 */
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
        val activeBoost = if (isPlaying) 1f else 0.52f
        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val deg = (phase * 180f / PI.toFloat())

        // Breathing chromatic aura behind artwork
        val pulseScale = 0.95f + 0.05f * sin(phase)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    neo.activeAccent.copy(alpha = 0.36f * activeBoost),
                    neo.ambientPrimary.copy(alpha = 0.28f * activeBoost),
                    neo.palette.secondary.copy(alpha = 0.14f * activeBoost),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * 0.64f * pulseScale
            ),
            radius = minDim * 0.64f * pulseScale,
            center = center
        )

        // Concentric counter-rotating glassmorphic phaser refraction arcs
        val ringCount = if (neo.glassPhaserMode == GlassPhaserMode.PULSE) 3 else 2
        for (i in 0 until ringCount) {
            val offsetPhase = phase + i * 1.35f
            val ringScale = 0.50f + i * 0.052f + 0.016f * sin(offsetPhase)
            val r = minDim * ringScale
            val topLeft = Offset(center.x - r, center.y - r)
            val arcSize = Size(r * 2f, r * 2f)
            val startAngle = (deg * (if (i % 2 == 0) 1f else -0.8f) + i * 105f) % 360f
            val alpha = (0.42f - i * 0.08f) * activeBoost

            drawCircle(
                color = Color.White.copy(alpha = 0.10f * activeBoost),
                radius = r,
                center = center,
                style = Stroke(width = 1.4f)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        neo.activeAccent.copy(alpha = alpha),
                        Color.White.copy(alpha = (alpha * 1.2f).coerceAtMost(0.95f)),
                        neo.palette.secondary.copy(alpha = alpha),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = startAngle,
                sweepAngle = 155f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 3.0f, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Live animated sonic equalizer bars for Home Hero, Quick-Pick active tiles,
 * Mini-Player, and Live Music Notification items.
 */
@Composable
fun LiveEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = LocalNeoTheme.current.activeAccent,
    barCount: Int = 4,
    barWidth: Dp = 3.dp
) {
    val neo = LocalNeoTheme.current
    val animate = isPlaying && !neo.reducedMotion
    val idleHeights = listOf(0.35f, 0.58f, 0.42f, 0.30f)
    val heights = if(animate) {
    val transition = rememberInfiniteTransition(label = "liveEqBars")

    val p1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar1"
    )
    val p2 by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar2"
    )
    val p3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar3"
    )
    val p4 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(tween(390, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar4"
    )

    listOf(p1, p2, p3, p4)
    } else idleHeights

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until barCount) {
            val frac = if (animate) heights[i % heights.size] else idleHeights[i % idleHeights.size]
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight(frac.coerceIn(0.18f, 1f))
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
