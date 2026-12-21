package com.neoplayer.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.LocalPlaybackForeground
import com.neoplayer.app.ui.theme.autoInk

@Composable
internal fun LyricsPlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    enabled: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    size: Dp = 60.dp
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.94f else 1f,
        tween(if (reducedMotion) 0 else 140), label = "lyricsPress")
    val foreground = LocalPlaybackForeground.current
    val pulse = if (isPlaying && enabled && !reducedMotion && foreground?.deepInk != true) {
        val transition = rememberInfiniteTransition(label = "lyricsPlaying")
        val value by transition.animateFloat(0.86f, 1f,
            infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "lyricsHalo")
        value
    } else 0f
    val disc = if (foreground?.deepInk == true) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.autoInk
    val glyph = foreground?.onPlay ?: if (disc.luminance() > 0.5f) Color(0xFF0A0C12) else Color.White
    val showBuffering = isBuffering && !isPlaying
    Box(Modifier.size(size.coerceAtLeast(48.dp))
        .graphicsLayer { scaleX = pressScale; scaleY = pressScale; alpha = if (enabled) 1f else 0.45f }
        .drawBehind {
            if (pulse > 0f && foreground?.deepInk != true) drawCircle(disc.copy(alpha = 0.15f * pulse), radius = this.size.minDimension * 0.56f * pulse)
        }
        .clip(CircleShape).background(disc)
        .drawBehind { if (pressed) drawCircle(playbackPressTint(disc.luminance() > 0.5f)) }
        .clickable(enabled = enabled, role = Role.Button, interactionSource = interactions, indication = null, onClick = onClick)
        .semantics {
            contentDescription = if (isPlaying) "Pause" else "Play"
            stateDescription = when { !enabled -> "No song selected"; showBuffering -> "Buffering"; isPlaying -> "Playing"; else -> "Paused" }
        }.testTag("lyrics_play_pause_button"), contentAlignment = Alignment.Center) {
        if (showBuffering && !reducedMotion) {
            CircularProgressIndicator(color = glyph, strokeWidth = 2.2.dp, modifier = Modifier.size(24.dp))
        } else {
            Crossfade(targetState = isPlaying, animationSpec = tween(if (reducedMotion) 0 else 180), label = "lyricsTransportGlyph") { playing ->
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null, tint = glyph, modifier = Modifier.size(29.dp))
            }
        }
    }
}
