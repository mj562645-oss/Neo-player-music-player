package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.ListeningHistoryEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.*

internal fun statsEditorialHeadline(minutes: Int, period: String): String =
    "You listened for ${minutes / 60}h ${minutes % 60}m ${when (period) { "Weekly" -> "this week"; "Monthly" -> "this month"; else -> "in total" }}."

internal fun statsAuraFadeStops(dark: Boolean): Array<Pair<Float, Color>> {
    val canvas = statsCanvasColor(dark)
    return arrayOf(0f to canvas.copy(alpha = 0f), 0.35f to canvas.copy(alpha = 0.15f),
        0.70f to canvas, 1f to canvas)
}

@Composable internal fun StatsTopAura(artwork: String?, artist: String?, modifier: Modifier = Modifier.fillMaxWidth().height(380.dp)) {
    val neo = LocalNeoTheme.current
    val accent = neo.activeAccent
    if (!neo.isDark) {
        androidx.compose.foundation.Canvas(modifier.clipToBounds().testTag("stats_top_aura")) {
            drawRect(Color.White)
            drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.24f), Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.15f, 0f), size.width * 0.90f))
            drawRect(Brush.radialGradient(listOf(Color(0xFF9B68E8).copy(alpha = 0.22f), Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.6f, 10f), size.width * 0.75f))
            drawRect(Brush.radialGradient(listOf(Color(0xFF50D7ED).copy(alpha = 0.20f), Color.Transparent), androidx.compose.ui.geometry.Offset(size.width, size.height * 0.2f), size.width * 0.70f))
            drawRect(Brush.verticalGradient(*statsAuraFadeStops(false)))
        }
        return
    }
    val context = LocalContext.current
    val fallback = remember(neo.activeAccent) { ChameleonSwatches(neo.activeAccent.toArgb(), 0xFF177E66.toInt(), 0xFF0E0E12.toInt(), neo.activeAccent.toArgb()) }
    val colors by produceState(fallback, artwork, artist) {
        value = if (artwork.isNullOrBlank()) fallback else DominantColorExtractor.extractChameleonFromUri(context, artwork, artist.orEmpty())
    }
    CompositionLocalProvider(LocalNeoTheme provides neo.copy(ambientPrimary = Color(colors.primaryArgb), ambientSecondary = Color(colors.secondaryArgb),
        ambientBackdrop = Color(colors.deepBackdropArgb), hasActiveTrackArt = true)) {
        Box(modifier.clipToBounds().testTag("stats_top_aura")) {
            AmbientChromaticCanvas(Modifier.matchParentSize(), artworkUri = artwork, forceNowPlayingArtwork = true,
                gentleArtBlur = false, blurRadiusOverride = 80f, artSaturation = 1.5f)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(*statsAuraFadeStops(true))))
        }
    }
}

@Composable internal fun StatsSectionHeader(title: String, onExpand: () -> Unit) {
    TextButton(onClick = onExpand, contentPadding = PaddingValues(vertical = 8.dp)) { Text("$title ›", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable internal fun RankedStatsCard(rank: Int, title: String, events: List<ListeningHistoryEntity>, playable: Boolean, onPlay: () -> Unit) {
    Box(Modifier.width(165.dp).height(220.dp).liquidGlass(RoundedCornerShape(20.dp))
        .clickable(enabled = playable, onClick = onPlay).testTag("stats_rank_${events.first().trackId}_$rank")) {
        NeoAlbumArtwork(events.first().artworkUri, title, Modifier.matchParentSize(), cornerRadius = 20.dp)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)))))
        Text("$rank", Modifier.padding(12.dp), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${events.sumOf { it.durationListenedMs } / 60_000}m · ${events.size} plays", color = Color(0xFF9898A2), fontSize = 12.sp)
        }
    }
}
