package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TrackEntity
import com.example.data.media.EnrichmentDiff
import com.example.data.media.TagEditRequest
import com.example.ui.components.NeoAlbumArtwork
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMetadataSheet(
    track: TrackEntity,
    isEnriching: Boolean,
    enrichmentDiff: EnrichmentDiff?,
    canUndo: Boolean,
    onDismiss: () -> Unit,
    onSave: (TagEditRequest) -> Unit,
    onRequestEnrich: (TrackEntity) -> Unit,
    onApplyEnrichDiff: (EnrichmentDiff) -> Unit,
    onDismissDiff: () -> Unit,
    onUndo: (Long) -> Unit
) {
    val neo = LocalNeoTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(track.id, track.title) { mutableStateOf(track.title) }
    var artist by remember(track.id, track.artist) { mutableStateOf(track.artist) }
    var album by remember(track.id, track.album) { mutableStateOf(track.album) }
    var albumArtist by remember(track.id, track.albumArtist) { mutableStateOf(track.albumArtist) }
    var genre by remember(track.id, track.genre) { mutableStateOf(track.genre) }
    var year by remember(track.id, track.year) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var trackNum by remember(track.id, track.trackNumber) {
        mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "")
    }
    var moodTag by remember(track.id, track.moodTag) { mutableStateOf(track.moodTag) }
    var artworkUri by remember(track.id, track.artworkUri) { mutableStateOf(track.artworkUri) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            artworkUri = uri.toString()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Track Tag Editor",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canUndo) {
                            LiquidGlassButton(onClick = { onUndo(track.id) }) {
                                Icon(Icons.Filled.Undo, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", fontSize = 12.sp)
                            }
                        }
                        LiquidGlassButton(isPrimary = true, onClick = { onRequestEnrich(track) }) {
                            if (isEnriching) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp))
                            } else {
                                Icon(Icons.Filled.AutoFixHigh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Auto-Enrich", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                if (enrichmentDiff != null && enrichmentDiff.trackId == track.id) {
                    LiquidGlassCard(highlightBorder = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Side-by-Side Enrichment Review (${enrichmentDiff.sourceLabel})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = neo.palette.accent
                            )
                            DiffRow("Title", track.title, enrichmentDiff.suggestedTitle)
                            DiffRow("Artist", track.artist, enrichmentDiff.suggestedArtist)
                            DiffRow("Album", track.album, enrichmentDiff.suggestedAlbum)
                            DiffRow("Genre", track.genre, enrichmentDiff.suggestedGenre)
                            if (!enrichmentDiff.suggestedSyncedLrc.isNullOrBlank()) {
                                Text("• Synced LRC Lyrics included", style = MaterialTheme.typography.bodySmall, color = neo.palette.secondary)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = onDismissDiff) { Text("Discard") }
                                Spacer(Modifier.width(8.dp))
                                LiquidGlassButton(isPrimary = true, onClick = { onApplyEnrichDiff(enrichmentDiff) }) {
                                    Text("Apply All", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    NeoAlbumArtwork(
                        artworkUri = artworkUri,
                        seed = "$album-$artist",
                        modifier = Modifier.size(84.dp),
                        cornerRadius = 16.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiquidGlassButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Filled.Image, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Custom Cover Art", fontSize = 12.sp)
                        }
                        Text(
                            text = "Writes ID3/Vorbis/MP4 tags via JAudioTagger",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = albumArtist, onValueChange = { albumArtist = it }, label = { Text("Album Artist") }, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, modifier = Modifier.weight(0.6f))
                    OutlinedTextField(value = trackNum, onValueChange = { trackNum = it }, label = { Text("Track #") }, modifier = Modifier.weight(0.6f))
                }

                OutlinedTextField(
                    value = moodTag,
                    onValueChange = { moodTag = it },
                    label = { Text("Mood Tag (e.g. Late Night, Focus, Gym)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(10.dp))
                    LiquidGlassButton(
                        isPrimary = true,
                        onClick = {
                            onSave(
                                TagEditRequest(
                                    trackId = track.id,
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    albumArtist = albumArtist,
                                    genre = genre,
                                    year = year.toIntOrNull() ?: 0,
                                    trackNumber = trackNum.toIntOrNull() ?: 0,
                                    moodTag = moodTag,
                                    newArtworkUri = artworkUri
                                )
                            )
                        }
                    ) {
                        Text("Save Embedded Tags", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffRow(label: String, current: String, suggested: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
        Text(current, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("→ $suggested", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
    }
}
