package com.neoplayer.app.ui.screens

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.GlassStyle
import com.neoplayer.app.ui.theme.liquidGlass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun playlistPickerTracks(tracks: List<TrackEntity>, query: String): List<TrackEntity> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return tracks.filter { it.availability == "AVAILABLE" && !it.isExcluded && it.contentUri.isNotBlank() }
        .distinctBy { it.id }.filter { track -> terms.all { term ->
            listOf(track.title, track.artist, track.album).any { it.contains(term, ignoreCase = true) }
        } }
}

/** Manual creation is a full song picker, not a dialog that silently creates an empty playlist. */
@Composable
internal fun CreatePlaylistScreen(
    tracks: List<TrackEntity>, initialTrackIds: List<Long>, onDismiss: () -> Unit,
    onCreate: suspend (String, String, List<Long>) -> Boolean
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(initialTrackIds.distinct()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val available = remember(tracks) { playlistPickerTracks(tracks, "") }
    val visible = remember(available, query) { playlistPickerTracks(available, query) }
    val availableIds = remember(available) { available.map { it.id }.toSet() }
    val selection = selected.filter { it in availableIds }
    val scope = rememberCoroutineScope()
    fun toggle(id: Long) { if (!saving) selected = if (id in selected) selected - id else selected + id }
    Dialog(onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Inherit Home's artwork seed rather than replacing browse styling with a new flat canvas.
        Box(Modifier.fillMaxSize()) {
            ReplayAmbient(com.neoplayer.app.ui.theme.LocalBrowseArtwork.current, Modifier.matchParentSize(), paused = true)
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().testTag("create_playlist_screen")) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !saving, onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel playlist creation") }
                    Text("New playlist", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(enabled = !saving && name.isNotBlank() && selection.isNotEmpty(), onClick = save@{
                        if (saving) return@save
                        saving = true; error = null
                        scope.launch {
                            try {
                                if (onCreate(name.trim(), description.trim(), selection)) onDismiss()
                                else error = "Couldn't create the playlist. Your selection is kept; try again."
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { error = "Couldn't create the playlist. Please try again." }
                            finally { saving = false }
                        }
                    }, modifier = Modifier.testTag("create_playlist_confirm")) { Text(if (saving) "Saving…" else "Create") }
                }
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(200) }, label = { Text("Playlist name") },
                        enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("playlist_name"))
                    OutlinedTextField(description, { description = it.take(2000) }, label = { Text("Description (optional)") },
                        enabled = !saving, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(query, { query = it }, label = { Text("Search songs, artists or albums") },
                        enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("playlist_song_search"))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${selection.size} selected · ${visible.size} songs", Modifier.testTag("playlist_selection_count"))
                        TextButton(enabled = !saving && visible.isNotEmpty(), onClick = {
                            val ids = visible.map { it.id }
                            selected = if (ids.all { it in selected }) selected - ids.toSet() else (selected + ids).distinct()
                        }) { Text(if (visible.isNotEmpty() && visible.all { it.id in selected }) "Deselect shown" else "Select shown") }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (visible.isEmpty()) item { Text(if (available.isEmpty()) "Import some songs to build a playlist." else "No matching songs. Try another search.") }
                    items(visible, key = { it.id }) { track ->
                        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), style = GlassStyle.FROSTED)
                            .toggleable(value = track.id in selected, enabled = !saving, role = Role.Checkbox) { toggle(track.id) }
                            .testTag("playlist_pick_${track.id}").padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            NeoAlbumArtwork(track.artworkUri, track.album, Modifier.size(48.dp), cornerRadius = 10.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(track.id in selected, onCheckedChange = null)
                        }
                    }
                }
            }
        }
    }
}
