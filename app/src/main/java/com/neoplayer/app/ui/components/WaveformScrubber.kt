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
import com.neoplayer.app.ui.theme.LocalPlaybackForeground
import com.neoplayer.app.ui.theme.playbackTextBlend
import com.neoplayer.app.ui.theme.ScrubberStyle
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.tabularNumericStyle
import kotlin.math.*

/** Deterministic decorative envelope, not a claim to have decoded the track's audio samples. */
internal fun proceduralWaveform(seed: String, count: Int = 42): List<Float> {
    val phase = (seed.hashCode().toLong() and 0xffff) / 65535f * 6.283185f
    return List(count.coerceIn(1, 60)) { index ->
        val x = index.toFloat()
        (0.12f + 0.44f * abs(sin(x * 0.29f + phase)) + 0.28f * abs(sin(x * 0.83f + phase * 1.7f)) +
            0.16f * abs(cos(x * 1.91f - phase))).coerceIn(0f, 1f)
    }
}
internal fun waveformTarget(fraction: Float, durationMs: Long): Long =
    if (durationMs <= 0 || !fraction.isFinite()) 0L else (fraction.coerceIn(0f, 1f).toDouble() * durationMs).toLong().coerceIn(0L, durationMs)

/** Waveform edges align with the timestamp row, rather than a short fixed-width island. */
internal fun scrubberSpan(width: Float, density: Float, style: ScrubberStyle, count: Int = 42): Pair<Float, Float> {
    val available = width.coerceAtLeast(1f)
    val span = if (style == ScrubberStyle.CLASSIC) (available - 13f * density).coerceAtLeast(1f)
        else (available - 4f * density).coerceAtLeast(1f)
    return (available - span) / 2f to span
}

internal val WaveformSideInset = 16.dp

/** Static envelope: playback time and play/pause state never change bar geometry. */
internal fun waveformBarHeight(peak: Float, compact: Boolean): Float =
    6f + 16f * peak.coerceIn(0f, 1f)

