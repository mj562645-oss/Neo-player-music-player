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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AlbumEntity
import com.example.data.local.ArtistEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.liquidGlass
import com.example.ui.viewmodel.SortField

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    FAVOURITES("Favourites"),
    RECENT("Recently Added")
}

@Composable
fun LibraryScreen(
    initialTab: LibraryTab,
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    favourites: List<TrackEntity>,
    currentTrackId: Long?,
    isScanning: Boolean,
    onSelectTab: (LibraryTab) -> Unit,
    onScanDevice: () -> Unit,
    onPickSafFiles: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onToggleFavourite: (Long, Boolean) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (List<Long>) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onEnrichTrack: (TrackEntity) -> Unit,
    onEnrichBatch: (List<TrackEntity>) -> Unit,
    onDeleteTracks: (List<Long>) -> Unit,
    onOpenAlbum: (AlbumEntity) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onCreatePlaylist: () -> Unit
) {
    val neo = LocalNeoTheme.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("All Genres") }
    var sortField by remember { mutableStateOf(SortField.DATE_ADDED) }
    var sortDescending by remember { mutableStateOf(true) }
    var isGridView by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showGenreMenu by remember { mutableStateOf(false) }

    val genres = remember(tracks) {
        listOf("All Genres") + tracks.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredSongs = remember(tracks, favourites, activeTab, filterQuery, selectedGenre, sortField, sortDescending) {
        val base = when (activeTab) {
            LibraryTab.FAVOURITES -> favourites
            LibraryTab.RECENT -> tracks.sortedByDescending { it.dateAdded }
            else -> tracks
        }
        val filtered = base.filter { t ->
            val matchText = filterQuery.isBlank() ||
                t.title.contains(filterQuery, true) ||
                t.artist.contains(filterQuery, true) ||
                t.album.contains(filterQuery, true)
            val matchGenre = selectedGenre == "All Genres" || t.genre.equals(selectedGenre, true)
            matchText && matchGenre
        }
        val comparator: Comparator<TrackEntity> = when (sortField) {
            SortField.DATE_ADDED -> compareBy { it.dateAdded }
            SortField.TITLE -> compareBy { it.title.lowercase() }
            SortField.ARTIST -> compareBy { it.artist.lowercase() }
            SortField.ALBUM -> compareBy { it.album.lowercase() }
            SortField.DURATION -> compareBy { it.durationMs }
            SortField.PLAY_COUNT -> compareBy { it.playCount }
        }
        if (sortDescending) filtered.sortedWith(comparator.reversed()) else filtered.sortedWith(comparator)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${tracks.size} songs · ${albums.size} albums · ${artists.size} artists",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    LiquidGlassButton(
                        isPrimary = true,
                        onClick = onScanDevice,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("library_scan_button")
                    ) {
                        Icon(Icons.Filled.Radar, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (isScanning) "Scanning..." else "Scan Device", color = Color.White, fontSize = 12.sp)
                    }
                }
                item {
                    LiquidGlassButton(
                        onClick = onPickSafFiles,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("library_pick_saf_button")
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Pick Editable Music", fontSize = 12.sp)
                    }
                }
                item {
                    LiquidGlassButton(
                        onClick = {
                            isSelectionMode = !isSelectionMode
                            if (!isSelectionMode) selectedIds = emptySet()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelectionMode) Icons.Filled.Close else Icons.Filled.CheckBox,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(if (isSelectionMode) "Cancel (${selectedIds.size})" else "Select", fontSize = 12.sp)
                    }
                }
            }

            // Sub-tabs
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryTab.entries) { tab ->
                    val active = tab == activeTab
                    LiquidGlassChip(
                        selected = active,
                        onClick = {
                            activeTab = tab
                            onSelectTab(tab)
                        }
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Filter + Genre + Sort + Grid toggle
            if (activeTab == LibraryTab.SONGS || activeTab == LibraryTab.FAVOURITES || activeTab == LibraryTab.RECENT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filter songs...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        LiquidGlassButton(
                            onClick = { showGenreMenu = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Text(selectedGenre, fontSize = 12.sp, maxLines = 1)
                        }
                        DropdownMenu(expanded = showGenreMenu, onDismissRequest = { showGenreMenu = false }) {
                            genres.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g) },
                                    onClick = { selectedGenre = g; showGenreMenu = false }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        LiquidGlassButton(
                            onClick = { showSortMenu = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Sort: ${sortField.label}", fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            SortField.entries.forEach { sf ->
                                DropdownMenuItem(
                                    text = { Text(sf.label) },
                                    onClick = { sortField = sf; showSortMenu = false }
                                )
                            }
                        }
                    }

                    LiquidGlassButton(
                        onClick = { sortDescending = !sortDescending },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (sortDescending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (sortDescending) "Desc" else "Asc", fontSize = 12.sp)
                    }

                    Spacer(Modifier.weight(1f))

                    LiquidGlassButton(
                        onClick = { isGridView = !isGridView },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = "Toggle List or Grid",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Multi-select batch action bar
            if (isSelectionMode && selectedIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(14.dp), highlightBorder = true)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge)
                    Row {
                        IconButton(onClick = { onAddToPlaylist(selectedIds.toList()) }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Playlist")
                        }
                        IconButton(onClick = {
                            val selectedTracks = tracks.filter { it.id in selectedIds }
                            onEnrichBatch(selectedTracks)
                            isSelectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.Filled.AutoFixHigh, "Enrich Selected")
                        }
                        IconButton(onClick = {
                            onDeleteTracks(selectedIds.toList())
                            isSelectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.Filled.DeleteOutline, "Delete Selected", tint = neo.palette.accent)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            LibraryTab.SONGS, LibraryTab.FAVOURITES, LibraryTab.RECENT -> {
                if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(146.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredSongs, key = { it.id }) { track ->
                            LiquidGlassCard(
                                onClick = { onPlayTracks(filteredSongs, filteredSongs.indexOf(track).coerceAtLeast(0)) },
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Column {
                                    NeoAlbumArtwork(
                                        artworkUri = track.artworkUri,
                                        seed = "${track.album}-${track.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 12.dp
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(filteredSongs, key = { _, t -> t.id }) { idx, track ->
                            TrackListRow(
                                track = track,
                                indexNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                isSelectionMode = isSelectionMode,
                                isSelected = track.id in selectedIds,
                                onToggleSelect = {
                                    selectedIds = if (track.id in selectedIds) selectedIds - track.id else selectedIds + track.id
                                },
                                onClick = { onPlayTracks(filteredSongs, idx) },
                                onToggleFavourite = { onToggleFavourite(track.id, track.isFavourite) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToPlaylist = { onAddToPlaylist(listOf(track.id)) },
                                onEditMetadata = { onEditMetadata(track) },
                                onEnrich = { onEnrichTrack(track) },
                                onDelete = { onDeleteTracks(listOf(track.id)) }
                            )
                        }
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(146.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(albums, key = { "${it.title}-${it.artist}" }) { album ->
                        LiquidGlassCard(
                            onClick = { onOpenAlbum(album) },
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Column {
                                NeoAlbumArtwork(
                                    artworkUri = album.artworkUri,
                                    seed = "${album.title}-${album.artist}",
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                    cornerRadius = 12.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(album.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${album.artist} · ${album.trackCount} track(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(120.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(artists, key = { it.name }) { artist ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenArtist(artist) }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = artist.artworkUri,
                                seed = artist.name,
                                modifier = Modifier.size(96.dp),
                                isCircular = true
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(artist.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Text("${artist.trackCount} songs · ${artist.albumCount} albums", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                PlaylistsContent(
                    playlists = playlists,
                    tracks = tracks,
                    favourites = favourites,
                    onCreatePlaylist = onCreatePlaylist,
                    onOpenPlaylist = onOpenPlaylist,
                    onPlaySmartTracks = { list -> onPlayTracks(list, 0) }
                )
            }
        }
    }
}
