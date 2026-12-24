package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass

/** Shared playback owner in the shell; no player/session or timer is created by this surface. */
@Composable
internal fun WideMiniPlayer(
    state: PlaybackUiState, onPlay: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onShuffle: () -> Unit, onRepeat: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit,
    onEqualizer: () -> Unit, onMore: () -> Unit, onSeek: (Long) -> Unit,
    onExpand: () -> Unit, modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val neo = LocalNeoTheme.current
    val accent = Color(0xFFFA2D48)
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    var seeking by remember(track.id) { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.fillMaxWidth().navigationBarsPadding().displayCutoutPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        // A 720dp landscape pill; small split windows and large type use a two-line fallback.
        val stacked = maxWidth < 660.dp || LocalDensity.current.fontScale > 1.3f
        @Composable fun transport() {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WideMiniAction(Icons.Filled.Shuffle, "Shuffle", onShuffle, state.shuffleEnabled)
                WideMiniAction(Icons.Filled.SkipPrevious, "Previous", onPrevious)
                IconButton(onClick = onPlay, modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White).testTag("wide_mini_play_pause")) {
                    if (state.isBuffering && !state.isPlaying && !neo.reducedMotion) CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (state.isPlaying) "Pause" else "Play", tint = Color(0xFF16161A))
                }
                WideMiniAction(Icons.Filled.SkipNext, "Next", onNext)
                WideMiniAction(if (state.repeatMode == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat", onRepeat, state.repeatMode > 0)
            }
        }
        @Composable fun info(modifier: Modifier) {
            Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                NeoAlbumArtwork(track.artworkUri, track.album, Modifier.size(44.dp).clickable(onClick = onExpand), cornerRadius = 8.dp)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Column(Modifier.fillMaxWidth().clickable(onClick = onExpand).testTag("wide_mini_expand")) {
                        Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    }
                    FluidTrackSlider(seeking ?: progress, { seeking = it }, Modifier.fillMaxWidth().height(16.dp)
                            // A nested merge boundary keeps the adjustable slider independent of
                            // the capsule's expand action in the merged accessibility tree.
                            .semantics(mergeDescendants = true) { contentDescription = "Playback position" }
                            .testTag("wide_mini_seek"),
                        onValueChangeFinished = { seeking?.let { onSeek((it * state.durationMs).toLong()) }; seeking = null },
                        activeTrackColor = accent, thumbColor = Color.White, thumbRadius = 3.dp, trackHeight = 2.dp)
                }
            }
        }
        @Composable fun actions() {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WideMiniAction(Icons.Filled.MoreHoriz, "More", onMore)
                WideMiniAction(NeoStudioIcons.LyricsQuote, "Lyrics", onLyrics)
                WideMiniAction(Icons.AutoMirrored.Filled.QueueMusic, "Queue", onQueue)
                WideMiniAction(DrawerGlyphs.Faders, "Equalizer", onEqualizer)
            }
        }
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()
            .liquidGlass(RoundedCornerShape(32.dp), style = com.neoplayer.app.ui.theme.GlassStyle.FROSTED, backdropBlur = 36f, backdropSaturation = 1.6f)
            .background((if (neo.isDark) Color(0xFF16161A) else Color.White).copy(alpha = 0.78f), RoundedCornerShape(32.dp))
            .clickable(onClick = onExpand).padding(horizontal = 8.dp, vertical = 8.dp).testTag("wide_mini_player")) {
            if (stacked) {
                info(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { transport(); actions() }
            } else Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                transport(); info(Modifier.weight(1f)); actions()
            }
        }
    }
}

@Composable private fun WideMiniAction(icon: ImageVector, label: String, action: () -> Unit, active: Boolean = false) {
    IconButton(onClick = action, modifier = Modifier.size(40.dp).testTag("wide_mini_${label.lowercase()}")) {
        Icon(icon, label, tint = if (active) Color(0xFFFA2D48) else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}