/** One seek on release (or accessibility action); ticks never send repeated player/network seeks. */
@Composable
@Suppress("UNUSED_PARAMETER") // isPlaying is retained for call-site compatibility, not animation.
internal fun WaveformScrubber(trackKey: String, positionMs: Long, durationMs: Long, isPlaying: Boolean,
    onSeek: (Long) -> Unit, modifier: Modifier = Modifier, showRemaining: Boolean = true,
    tag: String = "now_playing_seek_slider", style: ScrubberStyle = ScrubberStyle.WAVEFORM, compact: Boolean = false) {
    val neo = LocalNeoTheme.current
    val ink = MaterialTheme.colorScheme.onSurface
    val foreground = LocalPlaybackForeground.current
    val played = if (neo.isDark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF1C1C1E)
    val unplayed = played.copy(alpha = if (neo.isDark) .28f else .18f)
    val metadata = foreground?.metadata ?: ink.copy(alpha = 0.65f)
    val haptics = LocalHapticFeedback.current
    val enabled = durationMs > 0L
    val bars = remember(trackKey) { proceduralWaveform(trackKey) }
    var preview by remember(trackKey, durationMs) { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    val tickEnabled by rememberUpdatedState(neo.hapticFeedback)
    val fraction = preview ?: if (enabled) (positionMs.coerceIn(0L, durationMs).toDouble() / durationMs).toFloat() else 0f
    val shownPosition = if (preview != null) waveformTarget(fraction, durationMs) else positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
    // Only the explicit Classic/Waveform style change fades; the waveform itself stays static.
    val blend by animateFloatAsState(if (style == ScrubberStyle.WAVEFORM) 1f else 0f, tween(if (neo.reducedMotion) 0 else 220), label = "scrubberStyleFade")
    val capsuleHeight by animateFloatAsState(if(preview != null) 11f else 7f,tween(if(neo.reducedMotion) 0 else 140),label="capsuleTouchHeight")
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(if (compact) 52.dp else 64.dp).then(if (tag == "now_playing_seek_slider") Modifier.testTag("now_playing_seek_slider") else Modifier.testTag(tag)).semantics {
            contentDescription = if (style == ScrubberStyle.WAVEFORM) "Song position waveform" else "Song position"
            stateDescription = "${LrcParser.formatTimestamp(shownPosition)} of ${LrcParser.formatTimestamp(durationMs.coerceAtLeast(0))}"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f, 0)
            if (!enabled) disabled()
            setProgress { value ->
                if (!enabled || !value.isFinite()) false else { seek(waveformTarget(value, durationMs)); true }
            }
        }.then(if (foreground?.deepInk == true) Modifier.playbackTextBlend(foreground) else Modifier).pointerInput(trackKey, durationMs, enabled, haptics, style) {
            if (!enabled) return@pointerInput
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var lastBar = -1
                    var lastTick = 0L
                    fun previewAt(x: Float, time: Long) {
                        val (start, span) = scrubberSpan(size.width.toFloat(), density, style, bars.size)
                        val value = ((x - start) / span).coerceIn(0f, 1f)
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
            if (blend < 1f) {
                val stroke = capsuleHeight.dp.toPx()
                val (start, width) = scrubberSpan(size.width, density, ScrubberStyle.CLASSIC)
                val centerY = size.height / 2f
                val x = start + width * fraction
                drawLine(unplayed.copy(alpha = unplayed.alpha * (1f - blend)), Offset(start, centerY), Offset(start + width, centerY), stroke, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(played.copy(alpha = 1f - blend), Offset(start, centerY), Offset(x, centerY), stroke, androidx.compose.ui.graphics.StrokeCap.Round)

            }
            val (waveStart, waveWidth) = scrubberSpan(size.width, density, ScrubberStyle.WAVEFORM, bars.size)
            val scale = waveWidth / (bars.size * 2.5f + (bars.size - 1) * 2f)
            val barWidth = 2.5.dp.toPx().coerceAtMost(waveWidth / bars.size)
            val gap = (waveWidth - bars.size * barWidth) / (bars.size - 1).coerceAtLeast(1)
            bars.forEachIndexed { index, peak ->
                val height = (waveformBarHeight(peak, compact) * if(preview != null && abs(index - fraction * (bars.size-1)) < 2) 1.15f else 1f).dp.toPx()
                    .coerceAtMost((size.height - 4.dp.toPx()).coerceAtLeast(1f))
                val color = if (index.toFloat() < fraction * bars.size) played else unplayed
                drawRoundRect(color.copy(alpha = color.alpha * blend),
                    Offset(waveStart + index * (barWidth + gap), (size.height - height) / 2f), Size(barWidth, height), CornerRadius(barWidth / 2f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp).playbackTextBlend(foreground), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(LrcParser.formatTimestamp(shownPosition), Modifier.testTag("${tag}_elapsed"), style = tabularNumericStyle(12f, if (foreground?.deepInk == true) foreground.primary else metadata))
            Text(if (showRemaining || preview != null) LrcParser.formatSignedRemaining(shownPosition, durationMs.coerceAtLeast(0))
                else LrcParser.formatTimestamp(durationMs.coerceAtLeast(0)), Modifier.testTag("${tag}_remaining"), style = tabularNumericStyle(12f, foreground?.remaining ?: metadata))
        }
    }
}

/** Both styles share exactly one gesture owner and timestamp row, so switching cannot move controls. */
@Composable
internal fun PlaybackScrubber(trackKey: String, positionMs: Long, durationMs: Long, isPlaying: Boolean,
    onSeek: (Long) -> Unit, modifier: Modifier = Modifier, showRemaining: Boolean = true,
    tag: String = "now_playing_seek_slider", compact: Boolean = false) {
    WaveformScrubber(trackKey, positionMs, durationMs, isPlaying, onSeek, modifier, showRemaining, tag,
        style = LocalNeoTheme.current.scrubberStyle, compact = compact)
}
