package com.neoplayer.app.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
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
                    LiquidGlassButton(isPrimary = true, onClick = onCreatePlaylist) {
                        Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Playlist", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassButton(onClick = onImportM3uPlaylist) {
                        Icon(Icons.Filled.FolderOpen, null, tint = neo.activeAccent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Import .M3U", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    LiquidGlassButton(onClick = onCurateByNeo) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = neo.palette.secondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Refresh Neo Vibes", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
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
                            LiquidGlassCard(
                                shape = RoundedCornerShape(22.dp),

                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier
                                    .width(196.dp)
                                    .collectionActions(mix.title, mix.tracks.map { it.id }) { if (mix.tracks.isNotEmpty()) onPlaySmartTracks(mix.tracks) }
                                    .glassmorphicPhaser(enabled = true, intensity = 0.65f)
                            ) {
                                Column {
                                    Box {
                                        MixCollageArtwork(
                                            artworkUris = mix.tracks.take(4).map { it.artworkUri },
                                            seed = mix.title,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            cornerRadius = 15.dp
                                        )
                                        Text(
                                            text = "BY NEO",
                                            fontSize = readableSp(9f),
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.7.sp,
                                            color = MaterialTheme.colorScheme.autoInk,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(7.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(neo.activeAccent.copy(alpha = 0.90f))
                                                .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                .padding(horizontal = 8.dp, vertical = 2.5.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(7.dp)
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(neo.activeAccent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Play ${mix.title}",
                                                tint = MaterialTheme.colorScheme.autoInk,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(9.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = mix.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onSaveNeoMix(mix) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                                contentDescription = "Save Mix to Playlists",
                                                tint = neo.activeAccent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = mix.tracks.firstOrNull()?.let { "Why ${it.title}: " + mix.explanations[it.id].orEmpty().joinToString(" · ") }.orEmpty().ifBlank { mix.description },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "${mix.tracks.size} songs · ${mix.moodCategory}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = neo.activeAccent
                                    )
                                }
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
            LiquidGlassCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.collectionActions(title, list.map { it.id }) { if (list.isNotEmpty()) onPlaySmartTracks(list) },
                contentPadding = PaddingValues(11.dp)
            ) {
                Column {
                    MixCollageArtwork(
                        artworkUris = list.take(4).map { it.artworkUri },
                        seed = title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 14.dp
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        items(playlists, key = { it.id }) { pl ->
            LiquidGlassCard(
                shape = RoundedCornerShape(20.dp),
                onClick = { onOpenPlaylist(pl) },
                contentPadding = PaddingValues(11.dp)
            ) {
                Column {
                    NeoAlbumArtwork(
                        artworkUri = pl.artworkUri,
                        seed = pl.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 14.dp
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(pl.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(
                        pl.moodCategory.takeIf { it.isNotBlank() },
                        pl.description.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { "Custom Playlist" }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        items(moodGroups, key = { "mood_${it.key}" }) { (mood, list) ->
            LiquidGlassCard(
                shape = RoundedCornerShape(20.dp),
                onClick = { onPlaySmartTracks(list) },
                contentPadding = PaddingValues(11.dp)
            ) {
                Column {
                    MixCollageArtwork(
                        artworkUris = list.take(4).map { it.artworkUri },
                        seed = mood,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 14.dp
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(mood, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.size} vibe-matched songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
    onPromptChanged: () -> Unit = {}
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var previewPrompt by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Playlist") },
        text = {
            Column(modifier=Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Neo offline playlist builder",style=MaterialTheme.typography.titleSmall)
                Text(com.neoplayer.app.data.media.LocalPlaylistParser.HELP,style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(value=prompt,onValueChange={ prompt=it.take(500); previewPrompt=null; onPromptChanged() },
                    label={ Text("Describe songs or use explicit filters") },modifier=Modifier.testTag("neo_playlist_prompt"))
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
                Text("Or create an empty playlist",style=MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = name, onValueChange = { name = it.take(200) }, label = { Text("Playlist Name") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it.take(2000) }, label = { Text("Description (optional)") })
                OutlinedTextField(value = mood, onValueChange = { mood = it.take(100) }, label = { Text("Mood / Situation (e.g. Sad Vibes, Late Night)") }, singleLine = true)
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

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistEntity>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    onCreateNew: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            if (playlists.isEmpty()) {
                Text("No playlists created yet. Create one first!")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        LiquidGlassCard(onClick = {
                            onSelectPlaylist(pl)
                            onDismiss()
                        }) {
                            Text(pl.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onCreateNew() }) {
                Text("New Playlist")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
