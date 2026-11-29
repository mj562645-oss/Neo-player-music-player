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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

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
                        Color(0xFF1D202B).copy(alpha = 0.72f),
                        Color(0xFF12141B).copy(alpha = 0.80f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.78f),
                        Color(0xFFF0F2F8).copy(alpha = 0.84f)
                    )
                )
            }
        }
        GlassStyle.CLEAR -> {
            if (neo.isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.03f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.25f)
                    )
                )
            }
        }
        GlassStyle.TINTED -> {
            Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = if (neo.isDark) 0.20f else 0.14f),
                    (if (neo.isDark) Color(0xFF12141B) else Color.White).copy(alpha = 0.82f)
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

    this
        .clip(resolvedShape)
        .background(brush = surfaceBrush, shape = resolvedShape)
        .border(BorderStroke(borderWidth, rimBrush), shape = resolvedShape)
        .drawWithContent {
            drawContent()
            if (resolvedStyle != GlassStyle.SOLID) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (neo.isDark) 0.18f else 0.55f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.08f, 1f),
                    end = Offset(size.width * 0.92f, 1f),
                    strokeWidth = 1.5f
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryColor, Color.Transparent),
                            center = Offset(size.width * 0.2f, size.height * 0.18f),
                            radius = size.maxDimension * 0.85f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryColor, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.72f),
                            radius = size.maxDimension * 0.90f
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseBg.copy(alpha = 0.25f),
                                baseBg.copy(alpha = 0.65f),
                                baseBg.copy(alpha = 0.92f)
                            )
                        )
                    )
                }
        )
    }
}
