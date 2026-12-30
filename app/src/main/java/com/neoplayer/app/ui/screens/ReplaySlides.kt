package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.stats.ReplayRange
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.tabularNumericStyle
import java.text.NumberFormat
import kotlin.math.sin
import kotlin.math.PI

@Composable private fun replayReveal(paused: Boolean, durationMillis: Float = 1400f): Float {
    val reduced = LocalNeoTheme.current.reducedMotion
    var value by remember { mutableFloatStateOf(if (reduced) 1f else 0f) }
    LaunchedEffect(paused, reduced) {
        if (reduced) value = 1f
        else if (!paused) {
            var previous = withFrameNanos { it }
            while (value < 1f) {
                val now = withFrameNanos { it }
                value = (value + (now - previous).coerceIn(0, 100_000_000) / (durationMillis * 1_000_000f)).coerceAtMost(1f)
                previous = now
            }
        }
    }
    return value
}

@Composable internal fun ReplaySlide(page: Int, report: ReplayReport, paused: Boolean) {
    val artist = report.artists.firstOrNull()
    val song = report.songs.firstOrNull()
    val album = report.albums.firstOrNull()
    val reveal = replayReveal(paused, if (page == 0) 1200f else 1400f)
    val phase = replayMotion(paused)
    when (page) {
        0 -> {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                val covers = (report.albums.map { it.artwork } + report.songs.map { it.artwork }).filterNotNull().distinct().take(4)
                val positions = listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)
                repeat(4) { index ->
                    NeoAlbumArtwork(covers.getOrNull(index), "Replay cover $index",
                        Modifier.align(positions[index]).size(if (index % 2 == 0) 104.dp else 88.dp).graphicsLayer {
                            rotationZ = if (index % 2 == 0) -12f else 12f
                            scaleX = 0.8f + 0.2f * reveal; scaleY = scaleX
                            translationY = (1f - reveal) * (if (index < 2) -50f else 50f)
                        }, cornerRadius = 16.dp)
                }
                Text("Say hi to\nyour year\nin music.", Modifier.padding(vertical = 96.dp), textAlign = TextAlign.Center,
                    fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
            }
            Text("${report.period.label} · A soundtrack only you could make.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        1 -> {
            Spacer(Modifier.height(36.dp))
            Text("TOTAL MINUTES", fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
            Text(NumberFormat.getIntegerInstance().format((report.minutes * reveal).toLong()),
                Modifier.graphicsLayer { val bounce = if (reveal > 0.9f) sin((reveal - 0.9f) * 10f * PI).toFloat() * 0.025f else 0f; scaleX = 1f + bounce; scaleY = scaleX },
                style = tabularNumericStyle(72f), fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp)
            Text("${report.minutes / 60} hours. ${report.minutes / 1440} days.\nEvery minute, unmistakably you.", textAlign = TextAlign.Center, style = tabularNumericStyle(18f))
            Spacer(Modifier.height(16.dp))
            Text("${report.plays} qualifying plays", style = tabularNumericStyle(15f, ReplayCoral))
        }
        2 -> {
            Text("YOUR #1 SONG", letterSpacing = 1.6.sp, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                NeoAlbumArtwork(song?.artwork, song?.title ?: "Top song", Modifier.size(240.dp).graphicsLayer { scaleX = 0.92f + reveal * 0.08f; scaleY = scaleX }, cornerRadius = 20.dp)
                Text("1", Modifier.align(Alignment.CenterEnd).graphicsLayer { translationX = (1f - reveal) * 90f },
                    style = tabularNumericStyle(180f, MaterialTheme.colorScheme.onSurface), fontWeight = FontWeight.ExtraBold, letterSpacing = (-6).sp)
            }
            Text(song?.title ?: "—", fontSize = 32.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(song?.subtitle ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${song?.plays ?: 0} plays", style = tabularNumericStyle(20f, ReplayCoral))
        }
        3 -> {
            Text("You stayed loyal\nto this artist.", fontSize = 34.sp, lineHeight = 37.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().height(220.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { index ->
                    Box(Modifier.weight(1f).height(if (index == 1) 210.dp else 170.dp).clip(if (index == 1) CircleShape else RoundedCornerShape(60.dp))
                        .graphicsLayer { alpha = ((reveal * 3f) - index * 0.4f).coerceIn(0f, 1f); translationY = (1f - reveal) * (index + 1) * 24f }) {
                        AsyncImage(artist?.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = when (index) { 0 -> Alignment.CenterStart; 2 -> Alignment.CenterEnd; else -> Alignment.Center })
                    }
                }
            }
            Text(artist?.title ?: "—", fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("${artist?.minutes ?: 0} minutes • ${artist?.plays ?: 0} plays", style = tabularNumericStyle(16f))
            val share = if (report.millis > 0) ((artist?.millis ?: 0) * 100 / report.millis).toInt() else 0
            ReplayGroup { Text("$share% of your listening time", style = tabularNumericStyle(22f), fontWeight = FontWeight.Bold)
                Text("Your personal artist loyalty — not a global listener percentile.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        4 -> {
            Box(Modifier.fillMaxWidth().height(350.dp), contentAlignment = Alignment.Center) {
                AsyncImage(album?.artwork, null, Modifier.matchParentSize().blur(48.dp).graphicsLayer { alpha = 0.18f }, contentScale = ContentScale.Crop)
                Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                    repeat(4) { index -> Text("${album?.title ?: "YOUR ALBUM"}   ${album?.title ?: "YOUR ALBUM"}",
                        Modifier.graphicsLayer { translationX = (phase - 0.5f) * (if (index % 2 == 0) 160f else -160f); alpha = 0.12f },
                        fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false) }
                }
                NeoAlbumArtwork(album?.artwork, album?.title ?: "Album", Modifier.size(230.dp).graphicsLayer { rotationY = -8f; rotationZ = -4f; cameraDistance = 12 * density }, cornerRadius = 20.dp)
            }
            Text(album?.title ?: "—", fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(album?.subtitle ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${album?.plays ?: 0} plays", style = tabularNumericStyle(22f, ReplayCoral))
        }
        else -> ReplaySummary(report)
    }
}

@Composable internal fun ReplaySummary(report: ReplayReport) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(18.dp))) {
            val art = (report.albums.map { it.artwork } + report.songs.map { it.artwork }).filterNotNull().distinct()
            repeat(4) { index -> AsyncImage(art.getOrNull(index % art.size.coerceAtLeast(1)), null,
                Modifier.weight(1f).fillMaxHeight().background(Brush.verticalGradient(listOf(ReplayCoral, Color(0xFF392544)))), contentScale = ContentScale.Crop) }
        }
        Text(if (report.period.range == ReplayRange.ALL_TIME) "ALL\nTIME" else "${report.period.year}", fontSize = 72.sp, lineHeight = 72.sp, letterSpacing = (-3).sp, fontWeight = FontWeight.ExtraBold)
        Text("YOUR YEAR IN MUSIC", fontSize = 11.sp, letterSpacing = 1.5.sp)
        listOf(listOf("TOTAL MINUTES" to NumberFormat.getIntegerInstance().format(report.minutes), "TOP ARTIST" to (report.artists.firstOrNull()?.title ?: "—")),
            listOf("TOP SONG" to (report.songs.firstOrNull()?.title ?: "—"), "TOP ALBUM" to (report.albums.firstOrNull()?.title ?: "—"))).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { (label, value) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(label, fontSize = 10.sp, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = tabularNumericStyle(22f), fontWeight = FontWeight.Bold)
                }
            } }
        }
        Text("NEO PLAYER · MY MUSIC. MY REPLAY.", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    }
}
