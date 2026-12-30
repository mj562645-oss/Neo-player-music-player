package com.neoplayer.app.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.ui.theme.*

@Composable
internal fun WideLibraryWorkspace(
    enabled: Boolean, section: WideLibrarySection, title: String, source: LibrarySource,
    onSource: (LibrarySource) -> Unit, onSection: (WideLibrarySection) -> Unit,
    pins: List<WideLibraryCollection>, onOpen: (WideLibraryCollection) -> Unit,
    onSearch: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier,
    sidebar: (@Composable () -> Unit)? = null,
    utilityHeader: (@Composable () -> Unit)? = null,
    showSectionHeader: Boolean = true,
    showCategories: Boolean = true,
    editorialHeader: (@Composable () -> Unit)? = null,
    showCompactSourceMenu: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!enabled) { content(); return }
    val ink = MaterialTheme.colorScheme.autoInk
    val bottom = com.neoplayer.app.ui.theme.dockContentClearance(with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() })
    CompositionLocalProvider(LocalWideLibrary provides true) {
        Row(modifier.fillMaxSize().testTag("wide_library_workspace")) {
            if (sidebar != null) sidebar() else LazyColumn(Modifier.width(240.dp).fillMaxHeight().liquidGlass(RoundedCornerShape(0.dp))
                .background(ink.copy(alpha = 0.05f)).drawBehind {
                    drawLine(ink.copy(alpha = 0.10f), Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
                }.testTag("wide_library_sidebar"), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, bottom + 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onSearch).padding(12.dp).testTag("wide_library_search"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text("Search library")
                }; Spacer(Modifier.height(18.dp)) }
                item { Text("YOUR LIBRARY", style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.5f), modifier = Modifier.padding(8.dp)) }
                items(WideLibrarySection.entries, key = { it.name }) { item ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(if (item == section) LocalNeoTheme.current.activeAccent.copy(alpha = 0.17f) else Color.Transparent)
                        .semantics { selected = item == section }.clickable(role = Role.Tab) { onSection(item) }
                        .padding(12.dp).testTag("wide_library_nav_${item.name}"), verticalAlignment = Alignment.CenterVertically) {
                        Icon(when(item) {
                            WideLibrarySection.HOME -> Icons.Filled.Home
                            WideLibrarySection.TRACKS -> Icons.Filled.MusicNote
                            WideLibrarySection.ALBUMS -> Icons.Filled.Album
                            WideLibrarySection.ARTISTS -> Icons.Filled.People
                            WideLibrarySection.PLAYLISTS -> Icons.Filled.PlaylistPlay
                            WideLibrarySection.FOLDERS -> Icons.Filled.Folder
                        }, null, Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text(item.title)
                    }
                }
                item { Spacer(Modifier.height(18.dp)); Text("PINNED / QUICK ACCESS", style = MaterialTheme.typography.labelSmall,
                    color = ink.copy(alpha = 0.5f), modifier = Modifier.padding(8.dp)) }
                if (pins.isEmpty()) item { Text("Pin a playlist or folder from its card for quick access.", style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.6f), modifier = Modifier.padding(8.dp)) }
                items(pins, key = { it.key }) { pin ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(pin) }
                        .padding(6.dp).testTag("wide_library_pinned_${pin.key}"), verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(pin.artwork, pin.title, Modifier.size(34.dp), cornerRadius = 8.dp)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(pin.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(collectionSourceBadge(pin.tracks), style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.5f))
                        }
                    }
                }
                item { TextButton(onClick = onMore, modifier = Modifier.testTag("wide_library_more")) { Text("More · Settings & tools") } }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                utilityHeader?.invoke()
                if (editorialHeader != null) Row(Modifier.fillMaxWidth()
                    .padding(end = if (showCompactSourceMenu) 16.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { editorialHeader() }
                    if (showCompactSourceMenu) {
                        var sourceMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { sourceMenu = true }, modifier = Modifier.size(38.dp).testTag("wide_library_source_menu")) {
                                Icon(Icons.Filled.MoreHoriz, "Library source filter")
                            }
                            com.neoplayer.app.ui.components.NativeMenu(sourceMenu, { sourceMenu = false }) {
                                LibrarySource.entries.forEach { item -> DropdownMenuItem(text = { Text(item.label) },
                                    modifier = Modifier.semantics { selected = source == item }.testTag("wide_library_source_${item.name}"),
                                    onClick = { sourceMenu = false; onSource(item) }) }
                            }
                        }
                    }
                }
                if (sidebar != null && showCategories) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .testTag("wide_library_categories")) {
                    WideLibrarySection.entries.forEach { item ->
                        TextButton(onClick = { onSection(item) }, modifier = Modifier.semantics { selected = section == item }
                            .testTag("wide_category_${item.name}")) { Text(item.title, color = if (section == item) LocalNeoTheme.current.activeAccent else ink) }
                    }
                }
                if (showCategories && editorialHeader != null) HorizontalDivider(color = ink.copy(alpha = 0.08f), thickness = 1.dp)
                if (showSectionHeader) BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)) {
                    @Composable fun switcher() {
                        Row(Modifier.horizontalScroll(rememberScrollState()).liquidGlass(RoundedCornerShape(50)).testTag("wide_library_source_switcher")) {
                            LibrarySource.entries.forEach { item ->
                                Text(item.label, style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(if (source == item) ink.copy(alpha = 0.12f) else Color.Transparent)
                                        .semantics { selected = source == item }
                                        .clickable(role = Role.Tab) { onSource(item) }.padding(horizontal = 12.dp, vertical = 12.dp)
                                        .testTag("wide_library_source_${item.name}"))
                            }
                        }
                    }
                    if (maxWidth < 640.dp || LocalDensity.current.fontScale > 1.3f) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        switcher()
                    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        switcher()
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().testTag("wide_library_main")) { content() }
            }
        }
    }
}

