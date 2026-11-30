package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.PI

val LocalNeoTheme = staticCompositionLocalOf { NeoThemeConfig() }
val LocalGlassPhaserState = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

// Deep obsidian studio canvas so smoked convex Liquid Glass capsules pop with crisp contrast
private val DarkBg = Color(0xFF0A0B0E)
private val DarkSurface = Color(0xFF17191F)
private val DarkSurfaceVariant = Color(0xFF22252E)

private val LightBg = Color(0xFFF2F4F9)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFE5E9F2)

@Composable
fun NeoPlayerTheme(
    config: NeoThemeConfig,
    content: @Composable () -> Unit
) {
    val animDuration = if (config.reducedMotion) 120 else 760

    val smoothPrimary by animateColorAsState(
        targetValue = config.ambientPrimary,
        animationSpec = tween(animDuration),
        label = "chameleonPrimary"
    )
    val smoothSecondary by animateColorAsState(
        targetValue = config.ambientSecondary,
        animationSpec = tween(animDuration),
        label = "chameleonSecondary"
    )
    val smoothBackdrop by animateColorAsState(
        targetValue = config.ambientBackdrop,
        animationSpec = tween(animDuration),
        label = "chameleonBackdrop"
    )
    val smoothChameleonAccent by animateColorAsState(
        targetValue = config.chameleonAccent,
        animationSpec = tween(animDuration),
        label = "chameleonAccent"
    )
    val smoothPaletteAccent by animateColorAsState(
        targetValue = config.palette.accent,
        animationSpec = tween(animDuration / 2),
        label = "paletteAccent"
    )

    val animatedConfig = config.copy(
        palette = config.palette.copy(accent = smoothPaletteAccent),
        ambientPrimary = smoothPrimary,
        ambientSecondary = smoothSecondary,
        ambientBackdrop = smoothBackdrop,
        chameleonAccent = smoothChameleonAccent
    )

    // Keep the base background ultra-deep obsidian with only a whisper of ambient undertone,
    // allowing convex frosted glass capsules & circular rims to stand out sharply.
    val darkTintedBg = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkBg, smoothBackdrop, 0.24f)
    } else DarkBg

    val darkTintedSurface = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurface, smoothPrimary, 0.10f)
    } else DarkSurface

    val darkTintedSurfaceVariant = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurfaceVariant, smoothSecondary, 0.14f)
    } else DarkSurfaceVariant

    val colorScheme = if (animatedConfig.isDark) {
        darkColorScheme(
            primary = animatedConfig.activeAccent,
            onPrimary = Color.White,
            secondary = animatedConfig.palette.secondary,
            onSecondary = Color.White,
            background = darkTintedBg,
            onBackground = Color(0xFFF7F8FB),
            surface = darkTintedSurface,
            onSurface = Color(0xFFF7F8FB),
            surfaceVariant = darkTintedSurfaceVariant,
            onSurfaceVariant = Color(0xFF9CA2B0),
            outline = Color.White.copy(alpha = 0.14f)
        )
    } else {
        lightColorScheme(
            primary = animatedConfig.activeAccent,
            onPrimary = Color.White,
            secondary = animatedConfig.palette.secondary,
            onSecondary = Color.White,
            background = LightBg,
            onBackground = Color(0xFF101218),
            surface = LightSurface,
            onSurface = Color(0xFF101218),
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = Color(0xFF565C6B),
            outline = Color.Black.copy(alpha = 0.10f)
        )
    }

    val shapes = Shapes(
        small = RoundedCornerShape(animatedConfig.cornerStyle.pillRadius),
        medium = RoundedCornerShape(animatedConfig.cornerStyle.cardRadius),
        large = RoundedCornerShape((animatedConfig.cornerStyle.cardRadius.value + 6f).dp)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !animatedConfig.isDark
            controller.isAppearanceLightNavigationBars = !animatedConfig.isDark
        }
    }

    val phasersActive = animatedConfig.glassPhaserMode != GlassPhaserMode.OFF && !animatedConfig.reducedMotion
    val phaserState: State<Float> = if (phasersActive) {
        val transition = rememberInfiniteTransition(label = "neoGlassPhaser")
        val durationMs = when (animatedConfig.glassPhaserMode) {
            GlassPhaserMode.PULSE -> 7600
            GlassPhaserMode.AURORA -> 11800
            else -> 9800
        }
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phaserPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    CompositionLocalProvider(
        LocalNeoTheme provides animatedConfig,
        LocalGlassPhaserState provides phaserState,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildNeoTypography(animatedConfig.fontPreset),
            shapes = shapes
        ) {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
                content()
            }
        }
    }
}
