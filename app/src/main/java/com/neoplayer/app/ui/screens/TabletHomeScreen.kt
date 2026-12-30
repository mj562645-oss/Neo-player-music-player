package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.songActions
import com.neoplayer.app.ui.theme.*

internal data class TabletFeature(val title: String, val tracks: List<TrackEntity>)

/** Offline, current-library-only shelves: never invent history, favourites or discovery counts. */
internal fun tabletFeatures(tracks: List<TrackEntity>, rotation: List<TrackEntity>, mixes: List<NeoGeneratedMix>): List<TabletFeature> {
    val available = tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }.associateBy { it.id }
    fun accessible(rows: List<TrackEntity>) = rows.mapNotNull { available[it.id] }.distinctBy { it.id }
    val local = available.values.filter { it.contentUri.startsWith("content://") || it.contentUri.startsWith("file://") }
    return listOf(
        TabletFeature("Recommended for You", accessible(mixes.firstOrNull()?.tracks.orEmpty()).ifEmpty { accessible(rotation) }.ifEmpty { local.take(25) }),
        TabletFeature("Weekly Local Discovery", local.sortedByDescending { it.dateAdded }.take(25)),
        TabletFeature("Top Mix", accessible(rotation).ifEmpty { accessible(mixes.getOrNull(1)?.tracks.orEmpty()) }.ifEmpty { local.take(25) })
    )
}

@Composable
internal fun TabletHomeScreen(tracks: List<TrackEntity>, recent: List<TrackEntity>, favourites: List<TrackEntity>,
    rotation: List<TrackEntity>, mixes: List<NeoGeneratedMix>, albums: Int, artists: Int, unread: Int,
    onAlerts: () -> Unit, onProfile: () -> Unit, onPlay: (List<TrackEntity>, Int) -> Unit,
    onImport: () -> Unit, onRecent: () -> Unit, onFavourites: () -> Unit) {
    val features = remember(tracks, rotation, mixes) { tabletFeatures(tracks, rotation, mixes) }
    val available = remember(tracks) { tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }.associateBy { it.id } }
    val recentRows = remember(recent, available) { recent.mapNotNull { available[it.id] }.distinctBy { it.id }.take(10) }
    val favouriteRows = remember(favourites, available) { favourites.mapNotNull { available[it.id] }.distinctBy { it.id }.take(10) }
    val clearance = dockContentClearance(with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = tabletArtworkColumns(maxWidth.value, LocalDensity.current.fontScale)
        @Composable fun heading(title: String, action: () -> Unit) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = action) { Text("See all", color = Color(0xFFFA2D48)) }
            }
        }
        @Composable fun artworkRow(rows: List<TrackEntity>, all: List<TrackEntity>) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { track ->
                    Column(Modifier.weight(1f).songActions(track.id, { all.map { it.id } }, sourceKey = "tablet:home") { onPlay(all, all.indexOf(track).coerceAtLeast(0)) }) {
                        NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}", Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 12.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                repeat(columns - rows.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        LazyColumn(Modifier.fillMaxSize().testTag("tablet_home_feed"),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = clearance),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Home", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text("${tracks.size} songs • $albums albums • $artists artists", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BadgedBox(badge = { if (unread > 0) Badge(containerColor = Color(0xFFFA2D48)) { Text(if (unread > 9) "9+" else "$unread") } }) {
                        IconButton(onClick = onAlerts, modifier = Modifier.liquidGlass(CircleShape)) { Icon(Icons.Filled.Notifications, "Notifications") }
                    }
                    Spacer(Modifier.width(10.dp))
                    IconButton(onClick = onProfile, modifier = Modifier.liquidGlass(CircleShape)) { Icon(Icons.Filled.AccountCircle, "Profile") }
                }
            }
            if (available.isEmpty()) item {
                Text("Your music starts here", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onImport) { Text("Import music") }
            }
            item { Text("Featured for You", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            item {
                // Keep three columns on landscape tablets; stack only when resized or using large type.
                @Composable fun feature(card: TabletFeature, modifier: Modifier) {
                    Box(modifier.heightIn(min = 240.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = card.tracks.isNotEmpty()) { onPlay(card.tracks, 0) }.testTag("tablet_feature_${card.title}")) {
                        AsyncImage(card.tracks.firstOrNull()?.artworkUri, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.85f)))))
                        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                            Text("BY NEO", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.8f))
                            Text(card.title, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            if (card.tracks.isEmpty()) Text("Add local music to begin", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                }
                if (columns >= 3) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { features.forEach { feature(it, Modifier.weight(1f)) } }
                else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { features.forEach { feature(it, Modifier.fillMaxWidth()) } }
            }
            item { heading("Recently Played", onRecent) }
            if (recentRows.isEmpty()) item { Text("Songs you listen to will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(recentRows.chunked(columns)) { artworkRow(it, recentRows) }
            item { heading("Favourites", onFavourites) }
            if (favouriteRows.isEmpty()) item { Text("Favourite a song to keep it close.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(favouriteRows.chunked(columns)) { artworkRow(it, favouriteRows) }
        }
    }
}

internal fun tabletArtworkColumns(widthDp: Float, fontScale: Float): Int =
    ((widthDp - 48f + 16f) / (120f * fontScale.coerceAtLeast(1f) + 16f)).toInt().coerceIn(1, 5)