@Composable
internal fun WideLibraryContent(
    section: WideLibrarySection, tracks: List<TrackEntity>, playlists: List<WideLibraryCollection>,
    mixes: List<NeoGeneratedMix>, currentTrackId: Long?, pins: Set<String>,
    openCollection: String?, onOpen: (WideLibraryCollection) -> Unit, onBack: () -> Unit,
    onPin: (String) -> Unit, onPlay: (List<TrackEntity>, Int) -> Unit,
    onFavourite: (Long, Boolean) -> Unit, onSearch: () -> Unit, onCreatePlaylist: () -> Unit,
    source: LibrarySource,
    onImportPlaylist: () -> Unit = {}, onCurate: () -> Unit = {}, onSyncArtists: () -> Unit = {},
    artistProfiles: List<com.neoplayer.app.data.local.ArtistEntity> = emptyList(), isFetchingPhotos: Boolean = false, libraryNotice: String? = null, isScanning: Boolean = false, onImportFolder: () -> Unit = {}, onCreateSmartPlaylist: () -> Unit = onCreatePlaylist
) {
    var newestAlbums by remember { mutableStateOf(true) }
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val folders = remember(tracks) { libraryFolders(tracks) }
    val generated = remember(tracks, mixes) {
        mixes.mapNotNull { mix ->
            val songs = mix.tracks.mapNotNull { byId[it.id] }
            if (songs.isEmpty()) null else WideLibraryCollection("mix:${mix.id}", mix.title, mix.description, songs)
        }
    }
    val allQuick = remember(tracks, generated) {
        (generated + listOf(
            WideLibraryCollection("quick:favourites", "Your favourites", "Songs you love", tracks.filter { it.isFavourite }),
            WideLibraryCollection("quick:added", "Recently added", "Your latest local files", tracks.filter { it.dateAdded > 0 && trackOrigin(it) == TrackOrigin.LOCAL }.sortedByDescending { it.dateAdded }.take(50)),
            WideLibraryCollection("quick:streams", "Streaming queue", "Known streams from this session", tracks.filter { trackOrigin(it) == TrackOrigin.STREAMING })
        )).distinctBy { it.key }
    }
    val quick = allQuick.filter { it.tracks.isNotEmpty() }.take(4)
    val albums = remember(tracks) { tracks.groupBy { it.album to it.artist }.map { (id, songs) ->
        WideLibraryCollection("album:${id.first}\u0000${id.second}", id.first.ifBlank { "Unknown album" }, id.second, songs)
    } }
    val artists = remember(tracks, artistProfiles) { tracks.groupBy { it.artist }.map { (name, songs) ->
        val profile = artistProfiles.firstOrNull { it.name == name }
        WideLibraryCollection("artist:$name", name, profile?.bio?.takeIf { it.isNotBlank() } ?: "${songs.size} songs · ${songs.map { it.album }.distinct().size} albums", songs, profile?.artworkUri ?: songs.firstOrNull()?.artworkUri) } }
    val recent = remember(tracks) { tracks.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(20) }
    val collection = (folders + allQuick).firstOrNull { it.key == openCollection }
    val rowTracks = when {
        openCollection != null -> collection?.tracks.orEmpty()
        section == WideLibrarySection.TRACKS -> tracks
        else -> null
    }
    val actionTracks = remember(rowTracks) { rowTracks.orEmpty().filter { it.id > 0 } }
    val sourceKey = "wide:${section.name}:${openCollection.orEmpty()}:${source.name}"
    val songHost = LocalSongActions.current
    LaunchedEffect(sourceKey, rowTracks) { songHost.refreshSource(sourceKey, rowTracks.orEmpty().filter { it.id > 0 }.map { it.id }) }
    val bottom = com.neoplayer.app.ui.theme.dockContentClearance(with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() })
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        val columns = wideLibraryColumns(maxWidth.value / maxOf(1f, LocalDensity.current.fontScale))
        val featuredColumns = wideLibraryColumns(maxWidth.value / maxOf(1f, LocalDensity.current.fontScale), true)
        if (rowTracks != null) LazyColumn(Modifier.fillMaxSize().testTag("wide_library_tracks"),
            contentPadding = PaddingValues(bottom = bottom), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (isScanning) item { Text("Updating your library…", modifier = Modifier.padding(vertical = 8.dp)) }
            if (openCollection != null) item { Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to library") }
                Text(collection?.title ?: "Collection unavailable", style = MaterialTheme.typography.titleLarge)
            } }
            item { Text("${rowTracks.size} tracks · ${collectionSourceBadge(rowTracks)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp)) }
            if (rowTracks.isEmpty()) item { EmptySource(onSearch, source) }
            itemsIndexed(rowTracks, key = { _, track -> track.id }) { index, track ->
                if (track.id > 0) TrackListRow(track = track, isActive = track.id == currentTrackId,
                    onClick = { onPlay(rowTracks, index) },
                    onToggleFavourite = { onFavourite(track.id, track.isFavourite) }, onPlayNext = {}, onAddToPlaylist = {},
                    onEditMetadata = {}, onEnrich = {}, onDelete = {}, collectionTracks = actionTracks, sourceKey = sourceKey)
                else WideStreamingTrackRow(track) { onPlay(rowTracks, index) }
            }
        } else LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize().testTag("wide_library_grid"),
            contentPadding = PaddingValues(bottom = bottom), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (isScanning) item(span = { GridItemSpan(maxLineSpan) }) { Text("Updating your library…", modifier = Modifier.padding(vertical = 8.dp)) }
            fun heading(label: String) { item(span = { GridItemSpan(maxLineSpan) }) { Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)) } }
            if (section == WideLibrarySection.HOME) {
                item(span = { GridItemSpan(maxLineSpan) }) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Quick mixes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCurate) { Text("Refresh local mixes") }
                } }
                if (quick.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { EmptySource(onSearch, source) }
                quick.chunked(featuredColumns).forEachIndexed { index, group ->
                    item(key = "mixrow:$index", span = { GridItemSpan(maxLineSpan) }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            group.forEach { item -> Box(Modifier.weight(1f)) { LibraryCollectionCard(item, onOpen, tall = true) } }
                            repeat(featuredColumns - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (recent.isNotEmpty()) {
                    heading("Recently played")
                    items(recent, key = { "recent:${it.id}" }) { track -> LibraryCollectionCard(
                        WideLibraryCollection("recent:${track.id}", track.title, track.artist, listOf(track)),
                        { onPlay(recent, recent.indexOf(track)) }) }
                }
                heading("Albums")
            }
            val cards = when(section) {
                WideLibrarySection.HOME -> albums
                WideLibrarySection.ALBUMS -> if (newestAlbums) albums.sortedByDescending { it.tracks.maxOfOrNull { t -> t.dateAdded } ?: 0 } else albums.sortedBy { it.title.lowercase() }
                WideLibrarySection.ARTISTS -> artists
                WideLibrarySection.PLAYLISTS -> playlists
                WideLibrarySection.FOLDERS -> folders
                else -> emptyList()
            }
            if (section == WideLibrarySection.PLAYLISTS) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Playlists & Made For You", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Made For You · By Neo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    com.neoplayer.app.ui.screens.PlaylistActionsMenu(onCreatePlaylist, onCreateSmartPlaylist, onImportPlaylist, onCurate)
                }
            }
            if (section == WideLibrarySection.FOLDERS) item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = onImportFolder, modifier = Modifier.testTag("wide_import_folder")) { Text("Import audio files") }
            }
            if (section == WideLibrarySection.ARTISTS) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Artists & Discographies", Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = onSyncArtists, enabled = !isFetchingPhotos) {
                        if (isFetchingPhotos) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.dp)
                        Text(if (isFetchingPhotos) "Fetching…" else "Fetch Photos", fontSize = 14.sp, color = LocalNeoTheme.current.activeAccent, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (section == WideLibrarySection.ALBUMS) item(span = { GridItemSpan(maxLineSpan) }) { FeaturedAlbumsShelf(albums, onOpen) }
            if (section == WideLibrarySection.ALBUMS) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("All Albums", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { newestAlbums = !newestAlbums }) { Text(if (newestAlbums) "Date Added ⌄" else "Title ⌄", color = LocalNeoTheme.current.activeAccent) }
                }
            }
            if (cards.isEmpty() && section != WideLibrarySection.HOME) item(span = { GridItemSpan(maxLineSpan) }) { EmptySource(onSearch, source) }
            items(cards, key = { it.key }) { item -> if (section == WideLibrarySection.ARTISTS) EditorialArtistPortrait(item.title, item.artwork, item.subtitle) { onOpen(item) } else LibraryCollectionCard(item, onOpen, pinned = item.key in pins,
                onPin = if (item.key.startsWith("playlist:") || item.key.startsWith("folder:")) ({ onPin(item.key) }) else null) }
            if (section == WideLibrarySection.HOME && playlists.isNotEmpty()) {
                heading("Playlists")
                items(playlists, key = { it.key }) { item -> LibraryCollectionCard(item, onOpen, pinned = item.key in pins, onPin = { onPin(item.key) }) }
            }
        }
    }
}

