package com.neoplayer.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.theme.LocalNeoTheme

/** Flat song list shared by Profile and the Library's list presentation. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorialTrackRow(track: TrackEntity, collectionTracks: List<TrackEntity>, sourceKey: String,
    showDivider: Boolean, isActive: Boolean = false, onClick: () -> Unit) {
    val host = LocalSongActions.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val selecting = host.selection.active && host.selection.contains(track.id)
    val selected = selecting && track.id in host.selection.selectedIds
    val dark = LocalNeoTheme.current.isDark
    val ink = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val secondary = if (dark) Color(0xFF9CA3AF) else MaterialTheme.colorScheme.onSurfaceVariant
    val open = { host.open(track.id, collectionTracks.map { it.id }, null, sourceKey) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .background(when {
                pressed -> Color.White.copy(alpha = 0.08f)
                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else -> Color.Transparent
            })
            .combinedClickable(interactionSource = interactions, indication = null,
                onClick = { if (selecting) host.toggle(track.id) else onClick() },
                onLongClickLabel = "Song actions", onLongClick = { open() })
            .padding(horizontal = 16.dp, vertical = 8.dp).testTag("track_row_${track.id}"),
            verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Checkbox(track.id in host.selection.selectedIds, { host.toggle(track.id) })
            NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}",
                Modifier.size(48.dp).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp)), cornerRadius = 8.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = if (isActive) LocalNeoTheme.current.activeAccent else ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, fontSize = 14.sp, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { open() }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.MoreHoriz, "Song actions for ${track.title}", tint = secondary)
            }
        }
        if (showDivider) HorizontalDivider(Modifier.padding(start = 76.dp, end = 16.dp),
            thickness = androidx.compose.ui.unit.Dp.Hairline,
            color = ink.copy(alpha = 0.12f))
    }
}
