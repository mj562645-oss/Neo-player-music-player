package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.liquidGlass
import java.util.Calendar

internal enum class StatsRange(val label: String, val days: Int?) {
    WEEKLY("Weekly", 7), MONTHLY("Monthly", 30), ALL_TIME("All Time", null)
}

@Composable
fun StatsScreen(history: List<ListeningHistoryEntity>, allTracks: List<TrackEntity>, currentTrackId: Long? = null,
    onBack: () -> Unit, onClearHistory: () -> Unit, onPlayTracks: (List<TrackEntity>, Int) -> Unit) {
    val neo = LocalNeoTheme.current
    var range by rememberSaveable { mutableStateOf(StatsRange.WEEKLY) }
    val filteredHistory = remember(history, range) {
        val days = range.days ?: return@remember history
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        history.filter { it.playedAt >= cutoff }
    }
    val insights = remember(filteredHistory) { com.neoplayer.app.ui.stats.ListeningInsights.build(filteredHistory, year = null) }
    val totalMinutes = insights.totalMinutes
    val sessionCount = remember(filteredHistory) {
        if (filteredHistory.isEmpty()) 0 else {
            val sorted = filteredHistory.sortedBy { it.playedAt }
            1 + sorted.zipWithNext().count { (a, b) -> b.playedAt - a.playedAt > 30 * 60_000L }
        }
    }
    val bucketLabels = listOf("Night", "Early", "Morn", "Midday", "Eve", "Late")
    val bucketCounts = remember(filteredHistory) {
        val counts = IntArray(6)
        val calendar = Calendar.getInstance()
        filteredHistory.forEach { calendar.timeInMillis = it.playedAt; counts[calendar.get(Calendar.HOUR_OF_DAY) / 4]++ }
        counts.toList()
    }
    val peakBucket = bucketCounts.indices.maxByOrNull { bucketCounts[it] }
    val topAlbums = remember(filteredHistory) { statsAlbumSummaries(filteredHistory) }
    val topGenres = remember(filteredHistory) { statsGenreSummaries(filteredHistory) }
    val recent = remember(filteredHistory) { filteredHistory.sortedByDescending { it.playedAt }.take(25) }
    val artistRanks = remember(filteredHistory) { filteredHistory.groupBy { it.artistName }.entries.sortedByDescending { it.value.sumOf { row -> row.durationListenedMs } } }
    val songRanks = remember(filteredHistory) { filteredHistory.groupBy { it.trackId }.entries.sortedByDescending { it.value.sumOf { row -> row.durationListenedMs } } }
    val trackById = remember(allTracks) { allTracks.filter { it.availability == "AVAILABLE" && !it.isExcluded }.associateBy { it.id } }
    var showReset by rememberSaveable { mutableStateOf(false) }
    var periodMenu by remember { mutableStateOf(false) }
    var allArtists by remember { mutableStateOf(false) }
    var allSongs by remember { mutableStateOf(false) }
    var allAlbums by remember { mutableStateOf(false) }
    if (showReset) AlertDialog(onDismissRequest = { showReset = false }, title = { Text("Reset listening history?") },
        text = { Text("This clears listening history, play counters and Neo learning. Favourites, playlists and audio files stay unchanged.") },
        confirmButton = { TextButton(onClick = { showReset = false; onClearHistory() }, modifier = Modifier.testTag("stats_confirm_reset")) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } })

    Box(Modifier.fillMaxSize().background(statsCanvasColor(neo.isDark)).testTag("stats_canvas")) {
        LazyColumn(Modifier.widthIn(max = 1000.dp).fillMaxSize().align(Alignment.TopCenter).testTag("stats_feed"),
            contentPadding = PaddingValues(bottom = LocalScreenMetrics.current.bottomContentPadding().coerceAtLeast(160.dp))) {
            item(key = "intro") {
                // The aura belongs to the scrolling intro, not a fixed-height background behind
                // every section. Its final third is opaque canvas before ranked/lower content.
                Box(Modifier.fillMaxWidth().testTag("stats_intro")) {
                    StatsTopAura(artistRanks.firstOrNull()?.value?.firstOrNull()?.artworkUri, artistRanks.firstOrNull()?.key, Modifier.matchParentSize())
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            IconButton(onClick = onBack, modifier = Modifier.size(40.dp).liquidGlass(CircleShape).testTag("stats_back_button")) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                            IconButton(onClick = { showReset = true }, modifier = Modifier.size(40.dp).liquidGlass(CircleShape).testTag("stats_reset_button")) { Icon(Icons.Filled.DeleteOutline, "Reset listening history") }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Listening Stats", fontSize = 34.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.ExtraBold)
                            Box {
                                TextButton(onClick = { periodMenu = true }, modifier = Modifier.liquidGlass(RoundedCornerShape(50)).testTag("stats_period_menu")) { Text("${range.label} ⌄") }
                                DropdownMenu(periodMenu, onDismissRequest = { periodMenu = false }) {
                                    StatsRange.entries.forEach { period -> DropdownMenuItem(text = { Text(period.label) }, onClick = { range = period; periodMenu = false }) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                StatsRange.entries.forEach { period ->
                                    Text(period.label, color = if (range == period) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (range == period) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.clickable { range = period }.semantics { selected = range == period }.padding(vertical = 8.dp).testTag("stats_period_${period.name}"))
                                }
                            }
                        }
                        Column {
                            val headline = statsEditorialHeadline(totalMinutes, range.label)
                            val duration = "${totalMinutes / 60}h ${totalMinutes % 60}m"
                            val start = headline.indexOf(duration)
                            val ink = MaterialTheme.colorScheme.onSurface
                            Text(androidx.compose.ui.text.buildAnnotatedString {
                                append(headline)
                                addStyle(androidx.compose.ui.text.SpanStyle(color = ink, fontWeight = FontWeight.Bold), start, start + duration.length)
                            }, fontSize = 26.sp, lineHeight = 32.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("stats_headline"))
                            Spacer(Modifier.height(8.dp))
                            Text("${filteredHistory.size} plays · $sessionCount sessions · Peak: ${if (filteredHistory.isEmpty()) "—" else bucketLabels[peakBucket ?: 0]}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (filteredHistory.isEmpty()) item(key = "empty") {
                Text("Start listening to see your top artists and play stats", textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(36.dp).testTag("stats_empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                item(key = "artists") {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp)) {
                        StatsSectionHeader("Your Top Artists", { allArtists = !allArtists })
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(artistRanks.take(if (allArtists) 100 else 5), key = { it.key }) { entry ->
                                val songs = entry.value.mapNotNull { trackById[it.trackId] }.distinctBy { it.id }
                                RankedStatsCard(artistRanks.indexOf(entry) + 1, entry.key, entry.value, songs.isNotEmpty()) { if (songs.isNotEmpty()) onPlayTracks(songs, 0) }
                            }
                        }
                    }
                }
                item(key = "songs") {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp)) {
                        StatsSectionHeader("Your Top Songs", { allSongs = !allSongs })
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(songRanks.take(if (allSongs) 100 else 5), key = { it.key }) { entry ->
                                val song = trackById[entry.key]
                                RankedStatsCard(songRanks.indexOf(entry) + 1, entry.value.first().trackTitle, entry.value, song != null) { song?.let { onPlayTracks(listOf(it), 0) } }
                            }
                        }
                    }
                }
            }
            item(key = "activity") { StatsActivityChart(bucketCounts, peakBucket, Modifier.padding(horizontal = 20.dp).padding(top = 28.dp)) }
            if (topAlbums.isNotEmpty()) item(key = "albums") {
                StatsAlbumsShelf(topAlbums, allAlbums, { allAlbums = !allAlbums },
                    canPlay = { album -> album.events.any { it.trackId in trackById } },
                    onPlay = { album -> val songs = album.events.mapNotNull { trackById[it.trackId] }.distinctBy { it.id }; if (songs.isNotEmpty()) onPlayTracks(songs, 0) },
                    modifier = Modifier.padding(horizontal = 20.dp).padding(top = 28.dp))
            }
            if (topGenres.isNotEmpty()) item(key = "genres") { StatsGenresBreakdown(topGenres, Modifier.padding(horizontal = 20.dp).padding(top = 28.dp)) }
            if (recent.isNotEmpty()) {
                item(key = "log_heading") {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 28.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Recent Playback Log", color = statsInkColor(neo.isDark), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Today & Recent", fontSize = 13.sp, color = StatsMuted)
                    }
                }
                items(recent, key = { "event_${it.id}" }) { event -> StatsPlaybackLogRow(event, currentTrackId, Modifier.padding(horizontal = 20.dp)) }
            }
            item(key = "privacy") {
                Text("Stored privately on this device · retains up to 5,000 playback events", fontSize = 12.sp, color = StatsMuted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp).testTag("stats_privacy_note"))
            }
        }
    }
}