@Composable private fun EmptySource(onSearch: () -> Unit, source: LibrarySource) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("No ${if (source == LibrarySource.STREAMING) "known streaming entries" else "items"} in this view yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (source != LibrarySource.LOCAL) TextButton(onClick = onSearch) { Text("Search licensed online catalogues") }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LibraryCollectionCard(item: WideLibraryCollection, onOpen: (WideLibraryCollection) -> Unit,
    pinned: Boolean = false, onPin: (() -> Unit)? = null, tall: Boolean = false) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = { onOpen(item) },
        onLongClick = { menu = true }, onLongClickLabel = "Collection actions")
        .testTag("wide_library_card_${item.key}")) {
        if (tall) NeoAttribution()
        Box {
            NeoAlbumArtwork(item.artwork, item.title, Modifier.fillMaxWidth().aspectRatio(if (tall) 0.75f else 1f), cornerRadius = 12.dp)
            com.neoplayer.app.ui.components.NativeMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Open collection") }, onClick = { menu = false; onOpen(item) })
                if (onPin != null) DropdownMenuItem(text = { Text(if (pinned) "Unpin ${item.title}" else "Pin ${item.title}") },
                    modifier = Modifier.testTag("wide_library_pin_${item.key}"), onClick = { menu = false; onPin() })
            }
        }
        MediaCardCaption(item.title, listOf(item.subtitle, "${item.tracks.size} tracks · ${collectionSourceBadge(item.tracks)}")
            .filter { it.isNotBlank() }.joinToString(" · "))
    }
}

@Composable
internal fun WideStreamingTrackRow(track: TrackEntity, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.04f))
                    .clickable(onClick = onClick).padding(12.dp).testTag("wide_stream_row_${track.id}"), verticalAlignment = Alignment.CenterVertically) {
                    NeoAlbumArtwork(track.artworkUri, track.title, Modifier.size(44.dp), cornerRadius = 10.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${track.artist} · ${trackSourceBadge(track)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Filled.PlayArrow, "Play ${track.title}")
                }
}
