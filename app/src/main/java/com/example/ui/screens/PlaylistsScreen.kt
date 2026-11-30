package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.MixCollageArtwork
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard

@Composable
fun PlaylistsContent(
    playlists: List<PlaylistEntity>,
    tracks: List<TrackEntity>,
    favourites: List<TrackEntity>,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onPlaySmartTracks: (List<TrackEntity>) -> Unit
) {
    val heavyRotation = remember(tracks) { tracks.sortedByDescending { it.playCount }.take(25) }
    val freshAdditions = remember(tracks) { tracks.sortedByDescending { it.dateAdded }.take(25) }
    val moodGroups = remember(tracks) {
        tracks.filter { it.moodTag.isNotBlank() }.groupBy { it.moodTag }.entries.toList()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(158.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 186.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Your Playlists & Smart Mixes",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                LiquidGlassButton(isPrimary = true, onClick = onCreatePlaylist) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Playlist", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        val smartPlaylists = listOf(
            Triple("Liked Songs", "Smart Mix · ${favourites.size} tracks", favourites),
            Triple("Heavy Rotation", "Your most played songs", heavyRotation),
            Triple("Fresh Additions", "Recently imported audio", freshAdditions)
        )
        items(smartPlaylists, key = { "smart_${it.first}" }) { (title, sub, list) ->
            LiquidGlassCard(
                shape = RoundedCornerShape(20.dp),
                onClick = { if (list.isNotEmpty()) onPlaySmartTracks(list) },
                contentPadding = PaddingValues(11.dp)
            ) {
                Column {
                    MixCollageArtwork(
                        artworkUris = list.take(4).map { it.artworkUri },
                        seed = title,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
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
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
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
                        maxLines = 1,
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
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        cornerRadius = 14.dp
                    )
                    Spacer(Modifier.height(9.dp))
                    Text("$mood Mood", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.size} tagged tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, mood: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist Name") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (optional)") })
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text("Mood Category (e.g. Chill, Gym)") }, singleLine = true)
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
                Text("Create", color = Color.White)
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
