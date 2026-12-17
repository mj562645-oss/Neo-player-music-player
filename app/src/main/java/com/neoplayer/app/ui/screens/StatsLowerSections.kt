package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.LocalNeoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val StatsMuted = Color(0xFF8E8E93)
internal fun statsInkColor(dark: Boolean) = if (dark) Color.White else Color.Black
internal fun statsCanvasColor(dark: Boolean) = if (dark) Color(0xFF0E0E12) else Color.White
internal fun statsTrackColor(dark: Boolean) = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

internal data class StatsAlbumSummary(val title: String, val artist: String, val events: List<ListeningHistoryEntity>) {
    val minutes: Long get() = events.sumOf { it.durationListenedMs } / 60_000L
}
internal fun statsAlbumSummaries(history: List<ListeningHistoryEntity>) = history.groupBy { it.albumName to it.artistName }
    .entries.sortedByDescending { it.value.size }.map { StatsAlbumSummary(it.key.first, it.key.second, it.value) }

internal data class StatsGenreSummary(val name: String, val plays: Int, val minutes: Long, val fraction: Float)
internal fun statsGenreSummaries(history: List<ListeningHistoryEntity>): List<StatsGenreSummary> =
    history.groupBy { it.genre.ifBlank { "Other" } }.entries.sortedByDescending { it.value.size }.take(6).map {
        StatsGenreSummary(it.key, it.value.size, it.value.sumOf { row -> row.durationListenedMs } / 60_000L,
            it.value.size.toFloat() / history.size.coerceAtLeast(1))
    }

@Composable internal fun StatsActivityChart(counts: List<Int>, peak: Int?, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    val labels = listOf("Night", "Early", "Morn", "Midday", "Eve", "Late")
    val fullLabels = listOf("Night", "Early morning", "Morning", "Midday", "Evening", "Late night")
    val safeCounts = List(6) { counts.getOrElse(it) { 0 }.coerceAtLeast(0) }
    val maximum = safeCounts.maxOrNull()!!.coerceAtLeast(1)
    Column(modifier.fillMaxWidth().testTag("stats_activity"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val subtitle = "Most active: ${peak?.takeIf { it in 0..5 && safeCounts[it] > 0 }?.let { fullLabels[it] } ?: "—"}"
            if (maxWidth < 500.dp || LocalDensity.current.fontScale > 1.3f) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("When You Listen", color = statsInkColor(neo.isDark), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = StatsMuted, fontSize = 13.sp)
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("When You Listen", color = statsInkColor(neo.isDark), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = StatsMuted, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 132.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            safeCounts.forEachIndexed { index, count ->
                val fraction = count.toFloat() / maximum
                val active = index == peak && count > 0
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(count.toString(), fontSize = 11.sp, color = StatsMuted)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(24.dp).height((72f * fraction).coerceAtLeast(5f).dp).clip(RoundedCornerShape(8.dp))
                        .background(if (active) neo.activeAccent else statsTrackColor(neo.isDark))
                        .semantics { contentDescription = "${fullLabels[index]}: $count plays"; selected = active }
                        .testTag("stats_activity_bar_$index"))
                    Spacer(Modifier.height(8.dp))
                    Text(labels[index], fontSize = 11.sp, maxLines = 1, color = if (active) neo.activeAccent else StatsMuted)
                }
            }
        }
    }
}

@Composable internal fun StatsAlbumsShelf(albums: List<StatsAlbumSummary>, expanded: Boolean, onExpand: () -> Unit,
    canPlay: (StatsAlbumSummary) -> Boolean, onPlay: (StatsAlbumSummary) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("stats_albums"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.clickable(onClickLabel = if (expanded) "Show fewer top albums" else "Show all top albums", onClick = onExpand)
            .padding(vertical = 4.dp).testTag("stats_albums_expand"), verticalAlignment = Alignment.CenterVertically) {
            Text("Top Albums", color = statsInkColor(LocalNeoTheme.current.isDark), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = StatsMuted, modifier = Modifier.size(20.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums.take(if (expanded) 100 else 6), key = { "${it.title.length}:${it.title}${it.artist}" }) { album ->
                Column(Modifier.width(144.dp).clickable(enabled = canPlay(album), onClickLabel = "Play ${album.title}", onClick = { onPlay(album) })) {
                    NeoAlbumArtwork(album.events.firstOrNull()?.artworkUri, "${album.title}-${album.artist}",
                        Modifier.size(144.dp).testTag("stats_album_cover_${album.events.first().id}"), cornerRadius = 10.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(album.title, color = statsInkColor(LocalNeoTheme.current.isDark), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${album.artist} · ${album.minutes}m", fontSize = 13.sp, color = StatsMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable internal fun StatsGenresBreakdown(genres: List<StatsGenreSummary>, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    Column(modifier.fillMaxWidth().testTag("stats_genres"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Top Genres", color = statsInkColor(neo.isDark), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        genres.forEach { genre ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val summary = "${genre.plays} ${if (genre.plays == 1) "play" else "plays"} · ${genre.minutes}m"
                    if (maxWidth < 340.dp || LocalDensity.current.fontScale > 1.3f) Column {
                        Text(genre.name, color = statsInkColor(neo.isDark), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(summary, fontSize = 13.sp, color = StatsMuted)
                    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(genre.name, Modifier.weight(1f), color = statsInkColor(neo.isDark), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(12.dp)); Text(summary, fontSize = 13.sp, color = StatsMuted)
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(statsTrackColor(neo.isDark))
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(genre.fraction.coerceIn(0f, 1f), 0f..1f) }
                    .testTag("stats_genre_${genre.name}")) {
                    Box(Modifier.fillMaxWidth(genre.fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(neo.activeAccent))
                }
            }
        }
    }
}

@Composable internal fun StatsPlaybackLogRow(event: ListeningHistoryEntity, currentTrackId: Long?, modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    // Minimum, rather than a clipping fixed height: default is exactly 58dp; large type can grow.
    Box(modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("stats_log_${event.id}")) {
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            NeoAlbumArtwork(event.artworkUri, "${event.albumName}-${event.artistName}", Modifier.size(44.dp).testTag("stats_log_art_${event.id}"), cornerRadius = 8.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(event.trackTitle, color = if (event.trackId == currentTrackId) neo.activeAccent else statsInkColor(neo.isDark),
                    fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${event.artistName} · ${event.albumName}", fontSize = 13.sp, lineHeight = 18.sp, color = StatsMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Text(SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(event.playedAt)),
                fontSize = 13.sp, color = StatsMuted, maxLines = 1)
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter).padding(start = 56.dp).testTag("stats_log_divider_${event.id}"),
            thickness = Dp.Hairline, color = if (neo.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f))
    }
}
