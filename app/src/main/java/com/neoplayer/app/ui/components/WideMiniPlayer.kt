package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import com.neoplayer.app.ui.theme.LiveEqualizerBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass

/** One playback state/callback owner, no controller here. Only the shell measures/reserves its space. */
@Composable
internal fun WideMiniPlayer(
    state: PlaybackUiState, onPlay: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onLike: () -> Unit,
    onLyrics: () -> Unit, onQueue: () -> Unit, onVolume: (Float) -> Unit,
    onExpand: () -> Unit, modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val neo = LocalNeoTheme.current
    var volumeOpen by remember { mutableStateOf(false) }
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.88f)))).navigationBarsPadding().displayCutoutPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        val inlineVolume = maxWidth >= 1050.dp && LocalDensity.current.fontScale < 1.3f
        val stacked = maxWidth < 800.dp || LocalDensity.current.fontScale > 1.3f
        @Composable fun transport() {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                WideMiniAction(Icons.Filled.Shuffle, "Shuffle", onShuffle, active = state.shuffleEnabled)
                WideMiniAction(Icons.Filled.SkipPrevious, "Previous", onPrevious)
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White)
                    .clickable(onClick = onPlay).testTag("wide_mini_play_pause"), contentAlignment = Alignment.Center) {
                    if (state.isBuffering && !state.isPlaying && !neo.reducedMotion) CircularProgressIndicator(
                        color = Color(0xFF0E0E12), strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    else Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (state.isPlaying) "Pause" else "Play", tint = Color(0xFF0E0E12), modifier = Modifier.size(28.dp))
                }
                WideMiniAction(Icons.Filled.SkipNext, "Next", onNext)
                WideMiniAction(if (state.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    "Repeat", onRepeat, active = state.repeatMode > 0)
            }
        }
        @Composable fun info(modifier: Modifier) {
            Box(modifier.clickable(onClick = onExpand).testTag("wide_mini_expand")) {
                Column {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(track.artworkUri, track.album, Modifier.size(44.dp), isCircular = true)
                        LiveEqualizerBars(isPlaying = state.isPlaying, color = neo.activeAccent, barCount = 3,
                            barWidth = 2.dp, modifier = Modifier.padding(start = 8.dp).height(14.dp))
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(track.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                            Text(trackSourceBadge(track), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))) {
                        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface))
                    }
                }
            }
        }
        @Composable fun actions() {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WideMiniAction(if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    "Favourite", onLike, active = track.isFavourite)
                WideMiniAction(NeoStudioIcons.LyricsQuote, "Lyrics", onLyrics)
                WideMiniAction(Icons.AutoMirrored.Filled.QueueMusic, "Queue", onQueue)
                if (inlineVolume) Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume", tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), modifier = Modifier.padding(10.dp).size(20.dp))
                else Box {
                    WideMiniAction(Icons.AutoMirrored.Filled.VolumeUp, "Volume", { volumeOpen = !volumeOpen })
                    DropdownMenu(expanded = volumeOpen && !inlineVolume, onDismissRequest = { volumeOpen = false }) {
                        Column(Modifier.width(220.dp).padding(16.dp)) {
                            Text("Volume")
                            FluidTrackSlider(state.mediaVolumeRatio, onVolume, Modifier.testTag("wide_mini_volume"))
                        }
                    }
                }
                if (inlineVolume) FluidTrackSlider(state.mediaVolumeRatio, onVolume,
                    Modifier.width(100.dp).testTag("wide_mini_volume"), thumbRadius = 5.dp, trackHeight = 3.dp)
            }
        }
        Column(Modifier.widthIn(max = 1380.dp).fillMaxWidth().liquidGlass(RoundedCornerShape(36.dp), elevated = true)
            .background(Color(0xC71C1C22), RoundedCornerShape(36.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("wide_mini_player")) {
            if (stacked) {
                info(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) { transport(); actions() }
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                transport(); info(Modifier.weight(1f)); actions()
            }
        }
    }
}

@Composable private fun WideMiniAction(icon: ImageVector, label: String, action: () -> Unit, active: Boolean = false) {
    IconButton(onClick = action, modifier = Modifier.size(40.dp).testTag("wide_mini_${if (label == "Volume") "volume_toggle" else label.lowercase()}")) {
        Icon(icon, label, tint = if (active) LocalNeoTheme.current.activeAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
    }
}
