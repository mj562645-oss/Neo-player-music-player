package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.stickyHeader
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.example.data.media.NeoGeneratedMix
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.components.NeoStudioIcons
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.glassmorphicPhaser
import com.example.ui.theme.liquidGlass
import com.example.ui.viewmodel.AutoFixBatchState
import com.example.ui.viewmodel.SortField
import com.example.ui.theme.autoInk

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
    madeForYouMixes: List<NeoGeneratedMix> = emptyList(),
    autoFixBatchState: AutoFixBatchState = AutoFixBatchState(),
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
    onAutoFixAllSongs: () -> Unit = {},
    onCancelAutoFixAll: () -> Unit = {},
    onDeleteTracks: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onOpenAlbum: (AlbumEntity) -> Unit,
    onOpenArtist: (ArtistEntity) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onCreatePlaylist: () -> Unit,
    onImportM3uPlaylist: () -> Unit = {},
    onCurateByNeo: () -> Unit = {},
    onSaveNeoMix: (NeoGeneratedMix) -> Unit = {},
    onSyncArtistPortraits: () -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    val activeTab = initialTab
    // Deleting a track is irreversible when the device file goes with it, so it is always confirmed.
    var pendingDeleteIds by remember { mutableStateOf<List<Long>?>(null) }
    val scope = rememberCoroutineScope()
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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxSize()
        ) {
            // Streamlined Adaptive Header + Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val wideHeader = maxWidth >= 580.dp

                    @Composable
                    fun ActionButtonsRow() {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = onScanDevice,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                    modifier = Modifier.testTag("library_scan_button")
                                ) {
                                    Icon(Icons.Filled.Smartphone, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isScanning) "Scanning..." else "Scan Device",
                                        color = MaterialTheme.colorScheme.autoInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            item {
                                LiquidGlassButton(
                                    onClick = {
                                        if (isSelectionMode && selectedIds.isNotEmpty()) {
                                            val targets = tracks.filter { it.id in selectedIds }
                                            onEnrichBatch(targets)
                                            isSelectionMode = false
                                            selectedIds = emptySet()
                                        } else {
                                            onAutoFixAllSongs()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                    modifier = Modifier
                                        .glassmorphicPhaser(enabled = true, intensity = 0.65f)
                                        .testTag("library_autofix_all_button")
                                ) {
                                    if (autoFixBatchState.isRunning) {
                                        CircularProgressIndicator(
                                            color = neo.activeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.AutoFixHigh,
                                            contentDescription = "Auto-Fix All Songs",
                                            tint = neo.activeAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (autoFixBatchState.isRunning) {
                                            "Fixing ${autoFixBatchState.completed}/${autoFixBatchState.total}"
                                        } else {
                                            "Fix All Songs"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            item {
                                LiquidGlassButton(
                                    onClick = onPickSafFiles,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                    modifier = Modifier.testTag("library_pick_saf_button")
                                ) {
                                    Icon(NeoStudioIcons.UploadArrow, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick Editable Music", fontSize = 12.sp)
                                }
                            }
                            item {
                                LiquidGlassButton(
                                    onClick = {
                                        isSelectionMode = !isSelectionMode
                                        if (!isSelectionMode) selectedIds = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelectionMode) Icons.Filled.Close else Icons.Filled.CheckBox,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (isSelectionMode) "Cancel (${selectedIds.size})" else "Select", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (wideHeader) {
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
                                    text = "${tracks.size} songs  ·  ${albums.size} albums  ·  ${artists.size} artists",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ActionButtonsRow()
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            ActionButtonsRow()
                        }
                    }
                }

                // Category Sub-Tabs inside Unified Convex Liquid Glass Capsule
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .liquidGlass(shape = RoundedCornerShape(50), borderWidth = 1.15.dp, elevated = true)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LibraryTab.entries.forEach { tab ->
                        val active = tab == activeTab
                        LiquidGlassChip(
                            selected = active,
                            insideCapsuleTrack = true,
                            onClick = { onSelectTab(tab) }
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                            )
                        }
                    }
                }

                // Sleek Glass Filter + Genre + Sort + List/Grid Toolbar
                if (activeTab == LibraryTab.SONGS || activeTab == LibraryTab.FAVOURITES || activeTab == LibraryTab.RECENT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .liquidGlass(shape = RoundedCornerShape(50), borderWidth = 1.1.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(9.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (filterQuery.isEmpty()) {
                                    Text(
                                        text = "Filter songs...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(neo.palette.accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (filterQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear Filter",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { filterQuery = "" }
                                )
                            }
                        }

                        Box {
                            Row(
                                modifier = Modifier
                                    .liquidGlass(shape = RoundedCornerShape(14.dp))
                                    .clickable { showGenreMenu = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedGenre,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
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
                                Icon(
                                    NeoStudioIcons.SortSwap,
                                    contentDescription = null,
                                    tint = neo.palette.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Sort: ${sortField.label}", fontSize = 12.sp)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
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

                        val orderLabel = when {
                            sortField == SortField.DATE_ADDED && sortDescending -> "Newest"
                            sortField == SortField.DATE_ADDED && !sortDescending -> "Oldest"
                            sortDescending -> "Desc"
                            else -> "Asc"
                        }
                        LiquidGlassButton(
                            onClick = { sortDescending = !sortDescending },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (sortDescending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(orderLabel, fontSize = 12.sp)
                        }

                        // Segmented List | Grid Pill
                        Row(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(50))
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (!isGridView) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                                    )
                                    .clickable { isGridView = false }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.ViewList,
                                    contentDescription = "List View",
                                    tint = if (!isGridView) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (isGridView) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                                    )
                                    .clickable { isGridView = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.GridView,
                                    contentDescription = "Grid View",
                                    tint = if (isGridView) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Quick One-Tap Fix Icon right in the Songs toolbar too!
                        LiquidGlassButton(
                            onClick = {
                                if (isSelectionMode && selectedIds.isNotEmpty()) {
                                    val targets = tracks.filter { it.id in selectedIds }
                                    onEnrichBatch(targets)
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                } else {
                                    onAutoFixAllSongs()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Filled.AutoFixHigh,
                                contentDescription = "Auto-Fix All Songs",
                                tint = neo.activeAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Live Auto-Fix All Songs Progress Banner
                if (autoFixBatchState.isRunning) {
                    val progressFraction = if (autoFixBatchState.total > 0) {
                        (autoFixBatchState.completed.toFloat() / autoFixBatchState.total.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LiquidGlassCard(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassmorphicPhaser(enabled = true, intensity = 0.7f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    CircularProgressIndicator(
                                        color = neo.activeAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Auto-Fixing Library · ${autoFixBatchState.completed} / ${autoFixBatchState.total} (${autoFixBatchState.fixedCount} fixed)",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                        if (autoFixBatchState.currentSongTitle.isNotBlank()) {
                                            Text(
                                                text = autoFixBatchState.currentSongTitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                LiquidGlassButton(
                                    onClick = onCancelAutoFixAll,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Stop", modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                color = neo.activeAccent,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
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
                                pendingDeleteIds = selectedIds.toList()
                            }) {
                                Icon(Icons.Filled.DeleteOutline, "Delete Selected", tint = neo.palette.accent)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when (activeTab) {
                LibraryTab.SONGS, LibraryTab.FAVOURITES, LibraryTab.RECENT -> {
                    if (isGridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(154.dp),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredSongs, key = { it.id }) { track ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(20.dp),
                                    onClick = { onPlayTracks(filteredSongs, filteredSongs.indexOf(track).coerceAtLeast(0)) },
                                    contentPadding = PaddingValues(11.dp)
                                ) {
                                    Column {
                                        NeoAlbumArtwork(
                                            artworkUri = track.artworkUri,
                                            seed = "${track.album}-${track.artist}",
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                            cornerRadius = 14.dp
                                        )
                                        Spacer(Modifier.height(9.dp))
                                        Text(track.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else {
                        // Unified Chameleon Glass Song Table Card (matching Screenshot 8)
                        val songsListState = rememberLazyListState()
                        // letter -> index of its first song, for the fast-scroll rail
                        val letterAnchors = remember(filteredSongs) {
                            buildLetterAnchors(filteredSongs)
                        }
                        // Letter of the first visible row, shown in the list's sticky header.
                        val currentLetter by remember(songsListState) {
                            derivedStateOf {
                                val first = songsListState.firstVisibleItemIndex.coerceAtLeast(0)
                                filteredSongs.getOrNull((first - 1).coerceAtLeast(0))
                                    ?.let { letterOf(it) } ?: ""
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                        ) {
                            LazyColumn(
                                state = songsListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 186.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // A sticky header per letter makes the fast-scroll rail feel precise:
                                // you land exactly on the letter you tapped.
                                stickyHeader(key = "anchor_letter") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                                            .padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = currentLetter.uppercase(),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${filteredSongs.size} songs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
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
                                        onDelete = { pendingDeleteIds = listOf(track.id) }
                                    )
                                }
                            }

                            if (letterAnchors.size >= 4) {
                                AlphabetIndexRail(
                                    anchors = letterAnchors,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 2.dp),
                                    onLetterSelected = { index ->
                                        // Scroll to that letter and keep the rail usable.
                                        // +1: the sticky letter header is item 0 of the list, so keep it
                        // pinned while the chosen letter's rows scroll in.
                                        val target = (index + 1).coerceAtLeast(0)
                                        scope.launch { songsListState.scrollToItem(target) }
                                    }
                                )
                            }
                        }
                    }
                }

                LibraryTab.ALBUMS -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(156.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albums, key = { "${it.title}-${it.artist}" }) { album ->
                            LiquidGlassCard(
                                shape = RoundedCornerShape(20.dp),
                                onClick = { onOpenAlbum(album) },
                                contentPadding = PaddingValues(11.dp)
                            ) {
                                Column {
                                    NeoAlbumArtwork(
                                        artworkUri = album.artworkUri,
                                        seed = "${album.title}-${album.artist}",
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        cornerRadius = 14.dp
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        album.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val countText = if (album.trackCount == 1) "1 track" else "${album.trackCount} tracks"
                                    Text(
                                        "${album.artist} · $countText",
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

                LibraryTab.ARTISTS -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(136.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Artists & Discographies",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                LiquidGlassButton(onClick = onSyncArtistPortraits) {
                                    Icon(Icons.Filled.AutoFixHigh, null, tint = neo.activeAccent, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Download Artist Photos", fontSize = 12.sp)
                                }
                            }
                        }

                        items(artists, key = { it.name }) { artist ->
                            LiquidGlassCard(
                                shape = RoundedCornerShape(20.dp),
                                onClick = { onOpenArtist(artist) },
                                contentPadding = PaddingValues(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = artist.artworkUri,
                                        seed = artist.name,
                                        modifier = Modifier.size(94.dp),
                                        isCircular = true
                                    )
                                    Spacer(Modifier.height(9.dp))
                                    Text(
                                        artist.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = artist.bio.ifBlank { "${artist.trackCount} songs · ${artist.albumCount} albums" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryTab.PLAYLISTS -> {
                    PlaylistsContent(
                        playlists = playlists,
                        tracks = tracks,
                        favourites = favourites,
                        madeForYouMixes = madeForYouMixes,
                        onCreatePlaylist = onCreatePlaylist,
                        onImportM3uPlaylist = onImportM3uPlaylist,
                        onCurateByNeo = onCurateByNeo,
                        onSaveNeoMix = onSaveNeoMix,
                        onOpenPlaylist = onOpenPlaylist,
                        onPlaySmartTracks = { list -> onPlayTracks(list, 0) }
                    )
                }
            }
        }

        // Explicit, irreversible-action confirmation. Two outcomes: library only, or the file too.
        pendingDeleteIds?.let { ids ->
            val titles = tracks.filter { it.id in ids }.map { it.title }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingDeleteIds = null },
                title = {
                    Text(
                        if (ids.size == 1) "Delete this song?" else "Delete ${ids.size} songs?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        buildString {
                            append(titles.take(3).joinToString(", "))
                            if (titles.size > 3) append(" and ${titles.size - 3} more")
                            append("\n\n\"Remove from library\" only forgets the entry. ")
                            append("\"Delete from phone\" erases the audio file itself and cannot be undone.")
                        }
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        onDeleteTracks(ids, true)
                        pendingDeleteIds = null
                        isSelectionMode = false
                        selectedIds = emptySet()
                    }) {
                        Text("Delete from phone", color = neo.palette.accent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row {
                        androidx.compose.material3.TextButton(onClick = {
                            onDeleteTracks(ids, false)
                            pendingDeleteIds = null
                            isSelectionMode = false
                            selectedIds = emptySet()
                        }) {
                            Text("Remove from library")
                        }
                        androidx.compose.material3.TextButton(onClick = { pendingDeleteIds = null }) {
                            Text("Cancel")
                        }
                    }
                }
            )
        }
    }
}

/**
 * Letter -> first-item-position map for an alphabetically sorted song list.
 *
 * Non-letter starts (digits, symbols, emoji) collapse into "#" so the rail never shows a letter
 * that cannot be reached.
 */
/** First letter of a song title, `#` for digits/symbols — the rail's unit of navigation. */
internal fun letterOf(track: TrackEntity): String {
    val sortKey = track.title.trim().firstOrNull()?.uppercaseChar()
    return if (sortKey != null && sortKey in 'A'..'Z') sortKey.toString() else "#"
}

internal fun buildLetterAnchors(tracks: List<TrackEntity>): LinkedHashMap<String, Int> {
    val anchors = LinkedHashMap<String, Int>()
    tracks.forEachIndexed { index, track ->
        anchors.putIfAbsent(letterOf(track), index)
    }
    // Always present the rail in A→Z order with "#" last, regardless of the list's current sort
    // direction — the anchors still point at each letter's first row in the list as sorted.
    val ordered = LinkedHashMap<String, Int>()
    anchors.keys.filter { it != "#" }.sorted().forEach { letter -> ordered[letter] = anchors.getValue(letter) }
    anchors["#"]?.let { ordered["#"] = it }
    return ordered
}

/**
 * Tap-and-drag alphabetical index rail (A–Z, #) drawn over the song list.
 *
 * Dragging moves through letters continuously rather than requiring a precise tap on each one,
 * which is what makes long libraries navigable one-handed.
 */
@Composable
fun AlphabetIndexRail(
    anchors: Map<String, Int>,
    modifier: Modifier = Modifier,
    onLetterSelected: (Int) -> Unit
) {
    val neo = LocalNeoTheme.current
    val letters = anchors.keys.toList()
    var activeLetter by remember { mutableStateOf<String?>(null) }
    var railHeight by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    fun selectAt(y: Float) {
        if (railHeight <= 0 || letters.isEmpty()) return
        val slotHeight = railHeight.toFloat() / letters.size
        val index = (y / slotHeight).toInt().coerceIn(0, letters.size - 1)
        val letter = letters[index]
        if (letter != activeLetter) {
            activeLetter = letter
            anchors[letter]?.let(onLetterSelected)
        }
    }

    Box(
        modifier = modifier
            .width(26.dp)
            .onSizeChanged { railHeight = it.height }
            .pointerInput(letters) {
                detectDragGestures(
                    onDragStart = { offset -> selectAt(offset.y) },
                    onDrag = { change, _ ->
                        change.consume()
                        selectAt(change.position.y)
                    },
                    onDragEnd = { activeLetter = null },
                    onDragCancel = { activeLetter = null }
                )
            }
            .pointerInput(letters) {
                detectTapGestures(onTap = { selectAt(it.y) })
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .liquidGlass(shape = RoundedCornerShape(50), borderWidth = 0.6.dp)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            letters.forEach { letter ->
                val isActive = letter == activeLetter
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .then(
                            if (isActive) Modifier.background(neo.activeAccent) else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter,
                        fontSize = 8.5.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) MaterialTheme.colorScheme.autoInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("alphabet_rail_$letter")
                    )
                }
            }
        }
    }
}
