package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Smartphone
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
    val subtitle: String,
    val artworkUri: String?,
    val isHeartTile: Boolean = false,
    val isHighlighted: Boolean = false,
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
    onNavigateRecent: () -> Unit = onNavigateSongs,
    onOpenStats: () -> Unit
) {
    val neo = LocalNeoTheme.current
    var selectedFilter by remember { mutableStateOf(HomeFilter.ALL) }
    val newlyAdded = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(12) }

    val (greeting, timeMixTitle) = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning" to "Morning Mix"
            in 12..16 -> "Good afternoon" to "Afternoon Mix"
            in 17..20 -> "Good evening" to "Evening Mix"
            else -> "Good night" to "Midnight Mix"
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 204.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Capsule-in-Capsule Liquid Glass Filter Bar (matching reference glassmorphism)
            item {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    val inlineHeader = maxWidth >= 600.dp

                    @Composable
                    fun GlassFilterCapsule() {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .liquidGlass(
                                    shape = RoundedCornerShape(50),
                                    borderWidth = 1.15.dp,
                                    elevated = true
                                )
                                .padding(5.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HomeFilter.entries.forEach { filter ->
                                val active = filter == selectedFilter
                                LiquidGlassChip(
                                    selected = active,
                                    insideCapsuleTrack = true,
                                    onClick = { selectedFilter = filter }
                                ) {
                                    Text(
                                        text = filter.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }

                    if (inlineHeader) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            GlassFilterCapsule()
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassFilterCapsule()
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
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
                                text = "Scan your device for MP3, FLAC, M4A, WAV, or OGG tracks, or pick editable audio files directly.",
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
                                    Icon(Icons.Filled.Smartphone, null, tint = Color.White, modifier = Modifier.size(16.dp))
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
                // Unified 2x3 Convex Liquid Glass Bento Tray with Circular Artwork & Specular Rings
                item {
                    val topArtist = artists.firstOrNull()
                    val quickItems = remember(tracks, favourites, heavyRotation, recentTracks, artists, timeMixTitle) {
                        buildList {
                            add(
                                QuickAccessItem(
                                    title = "Liked Songs",
                                    subtitle = if (favourites.isEmpty()) "Favourite tracks" else "${favourites.size} liked songs",
                                    artworkUri = favourites.firstOrNull()?.artworkUri,
                                    isHeartTile = favourites.isEmpty(),
                                    onClick = {
                                        if (favourites.isNotEmpty()) onPlayTracks(favourites, 0)
                                        else onNavigateFavourites()
                                    }
                                )
                            )
                            val repeatTop = heavyRotation.firstOrNull() ?: tracks.firstOrNull()
                            add(
                                QuickAccessItem(
                                    title = repeatTop?.title ?: "On Repeat",
                                    subtitle = repeatTop?.artist ?: "Heavy Rotation",
                                    artworkUri = repeatTop?.artworkUri,
                                    isHighlighted = true,
                                    onClick = {
                                        val list = heavyRotation.ifEmpty { tracks }
                                        onPlayTracks(list, 0)
                                    }
                                )
                            )
                            val topGenre = tracks.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key
                                ?.takeIf { it.isNotBlank() } ?: "Hip-Hop"
                            val genreTrack = tracks.firstOrNull { it.genre == topGenre }
                            add(
                                QuickAccessItem(
                                    title = "$topGenre Mix",
                                    subtitle = genreTrack?.artist ?: "Studio Session",
                                    artworkUri = genreTrack?.artworkUri,
                                    onClick = {
                                        val list = tracks.filter { it.genre == topGenre }.ifEmpty { tracks }
                                        onPlayTracks(list, 0)
                                    }
                                )
                            )
                            if (topArtist != null) {
                                add(
                                    QuickAccessItem(
                                        title = topArtist.name,
                                        subtitle = "${topArtist.trackCount} tracks",
                                        artworkUri = topArtist.artworkUri,
                                        onClick = { onOpenArtist(topArtist) }
                                    )
                                )
                            }
                            val midTrack = tracks.getOrNull(tracks.size / 2) ?: tracks.firstOrNull()
                            add(
                                QuickAccessItem(
                                    title = "Daily Mix 1",
                                    subtitle = midTrack?.artist ?: "Curated Mix",
                                    artworkUri = midTrack?.artworkUri,
                                    onClick = { onPlayTracks(tracks.shuffled().take(25), 0) }
                                )
                            )
                            val recTrack = recentTracks.firstOrNull() ?: tracks.lastOrNull()
                            add(
                                QuickAccessItem(
                                    title = timeMixTitle,
                                    subtitle = recTrack?.artist ?: "For right now",
                                    artworkUri = recTrack?.artworkUri,
                                    onClick = {
                                        val pool = (recentTracks + tracks).distinctBy { it.id }.take(25)
                                        onPlayTracks(pool, 0)
                                    }
                                )
                            )
                        }.take(6)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(28.dp),
                                borderWidth = 1.15.dp,
                                elevated = true
                            )
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        quickItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                pair.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable(onClick = item.onClick)
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val ringColor = if (item.isHighlighted) {
                                            neo.palette.accent
                                        } else {
                                            Color.White.copy(alpha = 0.24f)
                                        }
                                        val ringWidth = if (item.isHighlighted) 1.8.dp else 1.dp

                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .border(ringWidth, ringColor, CircleShape)
                                                .padding(2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (item.isHeartTile) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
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
                                                    modifier = Modifier.fillMaxSize(),
                                                    isCircular = true
                                                )
                                            }
                                        }

                                        Spacer(Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(1.dp))
                                            Text(
                                                text = item.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Jump back in (placed prominently right below the Liquid Glass Bento card, matching reference)
                if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.MUSIC) {
                    val jumpList = recentTracks.ifEmpty { tracks.take(12) }
                    item {
                        SectionHeader(title = "Jump back in", actionLabel = "All Songs", onAction = onNavigateSongs)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(jumpList, key = { it.id }) { track ->
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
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
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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

                // Albums featuring songs you like / Recommended Albums
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ALBUMS) && albums.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Albums featuring songs you like",
                            actionLabel = "All Albums",
                            onAction = onNavigateAlbums
                        )
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(albums.take(14), key = { "${it.title}-${it.artist}" }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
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
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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

                // Made For You Smart Mixes
                if (selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS) {
                    item {
                        SectionHeader(title = "Made For You", actionLabel = "All Playlists", onAction = onNavigatePlaylists)
                        Spacer(Modifier.height(14.dp))
                        val freshSorted = remember(tracks) { tracks.sortedByDescending { it.dateAdded } }
                        val mixes = remember(tracks, recentTracks, favourites, heavyRotation, timeMixTitle, freshSorted) {
                            listOf(
                                Triple("Daily Mix 1", tracks.take(4), tracks.shuffled().take(25)),
                                Triple(timeMixTitle, (recentTracks + tracks).distinctBy { it.id }.take(4), (recentTracks + tracks).distinctBy { it.id }.take(25)),
                                Triple("Favourites Mix", favourites.ifEmpty { tracks }.take(4), favourites.ifEmpty { tracks }),
                                Triple("Fresh Additions", freshSorted.take(4), freshSorted.take(25)),
                                Triple("Heavy Rotation", heavyRotation.ifEmpty { tracks }.take(4), heavyRotation.ifEmpty { tracks })
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(mixes, key = { it.first }) { (mixName, collageTracks, playList) ->
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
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
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        text = mixName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val artistsLine = collageTracks.map { it.artist }.distinct().take(2).joinToString(", ")
                                    Text(
                                        text = if (artistsLine.isNotBlank()) "$artistsLine and more" else "Curated Studio Mix",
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

                // Recommended Artists
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.ARTISTS) && artists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Recommended Artists", actionLabel = "All Artists", onAction = onNavigateArtists)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(artists.take(14), key = { it.name }) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(114.dp)
                                        .clickable { onOpenArtist(artist) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = artist.artworkUri,
                                        seed = artist.name,
                                        modifier = Modifier.size(106.dp),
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

                // Rediscover Deep Cuts & Time Capsule
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.PLAYLISTS) && tracks.size >= 4) {
                    item {
                        val deepCuts = remember(tracks) {
                            tracks.sortedBy { it.playCount }.take(20)
                        }
                        val olderGems = remember(tracks) {
                            tracks.sortedBy { it.dateAdded }.take(20)
                        }
                        SectionHeader(title = "Rediscover", actionLabel = "Playlists", onAction = onNavigatePlaylists)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item(key = "rediscover_mix") {
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
                                        .clickable { onPlayTracks(deepCuts, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = deepCuts.take(4).map { it.artworkUri },
                                        seed = "Rediscover Mix",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 16.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text("Rediscover Mix", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    Text(
                                        text = deepCuts.map { it.artist }.distinct().take(2).joinToString(", ") + " and more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            item(key = "time_capsule") {
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
                                        .clickable { onPlayTracks(olderGems, 0) }
                                ) {
                                    MixCollageArtwork(
                                        artworkUris = olderGems.take(4).map { it.artworkUri },
                                        seed = "Your Time Capsule",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 16.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text("Your Time Capsule", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    Text(
                                        text = olderGems.map { it.artist }.distinct().take(2).joinToString(", ") + " and more",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            items(deepCuts.take(6), key = { "rediscover_${it.id}" }) { gem ->
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
                                        .clickable { onPlayTracks(deepCuts, deepCuts.indexOf(gem).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = gem.artworkUri,
                                        seed = "${gem.album}-${gem.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 16.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(gem.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Rediscover · ${gem.artist}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Recently Added Carousel
                if ((selectedFilter == HomeFilter.ALL || selectedFilter == HomeFilter.MUSIC) && newlyAdded.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Recently Added", actionLabel = "See All", onAction = onNavigateRecent)
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(newlyAdded, key = { "recent_${it.id}" }) { track ->
                                Column(
                                    modifier = Modifier
                                        .width(158.dp)
                                        .clickable { onPlayTracks(newlyAdded, newlyAdded.indexOf(track).coerceAtLeast(0)) }
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = track.artworkUri,
                                        seed = "${track.album}-${track.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 16.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(track.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        shape = RoundedCornerShape(26.dp),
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
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(neo.palette.accent.copy(alpha = 0.18f))
                                    .border(1.dp, neo.palette.accent.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.BarChart, null, tint = neo.palette.accent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Listening Stats & Weekly Report",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${history.size} plays · ${totalMin / 60}h ${totalMin % 60}m · Top: $topArtistName ($topGenreName)",
                                    style = tabularNumericStyle(11.5f, MaterialTheme.colorScheme.onSurfaceVariant),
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
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 4.dp, vertical = 2.dp),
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
