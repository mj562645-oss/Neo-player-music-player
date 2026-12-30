package com.neoplayer.app.ui.components

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import com.neoplayer.app.data.media.LyricLine
import com.neoplayer.app.data.media.LyricWord
import com.neoplayer.app.data.media.lyricGlowRadius
import com.neoplayer.app.data.media.lyricWordProgress

/** Feathered sung→pending edge, clamped at both endpoints; no shader/API-31 dependency. */
internal fun lyricWipeBrush(progress: Float, widthPx: Float, sung: Color, pending: Color): Brush {
    val p = progress.coerceIn(0f, 1f)
    val width = widthPx.coerceAtLeast(1f)
    return when {
        p <= 0f -> Brush.horizontalGradient(listOf(pending, pending), endX = width)
        p >= 1f -> Brush.horizontalGradient(listOf(sung, sung), endX = width)
        else -> {
            val feather = (8f / width).coerceIn(0.015f, 0.20f)
            Brush.horizontalGradient(0f to sung, (p - feather).coerceAtLeast(0f) to sung,
                (p + feather).coerceAtMost(1f) to pending, 1f to pending, endX = width)
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
internal fun SyncedLyricWord(
    word: LyricWord,
    positionMs: () -> Long,
    activeLine: Boolean,
    style: TextStyle,
    ink: Color,
    pendingInk: Color,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    lightTheme: Boolean = false
) {
    // Only the currently wiping word changes each tick; pending/completed words remain stable.
    val progress by remember(word, positionMs) { derivedStateOf { lyricWordProgress(word, positionMs()) } }
    val singing by remember(word, positionMs, activeLine) {
        derivedStateOf { activeLine && positionMs() >= word.startTimeMs && positionMs() < word.endTimeMs }
    }
    val motion = if (reducedMotion) snap<Float>() else spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
    val scale by animateFloatAsState(if (singing && !reducedMotion) { if(lightTheme) 1.03f else 1.04f } else 1f, motion, label = "lyricWordScale")
    val lift by animateFloatAsState(if (singing && !reducedMotion) -6f else 0f, motion, label = "lyricWordLift")
    var width by remember(word.text) { mutableFloatStateOf(1f) }
    val brush = remember(progress, width, ink, pendingInk) { lyricWipeBrush(progress, width, ink, pendingInk) }
    Text(word.text, softWrap = false, maxLines = 1, style = style.copy(brush = brush,
        // Keep high-contrast artwork-adaptive text in light mode; white is only the soft halo.
        shadow = if (singing && !reducedMotion) Shadow(Color.White.copy(alpha = if (lightTheme) 0.38f else 0.55f),
            blurRadius = if(lightTheme) 14f else lyricGlowRadius(Build.VERSION.SDK_INT)) else null),
        modifier = modifier.width(IntrinsicSize.Max).onSizeChanged { width = it.width.toFloat() }.graphicsLayer {
            scaleX = scale; scaleY = scale; translationY = lift
        })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncedLyricWords(
    line: LyricLine, positionMs: () -> Long, active: Boolean, style: TextStyle,
    ink: Color, pendingInk: Color, reducedMotion: Boolean, light: Boolean,
    modifier: Modifier = Modifier
) {
    FlowRow(modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = if (line.isSecondaryVocal) Arrangement.Absolute.Right else Arrangement.Start) {
        line.words.forEachIndexed { index, word -> key(index, word) {
            SyncedLyricWord(word, positionMs, active, style, ink,
                if (active) pendingInk else ink, reducedMotion, lightTheme = light)
        } }
    }
}
