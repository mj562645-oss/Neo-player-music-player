package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.theme.DominantColorExtractor
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.tabularNumericStyle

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
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center
    ) {
        // Concentric studio disc line-art emblem matching Neo Player screenshots
        Canvas(modifier = Modifier.fillMaxSize(0.50f)) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val stroke = (size.minDimension * 0.075f).coerceIn(1.5f, 4.5f)
            val ink = Color.White.copy(alpha = 0.44f)

            drawCircle(
                color = ink,
                radius = r * 0.92f,
                center = center,
                style = Stroke(width = stroke)
            )
            val grooveR = r * 0.56f
            val grooveTl = Offset(center.x - grooveR, center.y - grooveR)
            val grooveSz = Size(grooveR * 2f, grooveR * 2f)
            drawArc(
                color = ink,
                startAngle = 200f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = grooveTl,
                size = grooveSz,
                style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round)
            )
            drawArc(
                color = ink,
                startAngle = 20f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = grooveTl,
                size = grooveSz,
                style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round)
            )
            drawCircle(
                color = ink,
                radius = r * 0.24f,
                center = center,
                style = Stroke(width = stroke * 0.9f)
            )
        }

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
        isSelected -> neo.activeAccent.copy(alpha = 0.18f)
        isActive -> neo.activeAccent.copy(alpha = 0.14f)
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
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
        } else if (indexNumber != null) {
            Text(
                text = indexNumber.toString(),
                style = tabularNumericStyle(
                    12.5f,
                    if (isActive) neo.activeAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.width(30.dp)
            )
            Spacer(Modifier.width(4.dp))
        }

        NeoAlbumArtwork(
            artworkUri = track.artworkUri,
            seed = "${track.album}-${track.artist}",
            modifier = Modifier.size(44.dp),
            cornerRadius = 10.dp
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) neo.activeAccent else MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val moodSnippet = track.moodTag.substringBefore(" ·").takeIf { it.isNotBlank() }
            Text(
                text = buildString {
                    append("${track.artist} · ${track.album} · $codec")
                    if (moodSnippet != null) append(" · $moodSnippet")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (track.originalFileName.isNotBlank() &&
                track.currentFileName.isNotBlank() &&
                track.originalFileName != track.currentFileName
            ) {
                Text(
                    text = "Prev file: ${track.originalFileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = neo.activeAccent.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (track.isFavourite) {
            IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Liked",
                    tint = neo.palette.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Text(
            text = LrcParser.formatTimestamp(track.durationMs),
            style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreHoriz,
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
                    text = { Text(if (track.isFavourite) "Remove from Liked Songs" else "Like Song") },
                    leadingIcon = {
                        Icon(
                            if (track.isFavourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            null,
                            tint = if (track.isFavourite) neo.palette.accent else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleFavourite()
                    }
                )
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
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null) },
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
                    text = { Text("Remove / delete…", color = MaterialTheme.colorScheme.error) },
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
