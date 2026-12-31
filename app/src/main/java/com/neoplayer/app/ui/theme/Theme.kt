package com.neoplayer.app.ui.theme

import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.setValue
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.PI

val LocalNeoTheme = staticCompositionLocalOf { NeoThemeConfig() }
val LocalGlassPhaserState = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

private val DarkBg = Color(0xFF0E0E12)
private val DarkSurface = Color(0xFF171A23)
private val DarkSurfaceVariant = Color(0xFF222734)

@Composable
fun NeoPlayerTheme(
    config: NeoThemeConfig,
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var highContrast by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var systemReduce by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    DisposableEffect(context) {
        fun refresh() {
            highContrast = android.provider.Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
            systemReduce = android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refresh() }
        }
        refresh()
        context.contentResolver.registerContentObserver(android.provider.Settings.Secure.getUriFor("high_text_contrast_enabled"), false, observer)
        context.contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(android.provider.Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val reduced = config.reducedMotion || systemReduce
    val animDuration = if (reduced) 0 else 450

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
        reducedMotion = reduced,
        palette = config.palette.copy(accent = smoothPaletteAccent),
        ambientPrimary = smoothPrimary,
        ambientSecondary = smoothSecondary,
        ambientBackdrop = smoothBackdrop,
        chameleonAccent = smoothChameleonAccent
    )

    // Obsidian stays constant; Chameleon colors tint the glass and ambient artwork, not a light canvas.
    val darkTintedSurface = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurface, smoothPrimary, 0.16f)
    } else DarkSurface

    val darkTintedSurfaceVariant = if (animatedConfig.hasActiveTrackArt) {
        lerp(DarkSurfaceVariant, smoothSecondary, 0.20f)
    } else DarkSurfaceVariant

    val rawAccent = if (animatedConfig.palette.id == "chameleon" && animatedConfig.hasActiveTrackArt) animatedConfig.chameleonAccent else animatedConfig.palette.accent
    val roles = neoColors(animatedConfig.isDark, rawAccent, highContrast, reduced)
    val colorScheme = if (!animatedConfig.isDark) neoLightColorScheme(roles.accentText).copy(
        background=roles.background, onBackground=roles.textPrimary, surface=roles.surface,
        surfaceVariant=roles.backgroundGrouped, onSurface=roles.textPrimary, onSurfaceVariant=roles.textSecondary,
        outline=roles.border, outlineVariant=roles.divider, primaryContainer=roles.accentSoft,
        onPrimaryContainer=roles.accentText
    ) else darkColorScheme(
            primary = roles.accentText,
            onPrimary = if (androidx.core.graphics.ColorUtils.calculateContrast(android.graphics.Color.WHITE, roles.accentText.toArgb()) >= 4.5) Color.White else Color.Black,
            secondary = animatedConfig.palette.secondary,
            onSecondary = Color.White,
            background = DarkBg,
            onBackground = Color.White,
            surface = roles.surface,
            onSurface = Color.White,
            surfaceVariant = roles.backgroundGrouped,
            onSurfaceVariant = roles.textSecondary,
            outline = Color.White.copy(alpha = 0.14f)
        )

    val shapes = Shapes(
        small = RoundedCornerShape(animatedConfig.cornerStyle.pillRadius),
        medium = RoundedCornerShape(if(animatedConfig.isDark) animatedConfig.cornerStyle.cardRadius else 28.dp),
        large = RoundedCornerShape((animatedConfig.cornerStyle.cardRadius.value + 6f).dp)
    )

    val barPolarity = remember { SystemBarPolarity() }
    val brightBars = !animatedConfig.isDark
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as? Activity)?.window
        DisposableEffect(window, view, brightBars) {
            if (window != null) {
                (view.context as? androidx.activity.ComponentActivity)?.let { activity ->
                    activity.enableEdgeToEdge(
                        statusBarStyle = if (brightBars) androidx.activity.SystemBarStyle.light(android.graphics.Color.WHITE, android.graphics.Color.BLACK) else androidx.activity.SystemBarStyle.dark(android.graphics.Color.BLACK),
                        navigationBarStyle = if (brightBars) androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK) else androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
                }
                @Suppress("DEPRECATION")
                window.statusBarColor = if(brightBars) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                window.decorView.setBackgroundColor(if(brightBars) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = brightBars
                controller.isAppearanceLightNavigationBars = brightBars
            }
            onDispose { }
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
        LocalSystemBarPolarity provides barPolarity,
        LocalNeoTheme provides animatedConfig,
        LocalNeoColors provides roles,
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
