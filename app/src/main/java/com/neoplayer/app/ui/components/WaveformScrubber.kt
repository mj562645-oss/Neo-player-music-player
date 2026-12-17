package com.neoplayer.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.tabularNumericStyle
import kotlinx.coroutines.isActive
import kotlin.math.*

/** Deterministic decorative envelope, not a claim to have decoded the track's audio samples. */
internal fun proceduralWaveform(seed: String, count: Int = 52): List<Float> {
    val phase = (seed.hashCode().toLong() and 0xffff) / 65535f * 6.283185f
    return List(count.coerceIn(45, 60)) { index ->
        val x = index.toFloat()
        (0.12f + 0.44f * abs(sin(x * 0.29f + phase)) + 0.28f * abs(sin(x * 0.83f + phase * 1.7f)) +
            0.16f * abs(cos(x * 1.91f - phase))).coerceIn(0f, 1f)
    }
}
internal fun waveformTarget(fraction: Float, durationMs: Long): Long =
    if (durationMs <= 0 || !fraction.isFinite()) 0L else (fraction.coerceIn(0f, 1f).toDouble() * durationMs).toLong().coerceIn(0L, durationMs)

/** One seek on release (or accessibility action); ticks never send repeated player/network seeks. */
@Composable
internal fun WaveformScrubber(trackKey: String, positionMs: Long, durationMs: Long, isPlaying: Boolean,
    onSeek: (Long) -> Unit, modifier: Modifier = Modifier, showRemaining: Boolean = true,
    tag: String = "now_playing_seek_slider") {
    val neo = LocalNeoTheme.current
    val ink = MaterialTheme.colorScheme.onSurface
    val played = neo.activeAccent
    val unplayed = ink.copy(alpha = if (neo.isDark) 0.25f else 0.20f)
    val haptics = LocalHapticFeedback.current
    val enabled = durationMs > 0L
    val bars = remember(trackKey) { proceduralWaveform(trackKey) }
    var preview by remember(trackKey, durationMs) { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val tickEnabled by rememberUpdatedState(neo.hapticFeedback)
    val fraction = preview ?: if (enabled) (positionMs.coerceIn(0L, durationMs).toDouble() / durationMs).toFloat() else 0f
    val shownPosition = if (preview != null) waveformTarget(fraction, durationMs) else positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
    // Only draw observes this clock: playback micro-motion does not recompose the control hierarchy.
    val moving = isPlaying && !neo.reducedMotion
    val phase: State<Float> = if (moving) rememberInfiniteTransition(label = "waveformPulse").animateFloat(
        0f, 6.283185f, infiniteRepeatable(tween(1650, easing = LinearEasing), RepeatMode.Restart), label = "waveformPhase")
        else remember(trackKey) { mutableFloatStateOf(0f) }
    val pulse = remember(trackKey) { Animatable(0f) }
    LaunchedEffect(moving, trackKey) { pulse.animateTo(if (moving) 1f else 0f, tween(if (neo.reducedMotion) 0 else 240)) }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(44.dp).then(if (tag == "now_playing_seek_slider") Modifier.testTag("now_playing_seek_slider") else Modifier.testTag(tag)).semantics {
            contentDescription = "Song position waveform"
            stateDescription = "${LrcParser.formatTimestamp(shownPosition)} of ${LrcParser.formatTimestamp(durationMs.coerceAtLeast(0))}"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f, bars.size - 1)
            if (!enabled) disabled()
            setProgress { value ->
                if (!enabled || !value.isFinite()) false else { seek(waveformTarget(value, durationMs)); true }
            }
        }.pointerInput(trackKey, durationMs, enabled, haptics) {
            if (!enabled) return@pointerInput
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var lastBar = -1
                    var lastTick = 0L
                    fun previewAt(x: Float, time: Long) {
                        val value = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        preview = value
                        val bar = (value * (bars.size - 1)).roundToInt()
                        if (bar != lastBar && time - lastTick >= 35L && tickEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastTick = time
                        }
                        lastBar = bar
                    }
                    previewAt(down.position.x, down.uptimeMillis)
                    val released = drag(down.id) { change ->
                        previewAt(change.position.x, change.uptimeMillis)
                        change.consume()
                    }
                    if (released) preview?.let { seek(waveformTarget(it, durationMs)) }
                    preview = null
                }
            } finally { preview = null }
        }) {
            val barWidth = minOf(2.5.dp.toPx(), size.width / (bars.size * 1.8f))
            val gap = ((size.width - barWidth * bars.size) / (bars.size - 1)).coerceAtLeast(0f)
            val playhead = fraction * (bars.size - 1)
            bars.forEachIndexed { index, peak ->
                val proximity = (1f - abs(index - playhead) / 5f).coerceIn(0f, 1f)
                val motion = 1f + sin(phase.value + index * 0.71f) * 0.08f * proximity * pulse.value
                val touched = preview != null && index == playhead.roundToInt()
                val height = (6.dp.toPx() + 20.dp.toPx() * peak) * motion * if (touched) 1.25f else 1f
                drawRoundRect(if (index.toFloat() < fraction * bars.size) played else unplayed,
                    Offset(index * (barWidth + gap), (size.height - height) / 2f), Size(barWidth, height), CornerRadius(barWidth / 2f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(LrcParser.formatTimestamp(shownPosition), Modifier.testTag("${tag}_elapsed"), style = tabularNumericStyle(11.5f, ink.copy(alpha = 0.65f)))
            Text(if (showRemaining || preview != null) LrcParser.formatSignedRemaining(shownPosition, durationMs.coerceAtLeast(0))
                else LrcParser.formatTimestamp(durationMs.coerceAtLeast(0)), Modifier.testTag("${tag}_remaining"), style = tabularNumericStyle(11.5f, ink.copy(alpha = 0.65f)))
        }
    }
}
