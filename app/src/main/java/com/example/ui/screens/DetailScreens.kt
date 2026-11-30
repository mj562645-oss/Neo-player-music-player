package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ArtistRadarEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.media.ArtistDiscographyRelease
import com.example.data.media.ArtistProfileDetails
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.glassmorphicPhaser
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
    artistProfileDetails: ArtistProfileDetails? = null,
    isLoadingArtistProfile: Boolean = false,
    artistRadarReleases: List<ArtistRadarEntity> = emptyList(),
    playlist: PlaylistEntity? = null,
    onBack: () -> Unit,
    onPlayAll: (List<TrackEntity>, Int) -> Unit,
    onShuffleAll: (List<TrackEntity>) -> Unit,
    onToggleFollowArtist: (() -> Unit)? = null,
    onRefreshArtistProfile: (() -> Unit)? = null,
    onOpenAlbumFromDiscography: ((String, String) -> Unit)? = null,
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
    var discographyFilter by remember { mutableStateOf("All") }

    val filteredDiscography: List<ArtistDiscographyRelease> = remember(artistProfileDetails, discographyFilter) {
        val all = artistProfileDetails?.releases.orEmpty()
        when (discographyFilter) {
            "Albums" -> all.filter { it.recordType.equals("Album", ignoreCase = true) || it.recordType.equals("Compilation", ignoreCase = true) }
            "Singles & EPs" -> all.filter { it.recordType.equals("Single", ignoreCase = true) || it.recordType.equals("EP", ignoreCase = true) }
            else -> all
        }
    }

    val resolvedHeroArtwork = artistProfileDetails?.portraitUri?.takeIf { it.isNotBlank() }
        ?: artworkUri
        ?: tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri

    val resolvedSubtitle = artistProfileDetails?.bioSummary?.takeIf { it.isNotBlank() }
        ?: "$subtitle · ${tracks.size} track(s)"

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
                LiquidGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.5f)
                ) {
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
                            if (onRefreshArtistProfile != null) {
                                IconButton(onClick = onRefreshArtistProfile) {
                                    if (isLoadingArtistProfile) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Sync Artist Portrait & Discography")
                                    }
                                }
                            }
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NeoAlbumArtwork(
                                artworkUri = resolvedHeroArtwork,
                                seed = "$title-$subtitle",
                                modifier = Modifier.size(168.dp),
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
                                text = resolvedSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (playlist != null && playlist.description.isNotBlank()) {
                                Text(
                                    text = playlist.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = neo.activeAccent
                                )
                            }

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
                                            text = if (isArtistFollowed) "Alerts On" else "Follow Alerts",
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

            // Artist Release Radar Alerts Banner
            if (artistRadarReleases.isNotEmpty()) {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(20.dp),
                        highlightBorder = true,
                        modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.7f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Release Radar Alerts for $title",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = neo.activeAccent
                                )
                            }
                            artistRadarReleases.take(3).forEach { alert ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeoAlbumArtwork(
                                        artworkUri = alert.artworkUri,
                                        seed = "${alert.title}-${alert.artistName}",
                                        modifier = Modifier.size(40.dp),
                                        cornerRadius = 9.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alert.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${alert.releaseType} · ${alert.releaseDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full Online Artist Discography Section (Albums, EPs, Singles)
            if (isCircularArtwork && (isLoadingArtistProfile || !artistProfileDetails?.releases.isNullOrEmpty())) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Album,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = "Discography & Releases",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (isLoadingArtistProfile) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(50), elevated = true)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("All", "Albums", "Singles & EPs").forEach { filter ->
                                val selected = discographyFilter == filter
                                LiquidGlassChip(
                                    selected = selected,
                                    insideCapsuleTrack = true,
                                    onClick = { discographyFilter = filter }
                                ) {
                                    Text(
                                        text = filter,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(filteredDiscography, key = { it.id }) { release ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(10.dp),
                                    onClick = if (release.inLibrary && onOpenAlbumFromDiscography != null) {
                                        { onOpenAlbumFromDiscography(release.title, release.artistName) }
                                    } else null,
                                    modifier = Modifier.width(152.dp)
                                ) {
                                    Column {
                                        Box {
                                            NeoAlbumArtwork(
                                                artworkUri = release.artworkUrl,
                                                seed = "${release.title}-${release.artistName}",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f),
                                                cornerRadius = 13.dp
                                            )
                                            val badgeText = when {
                                                release.inLibrary -> "IN LIBRARY"
                                                release.isRecentRelease -> "NEW"
                                                else -> null
                                            }
                                            if (badgeText != null) {
                                                Text(
                                                    text = badgeText,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .clip(RoundedCornerShape(50))
                                                        .background(neo.activeAccent.copy(alpha = 0.90f))
                                                        .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = release.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val yearPart = if (release.year > 0) "${release.year} · " else ""
                                        Text(
                                            text = "$yearPart${release.recordType}",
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
                }
            }

            if (tracks.isNotEmpty()) {
                item {
                    if (isCircularArtwork) {
                        Text(
                            text = "In Your Library (${tracks.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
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
