package com.neoplayer.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.LocalSongActions
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.*
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

internal val ReplayCoral = Color(0xFFFA2D48)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ReplayScreen(history: List<ListeningHistoryEntity>, allTracks: List<TrackEntity>,
    onBack: () -> Unit, onClearHistory: () -> Unit, onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPauseLibrary: suspend () -> ((Boolean) -> Unit), artistArtwork: Map<String, String?> = emptyMap()) {
    val today = LocalDate.now()
    var range by rememberSaveable { mutableStateOf(ReplayRange.YEAR) }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    var month by rememberSaveable { mutableIntStateOf(today.monthValue) }
    val period = ReplayPeriod(range, year, month)
    val report = remember(history, allTracks, period, artistArtwork) {
        replayReport(history, allTracks, period).let { raw ->
            raw.copy(artists = raw.artists.map { it.copy(artwork = artistArtwork[it.title] ?: it.artwork) })
        }
    }
    var reel by remember { mutableStateOf<ReplayReport?>(null) }
    var reset by remember { mutableStateOf(false) }
    var yearMenu by remember { mutableStateOf(false) }
    val years = remember(history, today.year) { (history.map { java.time.Instant.ofEpochMilli(it.playedAt).atZone(java.time.ZoneId.systemDefault()).year } + today.year).distinct().sortedDescending() }
    val clearance = LocalScreenMetrics.current.bottomContentPadding().coerceAtLeast(120.dp)
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Reset listening history?") },
        text = { Text("Clears history, play counters and Neo learning. Audio, favourites and playlists stay unchanged.") },
        confirmButton = { TextButton(onClick = { reset = false; onClearHistory() }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    BoxWithConstraints(Modifier.fillMaxSize().testTag("replay_dashboard")) {
        ReplayAmbient(report.albums.firstOrNull()?.artwork ?: report.artists.firstOrNull()?.artwork, Modifier.matchParentSize())
        val twoColumns = maxWidth >= 900.dp && LocalDensity.current.fontScale < 1.5f
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = clearance), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            stickyHeader {
                Column(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(0.dp), style = GlassStyle.FROSTED)
                    .padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Text("Replay", Modifier.weight(1f), fontSize = 34.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { reset = true }) { Icon(Icons.Filled.DeleteOutline, "Reset listening history") }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReplayPill("Months", range == ReplayRange.MONTHS) { range = ReplayRange.MONTHS }
                        Box {
                            ReplayPill("$year ⌄", range == ReplayRange.YEAR) { if (range != ReplayRange.YEAR) range = ReplayRange.YEAR else yearMenu = true }
                            DropdownMenu(yearMenu, { yearMenu = false }) { years.forEach { item ->
                                DropdownMenuItem(text = { Text("$item") }, onClick = { year = item; yearMenu = false })
                            } }
                        }
                        ReplayPill("All-Time", range == ReplayRange.ALL_TIME) { range = ReplayRange.ALL_TIME }
                    }
                    if (range == ReplayRange.MONTHS) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..12).forEach { item -> ReplayPill(Month.of(item).getDisplayName(TextStyle.SHORT, Locale.getDefault()), month == item) { month = item } }
                        }
                        TextButton(onClick = { yearMenu = true }) { Text("$year · Change year", color = ReplayCoral) }
                    }
                }
            }
            if (!report.unlocked) item {
                ReplayGroup(Modifier.padding(horizontal = 20.dp)) {
                    Text("Keep Listening to Unlock Your Replay", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("${report.plays} of 10 qualifying plays", style = tabularNumericStyle(15f))
                    LinearProgressIndicator(progress = { (report.plays / 10f).coerceIn(0f, 1f) }, color = ReplayCoral, modifier = Modifier.fillMaxWidth())
                    Text("A qualifying play is at least 30 seconds, or a complete shorter track.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                if (twoColumns) Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        ReplayHero(report) { reel = report }
                        ReplayMetrics(report)
                        ReplayArtists(report, onPlayTracks)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        ReplaySongs(report, onPlayTracks)
                        ReplayAlbums(report, onPlayTracks)
                    }
                } else Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    ReplayHero(report) { reel = report }
                    ReplayMetrics(report)
                    ReplayArtists(report, onPlayTracks)
                    ReplaySongs(report, onPlayTracks)
                    ReplayAlbums(report, onPlayTracks)
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Your listening palette", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    // Chunked wrap keeps every genre reachable at large font sizes, without clipping.
                    report.genres.take(12).chunked(if (twoColumns) 4 else 2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { genre ->
                            Text("${genre.name} · ${genre.percent}%", Modifier.weight(1f).liquidGlass(RoundedCornerShape(50)).padding(12.dp), style = MaterialTheme.typography.bodySmall)
                        } }
                    }
                }
            }
            item {
                ReplayGroup(Modifier.padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Box(Modifier.size(94.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(ReplayCoral, Color(0xFF682757)))), contentAlignment = Alignment.Center) {
                            Text("NEO\nREPLAY\n${if (range == ReplayRange.ALL_TIME) "∞" else year}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Replay ${period.label} — Your Top 100", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text("${report.playlist.size} available songs · Ranked by listening time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onPlayTracks(report.playlist, 0) }, enabled = report.playlist.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = ReplayCoral)) { Icon(Icons.Filled.PlayArrow, null); Text("Play") }
                        OutlinedButton(onClick = { onPlayTracks(report.playlist.shuffled(), 0) }, enabled = report.playlist.isNotEmpty()) { Icon(Icons.Filled.Shuffle, null); Text("Shuffle") }
                    }
                }
            }
            item { Text("Private, on-device Replay · Based on retained history (up to 5,000 events). Legacy listening times may be estimated. Genre shares use listening time, not global popularity.",
                Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    reel?.let { ReplayReel(it, onPauseLibrary, onDismiss = { reel = null }) }
}

@Composable internal fun ReplayPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.clip(RoundedCornerShape(50)).liquidGlass(RoundedCornerShape(50))
        .background(if (selected) ReplayCoral else Color.Transparent).semantics { this.selected = selected }
        .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
}

@Composable internal fun ReplayGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalNeoTheme.current.isDark
    Column(modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(24.dp), style = GlassStyle.FROSTED)
        .background(if (dark) Color(0xFF16161A).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable private fun ReplayHero(report: ReplayReport, onReel: () -> Unit) {
    val reduced = LocalNeoTheme.current.reducedMotion
    val transition = rememberInfiniteTransition(label = "replaySheen")
    val phase = if (reduced) 0.5f else transition.animateFloat(0f, 1f, infiniteRepeatable(tween(10000, easing = LinearEasing), RepeatMode.Reverse), label = "sheen").value
    Box(Modifier.fillMaxWidth().heightIn(min = 270.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF19151F)).testTag("replay_hero")) {
        Row(Modifier.matchParentSize()) { report.albums.take(3).forEach { AsyncImage(it.artwork, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop) } }
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color.Black.copy(alpha = 0.3f + phase * 0.1f), Color.Black.copy(alpha = 0.88f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("YOUR MUSIC. YOUR YEAR.", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
            Text("Your ${report.period.label}\nHighlight Reel", fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.8).sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("${report.minutes} minutes. Uniquely you.", style = tabularNumericStyle(15f, Color.White))
            Button(onClick = onReel, enabled = report.unlocked, colors = ButtonDefaults.buttonColors(containerColor = ReplayCoral), modifier = Modifier.testTag("replay_launch")) { Icon(Icons.Filled.PlayArrow, null); Text("Play Reel") }
        }
    }
}

@Composable private fun ReplayMetrics(report: ReplayReport) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(report.minutes to "MINUTES LISTENED", report.artists.size.toLong() to "ARTISTS PLAYED", report.songs.size.toLong() to "SONGS PLAYED").forEach { (value, label) ->
            Column(Modifier.weight(1f)) {
                Text("$value", style = tabularNumericStyle(32f), fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                Text(label, fontSize = 10.sp, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun ReplayArtists(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    var all by remember(report.period) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReplayHeading("Top Artists", if (all) "Show less" else "See all") { all = !all }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            itemsIndexed(report.artists.take(if (all) 100 else 5)) { index, artist ->
                Column(Modifier.width(110.dp).clickable(enabled = artist.tracks.isNotEmpty()) { play(artist.tracks, 0) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        NeoAlbumArtwork(artist.artwork, artist.title, Modifier.size(110.dp), isCircular = true)
                        Text("${index + 1}", Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(ReplayCoral).padding(horizontal = 9.dp, vertical = 4.dp), color = Color.White, style = tabularNumericStyle(12f))
                    }
                    Spacer(Modifier.height(8.dp)); Text(artist.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text("${artist.minutes} min", style = tabularNumericStyle(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable private fun ReplaySongs(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    var expanded by remember(report.period) { mutableStateOf(false) }
    val host = LocalSongActions.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReplayHeading("Top Songs", if (expanded) "Top 5" else "Top 10") { expanded = !expanded }
        report.songs.take(if (expanded) 10 else 5).forEachIndexed { index, song ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(enabled = song.tracks.isNotEmpty()) { play(song.tracks.take(1), 0) }, verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", Modifier.width(28.dp), style = tabularNumericStyle(22f, ReplayCoral), fontWeight = FontWeight.Bold)
                NeoAlbumArtwork(song.artwork, song.title, Modifier.size(48.dp), cornerRadius = 8.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(song.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${song.plays} plays\n${song.minutes} min", style = tabularNumericStyle(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(enabled = song.tracks.isNotEmpty(), onClick = { song.tracks.firstOrNull()?.let { host.open(it.id, report.playlist.map { row -> row.id }, null, "replay") } }) { Icon(Icons.Filled.MoreHoriz, "Song actions for ${song.title}") }
            }
            if (index < minOf(report.songs.size, if (expanded) 10 else 5) - 1) HorizontalDivider(Modifier.padding(start = 88.dp), thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        }
    }
}

@Composable private fun ReplayAlbums(report: ReplayReport, play: (List<TrackEntity>, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Top Albums", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        report.albums.take(6).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { album -> Column(Modifier.weight(1f).clickable(enabled = album.tracks.isNotEmpty()) { play(album.tracks, 0) }) {
                    NeoAlbumArtwork(album.artwork, album.title, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 14.dp)
                    Spacer(Modifier.height(8.dp)); Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(album.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${album.plays} plays", style = tabularNumericStyle(12f))
                } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable private fun ReplayHeading(title: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = onClick) { Text(action, color = ReplayCoral) }
    }
}

/** Replay alone uses its period's top artwork; other browse routes keep the shared Home seed. */
@Composable internal fun ReplayAmbient(artwork: String?, modifier: Modifier = Modifier) {
    val dark = LocalNeoTheme.current.isDark
    val reduced = LocalNeoTheme.current.reducedMotion
    val transition = rememberInfiniteTransition(label = "replayAmbient")
    val shift = if (reduced) 0f else transition.animateFloat(-24f, 24f,
        infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse), label = "artworkMesh").value
    Box(modifier.background(if (dark) Color(0xFF0A0A0C) else Color(0xFFF8F8FA))) {
        AsyncImage(artwork, null, Modifier.matchParentSize().graphicsLayer {
            scaleX = 1.2f; scaleY = 1.2f; translationX = shift
        }.blur(64.dp), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background((if (dark) Color(0xFF0A0A0C) else Color.White).copy(alpha = if (dark) 0.80f else 0.91f)))
    }
}
