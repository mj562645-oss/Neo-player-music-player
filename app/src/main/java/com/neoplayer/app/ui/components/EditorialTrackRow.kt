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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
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
    val selecting = host.selection.active && host.selection.contains(track.id)
    val selected = selecting && track.id in host.selection.selectedIds
    val dark = LocalNeoTheme.current.isDark
    val ink = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val secondary = if (dark) Color(0xFF9CA3AF) else MaterialTheme.colorScheme.onSurfaceVariant
    val haptics=LocalHapticFeedback.current
    val open = { host.open(track.id, collectionTracks.map { it.id }, null, sourceKey) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
            .combinedClickable(interactionSource = interactions, indication = null,
                onClick = { if (selecting) host.toggle(track.id) else onClick() },
                onLongClickLabel = "Select song", onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); if(selecting) host.toggle(track.id) else host.begin(track.id,collectionTracks.map { it.id },null,sourceKey) })
            .padding(start = if(selecting) 3.dp else 16.dp,end=16.dp,top=5.dp,bottom=5.dp).testTag("track_row_${track.id}").semantics { this.selected=selected },
            verticalAlignment = Alignment.CenterVertically) {
            if (selecting) NeoSelectionCheckbox(selected,"Select ${track.title}") { host.toggle(track.id) }
            NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}",
                Modifier.size(44.dp), cornerRadius = 8.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (isActive) SelectionCoral else ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, fontSize = 13.sp, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if(!selecting) IconButton(onClick = { open() }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.MoreHoriz, "Song actions for ${track.title}", tint = secondary)
            }
        }
        if (showDivider) HorizontalDivider(Modifier.padding(start = if(selecting) 107.dp else 72.dp, end = 16.dp),
            thickness = .5.dp,
            color = ink.copy(alpha = 0.10f))
    }
}
