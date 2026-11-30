package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AlbumEntity
import com.example.data.local.ArtistEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.liquidGlass
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    recentSearches: List<String>,
    currentTrackId: Long?,
    onBack: () -> Unit,
    onRecordSearch: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onOpenAlbum: (AlbumEntity) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onToggleFavourite: (Long, Boolean) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (List<Long>) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onEnrichTrack: (TrackEntity) -> Unit,
    onDeleteTrack: (Long) -> Unit
) {
    val neo = LocalNeoTheme.current
    var rawQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }

    LaunchedEffect(rawQuery) {
        delay(150L)
        debouncedQuery = rawQuery.trim()
    }

    val matchedTracks = remember(debouncedQuery, tracks) {
        if (debouncedQuery.isBlank()) emptyList()
        else tracks.filter {
            it.title.contains(debouncedQuery, true) ||
                it.artist.contains(debouncedQuery, true) ||
                it.album.contains(debouncedQuery, true) ||
                it.genre.contains(debouncedQuery, true)
        }
    }
    val matchedAlbums = remember(debouncedQuery, albums) {
        if (debouncedQuery.isBlank()) emptyList()
        else albums.filter { it.title.contains(debouncedQuery, true) || it.artist.contains(debouncedQuery, true) }
    }
    val matchedArtists = remember(debouncedQuery, artists) {
        if (debouncedQuery.isBlank()) emptyList()
        else artists.filter { it.name.contains(debouncedQuery, true) }
    }
    val matchedPlaylists = remember(debouncedQuery, playlists) {
        if (debouncedQuery.isBlank()) emptyList()
        else playlists.filter { it.name.contains(debouncedQuery, true) }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 940.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .liquidGlass(shape = CircleShape, borderWidth = 1.15.dp, elevated = true)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .liquidGlass(shape = RoundedCornerShape(50), highlightBorder = true, elevated = true)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = neo.palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (rawQuery.isEmpty()) {
                            Text(
                                "Search songs, albums, artists, playlists...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = rawQuery,
                            onValueChange = { rawQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(neo.palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input_field")
                        )
                    }
                    if (rawQuery.isNotEmpty()) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { rawQuery = "" }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 186.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (debouncedQuery.isBlank()) {
                    if (recentSearches.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Recent Searches", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                TextButton(onClick = onClearHistory) { Text("Clear") }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.forEach { term ->
                                    LiquidGlassChip(
                                        selected = false,
                                        onClick = { rawQuery = term },
                                        leadingIcon = { Icon(Icons.Filled.History, null, modifier = Modifier.size(14.dp)) }
                                    ) {
                                        Text(term, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            LiquidGlassCard {
                                Text(
                                    "Type to instantly search across your local tracks, albums, artists, and playlists.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    if (matchedArtists.isNotEmpty()) {
                        item { Text("Artists", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
                        items(matchedArtists.take(5), key = { "art-${it.name}" }) { artist ->
                            LiquidGlassCard(onClick = {
                                onRecordSearch(debouncedQuery)
                                onOpenArtist(artist)
                            }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NeoAlbumArtwork(artist.artworkUri, artist.name, Modifier.size(44.dp), isCircular = true)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(artist.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text("${artist.trackCount} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    if (matchedAlbums.isNotEmpty()) {
                        item { Text("Albums", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
                        items(matchedAlbums.take(5), key = { "alb-${it.title}-${it.artist}" }) { album ->
                            LiquidGlassCard(onClick = {
                                onRecordSearch(debouncedQuery)
                                onOpenAlbum(album)
                            }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NeoAlbumArtwork(album.artworkUri, "${album.title}-${album.artist}", Modifier.size(44.dp), cornerRadius = 10.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(album.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    if (matchedPlaylists.isNotEmpty()) {
                        item { Text("Playlists", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
                        items(matchedPlaylists.take(5), key = { "pl-${it.id}" }) { pl ->
                            LiquidGlassCard(onClick = {
                                onRecordSearch(debouncedQuery)
                                onOpenPlaylist(pl)
                            }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NeoAlbumArtwork(pl.artworkUri, pl.name, Modifier.size(44.dp), cornerRadius = 10.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(pl.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text("Playlist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    if (matchedTracks.isNotEmpty()) {
                        item { Text("Songs (${matchedTracks.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(shape = RoundedCornerShape(22.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                matchedTracks.take(80).forEachIndexed { idx, track ->
                                    TrackListRow(
                                        track = track,
                                        indexNumber = idx + 1,
                                        isActive = track.id == currentTrackId,
                                        onClick = {
                                            onRecordSearch(debouncedQuery)
                                            onPlayTracks(matchedTracks, idx)
                                        },
                                        onToggleFavourite = { onToggleFavourite(track.id, track.isFavourite) },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToPlaylist = { onAddToPlaylist(listOf(track.id)) },
                                        onEditMetadata = { onEditMetadata(track) },
                                        onEnrich = { onEnrichTrack(track) },
                                        onDelete = { onDeleteTrack(track.id) }
                                    )
                                }
                            }
                        }
                    }

                    if (matchedTracks.isEmpty() && matchedAlbums.isEmpty() && matchedArtists.isEmpty() && matchedPlaylists.isEmpty()) {
                        item {
                            LiquidGlassCard {
                                Text(
                                    "No matches found for \"$debouncedQuery\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
