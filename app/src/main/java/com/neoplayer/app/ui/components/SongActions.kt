package com.neoplayer.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.ui.theme.liquidGlass

class SongActionHost(
    val selection: SongSelection,
    val open: (Long, List<Long>, Long?, String) -> Unit,
    val toggle: (Long) -> Unit,
    val begin: (Long, List<Long>, Long?, String) -> Unit,
    val refreshSource: (String, List<Long>) -> Unit,
    val cancelSelection: () -> Unit,
    val browse: (String, List<Long>) -> Unit = { _, _ -> }
)
val LocalSongActions = staticCompositionLocalOf<SongActionHost> { error("Song action host missing") }

val SongSelectionSaver = listSaver<SongSelection, Any>(
    save = { listOf(if(it.active || it.restoreReference != null) it.restoreReference ?: it.checkpointKey else "") },
    restore = { (it.firstOrNull() as? String)?.takeIf { key -> key.isNotEmpty() }?.let { key -> SongSelection(restoreReference=key) } ?: SongSelection() }
)

fun Modifier.songActions(id: Long, sourceIds: List<Long>, playlistId: Long? = null, sourceKey: String = "songs", onClick: () -> Unit): Modifier =
    songActions(id,{ sourceIds },playlistId,sourceKey,onClick)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.songActions(id: Long, sourceIds: () -> List<Long>, playlistId: Long? = null, sourceKey: String = "songs", onClick: () -> Unit): Modifier = composed {
    val host = LocalSongActions.current
    val selecting = host.selection.active && host.selection.contains(id)
    val isChosen = selecting && id in host.selection.selectedIds
    val reduced = com.neoplayer.app.ui.theme.LocalNeoTheme.current.reducedMotion
    val haptics = LocalHapticFeedback.current
    val tint by animateColorAsState(if (isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(if (reduced) 0 else 180), label = "songSelection")
    background(tint).semantics { this.selected = isChosen }.combinedClickable(
        onClick = { if (selecting) host.toggle(id) else onClick() },
        onLongClickLabel = if (selecting) "Toggle song selection" else "Select song",
        onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (selecting) host.toggle(id) else host.begin(id, sourceIds(), playlistId, sourceKey) }
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.collectionActions(title: String, ids: List<Long>, onClick: () -> Unit): Modifier = composed {
    val host = LocalSongActions.current
    combinedClickable(onClick = onClick, onLongClickLabel = "Browse songs and select actions",
        onLongClick = { host.browse(title, ids.filter { it > 0 }.distinct()) })
}

data class SongSheetAction(val key: String, val label: String, val destructive: Boolean = false, val run: () -> Unit)

private data class SongActionSection(val title: String, val actions: List<SongSheetAction>)

private fun groupedSongActions(actions: List<SongSheetAction>): List<SongActionSection> {
    val groups = listOf(
        "Quick actions" to setOf("play", "next", "queue", "playlist", "favourite", "share"),
        "Discover · offline" to setOf("radio", "artist_radio", "album_radio", "why_neo"),
        "Song & collection" to setOf("artist", "album", "edit", "fix", "select", "select_all", "playlist_remove"),
        "Playback" to setOf("playback"),
        "Manage files" to setOf("remove", "delete")
    )
    val known = groups.flatMap { it.second }.toSet()
    return (groups.map { (title, keys) -> SongActionSection(title, actions.filter { it.key in keys }) } +
        SongActionSection("More actions", actions.filter { it.key !in known })).filter { it.actions.isNotEmpty() }
}

private fun songActionIcon(action: SongSheetAction): ImageVector = when (action.key) {
    "play" -> Icons.Filled.PlayArrow
    "next" -> Icons.Filled.SkipNext
    "queue" -> Icons.AutoMirrored.Filled.QueueMusic
    "playlist" -> Icons.AutoMirrored.Filled.PlaylistAdd
    "favourite" -> Icons.Filled.FavoriteBorder
    "share" -> Icons.Filled.Share
    "radio", "artist_radio", "album_radio" -> Icons.Filled.Radio
    "why_neo" -> Icons.Filled.Info
    "artist" -> Icons.Filled.Person
    "album" -> Icons.Filled.Album
    "edit" -> Icons.Filled.Edit
    "fix" -> Icons.Filled.AutoFixHigh
    "select" -> Icons.Filled.Checklist
    "select_all" -> Icons.Filled.SelectAll
    "playlist_remove", "remove" -> Icons.Filled.RemoveCircleOutline
    "delete" -> Icons.Filled.DeleteOutline
    "playback" -> Icons.Filled.Bedtime
    else -> Icons.Filled.MoreHoriz
}

private fun songActionLabel(action: SongSheetAction): String = when (action.key) {
    "radio" -> "Song radio"
    "artist_radio" -> "Artist radio"
    "album_radio" -> "Album radio"
    "why_neo" -> "Why this song?"
    "playback" -> "Playback & sleep timer"
    "select_all" -> action.label.removeSuffix(" in this collection")
    else -> action.label
}

/** Same compact glass dialog language as TrackOptionsModal, with a stationary song summary and
 * scrollable, grouped icon tiles. Action ownership/confirmation still belongs to the shared host.
 */
@Composable
fun SongActionSheet(track: TrackEntity?, actions: List<SongSheetAction>, onDismiss: () -> Unit, essentialOnly: Boolean = false) {
    if(essentialOnly) { EssentialSongOptionsSheet(listOfNotNull(track),actions,onDismiss);return }
    val sections = remember(actions) { groupedSongActions(actions) }
    val fontScale = LocalDensity.current.fontScale
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .padding(horizontal = 18.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
            val columns = if (fontScale > 1.3f || minOf(maxWidth, 470.dp) < 300.dp) 1 else 2
            Column(Modifier.widthIn(max = 470.dp).fillMaxWidth().heightIn(max = minOf(maxHeight, 760.dp))
                .liquidGlass(RoundedCornerShape(26.dp)).padding(16.dp).testTag("song_action_sheet")) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Song options", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("song_action_close")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close song options")
                    }
                }
                if (track != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(11.dp).testTag("song_action_summary"), verticalAlignment = Alignment.CenterVertically) {
                        NeoAlbumArtwork(track.artworkUri, "${track.album}-${track.artist}",
                            modifier = Modifier.size(48.dp), cornerRadius = 11.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.album, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f, fill = false).testTag("song_action_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                        sections.forEach { section ->
                            item(key = "section_${section.title}") {
                                Text(section.title, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
                            }
                            // File operations and playback keep their explanation/full-width affordance.
                            val rowSize = if (section.title == "Manage files" || section.title == "Playback") 1 else columns
                            items(section.actions.chunked(rowSize), key = { row -> row.first().key }) { row ->
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { action ->
                                        SongActionTile(action, Modifier.weight(1f).fillMaxHeight()) { onDismiss(); action.run() }
                                    }
                                    if (rowSize == 2 && row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Text("Song is no longer available", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 12.dp))
                    Text("Close this dialog and choose an accessible song.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SongActionTile(action: SongSheetAction, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val subtitle = when (action.key) {
        "remove" -> "Keep the audio file on your device"
        "delete" -> "Review before deleting any files"
        "playback" -> "Playback controls, speed & sleep timer"
        "select_all" -> "In this collection"
        else -> null
    }
    Row(modifier.clip(RoundedCornerShape(12.dp))
        .background(ink.copy(alpha = if (action.destructive) 0.07f else 0.05f))
        .border(1.dp, ink.copy(alpha = if (action.destructive) 0.24f else 0.10f), RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp)
        .padding(horizontal = 12.dp, vertical = 11.dp).testTag("song_action_${action.key}"),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(songActionIcon(action), contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(songActionLabel(action), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
fun SongSelectionToolbar(
    selection: SongSelection,
    onAll: () -> Unit, onNone: () -> Unit, onClose: () -> Unit,
    onPlaylist: () -> Unit, onNext: () -> Unit, onQueue: () -> Unit,
    onShare: () -> Unit, onRemove: () -> Unit, onDelete: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null
) {
    val reduced = com.neoplayer.app.ui.theme.LocalNeoTheme.current.reducedMotion
    AnimatedVisibility(selection.active,
        enter = if (reduced) EnterTransition.None else expandVertically() + fadeIn(),
        exit = if (reduced) ExitTransition.None else shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(16.dp)).padding(8.dp).testTag("song_selection_toolbar")) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Text("${selection.selectedIds.size} / ${selection.sourceIds.size} selected", modifier = Modifier.padding(12.dp))
                TextButton(onClick = onAll, modifier = Modifier.testTag("song_select_all")) { Text("Select all") }
                TextButton(onClick = onNone, modifier = Modifier.testTag("song_deselect_all")) { Text("Deselect all") }
                TextButton(onClick = onClose) { Text("Done") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                val enabled = selection.selectedIds.isNotEmpty()
                TextButton(enabled = enabled, onClick = onPlaylist) { Text("Add to playlist") }
                TextButton(enabled = enabled, onClick = onNext) { Text("Play next") }
                TextButton(enabled = enabled, onClick = onQueue) { Text("Add to queue") }
                TextButton(enabled = enabled, onClick = onShare) { Text("Share") }
                TextButton(enabled = enabled, onClick = onRemove) { Text("Remove from Neo") }
                TextButton(enabled = enabled, onClick = onDelete) { Text("Delete from device", color = MaterialTheme.colorScheme.error) }
                if (onRemoveFromPlaylist != null) TextButton(enabled = enabled, onClick = onRemoveFromPlaylist) { Text("Remove from this playlist") }
            }
        }
    }
}
