package com.neoplayer.app.ui.theme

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

private val DarkBg = Color(0xFF0B0D13)
private val DarkSurface = Color(0xFF171A23)
private val DarkSurfaceVariant = Color(0xFF222734)

private val LightBg = Color(0xFFF2F4F9)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFE5E9F2)

@Composable
fun NeoPlayerTheme(
    config: NeoThemeConfig,
    content: @Composable () -> Unit
) {
    val animDuration = if (config.reducedMotion) 120 else 720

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

    // Infuse rich Chameleon musical atmosphere into the studio canvas when a track is loaded
    val darkTintedBg = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkBg, smoothBackdrop, 0.48f)
    } else DarkBg

    val darkTintedSurface = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurface, smoothPrimary, 0.16f)
    } else DarkSurface

    val darkTintedSurfaceVariant = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurfaceVariant, smoothSecondary, 0.20f)
    } else DarkSurfaceVariant

    val colorScheme = if (animatedConfig.isDark) {
        darkColorScheme(
            primary = animatedConfig.activeAccent,
            onPrimary = Color.White,
            secondary = animatedConfig.palette.secondary,
            onSecondary = Color.White,
            background = darkTintedBg,
            onBackground = Color(0xFFF7F8FC),
            surface = darkTintedSurface,
            onSurface = Color(0xFFF7F8FC),
            surfaceVariant = darkTintedSurfaceVariant,
            onSurfaceVariant = Color(0xFFA6ADBD),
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
            GlassPhaserMode.PULSE -> 5400
            GlassPhaserMode.AURORA -> 8600
            else -> 6800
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

    val metrics = rememberScreenMetrics()

    CompositionLocalProvider(
        LocalNeoTheme provides animatedConfig,
        LocalGlassPhaserState provides phaserState,
        LocalScreenMetrics provides metrics,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildNeoTypography(animatedConfig.fontPreset, metrics.factor),
            shapes = shapes
        ) {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
                content()
            }
        }
    }
}
