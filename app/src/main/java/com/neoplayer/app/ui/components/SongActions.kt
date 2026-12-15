package com.neoplayer.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
    val tint by animateColorAsState(if (isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(if (reduced) 0 else 180), label = "songSelection")
    background(tint).semantics { this.selected = isChosen }.combinedClickable(
        onClick = { if (selecting) host.toggle(id) else onClick() },
        onLongClickLabel = if (selecting) "Toggle song selection" else "Song actions",
        onLongClick = { if (selecting) host.toggle(id) else host.open(id, sourceIds(), playlistId, sourceKey) }
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.collectionActions(title: String, ids: List<Long>, onClick: () -> Unit): Modifier = composed {
    val host = LocalSongActions.current
    combinedClickable(onClick = onClick, onLongClickLabel = "Browse songs and select actions",
        onLongClick = { host.browse(title, ids.filter { it > 0 }.distinct()) })
}

data class SongSheetAction(val key: String, val label: String, val destructive: Boolean = false, val run: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionSheet(track: TrackEntity?, actions: List<SongSheetAction>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)) {
        LazyColumn(Modifier.widthIn(max = 680.dp).fillMaxWidth().heightIn(max = 620.dp)
            .imePadding().navigationBarsPadding().padding(horizontal = 16.dp)
            .liquidGlass(RoundedCornerShape(24.dp)).testTag("song_action_sheet"), contentPadding = PaddingValues(12.dp)) {
            item {
                Text(track?.title ?: "Song is no longer available", style = MaterialTheme.typography.titleLarge)
                Text(track?.let { "${it.artist} · ${it.album}" } ?: "Close this sheet and choose an accessible song.")
                Spacer(Modifier.height(12.dp))
            }
            if (track != null) items(actions, key = { it.key }) { action ->
                TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("song_action_${action.key}"),
                    onClick = { onDismiss(); action.run() }) {
                    Text(action.label, color = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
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
