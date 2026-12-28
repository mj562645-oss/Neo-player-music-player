package com.neoplayer.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.PlayEventEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.theme.LocalNeoTheme
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

internal const val REPLAY_STORY_PAGES = 9

@Composable
internal fun ReplayExperienceCard(page: Int, report: ReplayReport, analytics: NeoReplayAnalytics?,
    history: List<PlayEventEntity>, active: Boolean, paused: Boolean, preview: (TrackEntity) -> Unit,
    audioLevel: () -> Float, sharingChanged: (Boolean) -> Unit) {
    when (page) {
        0 -> {
            Text(if (report.period.range == ReplayRange.ALL_TIME) "Your All-Time Neo" else "Your Year in Neo",
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            NeoAlbumArtwork(report.albums.firstOrNull()?.artwork ?: report.songs.firstOrNull()?.artwork,
                "Your leading album", Modifier.fillMaxWidth(.8f).aspectRatio(1f), cornerRadius = 28.dp)
            Text(report.period.label)
            analytics?.intro?.let { Text("Your opening track\n${it.title} — ${it.artist}") }
            if (android.os.Build.VERSION.SDK_INT < 33) ReplayGroup {
                Text("${com.neoplayer.app.ui.theme.NeoVisualTier.current(LocalNeoTheme.current.reducedMotion).label} visuals · Full Liquid Glass & spatial effects unlock on Android 13+.", style = MaterialTheme.typography.bodySmall)
            }
        }
        1 -> {
            Text("TOTAL MINUTES", style = MaterialTheme.typography.labelLarge)
            Text("${report.minutes}", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
            Text("${report.plays} qualifying plays · ${report.minutes / 60} hours")
            Text("${analytics?.uniqueTracks ?: report.songs.size} unique songs · ${analytics?.uniqueArtists ?: report.artists.size} artists")
            report.peakHour?.let { Text("Your peak hour · %02d:00".format(it)) }
            // This is a static data chart, not the playback waveform.
            val bins = remember(analytics) { (0..23).map { hour -> analytics?.events.orEmpty().filter {
                Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).hour == hour
            }.sumOf { it.durationPlayedMs }.toFloat() } }
            val ink = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                val peak = bins.maxOrNull()?.coerceAtLeast(1f) ?: 1f
                val path = Path()
                bins.forEachIndexed { index, value ->
                    val x = index / 23f * size.width; val y = size.height * (.9f - value / peak * .8f)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, ink.copy(alpha = .12f), style = androidx.compose.ui.graphics.drawscope.Stroke(12f))
                drawPath(path, ink.copy(alpha = .8f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
        }
        2 -> {
            Text("Your five shades of sound", style = MaterialTheme.typography.headlineMedium)
            report.genres.take(5).forEach { genre ->
                val track = report.songs.flatMap { it.tracks }.firstOrNull { it.genre.equals(genre.name, true) }
                ReplayGroup(Modifier.clickable(enabled = track != null) { track?.let(preview) }) {
                    Text("${genre.name} · ${genre.percent}%", style = MaterialTheme.typography.titleLarge)
                    Text(if (track != null) "Tap to preview · ${track.title}" else "No available local preview", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        3 -> {
            Text("The tracks you lived in", style = MaterialTheme.typography.headlineMedium)
            val songs = report.songs.take(5)
            val deck = rememberPagerState(pageCount = { songs.size })
            LaunchedEffect(active, deck.settledPage) { if (active) songs.getOrNull(deck.settledPage)?.tracks?.firstOrNull()?.let(preview) }
            if (songs.isNotEmpty()) HorizontalPager(deck, contentPadding = PaddingValues(horizontal = 28.dp), pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth().height(360.dp)) { index ->
                val rank = songs[index]
                val offset = if (LocalNeoTheme.current.reducedMotion) 0f else (deck.currentPage - index + deck.currentPageOffsetFraction).coerceIn(-1f, 1f)
                Column(Modifier.graphicsLayer {
                    rotationY = offset * 18f; rotationZ = offset * -4f
                    scaleX = 1f - abs(offset) * .12f; scaleY = scaleX; cameraDistance = 16f * density
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    NeoAlbumArtwork(rank.artwork, rank.title, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 24.dp)
                    Text("${index + 1}. ${rank.title}", style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(rank.subtitle, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Swipe covers to switch your chorus preview.", style = MaterialTheme.typography.bodySmall)
        }
        4 -> {
            Text("Your leading artists", style = MaterialTheme.typography.headlineMedium)
            report.artists.take(5).forEachIndexed { index, rank ->
                ReplayShareableCard("Share ${rank.title}'s artist card", active && !paused, sharingChanged) { capture ->
                ReplayGroup(capture.clickable(enabled = rank.tracks.isNotEmpty()) { rank.tracks.firstOrNull()?.let(preview) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NeoAlbumArtwork(rank.artwork, rank.title, Modifier.size(64.dp), cornerRadius = 16.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("${index + 1}. ${rank.title}", fontWeight = FontWeight.Bold)
                        Text("${rank.plays} plays · ${rank.minutes} minutes")
                    }
                }
            } } }
            ReplayArtistRace(report, analytics, paused)
        }
        5 -> {
            Text(analytics?.soundStatus ?: "Your sound, unfolding", style = MaterialTheme.typography.displaySmall)
            ReplayGroup {
                Text("Listening Age", style = MaterialTheme.typography.titleLarge)
                Text(analytics?.releaseEra?.let { "Your strongest release era: ${it.first}–${it.last}" } ?: "Add release-year metadata to reveal your listening era.")
                Text("A taste estimate—not your actual age.", style = MaterialTheme.typography.bodySmall)
                analytics?.timeMachine?.let { Text("${if (it.minutesDelta >= 0) "+" else ""}${it.minutesDelta} minutes vs. the same period last year") }
            }
        }
        6 -> ReplaySpatialScene(report, analytics?.listeningPlace, active && !paused, audioLevel)
        7 -> {
            Text("Your Time Machine", style = MaterialTheme.typography.headlineMedium)
            val years = remember(history) { history.filter { it.timestamp <= System.currentTimeMillis() && it.durationPlayedMs > 0 }.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).year }.toSortedMap() }
            if (years.size < 2) Text("Keep listening across years to reveal how your taste evolves. No missing history is guessed.")
            years.forEach { (year, rows) -> ReplayGroup {
                val artists = rows.groupBy { it.artist }.entries.sortedWith(compareByDescending<Map.Entry<String, List<PlayEventEntity>>> { it.value.sumOf { row -> row.durationPlayedMs } }.thenBy { it.key })
                val genre = rows.groupBy { it.genre }.maxByOrNull { it.value.sumOf { row -> row.durationPlayedMs } }?.key
                Text("$year", style = MaterialTheme.typography.titleLarge)
                Text("${artists.firstOrNull()?.key ?: "—"} · ${genre ?: "—"}")
                Text("${rows.sumOf { it.durationPlayedMs } / 60_000} minutes")
            } }
        }
        8 -> ReplayShareableCard("Share your Replay", active && !paused, sharingChanged) { capture ->
            ReplaySummaryPoster(report, capture)
        }
    }
}

@Composable private fun ReplayArtistRace(report: ReplayReport, analytics: NeoReplayAnalytics?, paused: Boolean) {
    val artists = report.artists.take(5)
    val race = if (LocalNeoTheme.current.reducedMotion) 12f else replayMotion(paused, 18000f) * 12f
    val ink = MaterialTheme.colorScheme.onSurface
    val values = remember(analytics, artists) { artists.map { artist -> (1..12).map { month ->
        analytics?.events.orEmpty().filter { it.artist == artist.title && Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).monthValue <= month }.sumOf { it.durationPlayedMs }.toFloat()
    } } }
    Text("Artist listening race · Month ${(race.toInt() + 1).coerceAtMost(12)}", style = MaterialTheme.typography.titleSmall)
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val max = values.flatten().maxOrNull()?.coerceAtLeast(1f) ?: 1f
        values.forEachIndexed { artist, months ->
            val path = Path()
            months.forEachIndexed { index, total ->
                val x = index / 11f * size.width; val y = size.height * (1f - total / max * .9f)
                if (index == 0) path.moveTo(x, y) else if (index <= race) path.lineTo(x, y)
            }
            val at = race.coerceIn(0f, 11f)
            val lower = at.toInt(); val upper = (lower + 1).coerceAtMost(11)
            val value = months[lower] + (months[upper] - months[lower]) * (at - lower)
            val end = Offset(at / 11f * size.width, size.height * (1f - value / max * .9f))
            path.lineTo(end.x, end.y)
            drawPath(path, ink.copy(alpha = 1f - artist * .16f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
            drawCircle(ink.copy(alpha = 1f - artist * .16f), 4f, end)
        }
    }
}

@Composable internal fun ReplaySummaryPoster(report: ReplayReport, modifier: Modifier = Modifier) {
    ReplayGroup(modifier) {
        Text("NEO REPLAY · ${report.period.label}", style = MaterialTheme.typography.labelLarge)
        NeoAlbumArtwork(report.albums.firstOrNull()?.artwork ?: report.songs.firstOrNull()?.artwork,
            "Your number one album", Modifier.fillMaxWidth().height(150.dp), cornerRadius = 20.dp)
        Text("${report.minutes} minutes", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TOP ARTISTS", style = MaterialTheme.typography.labelMedium)
                report.artists.take(5).forEachIndexed { index, rank -> Text("${index + 1}. ${rank.title}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TOP SONGS", style = MaterialTheme.typography.labelMedium)
                report.songs.take(5).forEachIndexed { index, rank -> Text("${index + 1}. ${rank.title}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Text("My music. My Replay. · Neo Player", style = MaterialTheme.typography.labelSmall)
    }
}
