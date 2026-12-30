package com.neoplayer.app.ui.screens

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.theme.readableType
import com.neoplayer.app.data.local.AlbumEntity
import com.neoplayer.app.data.local.ArtistEntity
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.DownloadEntry
import com.neoplayer.app.data.media.DownloadManager
import com.neoplayer.app.data.media.OnlineTrack
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.components.TrackListRow
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import com.neoplayer.app.ui.theme.autoInk

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    tracks: List<TrackEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    recentSearches: List<String>,
    initialQuery: String = "",
    currentTrackId: Long?,
    onlineResults: List<OnlineTrack> = emptyList(),
    isSearchingOnline: Boolean = false,
    activeDownloads: Map<String, DownloadEntry> = emptyMap(),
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
    onDeleteTrack: (Long) -> Unit,
    onOpenGenre: (String) -> Unit = {},
    onImportFiles: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onSearchOnline: (String) -> Unit = {},
    onPlayOnlineItem: (OnlineTrack) -> Unit = {},
    onDownloadOnlineItem: (OnlineTrack) -> Unit = {},
    resolvingVideoId: String? = null,
    isResolvingStream: Boolean = false,
    streamingErrors: Map<String, String> = emptyMap(),
    playbackError: String? = null,
    onDismissPlaybackError: () -> Unit = {},
    onRetryPlayback: () -> Unit = {},
    contentWindowInsets: WindowInsets = WindowInsets.safeDrawing
) {
    val neo = LocalNeoTheme.current
    var rawQuery by remember { mutableStateOf(initialQuery) }
    var debouncedQuery by remember { mutableStateOf("") }
    var searchScopeTab by remember { mutableIntStateOf(0) } // 0 = All (Local + Online), 1 = Online catalogues, 2 = Local Only

    // A genre tile elsewhere in the app arrives as a seed query, so it lands in this same field and
    // this same result list rather than in a page of its own.
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && initialQuery != rawQuery) rawQuery = initialQuery
    }

    LaunchedEffect(rawQuery) {
        delay(150L)
        debouncedQuery = rawQuery.trim()
        if (debouncedQuery.length >= 2) {
            delay(320L)
            onSearchOnline(debouncedQuery)
        }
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
    val songHost = com.neoplayer.app.ui.components.LocalSongActions.current
    LaunchedEffect(matchedTracks) { songHost.refreshSource("search", matchedTracks.take(80).map { it.id }) }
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
        modifier = Modifier.fillMaxSize().windowInsetsPadding(contentWindowInsets).imePadding().testTag("search_safe_content"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 940.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp)
        ) {

            // Live streaming / playback status — never let a tap look like nothing happened.
            if (isResolvingStream) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .liquidGlass(shape = RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = neo.activeAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Finding a playable audio stream — this can take a few seconds...",
                        style = MaterialTheme.typography.labelMedium,
                        color = neo.activeAccent
                    )
                }
            }

            if (playbackError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .liquidGlass(shape = RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        playbackError,
                        style = MaterialTheme.typography.labelMedium,
                        color = neo.activeAccent,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetryPlayback) {
                        Text("Retry", fontSize = 11.5.sp)
                    }
                    TextButton(onClick = onDismissPlaybackError) {
                        Text("Dismiss", fontSize = 11.5.sp)
                    }
                }
            }
            // Hero search field. The reference makes the field the loudest thing on the page, and
            // that is right: this screen exists to be typed into. Back sits above it as a quiet
            // glass circle rather than competing for the same row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .liquidGlass(shape = CircleShape, borderWidth = 1.15.dp, elevated = true)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Search",
                    style = readableType(26f, FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp)
                    // Tall and heavy: this is the one control on the page that should look pressable
                    // from a metre away. The glass keeps it part of the app rather than a white slab.
                    .heightIn(min = 56.dp)
                    .liquidGlass(shape = RoundedCornerShape(18.dp), highlightBorder = true, elevated = true)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.autoInk,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (rawQuery.isEmpty()) {
                        Text(
                            "What do you want to listen to?",
                            style = readableType(15.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = rawQuery,
                        onValueChange = { rawQuery = it },
                        singleLine = true,
                        textStyle = readableType(15.5f, FontWeight.Medium).copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(neo.activeAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (rawQuery.isNotBlank()) {
                                    onRecordSearch(rawQuery.trim())
                                    onSearchOnline(rawQuery.trim())
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input_field")
                    )
                }
                if (isSearchingOnline) {
                    CircularProgressIndicator(
                        color = neo.activeAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                }
                if (rawQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .liquidGlass(shape = CircleShape, borderWidth = 0.8.dp)
                            .clickable { rawQuery = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Scope capsule: everything | licensed online catalogues | local files only.
            // Only once there is something to scope - before that it is three labels about nothing.
            if (debouncedQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(50), elevated = true)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("All + Online", "Online Catalogue", "Local Files").forEachIndexed { index, label ->
                        val active = searchScopeTab == index
                        LiquidGlassChip(
                            selected = active,
                            insideCapsuleTrack = true,
                            onClick = { searchScopeTab = index }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).testTag("search_results"),
                contentPadding = PaddingValues(bottom = com.neoplayer.app.ui.theme.LocalScreenMetrics.current.bottomContentPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (debouncedQuery.isBlank()) {
                    // Browse first: what you already own is a better starting point than an empty box.
                    // It scrolls with the list rather than sitting in its own scroll container, so
                    // there is one continuous surface to scroll on a small phone.
                    item {
                        SearchBrowseSection(
                            tracks = tracks,
                            albums = albums,
                            artists = artists,
                            playlists = playlists,
                            onOpenGenre = onOpenGenre,
                            onOpenPlaylist = { id -> playlists.firstOrNull { it.id == id }?.let(onOpenPlaylist) },
                            onOpenArtist = { name ->
                                artists.firstOrNull { it.name.equals(name, ignoreCase = true) }
                                    ?.let(onOpenArtist)
                            },
                            onOpenLibrary = onBack,
                            onOpenImport = onImportFiles,
                            onOpenPlayer = onOpenPlayer,
                            onOpenDownloads = onOpenDownloads,
                            onPlayTracks = onPlayTracks
                        )
                    }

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
                    }

                    item {
                        LiquidGlassCard(
                            modifier = Modifier.testTag("search_catalogue_info").glassmorphicPhaser(enabled = true, intensity = 0.55f)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.CloudDownload,
                                        contentDescription = null,
                                        tint = neo.activeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Local Library + Deezer",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    "Search your local files, or discover music on Deezer — no sign-in, no account, no API key. Deezer previews stream in-app; your own files stay the only thing Neo saves to your phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    val showLocal = searchScopeTab == 0 || searchScopeTab == 2
                    val showOnline = searchScopeTab == 0 || searchScopeTab == 1

                    if (showLocal) {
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
                            item { Text("Local Songs (${matchedTracks.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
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
                                            collectionTracks = matchedTracks.take(80),
                                            sourceKey = "search",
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
                    }

                    if (showOnline) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Online Catalogues (${onlineResults.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Tap a Deezer preview to play it · previews stream only, nothing is saved",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LiquidGlassButton(
                                    onClick = {
                                        onRecordSearch(debouncedQuery)
                                        onSearchOnline(debouncedQuery)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text("Refresh", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (isSearchingOnline && onlineResults.isEmpty()) {
                            item {
                                LiquidGlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            color = neo.activeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "Searching licensed catalogues for \"$debouncedQuery\"...",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        } else if (onlineResults.isNotEmpty()) {
                            items(onlineResults, key = { "on-${it.id}" }) { onlineItem ->
                                val downloadKey = DownloadManager.buildRequestKey(
                                    onlineItem.providerId,
                                    onlineItem.cacheKey.substringAfter(':', ""),
                                    onlineItem.title,
                                    onlineItem.artist
                                )
                                val dlState = activeDownloads[downloadKey]
                                val alreadyLocal = tracks.any {
                                    it.title.equals(onlineItem.title, ignoreCase = true) &&
                                        it.artist.equals(onlineItem.artist, ignoreCase = true)
                                }
                                OnlineTrackActionRow(
                                    item = onlineItem,
                                    downloadState = dlState,
                                    alreadyInLocalLibrary = alreadyLocal,
                                    isResolvingStream = isResolvingStream &&
                                        (resolvingVideoId == null || resolvingVideoId == onlineItem.id),
                                    streamError = streamingErrors[onlineItem.id],
                                    onPlay = {
                                        onRecordSearch(debouncedQuery)
                                        onPlayOnlineItem(onlineItem)
                                    },
                                    onDownload = {
                                        onRecordSearch(debouncedQuery)
                                        onDownloadOnlineItem(onlineItem)
                                    }
                                )
                            }
                        }
                    }

                    if (showLocal && !showOnline &&
                        matchedTracks.isEmpty() && matchedAlbums.isEmpty() &&
                        matchedArtists.isEmpty() && matchedPlaylists.isEmpty()
                    ) {
                        item {
                            LiquidGlassCard {
                                Text(
                                    "No local matches found for \"$debouncedQuery\" — switch to 'All + Online' to look it up in the licensed catalogues.",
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
