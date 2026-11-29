package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.MixCollageArtwork
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme

@Composable
fun PlaylistsContent(
    playlists: List<PlaylistEntity>,
    tracks: List<TrackEntity>,
    favourites: List<TrackEntity>,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onPlaySmartTracks: (List<TrackEntity>) -> Unit
) {
    val neo = LocalNeoTheme.current
    val moodGroups = remember(tracks) {
        tracks.filter { it.moodTag.isNotBlank() }.groupBy { it.moodTag }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Your Playlists", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                LiquidGlassButton(isPrimary = true, onClick = onCreatePlaylist) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Playlist", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        // Smart Mixes
        item {
            LiquidGlassCard(onClick = { if (favourites.isNotEmpty()) onPlaySmartTracks(favourites) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MixCollageArtwork(
                        artworkUris = favourites.take(4).map { it.artworkUri },
                        seed = "Favourites",
                        modifier = Modifier.size(56.dp),
                        cornerRadius = 12.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Liked Songs", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Smart Mix · ${favourites.size} track(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.PlayArrow, null, tint = neo.palette.accent)
                }
            }
        }

        if (playlists.isEmpty()) {
            item {
                LiquidGlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = neo.palette.accent, modifier = Modifier.size(36.dp))
                        Text("No custom playlists yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Create a playlist or add tracks from any song menu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(playlists, key = { it.id }) { pl ->
                LiquidGlassCard(onClick = { onOpenPlaylist(pl) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(
                            artworkUri = pl.artworkUri,
                            seed = pl.name,
                            modifier = Modifier.size(56.dp),
                            cornerRadius = 12.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            val sub = listOfNotNull(
                                pl.moodCategory.takeIf { it.isNotBlank() },
                                pl.description.takeIf { it.isNotBlank() }
                            ).joinToString(" · ").ifBlank { "Custom Playlist" }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (moodGroups.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Mood Collections", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            items(moodGroups.entries.toList()) { (mood, list) ->
                LiquidGlassCard(onClick = { onPlaySmartTracks(list) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MixCollageArtwork(
                            artworkUris = list.take(4).map { it.artworkUri },
                            seed = mood,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 12.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("$mood Mood", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("${list.size} tagged track(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.PlayArrow, null, tint = neo.palette.accent)
                    }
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
