package com.example.ui.theme

import android.app.Activity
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.PI

val LocalNeoTheme = staticCompositionLocalOf { NeoThemeConfig() }
val LocalGlassPhaserState = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

private val DarkBg = Color(0xFF08090C)
private val DarkSurface = Color(0xFF13151B)
private val DarkSurfaceVariant = Color(0xFF1C1F28)

private val LightBg = Color(0xFFF3F4F8)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFE7E9F0)

@Composable
fun NeoPlayerTheme(
    config: NeoThemeConfig,
    content: @Composable () -> Unit
) {
    val colorScheme = if (config.isDark) {
        darkColorScheme(
            primary = config.palette.accent,
            onPrimary = Color.White,
            secondary = config.palette.secondary,
            onSecondary = Color.White,
            background = DarkBg,
            onBackground = Color(0xFFF5F6FA),
            surface = DarkSurface,
            onSurface = Color(0xFFF5F6FA),
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFF9EA4B3),
            outline = Color.White.copy(alpha = 0.14f)
        )
    } else {
        lightColorScheme(
            primary = config.palette.accent,
            onPrimary = Color.White,
            secondary = config.palette.secondary,
            onSecondary = Color.White,
            background = LightBg,
            onBackground = Color(0xFF11131A),
            surface = LightSurface,
            onSurface = Color(0xFF11131A),
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = Color(0xFF565C6B),
            outline = Color.Black.copy(alpha = 0.12f)
        )
    }

    val shapes = Shapes(
        small = RoundedCornerShape(config.cornerStyle.pillRadius),
        medium = RoundedCornerShape(config.cornerStyle.cardRadius),
        large = RoundedCornerShape((config.cornerStyle.cardRadius.value + 6f).dp)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !config.isDark
            controller.isAppearanceLightNavigationBars = !config.isDark
        }
    }

    val phasersActive = config.glassPhaserMode != GlassPhaserMode.OFF && !config.reducedMotion
    val phaserState: State<Float> = if (phasersActive) {
        val transition = rememberInfiniteTransition(label = "neoGlassPhaser")
        val durationMs = when (config.glassPhaserMode) {
            GlassPhaserMode.PULSE -> 7200
            GlassPhaserMode.AURORA -> 11500
            else -> 9500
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
        LocalNeoTheme provides config,
        LocalGlassPhaserState provides phaserState,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildNeoTypography(config.fontPreset),
            shapes = shapes
        ) {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
                content()
            }
        }
    }
}
