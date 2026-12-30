package com.neoplayer.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.NeoGeneratedMix

/** Media sits directly on the canvas: only the artwork has a clipped edge. */
@Composable
internal fun MediaCardCaption(title: String, subtitle: String) {
    Spacer(Modifier.height(8.dp))
    Text(title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(3.dp))
    Text(subtitle, fontSize = 12.sp, lineHeight = 15.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun NeoAttribution() {
    Text("BY NEO", fontSize = 11.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.5.sp,
        modifier = Modifier.padding(bottom = 5.dp))
}

/** Secondary actions are deliberately off the card face, available through long press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NeoMixMediaCard(mix: NeoGeneratedMix, modifier: Modifier = Modifier,
    featured: Boolean = false, onSave: (() -> Unit)? = null, onPlay: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val actions = LocalSongActions.current
    Column(modifier.combinedClickable(onClick = onPlay, onLongClick = { menu = true },
        onLongClickLabel = "Mix actions")) {
        NeoAttribution()
        Box {
            MixCollageArtwork(mix.tracks.take(4).map { it.artworkUri }, mix.title,
                Modifier.fillMaxWidth().aspectRatio(if (featured) 0.75f else 1f)
                    .then(if (featured) Modifier.testTag("featured_artwork_${mix.id}") else Modifier), cornerRadius = 12.dp)
            com.neoplayer.app.ui.components.NativeMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Play mix") }, onClick = { menu = false; onPlay() })
                if (onSave != null) DropdownMenuItem(text = { Text("Save Mix to Playlists") },
                    onClick = { menu = false; onSave() })
                DropdownMenuItem(text = { Text("Browse songs and actions") },
                    onClick = { menu = false; actions.browse(mix.title, mix.tracks.map { it.id }) })
                DropdownMenuItem(text = { Text("About this mix") }, onClick = { menu = false; about = true })
            }
        }
        MediaCardCaption(mix.title, mix.description)
    }
    if (about) com.neoplayer.app.ui.components.NativeAlertDialog(onDismissRequest = { about = false }, title = { Text(mix.title) },
        text = { Text(buildString {
            append("BY NEO · ${mix.tracks.size} songs · ${mix.moodCategory}\n\n${mix.description}")
            mix.tracks.firstOrNull()?.let { track ->
                val reasons = mix.explanations[track.id].orEmpty()
                if (reasons.isNotEmpty()) append("\n\nWhy ${track.title}: ${reasons.joinToString(" · ")}")
            }
        }) }, confirmButton = { TextButton(onClick = { about = false }) { Text("Done") } })
}
