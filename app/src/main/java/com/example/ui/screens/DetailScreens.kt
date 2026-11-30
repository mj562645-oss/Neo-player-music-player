package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.liquidGlass

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    artworkUri: String?,
    isCircularArtwork: Boolean = false,
    tracks: List<TrackEntity>,
    currentTrackId: Long?,
    isArtistFollowed: Boolean? = null,
    playlist: PlaylistEntity? = null,
    onBack: () -> Unit,
    onPlayAll: (List<TrackEntity>, Int) -> Unit,
    onShuffleAll: (List<TrackEntity>) -> Unit,
    onToggleFollowArtist: (() -> Unit)? = null,
    onRenamePlaylist: ((String, String?) -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: ((Long) -> Unit)? = null,
    onToggleFavourite: (Long, Boolean) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToPlaylist: (List<Long>) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onEnrichTrack: (TrackEntity) -> Unit,
    onDeleteTrack: (Long) -> Unit
) {
    val neo = LocalNeoTheme.current
    var showRenameDialog by remember { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && playlist != null && onRenamePlaylist != null) {
            onRenamePlaylist(playlist.name, uri.toString())
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 186.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LiquidGlassCard(shape = RoundedCornerShape(24.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (playlist != null) {
                                IconButton(onClick = { showRenameDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename Playlist")
                                }
                                if (onDeletePlaylist != null) {
                                    IconButton(onClick = onDeletePlaylist) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete Playlist", tint = neo.palette.accent)
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = artworkUri ?: tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                seed = "$title-$subtitle",
                                modifier = Modifier.size(164.dp),
                                cornerRadius = 24.dp,
                                isCircular = isCircularArtwork
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$subtitle · ${tracks.size} track(s)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = { if (tracks.isNotEmpty()) onPlayAll(tracks, 0) }
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play All", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                LiquidGlassButton(
                                    onClick = { if (tracks.isNotEmpty()) onShuffleAll(tracks.shuffled()) }
                                ) {
                                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Shuffle", fontSize = 13.sp)
                                }
                                if (isArtistFollowed != null && onToggleFollowArtist != null) {
                                    LiquidGlassButton(
                                        isPrimary = isArtistFollowed,
                                        onClick = onToggleFollowArtist
                                    ) {
                                        Text(
                                            text = if (isArtistFollowed) "Following" else "Follow",
                                            color = if (isArtistFollowed) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                if (playlist != null) {
                                    LiquidGlassButton(onClick = {
                                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }) {
                                        Text("Cover Art", fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        tracks.forEachIndexed { idx, track ->
                            TrackListRow(
                                track = track,
                                indexNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayAll(tracks, idx) },
                                onToggleFavourite = { onToggleFavourite(track.id, track.isFavourite) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToPlaylist = { onAddToPlaylist(listOf(track.id)) },
                                onEditMetadata = { onEditMetadata(track) },
                                onEnrich = { onEnrichTrack(track) },
                                onDelete = {
                                    if (onRemoveFromPlaylist != null) onRemoveFromPlaylist(track.id)
                                    else onDeleteTrack(track.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && playlist != null && onRenamePlaylist != null) {
        var newName by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Playlist Name") }, singleLine = true)
            },
            confirmButton = {
                LiquidGlassButton(isPrimary = true, onClick = {
                    onRenamePlaylist(newName, playlist.artworkUri)
                    showRenameDialog = false
                }) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}
