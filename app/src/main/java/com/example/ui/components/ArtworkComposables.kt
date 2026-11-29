package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.TrackEntity
import com.example.data.media.LrcParser
import com.example.ui.theme.DominantColorExtractor
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.tabularNumericStyle

@Composable
fun NeoAlbumArtwork(
    artworkUri: String?,
    seed: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    isCircular: Boolean = false
) {
    val shape = if (isCircular) CircleShape else RoundedCornerShape(cornerRadius)
    val (c1, c2) = remember(seed) { DominantColorExtractor.fallbackColors(seed) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(c1), Color(c2))))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Album,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.45f)
        )
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = artworkUri,
                contentDescription = seed,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun MixCollageArtwork(
    artworkUris: List<String?>,
    seed: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val padded = (0 until 4).map { idx -> artworkUris.getOrNull(idx) }
    Column(
        modifier = modifier
            .clip(shape)
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
    ) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            NeoAlbumArtwork(padded[0], "$seed-0", modifier = Modifier.weight(1f).fillMaxSize(), cornerRadius = 0.dp)
            NeoAlbumArtwork(padded[1], "$seed-1", modifier = Modifier.weight(1f).fillMaxSize(), cornerRadius = 0.dp)
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            NeoAlbumArtwork(padded[2], "$seed-2", modifier = Modifier.weight(1f).fillMaxSize(), cornerRadius = 0.dp)
            NeoAlbumArtwork(padded[3], "$seed-3", modifier = Modifier.weight(1f).fillMaxSize(), cornerRadius = 0.dp)
        }
    }
}

@Composable
fun TrackListRow(
    track: TrackEntity,
    indexNumber: Int? = null,
    isActive: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditMetadata: () -> Unit,
    onEnrich: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neo = LocalNeoTheme.current
    var menuExpanded by remember { mutableStateOf(false) }

    val rowBg = when {
        isSelected -> neo.palette.accent.copy(alpha = 0.16f)
        isActive -> neo.palette.accent.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    val codec = remember(track.mimeType) {
        when {
            track.mimeType.contains("flac", true) -> "FLAC"
            track.mimeType.contains("mp4", true) || track.mimeType.contains("m4a", true) -> "M4A"
            track.mimeType.contains("wav", true) -> "WAV"
            track.mimeType.contains("ogg", true) -> "OGG"
            else -> "MP3"
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .clickable {
                if (isSelectionMode) onToggleSelect() else onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
        } else if (indexNumber != null) {
            Text(
                text = indexNumber.toString(),
                style = tabularNumericStyle(
                    13f,
                    if (isActive) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.width(28.dp)
            )
        }

        NeoAlbumArtwork(
            artworkUri = track.artworkUri,
            seed = "${track.album}-${track.artist}",
            modifier = Modifier.size(46.dp),
            cornerRadius = 10.dp
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) neo.palette.accent else MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${track.artist} · ${track.album} · $codec",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onToggleFavourite,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Toggle Favourite",
                tint = if (track.isFavourite) neo.palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        Text(
            text = LrcParser.formatTimestamp(track.durationMs),
            style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Track Options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    leadingIcon = { Icon(Icons.Outlined.QueuePlayNext, null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist") },
                    leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Edit Tags & Art") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                    onClick = {
                        menuExpanded = false
                        onEditMetadata()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Auto-Enrich Online") },
                    leadingIcon = { Icon(Icons.Outlined.AutoFixHigh, null) },
                    onClick = {
                        menuExpanded = false
                        onEnrich()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Remove from Library", color = neo.palette.accent) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = neo.palette.accent) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}
