package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.unit.sp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    cornerRadius: Dp = 10.dp,
    isCircular: Boolean = false
) {
    val coverRadius = if (cornerRadius > 0.dp) 10.dp else 0.dp
    val shape = if (isCircular) CircleShape else RoundedCornerShape(coverRadius)
    val (c1, c2) = remember(seed) { DominantColorExtractor.fallbackColors(seed) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(c1), Color(c2))))
            .artworkHairline(coverRadius, isCircular),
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
    cornerRadius: Dp = 12.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val padded = (0 until 4).map { idx -> artworkUris.getOrNull(idx) }
    Column(
        modifier = modifier
            .clip(shape)
            .artworkHairline(cornerRadius)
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
    modifier: Modifier = Modifier,
    collectionTracks: List<TrackEntity> = listOf(track),
    sourcePlaylistId: Long? = null,
    sourceKey: String = "songs"
) {
    val neo = LocalNeoTheme.current
    val songHost = LocalSongActions.current
    val selecting = songHost.selection.active && songHost.selection.contains(track.id)

    val rowBg = when {
        isSelected -> neo.activeAccent.copy(alpha = 0.18f)
        isActive -> neo.activeAccent.copy(alpha = 0.14f)
        else -> Color.Transparent
    }

    val wideLibrary = LocalWideLibrary.current
    val codec = remember(track.mimeType) {
        when {
            track.mimeType.contains("flac", true) -> "FLAC"
            track.mimeType.contains("mp4", true) || track.mimeType.contains("m4a", true) -> "M4A"
            track.mimeType.contains("wav", true) -> "WAV"
            track.mimeType.contains("ogg", true) -> "OGG"
            track.mimeType.contains("mpeg", true) || track.mimeType.contains("mp3", true) -> "MP3"
            else -> "Audio"
        }
    }

    Column(modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(rowBg)
            .songActions(track.id, { collectionTracks.map { it.id } }, sourcePlaylistId, sourceKey) {
                if (isSelectionMode) onToggleSelect() else onClick()
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting || isSelectionMode) {
            Checkbox(checked = if (selecting) track.id in songHost.selection.selectedIds else isSelected,
                onCheckedChange = { if (selecting) songHost.toggle(track.id) else onToggleSelect() })
        } else if (indexNumber != null) {
            Text(indexNumber.toString(), modifier = Modifier.width(24.dp), textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
        }
        if (indexNumber == null) {
            Box(Modifier.width(12.dp).height(32.dp).then(if (track.isFavourite && !selecting)
                Modifier.clickable(onClick = onToggleFavourite).semantics { contentDescription = "Liked" } else Modifier),
                contentAlignment = Alignment.CenterStart) {
                if (track.isFavourite) Box(Modifier.size(4.dp).clip(CircleShape).background(neo.activeAccent))
            }
            NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}", Modifier.size(44.dp), cornerRadius = 8.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(track.title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                color = if (isActive) neo.activeAccent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${track.artist} · ${track.album}", fontSize = 13.sp, lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (trackOrigin(track) == TrackOrigin.STREAMING) "Online" else codec, fontSize = 9.sp, maxLines = 1,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp).width(42.dp).semantics { contentDescription = trackSourceBadge(track) }, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { songHost.open(track.id, collectionTracks.map { it.id }, sourcePlaylistId, sourceKey) },
            modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.MoreHoriz, "Song actions for ${track.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(start = if (indexNumber == null) 78.dp else 38.dp, end = 16.dp),
        thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    }
}

/** One physical pixel inset avoids seams and remains subtle on high-density displays. */
private fun Modifier.artworkHairline(radius: Dp,
    circular: Boolean = false): Modifier = composed {
    val ink = if (LocalNeoTheme.current.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    this.drawWithContent {
    drawContent()
    if (circular) drawCircle(ink, (size.minDimension / 2f - 0.5f).coerceAtLeast(0f), style = Stroke(1f))
    else if (radius.value > 0f) drawRoundRect(ink, Offset(0.5f, 0.5f),
        Size((size.width - 1f).coerceAtLeast(0f), (size.height - 1f).coerceAtLeast(0f)),
        androidx.compose.ui.geometry.CornerRadius((radius.toPx() - 0.5f).coerceAtLeast(0f)), style = Stroke(1f))
}

}
