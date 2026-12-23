package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.PlaybackUiState
import com.neoplayer.app.ui.stats.ListeningInsights
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard

/** Personal editorial feed backed entirely by the existing local library/history and player. */
@Composable
internal fun ListenerProfileScreen(
    tracks: List<TrackEntity>, playlists: List<PlaylistEntity>, history: List<ListeningHistoryEntity>,
    playback: PlaybackUiState, onBack: () -> Unit, onOpenPlayer: () -> Unit,
    onOpenStats: () -> Unit, onOpenPlaylist: (PlaylistEntity) -> Unit, onOpenPlaylists: () -> Unit,
    onPlayTrack: (TrackEntity) -> Unit
) {
    val insights = remember(history) { ListeningInsights.build(history, year = null) }
    val recent = remember(history, tracks) { profileRecentTracks(history, tracks) }
    val current = playback.currentTrack
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("listener_profile_feed"),
        contentPadding = PaddingValues(bottom = LocalScreenMetrics.current.bottomContentPadding().coerceAtLeast(160.dp)),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "identity") {
            SettingsProfileHeader(tracks.size, playlists.size, onBack, insights.topArtist)
        }
        item(key = "now") {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileSectionTitle("Your soundtrack")
                ProfileSpotlight(
                    eyebrow = if (current == null) "MAKE IT YOURS" else if (playback.isPlaying) "LISTENING NOW" else "PAUSED",
                    title = current?.title ?: "Your next favourite moment",
                    subtitle = current?.artist ?: "Choose a song from your library to start listening.",
                    artwork = current?.artworkUri, enabled = current != null,
                    tag = "profile_now_playing", onClick = onOpenPlayer
                )
            }
        }
        item(key = "stats") {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your listening", Modifier.weight(1f), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onOpenStats) { Text("See all") }
                }
                // Unboxed editorial typography: the shared artwork wash is the only backdrop.
                Column(
                    Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp)
                        .testTag("profile_listening_stats"),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${insights.totalMinutes}", fontSize = 48.sp, lineHeight = 52.sp,
                            letterSpacing = (-1.5).sp, fontWeight = FontWeight.Bold)
                        Text("Minutes listened · All time", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ProfileListeningMetric("${insights.plays}", "Plays", Modifier.weight(1f))
                        ProfileListeningMetric("${insights.uniqueArtists}", "Artists", Modifier.weight(1f))
                        ProfileListeningMetric("${tracks.count { it.isFavourite }}", "Favourites", Modifier.weight(1f))
                    }
                    if (history.isEmpty()) {
                        Text("Your listening story starts with your first song.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // The existing detailed Stats screen explains legacy duration estimates.
                }
                if (insights.topArtist != null) ProfileSpotlight(
                    "IN THE SPOTLIGHT", insights.topArtist, "Your most-listened artist · all time",
                    insights.topTrackArtworkUri?.takeIf { insights.topTrackArtist == insights.topArtist },
                    true, "profile_top_artist", onOpenStats
                )
            }
        }
        item(key = "playlists") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Made by you", Modifier.weight(1f), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onOpenPlaylists) { Text("All playlists") }
                }
                if (playlists.isEmpty()) {
                    TextButton(onClick = onOpenPlaylists, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text("Create your first playlist")
                    }
                } else LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        ProfileSpotlight("YOUR PLAYLIST", playlist.name,
                            playlist.description.ifBlank { if (playlist.isSmart) "Smart playlist" else "Curated by you" },
                            playlist.artworkUri, true, "profile_playlist_${playlist.id}", { onOpenPlaylist(playlist) },
                            Modifier.width(270.dp))
                    }
                }
            }
        }
        if (recent.isNotEmpty()) item(key = "recent") {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileSectionTitle("Recently played")
                Text("Recently played from your available library", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                recent.forEach { track ->
                    LiquidGlassCard(shape = RoundedCornerShape(20.dp)) {
                        Row(Modifier.fillMaxWidth().clickable { onPlayTrack(track) }.testTag("profile_recent_${track.id}"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            AsyncImage(track.artworkUri, null, modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f)) {
                                Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun profileRecentTracks(history: List<ListeningHistoryEntity>, tracks: List<TrackEntity>): List<TrackEntity> {
    val available = tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }.associateBy { it.id }
    return history.sortedByDescending { it.playedAt }.mapNotNull { available[it.trackId] }.distinctBy { it.id }.take(6)
}

@Composable
private fun ProfileListeningMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileSectionTitle(title: String) {
    Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun ProfileSpotlight(
    eyebrow: String, title: String, subtitle: String, artwork: String?, enabled: Boolean,
    tag: String, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth().heightIn(min = 230.dp).clip(RoundedCornerShape(26.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(enabled = enabled, onClick = onClick).testTag(tag)) {
        AsyncImage(artwork, null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.88f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(eyebrow, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(title, fontSize = 29.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.9f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
