package com.neoplayer.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.components.*
import com.neoplayer.app.ui.theme.*

/** An overview of existing Room collections, not a second library or pin store. */
@Composable
internal fun LibraryOverviewScreen(collections: List<WideLibraryCollection>, pins: Set<String>, wide: Boolean,
    onPin: (String) -> Unit, onOpen: (WideLibraryCollection) -> Unit, onSection: (WideLibrarySection) -> Unit,
    onSettings: () -> Unit, onScan: () -> Unit, onImport: () -> Unit) {
    val neo = LocalNeoTheme.current
    val state = rememberLazyGridState()
    val collapsed by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 24 } }
    val p by animateFloatAsState(if (collapsed) 1f else 0f, tween(if (neo.reducedMotion) 0 else 220), label = "libraryCollapse")
    var editing by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val pinned = remember(collections, pins) { collections.filter { it.key in pins }.take(6) }
    val recent = remember(collections) { collections.filterNot { it.key.startsWith("artist:") || it.key.startsWith("folder:") }
        .sortedByDescending { it.tracks.maxOfOrNull { row -> row.dateAdded } ?: 0L }.take(30) }
    val clearance = com.neoplayer.app.ui.theme.dockContentClearance(with(LocalDensity.current) { LocalBottomBarHeight.current.toDp() }, 28.dp)
    if (editing) com.neoplayer.app.ui.components.NativeAlertDialog(onDismissRequest = { editing = false }, title = { Text("Pinned collections") },
        text = { LazyColumn(Modifier.heightIn(max = 420.dp)) {
            if (collections.isEmpty()) item { Text("Your albums, artists and playlists appear here after import.") }
            items(collections, key = { it.key }) { item ->
                Row(Modifier.fillMaxWidth().clickable { onPin(item.key) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(item.key in pins, { onPin(item.key) }); Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } }, confirmButton = { TextButton(onClick = { editing = false }) { Text("Done") } })
    Column(Modifier.fillMaxSize().testTag("library_overview")) {
        Row(Modifier.fillMaxWidth().then(if (collapsed) Modifier.liquidGlass(RoundedCornerShape(0.dp)) else Modifier)
            .padding(horizontal = 16.dp, vertical = (16f - p * 6f).dp).testTag("library_overview_header"), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", fontSize = (34f - 12f * p).sp, lineHeight = (40f - 12f * p).sp, letterSpacing = (-0.6).sp,
                fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { editing = true }, modifier = Modifier.testTag("library_edit_pins")) { Icon(Icons.Filled.GridView, "Edit pinned collections") }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreHoriz, "Library tools") }
                com.neoplayer.app.ui.components.NativeMenu(more, { more = false }) {
                    DropdownMenuItem(text = { Text("Rescan Music Library") }, onClick = { more = false; onScan() })
                    DropdownMenuItem(text = { Text("Import Music") }, onClick = { more = false; onImport() })
                    DropdownMenuItem(text = { Text("Edit pinned collections") }, onClick = { more = false; editing = true })
                }
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(34.dp).liquidGlass(CircleShape)) { Icon(Icons.Filled.AccountCircle, "Settings") }
        }
        if (collapsed) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        LazyVerticalGrid(GridCells.Fixed(if (wide) 4 else 2), state = state,
            modifier = Modifier.fillMaxSize().testTag("library_overview_feed"),
            contentPadding = PaddingValues(start = if (wide) 24.dp else 16.dp, end = if (wide) 24.dp else 16.dp, bottom = clearance),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val columns = if (wide) 6 else 3
                    (0 until 6).toList().chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { index ->
                            val collection = pinned.getOrNull(index)
                            Column(Modifier.weight(1f).clickable { if (collection != null) onOpen(collection) else editing = true }
                                .testTag("library_pin_$index"), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (collection != null) NeoAlbumArtwork(collection.artwork, collection.title, Modifier.fillMaxWidth().aspectRatio(1f),
                                    cornerRadius = 10.dp, isCircular = collection.key.startsWith("artist:"))
                                else Box(Modifier.fillMaxWidth().aspectRatio(1f).liquidGlass(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Add, "Pin a collection", tint = neo.activeAccent)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(collection?.title ?: "Pin collection", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 4.dp, bottom = 6.dp).then(if (!neo.isDark) Modifier.clip(RoundedCornerShape(28.dp)).background(LocalNeoColors.current.surface).padding(horizontal=14.dp, vertical=6.dp) else Modifier)) {
                    listOf(WideLibrarySection.PLAYLISTS to Icons.Filled.LibraryMusic, WideLibrarySection.ARTISTS to Icons.Filled.Person,
                        WideLibrarySection.ALBUMS to Icons.Filled.Album, WideLibrarySection.TRACKS to Icons.Filled.MusicNote,
                        WideLibrarySection.FOLDERS to Icons.Filled.Folder).forEach { (section, icon) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onSection(section) }
                            .testTag("library_category_${section.name}"), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(22.dp), tint = com.neoplayer.app.ui.theme.LocalNeoTheme.current.activeAccent)
                            Spacer(Modifier.width(14.dp)); Text(if (section == WideLibrarySection.TRACKS) "Songs" else section.title,
                                fontSize = 18.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(Modifier.padding(start = 36.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Recently Added", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            items(recent, key = { it.key }) { item ->
                Column(Modifier.clickable { onOpen(item) }) {
                    NeoAlbumArtwork(item.artwork, item.title, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 12.dp)
                    Spacer(Modifier.height(7.dp))
                    Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
