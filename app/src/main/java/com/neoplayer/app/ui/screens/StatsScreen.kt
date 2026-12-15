package com.neoplayer.app.ui.screens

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

private enum class StatsRange(val label: String, val days: Int?) {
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
    var range by remember { mutableStateOf(StatsRange.WEEKLY) }

    val filteredHistory = remember(history, range) {
        val days = range.days ?: return@remember history
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        history.filter { it.playedAt >= cutoff }
    }

    val totalMinutes = remember(filteredHistory) {
        (filteredHistory.sumOf { it.durationListenedMs } / 60_000L).toInt()
    }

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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .liquidGlass(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
            contentPadding = PaddingValues(
                start = LocalScreenMetrics.current.gutter,
                end = LocalScreenMetrics.current.gutter,
                top = 18.dp,
                bottom = LocalScreenMetrics.current.bottomContentPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = NeoStudioIcons.Headphones,
                                contentDescription = null,
                                tint = neo.palette.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${range.label.uppercase()} REPORT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                ),
                                color = neo.palette.accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Listening Stats",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onClearHistory) {
                            Text(
                                "Clear",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.5.sp
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .liquidGlass(shape = CircleShape, borderWidth = 1.1.dp, elevated = true)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Stats",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            item {
                Text("New plays use measured listening time. Older history may contain full-track estimates. Reset history also clears play counters and Neo learning; favourites and playlists stay.", style=MaterialTheme.typography.bodySmall, modifier=Modifier.padding(horizontal=8.dp))
            }

            // Segmented Range Switcher Capsule-in-Capsule
            item {
                Row(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(50), borderWidth = 1.15.dp, elevated = true)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatsRange.entries.forEach { r ->
                        val active = range == r
                        LiquidGlassChip(
                            selected = active,
                            insideCapsuleTrack = true,
                            onClick = { range = r }
                        ) {
                            Text(
                                text = r.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Adaptive 4-Card KPI Summary Row (4 columns on tablets, 2x2 on phones)
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val wideKpi = maxWidth >= 580.dp

                    @Composable
                    fun TotalTimeKpi(modifier: Modifier) {
                        KpiSubCard(modifier = modifier) {
                            Text("Total Time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${totalMinutes / 60}h ${totalMinutes % 60}m",
                                style = tabularNumericStyle(21f, MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("${filteredHistory.size} plays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    @Composable
                    fun SessionsKpi(modifier: Modifier) {
                        KpiSubCard(modifier = modifier) {
                            Text("Sessions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = sessionCount.toString(),
                                style = tabularNumericStyle(21f, MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("listening runs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    @Composable
                    fun PeakTimeKpi(modifier: Modifier) {
                        KpiSubCard(modifier = modifier) {
                            Text("Peak Time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = bucketLabels[peakBucketIdx],
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(bucketRanges[peakBucketIdx], style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }

                    @Composable
                    fun TopArtistKpi(modifier: Modifier) {
                        KpiSubCard(modifier = modifier) {
                            if (topArtistEntry != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NeoAlbumArtwork(
                                        artworkUri = topArtistEntry.value.firstOrNull()?.artworkUri,
                                        seed = topArtistEntry.key,
                                        modifier = Modifier.size(46.dp),
                                        isCircular = true
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "TOP ARTIST",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                                            color = neo.palette.accent
                                        )
                                        Text(
                                            text = topArtistEntry.key,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val artistMin = (topArtistEntry.value.sumOf { it.durationListenedMs } / 60_000L).toInt()
                                        Text(
                                            text = "${topArtistEntry.value.size} plays · ${artistMin}m",
                                            style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.onSurfaceVariant)
                                        )
                                    }
                                }
                            } else {
                                Text("TOP ARTIST", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = neo.palette.accent)
                                Spacer(Modifier.height(6.dp))
                                Text("No plays yet", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }

                    if (wideKpi) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TotalTimeKpi(Modifier.weight(0.95f))
                            SessionsKpi(Modifier.weight(0.85f))
                            PeakTimeKpi(Modifier.weight(0.95f))
                            TopArtistKpi(Modifier.weight(1.65f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TotalTimeKpi(Modifier.weight(1f))
                                SessionsKpi(Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PeakTimeKpi(Modifier.weight(0.9f))
                                TopArtistKpi(Modifier.weight(1.4f))
                            }
                        }
                    }
                }
            }

            // When You Listen Bar Chart
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("When You Listen", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "Most active: ${bucketLabels[peakBucketIdx]} (${bucketCounts[peakBucketIdx]} plays)",
                            style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }

                    KpiSubCard(modifier = Modifier.fillMaxWidth()) {
                        val maxVal = (bucketCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            bucketCounts.forEachIndexed { idx, count ->
                                val frac = count.toFloat() / maxVal.toFloat()
                                val isPeak = idx == peakBucketIdx && count > 0
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (count > 0) {
                                        Text(
                                            text = count.toString(),
                                            style = tabularNumericStyle(10.5f, MaterialTheme.colorScheme.onSurfaceVariant)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(30.dp)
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

            // Top 5 Songs
            if (topSongs.isNotEmpty()) {
                item {
                    val topTracksResolved = topSongs.mapNotNull { (tid, _) -> allTracks.firstOrNull { it.id == tid } }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Top 5 Songs", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        if (topTracksResolved.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPlayTracks(topTracksResolved, 0) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Play Top 5", style = MaterialTheme.typography.labelLarge, color = neo.palette.accent)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Column {
                        topSongs.forEachIndexed { idx, entry ->
                            val first = entry.value.first()
                            val mins = (entry.value.sumOf { it.durationListenedMs } / 60_000L).toInt()
                            val matchingTrack = allTracks.firstOrNull { it.id == entry.key }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = matchingTrack != null) {
                                        if (matchingTrack != null) onPlayTracks(listOf(matchingTrack), 0)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "%02d".format(idx + 1),
                                    style = tabularNumericStyle(12f, neo.palette.accent),
                                    modifier = Modifier.width(30.dp)
                                )
                                NeoAlbumArtwork(
                                    artworkUri = first.artworkUri,
                                    seed = "${first.albumName}-${first.artistName}",
                                    modifier = Modifier.size(42.dp),
                                    cornerRadius = 9.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = first.trackTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = first.artistName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${entry.value.size} plays",
                                        style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurface).copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "${mins}m",
                                        style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurfaceVariant)
                                    )
                                }
                            }
                            if (idx < topSongs.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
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
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        content()
    }
}
