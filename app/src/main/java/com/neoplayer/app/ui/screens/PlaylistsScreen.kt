package com.neoplayer.app.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.CircularProgressIndicator
import com.neoplayer.app.ui.components.NeoMixMediaCard
import com.neoplayer.app.ui.components.MediaCardCaption
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.PlaylistEntity
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.NeoGeneratedMix
import com.neoplayer.app.ui.components.MixCollageArtwork
import com.neoplayer.app.ui.components.collectionActions
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.readableSp

@Composable
fun PlaylistsContent(
    playlists: List<PlaylistEntity>,
    tracks: List<TrackEntity>,
    favourites: List<TrackEntity>,
    madeForYouMixes: List<NeoGeneratedMix> = emptyList(),
    onCreatePlaylist: () -> Unit,
    onCreateSmartPlaylist: () -> Unit = onCreatePlaylist,
    onImportM3uPlaylist: () -> Unit = {},
    onCurateByNeo: () -> Unit = {},
    onSaveNeoMix: (NeoGeneratedMix) -> Unit = {},
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onPlaySmartTracks: (List<TrackEntity>) -> Unit
) {
    val neo = LocalNeoTheme.current
    val heavyRotation = remember(tracks) { tracks.sortedByDescending { it.playCount }.take(25) }
    val freshAdditions = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(25) }
    val moodGroups = remember(tracks) {
        tracks.filter { it.moodTag.isNotBlank() }.groupBy { it.moodTag }.entries.toList()
    }
    val smartPlaylists = remember(favourites, heavyRotation, freshAdditions) {
        listOf(
            Triple("Liked Songs", "Smart Mix · ${favourites.size} tracks", favourites),
            Triple("Heavy Rotation", "Your most played songs", heavyRotation),
            Triple("Fresh Additions", "Recently imported audio", freshAdditions)
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(158.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = com.neoplayer.app.ui.theme.LocalScreenMetrics.current.bottomContentPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header + Import .M3U + Curate by Neo + New Playlist
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Playlists & Made For You",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    PlaylistActionsMenu(onCreatePlaylist, onCreateSmartPlaylist, onImportM3uPlaylist, onCurateByNeo)
                }
                Text("Made For You · By Neo", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }

        // Spotify-Style "Made For You by Neo" Mood & Situation Mixes Carousel!
        if (madeForYouMixes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = neo.activeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Column {
                            Text(
                                text = "Made For You · By Neo",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Offline favourites, measured listening & local metadata; no cloud model",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(madeForYouMixes, key = { it.id }) { mix ->
                            NeoMixMediaCard(mix, Modifier.width(196.dp), onSave = { onSaveNeoMix(mix) }) {
                                if (mix.tracks.isNotEmpty()) onPlaySmartTracks(mix.tracks)
                            }
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = "Your Library Playlists & Imported .M3Us",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(smartPlaylists, key = { "smart_${it.first}" }) { (title, sub, list) ->
            Column(
                modifier = Modifier.collectionActions(title, list.map { it.id }) { if (list.isNotEmpty()) onPlaySmartTracks(list) }
            ) {
                Column {
                    MixCollageArtwork(
                        artworkUris = list.take(4).map { it.artworkUri },
                        seed = title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 12.dp
                    )
                    MediaCardCaption(title, sub)
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            Column(
                modifier = Modifier.clickable { onOpenPlaylist(pl) }
            ) {
                Column {
                    NeoAlbumArtwork(
                        artworkUri = pl.artworkUri,
                        seed = pl.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 12.dp
                    )
                    val sub = listOfNotNull(
                        pl.moodCategory.takeIf { it.isNotBlank() },
                        pl.description.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { "Custom Playlist" }
                    MediaCardCaption(pl.name, sub)
                }
            }
        }

        items(moodGroups, key = { "mood_${it.key}" }) { (mood, list) ->
            Column(
                modifier = Modifier.collectionActions(mood, list.map { it.id }) { onPlaySmartTracks(list) }
            ) {
                Column {
                    MixCollageArtwork(
                        artworkUris = list.take(4).map { it.artworkUri },
                        seed = mood,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 12.dp
                    )
                    MediaCardCaption(mood, "${list.size} vibe-matched songs")
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, mood: String) -> Unit,
    preview: NeoGeneratedMix? = null,
    onPreview: (String) -> Unit = {},
    onSavePreview: (NeoGeneratedMix) -> Unit = {},
    history: List<com.neoplayer.app.data.local.GenerationRunEntity> = emptyList(),
    previewLoading: Boolean = false,
    previewError: String? = null,
    onPromptChanged: () -> Unit = {},
    smartMode: Boolean = true
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var previewPrompt by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf("") }

    com.neoplayer.app.ui.components.NativeAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Playlist") },
        text = {
            Column(modifier=Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (smartMode) {
                Text("Smart mood & vibe playlist",style=MaterialTheme.typography.titleSmall)
                Text(com.neoplayer.app.data.media.LocalPlaylistParser.HELP,style=MaterialTheme.typography.bodySmall)
                com.neoplayer.app.ui.components.NativeTextField(value=prompt,onValueChange={ prompt=it.take(500); previewPrompt=null; onPromptChanged() },
                    label={ Text("Heartbreak, rainy drive, Sunday morning…") },modifier=Modifier.testTag("neo_playlist_prompt"))
                TextButton(enabled=!previewLoading,onClick={ previewPrompt=prompt; onPreview(prompt) },modifier=Modifier.testTag("neo_playlist_preview")) { Text("Preview offline matches") }
                if(previewLoading) Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.testTag("neo_preview_loading")) {
                    CircularProgressIndicator(modifier=Modifier.size(20.dp),strokeWidth=2.dp)
                    Text("Building offline preview…",modifier=Modifier.padding(start=8.dp))
                }
                if(previewError != null) Text(previewError,color=MaterialTheme.colorScheme.error,
                    modifier=Modifier.testTag("neo_preview_error").semantics { liveRegion=LiveRegionMode.Polite })
                if(preview != null && previewPrompt==prompt && !previewLoading && previewError==null) {
                    Text("${preview.title} · ${preview.tracks.size} matches",modifier=Modifier.testTag("neo_preview_count"))
                    Text(preview.description,style=MaterialTheme.typography.bodySmall)
                    if(preview.tracks.isEmpty()) Text("No matches. Broaden the filters; missing BPM/energy is not guessed.")
                    preview.tracks.take(10).forEach { track ->
                        Text("${track.title} — ${track.artist}")
                        Text(preview.explanations[track.id].orEmpty().joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                    }
                    if(preview.tracks.size>10) Text("+${preview.tracks.size-10} more songs in this preview")
                    if(preview.tracks.isNotEmpty()) TextButton(onClick={ onSavePreview(preview); onDismiss() },modifier=Modifier.testTag("neo_playlist_save_preview")) { Text("Save all ${preview.tracks.size} as a new playlist") }
                }
                if(history.isNotEmpty()) {
                    Text("Recent local generations (retained on this device)",style=MaterialTheme.typography.titleSmall)
                    history.take(5).forEach { run -> Text("${run.kind} · ${run.context.take(80)} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(run.createdAt))}",style=MaterialTheme.typography.bodySmall) }
                    Text("Clear listening history in Settings to reset learned behaviour and generation history.",style=MaterialTheme.typography.bodySmall)
                }
                }
                Text(if (smartMode) "Or create an empty playlist" else "Create an empty playlist",style=MaterialTheme.typography.titleSmall)
                com.neoplayer.app.ui.components.NativeTextField(value = name, onValueChange = { name = it.take(200) }, label = { Text("Playlist Name") }, singleLine = true)
                com.neoplayer.app.ui.components.NativeTextField(value = description, onValueChange = { description = it.take(2000) }, label = { Text("Description (optional)") })
                com.neoplayer.app.ui.components.NativeTextField(value = mood, onValueChange = { mood = it.take(100) }, label = { Text("Mood / Situation (e.g. Sad Vibes, Late Night)") }, singleLine = true)
            }
        },
        confirmButton = {
            LiquidGlassButton(
                isPrimary = true,
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name, description, mood)
                        onDismiss()
                    }
                }
            ) {
                Text("Create", color = MaterialTheme.colorScheme.autoInk)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistEntity>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    onCreateNew: () -> Unit
) {
    com.neoplayer.app.ui.theme.BrowseBottomSheet(onDismiss,
        androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().heightIn(max=520.dp).padding(horizontal=16.dp)) {
            Text("Add to Playlist",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
            if(playlists.isEmpty()) Text("No playlists created yet. Create one first!",Modifier.padding(vertical=16.dp))
            else LazyColumn(Modifier.weight(1f,fill=false)) {
                items(playlists,key={it.id}) { pl ->
                    LiquidGlassCard(modifier=Modifier.fillMaxWidth(),onClick={onSelectPlaylist(pl);onDismiss()}) {
                        Text(com.neoplayer.app.ui.stats.replayLabel(pl.name),fontSize=16.sp)
                    }
                    androidx.compose.material3.HorizontalDivider(thickness=.5.dp)
                }
            }
            TextButton({onDismiss();onCreateNew()}) { Text("New Playlist",color=Color(0xFFFA2D48)) }
        }
    }
}

@Composable
internal fun PlaylistActionsMenu(onCreatePlaylist: () -> Unit, onCreateSmartPlaylist: () -> Unit,
    onImportM3uPlaylist: () -> Unit, onCurateByNeo: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.testTag("playlist_add_menu")) {
                            Icon(Icons.Filled.Add, "Playlist actions", Modifier.size(24.dp))
                        }
                        com.neoplayer.app.ui.components.NativeMenu(expanded = menu, onDismissRequest = { menu = false },
                            shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            modifier = Modifier.border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))) {
                            listOf("New Playlist" to onCreatePlaylist, "Smart Mood/Vibe Playlist" to onCreateSmartPlaylist,
                                "Import .M3U / File" to onImportM3uPlaylist, "Refresh Neo Mixes" to onCurateByNeo).forEach { (label, action) ->
                                androidx.compose.material3.DropdownMenuItem(text = { Text(label, fontSize = 14.sp) },
                                    onClick = { menu = false; action() })
                            }
                        }
                    }
}
