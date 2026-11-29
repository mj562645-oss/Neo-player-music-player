package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.tabularNumericStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class StatsRange(val label: String, val days: Int?) {
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30),
    ALL_TIME("All Time", null)
}

@Composable
fun StatsScreen(
    history: List<ListeningHistoryEntity>,
    allTracks: List<TrackEntity>,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit
) {
    val neo = LocalNeoTheme.current
    var range by remember { mutableStateOf(StatsRange.WEEKLY) }

    val filteredHistory = remember(history, range) {
        val days = range.days ?: return@remember history
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        history.filter { it.playedAt >= cutoff }
    }

    val totalMinutes = remember(filteredHistory) {
        (filteredHistory.sumOf { it.durationListenedMs } / 60_000L).toInt()
    }
    val topArtistEntry = remember(filteredHistory) {
        filteredHistory.groupBy { it.artistName }.maxByOrNull { it.value.size }
    }

    // 6 time-of-day buckets: Night 12a-4a, Early 4a-8a, Morn 8a-12p, Midday 12p-4p, Eve 4p-8p, Late 8p-12a
    val bucketLabels = listOf("Night", "Early", "Morn", "Midday", "Eve", "Late")
    val bucketCounts = remember(filteredHistory) {
        val counts = IntArray(6)
        val cal = Calendar.getInstance()
        filteredHistory.forEach { ev ->
            cal.timeInMillis = ev.playedAt
            val h = cal.get(Calendar.HOUR_OF_DAY)
            counts[h / 4]++
        }
        counts.toList()
    }
    val peakBucketIdx = remember(bucketCounts) {
        bucketCounts.indices.maxByOrNull { bucketCounts[it] } ?: 3
    }

    val topSongs = remember(filteredHistory) {
        filteredHistory.groupBy { it.trackId }.entries
            .sortedByDescending { it.value.size }
            .take(5)
    }

    val topAlbums = remember(filteredHistory) {
        filteredHistory.groupBy { it.albumName to it.artistName }.entries
            .sortedByDescending { it.value.size }
            .take(6)
    }

    val topGenres = remember(filteredHistory) {
        val total = filteredHistory.size.coerceAtLeast(1)
        filteredHistory.groupBy { it.genre.ifBlank { "Other" } }.entries
            .sortedByDescending { it.value.size }
            .take(6)
            .map { (genre, list) ->
                val pct = (list.size * 100) / total
                Triple(genre, list.size, pct)
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Column {
                        Text(
                            text = "${range.label.uppercase()} REPORT",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = neo.palette.accent
                        )
                        Text("Listening Stats", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
                TextButton(onClick = onClearHistory) { Text("Clear") }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsRange.entries.forEach { r ->
                    LiquidGlassChip(selected = range == r, onClick = { range = r }) {
                        Text(r.label, fontSize = 12.sp, color = if (range == r) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                    Column {
                        Text("Total Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${totalMinutes / 60}h ${totalMinutes % 60}m", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("${filteredHistory.size} plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LiquidGlassCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                    Column {
                        Text("Peak Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(bucketLabels[peakBucketIdx], style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("${bucketCounts[peakBucketIdx]} plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (topArtistEntry != null) {
            item {
                LiquidGlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(
                            artworkUri = topArtistEntry.value.firstOrNull()?.artworkUri,
                            seed = topArtistEntry.key,
                            modifier = Modifier.size(48.dp),
                            isCircular = true
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("TOP ARTIST", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = neo.palette.accent)
                            Text(topArtistEntry.key, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            val artistMin = (topArtistEntry.value.sumOf { it.durationListenedMs } / 60_000L).toInt()
                            Text("${topArtistEntry.value.size} plays · ${artistMin}m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // When You Listen bar chart
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("When You Listen", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text("Most active: ${bucketLabels[peakBucketIdx]}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val maxVal = (bucketCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        bucketCounts.forEachIndexed { idx, count ->
                            val frac = count.toFloat() / maxVal.toFloat()
                            val isPeak = idx == peakBucketIdx && count > 0
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (count > 0) {
                                    Text(count.toString(), style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurfaceVariant))
                                }
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height((64f * frac).coerceAtLeast(6f).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(if (isPeak) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(bucketLabels[idx], style = MaterialTheme.typography.labelSmall, fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal, color = if (isPeak) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Top 5 Songs
        if (topSongs.isNotEmpty()) {
            item {
                val topTracksResolved = topSongs.mapNotNull { (tid, _) -> allTracks.firstOrNull { it.id == tid } }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Top 5 Songs", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    if (topTracksResolved.isNotEmpty()) {
                        Row(
                            modifier = Modifier.clickable { onPlayTracks(topTracksResolved, 0) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                            Text("Play Top 5", style = MaterialTheme.typography.labelLarge, color = neo.palette.accent)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topSongs.forEachIndexed { idx, entry ->
                        val first = entry.value.first()
                        val mins = (entry.value.sumOf { it.durationListenedMs } / 60_000L).toInt()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("%02d".format(idx + 1), style = tabularNumericStyle(12f, neo.palette.accent), modifier = Modifier.width(28.dp))
                            NeoAlbumArtwork(first.artworkUri, "${first.albumName}-${first.artistName}", Modifier.size(40.dp), cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(first.trackTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(first.artistName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Text("${entry.value.size} plays · ${mins}m", style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }
                }
            }
        }

        // Top Albums
        if (topAlbums.isNotEmpty()) {
            item {
                Text("Top Albums", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(topAlbums) { (pair, events) ->
                        LiquidGlassCard(contentPadding = PaddingValues(10.dp)) {
                            Column(modifier = Modifier.width(120.dp)) {
                                NeoAlbumArtwork(events.firstOrNull()?.artworkUri, "${pair.first}-${pair.second}", Modifier.size(120.dp), cornerRadius = 12.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(pair.first, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pair.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                Text("${events.size} plays", style = MaterialTheme.typography.labelSmall, color = neo.palette.accent)
                            }
                        }
                    }
                }
            }
        }

        // Top Genres rings
        if (topGenres.isNotEmpty()) {
            item {
                Text("Top Genres", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topGenres.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { idx, (genre, count, pct) ->
                                val ringColor = if (idx % 2 == 0) neo.palette.accent else neo.palette.secondary
                                LiquidGlassCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, style = Stroke(8f))
                                                drawArc(ringColor, -90f, 360f * (pct / 100f), false, style = Stroke(8f, cap = StrokeCap.Round))
                                            }
                                            Text("$pct%", style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurface))
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(genre, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("$count plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Recent Playback Log
        if (filteredHistory.isNotEmpty()) {
            item {
                Text("Recent Playback Log", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            items(filteredHistory.take(20), key = { it.id }) { ev ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoAlbumArtwork(ev.artworkUri, "${ev.albumName}-${ev.artistName}", Modifier.size(38.dp), cornerRadius = 8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ev.trackTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${ev.artistName} · ${ev.albumName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Text(fmt.format(Date(ev.playedAt)), style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        }
    }
}
