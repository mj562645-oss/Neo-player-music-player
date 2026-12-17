package com.neoplayer.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.tabularNumericStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.neoplayer.app.ui.theme.autoInk

internal enum class StatsRange(val label: String, val days: Int?) {
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30),
    ALL_TIME("All Time", null)
}

private data class GenreStat(
    val genre: String,
    val plays: Int,
    val pct: Int,
    val minutes: Int
)

@Composable
fun StatsScreen(
    history: List<ListeningHistoryEntity>,
    allTracks: List<TrackEntity>,
    currentTrackId: Long? = null,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit
) {
    val neo = LocalNeoTheme.current
    var range by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(StatsRange.WEEKLY) }

    val filteredHistory = remember(history, range) {
        val days = range.days ?: return@remember history
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        history.filter { it.playedAt >= cutoff }
    }

    val insights = remember(filteredHistory) { com.neoplayer.app.ui.stats.ListeningInsights.build(filteredHistory, year = null) }
    val totalMinutes = insights.totalMinutes

    val sessionCount = remember(filteredHistory) {
        if (filteredHistory.isEmpty()) 0
        else {
            val sortedAsc = filteredHistory.sortedBy { it.playedAt }
            var runs = 1
            for (i in 1 until sortedAsc.size) {
                if (sortedAsc[i].playedAt - sortedAsc[i - 1].playedAt > 30 * 60_000L) {
                    runs++
                }
            }
            runs
        }
    }

    val topArtistEntry = remember(filteredHistory) {
        filteredHistory.groupBy { it.artistName }.maxByOrNull { it.value.size }
    }

    val bucketLabels = listOf("Night", "Early", "Morn", "Midday", "Eve", "Late")
    val bucketRanges = listOf("12a-4a", "4a-8a", "8a-12p", "12p-4p", "4p-8p", "8p-12a")
    val bucketCounts = remember(filteredHistory) {
        val counts = IntArray(6)
        val cal = Calendar.getInstance()
        filteredHistory.forEach { ev ->
            cal.timeInMillis = ev.playedAt
            val h = cal.get(Calendar.HOUR_OF_DAY)
            counts[(h / 4).coerceIn(0, 5)]++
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
                val mins = (list.sumOf { it.durationListenedMs } / 60_000L).toInt()
                GenreStat(genre, list.size, pct, mins)
            }
    }

    val ringColors = remember(neo.palette) {
        listOf(
            neo.palette.accent,
            Color(0xFF5E5CE6),
            Color(0xFF32ADE6),
            Color(0xFF30D158),
            Color(0xFFFF9F0A),
            Color(0xFFBF5AF2)
        )
    }

    var showReset by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var periodMenu by remember { mutableStateOf(false) }
    var allArtists by remember { mutableStateOf(false) }
    var allSongs by remember { mutableStateOf(false) }
    val artistRanks = remember(filteredHistory) { filteredHistory.groupBy { it.artistName }.entries.sortedByDescending { it.value.sumOf { row -> row.durationListenedMs } } }
    val trackById = remember(allTracks) { allTracks.filter { it.availability == "AVAILABLE" && !it.isExcluded }.associateBy { it.id } }
    if (showReset) AlertDialog(onDismissRequest = { showReset = false }, title = { Text("Reset listening history?") },
        text = { Text("This clears listening history, play counters and Neo learning. Favourites, playlists and audio files stay unchanged.") },
        confirmButton = { TextButton(onClick = { showReset = false; onClearHistory() }, modifier = Modifier.testTag("stats_confirm_reset")) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } })

    Box(Modifier.fillMaxSize().background(if (neo.isDark) Color(0xFF0E0E12) else MaterialTheme.colorScheme.background)) {
        StatsTopAura(artistRanks.firstOrNull()?.value?.firstOrNull()?.artworkUri, artistRanks.firstOrNull()?.key)
        LazyColumn(Modifier.widthIn(max = 1000.dp).fillMaxSize().align(Alignment.TopCenter).testTag("stats_feed"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = LocalScreenMetrics.current.bottomContentPadding()),
            verticalArrangement = Arrangement.spacedBy(22.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp).liquidGlass(CircleShape).testTag("stats_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                    IconButton(onClick = { showReset = true }, modifier = Modifier.size(40.dp).liquidGlass(CircleShape).testTag("stats_reset_button")) {
                        Icon(Icons.Filled.DeleteOutline, "Reset listening history")
                    }
                }
            }
            item {
                // Wrap the period selector under the title on small phones/large type, never collide.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Listening Stats", fontSize = 34.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.ExtraBold)
                    Box {
                        TextButton(onClick = { periodMenu = true }, modifier = Modifier.liquidGlass(RoundedCornerShape(50)).testTag("stats_period_menu")) {
                            Text("${range.label} ⌄")
                        }
                        DropdownMenu(periodMenu, onDismissRequest = { periodMenu = false }) {
                            StatsRange.entries.forEach { period -> DropdownMenuItem(text = { Text(period.label) }, onClick = { range = period; periodMenu = false }) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        StatsRange.entries.forEach { period ->
                            Text(period.label, color = if (range == period) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (range == period) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.clickable { range = period }.semantics { selected = range == period }
                                    .padding(vertical = 8.dp).testTag("stats_period_${period.name}"))
                        }
                    }
                }
            }
            item {
                val headline = statsEditorialHeadline(totalMinutes, range.label)
                val duration = "${totalMinutes / 60}h ${totalMinutes % 60}m"
                val durationStart = headline.indexOf(duration)
                val headlineInk = MaterialTheme.colorScheme.onSurface
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    append(headline)
                    addStyle(androidx.compose.ui.text.SpanStyle(color = headlineInk,
                        fontWeight = FontWeight.Bold), durationStart, durationStart + duration.length)
                }, fontSize = 26.sp, lineHeight = 32.sp,
                    color = if (neo.isDark) Color(0xFFB0B0BC) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("stats_headline"))
                Spacer(Modifier.height(8.dp))
                Text("${filteredHistory.size} plays · $sessionCount sessions · Peak: ${if (filteredHistory.isEmpty()) "—" else bucketLabels[peakBucketIdx]}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (filteredHistory.isEmpty()) item {
                Text("Start listening to see your top artists and play stats", textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp).testTag("stats_empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                item {
                    StatsSectionHeader("Your Top Artists", { allArtists = !allArtists })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(artistRanks.take(if (allArtists) 100 else 5), key = { it.key }) { entry ->
                            val songs = entry.value.mapNotNull { trackById[it.trackId] }.distinctBy { it.id }
                            RankedStatsCard(artistRanks.indexOf(entry) + 1, entry.key, entry.value, songs.isNotEmpty()) { if (songs.isNotEmpty()) onPlayTracks(songs, 0) }
                        }
                    }
                }
                item {
                    StatsSectionHeader("Your Top Songs", { allSongs = !allSongs })
                    val ranked = filteredHistory.groupBy { it.trackId }.entries.sortedByDescending { it.value.sumOf { row -> row.durationListenedMs } }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(ranked.take(if (allSongs) 100 else 5), key = { it.key }) { entry ->
                            val song = trackById[entry.key]
                            RankedStatsCard(ranked.indexOf(entry) + 1, entry.value.first().trackTitle, entry.value, song != null) { song?.let { onPlayTracks(listOf(it), 0) } }
                        }
                    }
                }
            }
            // When You Listen Bar Chart
            item {
                Column(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(20.dp), backdropBlur = 30f, backdropSaturation = 1.5f).padding(16.dp).testTag("stats_activity"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (maxWidth < 500.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) Column {
                            Text("When You Listen", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("Most active: ${if (filteredHistory.isEmpty()) "—" else bucketLabels[peakBucketIdx]}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("When You Listen", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("Most active: ${if (filteredHistory.isEmpty()) "—" else bucketLabels[peakBucketIdx]}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    KpiSubCard(modifier = Modifier.fillMaxWidth()) {
                        val maxVal = (bucketCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 132.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            bucketCounts.forEachIndexed { idx, count ->
                                val frac = count.toFloat() / maxVal.toFloat()
                                val isPeak = idx == peakBucketIdx && count > 0
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (count > 0) {
                                        Text(
                                            text = count.toString(),
                                            style = tabularNumericStyle(10.5f, MaterialTheme.colorScheme.onSurfaceVariant)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height((72f * frac).coerceAtLeast(5f).dp)
                                            .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .background(
                                                if (isPeak) neo.palette.accent
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (count > 0) 0.42f else 0.16f)
                                            )
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = bucketLabels[idx],
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isPeak) neo.palette.accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = bucketRanges[idx],
                                        style = tabularNumericStyle(9.5f, MaterialTheme.colorScheme.onSurfaceVariant)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top Albums
            if (topAlbums.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Album, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Top Albums", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(topAlbums) { (pair, events) ->
                            val mins = (events.sumOf { it.durationListenedMs } / 60_000L).toInt()
                            KpiSubCard(modifier = Modifier.width(142.dp)) {
                                NeoAlbumArtwork(
                                    artworkUri = events.firstOrNull()?.artworkUri,
                                    seed = "${pair.first}-${pair.second}",
                                    modifier = Modifier.size(118.dp),
                                    cornerRadius = 12.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pair.first,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pair.second,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "${events.size} plays · ${mins}m",
                                    style = tabularNumericStyle(11f, neo.palette.accent)
                                )
                            }
                        }
                    }
                }
            }

            // Top Genres Multi-Color Rings (3 columns on wide screens, 2 on phones)
            if (topGenres.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoFixHigh, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Top Genres", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.height(10.dp))
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cols = if (maxWidth >= 560.dp) 3 else 2
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            topGenres.chunked(cols).forEachIndexed { rowIdx, group ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    group.forEachIndexed { colIdx, stat ->
                                        val globalIdx = rowIdx * cols + colIdx
                                        val ringColor = ringColors[globalIdx % ringColors.size]
                                        val timeStr = if (stat.minutes >= 60) {
                                            "${stat.minutes / 60}h ${stat.minutes % 60}m"
                                        } else {
                                            "${stat.minutes}m"
                                        }
                                        KpiSubCard(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        drawArc(
                                                            Color.White.copy(alpha = 0.10f),
                                                            0f,
                                                            360f,
                                                            false,
                                                            style = Stroke(width = 7.5f)
                                                        )
                                                        drawArc(
                                                            ringColor,
                                                            -90f,
                                                            360f * (stat.pct / 100f).coerceAtLeast(0.04f),
                                                            false,
                                                            style = Stroke(width = 7.5f, cap = StrokeCap.Round)
                                                        )
                                                    }
                                                    Text(
                                                        text = "${stat.pct}%",
                                                        style = tabularNumericStyle(10.5f, MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.Bold)
                                                    )
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = stat.genre,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${stat.plays} plays",
                                                        style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant)
                                                    )
                                                    Text(
                                                        text = timeStr,
                                                        style = tabularNumericStyle(10.5f, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    repeat(cols - group.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Playback Log
            if (filteredHistory.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recent Playback Log", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "TODAY & RECENT",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                items(filteredHistory.take(25), key = { it.id }) { ev ->
                    val isPlayingTrack = currentTrackId != null && ev.trackId == currentTrackId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isPlayingTrack) neo.palette.accent.copy(alpha = 0.16f)
                                else Color.Transparent
                            )
                            .border(
                                width = if (isPlayingTrack) 1.dp else 0.dp,
                                color = if (isPlayingTrack) neo.palette.accent.copy(alpha = 0.30f) else Color.Transparent,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeoAlbumArtwork(
                            artworkUri = ev.artworkUri,
                            seed = "${ev.albumName}-${ev.artistName}",
                            modifier = Modifier.size(40.dp),
                            cornerRadius = 9.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.trackTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ev.artistName} · ${ev.albumName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = fmt.format(Date(ev.playedAt)),
                            style = tabularNumericStyle(
                                11.5f,
                                if (isPlayingTrack) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Stored privately on this device · retains up to 5,000 playback events.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KpiSubCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .liquidGlass(RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        content()
    }
}
