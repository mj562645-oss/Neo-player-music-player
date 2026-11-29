package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AlbumEntity
import com.example.data.local.ArtistEntity
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.MixCollageArtwork
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.tabularNumericStyle
import java.util.Calendar

private enum class HomeFilter(val label: String) {
    ALL("All"),
    MUSIC("Music"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

private data class QuickAccessItem(
    val title: String,
    val artworkUri: String?,
    val isHeartTile: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun HomeScreen(
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    favourites: List<TrackEntity>,
    recentTracks: List<TrackEntity>,
    heavyRotation: List<TrackEntity>,
    history: List<ListeningHistoryEntity>,
    isScanning: Boolean,
    onScanDevice: () -> Unit,
    onPickSafFiles: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onOpenAlbum: (AlbumEntity) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onNavigateSongs: () -> Unit,
    onNavigateAlbums: () -> Unit,
    onNavigateArtists: () -> Unit,
    onNavigatePlaylists: () -> Unit,
    onNavigateFavourites: () -> Unit,
    onOpenStats: () -> Unit
) {
    val neo = LocalNeoTheme.current
    var selectedFilter by remember { mutableStateOf(HomeFilter.ALL) }

    val (greeting, timeMixTitle) = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning" to "Morning Mix"
            in 12..16 -> "Good afternoon" to "Afternoon Mix"
            in 17..20 -> "Good evening" to "Evening Mix"
            else -> "Good night" to "Midnight Mix"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HomeFilter.entries) { filter ->
                        val active = filter == selectedFilter
                        LiquidGlassChip(
                            selected = active,
                            onClick = { selectedFilter = filter }
                        ) {
                            Text(
                                text = filter.label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LibraryMusic,
                            contentDescription = null,
                            tint = neo.palette.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Your Neo Studio Library is Empty",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Scan your Android device for MP3, FLAC, M4A, WAV, or OGG music, or import editable audio files directly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LiquidGlassButton(
                                isPrimary = true,
                                onClick = onScanDevice,
                                modifier = Modifier.testTag("empty_scan_button")
                            ) {
                                Icon(Icons.Filled.Radar, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isScanning) "Scanning..." else "Scan Device", color = Color.White)
                            }
                            LiquidGlassButton(
                                onClick = onPickSafFiles,
                                modifier = Modifier.testTag("empty_import_button")
                            ) {
                                Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Audio")
                            }
                        }
                    }
                }
            }
        } else {
            // Quick-Access 2-Column Grid
            item {
                val topArtist = artists.firstOrNull()
                val quickItems = buildList {
                    add(
                        QuickAccessItem(
                            title = "Liked Songs",
                            artworkUri = favourites.firstOrNull()?.artworkUri,
                            isHeartTile = true,
                            onClick = {
                                if (favourites.isNotEmpty()) onPlayTracks(favourites, 0)
                                else onNavigateFavourites()
                            }
                        )
                    )
                    add(
                        QuickAccessItem(
                            title = "On Repeat",
                            artworkUri = heavyRotation.firstOrNull()?.artworkUri ?: tracks.firstOrNull()?.artworkUri,
                            onClick = {
                                val list = heavyRotation.ifEmpty { tracks }
                                onPlayTracks(list, 0)
                            }
                        )
                    )
                    val topGenre = tracks.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key ?: "Music"
                    add(
                        QuickAccessItem(
                            title = "$topGenre Sessions",
                            artworkUri = tracks.firstOrNull { it.genre == topGenre }?.artworkUri,
                            onClick = {
                                val list = tracks.filter { it.genre == topGenre }.ifEmpty { tracks }
                                onPlayTracks(list, 0)
                            }
                        )
                    )
                    if (topArtist != null) {
                        add(
                            QuickAccessItem(
                                title = "${topArtist.name} Essentials",
                                artworkUri = topArtist.artworkUri,
                                onClick = { onOpenArtist(topArtist) }
                            )
                        )
                    }
                    add(
                        QuickAccessItem(
                            title = "Daily Mix 1",
                            artworkUri = tracks.shuffled().firstOrNull()?.artworkUri,
                            onClick = { onPlayTracks(tracks.shuffled().take(25), 0) }
                        )
                    )
                    add(
                        QuickAccessItem(
                            title = timeMixTitle,
                            artworkUri = recentTracks.firstOrNull()?.artworkUri ?: tracks.lastOrNull()?.artworkUri,
                            onClick = {
                                val pool = (recentTracks + tracks).distinctBy { it.id }.take(25)
                                onPlayTracks(pool, 0)
                            }
                        )
                    )
                }.take(6)

                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlass(shape = RoundedCornerShape(14.dp))
                                        .clickable(onClick = item.onClick)
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (item.isHeartTile) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(neo.palette.accent, neo.palette.secondary)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Favorite,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else {
                                        NeoAlbumArtwork(
                                            artworkUri = item.artworkUri,
                                            seed = item.title,
                                            modifier = Modifier.size(44.dp),
                                            cornerRadius = 10.dp
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // Made For You Smart Mixes
            if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS) {
                item {
                    SectionHeader(title = "Made For You", actionLabel = "All Playlists", onAction = onNavigatePlaylists)
                    Spacer(Modifier.height(10.dp))
                    val mixes = listOf(
                        Triple("Daily Mix 1", tracks.take(4), tracks.shuffled().take(20)),
                        Triple(timeMixTitle, (recentTracks + tracks).distinctBy { it.id }.take(4), tracks.take(20)),
                        Triple("Favourites Mix", favourites.ifEmpty { tracks }.take(4), favourites.ifEmpty { tracks }),
                        Triple("Fresh Additions", tracks.sortedByDescending { it.dateAdded }.take(4), tracks.sortedByDescending { it.dateAdded }.take(20))
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(mixes) { (mixName, collageTracks, playList) ->
                            Column(
                                modifier = Modifier
                                    .width(146.dp)
                                    .clickable { onPlayTracks(playList, 0) }
                            ) {
                                MixCollageArtwork(
                                    artworkUris = collageTracks.map { it.artworkUri },
                                    seed = mixName,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f),
                                    cornerRadius = 16.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = mixName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = collageTracks.map { it.artist }.distinct().joinToString(", ").ifBlank { "Curated Mix" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Jump Back In
            if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.MUSIC) {
                val jumpList = recentTracks.ifEmpty { tracks.take(12) }
                item {
                    SectionHeader(title = "Jump Back In", actionLabel = "All Songs", onAction = onNavigateSongs)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(jumpList, key = { it.id }) { track ->
                            Column(
                                modifier = Modifier
                                    .width(134.dp)
                                    .clickable { onPlayTracks(jumpList, jumpList.indexOf(track).coerceAtLeast(0)) }
                            ) {
                                NeoAlbumArtwork(
                                    artworkUri = track.artworkUri,
                                    seed = "${track.album}-${track.artist}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f),
                                    cornerRadius = 16.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Recommended Artists
            if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ARTISTS) && artists.isNotEmpty()) {
                item {
                    SectionHeader(title = "Recommended Artists", actionLabel = "All Artists", onAction = onNavigateArtists)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(artists.take(12), key = { it.name }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(104.dp)
                                    .clickable { onOpenArtist(artist) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NeoAlbumArtwork(
                                    artworkUri = artist.artworkUri,
                                    seed = artist.name,
                                    modifier = Modifier.size(96.dp),
                                    isCircular = true
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Artist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Recommended Albums
            if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ALBUMS) && albums.isNotEmpty()) {
                item {
                    SectionHeader(title = "Recommended Albums", actionLabel = "All Albums", onAction = onNavigateAlbums)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albums.take(12), key = { "${it.title}-${it.artist}" }) { album ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clickable { onOpenAlbum(album) }
                            ) {
                                NeoAlbumArtwork(
                                    artworkUri = album.artworkUri,
                                    seed = "${album.title}-${album.artist}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f),
                                    cornerRadius = 16.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = album.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = album.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Listening Insights Card
            item {
                val totalMin = remember(history) {
                    (history.sumOf { it.durationListenedMs } / 60_000L).toInt()
                }
                val topArtistName = remember(history) {
                    history.groupingBy { it.artistName }.eachCount().maxByOrNull { it.value }?.key ?: "—"
                }
                val topGenreName = remember(history) {
                    history.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key ?: "—"
                }

                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("home_insights_card"),
                    onClick = onOpenStats
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(neo.palette.accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.BarChart, null, tint = neo.palette.accent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Listening Insights",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${history.size} plays · ${totalMin / 60}h ${totalMin % 60}m · Top: $topArtistName ($topGenreName)",
                                style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Listening Stats",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        Row(
            modifier = Modifier.clickable(onClick = onAction),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = actionLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
